$ErrorActionPreference = "SilentlyContinue"
$principal = New-Object Security.Principal.WindowsPrincipal([Security.Principal.WindowsIdentity]::GetCurrent())
if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    Start-Process powershell.exe -Verb RunAs -ArgumentList "-ExecutionPolicy Bypass -File `"$PSCommandPath`""
    exit
}

$targetExe = "C:\Program Files\LanDeck\LanDeckAgent.exe"
if (Test-Path $targetExe) { & $targetExe --remove-autostart }
Get-Process -Name "LanDeckAgent" | Stop-Process -Force
& netsh.exe advfirewall firewall delete rule name="LanDeck TLS Agent (Private LAN)" | Out-Null
Remove-Item -Recurse -Force "C:\ProgramData\Microsoft\Windows\Start Menu\Programs\LanDeck"
Remove-Item -Recurse -Force "C:\Program Files\LanDeck"
Write-Host "LanDeck TLS Agent uninstalled cleanly." -ForegroundColor Green
