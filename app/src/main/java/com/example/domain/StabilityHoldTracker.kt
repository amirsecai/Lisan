package com.example.domain

data class HoldUpdate(
    val activeCandidate: DetectionCandidate?,
    val progress: Float,
    val newlyConfirmed: SignWord?
)

/**
 * Requires holding a sign steady for 0.6s before confirming it,
 * smoothing brief frame dropouts and blocking repeat triggers while held.
 */
class StabilityHoldTracker(
    private val holdDurationMs: Long = 600L,
    private val dropoutGraceMs: Long = 200L,
    private val repeatCooldownMs: Long = 1600L
) {
    private var trackingSignId: String? = null
    private var lastCandidate: DetectionCandidate? = null
    private var holdStartMs: Long = 0L
    private var lastSeenMs: Long = 0L

    private var lockedSignId: String? = null
    private var lockedAtMs: Long = 0L
    private var absentSinceMs: Long = 0L

    fun update(candidate: DetectionCandidate?, nowMs: Long): HoldUpdate {
        if (candidate == null) {
            if (absentSinceMs == 0L) absentSinceMs = nowMs
            if (lockedSignId != null && nowMs - absentSinceMs >= 380L) {
                lockedSignId = null
            }
            if (trackingSignId != null && nowMs - lastSeenMs <= dropoutGraceMs) {
                val progress = ((nowMs - holdStartMs).toFloat() / holdDurationMs).coerceIn(0f, 1f)
                return HoldUpdate(lastCandidate, progress, null)
            }
            trackingSignId = null
            lastCandidate = null
            return HoldUpdate(null, 0f, null)
        }

        absentSinceMs = 0L
        val signId = candidate.sign.id

        if (lockedSignId == signId) {
            if (nowMs - lockedAtMs < repeatCooldownMs) {
                return HoldUpdate(candidate, 1f, null)
            } else {
                lockedSignId = null
            }
        } else if (lockedSignId != null) {
            lockedSignId = null
        }

        if (trackingSignId != signId) {
            trackingSignId = signId
            lastCandidate = candidate
            holdStartMs = nowMs
            lastSeenMs = nowMs
            return HoldUpdate(candidate, 0f, null)
        }

        lastCandidate = candidate
        lastSeenMs = nowMs
        val elapsed = nowMs - holdStartMs
        val progress = (elapsed.toFloat() / holdDurationMs).coerceIn(0f, 1f)

        return if (elapsed >= holdDurationMs) {
            lockedSignId = signId
            lockedAtMs = nowMs
            trackingSignId = null
            HoldUpdate(candidate, 1f, candidate.sign)
        } else {
            HoldUpdate(candidate, progress, null)
        }
    }

    fun reset() {
        trackingSignId = null
        lastCandidate = null
        holdStartMs = 0L
        lastSeenMs = 0L
        lockedSignId = null
        lockedAtMs = 0L
        absentSinceMs = 0L
    }
}
