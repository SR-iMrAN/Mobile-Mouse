using System.Diagnostics;
using System.Net.Http;
using System.Reflection;
using System.Text.Json;

namespace WindowsAgent;

internal static class Updater
{
    private const string ManifestUrl =
        "https://sr-imran.github.io/Mobile-Mouse/update.json";

    public static async Task CheckAndUpdateAsync()
    {
        using var client = new HttpClient { Timeout = TimeSpan.FromSeconds(15) };
        var json = await client.GetStringAsync(ManifestUrl);
        using var document = JsonDocument.Parse(json);
        var root = document.RootElement;
        var remoteVersion = Version.Parse(root.GetProperty("windowsVersion").GetString()!);
        var localVersion = Assembly.GetExecutingAssembly().GetName().Version ?? new Version(1, 0, 0);
        if (remoteVersion <= localVersion)
            return;

        var installerUrl = root.GetProperty("windowsInstallerUrl").GetString()!;
        var installerPath = Path.Combine(Path.GetTempPath(), "MobileMouse-Setup.exe");
        await using (var stream = await client.GetStreamAsync(installerUrl))
        await using (var file = File.Create(installerPath))
            await stream.CopyToAsync(file);

        Process.Start(new ProcessStartInfo(installerPath)
        {
            UseShellExecute = true,
            Arguments = "/VERYSILENT /SUPPRESSMSGBOXES /NORESTART"
        });
        Environment.Exit(0);
    }
}
