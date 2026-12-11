using System;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Threading;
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

                // 监听网页设置变更（关闭窗口后留在系统托盘）
                _webView.CoreWebView2.WebMessageReceived += (s, args) =>
                {
                    try
                    {
                        string raw = args.TryGetWebMessageAsString();
                        if (raw != null && raw.Contains("setCloseToTray"))
                        {
                            bool enabled = raw.Contains("\"enabled\":true");
                            _closeToTray = enabled;
                            _trayToggleItem.Checked = enabled;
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
