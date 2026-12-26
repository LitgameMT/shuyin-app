using System;
using System.Collections;
using System.Collections.Concurrent;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Net;
using System.Threading;
using System.Threading.Tasks;
using System.Web.Script.Serialization;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace ShuyinDesktop
{
    static class Program
    {
        private static Mutex _singleInstanceMutex;

        [STAThread]
        static void Main()
        {
            ServicePointManager.SecurityProtocol |= (SecurityProtocolType)3072;
            ServicePointManager.DefaultConnectionLimit = 12;
            bool createdNew;
            _singleInstanceMutex = new Mutex(true, "ShuyinDesktop_SingleInstance_Mutex", out createdNew);
            if (!createdNew)
            {
                MessageBox.Show("鼠音电脑版已在运行中，请检查任务栏或右下角系统托盘图标。", "鼠音", MessageBoxButtons.OK, MessageBoxIcon.Information);
                return;
            }

            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);
            Application.Run(new MainForm());
            GC.KeepAlive(_singleInstanceMutex);
        }
    }

    public class MainForm : Form
    {
        private readonly WebView2 _webView;
        private readonly NotifyIcon _trayIcon;
        private readonly ToolStripMenuItem _trayToggleItem;
        private readonly SemaphoreSlim _downloadSemaphore = new SemaphoreSlim(2, 2);
        private readonly ConcurrentDictionary<string, CancellationTokenSource> _downloadCts = new ConcurrentDictionary<string, CancellationTokenSource>();
        private readonly string _settingsFilePath;
        private readonly string _defaultDownloadDir;

        private bool _closeToTray = true;
        private string _videoDownloadDir;
        private string _audioDownloadDir;
        private bool _forceExit = false;
        private bool _hasShownTrayBalloon = false;

        private FormBorderStyle _prevBorderStyle;
        private FormWindowState _prevWindowState;
        private Rectangle _prevBounds;

        public MainForm()
        {
            _defaultDownloadDir = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.UserProfile),
                "Downloads",
                "Shuyin"
            );
            string localDataDir = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                "ShuyinDesktop"
            );
            Directory.CreateDirectory(localDataDir);
            _settingsFilePath = Path.Combine(localDataDir, "settings.json");
            _videoDownloadDir = _defaultDownloadDir;
            _audioDownloadDir = _defaultDownloadDir;
            LoadDesktopSettings();

            Text = "鼠音";
            Width = 1160;
            Height = 760;
            MinimumSize = new Size(820, 560);
            StartPosition = FormStartPosition.CenterScreen;
            BackColor = Color.FromArgb(246, 247, 244);

            string appDir = AppDomain.CurrentDomain.BaseDirectory;
            string icoPath = Path.Combine(appDir, "shuyin.ico");
            Icon appIcon = File.Exists(icoPath)
                ? new Icon(icoPath)
                : Icon.ExtractAssociatedIcon(Application.ExecutablePath);
            if (appIcon != null) Icon = appIcon;

            _webView = new WebView2
            {
                Dock = DockStyle.Fill,
                DefaultBackgroundColor = Color.FromArgb(246, 247, 244)
            };
            Controls.Add(_webView);

            // 系统托盘图标与右键菜单
            var menu = new ContextMenuStrip();
            var openItem = new ToolStripMenuItem("打开鼠音");
            openItem.Font = new Font(openItem.Font, FontStyle.Bold);
            openItem.Click += (s, e) => RestoreFromTray();

            var openVideoDirItem = new ToolStripMenuItem("打开视频下载文件夹");
            openVideoDirItem.Click += (s, e) => OpenFolderOrSelectFile(_videoDownloadDir, "");

            _trayToggleItem = new ToolStripMenuItem("关闭窗口后留在系统托盘")
            {
                CheckOnClick = true,
                Checked = _closeToTray
            };
            _trayToggleItem.Click += (s, e) =>
            {
                _closeToTray = _trayToggleItem.Checked;
                SaveDesktopSettings();
                SyncSettingToWeb();
            };

            var exitItem = new ToolStripMenuItem("退出鼠音");
            exitItem.Click += (s, e) =>
            {
                _forceExit = true;
                _trayIcon.Visible = false;
                Close();
            };

            menu.Items.Add(openItem);
            menu.Items.Add(openVideoDirItem);
            menu.Items.Add(_trayToggleItem);
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add(exitItem);

            _trayIcon = new NotifyIcon
            {
                Text = "鼠音 - 轻量全平台聚合播放",
                Icon = appIcon ?? SystemIcons.Application,
                ContextMenuStrip = menu,
                Visible = true
            };
            _trayIcon.DoubleClick += (s, e) => RestoreFromTray();
            _trayIcon.MouseUp += (s, e) =>
            {
                if (e.Button == MouseButtons.Left && !Visible)
                {
                    RestoreFromTray();
                }
            };

            Load += async (s, e) => await InitWebViewAsync();
            FormClosing += OnFormClosingHandler;
            FormClosed += (s, e) =>
            {
                foreach (var kv in _downloadCts)
                {
                    try { kv.Value.Cancel(); } catch { }
                }
                _trayIcon.Visible = false;
                _trayIcon.Dispose();
            };
        }

        private void LoadDesktopSettings()
        {
            try
            {
                if (!File.Exists(_settingsFilePath)) return;
                string raw = File.ReadAllText(_settingsFilePath);
                var jss = new JavaScriptSerializer();
                var dict = jss.Deserialize<Dictionary<string, object>>(raw);
                if (dict == null) return;
                if (dict.ContainsKey("closeToTray"))
                {
                    _closeToTray = Convert.ToBoolean(dict["closeToTray"]);
                }
                if (dict.ContainsKey("videoDownloadDir"))
                {
                    string v = Convert.ToString(dict["videoDownloadDir"]);
                    if (!string.IsNullOrWhiteSpace(v)) _videoDownloadDir = v.Trim();
                }
                if (dict.ContainsKey("audioDownloadDir"))
                {
                    string a = Convert.ToString(dict["audioDownloadDir"]);
                    if (!string.IsNullOrWhiteSpace(a)) _audioDownloadDir = a.Trim();
                }
            }
            catch { }
        }

        private void SaveDesktopSettings()
        {
            try
            {
                var jss = new JavaScriptSerializer();
                var dict = new Dictionary<string, object>
                {
                    { "closeToTray", _closeToTray },
                    { "videoDownloadDir", _videoDownloadDir },
                    { "audioDownloadDir", _audioDownloadDir }
                };
                File.WriteAllText(_settingsFilePath, jss.Serialize(dict));
            }
            catch { }
        }

        private async System.Threading.Tasks.Task InitWebViewAsync()
        {
            try
            {
                string userDataDir = Path.Combine(
                    Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                    "ShuyinDesktop",
                    "WebView2Data"
                );
                Directory.CreateDirectory(userDataDir);

                var env = await CoreWebView2Environment.CreateAsync(null, userDataDir);
                await _webView.EnsureCoreWebView2Async(env);

                string appDir = AppDomain.CurrentDomain.BaseDirectory;
                _webView.CoreWebView2.SetVirtualHostNameToFolderMapping(
                    "shuyin.local",
                    appDir,
                    CoreWebView2HostResourceAccessKind.Allow
                );

                _webView.CoreWebView2.Settings.AreDefaultContextMenusEnabled = true;
                _webView.CoreWebView2.Settings.IsStatusBarEnabled = false;

                _webView.CoreWebView2.NavigationCompleted += (s, args) =>
                {
                    SyncDownloadSettingsToWeb();
                };

                // 监听网页消息（系统托盘、下载路径设置、打开文件夹、原生 CDN 流式下载队列等）
                _webView.CoreWebView2.WebMessageReceived += (s, args) =>
                {
                    try
                    {
                        string raw = args.TryGetWebMessageAsString();
                        if (string.IsNullOrEmpty(raw)) return;
                        var jss = new JavaScriptSerializer();
                        var msg = jss.Deserialize<Dictionary<string, object>>(raw);
                        if (msg == null || !msg.ContainsKey("type")) return;
                        string type = Convert.ToString(msg["type"]);
                        if (type == "setCloseToTray")
                        {
                            bool enabled = msg.ContainsKey("enabled") && Convert.ToBoolean(msg["enabled"]);
                            _closeToTray = enabled;
                            _trayToggleItem.Checked = enabled;
                            SaveDesktopSettings();
                        }
                        else if (type == "getDownloadSettings")
                        {
                            SyncDownloadSettingsToWeb();
                        }
                        else if (type == "pickDownloadDir")
                        {
                            string target = msg.ContainsKey("target") ? Convert.ToString(msg["target"]) : "video";
                            PickDownloadFolder(target);
                        }
                        else if (type == "resetDownloadDir")
                        {
                            string target = msg.ContainsKey("target") ? Convert.ToString(msg["target"]) : "video";
                            if (target == "audio") _audioDownloadDir = _defaultDownloadDir;
                            else _videoDownloadDir = _defaultDownloadDir;
                            SaveDesktopSettings();
                            SyncDownloadSettingsToWeb();
                        }
                        else if (type == "openDownloadDir")
                        {
                            string target = msg.ContainsKey("target") ? Convert.ToString(msg["target"]) : "video";
                            string specificPath = msg.ContainsKey("path") ? Convert.ToString(msg["path"]) : "";
                            string fallbackDir = (target == "audio") ? _audioDownloadDir : _videoDownloadDir;
                            OpenFolderOrSelectFile(fallbackDir, specificPath);
                        }
                        else if (type == "downloadMedia")
                        {
                            HandleNativeDownloadRequest(msg);
                        }
                        else if (type == "cancelDownload")
                        {
                            string taskId = msg.ContainsKey("taskId") ? Convert.ToString(msg["taskId"]) : "";
                            if (!string.IsNullOrEmpty(taskId))
                            {
                                CancellationTokenSource cts;
                                if (_downloadCts.TryGetValue(taskId, out cts))
                                {
                                    try { cts.Cancel(); } catch { }
                                }
                            }
                        }
                    }
                    catch { }
                };

                // 外部链接使用系统默认浏览器打开（如 GitHub Releases 下载）
                _webView.CoreWebView2.NewWindowRequested += (s, args) =>
                {
                    if (!string.IsNullOrEmpty(args.Uri) &&
                        (args.Uri.StartsWith("http://") || args.Uri.StartsWith("https://")) &&
                        !args.Uri.StartsWith("https://shuyin.local/"))
                    {
                        args.Handled = true;
                        try
                        {
                            Process.Start(new ProcessStartInfo(args.Uri) { UseShellExecute = true });
                        }
                        catch { }
                    }
                };

                // 支持网页视频全屏（同步切换原生窗口无边框全屏）
                _webView.CoreWebView2.ContainsFullScreenElementChanged += (s, args) =>
                {
                    if (_webView.CoreWebView2.ContainsFullScreenElement)
                    {
                        _prevBorderStyle = FormBorderStyle;
                        _prevWindowState = WindowState;
                        _prevBounds = Bounds;
                        FormBorderStyle = FormBorderStyle.None;
                        WindowState = FormWindowState.Normal;
                        Bounds = Screen.FromControl(this).Bounds;
                    }
                    else
                    {
                        FormBorderStyle = _prevBorderStyle;
                        WindowState = _prevWindowState;
                        if (_prevWindowState == FormWindowState.Normal)
                        {
                            Bounds = _prevBounds;
                        }
                    }
                };

                _webView.Source = new Uri("https://shuyin.local/index.html");
            }
            catch (Exception ex)
            {
                MessageBox.Show(
                    "初始化 WebView2 失败，请确认系统已安装 Microsoft Edge WebView2 运行时，或直接用浏览器打开 index.html。\n\n错误详情：" + ex.Message,
                    "鼠音电脑版",
                    MessageBoxButtons.OK,
                    MessageBoxIcon.Warning
                );
            }
        }

        private void PickDownloadFolder(string target)
        {
            BeginInvoke((Action)(() =>
            {
                try
                {
                    string curDir = (target == "audio") ? _audioDownloadDir : _videoDownloadDir;
                    using (var dlg = new FolderBrowserDialog())
                    {
                        dlg.Description = (target == "audio") ? "选择音频下载保存文件夹" : "选择视频下载保存文件夹";
                        dlg.ShowNewFolderButton = true;
                        if (!string.IsNullOrWhiteSpace(curDir) && Directory.Exists(curDir))
                        {
                            dlg.SelectedPath = curDir;
                        }
                        if (dlg.ShowDialog(this) == DialogResult.OK && !string.IsNullOrWhiteSpace(dlg.SelectedPath))
                        {
                            if (target == "audio") _audioDownloadDir = dlg.SelectedPath;
                            else _videoDownloadDir = dlg.SelectedPath;
                            SaveDesktopSettings();
                            SyncDownloadSettingsToWeb();
                        }
                    }
                }
                catch { }
            }));
        }

        private void OpenFolderOrSelectFile(string fallbackDir, string specificPath)
        {
            try
            {
                if (!string.IsNullOrWhiteSpace(specificPath) && File.Exists(specificPath))
                {
                    Process.Start("explorer.exe", "/select,\"" + specificPath + "\"");
                    return;
                }
                if (!string.IsNullOrWhiteSpace(specificPath) && Directory.Exists(specificPath))
                {
                    Process.Start("explorer.exe", "\"" + specificPath + "\"");
                    return;
                }
                string dir = string.IsNullOrWhiteSpace(fallbackDir) ? _defaultDownloadDir : fallbackDir;
                Directory.CreateDirectory(dir);
                Process.Start("explorer.exe", "\"" + dir + "\"");
            }
            catch (Exception ex)
            {
                try
                {
                    MessageBox.Show("无法打开文件夹：" + ex.Message, "鼠音", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                }
                catch { }
            }
        }

        private void SyncSettingToWeb()
        {
            try
            {
                if (_webView != null && _webView.CoreWebView2 != null)
                {
                    string v = _closeToTray ? "1" : "0";
                    _webView.CoreWebView2.ExecuteScriptAsync(
                        "localStorage.setItem('shuyin_close_to_tray', '" + v + "'); if(typeof initCloseToTraySetting==='function') initCloseToTraySetting();"
                    );
                }
            }
            catch { }
        }

        private void SyncDownloadSettingsToWeb()
        {
            try
            {
                var jss = new JavaScriptSerializer();
                var payload = new Dictionary<string, object>
                {
                    { "videoDir", _videoDownloadDir ?? _defaultDownloadDir },
                    { "audioDir", _audioDownloadDir ?? _defaultDownloadDir },
                    { "defaultDir", _defaultDownloadDir }
                };
                string jsonStr = jss.Serialize(payload);
                BeginInvoke((Action)(() =>
                {
                    try
                    {
                        if (_webView != null && _webView.CoreWebView2 != null)
                        {
                            _webView.CoreWebView2.ExecuteScriptAsync(
                                "if(typeof window.onNativeDownloadSettings==='function') window.onNativeDownloadSettings(" + jsonStr + ");"
                            );
                        }
                    }
                    catch { }
                }));
            }
            catch { }
        }

        private void NotifyWebDownloadEvent(
            string taskId,
            string status,
            string message,
            string savedPath,
            string savedDir,
            double progress,
            long downloadedBytes,
            long totalBytes,
            long speedBytesPerSec
        )
        {
            try
            {
                var jss = new JavaScriptSerializer();
                var payload = new Dictionary<string, object>
                {
                    { "taskId", taskId ?? "" },
                    { "status", status ?? "" },
                    { "message", message ?? "" },
                    { "savedPath", savedPath ?? "" },
                    { "savedDir", savedDir ?? "" },
                    { "progress", progress },
                    { "downloadedBytes", downloadedBytes },
                    { "totalBytes", totalBytes },
                    { "speedBytesPerSec", speedBytesPerSec }
                };
                string jsonStr = jss.Serialize(payload);
                BeginInvoke((Action)(() =>
                {
                    try
                    {
                        if (_webView != null && _webView.CoreWebView2 != null)
                        {
                            _webView.CoreWebView2.ExecuteScriptAsync(
                                "if(typeof window.onNativeDownloadEvent==='function') window.onNativeDownloadEvent(" + jsonStr + ");"
                            );
                        }
                    }
                    catch { }
                }));
            }
            catch { }
        }

        private static string SanitizeFileName(string name)
        {
            if (string.IsNullOrWhiteSpace(name)) return "shuyin_media";
            foreach (char c in Path.GetInvalidFileNameChars())
            {
                name = name.Replace(c, '_');
            }
            name = name.Trim();
            if (name.Length > 40) name = name.Substring(0, 40);
            return string.IsNullOrEmpty(name) ? "shuyin_media" : name;
        }

        private void DownloadSingleFileWithProgress(
            string taskId,
            string url,
            string destPath,
            string savedDir,
            string userAgent,
            string referer,
            bool rejectHtml,
            CancellationToken ct
        )
        {
            string partPath = destPath + ".part";
            if (File.Exists(partPath))
            {
                try { File.Delete(partPath); } catch { }
            }

            var req = (HttpWebRequest)WebRequest.Create(url);
            req.Method = "GET";
            req.Timeout = 120000;
            req.ReadWriteTimeout = 120000;
            req.AllowAutoRedirect = true;
            req.UserAgent = string.IsNullOrEmpty(userAgent)
                ? "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                : userAgent;
            if (!string.IsNullOrEmpty(referer))
            {
                req.Referer = referer;
            }

            using (ct.Register(() => { try { req.Abort(); } catch { } }))
            using (var resp = (HttpWebResponse)req.GetResponse())
            {
                if (rejectHtml)
                {
                    string ctype = (resp.ContentType ?? "").ToLowerInvariant();
                    string finalPath = resp.ResponseUri != null ? resp.ResponseUri.AbsolutePath : "";
                    if (ctype.Contains("text/html") || finalPath.Contains("/404"))
                    {
                        throw new InvalidOperationException("该歌曲为 VIP 或版权受限曲目，无法直接下载");
                    }
                }

                long total = resp.ContentLength > 0 ? resp.ContentLength : 0;
                long downloaded = 0;
                var sw = Stopwatch.StartNew();
                long lastMs = 0;
                long lastBytes = 0;

                NotifyWebDownloadEvent(taskId, "downloading", "", "", savedDir, total > 0 ? 0 : -1, 0, total, 0);

                using (var stream = resp.GetResponseStream())
                using (var fs = new FileStream(partPath, FileMode.Create, FileAccess.Write))
                {
                    byte[] buf = new byte[32768];
                    int read;
                    while ((read = stream.Read(buf, 0, buf.Length)) > 0)
                    {
                        ct.ThrowIfCancellationRequested();
                        fs.Write(buf, 0, read);
                        downloaded += read;
                        long nowMs = sw.ElapsedMilliseconds;
                        if (nowMs - lastMs >= 200)
                        {
                            long dt = Math.Max(1, nowMs - lastMs);
                            long speed = lastMs == 0 ? 0 : ((downloaded - lastBytes) * 1000L / dt);
                            lastMs = nowMs;
                            lastBytes = downloaded;
                            double prog = total > 0 ? Math.Min(0.999, (double)downloaded / total) : -1;
                            NotifyWebDownloadEvent(taskId, "downloading", "", "", savedDir, prog, downloaded, total, speed);
                        }
                    }
                }

                if (File.Exists(destPath)) File.Delete(destPath);
                File.Move(partPath, destPath);
                NotifyWebDownloadEvent(
                    taskId,
                    "downloading",
                    "",
                    destPath,
                    savedDir,
                    1.0,
                    downloaded,
                    Math.Max(total, downloaded),
                    0
                );
            }
        }

        private void HandleNativeDownloadRequest(Dictionary<string, object> msg)
        {
            string taskId = msg.ContainsKey("taskId") ? Convert.ToString(msg["taskId"]) : "";
            if (string.IsNullOrEmpty(taskId)) return;
            string title = msg.ContainsKey("title") ? Convert.ToString(msg["title"]) : "shuyin_media";
            string url = msg.ContainsKey("url") ? Convert.ToString(msg["url"]) : "";
            string referer = msg.ContainsKey("referer") ? Convert.ToString(msg["referer"]) : "https://www.douyin.com/";
            string ua = msg.ContainsKey("userAgent") ? Convert.ToString(msg["userAgent"]) : "";
            bool isGallery = msg.ContainsKey("isGallery") && Convert.ToBoolean(msg["isGallery"]);
            bool isAudio = msg.ContainsKey("isAudio") && Convert.ToBoolean(msg["isAudio"]);
            var images = new List<string>();
            if (msg.ContainsKey("images") && msg["images"] is ArrayList)
            {
                foreach (object o in (ArrayList)msg["images"])
                {
                    string u = Convert.ToString(o);
                    if (!string.IsNullOrEmpty(u)) images.Add(u);
                }
            }

            var cts = new CancellationTokenSource();
            _downloadCts[taskId] = cts;
            string targetDir = isAudio ? _audioDownloadDir : _videoDownloadDir;
            NotifyWebDownloadEvent(taskId, "queued", "排队等待中...", "", targetDir, 0, 0, 0, 0);

            Task.Run(async () =>
            {
                bool acquired = false;
                string activePart = "";
                try
                {
                    await _downloadSemaphore.WaitAsync(cts.Token);
                    acquired = true;
                    cts.Token.ThrowIfCancellationRequested();

                    string dlRoot = string.IsNullOrWhiteSpace(targetDir) ? _defaultDownloadDir : targetDir;
                    Directory.CreateDirectory(dlRoot);
                    string safe = SanitizeFileName(title);
                    string stamp = DateTime.Now.ToString("yyyyMMdd_HHmmss");

                    if (isGallery && images.Count > 0)
                    {
                        string firstPath = "";
                        for (int i = 0; i < images.Count; i++)
                        {
                            cts.Token.ThrowIfCancellationRequested();
                            string dest = Path.Combine(dlRoot, safe + "_" + stamp + "_" + (i + 1) + ".jpg");
                            activePart = dest + ".part";
                            if (i == 0) firstPath = dest;
                            DownloadSingleFileWithProgress(taskId, images[i], dest, dlRoot, ua, referer, false, cts.Token);
                            NotifyWebDownloadEvent(
                                taskId,
                                "downloading",
                                "正在保存第 " + (i + 1) + " / " + images.Count + " 张图片",
                                firstPath,
                                dlRoot,
                                (double)(i + 1) / images.Count,
                                i + 1,
                                images.Count,
                                0
                            );
                        }
                        NotifyWebDownloadEvent(
                            taskId,
                            "success",
                            "已保存 " + images.Count + " 张图片",
                            firstPath,
                            dlRoot,
                            1.0,
                            images.Count,
                            images.Count,
                            0
                        );
                    }
                    else if (isAudio)
                    {
                        if (string.IsNullOrEmpty(url))
                        {
                            NotifyWebDownloadEvent(taskId, "error", "音乐直链为空", "", dlRoot, 0, 0, 0, 0);
                            return;
                        }
                        string dest = Path.Combine(dlRoot, safe + "_" + stamp + ".mp3");
                        activePart = dest + ".part";
                        string audioRef = string.IsNullOrEmpty(referer) ? "https://music.163.com/" : referer;
                        DownloadSingleFileWithProgress(taskId, url, dest, dlRoot, ua, audioRef, true, cts.Token);
                        long fsize = File.Exists(dest) ? new FileInfo(dest).Length : 0;
                        NotifyWebDownloadEvent(taskId, "success", "已保存 " + Path.GetFileName(dest), dest, dlRoot, 1.0, fsize, fsize, 0);
                    }
                    else
                    {
                        if (string.IsNullOrEmpty(url))
                        {
                            NotifyWebDownloadEvent(taskId, "error", "直链为空", "", dlRoot, 0, 0, 0, 0);
                            return;
                        }
                        string dest = Path.Combine(dlRoot, safe + "_" + stamp + ".mp4");
                        activePart = dest + ".part";
                        DownloadSingleFileWithProgress(taskId, url, dest, dlRoot, ua, referer, false, cts.Token);
                        long fsize = File.Exists(dest) ? new FileInfo(dest).Length : 0;
                        NotifyWebDownloadEvent(taskId, "success", "已保存 " + Path.GetFileName(dest), dest, dlRoot, 1.0, fsize, fsize, 0);
                    }
                }
                catch (OperationCanceledException)
                {
                    if (!string.IsNullOrEmpty(activePart) && File.Exists(activePart))
                    {
                        try { File.Delete(activePart); } catch { }
                    }
                    NotifyWebDownloadEvent(taskId, "cancelled", "已取消", "", targetDir, 0, 0, 0, 0);
                }
                catch (WebException wex)
                {
                    if (!string.IsNullOrEmpty(activePart) && File.Exists(activePart))
                    {
                        try { File.Delete(activePart); } catch { }
                    }
                    if (cts.IsCancellationRequested || wex.Status == WebExceptionStatus.RequestCanceled)
                    {
                        NotifyWebDownloadEvent(taskId, "cancelled", "已取消", "", targetDir, 0, 0, 0, 0);
                        return;
                    }
                    int code = 0;
                    var httpResp = wex.Response as HttpWebResponse;
                    if (httpResp != null) code = (int)httpResp.StatusCode;
                    if (code == 403 || code == 410 || code == 404)
                    {
                        NotifyWebDownloadEvent(taskId, "expired", "直链已过期(" + code + ")", "", targetDir, 0, 0, 0, 0);
                    }
                    else
                    {
                        NotifyWebDownloadEvent(taskId, "error", "下载失败：" + wex.Message, "", targetDir, 0, 0, 0, 0);
                    }
                }
                catch (Exception ex)
                {
                    if (!string.IsNullOrEmpty(activePart) && File.Exists(activePart))
                    {
                        try { File.Delete(activePart); } catch { }
                    }
                    if (cts.IsCancellationRequested)
                    {
                        NotifyWebDownloadEvent(taskId, "cancelled", "已取消", "", targetDir, 0, 0, 0, 0);
                    }
                    else
                    {
                        NotifyWebDownloadEvent(taskId, "error", "下载失败：" + ex.Message, "", targetDir, 0, 0, 0, 0);
                    }
                }
                finally
                {
                    if (acquired)
                    {
                        try { _downloadSemaphore.Release(); } catch { }
                    }
                    CancellationTokenSource removed;
                    _downloadCts.TryRemove(taskId, out removed);
                    try { cts.Dispose(); } catch { }
                }
            });
        }

        private void RestoreFromTray()
        {
            Show();
            if (WindowState == FormWindowState.Minimized)
            {
                WindowState = FormWindowState.Normal;
            }
            Activate();
            BringToFront();
        }

        private void OnFormClosingHandler(object sender, FormClosingEventArgs e)
        {
            if (!_forceExit && _closeToTray && e.CloseReason == CloseReason.UserClosing)
            {
                e.Cancel = true;
                Hide();
                if (!_hasShownTrayBalloon)
                {
                    _hasShownTrayBalloon = true;
                    _trayIcon.ShowBalloonTip(
                        2200,
                        "鼠音已最小化到系统托盘",
                        "点击右下角鼠音图标可随时恢复窗口，右键可退出。",
                        ToolTipIcon.Info
                    );
                }
            }
        }
    }
}
