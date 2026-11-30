package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

/** Scan-only QR reader: it never authenticates, saves credentials, or creates a broker link. */
data class UniversalQrScanResult(
    val provider: String,
    val kind: String,
    val message: String,
    /** Broker key is only a UI suggestion; it never proves identity or enables a connection. */
    val brokerTypeKey: String? = null
)

@Composable
fun UniversalQrScannerDialog(
    onDismiss: () -> Unit,
    onQrScanned: (UniversalQrScanResult) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var permissionDenied by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var scanComplete by remember { mutableStateOf(false) }
    var showCamera by remember { mutableStateOf(false) }
    var boundCameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
        permissionDenied = !granted
        showCamera = granted
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        )
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && !scanComplete) {
            runCatching { InputImage.fromFilePath(context, uri) }
                .onSuccess { image ->
                    scanner.process(image)
                        .addOnSuccessListener { barcodes ->
                            val raw = barcodes.firstOrNull { it.format == Barcode.FORMAT_QR_CODE }?.rawValue
                            if (!raw.isNullOrBlank() && !scanComplete) {
                                scanComplete = true
                                onQrScanned(classifyUniversalQr(raw))
                            } else {
                                cameraError = "No QR code found in this image. Try a clearer screenshot."
                            }
                        }
                        .addOnFailureListener { cameraError = "Could not decode the selected image. Try another screenshot." }
                }
                .onFailure { cameraError = "Could not open the selected image." }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { boundCameraProvider?.unbindAll() }
            scanner.close()
            cameraExecutor.shutdown()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Universal QR Scanner") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Scan a QR code from a trading or financial platform. This identifies the provider only; it does not log in or connect automatically.",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    onClick = { imagePicker.launch("image/*") },
                    enabled = !scanComplete,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Scan QR from screenshot / gallery")
                }
                Text(
                    "For a QR code shown on this phone, take a screenshot and select it above.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (!showCamera && !scanComplete) {
                    OutlinedButton(
                        onClick = {
                            if (hasCameraPermission) showCamera = true
                            else permissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Use camera to scan another screen")
                    }
                }
                if (showCamera && hasCameraPermission && !scanComplete) {
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().height(300.dp),
                        factory = { viewContext ->
                            val previewView = PreviewView(viewContext).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
                            val future = ProcessCameraProvider.getInstance(viewContext)
                            future.addListener({
                                try {
                                    val provider = future.get()
                                    boundCameraProvider = provider
                                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()
                                    analysis.setAnalyzer(cameraExecutor) { proxy ->
                                        val mediaImage = proxy.image
                                        if (mediaImage == null || scanComplete) {
                                            proxy.close()
                                        } else {
                                            val input = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
                                            scanner.process(input)
                                                .addOnSuccessListener { barcodes ->
                                                    val raw = barcodes.firstOrNull { it.format == Barcode.FORMAT_QR_CODE }?.rawValue
                                                    if (!raw.isNullOrBlank() && !scanComplete) {
                                                        scanComplete = true
                                                        onQrScanned(classifyUniversalQr(raw))
                                                    }
                                                }
                                                .addOnFailureListener { cameraError = "Could not read this QR code. Try again." }
                                                .addOnCompleteListener { proxy.close() }
                                        }
                                    }
                                    provider.unbindAll()
                                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                                } catch (e: Exception) {
                                    cameraError = "Camera could not start: ${e.localizedMessage ?: "unknown error"}"
                                }
                            }, ContextCompat.getMainExecutor(viewContext))
                            previewView
                        }
                    )
                    Text("Point the camera at a QR code displayed on another device.", style = MaterialTheme.typography.bodySmall)
                } else if (permissionDenied) {
                    Text("Camera permission was denied. Allow camera access in Android settings, then try again.")
                }
                cameraError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onDismiss, contentPadding = PaddingValues(horizontal = 16.dp)) { Text("Close") }
        },
        dismissButton = {
            if (permissionDenied) Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Try again") }
        }
    )
}

/**
 * Classifies common provider QR formats without retaining or returning the raw payload.
 * Provider labels are hints only: QR contents are untrusted and never become credentials.
 */
fun classifyUniversalQr(rawValue: String): UniversalQrScanResult {
    val trimmed = rawValue.trim()
    val lower = Uri.decode(trimmed).lowercase()
    val host = runCatching { Uri.parse(trimmed).host?.lowercase().orEmpty() }.getOrDefault("")
    val haystack = "$host $lower"

    val match = when {
        "deriv.com" in haystack || "derivws.com" in haystack || "binary.com" in haystack ->
            Triple("Deriv", "DERIV", "DERIV")
        "ctrader" in haystack || "spotware" in haystack ->
            Triple("cTrader", "CTRADER", "CTRADER")
        Regex("""\b(mt5|metatrader\s*5)\b""").containsMatchIn(haystack) ->
            Triple("MetaTrader 5 (MT5)", "METATRADER_5", "METATRADER_5")
        Regex("""\b(mt4|metatrader\s*4)\b""").containsMatchIn(haystack) ->
            Triple("MetaTrader 4 (MT4)", "METATRADER_4", "METATRADER_4")
        "metatrader" in haystack || "metaquotes" in haystack ->
            Triple("MetaTrader (version not identified)", "", "")
        "exness" in haystack -> Triple("Exness", "", "")
        "oanda" in haystack -> Triple("OANDA", "OANDA", "OANDA")
        "binance" in haystack -> Triple("Binance", "BINANCE", "BINANCE")
        "coinbase" in haystack -> Triple("Coinbase", "COINBASE", "COINBASE")
        "interactivebrokers" in haystack || "ibkr" in haystack -> Triple("Interactive Brokers", "INTERACTIVE_BROKERS", "INTERACTIVE_BROKERS")
        "tradingview" in haystack -> Triple("TradingView", "TRADINGVIEW", "TRADINGVIEW")
        else -> Triple("Unknown / Custom provider", "", "")
    }

    val kind = when {
        lower.startsWith("otpauth://") -> "Authenticator QR (not a broker connection)"
        lower.startsWith("wc:") -> "WalletConnect request (requires wallet-specific approval)"
        lower.startsWith("https://") || lower.startsWith("http://") -> "Web link / provider handoff"
        lower.startsWith("data:") -> "Encoded data payload"
        else -> "Text or provider-specific payload"
    }
    val message = when {
        kind.startsWith("Authenticator") -> "This is an authenticator setup QR, not a broker connector."
        kind.startsWith("WalletConnect") -> "Wallet connection requests are not supported by the broker connector."
        match.first.startsWith("MetaTrader (version") -> "MetaTrader detected, but the QR does not clearly identify MT4 or MT5. Choose the version manually."
        match.first == "Unknown / Custom provider" -> "Provider not recognised. Do not open unknown links or enter secrets into an unverified page."
        else -> "Provider classification is a hint only. Verify the broker and server independently; no authentication has occurred."
    }
    return UniversalQrScanResult(
        provider = match.first,
        kind = kind,
        message = message,
        brokerTypeKey = match.second.ifBlank { null }
    )
}
