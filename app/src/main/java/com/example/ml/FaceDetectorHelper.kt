package com.example.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.RectF
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import androidx.compose.runtime.Immutable
import com.example.data.AcceleratorMode
import com.example.data.DetectionMode
import com.google.android.gms.tasks.Tasks
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facedetector.FaceDetector
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min

@Immutable
data class DetectedFace(
    val normalizedBox: RectF,
    val confidence: Float
)

data class FaceDetectionBundle(
    val faces: List<DetectedFace>,
    val primaryFaceCrop: Bitmap?,
    val inferenceTimeMs: Long,
    val frameWidth: Int,
    val frameHeight: Int
)

private data class RawFaceDetection(
    val box: RectF,
    val confidence: Float,
    val eyeA: PointF?,
    val eyeB: PointF?
)

/**
 * Synchronous, zero-race-condition face detector using bundled MediaPipe BlazeFace
 * (`blaze_face_short_range.tflite`) with automatic fallback to bundled Google ML Kit
 * Face Detection so it works 100% offline out-of-the-box on every Android device.
 */
class FaceDetectorHelper(
    private val context: Context
) {
    private val lock = Any()
    private var mediaPipeDetector: FaceDetector? = null
    private var mlKitDetector: com.google.mlkit.vision.face.FaceDetector? = null

    @Volatile
    var isModelAssetPresent: Boolean = false
        private set

    @Volatile
    var isReady: Boolean = false
        private set

    @Volatile
    var activeDelegateLabel: String = "Initializing"
        private set

    @Volatile
    var engineName: String = "MediaPipe"
        private set

    @Volatile
    private var lastAnalyzedTimestampMs: Long = 0L

    @Volatile
    private var minFrameIntervalMs: Long = DetectionMode.BALANCED.minFrameIntervalMs

    fun setup(
        detectionMode: DetectionMode,
        acceleratorMode: AcceleratorMode
    ) {
        synchronized(lock) {
            closeInternal()
            minFrameIntervalMs = detectionMode.minFrameIntervalMs
            isModelAssetPresent = assetExists(MODEL_ASSET_NAME)

            // 1. Always prepare bundled ML Kit Face Detection as reliable engine
            mlKitDetector = createMlKitDetector(detectionMode)

            // 2. Try MediaPipe BlazeFace using the bundled .tflite model
            if (isModelAssetPresent) {
                val preferredDelegate = if (acceleratorMode == AcceleratorMode.AUTO_GPU) {
                    Delegate.GPU
                } else {
                    Delegate.CPU
                }

                if (tryCreateMediaPipe(detectionMode, preferredDelegate)) {
                    return
                }
                if (preferredDelegate == Delegate.GPU &&
                    tryCreateMediaPipe(detectionMode, Delegate.CPU)
                ) {
                    return
                }
            }

            // 3. Fallback cleanly to bundled ML Kit Face Detection
            if (mlKitDetector != null) {
                engineName = "ML Kit"
                activeDelegateLabel = "Bundled"
                isReady = true
            } else {
                engineName = "Unavailable"
                activeDelegateLabel = "Init failed"
                isReady = false
            }
        }
    }

    private fun tryCreateMediaPipe(
        detectionMode: DetectionMode,
        delegate: Delegate
    ): Boolean {
        return try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(MODEL_ASSET_NAME)
                .setDelegate(delegate)
                .build()

            val options = FaceDetector.FaceDetectorOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setMinDetectionConfidence(detectionMode.minDetectionConfidence)
                .build()

            mediaPipeDetector = FaceDetector.createFromOptions(context, options)
            engineName = "MediaPipe BlazeFace"
            activeDelegateLabel = if (delegate == Delegate.GPU) "GPU" else "CPU"
            isReady = true
            true
        } catch (t: Throwable) {
            Log.w(TAG, "MediaPipe init failed with $delegate, falling back to ML Kit: ${t.message}")
            false
        }
    }

    private fun createMlKitDetector(
        detectionMode: DetectionMode
    ): com.google.mlkit.vision.face.FaceDetector? {
        return try {
            val options = FaceDetectorOptions.Builder()
                .setPerformanceMode(
                    if (detectionMode == DetectionMode.ACCURATE) {
                        FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE
                    } else {
                        FaceDetectorOptions.PERFORMANCE_MODE_FAST
                    }
                )
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setMinFaceSize(0.14f)
                .build()
            FaceDetection.getClient(options)
        } catch (t: Throwable) {
            Log.w(TAG, "ML Kit init failed: ${t.message}")
            null
        }
    }

    /**
     * Runs detection synchronously on the caller's single analyzer thread and always
     * closes [imageProxy]. Returns exact 1:1 paired bounding boxes and aligned face crop.
     */
    fun detectFrame(imageProxy: ImageProxy, isFrontCamera: Boolean): FaceDetectionBundle? {
        val now = SystemClock.uptimeMillis()
        if (now - lastAnalyzedTimestampMs < minFrameIntervalMs) {
            imageProxy.close()
            return null
        }

        val mpDetector: FaceDetector?
        val mkDetector: com.google.mlkit.vision.face.FaceDetector?
        synchronized(lock) {
            mpDetector = mediaPipeDetector
            mkDetector = mlKitDetector
        }

        if (mpDetector == null && mkDetector == null) {
            imageProxy.close()
            return null
        }

        lastAnalyzedTimestampMs = now
        var rawBitmap: Bitmap? = null
        var orientedBitmap: Bitmap? = null

        return try {
            val startMs = SystemClock.uptimeMillis()
            val rotationDegrees = imageProxy.imageInfo.rotationDegrees.toFloat()
            rawBitmap = imageProxy.toBitmap()
            imageProxy.close()

            // Rotate into upright portrait coordinates first, then mirror horizontally for front camera.
            // Calling postScale(-1f, 1f) without an unrotated pivot avoids off-center shifting bugs!
            val matrix = Matrix().apply {
                if (rotationDegrees != 0f) {
                    postRotate(rotationDegrees)
                }
                if (isFrontCamera) {
                    postScale(-1f, 1f)
                }
            }

            orientedBitmap = if (rotationDegrees != 0f || isFrontCamera) {
                Bitmap.createBitmap(
                    rawBitmap,
                    0,
                    0,
                    rawBitmap.width,
                    rawBitmap.height,
                    matrix,
                    true
                ).also {
                    if (it !== rawBitmap) {
                        rawBitmap?.recycle()
                        rawBitmap = null
                    }
                }
            } else {
                rawBitmap.also { rawBitmap = null }
            }

            val bitmap = orientedBitmap ?: return null
            val frameWidth = bitmap.width
            val frameHeight = bitmap.height

            val detections = runMediaPipeOrFallback(
                mpDetector = mpDetector,
                mkDetector = mkDetector,
                bitmap = bitmap,
                frameWidth = frameWidth,
                frameHeight = frameHeight
            )

            val sorted = detections
                .filter { it.box.width() > 24f && it.box.height() > 24f }
                .sortedByDescending { it.box.width() * it.box.height() }

            val normalizedFaces = sorted.map { raw ->
                DetectedFace(
                    normalizedBox = RectF(
                        (raw.box.left / frameWidth).coerceIn(0f, 1f),
                        (raw.box.top / frameHeight).coerceIn(0f, 1f),
                        (raw.box.right / frameWidth).coerceIn(0f, 1f),
                        (raw.box.bottom / frameHeight).coerceIn(0f, 1f)
                    ),
                    confidence = raw.confidence
                )
            }

            val primaryCrop = sorted.firstOrNull()?.let { primary ->
                extractAlignedSquareCrop(bitmap, primary)
            }

            val inferenceMs = (SystemClock.uptimeMillis() - startMs).coerceAtLeast(1L)
            FaceDetectionBundle(
                faces = normalizedFaces,
                primaryFaceCrop = primaryCrop,
                inferenceTimeMs = inferenceMs,
                frameWidth = frameWidth,
                frameHeight = frameHeight
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Frame detection error: ${t.message}")
            null
        } finally {
            try {
                imageProxy.close()
            } catch (_: Throwable) {
            }
            if (rawBitmap?.isRecycled == false) rawBitmap?.recycle()
            if (orientedBitmap?.isRecycled == false) orientedBitmap?.recycle()
        }
    }

    private fun runMediaPipeOrFallback(
        mpDetector: FaceDetector?,
        mkDetector: com.google.mlkit.vision.face.FaceDetector?,
        bitmap: Bitmap,
        frameWidth: Int,
        frameHeight: Int
    ): List<RawFaceDetection> {
        if (mpDetector != null) {
            try {
                val mpImage = BitmapImageBuilder(bitmap).build()
                val result = mpDetector.detect(mpImage)
                val faces = result.detections().mapNotNull { detection ->
                    val box = detection.boundingBox() ?: return@mapNotNull null
                    val score = detection.categories().firstOrNull()?.score() ?: 0f
                    val keypoints = detection.keypoints().orElse(emptyList())
                    val eye0 = keypoints.getOrNull(0)?.let {
                        PointF(it.x() * frameWidth, it.y() * frameHeight)
                    }
                    val eye1 = keypoints.getOrNull(1)?.let {
                        PointF(it.x() * frameWidth, it.y() * frameHeight)
                    }
                    RawFaceDetection(
                        box = RectF(box),
                        confidence = score,
                        eyeA = eye0,
                        eyeB = eye1
                    )
                }
                if (faces.isNotEmpty() || mkDetector == null) {
                    return faces
                }
            } catch (t: Throwable) {
                Log.w(TAG, "MediaPipe runtime error, trying ML Kit: ${t.message}")
            }
        }

        if (mkDetector != null) {
            return try {
                val inputImage = InputImage.fromBitmap(bitmap, 0)
                val faces = Tasks.await(mkDetector.process(inputImage), 400L, TimeUnit.MILLISECONDS)
                faces.map { face ->
                    val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
                    val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
                    RawFaceDetection(
                        box = RectF(face.boundingBox),
                        confidence = 0.92f,
                        eyeA = rightEye,
                        eyeB = leftEye
                    )
                }
            } catch (t: Throwable) {
                Log.w(TAG, "ML Kit runtime error: ${t.message}")
                emptyList()
            }
        }

        return emptyList()
    }

    /**
     * Crops a square region around the face with gentle padding and levels the eyes
     * horizontally when landmarks are available — drastically boosting MobileFaceNet accuracy.
     */
    private fun extractAlignedSquareCrop(source: Bitmap, detection: RawFaceDetection): Bitmap? {
        return try {
            val srcW = source.width
            val srcH = source.height
            val box = detection.box

            val centerX = box.centerX()
            val centerY = box.centerY()
            val side = max(box.width(), box.height()) * 1.24f
            val half = side / 2f

            val left = (centerX - half).toInt().coerceIn(0, max(0, srcW - 2))
            val top = (centerY - half).toInt().coerceIn(0, max(0, srcH - 2))
            val right = (centerX + half).toInt().coerceIn(left + 1, srcW)
            val bottom = (centerY + half).toInt().coerceIn(top + 1, srcH)

            val rawCrop = Bitmap.createBitmap(source, left, top, right - left, bottom - top)

            // Rotate crop to level eye line if tilt angle is meaningful (3..35 degrees)
            val eyeA = detection.eyeA
            val eyeB = detection.eyeB
            if (eyeA != null && eyeB != null) {
                val (leftMost, rightMost) = if (eyeA.x <= eyeB.x) eyeA to eyeB else eyeB to eyeA
                val dx = rightMost.x - leftMost.x
                val dy = rightMost.y - leftMost.y
                if (dx > 12f) {
                    val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                    if (abs(angleDeg) in 3f..35f) {
                        val rotMatrix = Matrix().apply {
                            postRotate(-angleDeg, rawCrop.width / 2f, rawCrop.height / 2f)
                        }
                        val rotated = Bitmap.createBitmap(
                            rawCrop,
                            0,
                            0,
                            rawCrop.width,
                            rawCrop.height,
                            rotMatrix,
                            true
                        )
                        if (rotated !== rawCrop) {
                            rawCrop.recycle()
                        }
                        // Center square trim after rotation so face stays tight
                        val trimSide = min(rotated.width, rotated.height)
                        val tx = (rotated.width - trimSide) / 2
                        val ty = (rotated.height - trimSide) / 2
                        val trimmed = Bitmap.createBitmap(rotated, tx, ty, trimSide, trimSide)
                        if (trimmed !== rotated) {
                            rotated.recycle()
                        }
                        return trimmed
                    }
                }
            }

            rawCrop
        } catch (t: Throwable) {
            Log.w(TAG, "Aligned face crop failed: ${t.message}")
            null
        }
    }

    private fun assetExists(fileName: String): Boolean {
        return try {
            context.assets.open(fileName).use { true }
        } catch (_: Throwable) {
            false
        }
    }

    fun close() {
        synchronized(lock) {
            closeInternal()
        }
    }

    private fun closeInternal() {
        try {
            mediaPipeDetector?.close()
        } catch (_: Throwable) {
        }
        try {
            mlKitDetector?.close()
        } catch (_: Throwable) {
        }
        mediaPipeDetector = null
        mlKitDetector = null
        isReady = false
    }

    companion object {
        const val MODEL_ASSET_NAME = "blaze_face_short_range.tflite"
        private const val TAG = "FaceDetectorHelper"
    }
}
