package com.example.domain

import kotlin.math.abs

/**
 * Classifies 1-hand and 2-hand MediaPipe landmark frames against user-trained
 * custom signs first, then falls back to geometric rules for the 10 starter signs.
 */
object SignClassifier {
    private const val SINGLE_HAND_CUSTOM_THRESHOLD = 0.42f
    private const val TWO_HAND_CUSTOM_THRESHOLD = 0.48f

    fun classify(
        hands: List<DetectedHand>,
        customSigns: List<CustomSignModel>
    ): DetectionCandidate? {
        if (hands.isEmpty()) return null

        // 1. Check 2-hand custom signs when both hands are visible
        if (hands.size >= 2) {
            val twoHandCustom = customSigns.filter { it.handCount == 2 }
            if (twoHandCustom.isNotEmpty()) {
                val match = matchTwoHandCustomSign(hands, twoHandCustom)
                if (match != null) return match
            }

            // 2. Check 2-hand built-in signs (Help, Stop, Pain)
            val builtInTwo = classifyBuiltInTwoHand(hands[0].landmarks, hands[1].landmarks)
            if (builtInTwo != null) return builtInTwo
        }

        // 3. Check 1-hand custom signs against visible hands
        val oneHandCustom = customSigns.filter { it.handCount == 1 }
        if (oneHandCustom.isNotEmpty()) {
            var bestCustom: DetectionCandidate? = null
            for (hand in hands) {
                val match = matchSingleHandCustomSign(hand.landmarks, oneHandCustom)
                if (match != null && (bestCustom == null || match.confidence > bestCustom.confidence)) {
                    bestCustom = match
                }
            }
            if (bestCustom != null) return bestCustom
        }

        // 4. Fall back to 1-hand built-in geometric signs (pick highest-confidence visible hand)
        var bestBuiltIn: DetectionCandidate? = null
        for (hand in hands) {
            val match = classifyBuiltInSingleHand(hand.landmarks)
            if (match != null && (bestBuiltIn == null || match.confidence > bestBuiltIn.confidence)) {
                bestBuiltIn = match
            }
        }
        return bestBuiltIn
    }

    private fun matchTwoHandCustomSign(
        hands: List<DetectedHand>,
        customSigns: List<CustomSignModel>
    ): DetectionCandidate? {
        val normalVec = SignFeatureExtractor.extractTwoHands(hands, mirrorX = false) ?: return null
        val mirroredVec = SignFeatureExtractor.extractTwoHands(hands, mirrorX = true) ?: return null

        return nearestCustomMatch(
            normalVec = normalVec,
            mirroredVec = mirroredVec,
            customSigns = customSigns,
            threshold = TWO_HAND_CUSTOM_THRESHOLD
        )
    }

    private fun matchSingleHandCustomSign(
        landmarks: List<HandPoint>,
        customSigns: List<CustomSignModel>
    ): DetectionCandidate? {
        val normalVec = SignFeatureExtractor.extractSingleHand(landmarks, mirrorX = false) ?: return null
        val mirroredVec = SignFeatureExtractor.extractSingleHand(landmarks, mirrorX = true) ?: return null

        return nearestCustomMatch(
            normalVec = normalVec,
            mirroredVec = mirroredVec,
            customSigns = customSigns,
            threshold = SINGLE_HAND_CUSTOM_THRESHOLD
        )
    }

    private fun nearestCustomMatch(
        normalVec: FloatArray,
        mirroredVec: FloatArray,
        customSigns: List<CustomSignModel>,
        threshold: Float
    ): DetectionCandidate? {
        var bestSign: CustomSignModel? = null
        var bestDist = Float.MAX_VALUE

        for (sign in customSigns) {
            if (sign.samples.isEmpty()) continue
            val dists = sign.samples.mapNotNull { sample ->
                if (sample.size != normalVec.size) return@mapNotNull null
                minOf(
                    SignFeatureExtractor.distance(normalVec, sample),
                    SignFeatureExtractor.distance(mirroredVec, sample)
                )
            }.sorted()
            if (dists.isEmpty()) continue

            val k = minOf(5, dists.size)
            val avgTop = dists.take(k).sum() / k
            if (avgTop < bestDist) {
                bestDist = avgTop
                bestSign = sign
            }
        }

        if (bestSign != null && bestDist <= threshold) {
            val confidence = (1f - (bestDist / threshold) * 0.4f).coerceIn(0.60f, 0.99f)
            return DetectionCandidate(bestSign.toSignWord(), confidence)
        }
        return null
    }

    private fun classifyBuiltInTwoHand(
        lmA: List<HandPoint>,
        lmB: List<HandPoint>
    ): DetectionCandidate? {
        if (lmA.size < 21 || lmB.size < 21) return null

        val palmA = SignFeatureExtractor.dist2(lmA[0], lmA[9]).coerceAtLeast(0.05f)
        val palmB = SignFeatureExtractor.dist2(lmB[0], lmB[9]).coerceAtLeast(0.05f)
        val avgPalm = (palmA + palmB) * 0.5f

        val palmCenterDist = SignFeatureExtractor.dist2(lmA[9], lmB[9]) / avgPalm
        val tipsDist = SignFeatureExtractor.dist2(lmA[8], lmB[8]) / avgPalm

        val aFist = isClosedFist(lmA)
        val bFist = isClosedFist(lmB)
        val aFlat = isFlatHand(lmA)
        val bFlat = isFlatHand(lmB)
        val aPoint = isIndexOnly(lmA)
        val bPoint = isIndexOnly(lmB)

        // Two-hand HELP: one closed fist resting on or near an open flat palm
        if (((aFist && bFlat) || (bFist && aFlat)) && palmCenterDist < 1.85f) {
            return candidate("builtin_help", 0.94f)
        }

        // Two-hand PAIN: both index fingers pointing toward each other near center
        if (aPoint && bPoint && tipsDist < 1.35f) {
            return candidate("builtin_pain", 0.93f)
        }

        // Two-hand STOP: two flat palms meeting at an angle (chop onto palm)
        if (aFlat && bFlat && palmCenterDist < 1.55f) {
            val aSideways = abs(lmA[9].x - lmA[0].x) > abs(lmA[9].y - lmA[0].y)
            val bSideways = abs(lmB[9].x - lmB[0].x) > abs(lmB[9].y - lmB[0].y)
            if (aSideways != bSideways) {
                return candidate("builtin_stop", 0.93f)
            }
        }

        return null
    }

    private fun classifyBuiltInSingleHand(lm: List<HandPoint>): DetectionCandidate? {
        if (lm.size < 21) return null
        val wrist = lm[0]
        val thumbCmc = lm[1]
        val thumbMcp = lm[2]
        val thumbIp = lm[3]
        val thumbTip = lm[4]

        val indexMcp = lm[5]
        val indexPip = lm[6]
        val indexTip = lm[8]

        val middleMcp = lm[9]
        val middlePip = lm[10]
        val middleTip = lm[12]

        val ringMcp = lm[13]
        val ringPip = lm[14]
        val ringTip = lm[16]

        val pinkyMcp = lm[17]
        val pinkyPip = lm[18]
        val pinkyTip = lm[20]

        val palmSize = SignFeatureExtractor.dist2(wrist, middleMcp).coerceAtLeast(0.05f)

        val indexExt = isFingerExtended(wrist, indexMcp, indexPip, indexTip)
        val middleExt = isFingerExtended(wrist, middleMcp, middlePip, middleTip)
        val ringExt = isFingerExtended(wrist, ringMcp, ringPip, ringTip)
        val pinkyExt = isFingerExtended(wrist, pinkyMcp, pinkyPip, pinkyTip)

        val indexCurled = isFingerCurled(wrist, indexPip, indexTip)
        val middleCurled = isFingerCurled(wrist, middlePip, middleTip)
        val ringCurled = isFingerCurled(wrist, ringPip, ringTip)
        val pinkyCurled = isFingerCurled(wrist, pinkyPip, pinkyTip)

        val thumbOutFromPalm = SignFeatureExtractor.dist2(thumbTip, indexMcp) > palmSize * 0.58f &&
            SignFeatureExtractor.dist2(thumbTip, pinkyMcp) > SignFeatureExtractor.dist2(thumbIp, pinkyMcp) * 0.95f

        val handDx = middleMcp.x - wrist.x
        val handDy = middleMcp.y - wrist.y
        val isHandSideways = abs(handDx) > abs(handDy) * 1.15f
        val isHandUpright = handDy < -palmSize * 0.45f

        // FOOD: Thumb, index, and middle fingertips pinched together
        val thumbToIndex = SignFeatureExtractor.dist2(thumbTip, indexTip) / palmSize
        val thumbToMiddle = SignFeatureExtractor.dist2(thumbTip, middleTip) / palmSize
        val indexNotDeepInPalm = SignFeatureExtractor.dist2(indexTip, wrist) > palmSize * 1.05f
        if (thumbToIndex < 0.36f && thumbToMiddle < 0.48f && indexNotDeepInPalm && !ringExt && !pinkyExt) {
            return candidate("builtin_food", 0.90f)
        }

        // Four fingers extended -> Hello, Stop, or Thank You
        if (indexExt && middleExt && ringExt && pinkyExt) {
            if (isHandSideways) {
                return candidate("builtin_thank_you", 0.91f)
            }
            if (isHandUpright) {
                val avgAdjacentSpread = (
                    SignFeatureExtractor.dist2(indexTip, middleTip) +
                        SignFeatureExtractor.dist2(middleTip, ringTip) +
                        SignFeatureExtractor.dist2(ringTip, pinkyTip)
                    ) / (3f * palmSize)

                val thumbTucked = SignFeatureExtractor.dist2(thumbTip, indexMcp) < palmSize * 0.62f ||
                    SignFeatureExtractor.dist2(thumbTip, ringMcp) < palmSize * 0.95f

                return if (avgAdjacentSpread < 0.34f && thumbTucked) {
                    candidate("builtin_stop", 0.90f)
                } else if (avgAdjacentSpread >= 0.30f && thumbOutFromPalm) {
                    candidate("builtin_hello", 0.93f)
                } else if (avgAdjacentSpread < 0.30f) {
                    candidate("builtin_stop", 0.86f)
                } else {
                    candidate("builtin_hello", 0.85f)
                }
            }
        }

        // WATER: W handshape (index, middle, ring up)
        if (indexExt && middleExt && ringExt && !pinkyExt) {
            return candidate("builtin_water", 0.92f)
        }

        // PLEASE: V handshape (index and middle up)
        if (indexExt && middleExt && !ringExt && !pinkyExt) {
            return candidate("builtin_please", 0.92f)
        }

        // PAIN: Only index finger extended
        if (indexExt && !middleExt && !ringExt && !pinkyExt) {
            return candidate("builtin_pain", 0.92f)
        }

        // All four fingers curled -> Yes, No, or Help
        if (indexCurled && middleCurled && ringCurled && pinkyCurled) {
            val thumbDy = thumbTip.y - thumbMcp.y
            val thumbLen = SignFeatureExtractor.dist2(thumbTip, thumbCmc)
            val thumbClearlyExtended = thumbLen > palmSize * 0.65f &&
                SignFeatureExtractor.dist2(thumbTip, indexPip) > palmSize * 0.45f

            if (thumbClearlyExtended && thumbDy < -palmSize * 0.35f && thumbTip.y < indexMcp.y) {
                return candidate("builtin_yes", 0.94f)
            }
            if (thumbClearlyExtended && thumbDy > palmSize * 0.35f && thumbTip.y > pinkyMcp.y) {
                return candidate("builtin_no", 0.94f)
            }
            if (!thumbClearlyExtended || abs(thumbDy) < palmSize * 0.32f) {
                return candidate("builtin_help", 0.89f)
            }
        }

        return null
    }

    private fun isClosedFist(lm: List<HandPoint>): Boolean {
        val wrist = lm[0]
        return isFingerCurled(wrist, lm[6], lm[8]) &&
            isFingerCurled(wrist, lm[10], lm[12]) &&
            isFingerCurled(wrist, lm[14], lm[16]) &&
            isFingerCurled(wrist, lm[18], lm[20])
    }

    private fun isFlatHand(lm: List<HandPoint>): Boolean {
        val wrist = lm[0]
        return isFingerExtended(wrist, lm[5], lm[6], lm[8]) &&
            isFingerExtended(wrist, lm[9], lm[10], lm[12]) &&
            isFingerExtended(wrist, lm[13], lm[14], lm[16]) &&
            isFingerExtended(wrist, lm[17], lm[18], lm[20])
    }

    private fun isIndexOnly(lm: List<HandPoint>): Boolean {
        val wrist = lm[0]
        return isFingerExtended(wrist, lm[5], lm[6], lm[8]) &&
            !isFingerExtended(wrist, lm[9], lm[10], lm[12]) &&
            !isFingerExtended(wrist, lm[13], lm[14], lm[16]) &&
            !isFingerExtended(wrist, lm[17], lm[18], lm[20])
    }

    private fun isFingerExtended(
        wrist: HandPoint,
        mcp: HandPoint,
        pip: HandPoint,
        tip: HandPoint
    ): Boolean {
        val tipDist = SignFeatureExtractor.dist2(wrist, tip)
        val pipDist = SignFeatureExtractor.dist2(wrist, pip)
        val mcpDist = SignFeatureExtractor.dist2(wrist, mcp)
        return tipDist > pipDist * 1.12f && tipDist > mcpDist * 1.35f
    }

    private fun isFingerCurled(
        wrist: HandPoint,
        pip: HandPoint,
        tip: HandPoint
    ): Boolean {
        val tipDist = SignFeatureExtractor.dist2(wrist, tip)
        val pipDist = SignFeatureExtractor.dist2(wrist, pip)
        return tipDist < pipDist * 1.06f
    }

    private fun candidate(id: String, confidence: Float): DetectionCandidate? {
        val sign = BuiltInVocabulary.byId[id] ?: return null
        return DetectionCandidate(sign, confidence)
    }
}
