package com.example.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy
import com.example.domain.DetectedHand
import com.example.domain.HandFrame
import com.example.domain.HandPoint
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface TrackerInitResult {
    data object Ready : TrackerInitResult
    data class Error(val message: String) : TrackerInitResult
}

/**
 * Runs 100% offline on-device MediaPipe HandLandmarker supporting up to 2 hands
 * from the locally bundled assets/hand_landmarker.task model.
 */
class HandTrackerEngine(private val context: Context) {
    private var handLandmarker: HandLandmarker? = null
    private val lock = Any()

    companion object {
        private const val ASSET_MODEL_NAME = "hand_landmarker.task"
    }

    suspend fun ensureInitialized(): TrackerInitResult = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (handLandmarker != null) return@withContext TrackerInitResult.Ready
        }
        try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(ASSET_MODEL_NAME)
                .build()

            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setNumHands(2)
                .setMinHandDetectionConfidence(0.55f)
                .setMinHandPresenceConfidence(0.55f)
                .setMinTrackingConfidence(0.55f)
                .build()

            val created = HandLandmarker.createFromOptions(context, options)
            synchronized(lock) {
                handLandmarker?.close()
                handLandmarker = created
            }
            TrackerInitResult.Ready
        } catch (e: Exception) {
            TrackerInitResult.Error(e.message ?: "Offline hand model could not be loaded")
        }
    }

    fun analyzeFrame(imageProxy: ImageProxy): HandFrame? {
        val landmarker = synchronized(lock) { handLandmarker } ?: return null
        val bitmap = imageProxyToUprightBitmap(imageProxy) ?: return null
        return try {
            val mpImage = BitmapImageBuilder(bitmap).build()
            val result = landmarker.detect(mpImage)
            val allHands = result.landmarks()
            if (allHands.isEmpty()) {
                null
            } else {
                val handednesses = result.handednesses()
                val detected = allHands.mapIndexed { idx, handLandmarks ->
                    val label = handednesses.getOrNull(idx)?.firstOrNull()?.categoryName() ?: "Hand"
                    DetectedHand(
                        landmarks = handLandmarks.map { HandPoint(it.x(), it.y(), it.z()) },
                        handedness = label
                    )
                }
                HandFrame(
                    hands = detected,
                    sourceWidth = bitmap.width,
                    sourceHeight = bitmap.height
                )
            }
        } catch (_: Exception) {
            null
        } finally {
            bitmap.recycle()
        }
    }

    fun close() {
        synchronized(lock) {
            handLandmarker?.close()
            handLandmarker = null
        }
    }

    private fun imageProxyToUprightBitmap(imageProxy: ImageProxy): Bitmap? {
        val raw = try {
            imageProxy.toBitmap()
        } catch (_: Exception) {
            return null
        }
        val rotation = imageProxy.imageInfo.rotationDegrees
        if (rotation == 0) return raw

        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, false)
        if (rotated !== raw) raw.recycle()
        return rotated
    }
}
