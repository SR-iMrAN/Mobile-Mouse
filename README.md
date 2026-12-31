# Mobile Mouse

Mobile Mouse is a local-network Android-to-Windows mouse and keyboard controller. It uses UDP port `5354` and does not require an internet server or account.

## Repository layout

- `android/`: Android Compose controller.
- `src/WindowsAgent/`: Windows desktop agent.

## Requirements

- Windows 10/11 with .NET 8 Desktop Runtime.
- Android 8.0 (API 26) or newer.
- Phone and PC on the same local Wi-Fi network.

## Build

### Windows agent

```powershell
dotnet build src\WindowsAgent\WindowsAgent.csproj -c Release
```

Run `src\WindowsAgent\bin\Release\net8.0-windows\WindowsAgent.exe`.

### Android app

Open the project in Android Studio or run:

```powershell
.\gradlew.bat assembleDebug
```

The APK is written to `android\build\outputs\apk\debug\android-debug.apk`.

## Use

1. Start the Windows agent.
2. Allow local-network access if Windows Firewall asks.
3. Open the Android app and keep it on the same Wi-Fi network.
4. The app broadcasts a discovery packet on UDP 5354 and connects to the first agent that responds.
5. Use Mouse, Type, or Keyboard mode.

## Protocol

Messages are UTF-8 JSON datagrams. High-frequency movement and scroll commands use UDP. The agent accepts `MOVE`, `SCROLL`, `LEFT_DOWN`, `LEFT_UP`, `RIGHT_DOWN`, `RIGHT_UP`, `KEY_DOWN`, `KEY_UP`, `TEXT`, and `PING`.

## Security and limitations

- This first implementation trusts devices that can reach UDP port 5353 and is intended for a private LAN.
- It does not yet implement QR pairing, authenticated pairing, secure credential storage, Bluetooth fallback, or lock-screen input.
- Android native text entry sends Unicode text, while physical-key mode sends Windows virtual-key codes.
- Windows secure desktop/input protection prevents ordinary `SendInput` events from reaching the login screen.

## Troubleshooting

- If no agent is found, verify both devices are on the same Wi-Fi and subnet.
- Permit the Windows agent through the firewall for private networks.
- UDP broadcast discovery may be blocked by guest Wi-Fi or AP isolation.
- If movement is missing, check that the agent is running and port 5354 is not blocked.
- Restart the Android app after changing Wi-Fi networks.

## Validation performed

- Windows agent release build: succeeded.
- Android debug APK build: succeeded.
- Native hardware input and latency tests were not possible in this environment and must be performed on a phone and Windows PC before release.
