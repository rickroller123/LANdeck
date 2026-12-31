package main

import (
	"crypto/ecdsa"
	"crypto/elliptic"
	"crypto/hmac"
	"crypto/rand"
	"crypto/sha256"
	"crypto/tls"
	"crypto/x509"
	"crypto/x509/pkix"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"encoding/pem"
	"flag"
	"fmt"
	"html/template"
	"log"
	"math/big"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
	"sync"
	"time"

	qrcode "github.com/skip2/go-qrcode"
)

const (
	defaultPort = 8443
	serviceName = "LanDeckAgent"
)

type AgentConfig struct {
	stateDir    string
	certPath    string
	keyPath     string
	tokensPath  string
	fingerprint string
	pairPIN     string
	port        int
	mu          sync.RWMutex
	tokens      map[string]struct{}
}

type QrPayload struct {
	Version int    `json:"v"`
	Name    string `json:"name"`
	Host    string `json:"host"`
	Port    int    `json:"port"`
	SHA256  string `json:"sha256"`
	PIN     string `json:"pin"`
	MAC     string `json:"mac,omitempty"`
	OS      string `json:"os"`
}

func resolveStateDir() string {
	if runtime.GOOS == "windows" {
		if pd := os.Getenv("ProgramData"); pd != "" {
			return filepath.Join(pd, "LanDeck")
		}
	}
	home, err := os.UserHomeDir()
	if err != nil {
		return ".landeck"
	}
	return filepath.Join(home, ".landeck")
}

func generatePIN() string {
	n, err := rand.Int(rand.Reader, big.NewInt(1_000_000))
	if err != nil {
		return "000000"
	}
	return fmt.Sprintf("%06d", n.Int64())
}

func newAgentConfig(port int) (*AgentConfig, error) {
	dir := resolveStateDir()
	if err := os.MkdirAll(dir, 0o700); err != nil {
		return nil, err
	}
	cfg := &AgentConfig{
		stateDir:   dir,
		certPath:   filepath.Join(dir, "agent_cert.pem"),
		keyPath:    filepath.Join(dir, "agent_key.pem"),
		tokensPath: filepath.Join(dir, "tokens.json"),
		pairPIN:    generatePIN(),
		port:       port,
		tokens:     make(map[string]struct{}),
	}
	fp, err := cfg.ensureCert()
	if err != nil {
		return nil, err
	}
	cfg.fingerprint = fp
	cfg.loadTokens()
	return cfg, nil
}

func (c *AgentConfig) ensureCert() (string, error) {
	if _, err := os.Stat(c.certPath); os.IsNotExist(err) {
		priv, err := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
		if err != nil {
			return "", err
		}
		serial, err := rand.Int(rand.Reader, new(big.Int).Lsh(big.NewInt(1), 128))
		if err != nil {
			return "", err
		}
		host, _ := os.Hostname()
		tmpl := x509.Certificate{
			SerialNumber: serial,
			Subject:      pkix.Name{CommonName: host, Organization: []string{"LanDeck Local Agent"}},
			NotBefore:    time.Now().Add(-5 * time.Minute),
			NotAfter:     time.Now().Add(10 * 365 * 24 * time.Hour),
			KeyUsage:     x509.KeyUsageKeyEncipherment | x509.KeyUsageDigitalSignature,
			ExtKeyUsage:  []x509.ExtKeyUsage{x509.ExtKeyUsageServerAuth},
		}
		der, err := x509.CreateCertificate(rand.Reader, &tmpl, &tmpl, &priv.PublicKey, priv)
		if err != nil {
			return "", err
		}
		certOut, err := os.Create(c.certPath)
		if err != nil {
			return "", err
		}
		if err := pem.Encode(certOut, &pem.Block{Type: "CERTIFICATE", Bytes: der}); err != nil {
			certOut.Close()
			return "", err
		}
		certOut.Close()

		keyBytes, err := x509.MarshalECPrivateKey(priv)
		if err != nil {
			return "", err
		}
		keyOut, err := os.OpenFile(c.keyPath, os.O_WRONLY|os.O_CREATE|os.O_TRUNC, 0o600)
		if err != nil {
			return "", err
		}
		if err := pem.Encode(keyOut, &pem.Block{Type: "EC PRIVATE KEY", Bytes: keyBytes}); err != nil {
			keyOut.Close()
			return "", err
		}
		keyOut.Close()
	}

	raw, err := os.ReadFile(c.certPath)
	if err != nil {
		return "", err
	}
	block, _ := pem.Decode(raw)
	if block == nil {
		return "", fmt.Errorf("failed to decode PEM certificate")
	}
	sum := sha256.Sum256(block.Bytes)
	hexUpper := strings.ToUpper(hex.EncodeToString(sum[:]))
	var parts []string
	for i := 0; i < len(hexUpper); i += 2 {
		parts = append(parts, hexUpper[i:i+2])
	}
	return strings.Join(parts, ":"), nil
}

func (c *AgentConfig) loadTokens() {
	raw, err := os.ReadFile(c.tokensPath)
	if err != nil {
		return
	}
	var list []string
	if err := json.Unmarshal(raw, &list); err != nil {
		return
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	for _, t := range list {
		if t != "" {
			c.tokens[t] = struct{}{}
		}
	}
}

func (c *AgentConfig) addToken(tok string) error {
	c.mu.Lock()
	c.tokens[tok] = struct{}{}
	list := make([]string, 0, len(c.tokens))
	for t := range c.tokens {
		list = append(list, t)
	}
	c.mu.Unlock()
	raw, err := json.Marshal(list)
	if err != nil {
		return err
	}
	return os.WriteFile(c.tokensPath, raw, 0o600)
}

func (c *AgentConfig) isAuthorized(r *http.Request) bool {
	auth := r.Header.Get("Authorization")
	if !strings.HasPrefix(auth, "Bearer ") {
		return false
	}
	tok := strings.TrimSpace(strings.TrimPrefix(auth, "Bearer "))
	c.mu.RLock()
	defer c.mu.RUnlock()
	for saved := range c.tokens {
		if hmac.Equal([]byte(tok), []byte(saved)) {
			return true
		}
	}
	return false
}

func detectLocalIPAndMAC() (string, string) {
	ip := "127.0.0.1"
	mac := ""
	conn, err := net.Dial("udp4", "192.0.2.1:80")
	if err == nil {
		if ua, ok := conn.LocalAddr().(*net.UDPAddr); ok {
			ip = ua.IP.String()
		}
		conn.Close()
	}
	ifaces, err := net.Interfaces()
	if err == nil {
		for _, iface := range ifaces {
			if iface.Flags&net.FlagUp == 0 || iface.Flags&net.FlagLoopback != 0 {
				continue
			}
			addrs, _ := iface.Addrs()
			for _, a := range addrs {
				if ipNet, ok := a.(*net.IPNet); ok && ipNet.IP.String() == ip {
					if len(iface.HardwareAddr) == 6 {
						mac = strings.ToUpper(iface.HardwareAddr.String())
					}
					return ip, mac
				}
			}
		}
	}
	return ip, mac
}

func (c *AgentConfig) buildQrPayload() QrPayload {
	host, _ := os.Hostname()
	ip, mac := detectLocalIPAndMAC()
	osLabel := "WINDOWS"
	switch runtime.GOOS {
	case "darwin":
		osLabel = "MACOS"
	case "linux":
		osLabel = "LINUX"
	}
	return QrPayload{
		Version: 1,
		Name:    host,
		Host:    ip,
		Port:    c.port,
		SHA256:  strings.ReplaceAll(c.fingerprint, ":", ""),
		PIN:     c.pairPIN,
		MAC:     mac,
		OS:      osLabel,
	}
}

func isLoopbackRequest(r *http.Request) bool {
	host, _, err := net.SplitHostPort(r.RemoteAddr)
	if err != nil {
		return false
	}
	ip := net.ParseIP(host)
	return ip != nil && ip.IsLoopback()
}

var pairPageTmpl = template.Must(template.New("pair").Parse(`<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<title>LanDeck Pairing</title>
<style>
  body { background:#0B0F14; color:#F1F5F9; font-family:Segoe UI,system-ui,sans-serif; display:flex; align-items:center; justify-content:center; min-height:100vh; margin:0; }
  .card { background:#121821; border:1px solid #263242; border-radius:20px; padding:28px; max-width:440px; text-align:center; }
  img { background:#fff; padding:12px; border-radius:14px; width:240px; height:240px; }
  code { display:block; background:#0B0F14; border:1px solid #263242; border-radius:10px; padding:10px; margin:8px 0; font-size:12px; word-break:break-all; color:#2DD4BF; }
  .pin { font-size:32px; letter-spacing:8px; font-weight:700; color:#34D399; margin:12px 0; }
  .muted { color:#94A3B8; font-size:13px; }
</style>
</head>
<body>
  <div class="card">
    <h2>Pair with LanDeck</h2>
    <p class="muted">Open LanDeck on Android → Pair PC → Scan Pairing QR Code</p>
    <img src="data:image/png;base64,{{.QRBase64}}" alt="Pairing QR Code" />
    <div class="pin">{{.PIN}}</div>
    <p class="muted">Host: {{.Host}}:{{.Port}} {{if .MAC}}· WoL MAC: {{.MAC}}{{end}}</p>
    <code>{{.Fingerprint}}</code>
    <p class="muted">Always-on reboot persistence: {{.AutostartStatus}}</p>
  </div>
</body>
</html>`))

func writeJSON(w http.ResponseWriter, code int, v any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(code)
	_ = json.NewEncoder(w).Encode(v)
}

func (c *AgentConfig) buildMux() http.Handler {
	mux := http.NewServeMux()

	// Local-only browser QR pairing page (never exposed to remote LAN clients)
	mux.HandleFunc("/pair", func(w http.ResponseWriter, r *http.Request) {
		if !isLoopbackRequest(r) {
			http.Error(w, "Open /pair directly on this PC (127.0.0.1)", http.StatusForbidden)
			return
		}
		payload := c.buildQrPayload()
		raw, _ := json.Marshal(payload)
		png, err := qrcode.Encode(string(raw), qrcode.Medium, 320)
		if err != nil {
			http.Error(w, "QR generation failed", http.StatusInternalServerError)
			return
		}
		data := struct {
			QRBase64        string
			PIN             string
			Host            string
			Port            int
			MAC             string
			Fingerprint     string
			AutostartStatus string
		}{
			QRBase64:        base64.StdEncoding.EncodeToString(png),
			PIN:             c.pairPIN,
			Host:            payload.Host,
			Port:            payload.Port,
			MAC:             payload.MAC,
			Fingerprint:     c.fingerprint,
			AutostartStatus: autostartStatusLabel(),
		}
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		_ = pairPageTmpl.Execute(w, data)
	})

	mux.HandleFunc("/api/v1/pair", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]string{"error": "method_not_allowed"})
			return
		}
		var req struct {
			PIN        string `json:"pin"`
			DeviceName string `json:"device_name"`
		}
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 4096)).Decode(&req); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]string{"error": "invalid_json"})
			return
		}
		if !hmac.Equal([]byte(strings.TrimSpace(req.PIN)), []byte(c.pairPIN)) {
			writeJSON(w, http.StatusForbidden, map[string]string{"error": "invalid_pin"})
			return
		}
		rawTok := make([]byte, 32)
		if _, err := rand.Read(rawTok); err != nil {
			writeJSON(w, http.StatusInternalServerError, map[string]string{"error": "rng_failed"})
			return
		}
		tok := base64.RawURLEncoding.EncodeToString(rawTok)
		if err := c.addToken(tok); err != nil {
			writeJSON(w, http.StatusInternalServerError, map[string]string{"error": "persist_failed"})
			return
		}
		// Rotate PIN after each successful pairing for defense in depth
		c.pairPIN = generatePIN()
		host, _ := os.Hostname()
		writeJSON(w, http.StatusOK, map[string]any{"token": tok, "hostname": host})
	})

	mux.HandleFunc("/api/v1/status", func(w http.ResponseWriter, r *http.Request) {
		if !c.isAuthorized(r) {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized"})
			return
		}
		host, _ := os.Hostname()
		writeJSON(w, http.StatusOK, map[string]any{
			"hostname": host,
			"os":       runtime.GOOS,
		})
	})

	mux.HandleFunc("/api/v1/mouse/move", func(w http.ResponseWriter, r *http.Request) {
		if !c.isAuthorized(r) {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized"})
			return
		}
		var req struct {
			DX int `json:"dx"`
			DY int `json:"dy"`
		}
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 2048)).Decode(&req); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]string{"error": "invalid_json"})
			return
		}
		moveMouseRelative(req.DX, req.DY)
		writeJSON(w, http.StatusOK, map[string]bool{"ok": true})
	})

	mux.HandleFunc("/api/v1/mouse/click", func(w http.ResponseWriter, r *http.Request) {
		if !c.isAuthorized(r) {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized"})
			return
		}
		var req struct {
			Button string `json:"button"`
		}
		_ = json.NewDecoder(http.MaxBytesReader(w, r.Body, 2048)).Decode(&req)
		clickMouse(req.Button)
		writeJSON(w, http.StatusOK, map[string]bool{"ok": true})
	})

	mux.HandleFunc("/api/v1/mouse/scroll", func(w http.ResponseWriter, r *http.Request) {
		if !c.isAuthorized(r) {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized"})
			return
		}
		var req struct {
			DY int `json:"dy"`
		}
		_ = json.NewDecoder(http.MaxBytesReader(w, r.Body, 2048)).Decode(&req)
		scrollMouse(req.DY)
		writeJSON(w, http.StatusOK, map[string]bool{"ok": true})
	})

	mux.HandleFunc("/api/v1/keyboard/text", func(w http.ResponseWriter, r *http.Request) {
		if !c.isAuthorized(r) {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized"})
			return
		}
		var req struct {
			Text string `json:"text"`
		}
		_ = json.NewDecoder(http.MaxBytesReader(w, r.Body, 16384)).Decode(&req)
		typeText(req.Text)
		writeJSON(w, http.StatusOK, map[string]bool{"ok": true})
	})

	mux.HandleFunc("/api/v1/keyboard/key", func(w http.ResponseWriter, r *http.Request) {
		if !c.isAuthorized(r) {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized"})
			return
		}
		var req struct {
			Keys []string `json:"keys"`
		}
		_ = json.NewDecoder(http.MaxBytesReader(w, r.Body, 4096)).Decode(&req)
		sendKeyCombo(req.Keys)
		writeJSON(w, http.StatusOK, map[string]bool{"ok": true})
	})

	mux.HandleFunc("/api/v1/media", func(w http.ResponseWriter, r *http.Request) {
		if !c.isAuthorized(r) {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized"})
			return
		}
		var req struct {
			Action string `json:"action"`
		}
		_ = json.NewDecoder(http.MaxBytesReader(w, r.Body, 2048)).Decode(&req)
		sendMediaAction(req.Action)
		writeJSON(w, http.StatusOK, map[string]bool{"ok": true})
	})

	mux.HandleFunc("/api/v1/monitors", func(w http.ResponseWriter, r *http.Request) {
		if !c.isAuthorized(r) {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized"})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"monitors": listMonitors()})
	})

	mux.HandleFunc("/api/v1/screen", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]string{"error": "method_not_allowed"})
			return
		}
		if !c.isAuthorized(r) {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized"})
			return
		}
		quality := 58
		if qRaw := r.URL.Query().Get("q"); qRaw != "" {
			if qParsed, err := strconv.Atoi(qRaw); err == nil {
				quality = qParsed
			}
		}
		scale := 0.75
		if sRaw := r.URL.Query().Get("scale"); sRaw != "" {
			if sParsed, err := strconv.ParseFloat(sRaw, 64); err == nil {
				scale = sParsed
			}
		}
		monitorIdx := -1
		if mRaw := r.URL.Query().Get("monitor"); mRaw != "" {
			if mParsed, err := strconv.Atoi(mRaw); err == nil {
				monitorIdx = mParsed
			}
		}
		prevETag := strings.TrimSpace(r.Header.Get("If-None-Match"))

		res, err := captureScreenJPEG(quality, scale, monitorIdx, prevETag)
		if err != nil {
			writeJSON(w, http.StatusServiceUnavailable, map[string]string{"error": err.Error()})
			return
		}
		w.Header().Set("Cache-Control", "no-store")
		w.Header().Set("ETag", res.ETag)
		w.Header().Set("X-Monitor-Index", strconv.Itoa(res.MonitorIndex))
		w.Header().Set("X-Monitor-X", strconv.Itoa(res.MonitorX))
		w.Header().Set("X-Monitor-Y", strconv.Itoa(res.MonitorY))
		w.Header().Set("X-Screen-Width", strconv.Itoa(res.Width))
		w.Header().Set("X-Screen-Height", strconv.Itoa(res.Height))
		w.Header().Set("X-Cursor-X", strconv.Itoa(res.CursorX))
		w.Header().Set("X-Cursor-Y", strconv.Itoa(res.CursorY))

		if res.Unchanged {
			w.WriteHeader(http.StatusNotModified)
			return
		}
		w.Header().Set("Content-Type", "image/jpeg")
		w.WriteHeader(http.StatusOK)
		_, _ = w.Write(res.JPEG)
	})

	mux.HandleFunc("/api/v1/mouse/button", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]string{"error": "method_not_allowed"})
			return
		}
		if !c.isAuthorized(r) {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized"})
			return
		}
		var req struct {
			Button string `json:"button"`
			Down   bool   `json:"down"`
		}
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 2048)).Decode(&req); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]string{"error": "invalid_json"})
			return
		}
		mouseButtonEvent(req.Button, req.Down)
		writeJSON(w, http.StatusOK, map[string]bool{"ok": true})
	})

	mux.HandleFunc("/api/v1/mouse/abs", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]string{"error": "method_not_allowed"})
			return
		}
		if !c.isAuthorized(r) {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized"})
			return
		}
		var req struct {
			X     int    `json:"x"`
			Y     int    `json:"y"`
			Click string `json:"click"`
		}
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 2048)).Decode(&req); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]string{"error": "invalid_json"})
			return
		}
		moveAndClickAbsolute(req.X, req.Y, strings.ToLower(strings.TrimSpace(req.Click)))
		writeJSON(w, http.StatusOK, map[string]bool{"ok": true})
	})

	mux.HandleFunc("/api/v1/clipboard", func(w http.ResponseWriter, r *http.Request) {
		if !c.isAuthorized(r) {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized"})
			return
		}
		switch r.Method {
		case http.MethodGet:
			text, err := getClipboardText()
			if err != nil {
				writeJSON(w, http.StatusServiceUnavailable, map[string]string{"error": err.Error()})
				return
			}
			writeJSON(w, http.StatusOK, map[string]string{"text": text})
		case http.MethodPost:
			var req struct {
				Text string `json:"text"`
			}
			if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 262144)).Decode(&req); err != nil {
				writeJSON(w, http.StatusBadRequest, map[string]string{"error": "invalid_json"})
				return
			}
			if err := setClipboardText(req.Text); err != nil {
				writeJSON(w, http.StatusServiceUnavailable, map[string]string{"error": err.Error()})
				return
			}
			writeJSON(w, http.StatusOK, map[string]bool{"ok": true})
		default:
			writeJSON(w, http.StatusMethodNotAllowed, map[string]string{"error": "method_not_allowed"})
		}
	})

	mux.HandleFunc("/api/v1/power", func(w http.ResponseWriter, r *http.Request) {
		if !c.isAuthorized(r) {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized"})
			return
		}
		var req struct {
			Action string `json:"action"`
		}
		_ = json.NewDecoder(http.MaxBytesReader(w, r.Body, 2048)).Decode(&req)
		sendPowerAction(req.Action)
		writeJSON(w, http.StatusOK, map[string]bool{"ok": true})
	})

	return mux
}

func (c *AgentConfig) newTLSServer() (*http.Server, error) {
	cert, err := tls.LoadX509KeyPair(c.certPath, c.keyPath)
	if err != nil {
		return nil, err
	}
	return &http.Server{
		Addr:    fmt.Sprintf(":%d", c.port),
		Handler: c.buildMux(),
		TLSConfig: &tls.Config{
			MinVersion:   tls.VersionTLS12,
			Certificates: []tls.Certificate{cert},
		},
		ReadHeaderTimeout: 5 * time.Second,
		WriteTimeout:      10 * time.Second,
	}, nil
}

func printPairingInfo(cfg *AgentConfig) {
	p := cfg.buildQrPayload()
	raw, _ := json.Marshal(p)
	fmt.Printf("LanDeck Native Agent listening on https://%s:%d\n", p.Host, p.Port)
	fmt.Printf("SHA-256 Fingerprint: %s\n", cfg.fingerprint)
	fmt.Printf("One-Time Pair PIN:   %s\n", cfg.pairPIN)
	if p.MAC != "" {
		fmt.Printf("Wake-on-LAN MAC:     %s\n", p.MAC)
	}
	fmt.Printf("Browser QR Page:     https://127.0.0.1:%d/pair\n", p.Port)
	fmt.Printf("Reboot Autostart:    %s\n\n", autostartStatusLabel())
	if qr, err := qrcode.New(string(raw), qrcode.Low); err == nil {
		fmt.Println(qr.ToSmallString(false))
	}
}

func main() {
	port := flag.Int("port", defaultPort, "TLS listen port")
	runService := flag.Bool("service", false, "Run under Windows Service Control Manager (boot service)")
	installSvc := flag.Bool("install-service", false, "Install always-on Windows Boot Service (runs even before login)")
	installLogon := flag.Bool("install-logon-task", false, "Install always-on Logon Task (full trackpad/keyboard after reboot)")
	removeAuto := flag.Bool("remove-autostart", false, "Remove Windows boot service and logon task")
	showQR := flag.Bool("show-qr", false, "Print pairing QR code and open local /pair page")
	flag.Parse()

	if *installSvc {
		if err := installBootService(*port); err != nil {
			log.Fatalf("Failed to install boot service: %v", err)
		}
		fmt.Println("Installed LanDeck Windows Boot Service (auto-starts on every reboot).")
		return
	}
	if *installLogon {
		if err := installLogonTask(*port); err != nil {
			log.Fatalf("Failed to install logon task: %v", err)
		}
		fmt.Println("Installed LanDeck Interactive Logon Task (auto-starts on every reboot/login).")
		return
	}
	if *removeAuto {
		removeAutostart()
		fmt.Println("Removed LanDeck autostart entries.")
		return
	}

	cfg, err := newAgentConfig(*port)
	if err != nil {
		log.Fatalf("Initialization failed: %v", err)
	}

	if *runService {
		if err := runAsWindowsService(cfg); err != nil {
			log.Fatalf("Service failed: %v", err)
		}
		return
	}

	srv, err := cfg.newTLSServer()
	if err != nil {
		log.Fatalf("TLS server setup failed: %v", err)
	}

	printPairingInfo(cfg)
	if *showQR {
		go openBrowser(fmt.Sprintf("https://127.0.0.1:%d/pair", cfg.port))
	}
	log.Fatal(srv.ListenAndServeTLS("", ""))
}
