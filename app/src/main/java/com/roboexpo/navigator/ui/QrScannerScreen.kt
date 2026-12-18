package com.roboexpo.navigator.ui

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.roboexpo.navigator.R
import com.roboexpo.navigator.domain.positioning.QrPayloadParser
import com.roboexpo.navigator.ui.components.CampusBackdropContainer
import com.roboexpo.navigator.ui.components.DishaSetuSectionCard
import com.roboexpo.navigator.ui.components.DishaSetuTopBar
import com.roboexpo.navigator.ui.components.InlineNoticeBanner
import com.roboexpo.navigator.ui.components.NoticeTone
import com.roboexpo.navigator.ui.theme.DishaSetuBrand
import com.roboexpo.navigator.ui.theme.DishaSetuTokens
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** QR scanner with permission guidance, on-device scanning, and a manual-location fallback. */
@Composable
fun QrScannerScreen(
    validNodeIds: Set<String>,
    onNodeScanned: (String) -> Unit,
    onPickManually: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val hapticFeedback = LocalHapticFeedback.current
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    var scannerPaused by rememberSaveable { mutableStateOf(false) }
    var scanErrorResource by rememberSaveable { mutableIntStateOf(0) }
    var cameraErrorResource by rememberSaveable { mutableIntStateOf(0) }
    var cameraRetry by rememberSaveable { mutableIntStateOf(0) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchEnabled by rememberSaveable { mutableStateOf(false) }
    var scanHandled by rememberSaveable { mutableStateOf(false) }
    val hasCamera = remember {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
        permissionDenied = !granted
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        permissionGranted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (permissionGranted) permissionDenied = false
    }

    when {
        !hasCamera -> CameraUnavailableScreen(onPickManually, onBack)
        !permissionGranted -> CameraPermissionScreen(
            context = context,
            permissionDenied = permissionDenied,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onPickManually = onPickManually,
            onBack = onBack,
        )
        else -> {
            val manualLabel = stringResource(R.string.pick_manually_instead)
            val scannerLabel = stringResource(R.string.scanner_content_description)
            ScannerCameraContent(
                scannerPaused = scannerPaused || scanHandled,
                camera = camera,
                torchEnabled = torchEnabled,
                cameraErrorResource = cameraErrorResource,
                scanErrorResource = scanErrorResource,
                cameraRetry = cameraRetry,
                manualLabel = manualLabel,
                scannerLabel = scannerLabel,
                onCameraReady = { camera = it },
                onToggleTorch = {
                    val targetCamera = camera
                    if (targetCamera?.cameraInfo?.hasFlashUnit() == true) {
                        torchEnabled = !torchEnabled
                        targetCamera.cameraControl.enableTorch(torchEnabled)
                    }
                },
                onPayload = { payload ->
                    val nodeId = QrPayloadParser.parseNodeId(payload)
                    when {
                        nodeId == null -> {
                            scannerPaused = true
                            scanErrorResource = R.string.qr_invalid_format
                        }
                        nodeId !in validNodeIds -> {
                            scannerPaused = true
                            scanErrorResource = R.string.qr_unknown_node
                        }
                        !scanHandled -> {
                            scanHandled = true
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            onNodeScanned(nodeId)
                        }
                    }
                },
                onRetryScan = {
                    scannerPaused = false
                    scanErrorResource = 0
                },
                onRetryCamera = {
                    camera = null
                    cameraErrorResource = 0
                    cameraRetry++
                },
                onCameraError = { cameraErrorResource = it },
                onPickManually = onPickManually,
                onBack = onBack,
            )
        }
    }
}

@Composable
private fun CameraUnavailableScreen(onPickManually: () -> Unit, onBack: () -> Unit) {
    ScannerMessageScreen(
        title = stringResource(R.string.camera_unavailable_title),
        message = stringResource(R.string.camera_unavailable_message),
        primaryAction = stringResource(R.string.choose_manually),
        onPrimaryAction = onPickManually,
        onBack = onBack,
    )
}

@Composable
private fun CameraPermissionScreen(
    context: Context,
    permissionDenied: Boolean,
    onRequestPermission: () -> Unit,
    onPickManually: () -> Unit,
    onBack: () -> Unit,
) {
    val activity = context.findActivity()
    val shouldShowRationale = activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true
    val permanentlyDenied = permissionDenied && !shouldShowRationale
    val permissionMessage = when {
        permanentlyDenied -> stringResource(R.string.camera_permission_settings_message)
        permissionDenied -> stringResource(R.string.camera_permission_denied_message)
        else -> stringResource(R.string.camera_permission_rationale)
    }

    CampusBackdropContainer {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                DishaSetuTopBar(
                    title = stringResource(R.string.scanner_title),
                    onBack = onBack,
                )
            },
        ) { contentPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(DishaSetuTokens.spacing.xl),
                verticalArrangement = Arrangement.Center,
            ) {
                DishaSetuSectionCard {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_qr_code_scanner),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.camera_permission_title),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (permissionDenied) {
                        InlineNoticeBanner(
                            text = permissionMessage,
                            tone = NoticeTone.WARNING,
                        )
                    } else {
                        Text(
                            text = permissionMessage,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = {
                            if (permanentlyDenied) {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts(PACKAGE_SCHEME, context.packageName, null),
                                )
                                context.startActivity(intent)
                            } else {
                                onRequestPermission()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DishaSetuTokens.spacing.primaryButtonHeight),
                        shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                    ) {
                        Text(
                            if (permanentlyDenied) {
                                stringResource(R.string.open_app_settings)
                            } else {
                                stringResource(R.string.allow_camera)
                            },
                        )
                    }
                    OutlinedButton(
                        onClick = onPickManually,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DishaSetuTokens.spacing.primaryButtonHeight),
                        shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                    ) {
                        Text(stringResource(R.string.pick_manually_instead))
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerMessageScreen(
    title: String,
    message: String,
    primaryAction: String,
    onPrimaryAction: () -> Unit,
    onBack: () -> Unit,
) {
    CampusBackdropContainer {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                DishaSetuTopBar(
                    title = stringResource(R.string.scanner_title),
                    onBack = onBack,
                )
            },
        ) { contentPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(DishaSetuTokens.spacing.xl),
                verticalArrangement = Arrangement.Center,
            ) {
                DishaSetuSectionCard {
                    InlineNoticeBanner(
                        text = title,
                        tone = NoticeTone.WARNING,
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onPrimaryAction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DishaSetuTokens.spacing.primaryButtonHeight),
                        shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                    ) {
                        Text(primaryAction)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerCameraContent(
    scannerPaused: Boolean,
    camera: Camera?,
    torchEnabled: Boolean,
    cameraErrorResource: Int,
    scanErrorResource: Int,
    cameraRetry: Int,
    manualLabel: String,
    scannerLabel: String,
    onCameraReady: (Camera) -> Unit,
    onToggleTorch: () -> Unit,
    onPayload: (String) -> Unit,
    onRetryScan: () -> Unit,
    onRetryCamera: () -> Unit,
    onCameraError: (Int) -> Unit,
    onPickManually: () -> Unit,
    onBack: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        key(cameraRetry) {
            CameraPreview(
                scannerPaused = scannerPaused,
                onCameraReady = onCameraReady,
                onPayload = onPayload,
                onCameraError = onCameraError,
            )
        }
        ScanFrameOverlay(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = scannerLabel },
        )
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            shape = RoundedCornerShape(DishaSetuTokens.radii.lg),
            color = SCANNER_OVERLAY_SURFACE,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(DishaSetuTokens.spacing.minTouchTarget),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.navigate_back),
                            tint = Color.White,
                        )
                    }
                    Text(
                        text = stringResource(R.string.scanner_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                }
                Text(
                    text = stringResource(R.string.scanner_instruction),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            shape = RoundedCornerShape(DishaSetuTokens.radii.lg),
            color = SCANNER_OVERLAY_SURFACE,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    cameraErrorResource != 0 -> {
                        Text(
                            text = stringResource(cameraErrorResource),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = onRetryCamera,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
                            shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                        ) {
                            Text(stringResource(R.string.retry_camera))
                        }
                    }
                    scanErrorResource != 0 -> {
                        Text(
                            text = stringResource(scanErrorResource),
                            style = MaterialTheme.typography.bodyMedium,
                            color = DishaSetuBrand.LaunchGoldAccent,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = onRetryScan,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
                            shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                        ) {
                            Text(stringResource(R.string.scan_again))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (camera?.cameraInfo?.hasFlashUnit() == true) {
                        OutlinedButton(
                            onClick = onToggleTorch,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
                            shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_flashlight),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(
                                    if (torchEnabled) R.string.torch_turn_off else R.string.torch_turn_on,
                                ),
                            )
                        }
                    }
                    Button(
                        onClick = onPickManually,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
                        shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                    ) {
                        Text(manualLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanFrameOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val frameSize = size.minDimension * SCAN_FRAME_SIZE_RATIO
        val frameTopLeft = Offset(
            x = (size.width - frameSize) / CENTERING_DIVISOR,
            y = (size.height - frameSize) / CENTERING_DIVISOR,
        )
        val cornerRadius = SCAN_FRAME_CORNER_DP.dp.toPx()
        val cutout = Path().apply {
            addRoundRect(
                RoundRect(
                    left = frameTopLeft.x,
                    top = frameTopLeft.y,
                    right = frameTopLeft.x + frameSize,
                    bottom = frameTopLeft.y + frameSize,
                    cornerRadius = CornerRadius(cornerRadius, cornerRadius),
                ),
            )
        }
        clipPath(cutout, clipOp = ClipOp.Difference) {
            drawRect(Color.Black.copy(alpha = SCRIM_ALPHA))
        }
        drawRoundRect(
            color = Color.White.copy(alpha = 0.85f),
            topLeft = frameTopLeft,
            size = Size(frameSize, frameSize),
            cornerRadius = CornerRadius(cornerRadius),
            style = Stroke(width = SCAN_FRAME_STROKE_DP.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
@androidx.annotation.OptIn(ExperimentalGetImage::class)
private fun CameraPreview(
    scannerPaused: Boolean,
    onCameraReady: (Camera) -> Unit,
    onPayload: (String) -> Unit,
    onCameraError: (Int) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val latestOnCameraReady by rememberUpdatedState(onCameraReady)
    val latestOnPayload by rememberUpdatedState(onPayload)
    val latestOnCameraError by rememberUpdatedState(onCameraError)
    val latestScannerPaused by rememberUpdatedState(scannerPaused)
    val scanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build(),
        )
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val processing = remember { AtomicBoolean(false) }
    val disposed = remember { AtomicBoolean(false) }
    val previewView = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    val currentProvider by rememberUpdatedState(provider)

    AndroidView(
        factory = {
            val providerFuture = ProcessCameraProvider.getInstance(context)
            providerFuture.addListener(
                {
                    if (disposed.get()) return@addListener
                    try {
                        val cameraProvider = providerFuture.get()
                        if (disposed.get()) return@addListener
                        provider = cameraProvider
                        val preview = Preview.Builder().build().apply {
                            setSurfaceProvider(previewView.surfaceProvider)
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                            if (
                                latestScannerPaused ||
                                !processing.compareAndSet(false, true)
                            ) {
                                imageProxy.close()
                                return@setAnalyzer
                            }
                            val mediaImage = imageProxy.image
                            if (mediaImage == null) {
                                processing.set(false)
                                imageProxy.close()
                                return@setAnalyzer
                            }
                            try {
                                val inputImage = InputImage.fromMediaImage(
                                    mediaImage,
                                    imageProxy.imageInfo.rotationDegrees,
                                )
                                scanner.process(inputImage)
                                    .addOnSuccessListener { barcodes ->
                                        barcodes.firstOrNull { it.format == Barcode.FORMAT_QR_CODE }
                                            ?.rawValue
                                            ?.let(latestOnPayload)
                                    }
                                    .addOnFailureListener { error ->
                                        Log.e(TAG, "On-device QR scan failed.", error)
                                        latestOnCameraError(R.string.qr_processing_error)
                                    }
                                    .addOnCompleteListener {
                                        processing.set(false)
                                        imageProxy.close()
                                    }
                            } catch (error: IllegalArgumentException) {
                                processing.set(false)
                                imageProxy.close()
                                Log.e(TAG, "Camera frame could not be decoded.", error)
                                latestOnCameraError(R.string.qr_processing_error)
                            }
                        }
                        cameraProvider.unbindAll()
                        val boundCamera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis,
                        )
                        latestOnCameraReady(boundCamera)
                    } catch (error: Exception) {
                        Log.e(TAG, "Could not start the venue QR camera.", error)
                        latestOnCameraError(R.string.camera_start_failed)
                    }
                },
                mainExecutor,
            )
            previewView
        },
        modifier = Modifier.fillMaxSize(),
    )

    DisposableEffect(scanner, analysisExecutor) {
        onDispose {
            disposed.set(true)
            currentProvider?.unbindAll()
            scanner.close()
            analysisExecutor.shutdown()
        }
    }
}

private fun Context.findActivity(): android.app.Activity? {
    var currentContext: Context = this
    while (currentContext is ContextWrapper) {
        if (currentContext is android.app.Activity) return currentContext
        currentContext = currentContext.baseContext
    }
    return null
}

private const val TAG = "QrScannerScreen"
private const val PACKAGE_SCHEME = "package"
private val SCANNER_OVERLAY_SURFACE = Color(0xCC0A192F)
private const val SCRIM_ALPHA = 0.52f
private const val SCAN_FRAME_SIZE_RATIO = 0.68f
private const val CENTERING_DIVISOR = 2f
private const val SCAN_FRAME_CORNER_DP = 24
private const val SCAN_FRAME_STROKE_DP = 3
