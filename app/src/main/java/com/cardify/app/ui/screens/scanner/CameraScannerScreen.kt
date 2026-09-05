package com.cardify.app.ui.screens.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cardify.app.R
import com.cardify.app.barcode.BarcodeScannerHelper
import com.cardify.app.barcode.CardBounds
import com.cardify.app.barcode.ScannedBarcodeResult
import com.cardify.app.ui.components.rememberHapticHelper
import com.cardify.app.ui.theme.OnestFamily
import com.cardify.app.ui.theme.PillShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.util.concurrent.Executors

@Composable
fun CameraScannerScreen(
    viewModel: CameraScannerViewModel,
    onNavigateBack: () -> Unit,
    onBarcodeScanned: (value: String, format: String) -> Unit,
    onNavigateToManualAdd: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val isTorchOn by viewModel.isTorchOn.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()

    var isCameraActive by remember { mutableStateOf(false) }
    var detectedBarcodeResult by remember { mutableStateOf<ScannedBarcodeResult?>(null) }
    var cameraRotatedResolution by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val safeOnNavigateBack: () -> Unit = {
        isCameraActive = false
        onNavigateBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            isCameraActive = false
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
        if (isGranted) {
            isCameraActive = true
        }
    }

    // Gallery Photo Picker
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.processImageUri(context, uri)
        }
    }

    // Document/File Picker
    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.processImageUri(context, uri)
        }
    }

    // Defer camera hardware initialization until slide transition settles (250ms)
    LaunchedEffect(Unit) {
        viewModel.resetScanner()
        detectedBarcodeResult = null
        if (hasCameraPermission) {
            delay(250)
            isCameraActive = true
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.navigationEvents.collectLatest { event ->
            when (event) {
                is ScannerNavigationEvent.OnBarcodeScanned -> {
                    isCameraActive = false
                    onBarcodeScanned(event.value, event.formatName)
                }
                is ScannerNavigationEvent.ShowToast -> {
                    Toast.makeText(context, event.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val hapticHelper = rememberHapticHelper()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        var cameraInstance by remember { mutableStateOf<Camera?>(null) }

        if (hasCameraPermission) {
            if (isCameraActive) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        val cameraExecutor = Executors.newSingleThreadExecutor()

                        cameraProviderFuture.addListener({
                            val cameraProvider = cameraProviderFuture.get()

                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }

                            val imageAnalysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()

                            imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                try {
                                    val rotation = imageProxy.imageInfo.rotationDegrees
                                    val rotW = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
                                    val rotH = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height
                                    cameraRotatedResolution = Pair(rotW, rotH)

                                    BarcodeScannerHelper.processImageProxyAsync(imageProxy) { result ->
                                        if (result != null) {
                                            detectedBarcodeResult = result
                                            viewModel.onBarcodeDetected(result, ctx)
                                        }
                                    }
                                } catch (_: Throwable) {
                                    imageProxy.close()
                                }
                            }

                            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                            try {
                                cameraProvider.unbindAll()
                                val cam = cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    cameraSelector,
                                    preview,
                                    imageAnalysis
                                )
                                cameraInstance = cam
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }, ContextCompat.getMainExecutor(ctx))

                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Sync torch state with camera
                LaunchedEffect(isTorchOn, cameraInstance) {
                    cameraInstance?.cameraControl?.enableTorch(isTorchOn)
                }
            }

            // Telegram-style Barcode Reticle & Laser Viewfinder
            TelegramBarcodeViewfinder(
                barcodeResult = detectedBarcodeResult,
                cameraResolution = cameraRotatedResolution
            )
        } else {
            // Permission Request State
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.VideocamOff,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.camera_permission_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.camera_permission_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = {
                        hapticHelper.performClick()
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    shape = PillShape
                ) {
                    Text(
                        text = stringResource(R.string.grant_permission_action),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Top App Bar Controls (styled identically to AI-scan)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledIconButton(
                onClick = {
                    hapticHelper.performClick()
                    safeOnNavigateBack()
                },
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Black.copy(alpha = 0.5f))
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }

            // Mode Badge
            Surface(
                shape = PillShape,
                color = Color.Black.copy(alpha = 0.6f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.scan_action),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = OnestFamily
                        ),
                        color = Color.White
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasCameraPermission) {
                    FilledIconButton(
                        onClick = {
                            hapticHelper.performClick()
                            viewModel.toggleTorch()
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (isTorchOn) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.5f)
                        )
                    ) {
                        Icon(
                            imageVector = if (isTorchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                            contentDescription = stringResource(R.string.torch_action),
                            tint = Color.White
                        )
                    }
                }

                FilledIconButton(
                    onClick = {
                        hapticHelper.performClick()
                        isCameraActive = false
                        onNavigateToManualAdd()
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Black.copy(alpha = 0.5f))
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.manual_action), tint = Color.White)
                }
            }
        }

        // Bottom Controls Bar (styled identically to AI-scan)
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
                .widthIn(max = 500.dp)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            shape = PillShape,
            color = Color.Black.copy(alpha = 0.65f),
            tonalElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = {
                        hapticHelper.performClick()
                        galleryLauncher.launch("image/*")
                    },
                    shape = PillShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White.copy(alpha = 0.18f),
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.gallery_action),
                        fontWeight = FontWeight.Bold,
                        fontFamily = OnestFamily
                    )
                }

                FilledTonalButton(
                    onClick = {
                        hapticHelper.performClick()
                        fileLauncher.launch(arrayOf("image/*", "application/pdf"))
                    },
                    shape = PillShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White.copy(alpha = 0.18f),
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.files_action),
                        fontWeight = FontWeight.Bold,
                        fontFamily = OnestFamily
                    )
                }
            }
        }

        // Loading Overlay
        if (isProcessing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.barcode_recognition_toast),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * Modern Telegram-style barcode/QR scanner overlay:
 * - Stays centered while searching (does NOT follow card boundaries).
 * - Dynamically snaps onto and highlights the QR/barcode itself when detected.
 */
@Composable
private fun TelegramBarcodeViewfinder(
    barcodeResult: ScannedBarcodeResult?,
    cameraResolution: Pair<Int, Int>?
) {
    val density = LocalDensity.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val isDetected = barcodeResult != null

    val infiniteTransition = rememberInfiniteTransition(label = "laserAnim")
    val laserProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "laserPosition"
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenW = maxWidth
        val screenH = maxHeight
        val screenWPx = with(density) { screenW.toPx() }
        val screenHPx = with(density) { screenH.toPx() }

        // Default centered scanning window
        val defaultWidthPx = screenWPx * 0.82f
        val defaultHeightPx = defaultWidthPx * 0.62f
        val defaultLeftPx = (screenWPx - defaultWidthPx) / 2f
        val defaultTopPx = (screenHPx - defaultHeightPx) / 2f - with(density) { 36.dp.toPx() }

        val targetLeftPx: Float
        val targetTopPx: Float
        val targetWidthPx: Float
        val targetHeightPx: Float

        if (barcodeResult?.boundingBox != null && cameraResolution != null) {
            val box = barcodeResult.boundingBox
            val rotW = cameraResolution.first
            val rotH = cameraResolution.second

            val normLeft = box.left.toFloat() / rotW
            val normTop = box.top.toFloat() / rotH
            val normWidth = box.width().toFloat() / rotW
            val normHeight = box.height().toFloat() / rotH

            val rawBounds = CardBounds(normLeft, normTop, normWidth, normHeight)
            val screenBounds = rawBounds.toScreenBounds(screenWPx, screenHPx, rotW, rotH)

            // Add Telegram-style comfortable padding around the barcode
            val padPx = with(density) { 24.dp.toPx() }
            val minSizePx = with(density) { 90.dp.toPx() }
            val codeW = (screenWPx * screenBounds.width + padPx * 2).coerceIn(minSizePx, screenWPx * 0.95f)
            val codeH = (screenHPx * screenBounds.height + padPx * 2).coerceIn(minSizePx * 0.45f, screenHPx * 0.85f)

            val centerX = screenWPx * screenBounds.centerX
            val centerY = screenHPx * screenBounds.centerY

            targetWidthPx = codeW
            targetHeightPx = codeH
            targetLeftPx = centerX - codeW / 2f
            targetTopPx = centerY - codeH / 2f
        } else {
            targetWidthPx = defaultWidthPx
            targetHeightPx = defaultHeightPx
            targetLeftPx = defaultLeftPx
            targetTopPx = defaultTopPx
        }

        val animLeft by animateFloatAsState(
            targetValue = targetLeftPx,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
            label = "t_left"
        )
        val animTop by animateFloatAsState(
            targetValue = targetTopPx,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
            label = "t_top"
        )
        val animWidth by animateFloatAsState(
            targetValue = targetWidthPx,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
            label = "t_width"
        )
        val animHeight by animateFloatAsState(
            targetValue = targetHeightPx,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
            label = "t_height"
        )

        val frameLeftDp = with(density) { animLeft.toDp() }
        val frameTopDp = with(density) { animTop.toDp() }
        val frameWidthDp = with(density) { animWidth.toDp() }
        val frameHeightDp = with(density) { animHeight.toDp() }

        // Telegram-style Highlight Reticle
        Box(
            modifier = Modifier
                .offset(x = frameLeftDp, y = frameTopDp)
                .size(width = frameWidthDp, height = frameHeightDp)
        ) {
            val borderColor = if (isDetected) primaryColor else Color.White.copy(alpha = 0.75f)
            val borderWidth = if (isDetected) 3.dp else 2.dp
            val cornerRadius = if (isDetected) 18.dp else 24.dp

            // Ambient glow when barcode is detected
            if (isDetected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .shadow(
                            elevation = 16.dp,
                            shape = RoundedCornerShape(cornerRadius),
                            spotColor = primaryColor,
                            ambientColor = primaryColor
                        )
                )
            }

            // Main Border
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = borderWidth,
                        color = borderColor,
                        shape = RoundedCornerShape(cornerRadius)
                    )
            )

            // Scanning Laser Line (only when actively searching)
            if (!isDetected) {
                val laserY = frameHeightDp * laserProgress
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = laserY)
                        .height(3.dp)
                        .padding(horizontal = 12.dp)
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    primaryColor.copy(alpha = 0.7f),
                                    primaryColor,
                                    primaryColor.copy(alpha = 0.7f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }

            // Corner accent ticks
            ReticleCornerTicks(
                color = borderColor,
                strokeWidth = if (isDetected) 3.5.dp else 2.5.dp,
                cornerLength = if (isDetected) 20.dp else 24.dp
            )
        }

        // Status badge / Hint text
        if (barcodeResult != null) {
            val is2D = barcodeResult.format.is2D
            val labelText = if (is2D) {
                stringResource(R.string.scanner_qr_detected)
            } else {
                stringResource(R.string.scanner_barcode_detected)
            }

            val badgeTopDp = (frameTopDp + frameHeightDp + 16.dp).coerceIn(
                80.dp,
                screenH - with(density) { 140.dp }
            )

            Surface(
                shape = PillShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = badgeTopDp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = OnestFamily
                        )
                    )
                }
            }
        } else {
            // Hint below central frame
            val hintTopDp = (frameTopDp + frameHeightDp + 20.dp).coerceIn(
                80.dp,
                screenH - with(density) { 140.dp }
            )
            Surface(
                shape = PillShape,
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = hintTopDp)
            ) {
                Text(
                    text = stringResource(R.string.scanner_hint_align_barcode),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color.White.copy(alpha = 0.85f),
                        fontWeight = FontWeight.Medium,
                        fontFamily = OnestFamily
                    ),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun ReticleCornerTicks(
    color: Color,
    strokeWidth: Dp,
    cornerLength: Dp
) {
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        val strokePx = strokeWidth.toPx()
        val lengthPx = cornerLength.toPx()
        val w = size.width
        val h = size.height

        // Top-left
        drawLine(color, Offset(0f, 0f), Offset(lengthPx, 0f), strokePx)
        drawLine(color, Offset(0f, 0f), Offset(0f, lengthPx), strokePx)

        // Top-right
        drawLine(color, Offset(w, 0f), Offset(w - lengthPx, 0f), strokePx)
        drawLine(color, Offset(w, 0f), Offset(w, lengthPx), strokePx)

        // Bottom-left
        drawLine(color, Offset(0f, h), Offset(lengthPx, h), strokePx)
        drawLine(color, Offset(0f, h), Offset(0f, h - lengthPx), strokePx)

        // Bottom-right
        drawLine(color, Offset(w, h), Offset(w - lengthPx, h), strokePx)
        drawLine(color, Offset(w, h), Offset(w, h - lengthPx), strokePx)
    }
}
