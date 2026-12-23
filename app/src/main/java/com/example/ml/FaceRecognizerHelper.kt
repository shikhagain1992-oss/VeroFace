package com.example.ml

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.graphics.scale
import com.example.data.AcceleratorMode
import com.example.data.FaceEntity
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.GpuDelegate
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.min
import kotlin.math.sqrt

@Immutable
data class FaceMatchResult(
    val face: FaceEntity,
    val similarity: Float,
    val distance: Float
)

/**
 * On-device LiteRT (16 KB page-size aligned) MobileFaceNet embedding extractor & matcher.
 * Bundled `mobilefacenet.tflite` takes Float32 [1, 112, 112, 3] RGB in [-1, 1] and outputs
 * Float32 [1, 192] L2-normalized embeddings.
 */
class FaceRecognizerHelper(
    private val context: Context
) {
    private val lock = Any()
    private var interpreter: Interpreter? = null
    private var gpuDelegate: GpuDelegate? = null
    private var inputBuffer: ByteBuffer? = null
    private var pixelBuffer: IntArray = IntArray(0)

    @Volatile
    var isModelAssetPresent: Boolean = false
        private set

    @Volatile
    var isReady: Boolean = false
        private set

    @Volatile
    var inputImageSize: Int = DEFAULT_INPUT_SIZE
        private set

    @Volatile
    var embeddingDimension: Int = DEFAULT_EMBEDDING_DIM
        private set

    @Volatile
    var activeDelegateLabel: String = "Initializing"
        private set

    fun setup(acceleratorMode: AcceleratorMode) {
        synchronized(lock) {
            closeInternal()
            isModelAssetPresent = assetExists(MODEL_ASSET_NAME)
            if (!isModelAssetPresent) {
                activeDelegateLabel = "Model missing"
                isReady = false
                return
            }

            val modelBuffer = loadModelFile(MODEL_ASSET_NAME)
            if (modelBuffer == null) {
                activeDelegateLabel = "Load failed"
                isReady = false
                return
            }

            val tryGpu = acceleratorMode == AcceleratorMode.AUTO_GPU
            if (tryGpu && tryInitInterpreter(modelBuffer, useGpu = true)) {
                return
            }
            if (tryInitInterpreter(modelBuffer, useGpu = false)) {
                return
            }

            activeDelegateLabel = "Init failed"
            isReady = false
        }
    }

    private fun tryInitInterpreter(modelBuffer: MappedByteBuffer, useGpu: Boolean): Boolean {
        var delegate: GpuDelegate? = null
        return try {
            val options = Interpreter.Options().apply {
                setNumThreads(4)
                if (useGpu) {
                    delegate = GpuDelegate()
                    addDelegate(delegate)
                }
            }
            val instance = Interpreter(modelBuffer, options)
            val inputShape = instance.getInputTensor(0).shape() // [1, 112, 112, 3]
            val outputShape = instance.getOutputTensor(0).shape() // [1, 192] or [1, 512]

            val detectedSize = if (inputShape.size >= 3 && inputShape[1] > 0) {
                inputShape[1]
            } else {
                DEFAULT_INPUT_SIZE
            }
            val detectedDim = if (outputShape.size >= 2 && outputShape[1] > 0) {
                outputShape[1]
            } else {
                DEFAULT_EMBEDDING_DIM
            }

            interpreter = instance
            gpuDelegate = delegate
            inputImageSize = detectedSize
            embeddingDimension = detectedDim
            pixelBuffer = IntArray(detectedSize * detectedSize)
            inputBuffer = ByteBuffer
                .allocateDirect(1 * detectedSize * detectedSize * 3 * Float.SIZE_BYTES)
                .order(ByteOrder.nativeOrder())

            activeDelegateLabel = if (useGpu) "GPU" else "CPU"
            isReady = true
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to init MobileFaceNet (useGpu=$useGpu): ${t.message}")
            try {
                delegate?.close()
            } catch (_: Throwable) {
            }
            false
        }
    }

    fun extractEmbedding(faceCrop: Bitmap): FloatArray? {
        synchronized(lock) {
            val instance = interpreter ?: return null
            val buffer = inputBuffer ?: return null
            val size = inputImageSize
            val dim = embeddingDimension

            var squaredCrop: Bitmap? = null
            var resized: Bitmap? = null

            return try {
                // Ensure square aspect ratio so facial geometry is never squashed
                val squareSource = if (faceCrop.width == faceCrop.height) {
                    faceCrop
                } else {
                    val minSide = min(faceCrop.width, faceCrop.height)
                    val x = (faceCrop.width - minSide) / 2
                    val y = (faceCrop.height - minSide) / 2
                    Bitmap.createBitmap(faceCrop, x, y, minSide, minSide).also { squaredCrop = it }
                }

                resized = if (squareSource.width == size && squareSource.height == size) {
                    squareSource
                } else {
                    squareSource.scale(size, size, filter = true)
                }

                resized.getPixels(pixelBuffer, 0, size, 0, 0, size, size)
                buffer.rewind()

                for (pixel in pixelBuffer) {
                    val r = (pixel shr 16) and 0xFF
                    val g = (pixel shr 8) and 0xFF
                    val b = pixel and 0xFF
                    // MobileFaceNet standard normalization into [-1.0, 1.0]
                    buffer.putFloat((r - IMAGE_MEAN) / IMAGE_STD)
                    buffer.putFloat((g - IMAGE_MEAN) / IMAGE_STD)
                    buffer.putFloat((b - IMAGE_MEAN) / IMAGE_STD)
                }

                val output = Array(1) { FloatArray(dim) }
                buffer.rewind()
                instance.run(buffer, output)
                l2Normalize(output[0])
            } catch (t: Throwable) {
                Log.e(TAG, "Embedding extraction failed: ${t.message}")
                null
            } finally {
                val res = resized
                val sc = squaredCrop
                if (res != null && res !== faceCrop && res !== sc && !res.isRecycled) {
                    res.recycle()
                }
                if (sc != null && sc !== faceCrop && !sc.isRecycled) {
                    sc.recycle()
                }
            }
        }
    }

    private fun loadModelFile(assetName: String): MappedByteBuffer? {
        return try {
            context.assets.openFd(assetName).use { fd ->
                FileInputStream(fd.fileDescriptor).use { fis ->
                    fis.channel.map(
                        FileChannel.MapMode.READ_ONLY,
                        fd.startOffset,
                        fd.declaredLength
                    )
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not memory-map $assetName: ${t.message}")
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
            interpreter?.close()
        } catch (_: Throwable) {
        }
        try {
            gpuDelegate?.close()
        } catch (_: Throwable) {
        }
        interpreter = null
        gpuDelegate = null
        inputBuffer = null
        isReady = false
    }

    companion object {
        const val MODEL_ASSET_NAME = "mobilefacenet.tflite"
        private const val DEFAULT_INPUT_SIZE = 112
        private const val DEFAULT_EMBEDDING_DIM = 192
        private const val IMAGE_MEAN = 127.5f
        private const val IMAGE_STD = 128.0f
        private const val TAG = "FaceRecognizerHelper"

        fun l2Normalize(vector: FloatArray): FloatArray {
            var sumSq = 0.0
            for (v in vector) {
                sumSq += v * v
            }
            val norm = sqrt(sumSq).toFloat()
            if (norm <= 1e-6f) return vector
            return FloatArray(vector.size) { i -> vector[i] / norm }
        }

        /**
         * Averages multiple L2-normalized embedding samples into a more stable centroid
         * vector for higher real-world verification accuracy across lighting/pose shifts.
         */
        fun averageEmbeddings(samples: List<FloatArray>): FloatArray? {
            if (samples.isEmpty()) return null
            val dim = samples.first().size
            if (dim == 0) return null
            val sum = FloatArray(dim)
            var count = 0
            for (sample in samples) {
                if (sample.size == dim) {
                    for (i in 0 until dim) {
                        sum[i] += sample[i]
                    }
                    count++
                }
            }
            if (count == 0) return null
            for (i in 0 until dim) {
                sum[i] /= count.toFloat()
            }
            return l2Normalize(sum)
        }

        fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
            if (a.isEmpty() || b.isEmpty() || a.size != b.size) return 0f
            var dot = 0.0
            var normA = 0.0
            var normB = 0.0
            for (i in a.indices) {
                val va = a[i].toDouble()
                val vb = b[i].toDouble()
                dot += va * vb
                normA += va * va
                normB += vb * vb
            }
            val denom = sqrt(normA) * sqrt(normB)
            if (denom <= 1e-8) return 0f
            return (dot / denom).toFloat().coerceIn(-1f, 1f)
        }

        fun euclideanDistance(a: FloatArray, b: FloatArray): Float {
            if (a.isEmpty() || b.isEmpty() || a.size != b.size) return Float.MAX_VALUE
            var sumSq = 0.0
            for (i in a.indices) {
                val d = (a[i] - b[i]).toDouble()
                sumSq += d * d
            }
            return sqrt(sumSq).toFloat()
        }

        fun findBestMatch(
            embedding: FloatArray,
            enrolledFaces: List<FaceEntity>,
            threshold: Float
        ): FaceMatchResult? {
            if (enrolledFaces.isEmpty() || embedding.isEmpty()) return null
            var bestFace: FaceEntity? = null
            var bestScore = -1f
            var bestDistance = Float.MAX_VALUE

            for (face in enrolledFaces) {
                if (face.embedding.size != embedding.size) continue
                val score = cosineSimilarity(embedding, face.embedding)
                if (score > bestScore) {
                    bestScore = score
                    bestFace = face
                    bestDistance = euclideanDistance(embedding, face.embedding)
                }
            }

            return if (bestFace != null && bestScore >= threshold) {
                FaceMatchResult(face = bestFace, similarity = bestScore, distance = bestDistance)
            } else {
                null
            }
        }
    }
}
