//go:build !windows

package main

import "fmt"

type MonitorInfo struct {
	Index   int    `json:"index"`
	Name    string `json:"name"`
	X       int    `json:"x"`
	Y       int    `json:"y"`
	Width   int    `json:"width"`
	Height  int    `json:"height"`
	Primary bool   `json:"primary"`
}

type CaptureResult struct {
	JPEG         []byte
	Unchanged    bool
	ETag         string
	MonitorIndex int
	MonitorX     int
	MonitorY     int
	Width        int
	Height       int
	CursorX      int
	CursorY      int
}

func moveMouseRelative(_, _ int)        {}
func moveAndClickAbsolute(_, _ int, _ string) {}
func mouseButtonEvent(_ string, _ bool) {}
func listMonitors() []MonitorInfo       { return nil }
func captureScreenJPEG(_ int, _ float64, _ int, _ string) (*CaptureResult, error) {
	return nil, fmt.Errorf("screen capture is only supported on Windows")
}
func getClipboardText() (string, error) {
	return "", fmt.Errorf("clipboard sync is only supported on Windows")
}
func setClipboardText(_ string) error {
	return fmt.Errorf("clipboard sync is only supported on Windows")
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
