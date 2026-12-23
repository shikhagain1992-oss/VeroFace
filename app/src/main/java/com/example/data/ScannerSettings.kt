package com.example.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "veroface_settings"
)

enum class DetectionMode(
    val displayName: String,
    val description: String,
    val minDetectionConfidence: Float,
    val minFrameIntervalMs: Long,
    val requiredStableFrames: Int
) {
    FAST(
        displayName = "Fast",
        description = "Lowest latency for rapid scanning",
        minDetectionConfidence = 0.50f,
        minFrameIntervalMs = 0L,
        requiredStableFrames = 2
    ),
    BALANCED(
        displayName = "Balanced",
        description = "Best mix of speed and accuracy",
        minDetectionConfidence = 0.60f,
        minFrameIntervalMs = 16L,
        requiredStableFrames = 3
    ),
    ACCURATE(
        displayName = "Accurate",
        description = "Stricter stability before matching",
        minDetectionConfidence = 0.72f,
        minFrameIntervalMs = 33L,
        requiredStableFrames = 5
    )
}

enum class AcceleratorMode(
    val displayName: String,
    val description: String
) {
    CPU(
        displayName = "CPU (Recommended)",
        description = "Most reliable across all phones and emulators"
    ),
    AUTO_GPU(
        displayName = "Auto GPU",
        description = "Uses GPU delegate with safe CPU fallback"
    )
}

@Immutable
data class ScannerSettings(
    val useFrontCamera: Boolean = true,
    val similarityThreshold: Float = DEFAULT_SIMILARITY_THRESHOLD,
    val detectionMode: DetectionMode = DetectionMode.BALANCED,
    val acceleratorMode: AcceleratorMode = AcceleratorMode.CPU,
    val hapticsEnabled: Boolean = true
)

const val DEFAULT_SIMILARITY_THRESHOLD = 0.66f
const val MIN_SIMILARITY_THRESHOLD = 0.45f
const val MAX_SIMILARITY_THRESHOLD = 0.90f

class ScannerSettingsRepository(context: Context) {
    private val dataStore = context.applicationContext.settingsDataStore

    val settingsFlow: Flow<ScannerSettings> = dataStore.data.map { prefs ->
        val detectionModeName = prefs[KEY_DETECTION_MODE] ?: DetectionMode.BALANCED.name
        val acceleratorName = prefs[KEY_ACCELERATOR_MODE] ?: AcceleratorMode.CPU.name
        ScannerSettings(
            useFrontCamera = prefs[KEY_FRONT_CAMERA] ?: true,
            similarityThreshold = (prefs[KEY_THRESHOLD] ?: DEFAULT_SIMILARITY_THRESHOLD)
                .coerceIn(MIN_SIMILARITY_THRESHOLD, MAX_SIMILARITY_THRESHOLD),
            detectionMode = runCatching { DetectionMode.valueOf(detectionModeName) }
                .getOrDefault(DetectionMode.BALANCED),
            acceleratorMode = runCatching { AcceleratorMode.valueOf(acceleratorName) }
                .getOrDefault(AcceleratorMode.CPU),
            hapticsEnabled = prefs[KEY_HAPTICS] ?: true
        )
    }

    suspend fun setUseFrontCamera(useFront: Boolean) {
        dataStore.edit { it[KEY_FRONT_CAMERA] = useFront }
    }

    suspend fun setSimilarityThreshold(threshold: Float) {
        dataStore.edit {
            it[KEY_THRESHOLD] = threshold.coerceIn(MIN_SIMILARITY_THRESHOLD, MAX_SIMILARITY_THRESHOLD)
        }
    }

    suspend fun setDetectionMode(mode: DetectionMode) {
        dataStore.edit { it[KEY_DETECTION_MODE] = mode.name }
    }

    suspend fun setAcceleratorMode(mode: AcceleratorMode) {
        dataStore.edit { it[KEY_ACCELERATOR_MODE] = mode.name }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_HAPTICS] = enabled }
    }

    private companion object {
        val KEY_FRONT_CAMERA = booleanPreferencesKey("use_front_camera")
        val KEY_THRESHOLD = floatPreferencesKey("similarity_threshold")
        val KEY_DETECTION_MODE = stringPreferencesKey("detection_mode")
        val KEY_ACCELERATOR_MODE = stringPreferencesKey("accelerator_mode")
        val KEY_HAPTICS = booleanPreferencesKey("haptics_enabled")
    }
}
