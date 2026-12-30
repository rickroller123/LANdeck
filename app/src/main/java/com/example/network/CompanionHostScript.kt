package com.example.network

object CompanionHostScript {
    const val FILE_NAME = "landeck_agent.py"

    val SOURCE: String = """
#!/usr/bin/env python3
'''
LanDeck Local PC Companion Agent (TLS + Bearer Token)
Requires: Python 3.9+ and optional packages:
  pip install cryptography pyautogui
Run:
  python3 landeck_agent.py
'''
import hashlib, hmac, json, os, platform, secrets, socket, ssl, subprocess, sys
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path

PORT = 8443
STATE_DIR = Path.home() / ".landeck"
CERT_FILE = STATE_DIR / "agent_cert.pem"
KEY_FILE = STATE_DIR / "agent_key.pem"
TOKEN_FILE = STATE_DIR / "tokens.json"
PAIR_PIN = f"{secrets.randbelow(1_000_000):06d}"

def ensure_cert():
    STATE_DIR.mkdir(parents=True, exist_ok=True)
    if not CERT_FILE.exists() or not KEY_FILE.exists():
        subprocess.check_call([
            "openssl", "req", "-x509", "-newkey", "rsa:2048",
            "-keyout", str(KEY_FILE), "-out", str(CERT_FILE),
            "-days", "365", "-nodes", "-subj", f"/CN={socket.gethostname()}"
        ])
    der = ssl.PEM_cert_to_DER_cert(CERT_FILE.read_text())
    return ":".join(f"{b:02X}" for b in hashlib.sha256(der).digest())

def load_tokens():
    if TOKEN_FILE.exists():
        return set(json.loads(TOKEN_FILE.read_text()))
    return set()

def save_tokens(tokens):
    TOKEN_FILE.write_text(json.dumps(sorted(tokens)))
    try: os.chmod(TOKEN_FILE, 0o600)
    except OSError: pass

TOKENS = load_tokens()

def local_ip():
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("192.0.2.1", 80))
        ip = s.getsockname()[0]
        s.close()
        return ip
    except Exception:
        return "127.0.0.1"

def handle_input(path, data):
    try:
        import pyautogui
        pyautogui.FAILSAFE = False
    except ImportError:
        return
    if path == "/api/v1/mouse/move":
        pyautogui.moveRel(float(data.get("dx", 0)), float(data.get("dy", 0)), _pause=False)
    elif path == "/api/v1/mouse/click":
        btn = data.get("button", "left")
        if btn == "double": pyautogui.doubleClick()
        else: pyautogui.click(button=btn)
    elif path == "/api/v1/mouse/scroll":
        pyautogui.scroll(int(data.get("dy", 0)))
    elif path == "/api/v1/keyboard/text":
        pyautogui.write(str(data.get("text", "")), interval=0.01)
    elif path == "/api/v1/keyboard/key":
        keys = [k.lower() for k in data.get("keys", []) if isinstance(k, str)]
        if len(keys) == 1: pyautogui.press(keys[0])
        elif len(keys) > 1: pyautogui.hotkey(*keys)
    elif path == "/api/v1/media":
        action = data.get("action", "")
        mapping = {
            "play_pause": "playpause", "next": "nexttrack", "prev": "prevtrack",
            "vol_up": "volumeup", "vol_down": "volumedown", "mute": "volumemute",
        }
        if action in mapping: pyautogui.press(mapping[action])

def handle_power(action):
    os_name = platform.system().lower()
    if action == "lock":
        if "windows" in os_name: subprocess.Popen(["rundll32.exe", "user32.dll,LockWorkStation"])
        elif "darwin" in os_name: subprocess.Popen(["pmset", "displaysleepnow"])
        else: subprocess.Popen(["loginctl", "lock-session"])
    elif action == "sleep":
        if "windows" in os_name: subprocess.Popen(["rundll32.exe", "powrprof.dll,SetSuspendState", "0,1,0"])
        elif "darwin" in os_name: subprocess.Popen(["pmset", "sleepnow"])
        else: subprocess.Popen(["systemctl", "suspend"])
    elif action == "restart":
        if "windows" in os_name: subprocess.Popen(["shutdown", "/r", "/t", "5"])
        else: subprocess.Popen(["shutdown", "-r", "now"])
    elif action == "shutdown":
        if "windows" in os_name: subprocess.Popen(["shutdown", "/s", "/t", "5"])
        else: subprocess.Popen(["shutdown", "-h", "now"])

class Handler(BaseHTTPRequestHandler):
    def _json(self, code, obj):
        body = json.dumps(obj).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _authorized(self):
        auth = self.headers.get("Authorization", "")
        if not auth.startswith("Bearer "): return False
        tok = auth[7:].strip()
        return any(hmac.compare_digest(tok, saved) for saved in TOKENS)

    def do_GET(self):
        if self.path == "/api/v1/status":
            if not self._authorized(): return self._json(401, {"error": "unauthorized"})
            return self._json(200, {"hostname": socket.gethostname(), "os": platform.system()})
        self._json(404, {"error": "not_found"})

    def do_POST(self):
        length = int(self.headers.get("Content-Length", "0"))
        data = json.loads(self.rfile.read(length) or b"{}")
        if self.path == "/api/v1/pair":
            if not hmac.compare_digest(str(data.get("pin", "")).strip(), PAIR_PIN):
                return self._json(403, {"error": "invalid_pin"})
            tok = secrets.token_urlsafe(32)
            TOKENS.add(tok)
            save_tokens(TOKENS)
            return self._json(200, {"token": tok, "hostname": socket.gethostname()})
        if not self._authorized():
            return self._json(401, {"error": "unauthorized"})
        if self.path == "/api/v1/power":
            handle_power(data.get("action", ""))
        else:
            handle_input(self.path, data)
        self._json(200, {"ok": True})

    def log_message(self, fmt, *args): pass

if __name__ == "__main__":
    fp = ensure_cert()
    ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    ctx.minimum_version = ssl.TLSVersion.TLSv1_2
    ctx.load_cert_chain(certfile=str(CERT_FILE), keyfile=str(KEY_FILE))
    server = HTTPServer(("0.0.0.0", PORT), Handler)
    server.socket = ctx.wrap_socket(server.socket, server_side=True)
    print(f"LanDeck TLS Agent listening on https://{local_ip()}:{PORT}")
    print(f"SHA-256 Fingerprint: {fp}")
    print(f"One-Time Pair PIN:   {PAIR_PIN}")
    server.serve_forever()
""".trimIndent()
}
