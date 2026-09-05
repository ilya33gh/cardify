package com.cardify.app.ui.screens.aicapture

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cardify.app.R
import com.cardify.app.barcode.BarcodeScannerHelper
import com.cardify.app.barcode.CardBounds
import com.cardify.app.barcode.CardDetectorHelper
import com.cardify.app.barcode.ScannedBarcodeResult
import com.cardify.app.data.local.AiSettingsHelper
import com.cardify.app.domain.model.AiCardRecognitionResult
import com.cardify.app.ui.components.rememberHapticHelper
import com.cardify.app.ui.theme.OnestFamily
import com.cardify.app.ui.theme.PillShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.util.concurrent.Executors

@Composable
fun AiCardCaptureScreen(
    viewModel: AiCardCaptureViewModel,
    onNavigateBack: () -> Unit,
    onCardRecognized: (result: AiCardRecognitionResult, barcodeValue: String?, barcodeFormat: String?) -> Unit,
    onContinueManual: (barcodeValue: String?, barcodeFormat: String?) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hapticHelper = rememberHapticHelper()
    val uiState by viewModel.uiState.collectAsState()
    val isAnalyzing = uiState.step == AiCaptureStep.ANALYZING

    var isCameraActive by remember { mutableStateOf(false) }
    var imageCaptureInstance by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraInstance by remember { mutableStateOf<Camera?>(null) }
    var cameraProviderInstance by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    var detectedCardBounds by remember { mutableStateOf<CardBounds?>(null) }
    var cameraRotatedResolution by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val cardDetector = remember { CardDetectorHelper.createDetector() }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            isCameraActive = false
            cameraProviderInstance?.unbindAll()
            cameraExecutor.shutdown()
            cardDetector.reset()
        }
    }

    LaunchedEffect(isAnalyzing) {
        if (isAnalyzing) {
            cameraInstance?.cameraControl?.enableTorch(false)
            cameraProviderInstance?.unbindAll()
        }
    }

    LaunchedEffect(uiState.step) {
        cardDetector.reset()
        detectedCardBounds = null
    }

    LaunchedEffect(uiState.scannedBarcode) {
        if (uiState.scannedBarcode != null) {
            hapticHelper.performClick()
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

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.processGalleryImage(context, uri)
        }
    }

    LaunchedEffect(Unit) {
        if (hasCameraPermission) {
            delay(200)
            isCameraActive = true
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.navigationEvents.collectLatest { event ->
            when (event) {
                is AiCaptureNavigationEvent.OnRecognitionSuccess -> {
                    isCameraActive = false
                    cameraProviderInstance?.unbindAll()
                    onCardRecognized(event.result, event.barcodeValue, event.barcodeFormat)
                }
                is AiCaptureNavigationEvent.OnContinueManual -> {
                    isCameraActive = false
                    cameraProviderInstance?.unbindAll()
                    onContinueManual(event.barcodeValue, event.barcodeFormat)
                }
                is AiCaptureNavigationEvent.OnNavigateBack -> {
                    isCameraActive = false
                    cameraProviderInstance?.unbindAll()
                    onNavigateBack()
                }
                is AiCaptureNavigationEvent.ShowToast -> {
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isAnalyzing) MaterialTheme.colorScheme.background else Color.Black)
    ) {
        if (hasCameraPermission) {
            if (isCameraActive && !isAnalyzing) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

                        cameraProviderFuture.addListener({
                            val cameraProvider = cameraProviderFuture.get()
                            cameraProviderInstance = cameraProvider

                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }

                            val imageCapture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                .build()
                            imageCaptureInstance = imageCapture

                            val imageAnalysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()

                            imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                try {
                                    val rotation = imageProxy.imageInfo.rotationDegrees
                                    val rotW = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
                                    val rotH = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height
                                    cameraRotatedResolution = Pair(rotW, rotH)

                                    BarcodeScannerHelper.processImageProxyAsync(imageProxy, autoClose = false) { barcodeResult ->
                                        if (barcodeResult != null) {
                                            viewModel.onBarcodeDetected(barcodeResult)
                                        }
                                        cardDetector.processFrame(imageProxy, barcodeResult, autoClose = true) { bounds ->
                                            detectedCardBounds = bounds
                                        }
                                    }
                                } catch (_: Throwable) {
                                    try { imageProxy.close() } catch (_: Throwable) {}
                                }
                            }

                            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                            try {
                                cameraProvider.unbindAll()
                                val cam = cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    cameraSelector,
                                    preview,
                                    imageCapture,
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

                LaunchedEffect(uiState.isTorchOn, cameraInstance) {
                    cameraInstance?.cameraControl?.enableTorch(uiState.isTorchOn)
                }
            }

            // Viewfinder and card frame (only while capturing)
            if (!isAnalyzing) {
                AiCardViewfinder(
                    step = uiState.step,
                    cardBounds = detectedCardBounds,
                    cameraResolution = cameraRotatedResolution,
                    scannedBarcode = uiState.scannedBarcode
                )
            }
        } else {
            // Permission screen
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
                    Text(text = stringResource(R.string.grant_permission_action), fontWeight = FontWeight.Bold)
                }
            }
        }

        // Top App Bar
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
                    if (isAnalyzing) {
                        viewModel.cancelAnalysis()
                    }
                    onNavigateBack()
                },
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (isAnalyzing) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        Color.Black.copy(alpha = 0.5f)
                    }
                )
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = if (isAnalyzing) MaterialTheme.colorScheme.onSurface else Color.White
                )
            }

            // Step Indicator Badge
            Surface(
                shape = PillShape,
                color = if (isAnalyzing) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    Color.Black.copy(alpha = 0.6f)
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when (uiState.step) {
                            AiCaptureStep.FRONT -> stringResource(R.string.ai_capture_step_indicator, 1, 2)
                            AiCaptureStep.BACK -> stringResource(R.string.ai_capture_step_indicator, 2, 2)
                            AiCaptureStep.ANALYZING -> stringResource(R.string.ai_section_title)
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = OnestFamily
                        ),
                        color = if (isAnalyzing) MaterialTheme.colorScheme.onSurface else Color.White
                    )
                }
            }

            // Flash Toggle (only during camera capture)
            if (!isAnalyzing) {
                FilledIconButton(
                    onClick = {
                        hapticHelper.performClick()
                        viewModel.toggleTorch()
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (uiState.isTorchOn) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.5f)
                    )
                ) {
                    Icon(
                        imageVector = if (uiState.isTorchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                        contentDescription = stringResource(R.string.torch_action),
                        tint = Color.White
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(48.dp))
            }
        }

        // Bottom Controls Area
        if (uiState.step != AiCaptureStep.ANALYZING) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 32.dp, start = 24.dp, end = 24.dp)
            ) {
                // Left side: Front thumbnail (if on Step 2)
                if (uiState.step == AiCaptureStep.BACK && uiState.frontBitmap != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(2.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                            .clickable {
                                hapticHelper.performClick()
                                viewModel.resetToFront()
                            }
                    ) {
                        Image(
                            bitmap = uiState.frontBitmap!!.asImageBitmap(),
                            contentDescription = "Front Preview",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }

                // Center: Big Shutter Button
                AiShutterButton(
                    modifier = Modifier.align(Alignment.Center),
                    onClick = {
                        hapticHelper.performClick()
                        val capture = imageCaptureInstance
                        if (capture != null) {
                            val executor = ContextCompat.getMainExecutor(context)
                            capture.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(imageProxy: ImageProxy) {
                                    val rotation = imageProxy.imageInfo.rotationDegrees
                                    val bitmap = imageProxy.toBitmap()
                                    val rotated = if (rotation != 0) {
                                        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                                        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, false)
                                    } else {
                                        bitmap
                                    }
                                    imageProxy.close()

                                    val currentBounds = detectedCardBounds
                                    val croppedBitmap = if (currentBounds != null && currentBounds.confidence >= 0.45f) {
                                        try {
                                            val cropLeft = (currentBounds.left * rotated.width).toInt()
                                            val cropTop = (currentBounds.top * rotated.height).toInt()
                                            val cropWidth = (currentBounds.width * rotated.width).toInt()
                                            val cropHeight = (currentBounds.height * rotated.height).toInt()

                                            val marginX = (cropWidth * 0.05f).toInt()
                                            val marginY = (cropHeight * 0.05f).toInt()

                                            val safeLeft = (cropLeft - marginX).coerceIn(0, rotated.width - 1)
                                            val safeTop = (cropTop - marginY).coerceIn(0, rotated.height - 1)
                                            val safeWidth = (cropWidth + 2 * marginX).coerceIn(100, rotated.width - safeLeft)
                                            val safeHeight = (cropHeight + 2 * marginY).coerceIn(100, rotated.height - safeTop)

                                            Bitmap.createBitmap(rotated, safeLeft, safeTop, safeWidth, safeHeight)
                                        } catch (_: Throwable) {
                                            rotated
                                        }
                                    } else {
                                        rotated
                                    }

                                    when (uiState.step) {
                                        AiCaptureStep.FRONT -> viewModel.onFrontCaptured(croppedBitmap)
                                        AiCaptureStep.BACK -> viewModel.onBackCaptured(croppedBitmap)
                                        AiCaptureStep.ANALYZING -> Unit
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    exception.printStackTrace()
                                    Toast.makeText(context, "Ошибка съёмки", Toast.LENGTH_SHORT).show()
                                }
                            })
                        }
                    }
                )

                // Right side: Skip button (on Step 2) or Gallery Picker (on Step 1)
                if (uiState.step == AiCaptureStep.BACK) {
                    FilledTonalButton(
                        onClick = {
                            hapticHelper.performClick()
                            viewModel.skipBackSide()
                        },
                        shape = PillShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color.White.copy(alpha = 0.25f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.align(Alignment.CenterEnd)
                    ) {
                        Text(
                            text = stringResource(R.string.ai_capture_skip_back),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                } else {
                    FilledIconButton(
                        onClick = {
                            hapticHelper.performClick()
                            galleryLauncher.launch("image/*")
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Black.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(52.dp)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Gallery", tint = Color.White)
                    }
                }
            }
        }

        // Fullscreen Analyzing Overlay
        AnimatedVisibility(
            visible = uiState.step == AiCaptureStep.ANALYZING,
            enter = fadeIn(tween(300)),
            exit = fadeOut(tween(200))
        ) {
            AiAnalyzingOverlay(
                modelName = AiSettingsHelper.getModelDisplayName(AiSettingsHelper.selectedModel.value)
            )
        }

        // Error Dialog
        uiState.errorMessage?.let { error ->
            AlertDialog(
                onDismissRequest = { viewModel.clearError() },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.ai_capture_error_title))
                    }
                },
                text = {
                    Text(text = error, style = MaterialTheme.typography.bodyMedium)
                },
                confirmButton = {
                    Button(
                        onClick = {
                            hapticHelper.performClick()
                            viewModel.retryAnalysis()
                        }
                    ) {
                        Text(stringResource(R.string.ai_capture_retry_action))
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = {
                            hapticHelper.performClick()
                            viewModel.continueManually()
                        }
                    ) {
                        Text(stringResource(R.string.ai_capture_manual_action))
                    }
                }
            )
        }
    }
}

@Composable
private fun AiCardViewfinder(
    step: AiCaptureStep,
    cardBounds: CardBounds?,
    cameraResolution: Pair<Int, Int>?,
    scannedBarcode: ScannedBarcodeResult?
) {
    val density = LocalDensity.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val hasDetectedCard = cardBounds != null

    val infiniteTransition = rememberInfiniteTransition(label = "viewfinder_effects")
    val pulseGlow by infiniteTransition.animateFloat(
        initialValue = 0.70f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_glow"
    )
    val laserProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "laser_progress"
    )

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
    ) {
        val screenW = maxWidth
        val screenH = maxHeight
        val screenWPx = with(density) { screenW.toPx() }
        val screenHPx = with(density) { screenH.toPx() }

        // Default centered viewfinder frame
        val defaultWidthPx = screenWPx * 0.86f
        val defaultHeightPx = defaultWidthPx / 1.586f
        val defaultLeftPx = (screenWPx - defaultWidthPx) / 2f
        val defaultTopPx = (screenHPx - defaultHeightPx) / 2f - with(density) { 36.dp.toPx() }

        val targetLeftPx: Float
        val targetTopPx: Float
        val targetWidthPx: Float
        val targetHeightPx: Float
        val isCardTrackingEnabled by com.cardify.app.data.local.CardTrackingPreference.isCardTrackingEnabled.collectAsState()

        if (isCardTrackingEnabled && cardBounds != null && cameraResolution != null) {
            val screenBounds = cardBounds.toScreenBounds(
                screenWidth = screenWPx,
                screenHeight = screenHPx,
                camRotatedWidth = cameraResolution.first,
                camRotatedHeight = cameraResolution.second
            )
            val rawW = screenWPx * screenBounds.width
            val rawH = screenHPx * screenBounds.height

            // Standard ISO/IEC 7810 ID-1 card aspect ratio (85.60 mm × 53.98 mm)
            val cardAspectRatio = 1.586f

            // Support portrait cards if vertical dimension dominates, otherwise default to landscape
            val isPortraitCard = rawH > rawW * 1.15f

            val safeW: Float
            val safeH: Float

            if (isPortraitCard) {
                safeH = rawH.coerceIn(screenHPx * 0.22f, screenHPx * 0.75f)
                safeW = safeH / cardAspectRatio
            } else {
                safeW = rawW.coerceIn(screenWPx * 0.32f, screenWPx * 0.96f)
                safeH = safeW / cardAspectRatio
            }

            // Center the card-shaped frame exactly on the detected card center
            val centerX = screenWPx * screenBounds.centerX
            val centerY = screenHPx * screenBounds.centerY

            val rawLeft = centerX - safeW / 2f
            val rawTop = centerY - safeH / 2f

            // Allow frame to track off-screen edges while keeping part of it in view
            val safeLeft = rawLeft.coerceIn(-safeW * 0.70f, screenWPx - safeW * 0.30f)
            val safeTop = rawTop.coerceIn(-safeH * 0.70f, screenHPx - safeH * 0.30f)

            targetLeftPx = safeLeft
            targetTopPx = safeTop
            targetWidthPx = safeW
            targetHeightPx = safeH
        } else {
            targetLeftPx = defaultLeftPx
            targetTopPx = defaultTopPx
            targetWidthPx = defaultWidthPx
            targetHeightPx = defaultHeightPx
        }

        // Fast, high-stiffness spring animation for responsive zero-lag AR tracking
        val animLeft by animateFloatAsState(
            targetValue = targetLeftPx,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "frame_left"
        )
        val animTop by animateFloatAsState(
            targetValue = targetTopPx,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "frame_top"
        )
        val animWidth by animateFloatAsState(
            targetValue = targetWidthPx,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "frame_width"
        )
        val animHeight by animateFloatAsState(
            targetValue = targetHeightPx,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "frame_height"
        )

        val frameLeftDp = with(density) { animLeft.toDp() }
        val frameTopDp = with(density) { animTop.toDp() }
        val frameWidthDp = with(density) { animWidth.toDp() }
        val frameHeightDp = with(density) { animHeight.toDp() }

        // The Dynamic Hugging Card Frame
        Box(
            modifier = Modifier
                .offset(x = frameLeftDp, y = frameTopDp)
                .size(width = frameWidthDp, height = frameHeightDp)
                .border(
                    width = if (hasDetectedCard) 2.5.dp else 2.dp,
                    color = if (hasDetectedCard) {
                        primaryColor.copy(alpha = pulseGlow)
                    } else {
                        Color.White.copy(alpha = 0.70f)
                    },
                    shape = RoundedCornerShape(18.dp)
                )
                .clip(RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            // Corner Bracket Accents
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cornerLen = 26.dp.toPx().coerceAtMost(minOf(size.width, size.height) * 0.35f)
                val strokeWidth = 3.5.dp.toPx()
                val cornerColor = if (hasDetectedCard) primaryColor else Color.White
                val radius = 18.dp.toPx().coerceAtMost(cornerLen)

                // Top-Left
                drawPath(
                    path = Path().apply {
                        moveTo(0f, cornerLen)
                        lineTo(0f, radius)
                        quadraticTo(0f, 0f, radius, 0f)
                        lineTo(cornerLen, 0f)
                    },
                    color = cornerColor,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                // Top-Right
                drawPath(
                    path = Path().apply {
                        moveTo(size.width - cornerLen, 0f)
                        lineTo(size.width - radius, 0f)
                        quadraticTo(size.width, 0f, size.width, radius)
                        lineTo(size.width, cornerLen)
                    },
                    color = cornerColor,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                // Bottom-Left
                drawPath(
                    path = Path().apply {
                        moveTo(0f, size.height - cornerLen)
                        lineTo(0f, size.height - radius)
                        quadraticTo(0f, size.height, radius, size.height)
                        lineTo(cornerLen, size.height)
                    },
                    color = cornerColor,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                // Bottom-Right
                drawPath(
                    path = Path().apply {
                        moveTo(size.width - cornerLen, size.height)
                        lineTo(size.width - radius, size.height)
                        quadraticTo(size.width, size.height, size.width, size.height - radius)
                        lineTo(size.width, size.height - cornerLen)
                    },
                    color = cornerColor,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }

            // Laser sweep line (subtle scan effect)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .offset(y = with(density) { (animHeight * laserProgress - animHeight / 2f).toDp() })
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                if (hasDetectedCard) primaryColor.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.5f),
                                Color.Transparent
                            )
                        )
                    )
            )

            // Center watermark icon (fades out when card is detected to avoid obstructing card preview)
            val iconAlpha by animateFloatAsState(
                targetValue = if (hasDetectedCard) 0f else 0.35f,
                animationSpec = tween(200),
                label = "iconAlpha"
            )
            if (iconAlpha > 0.02f) {
                Icon(
                    imageVector = if (step == AiCaptureStep.FRONT) Icons.Rounded.Storefront else Icons.Rounded.QrCodeScanner,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = iconAlpha),
                    modifier = Modifier.size(54.dp)
                )
            }
        }

        // Augmented Reality Attached Barcode Badge
        // Directly physically attached to the frame with ZERO delay and safety bounds clamping
        if (scannedBarcode != null) {
            val topSafeArea = 76.dp
            val bottomSafeArea = screenH - 140.dp
            val frameCenterX = frameLeftDp + frameWidthDp / 2f
            val minCenterX = 135.dp
            val maxCenterX = screenW - 135.dp
            val safeBadgeCenterX = if (maxCenterX > minCenterX) frameCenterX.coerceIn(minCenterX, maxCenterX) else screenW / 2f

            val isRoomAbove = (frameTopDp - 42.dp) >= topSafeArea
            val isRoomBelow = (frameTopDp + frameHeightDp + 42.dp) <= bottomSafeArea

            val badgeTop = when {
                isRoomAbove -> frameTopDp - 38.dp
                isRoomBelow -> frameTopDp + frameHeightDp + 10.dp
                else -> (frameTopDp + 14.dp).coerceIn(topSafeArea, bottomSafeArea)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = badgeTop),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier.offset(x = safeBadgeCenterX - screenW / 2f)
                ) {
                    Surface(
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.ai_capture_barcode_detected, scannedBarcode.rawValue),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = OnestFamily
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        // Instructional Hints (dynamically positioned above or below frame to prevent overlapping)
        val instructionsTop = if (frameTopDp + frameHeightDp + 64.dp < screenH - 135.dp) {
            frameTopDp + frameHeightDp + 16.dp
        } else {
            (frameTopDp - 66.dp).coerceAtLeast(76.dp)
        }

        Column(
            modifier = Modifier
                .offset(y = instructionsTop)
                .fillMaxWidth()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = PillShape,
                color = Color.Black.copy(alpha = 0.45f)
            ) {
                Text(
                    text = if (step == AiCaptureStep.FRONT) {
                        stringResource(R.string.ai_capture_step_front_title)
                    } else {
                        stringResource(R.string.ai_capture_step_back_title)
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = OnestFamily,
                        fontSize = 16.sp
                    ),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = if (step == AiCaptureStep.FRONT) {
                    stringResource(R.string.ai_capture_step_front_hint)
                } else {
                    stringResource(R.string.ai_capture_step_back_hint)
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                color = Color.White.copy(alpha = 0.80f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun AiShutterButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(targetValue = if (isPressed) 0.88f else 1f, animationSpec = spring(stiffness = Spring.StiffnessMedium))

    Box(
        modifier = modifier
            .scale(scale)
            .size(76.dp)
            .border(4.dp, Color.White.copy(alpha = 0.85f), CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = Color.White,
            modifier = Modifier.size(62.dp)
        ) {}
    }
}

@Composable
private fun AiAnalyzingOverlay(
    modelName: String
) {
    val infiniteTransition = rememberInfiniteTransition()
    val shimmerAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            // Glowing pulsing card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .aspectRatio(1.586f)
                    .border(
                        width = 2.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = shimmerAlpha),
                                MaterialTheme.colorScheme.tertiary.copy(alpha = shimmerAlpha)
                            )
                        ),
                        shape = RoundedCornerShape(20.dp)
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.25f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = stringResource(R.string.ai_capture_analyzing_title),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = OnestFamily
                ),
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.ai_capture_analyzing_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .height(4.dp)
                    .clip(PillShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Model Badge
            Surface(
                shape = PillShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = modelName,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}