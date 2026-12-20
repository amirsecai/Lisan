package com.example.vision

import android.content.Context
import android.speech.tts.TextToSpeech
import com.example.domain.SignWord
import com.example.domain.SpeechLanguage
import java.util.Locale

/**
 * Bilingual speech output via Android TextToSpeech.
 * Speaks Amharic when a device TTS voice supports am-ET and falls back cleanly to English.
 */
class SpeechManager(context: Context) {
    private var tts: TextToSpeech? = null
    private var isReady: Boolean = false
    private var amharicSupported: Boolean = false

    private val amharicLocale = Locale.forLanguageTag("am-ET")
    private val englishLocale = Locale.US

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                val amAvail = tts?.isLanguageAvailable(amharicLocale) ?: TextToSpeech.LANG_NOT_SUPPORTED
                amharicSupported = amAvail >= TextToSpeech.LANG_AVAILABLE
                tts?.language = englishLocale
                tts?.setSpeechRate(0.95f)
            }
        }
    }

    fun speakWord(word: SignWord, mode: SpeechLanguage) {
        if (!isReady) return
        val engine = tts ?: return
        engine.stop()

        val hasAmharicText = word.amharic.isNotBlank()
        when (mode) {
            SpeechLanguage.ENGLISH -> {
                speakSegment(engine, word.english, englishLocale, TextToSpeech.QUEUE_FLUSH, "en_word")
            }
            SpeechLanguage.AMHARIC -> {
                if (hasAmharicText && amharicSupported) {
                    speakSegment(engine, word.amharic, amharicLocale, TextToSpeech.QUEUE_FLUSH, "am_word")
                } else {
                    speakSegment(engine, word.english, englishLocale, TextToSpeech.QUEUE_FLUSH, "en_fallback")
                }
            }
            SpeechLanguage.BILINGUAL -> {
                speakSegment(engine, word.english, englishLocale, TextToSpeech.QUEUE_FLUSH, "en_bi")
                if (hasAmharicText && amharicSupported) {
                    engine.playSilentUtterance(180L, TextToSpeech.QUEUE_ADD, "bi_pause")
                    speakSegment(engine, word.amharic, amharicLocale, TextToSpeech.QUEUE_ADD, "am_bi")
                }
            }
        }
    }

    fun speakSentence(words: List<SignWord>, mode: SpeechLanguage) {
        if (!isReady || words.isEmpty()) return
        val engine = tts ?: return
        engine.stop()

        val englishSentence = words.joinToString(" ") { it.english }
        val amharicSentence = words.mapNotNull { it.amharic.takeIf(String::isNotBlank) }.joinToString(" ")

        when (mode) {
            SpeechLanguage.ENGLISH -> {
                speakSegment(engine, englishSentence, englishLocale, TextToSpeech.QUEUE_FLUSH, "en_sent")
            }
            SpeechLanguage.AMHARIC -> {
                if (amharicSentence.isNotBlank() && amharicSupported) {
                    speakSegment(engine, amharicSentence, amharicLocale, TextToSpeech.QUEUE_FLUSH, "am_sent")
                } else {
                    speakSegment(engine, englishSentence, englishLocale, TextToSpeech.QUEUE_FLUSH, "en_sent_fb")
                }
            }
            SpeechLanguage.BILINGUAL -> {
                speakSegment(engine, englishSentence, englishLocale, TextToSpeech.QUEUE_FLUSH, "en_sent_bi")
                if (amharicSentence.isNotBlank() && amharicSupported) {
                    engine.playSilentUtterance(240L, TextToSpeech.QUEUE_ADD, "sent_pause")
                    speakSegment(engine, amharicSentence, amharicLocale, TextToSpeech.QUEUE_ADD, "am_sent_bi")
                }
            }
        }
    }

    private fun speakSegment(
        engine: TextToSpeech,
        text: String,
        locale: Locale,
        queueMode: Int,
        utteranceId: String
    ) {
        if (text.isBlank()) return
        engine.language = locale
        engine.speak(text, queueMode, null, utteranceId)
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        isReady = false
    }
}
