package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.SignTransferCodec
import com.example.domain.BuiltInVocabulary
import com.example.domain.CustomSignModel
import com.example.domain.DetectedHand
import com.example.domain.DetectionCandidate
import com.example.domain.HandPoint
import com.example.domain.SignFeatureExtractor
import com.example.domain.StabilityHoldTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Lisan`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Lisan", context.getString(R.string.app_name))
    }

    @Test
    fun `stability tracker requires steady 600ms hold and prevents immediate duplicates`() {
        val tracker = StabilityHoldTracker(holdDurationMs = 600L, dropoutGraceMs = 200L, repeatCooldownMs = 1600L)
        val hello = DetectionCandidate(BuiltInVocabulary.signs.first(), 0.92f)

        val u0 = tracker.update(hello, 0L)
        assertNull(u0.newlyConfirmed)
        assertEquals(0f, u0.progress, 0.01f)

        val uMid = tracker.update(hello, 300L)
        assertNull(uMid.newlyConfirmed)
        assertEquals(0.5f, uMid.progress, 0.05f)

        val uDone = tracker.update(hello, 620L)
        assertNotNull(uDone.newlyConfirmed)
        assertEquals("Hello", uDone.newlyConfirmed?.english)

        val uRepeat = tracker.update(hello, 900L)
        assertNull(uRepeat.newlyConfirmed)
    }

    @Test
    fun `feature extractor normalizes both 1-hand and 2-hand frames`() {
        val handA = DetectedHand(
            landmarks = List(21) { i -> HandPoint(0.2f + i * 0.01f, 0.7f - i * 0.02f, 0f) },
            handedness = "Left"
        )
        val handB = DetectedHand(
            landmarks = List(21) { i -> HandPoint(0.7f + i * 0.01f, 0.7f - i * 0.02f, 0f) },
            handedness = "Right"
        )

        val oneVec = SignFeatureExtractor.extractSingleHand(handA.landmarks)
        val twoVec = SignFeatureExtractor.extractTwoHands(listOf(handA, handB))
        assertNotNull(oneVec)
        assertNotNull(twoVec)
        assertEquals(SignFeatureExtractor.SINGLE_HAND_LENGTH, oneVec!!.size)
        assertEquals(SignFeatureExtractor.TWO_HAND_LENGTH, twoVec!!.size)
    }

    @Test
    fun `custom sign transfer json roundtrips 1-hand and 2-hand signs cleanly`() {
        val oneHandSample = FloatArray(SignFeatureExtractor.SINGLE_HAND_LENGTH) { i -> i * 0.01f }
        val twoHandSample = FloatArray(SignFeatureExtractor.TWO_HAND_LENGTH) { i -> i * 0.005f }

        val signs = listOf(
            CustomSignModel(
                id = "custom_1",
                english = "Home",
                amharic = "ቤት",
                handCount = 1,
                samples = listOf(oneHandSample),
                createdAt = 1700000000000L
            ),
            CustomSignModel(
                id = "custom_2",
                english = "Family",
                amharic = "ቤተሰብ",
                handCount = 2,
                samples = listOf(twoHandSample),
                createdAt = 1700000001000L
            )
        )

        val json = SignTransferCodec.encodeExportPayload(signs)
        val parsed = SignTransferCodec.decodeImportPayload(json)
        assertTrue(parsed.isSuccess)
        val restored = parsed.getOrThrow()
        assertEquals(2, restored.size)
        assertEquals(1, restored[0].handCount)
        assertEquals(2, restored[1].handCount)
        assertEquals("Family", restored[1].english)
        assertEquals("ቤተሰብ", restored[1].amharic)
        assertEquals(SignFeatureExtractor.TWO_HAND_LENGTH, restored[1].samples[0].size)
    }

    @Test
    fun `camera control labels are concise single strings`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Start Camera", context.getString(R.string.action_start_camera))
        assertEquals("Switch Camera", context.getString(R.string.action_switch_camera))
        assertEquals("Mirror", context.getString(R.string.action_mirror))
    }
}
