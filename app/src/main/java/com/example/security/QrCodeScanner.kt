package com.example.security

import android.content.Context
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/**
 * Launches the zero-permission Google Play Services QR Code Scanner UI.
 * Requires no CAMERA permission in AndroidManifest.xml.
 */
object QrCodeScanner {
    fun scan(
        context: Context,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        runCatching {
            val options = GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .enableAutoZoom()
                .build()
            val scanner = GmsBarcodeScanning.getClient(context, options)
            scanner.startScan()
                .addOnSuccessListener { barcode ->
                    val raw = barcode.rawValue
                    if (!raw.isNullOrBlank()) {
                        onSuccess(raw)
                    } else {
                        onError("Scanned QR code contained no readable text.")
                    }
                }
                .addOnFailureListener { e ->
                    onError(
                        e.localizedMessage
                            ?: "QR scanner is unavailable on this device. Enter details manually."
                    )
                }
        }.onFailure { e ->
            onError(e.localizedMessage ?: "Could not launch QR scanner.")
        }
    }
}
