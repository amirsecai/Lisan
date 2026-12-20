package com.example.ui

import android.app.Application
import android.hardware.camera2.CameraCharacteristics
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CustomSignRepository
import com.example.data.LisanDatabase
import com.example.domain.CameraOption
import com.example.domain.CustomSignModel
import com.example.domain.DetectionCandidate
import com.example.domain.HandFrame
import com.example.domain.SignClassifier
import com.example.domain.SignFeatureExtractor
import com.example.domain.SignWord
import com.example.domain.SpeechLanguage
import com.example.domain.StabilityHoldTracker
import com.example.vision.HandTrackerEngine
import com.example.vision.SpeechManager
import com.example.vision.TrackerInitResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ModelState {
    IDLE,
    LOADING,
    READY,
    ERROR
}

enum class CameraPermissionState {
    UNKNOWN,
    GRANTED,
    DENIED,
    PERMANENTLY_DENIED
}

data class LisanUiState(
    val cameraRunning: Boolean = false,
    val permissionState: CameraPermissionState = CameraPermissionState.UNKNOWN,
    val modelState: ModelState = ModelState.IDLE,
    val modelError: String? = null,
    val cameraError: String? = null,
    val availableCameras: List<CameraOption> = emptyList(),
    val selectedCameraId: String? = null,
    val mirrored: Boolean = true,
    val autoSpeak: Boolean = true,
    val autoAdd: Boolean = true,
    val handFrame: HandFrame? = null,
    val activeCandidate: DetectionCandidate? = null,
    val holdProgress: Float = 0f,
    val confirmedSign: SignWord? = null,
    val sentenceWords: List<SignWord> = emptyList(),
    val customSigns: List<CustomSignModel> = emptyList(),
    val trainEnglish: String = "",
    val trainAmharic: String = "",
    val recordedHandCount: Int? = null,
    val recordedSamples: List<FloatArray> = emptyList(),
    val countdownSeconds: Int = 0,
    val isCapturingFrames: Boolean = false,
    val noticeMessage: String? = null
) {
    val selectedCamera: CameraOption?
        get() = availableCameras.firstOrNull { it.cameraId == selectedCameraId } ?: availableCameras.firstOrNull()

    val isFrontCamera: Boolean
        get() = selectedCamera?.lensFacing == CameraCharacteristics.LENS_FACING_FRONT

    val detectedHandCount: Int
        get() = handFrame?.hands?.size ?: 0

    val canSaveCustomSign: Boolean
        get() = trainEnglish.trim().isNotEmpty() &&
            recordedHandCount != null &&
            recordedSamples.size >= TARGET_RECORD_FRAMES &&
            !isCapturingFrames

    val cameraStatusText: String
        get() = when {
            permissionState == CameraPermissionState.DENIED ||
                permissionState == CameraPermissionState.PERMANENTLY_DENIED -> "Camera blocked"
            cameraError != null -> "Camera error"
            modelState == ModelState.LOADING -> "Loading model"
            modelState == ModelState.ERROR -> "Model error"
            cameraRunning -> {
                val h = detectedHandCount
                "Camera active · $h ${if (h == 1) "hand" else "hands"}"
            }
            else -> "Camera off"
        }

    val videoBarProgress: Float
        get() = when {
            isCapturingFrames -> (recordedSamples.size.toFloat() / TARGET_RECORD_FRAMES).coerceIn(0f, 1f)
            countdownSeconds > 0 -> 0f
            else -> holdProgress.coerceIn(0f, 1f)
        }

    companion object {
        const val TARGET_RECORD_FRAMES = 30
        const val CAPTURE_INTERVAL_MS = 55L
    }
}

class LisanViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = CustomSignRepository(
        context = application,
        dao = LisanDatabase.getInstance(application).customSignDao()
    )
    val handTracker = HandTrackerEngine(application)
    private val speechManager = SpeechManager(application)
    private val stabilityTracker = StabilityHoldTracker(holdDurationMs = 600L)

    private val _uiState = MutableStateFlow(LisanUiState())
    val uiState: StateFlow<LisanUiState> = _uiState.asStateFlow()

    @Volatile
    private var latestCustomSigns: List<CustomSignModel> = emptyList()

    private var countdownJob: Job? = null
    private var lastSampleAtMs: Long = 0L

    init {
        viewModelScope.launch {
            repository.customSigns.collect { signs ->
                latestCustomSigns = signs
                _uiState.update { it.copy(customSigns = signs) }
            }
        }
        viewModelScope.launch {
            repository.preferences.collect { prefs ->
                _uiState.update {
                    it.copy(
                        autoSpeak = prefs.autoSpeak,
                        autoAdd = prefs.autoAdd
                    )
                }
            }
        }
    }

    fun onPermissionResult(granted: Boolean, shouldShowRationale: Boolean) {
        if (granted) {
            _uiState.update {
                it.copy(
                    permissionState = CameraPermissionState.GRANTED,
                    cameraError = null
                )
            }
            startCameraInternal()
        } else {
            val state = if (shouldShowRationale) {
                CameraPermissionState.DENIED
            } else {
                CameraPermissionState.PERMANENTLY_DENIED
            }
            _uiState.update {
                it.copy(
                    cameraRunning = false,
                    permissionState = state
                )
            }
        }
    }

    fun setPermissionAlreadyGranted() {
        if (_uiState.value.permissionState != CameraPermissionState.GRANTED) {
            _uiState.update { it.copy(permissionState = CameraPermissionState.GRANTED) }
        }
    }

    fun startCamera() {
        if (_uiState.value.permissionState != CameraPermissionState.GRANTED) return
        startCameraInternal()
    }

    private fun startCameraInternal() {
        _uiState.update {
            it.copy(
                cameraRunning = true,
                cameraError = null
            )
        }
        ensureTrackerReady()
    }

    fun stopCamera() {
        cancelRecording()
        stabilityTracker.reset()
        _uiState.update {
            it.copy(
                cameraRunning = false,
                handFrame = null,
                activeCandidate = null,
                holdProgress = 0f
            )
        }
    }

    fun retryModelLoad() {
        ensureTrackerReady()
    }

    private fun ensureTrackerReady() {
        val current = _uiState.value.modelState
        if (current == ModelState.READY || current == ModelState.LOADING) return

        _uiState.update { it.copy(modelState = ModelState.LOADING, modelError = null) }
        viewModelScope.launch {
            when (val result = handTracker.ensureInitialized()) {
                is TrackerInitResult.Ready -> {
                    _uiState.update { it.copy(modelState = ModelState.READY, modelError = null) }
                }
                is TrackerInitResult.Error -> {
                    _uiState.update {
                        it.copy(modelState = ModelState.ERROR, modelError = result.message)
                    }
                }
            }
        }
    }

    fun onAvailableCamerasUpdated(cameras: List<CameraOption>) {
        _uiState.update { state ->
            if (cameras.isEmpty()) {
                state.copy(
                    availableCameras = emptyList(),
                    selectedCameraId = null,
                    cameraError = "No camera detected."
                )
            } else {
                val existingValid = cameras.any { it.cameraId == state.selectedCameraId }
                val chosen = if (existingValid) {
                    cameras.first { it.cameraId == state.selectedCameraId }
                } else {
                    cameras.firstOrNull { it.lensFacing == CameraCharacteristics.LENS_FACING_FRONT }
                        ?: cameras.first()
                }
                val defaultMirror = if (existingValid) {
                    state.mirrored
                } else {
                    chosen.lensFacing == CameraCharacteristics.LENS_FACING_FRONT
                }
                state.copy(
                    availableCameras = cameras,
                    selectedCameraId = chosen.cameraId,
                    mirrored = defaultMirror,
                    cameraError = null
                )
            }
        }
    }

    fun onCameraBindError(message: String) {
        _uiState.update {
            it.copy(
                cameraRunning = false,
                cameraError = message
            )
        }
    }

    fun switchCamera() {
        val cameras = _uiState.value.availableCameras
        if (cameras.size < 2) return
        val currentIndex = cameras.indexOfFirst { it.cameraId == _uiState.value.selectedCameraId }
        val next = cameras[(currentIndex + 1).coerceAtLeast(0) % cameras.size]
        selectCamera(next.cameraId)
    }

    fun selectCamera(cameraId: String) {
        val chosen = _uiState.value.availableCameras.firstOrNull { it.cameraId == cameraId } ?: return
        stabilityTracker.reset()
        _uiState.update {
            it.copy(
                selectedCameraId = chosen.cameraId,
                mirrored = chosen.lensFacing == CameraCharacteristics.LENS_FACING_FRONT,
                handFrame = null,
                activeCandidate = null,
                holdProgress = 0f
            )
        }
    }

    fun toggleMirror() {
        _uiState.update { it.copy(mirrored = !it.mirrored) }
    }

    fun toggleAutoSpeak() {
        val next = !_uiState.value.autoSpeak
        _uiState.update { it.copy(autoSpeak = next) }
        viewModelScope.launch { repository.setAutoSpeak(next) }
    }

    fun setAutoAdd(enabled: Boolean) {
        _uiState.update { it.copy(autoAdd = enabled) }
        viewModelScope.launch { repository.setAutoAdd(enabled) }
    }

    fun onHandFrameAnalyzed(frame: HandFrame?) {
        val currentState = _uiState.value
        if (!currentState.cameraRunning) return
        val nowMs = SystemClock.elapsedRealtime()
        val hands = frame?.hands.orEmpty()

        if (currentState.countdownSeconds > 0) {
            _uiState.update { it.copy(handFrame = frame) }
            return
        }

        if (currentState.isCapturingFrames) {
            if (hands.isNotEmpty() && nowMs - lastSampleAtMs >= LisanUiState.CAPTURE_INTERVAL_MS) {
                val lockedCount = currentState.recordedHandCount
                val extracted: Pair<Int, FloatArray>? = when (lockedCount) {
                    null -> SignFeatureExtractor.extractForFrame(hands)
                    2 -> SignFeatureExtractor.extractTwoHands(hands)?.let { 2 to it }
                    else -> SignFeatureExtractor.extractSingleHand(hands[0].landmarks)?.let { 1 to it }
                }

                if (extracted != null) {
                    val (handCount, vector) = extracted
                    lastSampleAtMs = nowMs
                    val updated = currentState.recordedSamples + vector
                    val finished = updated.size >= LisanUiState.TARGET_RECORD_FRAMES
                    _uiState.update { state ->
                        state.copy(
                            handFrame = frame,
                            recordedHandCount = handCount,
                            recordedSamples = updated.take(LisanUiState.TARGET_RECORD_FRAMES),
                            isCapturingFrames = !finished,
                            noticeMessage = if (finished) {
                                "Recorded 30 frames ($handCount ${if (handCount == 1) "hand" else "hands"})"
                            } else {
                                state.noticeMessage
                            }
                        )
                    }
                    return
                }
            }
            _uiState.update { it.copy(handFrame = frame) }
            return
        }

        val candidate = if (hands.isNotEmpty()) {
            SignClassifier.classify(hands, latestCustomSigns)
        } else {
            null
        }
        val holdUpdate = stabilityTracker.update(candidate, nowMs)
        val confirmed = holdUpdate.newlyConfirmed

        _uiState.update { state ->
            val updatedSentence = if (confirmed != null && state.autoAdd) {
                state.sentenceWords + confirmed
            } else {
                state.sentenceWords
            }
            state.copy(
                handFrame = frame,
                activeCandidate = holdUpdate.activeCandidate,
                holdProgress = holdUpdate.progress,
                confirmedSign = confirmed ?: state.confirmedSign,
                sentenceWords = updatedSentence
            )
        }

        if (confirmed != null && _uiState.value.autoSpeak) {
            speechManager.speakWord(confirmed, SpeechLanguage.BILINGUAL)
        }
    }

    fun speakWord(word: SignWord) {
        speechManager.speakWord(word, SpeechLanguage.BILINGUAL)
    }

    fun speakCurrentOrSentence() {
        val state = _uiState.value
        when {
            state.sentenceWords.isNotEmpty() -> {
                speechManager.speakSentence(state.sentenceWords, SpeechLanguage.BILINGUAL)
            }
            state.confirmedSign != null -> {
                speechManager.speakWord(state.confirmedSign, SpeechLanguage.BILINGUAL)
            }
        }
    }

    fun speakSentence() {
        val words = _uiState.value.sentenceWords
        if (words.isNotEmpty()) {
            speechManager.speakSentence(words, SpeechLanguage.BILINGUAL)
        }
    }

    fun undoLastWord() {
        _uiState.update { state ->
            if (state.sentenceWords.isEmpty()) state
            else state.copy(sentenceWords = state.sentenceWords.dropLast(1))
        }
    }

    fun clearSentence() {
        _uiState.update { it.copy(sentenceWords = emptyList()) }
    }

    fun updateTrainEnglish(value: String) {
        _uiState.update { it.copy(trainEnglish = value) }
    }

    fun updateTrainAmharic(value: String) {
        _uiState.update { it.copy(trainAmharic = value) }
    }

    fun startRecordingWithCountdown() {
        val state = _uiState.value
        if (!state.cameraRunning) {
            showNotice("Start Camera first")
            return
        }
        if (state.modelState != ModelState.READY) {
            showNotice("Model loading")
            return
        }

        cancelRecording()
        _uiState.update {
            it.copy(
                recordedSamples = emptyList(),
                recordedHandCount = null,
                countdownSeconds = 2,
                isCapturingFrames = false
            )
        }

        countdownJob = viewModelScope.launch {
            delay(1000L)
            _uiState.update { it.copy(countdownSeconds = 1) }
            delay(1000L)
            lastSampleAtMs = 0L
            _uiState.update { it.copy(countdownSeconds = 0, isCapturingFrames = true) }
        }
    }

    private fun cancelRecording() {
        countdownJob?.cancel()
        countdownJob = null
        _uiState.update {
            it.copy(
                countdownSeconds = 0,
                isCapturingFrames = false
            )
        }
    }

    fun saveCustomSign() {
        val state = _uiState.value
        val english = state.trainEnglish.trim()
        val amharic = state.trainAmharic.trim()
        val samples = state.recordedSamples
        val handCount = state.recordedHandCount ?: 1
        if (english.isEmpty() || samples.size < LisanUiState.TARGET_RECORD_FRAMES) return

        viewModelScope.launch {
            repository.saveCustomSign(english, amharic, handCount, samples)
            _uiState.update {
                it.copy(
                    trainEnglish = "",
                    trainAmharic = "",
                    recordedHandCount = null,
                    recordedSamples = emptyList(),
                    isCapturingFrames = false,
                    noticeMessage = "Saved $english"
                )
            }
        }
    }

    fun deleteCustomSign(id: String) {
        viewModelScope.launch {
            repository.deleteCustomSign(id)
            showNotice("Sign deleted")
        }
    }

    fun buildExportJson(onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            if (latestCustomSigns.isEmpty()) {
                onResult(Result.failure(IllegalStateException("No custom signs")))
                return@launch
            }
            val json = withContext(Dispatchers.IO) { repository.exportAllAsJson() }
            onResult(Result.success(json))
        }
    }

    fun importSignsFromJson(rawJson: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { repository.importFromJson(rawJson) }
            result.fold(
                onSuccess = { count ->
                    showNotice("Imported $count ${if (count == 1) "sign" else "signs"}")
                },
                onFailure = { error ->
                    showNotice(error.message ?: "Invalid JSON file")
                }
            )
        }
    }

    fun showNotice(message: String) {
        _uiState.update { it.copy(noticeMessage = message) }
    }

    fun clearNotice() {
        _uiState.update { it.copy(noticeMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        countdownJob?.cancel()
        handTracker.close()
        speechManager.shutdown()
    }
}
