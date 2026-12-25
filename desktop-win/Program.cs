using System;
using System.Collections;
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
        private bool _closeToTray = true;
        private bool _forceExit = false;
        private bool _hasShownTrayBalloon = false;

        private FormBorderStyle _prevBorderStyle;
        private FormWindowState _prevWindowState;
        private Rectangle _prevBounds;

        public MainForm()
        {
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

            _trayToggleItem = new ToolStripMenuItem("关闭窗口后留在系统托盘")
            {
                CheckOnClick = true,
                Checked = _closeToTray
            };
            _trayToggleItem.Click += (s, e) =>
            {
                _closeToTray = _trayToggleItem.Checked;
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
                _trayIcon.Visible = false;
                _trayIcon.Dispose();
            };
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

                // 监听网页消息（系统托盘设置、原生 CDN 直链下载等）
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
                        }
                        else if (type == "downloadMedia")
                        {
                            HandleNativeDownloadRequest(msg);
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

        private void NotifyWebDownloadResult(string taskId, string status, string message, string savedPath)
        {
            try
            {
                var jss = new JavaScriptSerializer();
                var payload = new Dictionary<string, object>
                {
                    { "taskId", taskId ?? "" },
                    { "status", status ?? "" },
                    { "message", message ?? "" },
                    { "savedPath", savedPath ?? "" }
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

        private static void DownloadFileFromCdn(string url, string destPath, string userAgent, string referer)
        {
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
            using (var resp = (HttpWebResponse)req.GetResponse())
            using (var stream = resp.GetResponseStream())
            using (var fs = new FileStream(destPath, FileMode.Create, FileAccess.Write))
            {
                byte[] buf = new byte[32768];
                int read;
                while ((read = stream.Read(buf, 0, buf.Length)) > 0)
                {
                    fs.Write(buf, 0, read);
                }
            }
        }

        private void HandleNativeDownloadRequest(Dictionary<string, object> msg)
        {
            string taskId = msg.ContainsKey("taskId") ? Convert.ToString(msg["taskId"]) : "";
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

            Task.Run(() =>
            {
                try
                {
                    string dlRoot = Path.Combine(
                        Environment.GetFolderPath(Environment.SpecialFolder.UserProfile),
                        "Downloads",
                        "Shuyin"
                    );
                    Directory.CreateDirectory(dlRoot);
                    string safe = SanitizeFileName(title);
                    string stamp = DateTime.Now.ToString("yyyyMMdd_HHmmss");

                    if (isGallery && images.Count > 0)
                    {
                        string firstPath = "";
                        for (int i = 0; i < images.Count; i++)
                        {
                            string dest = Path.Combine(dlRoot, safe + "_" + stamp + "_" + (i + 1) + ".jpg");
                            if (i == 0) firstPath = dest;
                            DownloadFileFromCdn(images[i], dest, ua, referer);
                        }
                        NotifyWebDownloadResult(taskId, "success", "已保存 " + images.Count + " 张图片到 下载\\Shuyin", firstPath);
                    }
                    else if (isAudio)
                    {
                        if (string.IsNullOrEmpty(url))
                        {
                            NotifyWebDownloadResult(taskId, "error", "音乐直链为空", "");
                            return;
                        }
                        string dest = Path.Combine(dlRoot, safe + "_" + stamp + ".mp3");
                        string audioRef = string.IsNullOrEmpty(referer) ? "https://music.163.com/" : referer;
                        var req = (HttpWebRequest)WebRequest.Create(url);
                        req.Method = "GET";
                        req.Timeout = 120000;
                        req.ReadWriteTimeout = 120000;
                        req.AllowAutoRedirect = true;
                        req.UserAgent = string.IsNullOrEmpty(ua)
                            ? "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                            : ua;
                        req.Referer = audioRef;
                        using (var resp = (HttpWebResponse)req.GetResponse())
                        {
                            string ctype = (resp.ContentType ?? "").ToLowerInvariant();
                            string finalPath = resp.ResponseUri != null ? resp.ResponseUri.AbsolutePath : "";
                            if (ctype.Contains("text/html") || finalPath.Contains("/404"))
                            {
                                NotifyWebDownloadResult(taskId, "error", "该歌曲为 VIP 或版权受限曲目，无法直接下载", "");
                                return;
                            }
                            using (var stream = resp.GetResponseStream())
                            using (var fs = new FileStream(dest, FileMode.Create, FileAccess.Write))
                            {
                                byte[] buf = new byte[32768];
                                int read;
                                while ((read = stream.Read(buf, 0, buf.Length)) > 0)
                                {
                                    fs.Write(buf, 0, read);
                                }
                            }
                        }
                        NotifyWebDownloadResult(taskId, "success", "已保存音乐到 下载\\Shuyin\\" + Path.GetFileName(dest), dest);
                    }
                    else
                    {
                        if (string.IsNullOrEmpty(url))
                        {
                            NotifyWebDownloadResult(taskId, "error", "直链为空", "");
                            return;
                        }
                        string dest = Path.Combine(dlRoot, safe + "_" + stamp + ".mp4");
                        DownloadFileFromCdn(url, dest, ua, referer);
                        NotifyWebDownloadResult(taskId, "success", "已保存到 下载\\Shuyin\\" + Path.GetFileName(dest), dest);
                    }
                }
                catch (WebException wex)
                {
                    int code = 0;
                    var httpResp = wex.Response as HttpWebResponse;
                    if (httpResp != null) code = (int)httpResp.StatusCode;
                    if (code == 403 || code == 410 || code == 404)
                    {
                        NotifyWebDownloadResult(taskId, "expired", "直链已过期(" + code + ")", "");
                    }
                    else
                    {
                        NotifyWebDownloadResult(taskId, "error", "下载失败：" + wex.Message, "");
                    }
                }
                catch (Exception ex)
                {
                    NotifyWebDownloadResult(taskId, "error", "下载失败：" + ex.Message, "");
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
