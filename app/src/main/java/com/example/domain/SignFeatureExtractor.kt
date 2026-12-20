package com.example.domain

import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Extracts wrist- and palm-size-normalized descriptors for both 1-hand (73 floats)
 * and 2-hand (150 floats) poses so recognition stays invariant to camera distance.
 */
object SignFeatureExtractor {
    const val SINGLE_HAND_LENGTH = 73
    const val TWO_HAND_LENGTH = 150

    fun extractSingleHand(landmarks: List<HandPoint>, mirrorX: Boolean = false): FloatArray? {
        if (landmarks.size < 21) return null
        val wrist = landmarks[0]
        val middleMcp = landmarks[9]
        val palmScale = dist3(wrist, middleMcp).coerceAtLeast(0.05f)
        val xSign = if (mirrorX) -1f else 1f

        val features = FloatArray(SINGLE_HAND_LENGTH)
        var idx = 0
        for (i in 0 until 21) {
            val pt = landmarks[i]
            features[idx++] = ((pt.x - wrist.x) * xSign) / palmScale
            features[idx++] = (pt.y - wrist.y) / palmScale
            features[idx++] = (pt.z - wrist.z) / palmScale
        }

        val tips = intArrayOf(4, 8, 12, 16, 20)
        for (t in tips) {
            features[idx++] = dist3(landmarks[t], wrist) / palmScale
        }
        for (t in intArrayOf(8, 12, 16, 20)) {
            features[idx++] = dist3(landmarks[4], landmarks[t]) / palmScale
        }
        features[idx] = dist3(landmarks[8], landmarks[12]) / palmScale
        return features
    }

    /**
     * Orders two hands left-to-right by wrist X and encodes both hand shapes plus
     * normalized inter-hand wrist offset and index-tip proximity.
     */
    fun extractTwoHands(hands: List<DetectedHand>, mirrorX: Boolean = false): FloatArray? {
        if (hands.size < 2) return null
        val sorted = hands.take(2).sortedBy { it.landmarks[0].x }
        val first = if (mirrorX) sorted[1].landmarks else sorted[0].landmarks
        val second = if (mirrorX) sorted[0].landmarks else sorted[1].landmarks

        val vecA = extractSingleHand(first, mirrorX = mirrorX) ?: return null
        val vecB = extractSingleHand(second, mirrorX = mirrorX) ?: return null

        val scaleA = dist3(first[0], first[9]).coerceAtLeast(0.05f)
        val scaleB = dist3(second[0], second[9]).coerceAtLeast(0.05f)
        val avgScale = ((scaleA + scaleB) * 0.5f).coerceAtLeast(0.05f)
        val xSign = if (mirrorX) -1f else 1f

        val out = FloatArray(TWO_HAND_LENGTH)
        vecA.copyInto(out, 0)
        vecB.copyInto(out, SINGLE_HAND_LENGTH)

        var idx = SINGLE_HAND_LENGTH * 2
        out[idx++] = ((second[0].x - first[0].x) * xSign) / avgScale
        out[idx++] = (second[0].y - first[0].y) / avgScale
        out[idx++] = (second[0].z - first[0].z) / avgScale
        out[idx] = dist3(first[8], second[8]) / avgScale
        return out
    }

    fun extractForFrame(hands: List<DetectedHand>, mirrorX: Boolean = false): Pair<Int, FloatArray>? {
        return when {
            hands.size >= 2 -> {
                val vec = extractTwoHands(hands, mirrorX) ?: return null
                2 to vec
            }
            hands.size == 1 -> {
                val vec = extractSingleHand(hands[0].landmarks, mirrorX) ?: return null
                1 to vec
            }
            else -> null
        }
    }

    fun distance(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return Float.MAX_VALUE
        var sumSq = 0f
        for (i in a.indices) {
            val weight = when {
                a.size == TWO_HAND_LENGTH && i >= SINGLE_HAND_LENGTH * 2 -> 1.8f
                a.size == TWO_HAND_LENGTH && (i in 63 until 73 || i in 136 until 146) -> 1.5f
                a.size == SINGLE_HAND_LENGTH && i >= 63 -> 1.6f
                else -> 1.0f
            }
            val diff = a[i] - b[i]
            sumSq += diff * diff * weight
        }
        return sqrt(sumSq / a.size)
    }

    fun dist2(a: HandPoint, b: HandPoint): Float = hypot(a.x - b.x, a.y - b.y)

    fun dist3(a: HandPoint, b: HandPoint): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        val dz = a.z - b.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }
}
