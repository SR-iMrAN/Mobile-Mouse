namespace WindowsAgent;

partial class Form1
{
    private System.ComponentModel.IContainer components = null!;
    private TextBox logBox = null!;

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            qrBitmap?.Dispose();
            trayIcon?.Dispose();
            components?.Dispose();
        }
        base.Dispose(disposing);
    }

    private void InitializeComponent()
    {
        components = new System.ComponentModel.Container();
        logBox = new TextBox
        {
            Multiline = true,
            ReadOnly = true,
            ScrollBars = ScrollBars.Vertical,
            BackColor = Color.FromArgb(10, 18, 32),
            ForeColor = Color.FromArgb(214, 224, 240),
            BorderStyle = BorderStyle.None,
            Font = new Font("Consolas", 9F, FontStyle.Regular),
            Visible = false
        };

        SuspendLayout();
        AutoScaleMode = AutoScaleMode.None;
        BackColor = Color.FromArgb(8, 17, 31);
        ForeColor = Color.White;
        ClientSize = new Size(860, 444);
        MinimumSize = new Size(740, 400);
        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.CenterScreen;
        Text = "Mobile Mouse";
        DoubleBuffered = true;
        Controls.Add(logBox);
        ResumeLayout(false);
    }
}
