package com.example.data.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidTtsSpeaker @Inject constructor(
    @ApplicationContext private val context: Context
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var initialized = false
    private var pendingLocale: Locale = Locale.US

    init {
        tts = TextToSpeech(context, this)
    }

    override fun onInit(status: Int) {
        initialized = status == TextToSpeech.SUCCESS
        if (initialized) {
            applyLocale(pendingLocale)
        }
    }

    fun setLanguage(languageCode: String) {
        val locale = when (languageCode.lowercase()) {
            "ur" -> Locale.forLanguageTag("ur-PK")
            "ar" -> Locale.forLanguageTag("ar-SA")
            "hi" -> Locale.forLanguageTag("hi-IN")
            "es" -> Locale.forLanguageTag("es-ES")
            else -> Locale.US
        }
        pendingLocale = locale
        if (initialized) {
            applyLocale(locale)
        }
    }

    fun speak(text: String, languageCode: String) {
        if (text.isBlank()) return
        setLanguage(languageCode)
        if (initialized) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "va_${System.currentTimeMillis()}")
        }
    }

    fun stop() {
        tts?.stop()
    }

    private fun applyLocale(locale: Locale) {
        val result = tts?.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale.US)
        }
    }
}
