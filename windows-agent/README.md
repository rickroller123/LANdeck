# LanDeck Windows Native Agent & MSI Installer

Zero-Python, standalone TLS remote PC agent with built-in QR code pairing and **always-on reboot persistence**.

## Build `LanDeckSetup.msi` automatically (GitHub Actions)
1. Push this project to GitHub.
2. Open the **Actions** tab and run **Build Windows MSI Installer**.
3. Download **`LanDeckSetup-Windows-x64`** to get `LanDeckSetup.msi` (and standalone `LanDeckAgent.exe`).

## Installing on Windows (Always Active After Reboot)
By default, `LanDeckSetup.msi` sets up:
- **Private LAN-only Windows Defender Firewall rule** (TCP port `8443`, never Public Wi-Fi)
- **Self-signed ECDSA P-256 TLS cert** + paired device tokens stored in `%ProgramData%\LanDeck\`
- **Always-On Reboot Persistence (`ALWAYS_ON_REBOOT=1`)**

### Two reboot modes
Windows isolates pre-login Services (Session 0) from interactive mouse/keyboard input, so choose whichever fits your setup:

1. **Interactive Desktop Input (Default — `AUTOSTART_MODE=logon`)**
   ```powershell
   msiexec /i LanDeckSetup.msi ALWAYS_ON_REBOOT=1 AUTOSTART_MODE=logon
   ```
   Starts automatically after **every reboot and login** with full trackpad, keyboard, media, and power control.

2. **Always-On Boot Service (Before Login — `AUTOSTART_MODE=service`)**
   ```powershell
   msiexec /i LanDeckSetup.msi ALWAYS_ON_REBOOT=1 AUTOSTART_MODE=service
   ```
   Runs as a Windows Service immediately on boot **even before signing in**, with automatic crash recovery (`restart/5000`). Best for headless status checks and power commands.

3. **Disable Autostart**
   Use the Start Menu shortcut **Disable Always-On After Reboot**, or pass `ALWAYS_ON_REBOOT=0` during install.

## Pairing in 1 Second (QR Code)
Run **Start Menu → LanDeck → LanDeck — Show Pairing QR** to open the local-only pairing page (`https://127.0.0.1:8443/pair`), then tap **Pair PC → Scan Pairing QR Code** in the LanDeck Android app.

> **SmartScreen note:** Because personal builds are unsigned, Windows may display *"Windows protected your PC"*. Click **More info → Run anyway**, or code-sign `LanDeckSetup.msi` with your own Authenticode certificate.
