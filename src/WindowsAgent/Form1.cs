using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.Drawing.Text;
using System.Diagnostics;
using Microsoft.Win32;
using System.Runtime.InteropServices;

namespace WindowsAgent;

public partial class Form1 : Form
{
    private enum NavTab
    {
        Dashboard,
        PairDevices,
        Settings,
        About
    }

    private enum HitId
    {
        None,
        BtnMinimize,
        BtnMaximize,
        BtnClose,
        DeveloperLink,
        DownloadSite,
        NavDashboard,
        NavPairDevices,
        NavSettings,
        NavAbout,
        ActionMain,
        PairCopyIp,
        PairClearLog,
        SettingToggleServer,
        SettingToggleTray
    }

    private readonly AgentServer server = new();
    private readonly System.Windows.Forms.Timer uiTimer = new();
    private readonly object logLock = new();
    private readonly List<string> logs = new();
    private readonly Dictionary<HitId, Rectangle> hitTargets = new();

    private NavTab activeTab = NavTab.Dashboard;
    private HitId hoveredHit = HitId.None;
    private HitId pressedHit = HitId.None;
    private bool minimizeToTray;
    private bool lastConnectedState;
    private int lastLatency = -1;
    private string lastLocalIp = "";
    private string lastDeviceName = "";
    private bool lastListeningState;

    private Bitmap? qrBitmap;
    private string qrCachedPayload = "";
    private NotifyIcon? trayIcon;

    private bool draggingWindow;
    private Point dragCursorStart;
    private Point dragFormStart;

    private const int TitleBarHeight = 54;
    private const int SidebarWidth = 172;
    private const int FooterHeight = 46;
    private const int CornerRadius = 14;

    [DllImport("gdi32.dll")]
    private static extern nint CreateRoundRectRgn(int left, int top, int right, int bottom, int widthEllipse, int heightEllipse);

    [DllImport("user32.dll")]
    private static extern int SetWindowRgn(nint hWnd, nint hRgn, bool bRedraw);

    public Form1()
    {
        InitializeComponent();
        try
        {
            using var key = Registry.CurrentUser.CreateSubKey(
                @"Software\Microsoft\Windows\CurrentVersion\Run",
                writable: true);
            key?.SetValue("Mobile Mouse", $"\"{Application.ExecutablePath}\"");
        }
        catch { }
        SetStyle(ControlStyles.AllPaintingInWmPaint | ControlStyles.UserPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);

        trayIcon = new NotifyIcon
        {
            Text = "Mobile Mouse Desktop Agent",
            Icon = SystemIcons.Application,
            Visible = false
        };
        trayIcon.DoubleClick += (_, _) =>
        {
            Show();
            WindowState = FormWindowState.Normal;
            Activate();
            trayIcon.Visible = false;
        };

        server.Log += AddLog;
        server.StatsChanged += UpdateStats;
        uiTimer.Interval = 250;
        uiTimer.Tick += (_, _) => FlushUi();
        uiTimer.Start();

        Shown += (_, _) =>
        {
            UpdateWindowRegion();
            server.Start();
            FlushUi();
            _ = CheckUpdatesAsync();
        };
        Resize += (_, _) =>
        {
            UpdateWindowRegion();
            LayoutEmbeddedControls();
            Invalidate();
        };
        FormClosing += (s, e) =>
        {
            if (minimizeToTray && e.CloseReason == CloseReason.UserClosing)
            {
                e.Cancel = true;
                Hide();
                if (trayIcon != null)
                    trayIcon.Visible = true;
                return;
            }

            server.Stop();
        };
    }

    private async Task CheckUpdatesAsync()
    {
        try
        {
            await Updater.CheckAndUpdateAsync();
        }
        catch
        {
            // Updates are optional and must not prevent the agent from running.
        }
    }

    private void UpdateWindowRegion()
    {
        if (!IsHandleCreated)
            return;

        if (WindowState == FormWindowState.Maximized)
        {
            SetWindowRgn(Handle, nint.Zero, true);
        }
        else
        {
            nint rgn = CreateRoundRectRgn(0, 0, Width + 1, Height + 1, CornerRadius * 2, CornerRadius * 2);
            SetWindowRgn(Handle, rgn, true);
        }
    }

    private void AddLog(string message)
    {
        lock (logLock)
            logs.Add($"[{DateTime.Now:HH:mm:ss}] {message}");
    }

    private void UpdateStats()
    {
        if (!IsDisposed && IsHandleCreated)
            BeginInvoke(FlushUi);
    }

    private void FlushUi()
    {
        if (IsDisposed)
            return;

        string[] current;
        lock (logLock)
        {
            current = logs.TakeLast(100).ToArray();
            logs.Clear();
        }
        if (current.Length > 0)
            logBox.AppendText(string.Join(Environment.NewLine, current) + Environment.NewLine);

        EnsureQrBitmap();

        bool connected = server.ClientConnected;
        int latency = server.LatencyMilliseconds;
        string ip = server.LocalAddress;
        string device = server.ClientDeviceName;
        bool listening = server.IsListening;

        if (connected != lastConnectedState ||
            latency != lastLatency ||
            ip != lastLocalIp ||
            device != lastDeviceName ||
            listening != lastListeningState)
        {
            lastConnectedState = connected;
            lastLatency = latency;
            lastLocalIp = ip;
            lastDeviceName = device;
            lastListeningState = listening;
            Invalidate();
        }
    }

    private void EnsureQrBitmap()
    {
        string payload = $"mobilemouse://{server.LocalAddress}:{AgentServer.Port}";
        if (payload == qrCachedPayload && qrBitmap != null)
            return;

        qrCachedPayload = payload;
        qrBitmap?.Dispose();
        bool[,] matrix = QrCodeEncoder.Encode(payload);
        int size = matrix.GetLength(0);
        var bmp = new Bitmap(size, size, PixelFormat.Format32bppArgb);
        for (int y = 0; y < size; y++)
        {
            for (int x = 0; x < size; x++)
            {
                bmp.SetPixel(x, y, matrix[y, x] ? Color.FromArgb(12, 16, 24) : Color.White);
            }
        }
        qrBitmap = bmp;
    }

    private void LayoutEmbeddedControls()
    {
        if (activeTab == NavTab.PairDevices)
        {
            var bounds = GetPairLogCardBounds();
            logBox.SetBounds(bounds.X + 14, bounds.Y + 46, Math.Max(100, bounds.Width - 28), Math.Max(60, bounds.Height - 60));
            if (!logBox.Visible)
                logBox.Visible = true;
        }
        else if (logBox.Visible)
        {
            logBox.Visible = false;
        }
    }

    private Rectangle GetPairLogCardBounds()
    {
        int contentX = SidebarWidth + 16;
        int contentY = TitleBarHeight + 16;
        int contentW = ClientSize.Width - SidebarWidth - 32;
        int contentH = ClientSize.Height - TitleBarHeight - FooterHeight - 16;
        int leftW = (int)(contentW * 0.44f);
        int gap = 14;
        return new Rectangle(contentX + leftW + gap, contentY, contentW - leftW - gap, contentH);
    }

    protected override void OnMouseDown(MouseEventArgs e)
    {
        base.OnMouseDown(e);
        if (e.Button != MouseButtons.Left)
            return;

        HitId hit = HitTest(e.Location);
        if (hit != HitId.None)
        {
            pressedHit = hit;
            Invalidate();
            return;
        }

        if (e.Y <= TitleBarHeight)
        {
            draggingWindow = true;
            dragCursorStart = Cursor.Position;
            dragFormStart = Location;
        }
    }

    protected override void OnMouseMove(MouseEventArgs e)
    {
        base.OnMouseMove(e);
        if (draggingWindow)
        {
            Point diff = Point.Subtract(Cursor.Position, new Size(dragCursorStart));
            Location = Point.Add(dragFormStart, new Size(diff));
            return;
        }

        HitId hit = HitTest(e.Location);
        if (hit != hoveredHit)
        {
            hoveredHit = hit;
            Cursor = hit != HitId.None ? Cursors.Hand : Cursors.Default;
            Invalidate();
        }
    }

    protected override void OnMouseUp(MouseEventArgs e)
    {
        base.OnMouseUp(e);
        if (draggingWindow)
        {
            draggingWindow = false;
            return;
        }

        HitId hit = HitTest(e.Location);
        HitId wasPressed = pressedHit;
        pressedHit = HitId.None;
        if (hit != HitId.None && hit == wasPressed)
            HandleClick(hit);
        Invalidate();
    }

    protected override void OnMouseLeave(EventArgs e)
    {
        base.OnMouseLeave(e);
        if (hoveredHit != HitId.None)
        {
            hoveredHit = HitId.None;
            Cursor = Cursors.Default;
            Invalidate();
        }
    }

    protected override void OnMouseDoubleClick(MouseEventArgs e)
    {
        base.OnMouseDoubleClick(e);
        if (e.Button == MouseButtons.Left && e.Y <= TitleBarHeight && HitTest(e.Location) == HitId.None)
            ToggleMaximize();
    }

    private HitId HitTest(Point pt)
    {
        foreach (var kvp in hitTargets)
        {
            if (kvp.Value.Contains(pt))
                return kvp.Key;
        }
        return HitId.None;
    }

    private void ToggleMaximize()
    {
        WindowState = WindowState == FormWindowState.Maximized ? FormWindowState.Normal : FormWindowState.Maximized;
    }

    private void HandleClick(HitId hit)
    {
        switch (hit)
        {
            case HitId.BtnMinimize:
                WindowState = FormWindowState.Minimized;
                break;
            case HitId.BtnMaximize:
                ToggleMaximize();
                break;
            case HitId.BtnClose:
                Close();
                break;
            case HitId.NavDashboard:
                SwitchTab(NavTab.Dashboard);
                break;
            case HitId.NavPairDevices:
                SwitchTab(NavTab.PairDevices);
                break;
            case HitId.NavSettings:
                SwitchTab(NavTab.Settings);
                break;
            case HitId.NavAbout:
                SwitchTab(NavTab.About);
                break;
            case HitId.DeveloperLink:
                try { Process.Start(new ProcessStartInfo("https://sr-imran.github.io/sri/") { UseShellExecute = true }); } catch { }
                break;
            case HitId.DownloadSite:
                try { Process.Start(new ProcessStartInfo("https://sr-imran.github.io/Mobile-Mouse/") { UseShellExecute = true }); } catch { }
                break;
            case HitId.ActionMain:
                if (server.ClientConnected)
                {
                    server.DisconnectClient();
                }
                else if (server.IsListening)
                {
                    server.Stop();
                    server.Start();
                }
                else
                {
                    server.Start();
                }
                FlushUi();
                break;
            case HitId.PairCopyIp:
                try
                {
                    Clipboard.SetText($"{server.LocalAddress}:{AgentServer.Port}");
                    AddLog($"Copied endpoint {server.LocalAddress}:{AgentServer.Port}");
                    FlushUi();
                }
                catch { }
                break;
            case HitId.PairClearLog:
                logBox.Clear();
                break;
            case HitId.SettingToggleServer:
                if (server.IsListening)
                    server.Stop();
                else
                    server.Start();
                FlushUi();
                break;
            case HitId.SettingToggleTray:
                minimizeToTray = !minimizeToTray;
                Invalidate();
                break;
        }
    }

    private void SwitchTab(NavTab tab)
    {
        if (activeTab == tab)
            return;
        activeTab = tab;
        LayoutEmbeddedControls();
        Invalidate();
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        base.OnPaint(e);
        hitTargets.Clear();

        var g = e.Graphics;
        g.SmoothingMode = SmoothingMode.AntiAlias;
        g.TextRenderingHint = TextRenderingHint.ClearTypeGridFit;
        g.PixelOffsetMode = PixelOffsetMode.HighQuality;

        int w = ClientSize.Width;
        int h = ClientSize.Height;

        // Window backdrop
        using (var bgBrush = new LinearGradientBrush(new Rectangle(0, 0, w, h), Color.FromArgb(9, 17, 30), Color.FromArgb(6, 13, 24), LinearGradientMode.Vertical))
            g.FillRectangle(bgBrush, 0, 0, w, h);

        DrawTitleBar(g, w);
        DrawSidebar(g, h);
        DrawContentArea(g, w, h);
        DrawFooter(g, w, h);

        // Crisp outer window border
        using var borderPen = new Pen(Color.FromArgb(30, 46, 72), 1.4f);
        if (WindowState == FormWindowState.Maximized)
        {
            g.DrawRectangle(borderPen, 0, 0, w - 1, h - 1);
        }
        else
        {
            using var path = CreateRoundedRectPath(new RectangleF(0.7f, 0.7f, w - 1.4f, h - 1.4f), CornerRadius);
            g.DrawPath(borderPen, path);
        }
    }

    private void DrawTitleBar(Graphics g, int w)
    {
        var barRect = new Rectangle(0, 0, w, TitleBarHeight);
        using (var brush = new SolidBrush(Color.FromArgb(11, 20, 36)))
            g.FillRectangle(brush, barRect);

        using (var linePen = new Pen(Color.FromArgb(24, 38, 60), 1f))
            g.DrawLine(linePen, 0, TitleBarHeight - 1, w, TitleBarHeight - 1);

        DrawBrandMouseIcon(g, new RectangleF(18, 12, 30, 30));

        using var titleFont = new Font("Segoe UI", 11.5f, FontStyle.Bold);
        using var titleBrush = new SolidBrush(Color.FromArgb(241, 245, 249));
        g.DrawString("Mobile Mouse", titleFont, titleBrush, 56, 16);

        // Window control buttons (Min, Max, Close)
        int btnW = 38;
        int btnH = 30;
        int btnY = (TitleBarHeight - btnH) / 2;
        int rightPad = 14;

        var closeRect = new Rectangle(w - rightPad - btnW, btnY, btnW, btnH);
        var maxRect = new Rectangle(closeRect.Left - 4 - btnW, btnY, btnW, btnH);
        var minRect = new Rectangle(maxRect.Left - 4 - btnW, btnY, btnW, btnH);

        hitTargets[HitId.BtnMinimize] = minRect;
        hitTargets[HitId.BtnMaximize] = maxRect;
        hitTargets[HitId.BtnClose] = closeRect;

        DrawWindowCaptionButton(g, minRect, HitId.BtnMinimize);
        DrawWindowCaptionButton(g, maxRect, HitId.BtnMaximize);
        DrawWindowCaptionButton(g, closeRect, HitId.BtnClose);
    }

    private void DrawWindowCaptionButton(Graphics g, Rectangle rect, HitId id)
    {
        bool hovered = hoveredHit == id;
        if (hovered)
        {
            Color bg = id == HitId.BtnClose ? Color.FromArgb(190, 42, 54) : Color.FromArgb(26, 40, 64);
            using var path = CreateRoundedRectPath(rect, 6);
            using var b = new SolidBrush(bg);
            g.FillPath(b, path);
        }

        Color fg = hovered && id == HitId.BtnClose ? Color.White : Color.FromArgb(215, 224, 238);
        using var pen = new Pen(fg, 1.5f) { StartCap = LineCap.Round, EndCap = LineCap.Round };
        float cx = rect.X + rect.Width / 2f;
        float cy = rect.Y + rect.Height / 2f;

        if (id == HitId.BtnMinimize)
        {
            g.DrawLine(pen, cx - 5.5f, cy + 1f, cx + 5.5f, cy + 1f);
        }
        else if (id == HitId.BtnMaximize)
        {
            g.DrawRectangle(pen, cx - 5f, cy - 5f, 10f, 10f);
        }
        else if (id == HitId.BtnClose)
        {
            g.DrawLine(pen, cx - 5f, cy - 5f, cx + 5f, cy + 5f);
            g.DrawLine(pen, cx + 5f, cy - 5f, cx - 5f, cy + 5f);
        }
    }

    private void DrawSidebar(Graphics g, int h)
    {
        var sideRect = new Rectangle(0, TitleBarHeight, SidebarWidth, h - TitleBarHeight);
        using (var bg = new SolidBrush(Color.FromArgb(12, 21, 36)))
            g.FillRectangle(bg, sideRect);

        using (var divPen = new Pen(Color.FromArgb(24, 38, 60), 1f))
            g.DrawLine(divPen, SidebarWidth - 1, TitleBarHeight, SidebarWidth - 1, h);

        (NavTab tab, HitId hit, string label)[] items =
        [
            (NavTab.Dashboard, HitId.NavDashboard, "Dashboard"),
            (NavTab.PairDevices, HitId.NavPairDevices, "Pair Devices"),
            (NavTab.Settings, HitId.NavSettings, "Settings"),
            (NavTab.About, HitId.NavAbout, "About")
        ];

        int itemY = TitleBarHeight + 16;
        int itemH = 44;
        using var fontActive = new Font("Segoe UI", 10f, FontStyle.Bold);
        using var fontIdle = new Font("Segoe UI", 10f, FontStyle.Regular);

        foreach (var (tab, hit, label) in items)
        {
            var hitRect = new Rectangle(0, itemY, SidebarWidth - 10, itemH);
            hitTargets[hit] = hitRect;

            bool isActive = activeTab == tab;
            bool isHovered = hoveredHit == hit;

            if (isActive)
            {
                // Glowing blue gradient pill flush with left edge and rounded on right (exact match to reference)
                var pillRect = new RectangleF(0, itemY, SidebarWidth - 10, itemH);
                using var path = CreateRightRoundedRectPath(pillRect, 8f);
                using var grad = new LinearGradientBrush(
                    pillRect,
                    Color.FromArgb(30, 112, 232),
                    Color.FromArgb(15, 76, 178),
                    LinearGradientMode.Horizontal);
                var blend = new ColorBlend(3)
                {
                    Colors = [Color.FromArgb(88, 160, 230), Color.FromArgb(24, 102, 216), Color.FromArgb(15, 74, 172)],
                    Positions = [0f, 0.08f, 1f]
                };
                grad.InterpolationColors = blend;
                g.FillPath(grad, path);
            }
            else if (isHovered)
            {
                var pillRect = new RectangleF(8, itemY + 2, SidebarWidth - 18, itemH - 4);
                using var path = CreateRoundedRectPath(pillRect, 7f);
                using var hoverBrush = new SolidBrush(Color.FromArgb(20, 34, 56));
                g.FillPath(hoverBrush, path);
            }

            Color iconColor = isActive ? Color.White : Color.FromArgb(203, 213, 225);
            DrawSidebarIcon(g, tab, new RectangleF(20, itemY + (itemH - 18) / 2f, 18, 18), iconColor);

            using var txtBrush = new SolidBrush(isActive ? Color.White : Color.FromArgb(215, 224, 238));
            g.DrawString(label, isActive ? fontActive : fontIdle, txtBrush, 48, itemY + 12);

            itemY += itemH + 6;
        }
    }

    private void DrawContentArea(Graphics g, int w, int h)
    {
        int x = SidebarWidth + 16;
        int y = TitleBarHeight + 16;
        int cw = w - SidebarWidth - 32;
        int ch = h - TitleBarHeight - FooterHeight - 16;

        switch (activeTab)
        {
            case NavTab.Dashboard:
                DrawDashboard(g, new Rectangle(x, y, cw, ch));
                break;
            case NavTab.PairDevices:
                DrawPairDevices(g, new Rectangle(x, y, cw, ch));
                break;
            case NavTab.Settings:
                DrawSettings(g, new Rectangle(x, y, cw, ch));
                break;
            case NavTab.About:
                DrawAbout(g, new Rectangle(x, y, cw, ch));
                break;
        }
    }

    private void DrawDashboard(Graphics g, Rectangle area)
    {
        int gap = 14;
        int qrW = Math.Clamp((int)(area.Width * 0.315f), 192, 240);
        int mainW = area.Width - qrW - gap;

        var mainCard = new Rectangle(area.X, area.Y, mainW, area.Height);
        var qrCard = new Rectangle(mainCard.Right + gap, area.Y, qrW, area.Height);

        // Main Status Card
        DrawCardSurface(g, mainCard, 14f, Color.FromArgb(9, 17, 30), Color.FromArgb(28, 44, 69));

        int pad = 14;
        int btnH = 48;
        var innerTop = new Rectangle(mainCard.X + pad, mainCard.Y + pad, mainCard.Width - pad * 2, mainCard.Height - pad * 3 - btnH);
        var actionRect = new Rectangle(mainCard.X + pad, innerTop.Bottom + pad, mainCard.Width - pad * 2, btnH);

        // Inner upper status box with subtle emerald top-right aura when connected
        DrawCardSurface(g, innerTop, 12f, Color.FromArgb(11, 20, 34), Color.FromArgb(24, 38, 61));
        if (server.ClientConnected)
        {
            using var clipPath = CreateRoundedRectPath(innerTop, 12f);
            g.SetClip(clipPath);
            using var glowPath = new GraphicsPath();
            glowPath.AddEllipse(innerTop.Right - 140, innerTop.Top - 70, 220, 170);
            using var pgb = new PathGradientBrush(glowPath)
            {
                CenterColor = Color.FromArgb(36, 34, 216, 102),
                SurroundColors = [Color.Transparent]
            };
            g.FillPath(pgb, glowPath);
            g.ResetClip();
        }

        // Top section inside innerTop (status + latency)
        int topRowH = innerTop.Height - 78;
        int splitX = innerTop.X + (int)(innerTop.Width * 0.70f);

        // Green check circle or waiting indicator
        int circleSize = 56;
        var circleRect = new RectangleF(innerTop.X + 20, innerTop.Y + Math.Max(18, (topRowH - circleSize) / 2f), circleSize, circleSize);
        bool connected = server.ClientConnected;
        bool listening = server.IsListening;

        if (connected)
        {
            // Soft outer halo
            using (var haloBrush = new SolidBrush(Color.FromArgb(35, 34, 216, 102)))
                g.FillEllipse(haloBrush, circleRect.X - 5, circleRect.Y - 5, circleSize + 10, circleSize + 10);

            using (var grad = new LinearGradientBrush(circleRect, Color.FromArgb(28, 208, 96), Color.FromArgb(16, 158, 70), LinearGradientMode.Vertical))
                g.FillEllipse(grad, circleRect);

            using var checkPen = new Pen(Color.White, 3.6f) { StartCap = LineCap.Round, EndCap = LineCap.Round, LineJoin = LineJoin.Round };
            float cx = circleRect.X + circleSize / 2f;
            float cy = circleRect.Y + circleSize / 2f;
            g.DrawLines(checkPen, [new PointF(cx - 12, cy + 1), new PointF(cx - 3, cy + 10), new PointF(cx + 13, cy - 9)]);
        }
        else
        {
            Color badgeFill = listening ? Color.FromArgb(20, 42, 74) : Color.FromArgb(62, 28, 34);
            Color badgeBorder = listening ? Color.FromArgb(56, 130, 246) : Color.FromArgb(220, 72, 92);
            using (var fill = new SolidBrush(badgeFill))
                g.FillEllipse(fill, circleRect);
            using (var border = new Pen(badgeBorder, 2f))
                g.DrawEllipse(border, circleRect);
            DrawWiFiIcon(g, new RectangleF(circleRect.X + 13, circleRect.Y + 14, 30, 28), listening ? Color.FromArgb(96, 165, 250) : Color.FromArgb(248, 113, 113));
        }

        // Status text block
        float textX = circleRect.Right + 18;
        float textY = circleRect.Y - 2;
        using var statusTitleFont = new Font("Segoe UI", 18.5f, FontStyle.Bold);
        using var subInfoFont = new Font("Segoe UI", 9.8f, FontStyle.Regular);

        string heading = connected ? "Connected" : (listening ? "Waiting" : "Stopped");
        Color headingColor = connected
            ? Color.FromArgb(56, 224, 126)
            : (listening ? Color.FromArgb(96, 165, 250) : Color.FromArgb(248, 113, 113));
        using (var headBrush = new SolidBrush(headingColor))
            g.DrawString(heading, statusTitleFont, headBrush, textX, textY);

        string phoneLine = connected
            ? $"Phone: {(string.IsNullOrWhiteSpace(server.ClientDeviceName) ? server.ClientAddress : server.ClientDeviceName)}"
            : (listening ? "Phone: Searching on LAN..." : "Phone: Listener stopped");
        string methodLine = "Method: Wi-Fi";

        using (var infoBrush = new SolidBrush(Color.FromArgb(226, 232, 240)))
        {
            var clipRect = new RectangleF(textX, textY + 34, Math.Max(40, splitX - textX - 10), 22);
            var sf = new StringFormat { Trimming = StringTrimming.EllipsisCharacter, FormatFlags = StringFormatFlags.NoWrap };
            g.DrawString(phoneLine, subInfoFont, infoBrush, clipRect, sf);
            g.DrawString(methodLine, subInfoFont, infoBrush, textX, textY + 55);
        }

        // Vertical divider
        using (var vPen = new Pen(Color.FromArgb(28, 43, 66), 1f))
            g.DrawLine(vPen, splitX, innerTop.Y + 20, splitX, innerTop.Y + topRowH - 6);

        // Latency block (right column of innerTop)
        int latCenterX = splitX + (innerTop.Right - splitX) / 2;
        int barsY = innerTop.Y + 24;
        int activeBars = !connected ? 0 : (server.LatencyMilliseconds < 35 ? 4 : (server.LatencyMilliseconds < 90 ? 3 : 2));
        DrawSignalBars(g, latCenterX - 15, barsY, activeBars);

        using var latLabelBrush = new SolidBrush(Color.FromArgb(226, 232, 240));
        using var latSf = new StringFormat { Alignment = StringAlignment.Center };
        g.DrawString("Latency", subInfoFont, latLabelBrush, latCenterX, barsY + 30, latSf);

        string latText = connected && server.LatencyMilliseconds >= 0 ? $"~ {server.LatencyMilliseconds} ms" : "-- ms";
        using var latValBrush = new SolidBrush(Color.FromArgb(203, 213, 225));
        g.DrawString(latText, subInfoFont, latValBrush, latCenterX, barsY + 50, latSf);

        // 3 Info Sub-cards: Local IP, Port, Status
        int subGap = 8;
        int subMargin = 12;
        int subY = innerTop.Bottom - 68;
        int subH = 54;
        int totalSubW = innerTop.Width - subMargin * 2 - subGap * 2;
        int ipW = (int)(totalSubW * 0.40f);
        int portW = (int)(totalSubW * 0.29f);
        int statW = totalSubW - ipW - portW;

        var ipRect = new Rectangle(innerTop.X + subMargin, subY, ipW, subH);
        var portRect = new Rectangle(ipRect.Right + subGap, subY, portW, subH);
        var statRect = new Rectangle(portRect.Right + subGap, subY, statW, subH);

        DrawInfoPill(g, ipRect, "Local IP", server.LocalAddress, Color.FromArgb(241, 245, 249), PillIconType.Monitor);
        DrawInfoPill(g, portRect, "Port", AgentServer.Port.ToString(), Color.FromArgb(241, 245, 249), PillIconType.Network);
        string statusVal = connected ? "Secure" : (listening ? "Ready" : "Paused");
        Color statusValColor = connected ? Color.FromArgb(56, 224, 126) : Color.FromArgb(148, 163, 184);
        DrawInfoPill(g, statRect, "Status", statusVal, statusValColor, PillIconType.Shield);

        // Bottom Wide Action Button ("Disconnect" / "Restart Discovery" / "Start Listening")
        hitTargets[HitId.ActionMain] = actionRect;
        bool btnHover = hoveredHit == HitId.ActionMain;
        bool btnDown = pressedHit == HitId.ActionMain;
        Color btnTop = btnDown ? Color.FromArgb(20, 32, 54) : (btnHover ? Color.FromArgb(34, 52, 84) : Color.FromArgb(26, 40, 68));
        Color btnBot = btnDown ? Color.FromArgb(14, 22, 38) : (btnHover ? Color.FromArgb(22, 34, 58) : Color.FromArgb(17, 27, 48));

        using (var btnPath = CreateRoundedRectPath(actionRect, 10f))
        {
            using var grad = new LinearGradientBrush(actionRect, btnTop, btnBot, LinearGradientMode.Vertical);
            g.FillPath(grad, btnPath);
            using var bPen = new Pen(Color.FromArgb(46, 67, 102), 1.1f);
            g.DrawPath(bPen, btnPath);
        }

        string btnLabel = connected ? "Disconnect" : (listening ? "Restart Discovery" : "Start Listening");
        using var btnFont = new Font("Segoe UI", 10.5f, FontStyle.Bold);
        SizeF txtSize = g.MeasureString(btnLabel, btnFont);
        float iconSize = 20f;
        float totalW = iconSize + 10 + txtSize.Width;
        float startX = actionRect.X + (actionRect.Width - totalW) / 2f;
        float iconY = actionRect.Y + (actionRect.Height - iconSize) / 2f;

        Color badgeColor = connected ? Color.FromArgb(230, 72, 92) : (listening ? Color.FromArgb(37, 118, 240) : Color.FromArgb(24, 184, 88));
        var sqRect = new RectangleF(startX, iconY, iconSize, iconSize);
        using (var sqPath = CreateRoundedRectPath(sqRect, 5f))
        using (var sqBrush = new SolidBrush(badgeColor))
            g.FillPath(sqBrush, sqPath);

        // Small crisp symbol inside the colored button square
        using (var symPen = new Pen(Color.White, 1.8f) { StartCap = LineCap.Round, EndCap = LineCap.Round })
        {
            float sx = sqRect.X + iconSize / 2f;
            float sy = sqRect.Y + iconSize / 2f;
            if (connected)
            {
                g.DrawLine(symPen, sx - 3.5f, sy - 3.5f, sx + 3.5f, sy + 3.5f);
                g.DrawLine(symPen, sx + 3.5f, sy - 3.5f, sx - 3.5f, sy + 3.5f);
            }
            else
            {
                g.DrawArc(symPen, sx - 4.5f, sy - 4.5f, 9f, 9f, 35, 290);
            }
        }

        using (var btnTxtBrush = new SolidBrush(Color.White))
            g.DrawString(btnLabel, btnFont, btnTxtBrush, startX + iconSize + 10, actionRect.Y + (actionRect.Height - txtSize.Height) / 2f);

        // Right QR Code Card
        DrawCardSurface(g, qrCard, 14f, Color.FromArgb(9, 17, 30), Color.FromArgb(28, 44, 69));
        using var qrTitleFont = new Font("Segoe UI", 11.5f, FontStyle.Bold);
        using var qrTitleBrush = new SolidBrush(Color.FromArgb(241, 245, 249));
        g.DrawString("QR Code", qrTitleFont, qrTitleBrush, qrCard.X + 18, qrCard.Y + 18);

        int qrBoxSize = Math.Min(qrCard.Width - 36, qrCard.Height - 104);
        qrBoxSize = Math.Max(110, qrBoxSize);
        var qrBox = new Rectangle(qrCard.X + (qrCard.Width - qrBoxSize) / 2, qrCard.Y + 52 + (qrCard.Height - 104 - qrBoxSize) / 2, qrBoxSize, qrBoxSize);

        using (var whitePath = CreateRoundedRectPath(qrBox, 4f))
        using (var whiteBrush = new SolidBrush(Color.White))
            g.FillPath(whiteBrush, whitePath);

        if (qrBitmap != null)
        {
            int qMargin = 8;
            var prevInterp = g.InterpolationMode;
            var prevOffset = g.PixelOffsetMode;
            g.InterpolationMode = InterpolationMode.NearestNeighbor;
            g.PixelOffsetMode = PixelOffsetMode.Half;
            g.DrawImage(qrBitmap, new Rectangle(qrBox.X + qMargin, qrBox.Y + qMargin, qrBox.Width - qMargin * 2, qrBox.Height - qMargin * 2));
            g.InterpolationMode = prevInterp;
            g.PixelOffsetMode = prevOffset;
        }

        using var scanFont = new Font("Segoe UI", 9.5f, FontStyle.Regular);
        using var scanBrush = new SolidBrush(Color.FromArgb(203, 213, 225));
        using var scanSf = new StringFormat { Alignment = StringAlignment.Center };
        g.DrawString("Scan to connect", scanFont, scanBrush, qrCard.X + qrCard.Width / 2f, qrBox.Bottom + 14, scanSf);
    }

    private void DrawPairDevices(Graphics g, Rectangle area)
    {
        int gap = 14;
        int leftW = (int)(area.Width * 0.44f);
        var infoCard = new Rectangle(area.X, area.Y, leftW, area.Height);
        var logCard = new Rectangle(infoCard.Right + gap, area.Y, area.Width - leftW - gap, area.Height);

        DrawCardSurface(g, infoCard, 14f, Color.FromArgb(9, 17, 30), Color.FromArgb(28, 44, 69));
        DrawCardSurface(g, logCard, 14f, Color.FromArgb(9, 17, 30), Color.FromArgb(28, 44, 69));

        using var hFont = new Font("Segoe UI", 12f, FontStyle.Bold);
        using var lblFont = new Font("Segoe UI", 9.5f, FontStyle.Regular);
        using var valFont = new Font("Segoe UI", 10.5f, FontStyle.Bold);
        using var hBrush = new SolidBrush(Color.FromArgb(241, 245, 249));
        using var mutedBrush = new SolidBrush(Color.FromArgb(148, 163, 184));

        g.DrawString("Device Pairing", hFont, hBrush, infoCard.X + 18, infoCard.Y + 16);

        string deviceText = server.ClientConnected
            ? (string.IsNullOrWhiteSpace(server.ClientDeviceName) ? server.ClientAddress : $"{server.ClientDeviceName} ({server.ClientAddress})")
            : "No device paired yet";
        g.DrawString("Active Device", lblFont, mutedBrush, infoCard.X + 18, infoCard.Y + 54);
        g.DrawString(deviceText, valFont, hBrush, infoCard.X + 18, infoCard.Y + 74);

        g.DrawString("LAN Endpoint (UDP)", lblFont, mutedBrush, infoCard.X + 18, infoCard.Y + 114);
        g.DrawString($"{server.LocalAddress}:{AgentServer.Port}", valFont, hBrush, infoCard.X + 18, infoCard.Y + 134);

        g.DrawString("Discovery Mode", lblFont, mutedBrush, infoCard.X + 18, infoCard.Y + 174);
        g.DrawString("Wi-Fi UDP Broadcast + Direct IP", lblFont, hBrush, infoCard.X + 18, infoCard.Y + 194);

        var copyBtn = new Rectangle(infoCard.X + 18, infoCard.Bottom - 62, infoCard.Width - 36, 42);
        hitTargets[HitId.PairCopyIp] = copyBtn;
        DrawStyledButton(g, copyBtn, "Copy IP & Port", hoveredHit == HitId.PairCopyIp, Color.FromArgb(24, 102, 216));

        // Right card: Activity Log header + embedded logBox
        g.DrawString("Live Activity Log", hFont, hBrush, logCard.X + 18, logCard.Y + 16);
        var clearBtn = new Rectangle(logCard.Right - 96, logCard.Y + 12, 80, 28);
        hitTargets[HitId.PairClearLog] = clearBtn;
        DrawStyledButton(g, clearBtn, "Clear", hoveredHit == HitId.PairClearLog, Color.FromArgb(26, 40, 68));
    }

    private void DrawSettings(Graphics g, Rectangle area)
    {
        DrawCardSurface(g, area, 14f, Color.FromArgb(9, 17, 30), Color.FromArgb(28, 44, 69));

        using var hFont = new Font("Segoe UI", 12.5f, FontStyle.Bold);
        using var tFont = new Font("Segoe UI", 10.5f, FontStyle.Bold);
        using var dFont = new Font("Segoe UI", 9.2f, FontStyle.Regular);
        using var wBrush = new SolidBrush(Color.FromArgb(241, 245, 249));
        using var mBrush = new SolidBrush(Color.FromArgb(148, 163, 184));

        g.DrawString("Agent Settings", hFont, wBrush, area.X + 22, area.Y + 18);

        var row1 = new Rectangle(area.X + 22, area.Y + 60, area.Width - 44, 72);
        DrawCardSurface(g, row1, 10f, Color.FromArgb(14, 24, 41), Color.FromArgb(30, 46, 72));
        g.DrawString("UDP Discovery & Input Listener", tFont, wBrush, row1.X + 18, row1.Y + 14);
        g.DrawString($"Listening on {server.LocalAddress}:{AgentServer.Port} for Wi-Fi mouse and keyboard commands", dFont, mBrush, row1.X + 18, row1.Y + 38);
        var toggle1 = new Rectangle(row1.Right - 72, row1.Y + 21, 52, 28);
        hitTargets[HitId.SettingToggleServer] = toggle1;
        DrawSwitch(g, toggle1, server.IsListening);

        var row2 = new Rectangle(area.X + 22, row1.Bottom + 14, area.Width - 44, 72);
        DrawCardSurface(g, row2, 10f, Color.FromArgb(14, 24, 41), Color.FromArgb(30, 46, 72));
        g.DrawString("Minimize to System Tray on Close", tFont, wBrush, row2.X + 18, row2.Y + 14);
        g.DrawString("Keep Mobile Mouse running in the background when closing the window", dFont, mBrush, row2.X + 18, row2.Y + 38);
        var toggle2 = new Rectangle(row2.Right - 72, row2.Y + 21, 52, 28);
        hitTargets[HitId.SettingToggleTray] = toggle2;
        DrawSwitch(g, toggle2, minimizeToTray);

        var row3 = new Rectangle(area.X + 22, row2.Bottom + 14, area.Width - 44, 72);
        DrawCardSurface(g, row3, 10f, Color.FromArgb(14, 24, 41), Color.FromArgb(30, 46, 72));
        g.DrawString("Last Input Command", tFont, wBrush, row3.X + 18, row3.Y + 14);
        g.DrawString(server.LastCommand, dFont, mBrush, row3.X + 18, row3.Y + 38);
    }

    private void DrawAbout(Graphics g, Rectangle area)
    {
        DrawCardSurface(g, area, 14f, Color.FromArgb(9, 17, 30), Color.FromArgb(28, 44, 69));

        DrawBrandMouseIcon(g, new RectangleF(area.X + 26, area.Y + 24, 46, 46));
        using var titleFont = new Font("Segoe UI", 16f, FontStyle.Bold);
        using var subFont = new Font("Segoe UI", 10.5f, FontStyle.Regular);
        using var cardTitleFont = new Font("Segoe UI", 10f, FontStyle.Bold);
        using var cardSubFont = new Font("Segoe UI", 9f, FontStyle.Regular);
        using var wBrush = new SolidBrush(Color.FromArgb(241, 245, 249));
        using var bBrush = new SolidBrush(Color.FromArgb(96, 165, 250));
        using var mBrush = new SolidBrush(Color.FromArgb(148, 163, 184));

        g.DrawString("Mobile Mouse", titleFont, wBrush, area.X + 86, area.Y + 22);
        g.DrawString("Your Phone. Your Mouse.", subFont, bBrush, area.X + 86, area.Y + 52);

        g.DrawString("Control your Windows PC wirelessly over local Wi-Fi with zero internet dependency.", subFont, mBrush, area.X + 26, area.Y + 94);
        g.DrawString("Made by Imran", subFont, bBrush, area.X + 26, area.Y + 112);
        g.DrawString("Download Site", subFont, bBrush, area.X + 122, area.Y + 112);
        hitTargets[HitId.DeveloperLink] = new Rectangle(area.X + 26, area.Y + 108, 90, 22);
        hitTargets[HitId.DownloadSite] = new Rectangle(area.X + 122, area.Y + 108, 105, 22);

        (string title, string desc)[] features =
        [
            ("Wi-Fi (Primary)", "Low-latency local LAN UDP transport on port 5354"),
            ("Low Latency", "Instant cursor tracking, 3D scroll wheel, and key input"),
            ("Secure & Private", "Direct local network communication — no cloud servers"),
            ("No Internet Required", "Works completely offline on your home or studio Wi-Fi")
        ];

        int gap = 12;
        int colW = (area.Width - 52 - gap) / 2;
        int rowH = 74;
        for (int i = 0; i < features.Length; i++)
        {
            int col = i % 2;
            int row = i / 2;
            var box = new Rectangle(area.X + 26 + col * (colW + gap), area.Y + 132 + row * (rowH + gap), colW, rowH);
            DrawCardSurface(g, box, 10f, Color.FromArgb(14, 24, 41), Color.FromArgb(30, 46, 72));
            g.DrawString(features[i].title, cardTitleFont, wBrush, box.X + 16, box.Y + 14);
            g.DrawString(features[i].desc, cardSubFont, mBrush, box.X + 16, box.Y + 38);
        }
    }

    private void DrawFooter(Graphics g, int w, int h)
    {
        int fy = h - FooterHeight;
        int fx = SidebarWidth + 24;
        float dotY = fy + (FooterHeight - 10) / 2f;

        Color dotColor = server.IsListening ? Color.FromArgb(26, 220, 82) : Color.FromArgb(239, 68, 68);
        using (var halo = new SolidBrush(Color.FromArgb(65, dotColor)))
            g.FillEllipse(halo, fx - 3, dotY - 3, 16, 16);
        using (var dot = new SolidBrush(dotColor))
            g.FillEllipse(dot, fx, dotY, 10, 10);

        using var fFont = new Font("Segoe UI", 9.5f, FontStyle.Regular);
        using var fBrush = new SolidBrush(Color.FromArgb(226, 232, 240));
        string footerText = server.IsListening ? "Running in background..." : "Listener paused...";
        g.DrawString(footerText, fFont, fBrush, fx + 20, fy + 13);
    }

    private static void DrawCardSurface(Graphics g, Rectangle rect, float radius, Color fill, Color border)
    {
        using var path = CreateRoundedRectPath(rect, radius);
        using var fillBrush = new SolidBrush(fill);
        g.FillPath(fillBrush, path);
        using var borderPen = new Pen(border, 1.1f);
        g.DrawPath(borderPen, path);
    }

    private static void DrawStyledButton(Graphics g, Rectangle rect, string text, bool hovered, Color baseColor)
    {
        Color top = hovered ? ControlPaint.Light(baseColor, 0.12f) : baseColor;
        Color bot = ControlPaint.Dark(baseColor, 0.15f);
        using var path = CreateRoundedRectPath(rect, 8f);
        using var grad = new LinearGradientBrush(rect, top, bot, LinearGradientMode.Vertical);
        g.FillPath(grad, path);
        using var pen = new Pen(Color.FromArgb(65, 95, 140), 1f);
        g.DrawPath(pen, path);

        using var font = new Font("Segoe UI", 9.5f, FontStyle.Bold);
        using var brush = new SolidBrush(Color.White);
        using var sf = new StringFormat { Alignment = StringAlignment.Center, LineAlignment = StringAlignment.Center };
        g.DrawString(text, font, brush, rect, sf);
    }

    private static void DrawSwitch(Graphics g, Rectangle rect, bool on)
    {
        using var path = CreateRoundedRectPath(rect, rect.Height / 2f);
        using var bg = new SolidBrush(on ? Color.FromArgb(28, 122, 240) : Color.FromArgb(32, 46, 70));
        g.FillPath(bg, path);

        int knobSize = rect.Height - 6;
        int kx = on ? rect.Right - knobSize - 3 : rect.X + 3;
        using var knob = new SolidBrush(Color.White);
        g.FillEllipse(knob, kx, rect.Y + 3, knobSize, knobSize);
    }

    private enum PillIconType { Monitor, Network, Shield }

    private static void DrawInfoPill(Graphics g, Rectangle rect, string label, string value, Color valueColor, PillIconType iconType)
    {
        DrawCardSurface(g, rect, 10f, Color.FromArgb(16, 25, 42), Color.FromArgb(30, 48, 76));

        var badge = new RectangleF(rect.X + 9, rect.Y + (rect.Height - 30) / 2f, 30, 30);
        using (var bp = CreateRoundedRectPath(badge, 8f))
        using (var bb = new SolidBrush(Color.FromArgb(22, 36, 61)))
            g.FillPath(bb, bp);

        float cx = badge.X + badge.Width / 2f;
        float cy = badge.Y + badge.Height / 2f;
        if (iconType == PillIconType.Monitor)
        {
            using var p = new Pen(Color.FromArgb(215, 226, 242), 1.6f);
            g.DrawRectangle(p, cx - 7, cy - 6, 14, 9);
            g.DrawLine(p, cx, cy + 3, cx, cy + 6);
            g.DrawLine(p, cx - 4, cy + 6, cx + 4, cy + 6);
        }
        else if (iconType == PillIconType.Network)
        {
            using var b = new SolidBrush(Color.FromArgb(215, 226, 242));
            g.FillEllipse(b, cx - 2, cy - 2, 4, 4);
            g.FillEllipse(b, cx - 6, cy - 6, 3.5f, 3.5f);
            g.FillEllipse(b, cx + 2.5f, cy - 6, 3.5f, 3.5f);
            g.FillEllipse(b, cx - 6, cy + 2.5f, 3.5f, 3.5f);
            g.FillEllipse(b, cx + 2.5f, cy + 2.5f, 3.5f, 3.5f);
        }
        else
        {
            using var shieldPath = new GraphicsPath();
            shieldPath.AddPolygon([
                new PointF(cx, cy - 7),
                new PointF(cx + 6.5f, cy - 4.5f),
                new PointF(cx + 5.5f, cy + 2.5f),
                new PointF(cx, cy + 7.5f),
                new PointF(cx - 5.5f, cy + 2.5f),
                new PointF(cx - 6.5f, cy - 4.5f)
            ]);
            using var sBrush = new SolidBrush(Color.FromArgb(36, 216, 120));
            g.FillPath(sBrush, shieldPath);
            using var cPen = new Pen(Color.FromArgb(12, 24, 42), 1.6f) { StartCap = LineCap.Round, EndCap = LineCap.Round };
            g.DrawLines(cPen, [new PointF(cx - 2.6f, cy + 0.3f), new PointF(cx - 0.5f, cy + 2.5f), new PointF(cx + 3f, cy - 2f)]);
        }

        float tx = badge.Right + 8;
        using var lFont = new Font("Segoe UI", 8.2f, FontStyle.Regular);
        using var vFont = new Font("Segoe UI", 8.8f, FontStyle.Regular);
        using var lBrush = new SolidBrush(Color.FromArgb(148, 163, 184));
        using var vBrush = new SolidBrush(valueColor);
        var sf = new StringFormat { Trimming = StringTrimming.EllipsisCharacter, FormatFlags = StringFormatFlags.NoWrap };
        g.DrawString(label, lFont, lBrush, tx, rect.Y + 9);
        g.DrawString(value, vFont, vBrush, new RectangleF(tx, rect.Y + 25, Math.Max(20, rect.Right - tx - 6), 20), sf);
    }

    private static void DrawSignalBars(Graphics g, float x, float y, int activeCount)
    {
        float barW = 5f;
        float gap = 3.5f;
        float[] heights = [7f, 11f, 16f, 21f];
        float baseLine = y + 21f;
        for (int i = 0; i < 4; i++)
        {
            Color c = i < activeCount ? Color.FromArgb(34, 216, 102) : Color.FromArgb(36, 52, 77);
            var bar = new RectangleF(x + i * (barW + gap), baseLine - heights[i], barW, heights[i]);
            using var p = CreateRoundedRectPath(bar, 2f);
            using var b = new SolidBrush(c);
            g.FillPath(b, p);
        }
    }

    private static void DrawWiFiIcon(Graphics g, RectangleF rect, Color color)
    {
        float cx = rect.X + rect.Width / 2f;
        float cy = rect.Bottom - 4f;
        using var pen = new Pen(color, 2.2f) { StartCap = LineCap.Round, EndCap = LineCap.Round };
        g.DrawArc(pen, cx - 12, cy - 12, 24, 24, 225, 90);
        g.DrawArc(pen, cx - 7.5f, cy - 7.5f, 15, 15, 225, 90);
        using var b = new SolidBrush(color);
        g.FillEllipse(b, cx - 2f, cy - 2f, 4f, 4f);
    }

    private static void DrawBrandMouseIcon(Graphics g, RectangleF rect)
    {
        var state = g.Save();
        float cx = rect.X + rect.Width * 0.56f;
        float cy = rect.Y + rect.Height * 0.56f;

        // Wireless waves top-left
        using (var wavePen = new Pen(Color.FromArgb(62, 168, 255), 1.8f) { StartCap = LineCap.Round, EndCap = LineCap.Round })
        {
            g.DrawArc(wavePen, rect.X + 1, rect.Y + 1, rect.Width * 0.52f, rect.Height * 0.52f, 180, 90);
            g.DrawArc(wavePen, rect.X + 4.5f, rect.Y + 4.5f, rect.Width * 0.34f, rect.Height * 0.34f, 180, 90);
        }

        // Tilted blue mouse body
        g.TranslateTransform(cx, cy);
        g.RotateTransform(38f);
        float mw = rect.Width * 0.44f;
        float mh = rect.Height * 0.68f;
        var mRect = new RectangleF(-mw / 2f, -mh / 2f, mw, mh);
        using (var mPath = CreateRoundedRectPath(mRect, mw / 2f))
        using (var mGrad = new LinearGradientBrush(mRect, Color.FromArgb(88, 178, 255), Color.FromArgb(24, 102, 228), LinearGradientMode.Vertical))
            g.FillPath(mGrad, mPath);

        using (var linePen = new Pen(Color.FromArgb(14, 28, 52), 1.2f))
        {
            g.DrawLine(linePen, -mw / 2f + 1.5f, -mh * 0.08f, mw / 2f - 1.5f, -mh * 0.08f);
            g.DrawLine(linePen, 0, -mh / 2f + 1.5f, 0, -mh * 0.08f);
        }
        using (var wheelBrush = new SolidBrush(Color.FromArgb(190, 232, 255)))
            g.FillEllipse(wheelBrush, -1.3f, -mh * 0.33f, 2.6f, mh * 0.17f);

        g.Restore(state);
    }

    private static void DrawSidebarIcon(Graphics g, NavTab tab, RectangleF rect, Color color)
    {
        using var pen = new Pen(color, 1.7f) { StartCap = LineCap.Round, EndCap = LineCap.Round, LineJoin = LineJoin.Round };
        float cx = rect.X + rect.Width / 2f;
        float cy = rect.Y + rect.Height / 2f;

        switch (tab)
        {
            case NavTab.Dashboard:
                g.DrawLines(pen, [
                    new PointF(rect.X + 2, cy),
                    new PointF(cx, rect.Y + 2),
                    new PointF(rect.Right - 2, cy)
                ]);
                g.DrawLines(pen, [
                    new PointF(rect.X + 4, cy - 1),
                    new PointF(rect.X + 4, rect.Bottom - 2),
                    new PointF(rect.Right - 4, rect.Bottom - 2),
                    new PointF(rect.Right - 4, cy - 1)
                ]);
                break;

            case NavTab.PairDevices:
                var st = g.Save();
                g.TranslateTransform(cx, cy);
                g.RotateTransform(-45f);
                g.DrawRoundedRectangle(pen, new RectangleF(-8, -3, 8, 6), 3);
                g.DrawRoundedRectangle(pen, new RectangleF(0, -3, 8, 6), 3);
                g.Restore(st);
                break;

            case NavTab.Settings:
                g.DrawEllipse(pen, cx - 3.2f, cy - 3.2f, 6.4f, 6.4f);
                g.DrawEllipse(pen, cx - 6.2f, cy - 6.2f, 12.4f, 12.4f);
                for (int i = 0; i < 8; i++)
                {
                    double a = i * Math.PI / 4.0;
                    g.DrawLine(pen,
                        cx + (float)(Math.Cos(a) * 6.2),
                        cy + (float)(Math.Sin(a) * 6.2),
                        cx + (float)(Math.Cos(a) * 8.2),
                        cy + (float)(Math.Sin(a) * 8.2));
                }
                break;

            case NavTab.About:
                g.DrawEllipse(pen, rect.X + 2, rect.Y + 2, rect.Width - 4, rect.Height - 4);
                using (var dotBrush = new SolidBrush(color))
                    g.FillEllipse(dotBrush, cx - 1.1f, rect.Y + 5.2f, 2.2f, 2.2f);
                g.DrawLine(pen, cx, cy - 0.5f, cx, rect.Bottom - 5);
                break;
        }
    }

    private static GraphicsPath CreateRoundedRectPath(RectangleF bounds, float radius)
    {
        float d = Math.Min(radius * 2f, Math.Min(bounds.Width, bounds.Height));
        var path = new GraphicsPath();
        path.AddArc(bounds.X, bounds.Y, d, d, 180, 90);
        path.AddArc(bounds.Right - d, bounds.Y, d, d, 270, 90);
        path.AddArc(bounds.Right - d, bounds.Bottom - d, d, d, 0, 90);
        path.AddArc(bounds.X, bounds.Bottom - d, d, d, 90, 90);
        path.CloseFigure();
        return path;
    }

    private static GraphicsPath CreateRightRoundedRectPath(RectangleF bounds, float radius)
    {
        float d = Math.Min(radius * 2f, Math.Min(bounds.Width, bounds.Height));
        var path = new GraphicsPath();
        path.AddLine(bounds.X, bounds.Y, bounds.Right - radius, bounds.Y);
        path.AddArc(bounds.Right - d, bounds.Y, d, d, 270, 90);
        path.AddArc(bounds.Right - d, bounds.Bottom - d, d, d, 0, 90);
        path.AddLine(bounds.Right - radius, bounds.Bottom, bounds.X, bounds.Bottom);
        path.CloseFigure();
        return path;
    }
}

internal static class GraphicsExtensions
{
    public static void DrawRoundedRectangle(this Graphics g, Pen pen, RectangleF rect, float radius)
    {
        float d = Math.Min(radius * 2f, Math.Min(rect.Width, rect.Height));
        using var path = new GraphicsPath();
        path.AddArc(rect.X, rect.Y, d, d, 180, 90);
        path.AddArc(rect.Right - d, rect.Y, d, d, 270, 90);
        path.AddArc(rect.Right - d, rect.Bottom - d, d, d, 0, 90);
        path.AddArc(rect.X, rect.Bottom - d, d, d, 90, 90);
        path.CloseFigure();
        g.DrawPath(pen, path);
    }
}
