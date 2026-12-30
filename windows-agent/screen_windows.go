//go:build windows

package main

import (
	"bytes"
	"fmt"
	"image"
	"image/jpeg"
	"sync"
	"syscall"
	"unsafe"
)

var (
	gdi32                        = syscall.NewLazyDLL("gdi32.dll")
	procSetProcessDPIAware       = user32.NewProc("SetProcessDPIAware")
	procGetSystemMetrics         = user32.NewProc("GetSystemMetrics")
	procGetDC                    = user32.NewProc("GetDC")
	procReleaseDC                = user32.NewProc("ReleaseDC")
	procCreateCompatibleDC       = gdi32.NewProc("CreateCompatibleDC")
	procCreateCompatibleBitmap   = gdi32.NewProc("CreateCompatibleBitmap")
	procSelectObject             = gdi32.NewProc("SelectObject")
	procBitBlt                   = gdi32.NewProc("BitBlt")
	procGetDIBits                = gdi32.NewProc("GetDIBits")
	procDeleteObject             = gdi32.NewProc("DeleteObject")
	procDeleteDC                 = gdi32.NewProc("DeleteDC")

	dpiOnce       sync.Once
	screenCapture sync.Mutex
)

const (
	smCxScreen         = 0
	smCyScreen         = 1
	dibRGBColors       = 0
	biRGB              = 0
	srccopy            = 0x00CC0020
	srccopyCaptureBlt  = 0x00CC0020 | 0x40000000
)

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

func getPrimaryScreenSize() (int, int) {
	ensureDPIAware()
	w, _, _ := procGetSystemMetrics.Call(smCxScreen)
	h, _, _ := procGetSystemMetrics.Call(smCyScreen)
	return int(w), int(h)
}

func captureScreenJPEG(quality int, scale float64) (jpegBytes []byte, screenW, screenH, cursorX, cursorY int, err error) {
	screenCapture.Lock()
	defer screenCapture.Unlock()

	ensureDPIAware()

	if quality < 25 {
		quality = 25
	} else if quality > 90 {
		quality = 90
	}
	if scale < 0.4 {
		scale = 0.4
	} else if scale > 1.0 {
		scale = 1.0
	}

	screenW, screenH = getPrimaryScreenSize()
	if screenW <= 0 || screenH <= 0 {
		return nil, 0, 0, 0, 0, fmt.Errorf("desktop unavailable (locked or headless session)")
	}

	var pt winPoint
	procGetCursorPos.Call(uintptr(unsafe.Pointer(&pt)))
	cursorX = int(pt.X)
	cursorY = int(pt.Y)

	hdcScreen, _, _ := procGetDC.Call(0)
	if hdcScreen == 0 {
		return nil, screenW, screenH, cursorX, cursorY, fmt.Errorf("failed to acquire desktop DC")
	}
	defer procReleaseDC.Call(0, hdcScreen)

	hdcMem, _, _ := procCreateCompatibleDC.Call(hdcScreen)
	if hdcMem == 0 {
		return nil, screenW, screenH, cursorX, cursorY, fmt.Errorf("failed to create memory DC")
	}
	defer procDeleteDC.Call(hdcMem)

	hBmp, _, _ := procCreateCompatibleBitmap.Call(hdcScreen, uintptr(screenW), uintptr(screenH))
	if hBmp == 0 {
		return nil, screenW, screenH, cursorX, cursorY, fmt.Errorf("failed to create capture bitmap")
	}
	defer procDeleteObject.Call(hBmp)

	oldObj, _, _ := procSelectObject.Call(hdcMem, hBmp)
	defer procSelectObject.Call(hdcMem, oldObj)

	ret, _, _ := procBitBlt.Call(
		hdcMem,
		0, 0, uintptr(screenW), uintptr(screenH),
		hdcScreen,
		0, 0,
		srccopyCaptureBlt,
	)
	if ret == 0 {
		// Retry without CAPTUREBLT in case layered capture is denied
		ret, _, _ = procBitBlt.Call(
			hdcMem,
			0, 0, uintptr(screenW), uintptr(screenH),
			hdcScreen,
			0, 0,
			srccopy,
		)
	}
	if ret == 0 {
		return nil, screenW, screenH, cursorX, cursorY, fmt.Errorf("screen capture blocked (lock screen or UAC prompt active)")
	}

	var bi bitmapInfo
	bi.bmiHeader.biSize = uint32(unsafe.Sizeof(bi.bmiHeader))
	bi.bmiHeader.biWidth = int32(screenW)
	bi.bmiHeader.biHeight = -int32(screenH) // top-down DIB
	bi.bmiHeader.biPlanes = 1
	bi.bmiHeader.biBitCount = 32
	bi.bmiHeader.biCompression = biRGB

	bufLen := screenW * screenH * 4
	rawBGRA := make([]byte, bufLen)
	lines, _, _ := procGetDIBits.Call(
		hdcMem,
		hBmp,
		0,
		uintptr(screenH),
		uintptr(unsafe.Pointer(&rawBGRA[0])),
		uintptr(unsafe.Pointer(&bi)),
		dibRGBColors,
	)
	if lines == 0 {
		return nil, screenW, screenH, cursorX, cursorY, fmt.Errorf("GetDIBits returned no scanlines")
	}

	dstW := int(float64(screenW) * scale)
	dstH := int(float64(screenH) * scale)
	if dstW < 1 {
		dstW = 1
	}
	if dstH < 1 {
		dstH = 1
	}

	img := image.NewRGBA(image.Rect(0, 0, dstW, dstH))
	dstPix := img.Pix

	if dstW == screenW && dstH == screenH {
		for i := 0; i < bufLen; i += 4 {
			dstPix[i] = rawBGRA[i+2]   // R
			dstPix[i+1] = rawBGRA[i+1] // G
			dstPix[i+2] = rawBGRA[i]   // B
			dstPix[i+3] = 255
		}
	} else {
		rowStride := screenW * 4
		for y := 0; y < dstH; y++ {
			srcY := (y * screenH) / dstH
			srcRowOffset := srcY * rowStride
			dstRowOffset := y * img.Stride
			for x := 0; x < dstW; x++ {
				srcX := (x * screenW) / dstW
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
		return nil, screenW, screenH, cursorX, cursorY, err
	}
	return out.Bytes(), screenW, screenH, cursorX, cursorY, nil
}

func moveAndClickAbsolute(x, y int, click string) {
	screenW, screenH := getPrimaryScreenSize()
	if screenW <= 0 || screenH <= 0 {
		return
	}
	if x < 0 {
		x = 0
	} else if x >= screenW {
		x = screenW - 1
	}
	if y < 0 {
		y = 0
	} else if y >= screenH {
		y = screenH - 1
	}
	procSetCursorPos.Call(uintptr(x), uintptr(y))
	switch click {
	case "", "move", "none":
		return
	default:
		clickMouse(click)
	}
}
