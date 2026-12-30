//go:build windows

package main

import (
	"context"
	"fmt"
	"os"
	"os/exec"
	"time"

	"golang.org/x/sys/windows/svc"
)

type lanDeckService struct {
	cfg *AgentConfig
}

func (m *lanDeckService) Execute(_ []string, req <-chan svc.ChangeRequest, status chan<- svc.Status) (bool, uint32) {
	const accepted = svc.AcceptStop | svc.AcceptShutdown
	status <- svc.Status{State: svc.StartPending}

	srv, err := m.cfg.newTLSServer()
	if err != nil {
		return false, 1
	}
	go func() {
		_ = srv.ListenAndServeTLS("", "")
	}()
	status <- svc.Status{State: svc.Running, Accepts: accepted}

	for r := range req {
		switch r.Cmd {
		case svc.Interrogate:
			status <- r.CurrentStatus
		case svc.Stop, svc.Shutdown:
			status <- svc.Status{State: svc.StopPending}
			ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
			_ = srv.Shutdown(ctx)
			cancel()
			return false, 0
		}
	}
	return false, 0
}

func runAsWindowsService(cfg *AgentConfig) error {
	return svc.Run(serviceName, &lanDeckService{cfg: cfg})
}

func installBootService(port int) error {
	exe, err := os.Executable()
	if err != nil {
		return err
	}
	binPath := fmt.Sprintf("\"%s\" --service --port %d", exe, port)
	_ = exec.Command("sc.exe", "stop", serviceName).Run()
	_ = exec.Command("sc.exe", "delete", serviceName).Run()

	if out, err := exec.Command("sc.exe", "create", serviceName,
		"binPath=", binPath,
		"start=", "auto",
		"DisplayName=", "LanDeck TLS Remote Agent (Boot Service)",
	).CombinedOutput(); err != nil {
		return fmt.Errorf("%w: %s", err, string(out))
	}
	// Automatically restart service after 5s if it ever exits unexpectedly
	_ = exec.Command("sc.exe", "failure", serviceName, "reset=", "86400", "actions=", "restart/5000/restart/5000/restart/5000").Run()
	_ = exec.Command("sc.exe", "start", serviceName).Run()
	return nil
}

func installLogonTask(port int) error {
	exe, err := os.Executable()
	if err != nil {
		return err
	}
	cmd := fmt.Sprintf("\"%s\" --port %d", exe, port)
	out, err := exec.Command("schtasks.exe", "/Create", "/F",
		"/TN", "\\LanDeck\\LanDeckAgent",
		"/SC", "ONLOGON",
		"/RL", "HIGHEST",
		"/TR", cmd,
	).CombinedOutput()
	if err != nil {
		return fmt.Errorf("%w: %s", err, string(out))
	}
	return nil
}

func removeAutostart() {
	_ = exec.Command("sc.exe", "stop", serviceName).Run()
	_ = exec.Command("sc.exe", "delete", serviceName).Run()
	_ = exec.Command("schtasks.exe", "/Delete", "/F", "/TN", "\\LanDeck\\LanDeckAgent").Run()
}

func autostartStatusLabel() string {
	if err := exec.Command("sc.exe", "query", serviceName).Run(); err == nil {
		return "Windows Boot Service (Active before login)"
	}
	if err := exec.Command("schtasks.exe", "/Query", "/TN", "\\LanDeck\\LanDeckAgent").Run(); err == nil {
		return "Logon Task (Starts on every reboot/login with full input)"
	}
	return "Manual (Not set to auto-start)"
}
