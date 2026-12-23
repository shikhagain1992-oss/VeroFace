package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import androidx.compose.runtime.Immutable
import androidx.core.graphics.scale
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AcceleratorMode
import com.example.data.DetectionMode
import com.example.data.FaceEntity
import com.example.data.FaceRepository
import com.example.data.ScannerSettings
import com.example.data.ScannerSettingsRepository
import com.example.ml.DetectedFace
import com.example.ml.FaceDetectorHelper
import com.example.ml.FaceMatchResult
import com.example.ml.FaceRecognizerHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.ArrayDeque

sealed interface RecognitionStatus {
    data object Idle : RecognitionStatus
    data object Scanning : RecognitionStatus
    @Immutable
    data class Matched(val match: FaceMatchResult) : RecognitionStatus
    data object Unknown : RecognitionStatus
}

sealed interface ScannerEvent {
    data object FaceRecognizedHaptic : ScannerEvent
    data object FaceSavedHaptic : ScannerEvent
    data class ShowMessage(val message: String) : ScannerEvent
}

@Immutable
data class ModelStatus(
    val detectorPresent: Boolean = false,
    val detectorReady: Boolean = false,
    val detectorEngine: String = "Checking...",
    val detectorDelegate: String = "Checking...",
    val recognizerPresent: Boolean = false,
    val recognizerReady: Boolean = false,
    val recognizerDelegate: String = "Checking...",
    val embeddingDimension: Int = 192
) {
    val allModelsReady: Boolean
        get() = detectorReady && recognizerReady

    val anyEngineUnavailable: Boolean
        get() = !detectorReady || !recognizerReady
}

@Immutable
data class ScannerUiState(
    val settings: ScannerSettings = ScannerSettings(),
    val savedFaces: List<FaceEntity> = emptyList(),
    val faceThumbnails: Map<Long, String> = emptyMap(),
    val trackedFace: DetectedFace? = null,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val recognitionStatus: RecognitionStatus = RecognitionStatus.Idle,
    val inferenceTimeMs: Long = 0L,
    val fps: Int = 0,
    val modelStatus: ModelStatus = ModelStatus(),
    val isRegisterSheetOpen: Boolean = false,
    val isSavedFacesSheetOpen: Boolean = false,
    val isSettingsSheetOpen: Boolean = false,
    val isModelGuideOpen: Boolean = false,
    val pendingFacePreview: Bitmap? = null,
    val hasPendingEmbedding: Boolean = false,
    val pendingSampleCount: Int = 0,
    val autoPromptPausedForCurrentFace: Boolean = false,
    val enginesInitialized: Boolean = false
)

class ScannerViewModel(
    appContext: Context,
    private val faceRepository: FaceRepository,
    private val settingsRepository: ScannerSettingsRepository
) : ViewModel() {

    private val thumbsDir = File(appContext.filesDir, "face_thumbs").apply { mkdirs() }

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ScannerEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ScannerEvent> = _events.asSharedFlow()

    private val sampleLock = Any()
    private val recentEmbeddings = ArrayDeque<FloatArray>(MAX_SAMPLE_BUFFER)
    private var latestEmbedding: FloatArray? = null
    private var lastFacePreviewBitmap: Bitmap? = null

    private var stableFrameCount: Int = 0
    private var missingFaceFrames: Int = 0
    private var lastRecognizedFaceId: Long? = null
    private var fpsWindowStartMs: Long = SystemClock.uptimeMillis()
    private var fpsFrameCounter: Int = 0
    private var lastRecognitionRunMs: Long = 0L
    private var lastFaceSeenMs: Long = 0L

    @Volatile
    private var cachedFaces: List<FaceEntity> = emptyList()
    private var currentDetectionMode: DetectionMode = DetectionMode.BALANCED
    private var currentAcceleratorMode: AcceleratorMode = AcceleratorMode.CPU
    private var initializedModels = false

    private val detectorHelper = FaceDetectorHelper(appContext.applicationContext)
    private val recognizerHelper = FaceRecognizerHelper(appContext.applicationContext)

    init {
        viewModelScope.launch {
            faceRepository.savedFaces.collect { faces ->
                cachedFaces = faces
                val thumbMap = withContext(Dispatchers.IO) {
                    buildThumbnailMap(faces)
                }
                _uiState.update {
                    it.copy(
                        savedFaces = faces,
                        faceThumbnails = thumbMap
                    )
                }
            }
        }

        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { newSettings ->
                val needReinit = !initializedModels ||
                    newSettings.detectionMode != currentDetectionMode ||
                    newSettings.acceleratorMode != currentAcceleratorMode

                currentDetectionMode = newSettings.detectionMode
                currentAcceleratorMode = newSettings.acceleratorMode
                _uiState.update { it.copy(settings = newSettings) }

                if (needReinit) {
                    initializedModels = true
                    initializeMlEngines(newSettings.detectionMode, newSettings.acceleratorMode)
                }
            }
        }
    }

    private fun initializeMlEngines(
        detectionMode: DetectionMode,
        acceleratorMode: AcceleratorMode
    ) {
        viewModelScope.launch(Dispatchers.Default) {
            detectorHelper.setup(detectionMode, acceleratorMode)
            recognizerHelper.setup(acceleratorMode)
            _uiState.update {
                it.copy(
                    enginesInitialized = true,
                    modelStatus = ModelStatus(
                        detectorPresent = detectorHelper.isModelAssetPresent,
                        detectorReady = detectorHelper.isReady,
                        detectorEngine = detectorHelper.engineName,
                        detectorDelegate = detectorHelper.activeDelegateLabel,
                        recognizerPresent = recognizerHelper.isModelAssetPresent,
                        recognizerReady = recognizerHelper.isReady,
                        recognizerDelegate = recognizerHelper.activeDelegateLabel,
                        embeddingDimension = recognizerHelper.embeddingDimension
                    )
                )
            }
        }
    }

    /**
     * Called on CameraX's dedicated single-thread ImageAnalysis executor.
     * Detection & embedding extraction run synchronously per frame for zero race conditions
     * and exact 1:1 pairing between bounding box and aligned face crop.
     */
    fun analyzeFrame(imageProxy: ImageProxy) {
        val state = _uiState.value
        if (state.isRegisterSheetOpen || state.isSavedFacesSheetOpen || state.isSettingsSheetOpen || state.isModelGuideOpen) {
            imageProxy.close()
            return
        }
        if (!detectorHelper.isReady) {
            imageProxy.close()
            return
        }

        val bundle = detectorHelper.detectFrame(imageProxy, state.settings.useFrontCamera) ?: return

        // Update rolling FPS
        fpsFrameCounter++
        val now = SystemClock.uptimeMillis()
        val elapsed = now - fpsWindowStartMs
        val updatedFps = if (elapsed >= 750L) {
            val fps = ((fpsFrameCounter * 1000L) / elapsed.coerceAtLeast(1L)).toInt()
            fpsWindowStartMs = now
            fpsFrameCounter = 0
            fps
        } else {
            _uiState.value.fps
        }

        val primaryFace = bundle.faces.firstOrNull()
        val crop = bundle.primaryFaceCrop

        if (primaryFace == null) {
            if (crop != null && !crop.isRecycled) crop.recycle()
            missingFaceFrames++
            if (missingFaceFrames >= 4) {
                stableFrameCount = 0
                lastRecognizedFaceId = null
                // Clear transient UI box after brief absence, keep saved sample for 2.5s so tapping Save Face still works
                val clearPending = now - lastFaceSeenMs > PENDING_GRACE_MS
                if (clearPending) {
                    synchronized(sampleLock) {
                        recentEmbeddings.clear()
                        latestEmbedding = null
                    }
                }
                _uiState.update {
                    it.copy(
                        trackedFace = null,
                        frameWidth = bundle.frameWidth,
                        frameHeight = bundle.frameHeight,
                        recognitionStatus = RecognitionStatus.Idle,
                        inferenceTimeMs = bundle.inferenceTimeMs,
                        fps = updatedFps,
                        hasPendingEmbedding = if (clearPending) false else it.hasPendingEmbedding,
                        pendingSampleCount = if (clearPending) 0 else it.pendingSampleCount,
                        autoPromptPausedForCurrentFace = false
                    )
                }
            }
            return
        }

        missingFaceFrames = 0
        stableFrameCount++
        lastFaceSeenMs = now
        val settings = _uiState.value.settings

        val shouldRunRecognition = crop != null &&
            recognizerHelper.isReady &&
            stableFrameCount >= settings.detectionMode.requiredStableFrames &&
            now - lastRecognitionRunMs >= RECOGNITION_THROTTLE_MS

        var recognitionMs = 0L

        if (shouldRunRecognition) {
            lastRecognitionRunMs = now
            val recStart = SystemClock.uptimeMillis()
            val embedding = recognizerHelper.extractEmbedding(crop)
            recognitionMs = (SystemClock.uptimeMillis() - recStart).coerceAtLeast(0L)

            if (embedding != null) {
                val previewCopy = createPreviewThumbnail(crop)
                val sampleCount: Int
                synchronized(sampleLock) {
                    latestEmbedding = embedding
                    if (recentEmbeddings.size >= MAX_SAMPLE_BUFFER) {
                        recentEmbeddings.removeFirst()
                    }
                    recentEmbeddings.addLast(embedding)
                    sampleCount = recentEmbeddings.size
                    lastFacePreviewBitmap = previewCopy
                }

                val match = FaceRecognizerHelper.findBestMatch(
                    embedding = embedding,
                    enrolledFaces = cachedFaces,
                    threshold = _uiState.value.settings.similarityThreshold
                )

                if (match != null) {
                    val isNewMatch = lastRecognizedFaceId != match.face.id
                    lastRecognizedFaceId = match.face.id
                    _uiState.update {
                        it.copy(
                            trackedFace = primaryFace,
                            frameWidth = bundle.frameWidth,
                            frameHeight = bundle.frameHeight,
                            inferenceTimeMs = bundle.inferenceTimeMs + recognitionMs,
                            fps = updatedFps,
                            recognitionStatus = RecognitionStatus.Matched(match),
                            pendingFacePreview = previewCopy,
                            hasPendingEmbedding = true,
                            pendingSampleCount = sampleCount
                        )
                    }
                    if (isNewMatch && _uiState.value.settings.hapticsEnabled) {
                        _events.tryEmit(ScannerEvent.FaceRecognizedHaptic)
                    }
                } else {
                    lastRecognizedFaceId = null
                    val current = _uiState.value
                    // Only auto-prompt once on first launch when no faces are saved yet
                    val shouldAutoPrompt =
                        cachedFaces.isEmpty() &&
                            !current.autoPromptPausedForCurrentFace &&
                            !current.isRegisterSheetOpen &&
                            !current.isSavedFacesSheetOpen &&
                            !current.isSettingsSheetOpen &&
                            !current.isModelGuideOpen &&
                            stableFrameCount >= settings.detectionMode.requiredStableFrames + 4

                    _uiState.update {
                        it.copy(
                            trackedFace = primaryFace,
                            frameWidth = bundle.frameWidth,
                            frameHeight = bundle.frameHeight,
                            inferenceTimeMs = bundle.inferenceTimeMs + recognitionMs,
                            fps = updatedFps,
                            recognitionStatus = RecognitionStatus.Unknown,
                            pendingFacePreview = previewCopy,
                            hasPendingEmbedding = true,
                            pendingSampleCount = sampleCount,
                            isRegisterSheetOpen = if (shouldAutoPrompt) true else it.isRegisterSheetOpen
                        )
                    }
                }
            }
        } else {
            _uiState.update {
                it.copy(
                    trackedFace = primaryFace,
                    frameWidth = bundle.frameWidth,
                    frameHeight = bundle.frameHeight,
                    inferenceTimeMs = bundle.inferenceTimeMs,
                    fps = updatedFps,
                    recognitionStatus = if (it.recognitionStatus == RecognitionStatus.Idle) {
                        RecognitionStatus.Scanning
                    } else {
                        it.recognitionStatus
                    }
                )
            }
        }

        if (crop != null && !crop.isRecycled) {
            crop.recycle()
        }
    }

    fun triggerSaveFaceFlow() {
        val currentState = _uiState.value
        if (currentState.modelStatus.anyEngineUnavailable) {
            _uiState.update { it.copy(isModelGuideOpen = true) }
            return
        }
        val hasEmbedding = synchronized(sampleLock) { latestEmbedding != null }
        if (hasEmbedding) {
            _uiState.update { it.copy(isRegisterSheetOpen = true) }
        } else {
            _events.tryEmit(ScannerEvent.ShowMessage("Center your face in the frame for a moment, then tap Save Face."))
        }
    }

    fun triggerManualScan() {
        stableFrameCount = currentDetectionMode.requiredStableFrames
        lastRecognitionRunMs = 0L
        synchronized(sampleLock) {
            recentEmbeddings.clear()
        }
        _uiState.update {
            it.copy(
                autoPromptPausedForCurrentFace = false,
                recognitionStatus = if (it.trackedFace != null) {
                    RecognitionStatus.Scanning
                } else {
                    RecognitionStatus.Idle
                }
            )
        }
    }

    fun dismissRegisterSheet() {
        _uiState.update {
            it.copy(
                isRegisterSheetOpen = false,
                autoPromptPausedForCurrentFace = true
            )
        }
    }

    fun savePendingFace(name: String, label: String) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return

        val averagedEmbedding: FloatArray?
        val previewCopy: Bitmap?
        synchronized(sampleLock) {
            averagedEmbedding = FaceRecognizerHelper.averageEmbeddings(recentEmbeddings.toList())
                ?: latestEmbedding
            previewCopy = lastFacePreviewBitmap?.let { bmp ->
                if (!bmp.isRecycled) bmp.copy(Bitmap.Config.ARGB_8888, false) else null
            }
        }

        val embedding = averagedEmbedding ?: return

        viewModelScope.launch {
            val savedId = faceRepository.saveFace(
                name = trimmedName,
                label = label.trim(),
                embedding = embedding
            )

            // Save local thumbnail next to DB entry
            val savedThumbPath = withContext(Dispatchers.IO) {
                previewCopy?.let { bmp ->
                    try {
                        val file = File(thumbsDir, "face_$savedId.jpg")
                        FileOutputStream(file).use { out ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                        }
                        file.absolutePath
                    } catch (_: Throwable) {
                        null
                    } finally {
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }
            }

            val savedEntity = FaceEntity(
                id = savedId,
                name = trimmedName,
                label = label.trim(),
                embedding = embedding,
                embeddingDimension = embedding.size,
                createdAt = System.currentTimeMillis()
            )
            // Update local cache immediately so the very next frame recognizes the saved name
            if (cachedFaces.none { it.id == savedId }) {
                cachedFaces = listOf(savedEntity) + cachedFaces
            }
            lastRecognizedFaceId = savedId
            synchronized(sampleLock) {
                recentEmbeddings.clear()
            }

            _uiState.update { current ->
                current.copy(
                    isRegisterSheetOpen = false,
                    autoPromptPausedForCurrentFace = true,
                    recognitionStatus = RecognitionStatus.Matched(
                        FaceMatchResult(face = savedEntity, similarity = 1.0f, distance = 0f)
                    ),
                    faceThumbnails = if (savedThumbPath != null) {
                        current.faceThumbnails + (savedId to savedThumbPath)
                    } else {
                        current.faceThumbnails
                    }
                )
            }

            if (_uiState.value.settings.hapticsEnabled) {
                _events.tryEmit(ScannerEvent.FaceSavedHaptic)
            }
            _events.tryEmit(ScannerEvent.ShowMessage("Saved $trimmedName — rescan anytime to recognize."))
        }
    }

    fun renameFace(id: Long, newName: String, newLabel: String) {
        val trimmedName = newName.trim()
        if (trimmedName.isEmpty()) return
        viewModelScope.launch {
            faceRepository.updateFace(id = id, name = trimmedName, label = newLabel.trim())
            cachedFaces = cachedFaces.map { face ->
                if (face.id == id) face.copy(name = trimmedName, label = newLabel.trim()) else face
            }
            // Update active badge if currently showing this person
            val status = _uiState.value.recognitionStatus
            if (status is RecognitionStatus.Matched && status.match.face.id == id) {
                _uiState.update {
                    it.copy(
                        recognitionStatus = RecognitionStatus.Matched(
                            status.match.copy(
                                face = status.match.face.copy(name = trimmedName, label = newLabel.trim())
                            )
                        )
                    )
                }
            }
            _events.tryEmit(ScannerEvent.ShowMessage("Updated profile for $trimmedName."))
        }
    }

    fun deleteFace(id: Long) {
        viewModelScope.launch {
            faceRepository.deleteFace(id)
            withContext(Dispatchers.IO) {
                File(thumbsDir, "face_$id.jpg").delete()
            }
            cachedFaces = cachedFaces.filterNot { it.id == id }
            if (lastRecognizedFaceId == id) {
                lastRecognizedFaceId = null
                _uiState.update { it.copy(recognitionStatus = RecognitionStatus.Idle) }
            }
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            faceRepository.clearAll()
            withContext(Dispatchers.IO) {
                thumbsDir.listFiles()?.forEach { it.delete() }
            }
            cachedFaces = emptyList()
            lastRecognizedFaceId = null
            synchronized(sampleLock) {
                recentEmbeddings.clear()
                latestEmbedding = null
            }
            _uiState.update {
                it.copy(
                    recognitionStatus = RecognitionStatus.Idle,
                    faceThumbnails = emptyMap(),
                    hasPendingEmbedding = false,
                    pendingSampleCount = 0,
                    pendingFacePreview = null
                )
            }
            _events.tryEmit(ScannerEvent.ShowMessage("All saved faces cleared."))
        }
    }

    fun toggleCamera() {
        val next = !_uiState.value.settings.useFrontCamera
        stableFrameCount = 0
        missingFaceFrames = 0
        lastRecognizedFaceId = null
        synchronized(sampleLock) {
            recentEmbeddings.clear()
            latestEmbedding = null
        }
        viewModelScope.launch {
            settingsRepository.setUseFrontCamera(next)
        }
    }

    fun updateThreshold(threshold: Float) {
        viewModelScope.launch {
            settingsRepository.setSimilarityThreshold(threshold)
        }
    }

    fun updateDetectionMode(mode: DetectionMode) {
        viewModelScope.launch {
            settingsRepository.setDetectionMode(mode)
        }
    }

    fun updateAcceleratorMode(mode: AcceleratorMode) {
        viewModelScope.launch {
            settingsRepository.setAcceleratorMode(mode)
        }
    }

    fun updateHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setHapticsEnabled(enabled)
        }
    }

    fun setSavedFacesSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isSavedFacesSheetOpen = open) }
    }

    fun setSettingsSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isSettingsSheetOpen = open) }
    }

    fun setModelGuideOpen(open: Boolean) {
        _uiState.update { it.copy(isModelGuideOpen = open) }
    }

    fun recheckModels() {
        initializeMlEngines(currentDetectionMode, currentAcceleratorMode)
    }

    private fun buildThumbnailMap(faces: List<FaceEntity>): Map<Long, String> {
        val map = HashMap<Long, String>(faces.size)
        for (face in faces) {
            val file = File(thumbsDir, "face_${face.id}.jpg")
            if (file.exists()) {
                map[face.id] = file.absolutePath
            }
        }
        return map
    }

    private fun createPreviewThumbnail(crop: Bitmap): Bitmap {
        return if (crop.width == PREVIEW_THUMB_SIZE && crop.height == PREVIEW_THUMB_SIZE) {
            crop.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            crop.scale(PREVIEW_THUMB_SIZE, PREVIEW_THUMB_SIZE, filter = true)
        }
    }

    override fun onCleared() {
        super.onCleared()
        detectorHelper.close()
        recognizerHelper.close()
    }

    class Factory(
        private val context: Context,
        private val faceRepository: FaceRepository,
        private val settingsRepository: ScannerSettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(ScannerViewModel::class.java)) {
                return ScannerViewModel(
                    appContext = context.applicationContext,
                    faceRepository = faceRepository,
                    settingsRepository = settingsRepository
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    private companion object {
        const val RECOGNITION_THROTTLE_MS = 220L
        const val MAX_SAMPLE_BUFFER = 4
        const val PENDING_GRACE_MS = 2500L
        const val PREVIEW_THUMB_SIZE = 144
    }
}
