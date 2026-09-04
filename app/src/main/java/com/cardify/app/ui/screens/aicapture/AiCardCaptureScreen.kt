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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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

    var isCameraActive by remember { mutableStateOf(false) }
    var imageCaptureInstance by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraInstance by remember { mutableStateOf<Camera?>(null) }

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
                    onCardRecognized(event.result, event.barcodeValue, event.barcodeFormat)
                }
                is AiCaptureNavigationEvent.OnContinueManual -> {
                    isCameraActive = false
                    onContinueManual(event.barcodeValue, event.barcodeFormat)
                }
                is AiCaptureNavigationEvent.OnNavigateBack -> {
                    isCameraActive = false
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
            .background(Color.Black)
    ) {
        if (hasCameraPermission) {
            if (isCameraActive) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        val cameraExecutor = Executors.newSingleThreadExecutor()

                        cameraProviderFuture.addListener({
                            val cameraProvider = cameraProviderFuture.get()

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
                                BarcodeScannerHelper.processImageProxyAsync(imageProxy) { result ->
                                    if (result != null) {
                                        viewModel.onBarcodeDetected(result)
                                    }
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

            // Viewfinder and card frame
            AiCardViewfinder(
                step = uiState.step,
                hasBarcode = uiState.scannedBarcode != null
            )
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
                    onNavigateBack()
                },
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Black.copy(alpha = 0.5f))
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }

            // Step Indicator Badge
            Surface(
                shape = PillShape,
                color = Color.Black.copy(alpha = 0.6f)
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
                        color = Color.White
                    )
                }
            }

            // Flash Toggle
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
        }

        // Detected Barcode Indicator (when on Step 2 and detected)
        uiState.scannedBarcode?.let { barcode ->
            AnimatedVisibility(
                visible = uiState.step == AiCaptureStep.BACK,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp)
            ) {
                Surface(
                    shape = PillShape,
                    color = Color(0xFF15803D).copy(alpha = 0.9f),
                    contentColor = Color.White
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ai_capture_barcode_detected, barcode.format.name),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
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

                                    when (uiState.step) {
                                        AiCaptureStep.FRONT -> viewModel.onFrontCaptured(rotated)
                                        AiCaptureStep.BACK -> viewModel.onBackCaptured(rotated)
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
    hasBarcode: Boolean
) {
    val borderColor by animateColorAsState(
        targetValue = if (step == AiCaptureStep.BACK && hasBarcode) Color(0xFF22C55E) else Color.White.copy(alpha = 0.85f),
        animationSpec = tween(300)
    )

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            // Card Frame (Standard ID-1 aspect ratio: 85.6 / 53.98 ≈ 1.586)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.586f)
                    .border(
                        width = 2.5.dp,
                        color = borderColor,
                        shape = RoundedCornerShape(18.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Inner subtle corner brackets or icon hint
                if (step == AiCaptureStep.FRONT) {
                    Icon(
                        imageVector = Icons.Rounded.Storefront,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.size(56.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        tint = if (hasBarcode) Color(0xFF22C55E).copy(alpha = 0.5f) else Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.size(56.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Instruction Hints
            Text(
                text = if (step == AiCaptureStep.FRONT) {
                    stringResource(R.string.ai_capture_step_front_title)
                } else {
                    stringResource(R.string.ai_capture_step_back_title)
                },
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = OnestFamily,
                    fontSize = 17.sp
                ),
                color = Color.White
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = if (step == AiCaptureStep.FRONT) {
                    stringResource(R.string.ai_capture_step_front_hint)
                } else {
                    stringResource(R.string.ai_capture_step_back_hint)
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = Color.White.copy(alpha = 0.75f),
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
            .background(Color.Black.copy(alpha = 0.82f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            // Glowing pulsing card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Transparent,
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
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.15f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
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
                color = Color.White
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.ai_capture_analyzing_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.75f),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .height(4.dp)
                    .clip(PillShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.White.copy(alpha = 0.2f)
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Model Badge
            Surface(
                shape = PillShape,
                color = Color.White.copy(alpha = 0.15f)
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
                        color = Color.White
                    )
                }
            }
        }
    }
}