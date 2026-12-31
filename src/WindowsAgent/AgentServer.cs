using System.Diagnostics;
using System.Net;
using System.Net.Sockets;
using System.Text;
using System.Text.Json;

namespace WindowsAgent;

internal sealed class AgentServer
{
    public const int Port = 5354;
    public event Action<string>? Log;
    public event Action? StatsChanged;

    private UdpClient? udp;
    private CancellationTokenSource? cancellation;
    private readonly JsonSerializerOptions jsonOptions = new() { PropertyNameCaseInsensitive = true };
    private IPEndPoint? client;
    private long lastPacketTicks;
    private long disconnectCooldownUntilTicks;
    private string? disconnectedAddress;

    public string LocalAddress { get; private set; } = "127.0.0.1";
    public int LatencyMilliseconds { get; private set; } = -1;
    public bool IsListening => udp != null;
    public bool ClientConnected => client != null &&
        Stopwatch.GetElapsedTime(lastPacketTicks) < TimeSpan.FromSeconds(10);
    public string ClientAddress => ClientConnected ? client!.Address.ToString() : string.Empty;
    public string ClientDeviceName { get; private set; } = string.Empty;
    public string LastCommand { get; private set; } = "No commands received";

    public void Start()
    {
        if (udp != null)
            return;

        try
        {
            var host = Dns.GetHostEntry(Dns.GetHostName());
            LocalAddress = host.AddressList.FirstOrDefault(a =>
                a.AddressFamily == AddressFamily.InterNetwork && !IPAddress.IsLoopback(a))?.ToString() ?? "127.0.0.1";

            udp = new UdpClient(new IPEndPoint(IPAddress.Any, Port));
            udp.EnableBroadcast = true;
            cancellation = new CancellationTokenSource();
            _ = ReceiveLoop(cancellation.Token);
            Log?.Invoke($"Discovery endpoint ready at {LocalAddress}:{Port}");
            StatsChanged?.Invoke();
        }
        catch (Exception ex)
        {
            Log?.Invoke($"Failed to start: {ex.Message}");
        }
    }

    public void Stop()
    {
        if (client != null)
        {
            try { Send("DISCONNECT", new { reason = "stopped" }); } catch { }
        }
        cancellation?.Cancel();
        udp?.Close();
        udp = null;
        client = null;
        ClientDeviceName = string.Empty;
        LatencyMilliseconds = -1;
        StatsChanged?.Invoke();
    }

    public void DisconnectClient()
    {
        if (client == null)
            return;

        disconnectedAddress = client.Address.ToString();
        disconnectCooldownUntilTicks = Stopwatch.GetTimestamp() + Stopwatch.Frequency * 5;
        try { Send("DISCONNECT", new { reason = "user" }); } catch { }
        Log?.Invoke($"Disconnected {(!string.IsNullOrWhiteSpace(ClientDeviceName) ? ClientDeviceName : disconnectedAddress)}");
        client = null;
        ClientDeviceName = string.Empty;
        LatencyMilliseconds = -1;
        StatsChanged?.Invoke();
    }

    private async Task ReceiveLoop(CancellationToken token)
    {
        while (!token.IsCancellationRequested && udp != null)
        {
            try
            {
                var result = await udp.ReceiveAsync(token);
                var message = Encoding.UTF8.GetString(result.Buffer);
                var remoteIp = result.RemoteEndPoint.Address.ToString();
                if (message != "DISCOVER" &&
                    disconnectedAddress == remoteIp &&
                    Stopwatch.GetTimestamp() < disconnectCooldownUntilTicks)
                {
                    continue;
                }
                if (message == "DISCOVER")
                {
                    disconnectedAddress = null;
                }

                client = result.RemoteEndPoint;
                lastPacketTicks = Stopwatch.GetTimestamp();
                ProcessMessage(message);
                StatsChanged?.Invoke();
            }
            catch (OperationCanceledException) { }
            catch (ObjectDisposedException) { }
            catch (Exception ex)
            {
                Log?.Invoke($"Receive error: {ex.Message}");
            }
        }
    }

    private void ProcessMessage(string message)
    {
        if (message == "DISCOVER")
        {
            Send("DISCOVER_RESPONSE", new { name = Environment.MachineName, port = Port });
            return;
        }

        var command = JsonSerializer.Deserialize<Command>(message, jsonOptions);
        if (command == null)
            return;

        if (!string.IsNullOrWhiteSpace(command.DeviceName))
            ClientDeviceName = command.DeviceName.Trim();

        if (command.Type == "PING")
        {
            Send("PONG", new { command.Seq, sentAt = command.SentAt });
            LatencyMilliseconds = command.RttMs >= 0
                ? command.RttMs
                : Math.Max(0, (int)(DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() - command.SentAt));
            return;
        }

        switch (command.Type)
        {
            case "MOVE":
                NativeInput.Move((int)command.Dx, (int)command.Dy);
                break;
            case "LEFT_DOWN":
                LastCommand = "LEFT_DOWN";
                Log?.Invoke("Received LEFT_DOWN");
                NativeInput.Mouse(MouseButton.Left, true);
                break;
            case "LEFT_UP": NativeInput.Mouse(MouseButton.Left, false); break;
            case "RIGHT_DOWN":
                LastCommand = "RIGHT_DOWN";
                Log?.Invoke("Received RIGHT_DOWN");
                NativeInput.Mouse(MouseButton.Right, true);
                break;
            case "RIGHT_UP": NativeInput.Mouse(MouseButton.Right, false); break;
            case "SCROLL":
                NativeInput.Scroll((int)command.Dy);
                break;
            case "KEY_DOWN":
                NativeInput.Key((ushort)command.KeyCode, true);
                break;
            case "KEY_UP":
                NativeInput.Key((ushort)command.KeyCode, false);
                break;
            case "TEXT":
                NativeInput.Text(command.Text);
                break;
        }
    }

    private void Send(string type, object payload)
    {
        if (udp == null || client == null)
            return;
        var envelope = JsonSerializer.Serialize(new { type, payload });
        udp.Send(Encoding.UTF8.GetBytes(envelope), client);
    }

    private sealed class Command
    {
        public string Type { get; set; } = "";
        public int Dx { get; set; }
        public int Dy { get; set; }
        public int KeyCode { get; set; }
        public string Text { get; set; } = "";
        public long Seq { get; set; }
        public long SentAt { get; set; }
        public string? DeviceName { get; set; }
        public int RttMs { get; set; } = -1;
    }
}
