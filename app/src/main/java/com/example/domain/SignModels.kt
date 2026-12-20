package com.example.domain

data class HandPoint(
    val x: Float,
    val y: Float,
    val z: Float
)

data class DetectedHand(
    val landmarks: List<HandPoint>,
    val handedness: String
)

data class HandFrame(
    val hands: List<DetectedHand>,
    val sourceWidth: Int,
    val sourceHeight: Int
)

data class SignWord(
    val id: String,
    val english: String,
    val amharic: String,
    val cue: String,
    val handCount: Int = 1,
    val isCustom: Boolean = false
)

data class CustomSignModel(
    val id: String,
    val english: String,
    val amharic: String,
    val handCount: Int,
    val samples: List<FloatArray>,
    val createdAt: Long
) {
    fun toSignWord(): SignWord = SignWord(
        id = id,
        english = english,
        amharic = amharic,
        cue = "$handCount-hand custom (${samples.size} samples)",
        handCount = handCount,
        isCustom = true
    )
}

data class DetectionCandidate(
    val sign: SignWord,
    val confidence: Float
)

data class CameraOption(
    val cameraId: String,
    val label: String,
    val lensFacing: Int
)

enum class SpeechLanguage(val shortLabel: String) {
    ENGLISH("EN"),
    AMHARIC("AM"),
    BILINGUAL("EN+AM")
}

object BuiltInVocabulary {
    val signs: List<SignWord> = listOf(
        SignWord(
            id = "builtin_hello",
            english = "Hello",
            amharic = "ሰላም",
            cue = "Open palm upright, 5 fingers spread"
        ),
        SignWord(
            id = "builtin_yes",
            english = "Yes",
            amharic = "አዎ",
            cue = "Thumb up, 4 fingers curled"
        ),
        SignWord(
            id = "builtin_no",
            english = "No",
            amharic = "አይ",
            cue = "Thumb down, 4 fingers curled"
        ),
        SignWord(
            id = "builtin_help",
            english = "Help",
            amharic = "እርዳታ",
            cue = "Closed fist upright, thumb tucked"
        ),
        SignWord(
            id = "builtin_water",
            english = "Water",
            amharic = "ውሃ",
            cue = "Index, middle, ring up (W shape)"
        ),
        SignWord(
            id = "builtin_food",
            english = "Food",
            amharic = "ምግብ",
            cue = "Thumb, index, middle tips pinched"
        ),
        SignWord(
            id = "builtin_pain",
            english = "Pain",
            amharic = "ህመም",
            cue = "Index finger pointing up"
        ),
        SignWord(
            id = "builtin_thank_you",
            english = "Thank You",
            amharic = "አመሰግናለሁ",
            cue = "Flat hand held sideways"
        ),
        SignWord(
            id = "builtin_stop",
            english = "Stop",
            amharic = "ቁም",
            cue = "Open palm upright, 4 fingers together"
        ),
        SignWord(
            id = "builtin_please",
            english = "Please",
            amharic = "እባክህ",
            cue = "Index and middle up (V shape)"
        )
    )

    val byId: Map<String, SignWord> = signs.associateBy { it.id }
}

object HandSkeletonConnections {
    val pairs: List<Pair<Int, Int>> = listOf(
        0 to 1, 1 to 2, 2 to 3, 3 to 4,
        0 to 5, 5 to 6, 6 to 7, 7 to 8,
        5 to 9, 9 to 10, 10 to 11, 11 to 12,
        9 to 13, 13 to 14, 14 to 15, 15 to 16,
        13 to 17, 17 to 18, 18 to 19, 19 to 20,
        0 to 17
    )
}
