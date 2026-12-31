#define AppName "Mobile Mouse"
#define AppVersion "1.2"
#define AppPublisher "Imran"
#define AppExeName "WindowsAgent.exe"

[Setup]
AppId={{D54B2F1B-1A08-4D7F-B6E4-7E8A69D9F4C1}
AppName={#AppName}
AppVersion={#AppVersion}
AppPublisher={#AppPublisher}
DefaultDirName={autopf}\Mobile Mouse
DefaultGroupName={#AppName}
OutputDir=..\docs\downloads
OutputBaseFilename=MobileMouse-Setup
SetupIconFile=..\icon-pack\windows_app.ico
Compression=lzma
SolidCompression=yes
PrivilegesRequired=lowest

[Files]
Source: "..\publish\WindowsAgent\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs

[Icons]
Name: "{autoprograms}\{#AppName}"; Filename: "{app}\{#AppExeName}"
Name: "{autodesktop}\{#AppName}"; Filename: "{app}\{#AppExeName}"

[Run]
Filename: "{app}\{#AppExeName}"; Description: "Launch {#AppName}"; Flags: nowait postinstall skipifsilent

[Registry]
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: string; ValueName: "{#AppName}"; ValueData: """{app}\{#AppExeName}"""; Flags: uninsdeletevalue
