package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PersonAddAlt1
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ml.FaceDetectorHelper
import com.example.ml.FaceRecognizerHelper
import com.example.ui.theme.AppBackground
import com.example.ui.theme.CameraBadgeDarkScrim
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalInk
import com.example.ui.theme.DividerHairline
import com.example.ui.theme.SkyBlueBorder
import com.example.ui.theme.SkyBlueContainer
import com.example.ui.theme.SkyBlueHighlight
import com.example.ui.theme.SkyBluePrimary
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.UnknownAmber
import com.example.ui.theme.UnknownAmberContainer
import com.example.ui.theme.VerifiedGreen
import com.example.ui.theme.VerifiedGreenContainer
import com.example.viewmodel.ModelStatus
import com.example.viewmodel.RecognitionStatus
import com.example.viewmodel.ScannerEvent
import com.example.viewmodel.ScannerViewModel
import java.util.concurrent.Executors

@Composable
fun MainScreen(
    viewModel: ScannerViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionRequestedOnce = true
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                ScannerEvent.FaceRecognizedHaptic -> {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                ScannerEvent.FaceSavedHaptic -> {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                }
                is ScannerEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = AppBackground,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        }
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AppBackground)
        ) {
            if (hasCameraPermission) {
                // Full-screen low-latency CameraX Preview + 120Hz FaceOverlay
                CameraPreviewWithOverlay(
                    useFrontCamera = uiState.settings.useFrontCamera,
                    onAnalyzeFrame = viewModel::analyzeFrame,
                    trackedFace = uiState.trackedFace,
                    frameWidth = uiState.frameWidth,
                    frameHeight = uiState.frameHeight,
                    recognitionStatus = uiState.recognitionStatus,
                    onUnknownBadgeTap = viewModel::triggerSaveFaceFlow,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                CameraPermissionScreen(
                    isDenied = permissionRequestedOnce,
                    onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    onOpenSettings = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Floating airy top bar matching reference layout
            TopScannerBar(
                savedCount = uiState.savedFaces.size,
                fps = uiState.fps,
                inferenceTimeMs = uiState.inferenceTimeMs,
                isCameraActive = hasCameraPermission,
                onSwitchCamera = viewModel::toggleCamera,
                onOpenSettings = { viewModel.setSettingsSheetOpen(true) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )

            // Only display an engine status chip if initialization actually failed after loading
            AnimatedVisibility(
                visible = hasCameraPermission && uiState.enginesInitialized && uiState.modelStatus.anyEngineUnavailable,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 74.dp, start = 20.dp, end = 20.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = UnknownAmberContainer.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, UnknownAmber.copy(alpha = 0.25f)),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .testTag("model_setup_banner")
                        .clickable { viewModel.setModelGuideOpen(true) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = UnknownAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Engine unavailable · Tap to retry",
                            style = MaterialTheme.typography.labelMedium,
                            color = UnknownAmber
                        )
                    }
                }
            }

            // Dual pill-shaped bottom action bar anchored cleanly above nav bar
            if (hasCameraPermission) {
                BottomScannerActionBar(
                    savedCount = uiState.savedFaces.size,
                    recognitionStatus = uiState.recognitionStatus,
                    hasPendingEmbedding = uiState.hasPendingEmbedding,
                    onManageFaces = { viewModel.setSavedFacesSheetOpen(true) },
                    onPrimaryAction = {
                        if (uiState.hasPendingEmbedding || uiState.modelStatus.anyEngineUnavailable) {
                            viewModel.triggerSaveFaceFlow()
                        } else {
                            viewModel.triggerManualScan()
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                )
            }
        }
    }

    // Modal Bottom Sheet: Register New Face
    if (uiState.isRegisterSheetOpen) {
        RegisterFaceSheet(
            previewBitmap = uiState.pendingFacePreview,
            sampleCount = uiState.pendingSampleCount,
            embeddingDimension = uiState.modelStatus.embeddingDimension,
            onDismiss = viewModel::dismissRegisterSheet,
            onSave = viewModel::savePendingFace
        )
    }

    // Modal Bottom Sheet: Saved Faces Manager
    if (uiState.isSavedFacesSheetOpen) {
        SavedFacesSheet(
            savedFaces = uiState.savedFaces,
            faceThumbnails = uiState.faceThumbnails,
            onDismiss = { viewModel.setSavedFacesSheetOpen(false) },
            onRename = viewModel::renameFace,
            onDelete = viewModel::deleteFace
        )
    }

    // Modal Bottom Sheet: Scanner Settings
    if (uiState.isSettingsSheetOpen) {
        SettingsSheet(
            settings = uiState.settings,
            savedFacesCount = uiState.savedFaces.size,
            modelStatus = uiState.modelStatus,
            onDismiss = { viewModel.setSettingsSheetOpen(false) },
            onToggleCamera = viewModel::toggleCamera,
            onThresholdChange = viewModel::updateThreshold,
            onDetectionModeChange = viewModel::updateDetectionMode,
            onAcceleratorModeChange = viewModel::updateAcceleratorMode,
            onHapticsChange = viewModel::updateHapticsEnabled,
            onOpenModelGuide = {
                viewModel.setSettingsSheetOpen(false)
                viewModel.setModelGuideOpen(true)
            },
            onClearAllData = viewModel::clearAllData
        )
    }

    // Model Asset Placement Guide Dialog
    if (uiState.isModelGuideOpen) {
        ModelGuideDialog(
            modelStatus = uiState.modelStatus,
            onRecheck = viewModel::recheckModels,
            onDismiss = { viewModel.setModelGuideOpen(false) }
        )
    }
}

@Composable
private fun CameraPreviewWithOverlay(
    useFrontCamera: Boolean,
    onAnalyzeFrame: (androidx.camera.core.ImageProxy) -> Unit,
    trackedFace: com.example.ml.DetectedFace?,
    frameWidth: Int,
    frameHeight: Int,
    recognitionStatus: RecognitionStatus,
    onUnknownBadgeTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }

    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            analyzerExecutor.shutdown()
        }
    }

    LaunchedEffect(useFrontCamera, lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                val resolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .build()

                val preview = Preview.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                val imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                            onAnalyzeFrame(imageProxy)
                        }
                    }

                val preferredLens = if (useFrontCamera) {
                    CameraSelector.LENS_FACING_FRONT
                } else {
                    CameraSelector.LENS_FACING_BACK
                }
                val preferredSelector = CameraSelector.Builder()
                    .requireLensFacing(preferredLens)
                    .build()
                val fallbackSelector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }
                val selector = when {
                    cameraProvider.hasCamera(preferredSelector) -> preferredSelector
                    cameraProvider.hasCamera(fallbackSelector) -> fallbackSelector
                    else -> {
                        Log.e("MainScreen", "No camera available on device")
                        return@addListener
                    }
                }

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageAnalysis
                )
            } catch (t: Throwable) {
                Log.e("MainScreen", "CameraX bind failed: ${t.message}")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .fillMaxSize()
                .testTag("camera_preview")
        )
        FaceOverlay(
            trackedFace = trackedFace,
            frameWidth = frameWidth,
            frameHeight = frameHeight,
            recognitionStatus = recognitionStatus,
            onUnknownBadgeTap = onUnknownBadgeTap,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun TopScannerBar(
    savedCount: Int,
    fps: Int,
    inferenceTimeMs: Long,
    isCameraActive: Boolean,
    onSwitchCamera: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth()
    ) {
        // Left circular button: Switch camera
        Surface(
            shape = CircleShape,
            color = CameraBadgeDarkScrim,
            shadowElevation = 2.dp,
            border = BorderStroke(1.dp, DividerHairline.copy(alpha = 0.7f))
        ) {
            IconButton(
                onClick = onSwitchCamera,
                enabled = isCameraActive,
                modifier = Modifier.testTag("top_switch_camera_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Cameraswitch,
                    contentDescription = stringResource(R.string.action_switch_camera),
                    tint = if (isCameraActive) CharcoalInk else SlateMuted,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Centered title pill with live latency indicator
        Surface(
            shape = CircleShape,
            color = CameraBadgeDarkScrim,
            shadowElevation = 2.dp,
            border = BorderStroke(1.dp, DividerHairline.copy(alpha = 0.7f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isCameraActive) VerifiedGreen else SkyBluePrimary)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.title_scanner),
                    style = MaterialTheme.typography.titleMedium,
                    color = CharcoalInk
                )
                if (isCameraActive && inferenceTimeMs > 0L) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${inferenceTimeMs}ms${if (fps > 0) " · ${fps}fps" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateMuted
                    )
                } else if (savedCount > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "$savedCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = SkyBluePrimary
                    )
                }
            }
        }

        // Right circular button: Settings
        Surface(
            shape = CircleShape,
            color = CameraBadgeDarkScrim,
            shadowElevation = 2.dp,
            border = BorderStroke(1.dp, DividerHairline.copy(alpha = 0.7f))
        ) {
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("top_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = stringResource(R.string.action_settings),
                    tint = CharcoalInk,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun BottomScannerActionBar(
    savedCount: Int,
    recognitionStatus: RecognitionStatus,
    hasPendingEmbedding: Boolean,
    onManageFaces: () -> Unit,
    onPrimaryAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = CardSurface.copy(alpha = 0.94f),
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, DividerHairline.copy(alpha = 0.8f)),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            // Secondary light outlined/white pill button
            OutlinedButton(
                onClick = onManageFaces,
                shape = CircleShape,
                border = BorderStroke(1.dp, DividerHairline),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = AppBackground,
                    contentColor = CharcoalInk
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("manage_faces_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Group,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (savedCount > 0) "Faces ($savedCount)" else stringResource(R.string.action_manage_faces),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }

            // Primary soft pastel sky-blue filled pill button
            val primaryLabel = when {
                hasPendingEmbedding || recognitionStatus == RecognitionStatus.Unknown -> {
                    stringResource(R.string.action_save_face)
                }
                else -> stringResource(R.string.action_scan_now)
            }
            Button(
                onClick = onPrimaryAction,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SkyBlueContainer,
                    contentColor = CharcoalInk
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("primary_scan_save_button")
            ) {
                Icon(
                    imageVector = if (hasPendingEmbedding || recognitionStatus == RecognitionStatus.Unknown) {
                        Icons.Rounded.PersonAddAlt1
                    } else {
                        Icons.Rounded.FaceRetouchingNatural
                    },
                    contentDescription = null,
                    tint = SkyBluePrimary,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun CameraPermissionScreen(
    isDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(AppBackground)
            .padding(horizontal = 24.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = CardSurface,
            shadowElevation = 2.dp,
            border = BorderStroke(1.dp, DividerHairline),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_face_scan_hero_1797839597297),
                    contentDescription = stringResource(R.string.cd_hero_illustration),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(22.dp))
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = stringResource(
                        if (isDenied) R.string.permission_denied_title else R.string.permission_title
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    color = CharcoalInk,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(
                        if (isDenied) R.string.permission_denied_body else R.string.permission_body
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMuted,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = if (isDenied) onOpenSettings else onRequestPermission,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SkyBlueContainer,
                        contentColor = CharcoalInk
                    ),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("grant_camera_button")
                ) {
                    Text(
                        text = if (isDenied) "Open App Settings" else stringResource(R.string.action_grant_camera),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RegisterFaceSheet(
    previewBitmap: Bitmap?,
    sampleCount: Int,
    embeddingDimension: Int,
    onDismiss: () -> Unit,
    onSave: (name: String, label: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    val previewImage = remember(previewBitmap) {
        previewBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = AppBackground,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(DividerHairline)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = SkyBlueHighlight,
                    border = BorderStroke(2.dp, SkyBlueContainer),
                    modifier = Modifier.size(56.dp)
                ) {
                    if (previewImage != null) {
                        Image(
                            bitmap = previewImage,
                            contentDescription = stringResource(R.string.cd_face_avatar),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.clip(CircleShape)
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PersonAddAlt1,
                                contentDescription = null,
                                tint = SkyBluePrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.register_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = CharcoalInk
                    )
                    Text(
                        text = stringResource(R.string.register_sheet_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = CardSurface,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(20.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.register_name_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SkyBluePrimary,
                            unfocusedBorderColor = DividerHairline,
                            focusedContainerColor = AppBackground.copy(alpha = 0.5f),
                            unfocusedContainerColor = AppBackground.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_name_input")
                    )

                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text(stringResource(R.string.register_label_optional)) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SkyBluePrimary,
                            unfocusedBorderColor = DividerHairline,
                            focusedContainerColor = AppBackground.copy(alpha = 0.5f),
                            unfocusedContainerColor = AppBackground.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_label_input")
                    )

                    Surface(
                        shape = CircleShape,
                        color = SkyBlueHighlight
                    ) {
                        val samplesLabel = if (sampleCount > 1) "$sampleCount frames averaged · " else ""
                        Text(
                            text = "${samplesLabel}${embeddingDimension}-float vector saved locally",
                            style = MaterialTheme.typography.labelSmall,
                            color = SkyBluePrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, DividerHairline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = CardSurface,
                        contentColor = CharcoalInk
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("register_cancel_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = { onSave(name, label) },
                    enabled = name.trim().isNotEmpty(),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SkyBlueContainer,
                        contentColor = CharcoalInk,
                        disabledContainerColor = SkyBlueHighlight.copy(alpha = 0.55f),
                        disabledContentColor = SlateMuted
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("register_save_button")
                ) {
                    Text(stringResource(R.string.action_save_face))
                }
            }
        }
    }
}

@Composable
private fun ModelGuideDialog(
    modelStatus: ModelStatus,
    onRecheck: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = CardSurface,
        title = {
            Text(
                text = "On-Device Engines",
                style = MaterialTheme.typography.titleLarge,
                color = CharcoalInk
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "All models and vision libraries are bundled inside the app and run 100% offline with zero setup.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMuted
                )

                ModelStatusRow(
                    title = FaceDetectorHelper.MODEL_ASSET_NAME,
                    subtitle = "${modelStatus.detectorEngine} + ML Kit backup",
                    present = modelStatus.detectorReady,
                    delegateLabel = modelStatus.detectorDelegate
                )
                ModelStatusRow(
                    title = FaceRecognizerHelper.MODEL_ASSET_NAME,
                    subtitle = "MobileFaceNet ${modelStatus.embeddingDimension}-dim (LiteRT)",
                    present = modelStatus.recognizerReady,
                    delegateLabel = modelStatus.recognizerDelegate
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onRecheck,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SkyBlueContainer,
                    contentColor = CharcoalInk
                ),
                modifier = Modifier.testTag("recheck_models_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Recheck")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = CircleShape) {
                Text(stringResource(R.string.action_close), color = SlateMuted)
            }
        }
    )
}

@Composable
private fun ModelStatusRow(
    title: String,
    subtitle: String,
    present: Boolean,
    delegateLabel: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (present) VerifiedGreenContainer.copy(alpha = 0.55f) else SkyBlueHighlight.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, if (present) VerifiedGreen.copy(alpha = 0.25f) else SkyBlueBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            Icon(
                imageVector = if (present) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (present) VerifiedGreen else SkyBluePrimary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = CharcoalInk
                )
                Text(
                    text = "$subtitle · $delegateLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
        }
    }
}
