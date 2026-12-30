//go:build !windows

package main

import "fmt"

func moveMouseRelative(_, _ int)        {}
func moveAndClickAbsolute(_, _ int, _ string) {}
func captureScreenJPEG(_ int, _ float64) ([]byte, int, int, int, int, error) {
	return nil, 0, 0, 0, 0, fmt.Errorf("screen capture is only supported on Windows")
}
func clickMouse(_ string)               {}
func scrollMouse(_ int)                 {}
func typeText(_ string)                 {}
func sendKeyCombo(_ []string)           {}
func sendMediaAction(_ string)          {}
func sendPowerAction(_ string)          {}
func openBrowser(_ string)              {}
func runAsWindowsService(_ *AgentConfig) error {
	return fmt.Errorf("Windows service mode is only supported on Windows")
}
func installBootService(_ int) error {
	return fmt.Errorf("Windows boot service installer is only supported on Windows")
}
func installLogonTask(_ int) error {
	return fmt.Errorf("Windows logon task installer is only supported on Windows")
}
func removeAutostart() {}
func autostartStatusLabel() string {
	return "Manual (Windows-only autostart options)"
}
