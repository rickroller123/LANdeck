# Requires Administrator privileges.
# Installs LanDeckAgent.exe, opens TCP 8443 on Private LAN only, creates Start Menu shortcuts,
# and enables always-on persistence across reboots.
param(
    [ValidateSet("logon", "service", "none")]
    [string]$Mode = "logon",
    [int]$Port = 8443
)

$ErrorActionPreference = "Stop"

# Auto-elevate if not running as Admin
$principal = New-Object Security.Principal.WindowsPrincipal([Security.Principal.WindowsIdentity]::GetCurrent())
if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    Start-Process powershell.exe -Verb RunAs -ArgumentList "-ExecutionPolicy Bypass -File `"$PSCommandPath`" -Mode $Mode -Port $Port"
    exit
}

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$sourceExe = Join-Path $scriptDir "LanDeckAgent.exe"
if (-not (Test-Path $sourceExe)) {
    throw "LanDeckAgent.exe not found next to install-landeck.ps1"
}

$installDir = "C:\Program Files\LanDeck"
$targetExe = Join-Path $installDir "LanDeckAgent.exe"

Write-Host "Installing LanDeck TLS Agent to $installDir..." -ForegroundColor Cyan
New-Item -ItemType Directory -Force -Path $installDir | Out-Null

# Stop any previous instance so we can overwrite cleanly
Get-Process -Name "LanDeckAgent" -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
& sc.exe stop LanDeckAgent 2>$null | Out-Null
Copy-Item -Force $sourceExe $targetExe

# Private-LAN-only firewall rule (never opens Public Wi-Fi)
Write-Host "Configuring Windows Firewall (Private LAN TCP $Port)..." -ForegroundColor Cyan
& netsh.exe advfirewall firewall delete rule name="LanDeck TLS Agent (Private LAN)" 2>$null | Out-Null
& netsh.exe advfirewall firewall add rule name="LanDeck TLS Agent (Private LAN)" dir=in action=allow protocol=TCP localport=$Port profile=private | Out-Null

# Start Menu shortcuts
$menuDir = "C:\ProgramData\Microsoft\Windows\Start Menu\Programs\LanDeck"
New-Item -ItemType Directory -Force -Path $menuDir | Out-Null
$shell = New-Object -ComObject WScript.Shell
$shortcuts = @(
    @{ Name = "LanDeck - Show Pairing QR.lnk"; Args = "--show-qr --port $Port" },
    @{ Name = "Enable Always-On (Desktop Input).lnk"; Args = "--install-logon-task --port $Port" },
    @{ Name = "Enable Always-On (Boot Service).lnk"; Args = "--install-service --port $Port" },
    @{ Name = "Disable Always-On.lnk"; Args = "--remove-autostart" }
)
foreach ($sc in $shortcuts) {
    $lnk = $shell.CreateShortcut((Join-Path $menuDir $sc.Name))
    $lnk.TargetPath = $targetExe
    $lnk.Arguments = $sc.Args
    $lnk.WorkingDirectory = $installDir
    $lnk.Save()
}

# Reboot persistence
& $targetExe --remove-autostart 2>$null | Out-Null
if ($Mode -eq "logon") {
    Write-Host "Enabling always-on Logon Task (full trackpad/keyboard after every reboot)..." -ForegroundColor Green
    & $targetExe --install-logon-task --port $Port
} elseif ($Mode -eq "service") {
    Write-Host "Enabling always-on Windows Boot Service (runs before login)..." -ForegroundColor Green
    & $targetExe --install-service --port $Port
}

Write-Host "`nDone! Launching pairing QR page..." -ForegroundColor Green
Start-Process $targetExe -ArgumentList "--show-qr --port $Port"
