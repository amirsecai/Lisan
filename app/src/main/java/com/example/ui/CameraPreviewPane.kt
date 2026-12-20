package com.example.ui

import android.hardware.camera2.CameraCharacteristics
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.domain.CameraOption
import com.example.domain.HandFrame
import com.example.domain.HandSkeletonConnections
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.BorderLine
import com.example.ui.theme.DangerTint
import com.example.ui.theme.TealAccent
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.WellSurface
import com.example.vision.HandTrackerEngine
import java.util.concurrent.Executors

@Composable
fun CameraWorkspacePanel(
    state: LisanUiState,
    handTracker: HandTrackerEngine,
    onRequestStartCamera: () -> Unit,
    onStopCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onSelectCamera: (String) -> Unit,
    onToggleMirror: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetryModel: () -> Unit,
    onCamerasDiscovered: (List<CameraOption>) -> Unit,
    onCameraBindError: (String) -> Unit,
    onHandFrame: (HandFrame?) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(3.dp),
        border = BorderStroke(1.dp, BorderLine)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val videoHeight = (maxWidth * 0.75f).coerceAtLeast(220.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(videoHeight)
                        .clip(RoundedCornerShape(3.dp))
                        .background(WellSurface)
                        .border(1.dp, BorderLine, RoundedCornerShape(3.dp))
                        .semantics { contentDescription = "Camera feed" }
                        .testTag("camera_video_box")
                ) {
                if (state.cameraRunning && state.permissionState == CameraPermissionState.GRANTED) {
                    LiveCameraPreview(
                        selectedCameraId = state.selectedCameraId,
                        isFrontCamera = state.isFrontCamera,
                        mirrored = state.mirrored,
                        handTracker = handTracker,
                        onCamerasDiscovered = onCamerasDiscovered,
                        onCameraBindError = onCameraBindError,
                        onHandFrame = onHandFrame,
                        modifier = Modifier.fillMaxSize()
                    )

                    val frame = state.handFrame
                    if (frame != null && frame.hands.isNotEmpty()) {
                        val amberTint = state.isCapturingFrames ||
                            state.countdownSeconds > 0 ||
                            (state.holdProgress > 0.05f && state.holdProgress < 1f)
                        HandSkeletonOverlay(
                            frame = frame,
                            mirrored = state.mirrored,
                            useAmber = amberTint,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    if (state.modelState == ModelState.LOADING) {
                        PlainCameraCover(
                            message = stringResource(R.string.label_loading_model),
                            actionLabel = null,
                            actionTag = null,
                            onAction = null,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (state.modelState == ModelState.ERROR) {
                        PlainCameraCover(
                            message = state.modelError ?: stringResource(R.string.error_model_load),
                            actionLabel = stringResource(R.string.action_retry),
                            actionTag = "retry_model_button",
                            onAction = onRetryModel,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    when {
                        state.permissionState == CameraPermissionState.PERMANENTLY_DENIED -> {
                            PlainCameraCover(
                                message = stringResource(R.string.error_camera_denied_permanent),
                                actionLabel = stringResource(R.string.action_open_settings),
                                actionTag = "open_settings_button",
                                onAction = onOpenSettings,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        state.permissionState == CameraPermissionState.DENIED -> {
                            PlainCameraCover(
                                message = stringResource(R.string.error_camera_denied),
                                actionLabel = stringResource(R.string.action_grant_permission),
                                actionTag = "grant_permission_button",
                                onAction = onRequestStartCamera,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        state.cameraError != null -> {
                            PlainCameraCover(
                                message = state.cameraError,
                                actionLabel = stringResource(R.string.action_start_camera),
                                actionTag = "retry_camera_button",
                                onAction = onRequestStartCamera,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        else -> {
                            PlainCameraCover(
                                message = stringResource(R.string.label_camera_off),
                                actionLabel = null,
                                actionTag = null,
                                onAction = null,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                // Thin 3dp stability hold progress bar flush along the bottom edge of the video frame
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(BorderLine)
                ) {
                    val progress = state.videoBarProgress
                    if (progress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(3.dp)
                                .background(
                                    if (!state.isCapturingFrames && state.holdProgress >= 1f) {
                                        TealAccent
                                    } else {
                                        AmberAccent
                                    }
                                )
                        )
                    }
                }
                }
            }

            CameraControlsBar(
                state = state,
                onStartStop = {
                    if (state.cameraRunning) onStopCamera() else onRequestStartCamera()
                },
                onSwitchCamera = onSwitchCamera,
                onSelectCamera = onSelectCamera,
                onToggleMirror = onToggleMirror
            )
        }
    }
}

@OptIn(ExperimentalCamera2Interop::class)
@Composable
private fun LiveCameraPreview(
    selectedCameraId: String?,
    isFrontCamera: Boolean,
    mirrored: Boolean,
    handTracker: HandTrackerEngine,
    onCamerasDiscovered: (List<CameraOption>) -> Unit,
    onCameraBindError: (String) -> Unit,
    onHandFrame: (HandFrame?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    DisposableEffect(Unit) {
        val future = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            try {
                val provider = future.get()
                cameraProvider = provider
                onCamerasDiscovered(enumerateCameras(provider))
            } catch (e: Exception) {
                onCameraBindError(e.message ?: "Unable to access camera")
            }
        }
        future.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            try {
                cameraProvider?.unbindAll()
            } catch (_: Exception) {
            }
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(mirrored, isFrontCamera) {
        val flip = if (isFrontCamera) !mirrored else mirrored
        previewView.scaleX = if (flip) -1f else 1f
    }

    LaunchedEffect(cameraProvider, selectedCameraId, lifecycleOwner) {
        val provider = cameraProvider ?: return@LaunchedEffect
        val targetId = selectedCameraId ?: return@LaunchedEffect
        try {
            provider.unbindAll()

            val selector = CameraSelector.Builder()
                .addCameraFilter { infos ->
                    val exact = infos.filter { Camera2CameraInfo.from(it).cameraId == targetId }
                    exact.ifEmpty { infos }
                }
                .build()

            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }

            val analysis = ImageAnalysis.Builder()
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                try {
                    onHandFrame(handTracker.analyzeFrame(imageProxy))
                } finally {
                    imageProxy.close()
                }
            }

            provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
        } catch (e: Exception) {
            onCameraBindError(e.message ?: "Could not start camera")
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

@OptIn(ExperimentalCamera2Interop::class)
private fun enumerateCameras(provider: ProcessCameraProvider): List<CameraOption> {
    var frontCount = 0
    var backCount = 0
    var externalCount = 0
    return provider.availableCameraInfos.mapNotNull { info ->
        try {
            val cam2 = Camera2CameraInfo.from(info)
            val id = cam2.cameraId
            val facing = cam2.getCameraCharacteristic(CameraCharacteristics.LENS_FACING)
                ?: CameraCharacteristics.LENS_FACING_EXTERNAL
            val label = when (facing) {
                CameraCharacteristics.LENS_FACING_FRONT -> {
                    frontCount++
                    if (frontCount == 1) "Front Camera" else "Front Camera $frontCount"
                }
                CameraCharacteristics.LENS_FACING_BACK -> {
                    backCount++
                    if (backCount == 1) "Back Camera" else "Back Camera $backCount"
                }
                else -> {
                    externalCount++
                    "External Camera $externalCount"
                }
            }
            CameraOption(cameraId = id, label = label, lensFacing = facing)
        } catch (_: Exception) {
            null
        }
    }
}

@Composable
private fun HandSkeletonOverlay(
    frame: HandFrame,
    mirrored: Boolean,
    useAmber: Boolean,
    modifier: Modifier = Modifier
) {
    val lineColor = if (useAmber) AmberAccent else TealAccent

    Canvas(modifier = modifier) {
        if (frame.sourceWidth <= 0 || frame.sourceHeight <= 0) return@Canvas

        val scale = maxOf(size.width / frame.sourceWidth, size.height / frame.sourceHeight)
        val drawnW = frame.sourceWidth * scale
        val drawnH = frame.sourceHeight * scale
        val offsetX = (size.width - drawnW) / 2f
        val offsetY = (size.height - drawnH) / 2f
        val strokePx = 2.dp.toPx()
        val radiusPx = 2.5.dp.toPx()

        for (hand in frame.hands) {
            val pts = hand.landmarks
            if (pts.size < 21) continue

            fun toOffset(index: Int): Offset {
                val pt = pts[index]
                val normX = if (mirrored) 1f - pt.x else pt.x
                return Offset(offsetX + normX * drawnW, offsetY + pt.y * drawnH)
            }

            for ((a, b) in HandSkeletonConnections.pairs) {
                drawLine(
                    color = lineColor,
                    start = toOffset(a),
                    end = toOffset(b),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }
            for (i in pts.indices) {
                drawCircle(
                    color = TextPrimary,
                    radius = radiusPx,
                    center = toOffset(i)
                )
            }
        }
    }
}

@Composable
private fun PlainCameraCover(
    message: String,
    actionLabel: String?,
    actionTag: String?,
    onAction: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(WellSurface)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onAction,
                shape = RoundedCornerShape(3.dp),
                border = BorderStroke(1.dp, TealAccent),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = WellSurface,
                    contentColor = TealAccent
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .then(if (actionTag != null) Modifier.testTag(actionTag) else Modifier)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun CameraControlsBar(
    state: LisanUiState,
    onStartStop: () -> Unit,
    onSwitchCamera: () -> Unit,
    onSelectCamera: (String) -> Unit,
    onToggleMirror: () -> Unit
) {
    var selectorExpanded by remember { mutableStateOf(false) }
    val startStopLabel = stringResource(
        if (state.cameraRunning) R.string.action_stop_camera else R.string.action_start_camera
    )
    val startStopContainer = if (state.cameraRunning) WellSurface else TealAccent
    val startStopContent = if (state.cameraRunning) DangerTint else MaterialTheme.colorScheme.onPrimary
    val startStopBorder = if (state.cameraRunning) DangerTint else TealAccent

    val switchLabel = if (state.availableCameras.size > 2) {
        state.selectedCamera?.label ?: stringResource(R.string.label_camera)
    } else {
        stringResource(R.string.action_switch_camera)
    }
    val switchEnabled = if (state.availableCameras.size > 2) true else state.availableCameras.size >= 2

    val mirrorLabel = stringResource(R.string.action_mirror)
    val mirrorBorder = if (state.mirrored) TealAccent else BorderLine
    val mirrorContent = if (state.mirrored) TealAccent else TextPrimary

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val compactStacked = maxWidth < 340.dp

        if (compactStacked) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CameraControlButton(
                    label = startStopLabel,
                    onClick = onStartStop,
                    containerColor = startStopContainer,
                    contentColor = startStopContent,
                    borderColor = startStopBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("start_camera_button")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CameraSwitchControl(
                        state = state,
                        label = switchLabel,
                        enabled = switchEnabled,
                        selectorExpanded = selectorExpanded,
                        onExpandChange = { selectorExpanded = it },
                        onSwitchCamera = onSwitchCamera,
                        onSelectCamera = onSelectCamera,
                        modifier = Modifier.weight(1.2f)
                    )

                    CameraControlButton(
                        label = mirrorLabel,
                        onClick = onToggleMirror,
                        containerColor = WellSurface,
                        contentColor = mirrorContent,
                        borderColor = mirrorBorder,
                        modifier = Modifier
                            .weight(0.8f)
                            .testTag("mirror_toggle_button")
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CameraControlButton(
                    label = startStopLabel,
                    onClick = onStartStop,
                    containerColor = startStopContainer,
                    contentColor = startStopContent,
                    borderColor = startStopBorder,
                    modifier = Modifier
                        .weight(1.18f)
                        .testTag("start_camera_button")
                )

                CameraSwitchControl(
                    state = state,
                    label = switchLabel,
                    enabled = switchEnabled,
                    selectorExpanded = selectorExpanded,
                    onExpandChange = { selectorExpanded = it },
                    onSwitchCamera = onSwitchCamera,
                    onSelectCamera = onSelectCamera,
                    modifier = Modifier.weight(1.22f)
                )

                CameraControlButton(
                    label = mirrorLabel,
                    onClick = onToggleMirror,
                    containerColor = WellSurface,
                    contentColor = mirrorContent,
                    borderColor = mirrorBorder,
                    modifier = Modifier
                        .weight(0.76f)
                        .testTag("mirror_toggle_button")
                )
            }
        }
    }
}

@Composable
private fun CameraSwitchControl(
    state: LisanUiState,
    label: String,
    enabled: Boolean,
    selectorExpanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    onSwitchCamera: () -> Unit,
    onSelectCamera: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.availableCameras.size > 2) {
        Box(modifier = modifier) {
            CameraControlButton(
                label = label,
                onClick = { onExpandChange(true) },
                containerColor = WellSurface,
                contentColor = TextPrimary,
                borderColor = BorderLine,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("camera_selector_button")
            )
            DropdownMenu(
                expanded = selectorExpanded,
                onDismissRequest = { onExpandChange(false) },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                state.availableCameras.forEach { cam ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = cam.label,
                                color = if (cam.cameraId == state.selectedCameraId) TealAccent else TextPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        onClick = {
                            onExpandChange(false)
                            onSelectCamera(cam.cameraId)
                        }
                    )
                }
            }
        }
    } else {
        CameraControlButton(
            label = label,
            onClick = onSwitchCamera,
            enabled = enabled,
            containerColor = WellSurface,
            contentColor = TextPrimary,
            borderColor = BorderLine,
            modifier = modifier.testTag("switch_camera_button")
        )
    }
}

@Composable
private fun CameraControlButton(
    label: String,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val resolvedContentColor = if (enabled) contentColor else contentColor.copy(alpha = 0.42f)
    val resolvedBorderColor = if (enabled) borderColor else borderColor.copy(alpha = 0.55f)

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(3.dp),
        color = containerColor,
        contentColor = resolvedContentColor,
        border = BorderStroke(1.dp, resolvedBorderColor),
        modifier = modifier
            .height(48.dp)
            .semantics { role = Role.Button }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = resolvedContentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
