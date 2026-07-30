package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import co.touchlab.kermit.Logger
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private val logger = Logger.withTag("QrLoginScanner")

actual fun isQrLoginScannerAvailable(): Boolean = true

/**
 * Lector de QR con CameraX para la vista previa y ZXing para descodificar.
 *
 * El permiso de cámara se pide al abrir, no al arrancar la app: aquí el motivo se ve solo. Si el
 * usuario dice que no, la pantalla lo explica y ofrece volver — no se insiste con un segundo
 * diálogo, que el sistema ya no enseñaría de todas formas.
 */
@Composable
actual fun QrLoginScanner(
    onScanned: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        permissionDenied = !granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        when {
            hasPermission -> CameraPreviewWithDecoder(onScanned = onScanned)
            permissionDenied -> CameraPermissionDenied(onDismiss = onDismiss)
            else -> Unit // El diálogo del sistema está encima; no hace falta pintar nada.
        }

        if (hasPermission) ScannerOverlay()

        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close scanner",
                tint = Color.White
            )
        }
    }
}

@Composable
private fun CameraPreviewWithDecoder(onScanned: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Un solo hilo para descodificar: el análisis va en STRATEGY_KEEP_ONLY_LATEST, así que los
    // fotogramas que lleguen mientras se descodifica se tiran en vez de acumularse.
    val executor = remember { Executors.newSingleThreadExecutor() }

    // El QR se queda delante de la cámara mucho después de haber acertado. Sin esto, `onScanned`
    // se dispararía en cada fotograma y arrancaría un login por cada uno.
    val alreadyScanned = remember { AtomicBoolean(false) }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(Unit) {
        onDispose { executor.shutdown() }
    }

    LaunchedEffect(Unit) {
        val cameraProvider = try {
            val future = ProcessCameraProvider.getInstance(context)
            suspendCancellableCoroutine<ProcessCameraProvider> { continuation ->
                future.addListener(
                    {
                        runCatching { future.get() }
                            .onSuccess { continuation.resume(it) }
                            .onFailure { continuation.resumeWithException(it) }
                    },
                    ContextCompat.getMainExecutor(context)
                )
            }
        } catch (e: Exception) {
            logger.e(e) { "No se pudo abrir la cámara" }
            return@LaunchedEffect
        }

        val preview = androidx.camera.core.Preview.Builder().build().also {
            it.surfaceProvider = previewView.surfaceProvider
        }

        // 1280×720 es de sobra para un QR y descodifica bastante más rápido que la resolución
        // nativa del sensor.
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            android.util.Size(1280, 720),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()

        val reader = QRCodeReader()
        analysis.setAnalyzer(executor) { imageProxy ->
            if (alreadyScanned.get()) {
                imageProxy.close()
                return@setAnalyzer
            }
            val text = imageProxy.decodeQrOrNull(reader)
            imageProxy.close()
            if (text != null && alreadyScanned.compareAndSet(false, true)) {
                previewView.post { onScanned(text) }
            }
        }

        try {
            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                analysis
            )
        } catch (e: Exception) {
            logger.e(e) { "No se pudo enlazar la cámara al ciclo de vida" }
        }
    }

    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
}

/**
 * Descodifica el plano de luminancia del fotograma. Se usa sólo el plano Y (escala de grises), que
 * es justo lo que ZXing necesita: convertir a RGB sería trabajo tirado.
 */
private fun ImageProxy.decodeQrOrNull(reader: QRCodeReader): String? {
    val plane = planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)

    val source = PlanarYUVLuminanceSource(
        bytes,
        plane.rowStride,
        height,
        0,
        0,
        width.coerceAtMost(plane.rowStride),
        height,
        false
    )

    val hints = mapOf(DecodeHintType.TRY_HARDER to true)
    return try {
        reader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text
    } catch (e: Exception) {
        // NotFoundException en cada fotograma sin QR: es el caso normal, no un fallo.
        null
    } finally {
        reader.reset()
    }
}

/** Marco central, para que se vea dónde hay que poner el código. */
@Composable
private fun ScannerOverlay() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(240.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.06f))
            )
            Text(
                text = "Point the camera at the QR code from\nSettings → Security → " +
                    "Create new app password",
                color = Color.White,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 24.dp, start = 32.dp, end = 32.dp)
            )
        }
    }
}

@Composable
private fun CameraPermissionDenied(onDismiss: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Camera access is needed to scan the login code. You can grant it in " +
                "Android Settings → Apps → Nextcloud Apps → Permissions, or sign in with your " +
                "server address instead.",
            color = Color.White,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge
        )
        Button(
            onClick = onDismiss,
            modifier = Modifier
                .padding(top = 24.dp)
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("Back to login")
        }
    }
}
