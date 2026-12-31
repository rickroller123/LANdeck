//go:build windows

package main

import (
	"bytes"
	"fmt"
	"image"
	"image/jpeg"
	"strconv"
	"sync"
	"syscall"
	"unsafe"
)

var (
	gdi32                      = syscall.NewLazyDLL("gdi32.dll")
	procSetProcessDPIAware     = user32.NewProc("SetProcessDPIAware")
	procGetSystemMetrics       = user32.NewProc("GetSystemMetrics")
	procEnumDisplayMonitors    = user32.NewProc("EnumDisplayMonitors")
	procGetMonitorInfoW        = user32.NewProc("GetMonitorInfoW")
	procGetDC                  = user32.NewProc("GetDC")
	procReleaseDC              = user32.NewProc("ReleaseDC")
	procCreateCompatibleDC     = gdi32.NewProc("CreateCompatibleDC")
	procCreateCompatibleBitmap = gdi32.NewProc("CreateCompatibleBitmap")
	procSelectObject           = gdi32.NewProc("SelectObject")
	procBitBlt                 = gdi32.NewProc("BitBlt")
	procGetDIBits              = gdi32.NewProc("GetDIBits")
	procDeleteObject           = gdi32.NewProc("DeleteObject")
	procDeleteDC               = gdi32.NewProc("DeleteDC")

	dpiOnce       sync.Once
	screenCapture sync.Mutex
	monitorsMu    sync.Mutex
	monitorsTemp  []MonitorInfo
	monitorCbOnce sync.Once
	monitorCbPtr  uintptr
)

const (
	smCxScreen        = 0
	smCyScreen        = 1
	smXVirtualScreen  = 76
	smYVirtualScreen  = 77
	smCxVirtualScreen = 78
	smCyVirtualScreen = 79
	dibRGBColors      = 0
	biRGB             = 0
	srccopy           = 0x00CC0020
	srccopyCaptureBlt = 0x00CC0020 | 0x40000000
	monitorInfoPrimary = 1
)

type winRect struct {
	Left   int32
	Top    int32
	Right  int32
	Bottom int32
}

type monitorInfoStruct struct {
	cbSize    uint32
	rcMonitor winRect
	rcWork    winRect
	dwFlags   uint32
}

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

type bitmapInfoHeader struct {
	biSize          uint32
	biWidth         int32
	biHeight        int32
	biPlanes        uint16
	biBitCount      uint16
	biCompression   uint32
	biSizeImage     uint32
	biXPelsPerMeter int32
	biYPelsPerMeter int32
	biClrUsed       uint32
	biClrImportant  uint32
}

type bitmapInfo struct {
	bmiHeader bitmapInfoHeader
	bmiColors [1]uint32
}

func ensureDPIAware() {
	dpiOnce.Do(func() {
		_, _, _ = procSetProcessDPIAware.Call()
	})
}

func enumMonitorsCallback(hMonitor uintptr, hdcMonitor uintptr, lprcMonitor uintptr, dwData uintptr) uintptr {
	var info monitorInfoStruct
	info.cbSize = uint32(unsafe.Sizeof(info))
	ret, _, _ := procGetMonitorInfoW.Call(hMonitor, uintptr(unsafe.Pointer(&info)))
	if ret != 0 {
		w := int(info.rcMonitor.Right - info.rcMonitor.Left)
		h := int(info.rcMonitor.Bottom - info.rcMonitor.Top)
		if w > 0 && h > 0 {
			idx := len(monitorsTemp)
			isPrimary := (info.dwFlags & monitorInfoPrimary) != 0
			label := fmt.Sprintf("Display %d", idx+1)
			if isPrimary {
				label += " (Primary)"
			}
			monitorsTemp = append(monitorsTemp, MonitorInfo{
				Index:   idx,
				Name:    label,
				X:       int(info.rcMonitor.Left),
				Y:       int(info.rcMonitor.Top),
				Width:   w,
				Height:  h,
				Primary: isPrimary,
			})
		}
	}
	return 1 // continue enumeration
}

func listMonitors() []MonitorInfo {
	ensureDPIAware()
	monitorsMu.Lock()
	defer monitorsMu.Unlock()

	monitorCbOnce.Do(func() {
		monitorCbPtr = syscall.NewCallback(enumMonitorsCallback)
	})

	monitorsTemp = nil
	procEnumDisplayMonitors.Call(0, 0, monitorCbPtr, 0)
	if len(monitorsTemp) == 0 {
		w, _, _ := procGetSystemMetrics.Call(smCxScreen)
		h, _, _ := procGetSystemMetrics.Call(smCyScreen)
		if w > 0 && h > 0 {
			return []MonitorInfo{{
				Index:   0,
				Name:    "Display 1 (Primary)",
				X:       0,
				Y:       0,
				Width:   int(w),
				Height:  int(h),
				Primary: true,
			}}
		}
		return nil
	}
	out := make([]MonitorInfo, len(monitorsTemp))
	copy(out, monitorsTemp)
	return out
}

func getVirtualScreenBounds() (x, y, w, h int) {
	ensureDPIAware()
	vx, _, _ := procGetSystemMetrics.Call(smXVirtualScreen)
	vy, _, _ := procGetSystemMetrics.Call(smYVirtualScreen)
	vw, _, _ := procGetSystemMetrics.Call(smCxVirtualScreen)
	vh, _, _ := procGetSystemMetrics.Call(smCyVirtualScreen)
	if vw <= 0 || vh <= 0 {
		sw, _, _ := procGetSystemMetrics.Call(smCxScreen)
		sh, _, _ := procGetSystemMetrics.Call(smCyScreen)
		return 0, 0, int(sw), int(sh)
	}
	return int(int32(vx)), int(int32(vy)), int(vw), int(vh)
}

// Fast stride-sampled FNV-1a 64-bit hash to skip encoding/sending identical frames (HTTP 304).
func sampledFrameHash(raw []byte, w, h, cursorX, cursorY, monIdx int) string {
	var hash uint64 = 14695981039346656037
	const prime uint64 = 1099511628211

	step := len(raw) / 4096
	if step < 4 {
		step = 4
	}
	step -= step % 4
	for i := 0; i < len(raw); i += step {
		hash ^= uint64(raw[i])
		hash *= prime
		hash ^= uint64(raw[i+1])
		hash *= prime
		hash ^= uint64(raw[i+2])
		hash *= prime
	}
	hash ^= uint64(uint32(w))
	hash *= prime
	hash ^= uint64(uint32(h))
	hash *= prime
	hash ^= uint64(uint32(cursorX))
	hash *= prime
	hash ^= uint64(uint32(cursorY))
	hash *= prime
	hash ^= uint64(uint32(monIdx))
	hash *= prime
	return strconv.FormatUint(hash, 16)
}

func captureScreenJPEG(quality int, scale float64, monitorIdx int, prevETag string) (*CaptureResult, error) {
	screenCapture.Lock()
	defer screenCapture.Unlock()

	ensureDPIAware()

	if quality < 25 {
		quality = 25
	} else if quality > 92 {
		quality = 92
	}
	if scale < 0.4 {
		scale = 0.4
	} else if scale > 1.0 {
		scale = 1.0
	}

	monitors := listMonitors()
	if len(monitors) == 0 {
		return nil, fmt.Errorf("desktop unavailable (locked or headless session)")
	}
	if monitorIdx < 0 || monitorIdx >= len(monitors) {
		monitorIdx = 0
		for i, m := range monitors {
			if m.Primary {
				monitorIdx = i
				break
			}
		}
	}
	mon := monitors[monitorIdx]

	var pt winPoint
	procGetCursorPos.Call(uintptr(unsafe.Pointer(&pt)))
	cursorX := int(pt.X)
	cursorY := int(pt.Y)

	hdcScreen, _, _ := procGetDC.Call(0)
	if hdcScreen == 0 {
		return nil, fmt.Errorf("failed to acquire desktop DC")
	}
	defer procReleaseDC.Call(0, hdcScreen)

	hdcMem, _, _ := procCreateCompatibleDC.Call(hdcScreen)
	if hdcMem == 0 {
		return nil, fmt.Errorf("failed to create memory DC")
	}
	defer procDeleteDC.Call(hdcMem)

	hBmp, _, _ := procCreateCompatibleBitmap.Call(hdcScreen, uintptr(mon.Width), uintptr(mon.Height))
	if hBmp == 0 {
		return nil, fmt.Errorf("failed to create capture bitmap")
	}
	defer procDeleteObject.Call(hBmp)

	oldObj, _, _ := procSelectObject.Call(hdcMem, hBmp)
	defer procSelectObject.Call(hdcMem, oldObj)

	ret, _, _ := procBitBlt.Call(
		hdcMem,
		0, 0, uintptr(mon.Width), uintptr(mon.Height),
		hdcScreen,
		uintptr(int32(mon.X)), uintptr(int32(mon.Y)),
		srccopyCaptureBlt,
	)
	if ret == 0 {
		ret, _, _ = procBitBlt.Call(
			hdcMem,
			0, 0, uintptr(mon.Width), uintptr(mon.Height),
			hdcScreen,
			uintptr(int32(mon.X)), uintptr(int32(mon.Y)),
			srccopy,
		)
	}
	if ret == 0 {
		return nil, fmt.Errorf("screen capture blocked (lock screen or UAC prompt active)")
	}

	var bi bitmapInfo
	bi.bmiHeader.biSize = uint32(unsafe.Sizeof(bi.bmiHeader))
	bi.bmiHeader.biWidth = int32(mon.Width)
	bi.bmiHeader.biHeight = -int32(mon.Height) // top-down DIB
	bi.bmiHeader.biPlanes = 1
	bi.bmiHeader.biBitCount = 32
	bi.bmiHeader.biCompression = biRGB

	bufLen := mon.Width * mon.Height * 4
	rawBGRA := make([]byte, bufLen)
	lines, _, _ := procGetDIBits.Call(
		hdcMem,
		hBmp,
		0,
		uintptr(mon.Height),
		uintptr(unsafe.Pointer(&rawBGRA[0])),
		uintptr(unsafe.Pointer(&bi)),
		dibRGBColors,
	)
	if lines == 0 {
		return nil, fmt.Errorf("GetDIBits returned no scanlines")
	}

	// Include quality & scale inside tag so quality upgrades always push a fresh frame
	etag := sampledFrameHash(rawBGRA, mon.Width, mon.Height, cursorX, cursorY, monitorIdx) +
		"-" + strconv.Itoa(quality) + "-" + strconv.Itoa(int(scale*100))

	if prevETag != "" && prevETag == etag {
		return &CaptureResult{
			Unchanged:    true,
			ETag:         etag,
			MonitorIndex: mon.Index,
			MonitorX:     mon.X,
			MonitorY:     mon.Y,
			Width:        mon.Width,
			Height:       mon.Height,
			CursorX:      cursorX,
			CursorY:      cursorY,
		}, nil
	}

	dstW := int(float64(mon.Width) * scale)
	dstH := int(float64(mon.Height) * scale)
	if dstW < 1 {
		dstW = 1
	}
	if dstH < 1 {
		dstH = 1
	}

	img := image.NewRGBA(image.Rect(0, 0, dstW, dstH))
	dstPix := img.Pix

	if dstW == mon.Width && dstH == mon.Height {
		for i := 0; i < bufLen; i += 4 {
			dstPix[i] = rawBGRA[i+2]   // R
			dstPix[i+1] = rawBGRA[i+1] // G
			dstPix[i+2] = rawBGRA[i]   // B
			dstPix[i+3] = 255
		}
	} else {
		rowStride := mon.Width * 4
		for y := 0; y < dstH; y++ {
			srcY := (y * mon.Height) / dstH
			srcRowOffset := srcY * rowStride
			dstRowOffset := y * img.Stride
			for x := 0; x < dstW; x++ {
				srcX := (x * mon.Width) / dstW
				si := srcRowOffset + srcX*4
				di := dstRowOffset + x*4
				dstPix[di] = rawBGRA[si+2]   // R
				dstPix[di+1] = rawBGRA[si+1] // G
				dstPix[di+2] = rawBGRA[si]   // B
				dstPix[di+3] = 255
			}
		}
	}

	var out bytes.Buffer
	out.Grow(dstW * dstH / 6)
	if err := jpeg.Encode(&out, img, &jpeg.Options{Quality: quality}); err != nil {
		return nil, err
	}
	return &CaptureResult{
		JPEG:         out.Bytes(),
		Unchanged:    false,
		ETag:         etag,
		MonitorIndex: mon.Index,
		MonitorX:     mon.X,
		MonitorY:     mon.Y,
		Width:        mon.Width,
		Height:       mon.Height,
		CursorX:      cursorX,
		CursorY:      cursorY,
	}, nil
}

func moveAndClickAbsolute(x, y int, click string) {
	vx, vy, vw, vh := getVirtualScreenBounds()
	if vw <= 0 || vh <= 0 {
		return
	}
	if x < vx {
		x = vx
	} else if x >= vx+vw {
		x = vx + vw - 1
	}
	if y < vy {
		y = vy
	} else if y >= vy+vh {
		y = vy + vh - 1
	}
	procSetCursorPos.Call(uintptr(int32(x)), uintptr(int32(y)))
	switch click {
	case "", "move", "none":
		return
	case "down":
		mouseButtonEvent("left", true)
	case "up":
		mouseButtonEvent("left", false)
	case "rdown":
		mouseButtonEvent("right", true)
	case "rup":
		mouseButtonEvent("right", false)
	default:
		clickMouse(click)
	}
}
