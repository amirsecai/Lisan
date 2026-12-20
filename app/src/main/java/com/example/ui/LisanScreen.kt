package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.BgCanvas
import com.example.ui.theme.BorderLine
import com.example.ui.theme.DangerTint
import com.example.ui.theme.EthiopicTitleStyle
import com.example.ui.theme.MonoStatusStyle
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.TealAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LisanScreen(viewModel: LisanViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var pendingExportJson by remember { mutableStateOf<String?>(null) }
    var isTypingInField by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.setPermissionAlreadyGranted()
        }
        onPauseOrDispose { }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val showRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
        } ?: false
        viewModel.onPermissionResult(granted = granted, shouldShowRationale = showRationale)
    }

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val payload = pendingExportJson
        pendingExportJson = null
        if (uri != null && payload != null) {
            coroutineScope.launch {
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                            it.write(payload)
                        } ?: error("Export failed")
                    }
                }
                writeResult.fold(
                    onSuccess = { viewModel.showNotice("Exported lisan-signs.json") },
                    onFailure = { viewModel.showNotice(it.message ?: "Export failed") }
                )
            }
        }
    }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                            it.readText()
                        } ?: error("Import failed")
                    }
                }
                readResult.fold(
                    onSuccess = { rawJson -> viewModel.importSignsFromJson(rawJson) },
                    onFailure = { viewModel.showNotice(it.message ?: "Import failed") }
                )
            }
        }
    }

    val requestStartCamera: () -> Unit = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.setPermissionAlreadyGranted()
            viewModel.startCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val openAppSettings: () -> Unit = {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
        context.startActivity(intent)
    }

    val triggerExport: () -> Unit = {
        viewModel.buildExportJson { result ->
            result.fold(
                onSuccess = { json ->
                    pendingExportJson = json
                    exportDocumentLauncher.launch("lisan-signs.json")
                },
                onFailure = { err ->
                    viewModel.showNotice(err.message ?: "No custom signs")
                }
            )
        }
    }

    val triggerImport: () -> Unit = {
        importDocumentLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }

    LaunchedEffect(state.noticeMessage) {
        val message = state.noticeMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = message,
            duration = SnackbarDuration.Short
        )
        viewModel.clearNotice()
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(BgCanvas)
            .onPreviewKeyEvent { keyEvent ->
                if (isTypingInField || keyEvent.type != KeyEventType.KeyDown) {
                    return@onPreviewKeyEvent false
                }
                when (keyEvent.key) {
                    Key.Spacebar -> {
                        if (state.cameraRunning) viewModel.stopCamera() else requestStartCamera()
                        true
                    }
                    Key.S -> {
                        viewModel.speakCurrentOrSentence()
                        true
                    }
                    Key.M -> {
                        viewModel.toggleMirror()
                        true
                    }
                    Key.C -> {
                        viewModel.switchCamera()
                        true
                    }
                    Key.A -> {
                        viewModel.toggleAutoSpeak()
                        true
                    }
                    Key.Backspace -> {
                        viewModel.undoLastWord()
                        true
                    }
                    Key.Escape -> {
                        viewModel.clearSentence()
                        true
                    }
                    else -> false
                }
            },
        containerColor = BgCanvas,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            LisanCompactTopBar(state = state)
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = PanelSurface,
                    contentColor = TextPrimary,
                    shape = RoundedCornerShape(3.dp)
                )
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWide = maxWidth >= 840.dp
            if (isWide) {
                WideTwoColumnWorkspace(
                    state = state,
                    viewModel = viewModel,
                    onRequestStartCamera = requestStartCamera,
                    onOpenSettings = openAppSettings,
                    onExport = triggerExport,
                    onImport = triggerImport,
                    onTextFieldFocusChange = { isTypingInField = it }
                )
            } else {
                CompactSingleColumnWorkspace(
                    state = state,
                    viewModel = viewModel,
                    onRequestStartCamera = requestStartCamera,
                    onOpenSettings = openAppSettings,
                    onExport = triggerExport,
                    onImport = triggerImport,
                    onTextFieldFocusChange = { isTypingInField = it }
                )
            }
        }
    }
}

@Composable
private fun LisanCompactTopBar(state: LisanUiState) {
    val statusColor = when {
        state.cameraError != null ||
            state.modelState == ModelState.ERROR ||
            state.permissionState == CameraPermissionState.DENIED ||
            state.permissionState == CameraPermissionState.PERMANENTLY_DENIED -> DangerTint
        state.cameraRunning -> TealAccent
        else -> TextMuted
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PanelSurface)
            .windowInsetsPadding(
                WindowInsets.statusBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = stringResource(R.string.app_name_amharic),
                    style = EthiopicTitleStyle,
                    color = AmberAccent,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Text(
                text = state.cameraStatusText,
                style = MonoStatusStyle,
                color = statusColor,
                maxLines = 1,
                softWrap = false
            )
        }
        HorizontalDivider(color = BorderLine)
    }
}

@Composable
private fun CompactSingleColumnWorkspace(
    state: LisanUiState,
    viewModel: LisanViewModel,
    onRequestStartCamera: () -> Unit,
    onOpenSettings: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onTextFieldFocusChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CameraWorkspacePanel(
                state = state,
                handTracker = viewModel.handTracker,
                onRequestStartCamera = onRequestStartCamera,
                onStopCamera = viewModel::stopCamera,
                onSwitchCamera = viewModel::switchCamera,
                onSelectCamera = viewModel::selectCamera,
                onToggleMirror = viewModel::toggleMirror,
                onOpenSettings = onOpenSettings,
                onRetryModel = viewModel::retryModelLoad,
                onCamerasDiscovered = viewModel::onAvailableCamerasUpdated,
                onCameraBindError = viewModel::onCameraBindError,
                onHandFrame = viewModel::onHandFrameAnalyzed
            )

            DetectedSignPanel(
                state = state,
                onToggleAutoSpeak = viewModel::toggleAutoSpeak,
                onSpeakWord = viewModel::speakWord
            )

            SentenceBuilderPanel(
                words = state.sentenceWords,
                autoAdd = state.autoAdd,
                onAutoAddChange = viewModel::setAutoAdd,
                onSpeakSentence = viewModel::speakSentence,
                onUndo = viewModel::undoLastWord,
                onClear = viewModel::clearSentence
            )

            CustomTrainerPanel(
                state = state,
                onEnglishChange = viewModel::updateTrainEnglish,
                onAmharicChange = viewModel::updateTrainAmharic,
                onRecord = viewModel::startRecordingWithCountdown,
                onSaveSign = viewModel::saveCustomSign,
                onExport = onExport,
                onImport = onImport,
                onSpeakSign = viewModel::speakWord,
                onDeleteSign = viewModel::deleteCustomSign,
                onTextFieldFocusChange = onTextFieldFocusChange
            )

            StarterSignsTablePanel(
                activeSignId = state.activeCandidate?.sign?.id,
                onSpeakSign = viewModel::speakWord
            )
        }
    }
}

@Composable
private fun WideTwoColumnWorkspace(
    state: LisanUiState,
    viewModel: LisanViewModel,
    onRequestStartCamera: () -> Unit,
    onOpenSettings: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onTextFieldFocusChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(0.51f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CameraWorkspacePanel(
                state = state,
                handTracker = viewModel.handTracker,
                onRequestStartCamera = onRequestStartCamera,
                onStopCamera = viewModel::stopCamera,
                onSwitchCamera = viewModel::switchCamera,
                onSelectCamera = viewModel::selectCamera,
                onToggleMirror = viewModel::toggleMirror,
                onOpenSettings = onOpenSettings,
                onRetryModel = viewModel::retryModelLoad,
                onCamerasDiscovered = viewModel::onAvailableCamerasUpdated,
                onCameraBindError = viewModel::onCameraBindError,
                onHandFrame = viewModel::onHandFrameAnalyzed
            )

            DetectedSignPanel(
                state = state,
                onToggleAutoSpeak = viewModel::toggleAutoSpeak,
                onSpeakWord = viewModel::speakWord
            )
        }

        Column(
            modifier = Modifier
                .weight(0.49f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SentenceBuilderPanel(
                words = state.sentenceWords,
                autoAdd = state.autoAdd,
                onAutoAddChange = viewModel::setAutoAdd,
                onSpeakSentence = viewModel::speakSentence,
                onUndo = viewModel::undoLastWord,
                onClear = viewModel::clearSentence
            )

            CustomTrainerPanel(
                state = state,
                onEnglishChange = viewModel::updateTrainEnglish,
                onAmharicChange = viewModel::updateTrainAmharic,
                onRecord = viewModel::startRecordingWithCountdown,
                onSaveSign = viewModel::saveCustomSign,
                onExport = onExport,
                onImport = onImport,
                onSpeakSign = viewModel::speakWord,
                onDeleteSign = viewModel::deleteCustomSign,
                onTextFieldFocusChange = onTextFieldFocusChange
            )

            StarterSignsTablePanel(
                activeSignId = state.activeCandidate?.sign?.id,
                onSpeakSign = viewModel::speakWord
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
