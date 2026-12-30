//go:build windows

package main

import (
	"os/exec"
	"strings"
	"syscall"
	"unsafe"
)

var (
	user32              = syscall.NewLazyDLL("user32.dll")
	powrprof            = syscall.NewLazyDLL("powrprof.dll")
	procGetCursorPos    = user32.NewProc("GetCursorPos")
	procSetCursorPos    = user32.NewProc("SetCursorPos")
	procMouseEvent      = user32.NewProc("mouse_event")
	procKeybdEvent      = user32.NewProc("keybd_event")
	procLockWorkStation = user32.NewProc("LockWorkStation")
	procSetSuspendState = powrprof.NewProc("SetSuspendState")
)

const (
	mouseEventLeftDown   = 0x0002
	mouseEventLeftUp     = 0x0004
	mouseEventRightDown  = 0x0008
	mouseEventRightUp    = 0x0010
	mouseEventMiddleDown = 0x0020
	mouseEventMiddleUp   = 0x0040
	mouseEventWheel      = 0x0800
	keyEventKeyUp        = 0x0002
	keyEventUnicode      = 0x0004
)

type winPoint struct {
	X int32
	Y int32
}

var keyMap = map[string]uintptr{
	"ctrl": 0x11, "alt": 0x12, "shift": 0x10, "win": 0x5B, "meta": 0x5B,
	"enter": 0x0D, "return": 0x0D, "esc": 0x1B, "escape": 0x1B,
	"tab": 0x09, "space": 0x20, "backspace": 0x08, "delete": 0x2E,
	"up": 0x26, "down": 0x28, "left": 0x25, "right": 0x27,
	"a": 0x41, "b": 0x42, "c": 0x43, "d": 0x44, "e": 0x45, "f": 0x46,
	"g": 0x47, "h": 0x48, "i": 0x49, "j": 0x4A, "k": 0x4B, "l": 0x4C,
	"m": 0x4D, "n": 0x4E, "o": 0x4F, "p": 0x50, "q": 0x51, "r": 0x52,
	"s": 0x53, "t": 0x54, "u": 0x55, "v": 0x56, "w": 0x57, "x": 0x58,
	"y": 0x59, "z": 0x5A,
}

func moveMouseRelative(dx, dy int) {
	var pt winPoint
	procGetCursorPos.Call(uintptr(unsafe.Pointer(&pt)))
	procSetCursorPos.Call(uintptr(pt.X+int32(dx)), uintptr(pt.Y+int32(dy)))
}

func clickMouse(button string) {
	switch strings.ToLower(button) {
	case "right":
		procMouseEvent.Call(mouseEventRightDown, 0, 0, 0, 0)
		procMouseEvent.Call(mouseEventRightUp, 0, 0, 0, 0)
	case "middle":
		procMouseEvent.Call(mouseEventMiddleDown, 0, 0, 0, 0)
		procMouseEvent.Call(mouseEventMiddleUp, 0, 0, 0, 0)
	case "double":
		clickMouse("left")
		clickMouse("left")
	default:
		procMouseEvent.Call(mouseEventLeftDown, 0, 0, 0, 0)
		procMouseEvent.Call(mouseEventLeftUp, 0, 0, 0, 0)
	}
}

func scrollMouse(dy int) {
	wheelDelta := int32(dy * 20)
	procMouseEvent.Call(mouseEventWheel, 0, 0, uintptr(uint32(wheelDelta)), 0)
}

func typeText(text string) {
	for _, r := range text {
		k := strings.ToLower(string(r))
		if vk, ok := keyMap[k]; ok {
			isUpper := r >= 'A' && r <= 'Z'
			if isUpper {
				procKeybdEvent.Call(0x10, 0, 0, 0)
			}
			procKeybdEvent.Call(vk, 0, 0, 0)
			procKeybdEvent.Call(vk, 0, keyEventKeyUp, 0)
			if isUpper {
				procKeybdEvent.Call(0x10, 0, keyEventKeyUp, 0)
			}
		} else if r == ' ' {
			procKeybdEvent.Call(0x20, 0, 0, 0)
			procKeybdEvent.Call(0x20, 0, keyEventKeyUp, 0)
		} else if r == '\n' {
			procKeybdEvent.Call(0x0D, 0, 0, 0)
			procKeybdEvent.Call(0x0D, 0, keyEventKeyUp, 0)
		} else {
			procKeybdEvent.Call(0, uintptr(r), keyEventUnicode, 0)
			procKeybdEvent.Call(0, uintptr(r), keyEventUnicode|keyEventKeyUp, 0)
		}
	}
}

func sendKeyCombo(keys []string) {
	var vks []uintptr
	for _, raw := range keys {
		if vk, ok := keyMap[strings.ToLower(strings.TrimSpace(raw))]; ok {
			vks = append(vks, vk)
		}
	}
	for _, vk := range vks {
		procKeybdEvent.Call(vk, 0, 0, 0)
	}
	for i := len(vks) - 1; i >= 0; i-- {
		procKeybdEvent.Call(vks[i], 0, keyEventKeyUp, 0)
	}
}

func sendMediaAction(action string) {
	var vk uintptr
	switch action {
	case "play_pause":
		vk = 0xB3
	case "next":
		vk = 0xB0
	case "prev":
		vk = 0xB1
	case "vol_up":
		vk = 0xAF
	case "vol_down":
		vk = 0xAE
	case "mute":
		vk = 0xAD
	default:
		return
	}
	procKeybdEvent.Call(vk, 0, 0, 0)
	procKeybdEvent.Call(vk, 0, keyEventKeyUp, 0)
}

func sendPowerAction(action string) {
	switch action {
	case "lock":
		procLockWorkStation.Call()
	case "sleep":
		procSetSuspendState.Call(0, 1, 0)
	case "restart":
		_ = exec.Command("shutdown", "/r", "/t", "5").Start()
	case "shutdown":
		_ = exec.Command("shutdown", "/s", "/t", "5").Start()
	}
}

func openBrowser(url string) {
	_ = exec.Command("rundll32", "url.dll,FileProtocolHandler", url).Start()
}
