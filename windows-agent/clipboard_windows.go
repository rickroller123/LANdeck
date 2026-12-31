//go:build windows

package main

import (
	"fmt"
	"strings"
	"sync"
	"syscall"
	"unicode/utf16"
	"unsafe"
)

var (
	kernel32               = syscall.NewLazyDLL("kernel32.dll")
	procOpenClipboard      = user32.NewProc("OpenClipboard")
	procCloseClipboard     = user32.NewProc("CloseClipboard")
	procEmptyClipboard     = user32.NewProc("EmptyClipboard")
	procGetClipboardData   = user32.NewProc("GetClipboardData")
	procSetClipboardData   = user32.NewProc("SetClipboardData")
	procIsClipboardFormat  = user32.NewProc("IsClipboardFormatAvailable")
	procGlobalAlloc        = kernel32.NewProc("GlobalAlloc")
	procGlobalLock         = kernel32.NewProc("GlobalLock")
	procGlobalUnlock       = kernel32.NewProc("GlobalUnlock")
	procGlobalFree         = kernel32.NewProc("GlobalFree")

	clipboardMu sync.Mutex
)

const (
	cfUnicodeText = 13
	gmemMoveable  = 0x0002
	maxClipChars  = 65536 // 128 KB UTF-16 safety cap
)

func getClipboardText() (string, error) {
	clipboardMu.Lock()
	defer clipboardMu.Unlock()

	avail, _, _ := procIsClipboardFormat.Call(cfUnicodeText)
	if avail == 0 {
		return "", nil
	}

	ok, _, _ := procOpenClipboard.Call(0)
	if ok == 0 {
		return "", fmt.Errorf("clipboard is busy")
	}
	defer procCloseClipboard.Call()

	hMem, _, _ := procGetClipboardData.Call(cfUnicodeText)
	if hMem == 0 {
		return "", nil
	}

	ptr, _, _ := procGlobalLock.Call(hMem)
	if ptr == 0 {
		return "", fmt.Errorf("failed to lock clipboard memory")
	}
	defer procGlobalUnlock.Call(hMem)

	// Read null-terminated UTF-16 string safely within maxClipChars
	u16 := make([]uint16, 0, 256)
	base := unsafe.Pointer(ptr)
	for i := 0; i < maxClipChars; i++ {
		ch := *(*uint16)(unsafe.Add(base, uintptr(i)*2))
		if ch == 0 {
			break
		}
		u16 = append(u16, ch)
	}
	return strings.ReplaceAll(string(utf16.Decode(u16)), "\r\n", "\n"), nil
}

func setClipboardText(text string) error {
	clipboardMu.Lock()
	defer clipboardMu.Unlock()

	// Normalize LF to Windows CRLF
	normalized := strings.ReplaceAll(strings.ReplaceAll(text, "\r\n", "\n"), "\n", "\r\n")
	u16 := utf16.Encode([]rune(normalized))
	if len(u16) > maxClipChars {
		u16 = u16[:maxClipChars]
	}
	u16 = append(u16, 0) // null terminator
	byteLen := uintptr(len(u16) * 2)

	hMem, _, _ := procGlobalAlloc.Call(gmemMoveable, byteLen)
	if hMem == 0 {
		return fmt.Errorf("GlobalAlloc failed")
	}

	ptr, _, _ := procGlobalLock.Call(hMem)
	if ptr == 0 {
		procGlobalFree.Call(hMem)
		return fmt.Errorf("GlobalLock failed")
	}
	dst := unsafe.Slice((*uint16)(unsafe.Pointer(ptr)), len(u16))
	copy(dst, u16)
	procGlobalUnlock.Call(hMem)

	ok, _, _ := procOpenClipboard.Call(0)
	if ok == 0 {
		procGlobalFree.Call(hMem)
		return fmt.Errorf("clipboard is busy")
	}
	defer procCloseClipboard.Call()

	procEmptyClipboard.Call()
	ret, _, _ := procSetClipboardData.Call(cfUnicodeText, hMem)
	if ret == 0 {
		procGlobalFree.Call(hMem)
		return fmt.Errorf("SetClipboardData failed")
	}
	// On success, Windows owns hMem; do NOT free it.
	return nil
}
