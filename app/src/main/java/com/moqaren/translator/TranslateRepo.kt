package com.moqaren.translator

import android.content.Context
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class TranslationResult(val text: String, val detected: String)

class TranslateRepo(@Suppress("UNUSED_PARAMETER") private val ctx: Context) {
    private val map = mutableMapOf<String, Translator>()

    private fun translator(from: String, to: String): Translator {
        val key = "$from>$to"
        return map.getOrPut(key) {
            Translation.getClient(TranslatorOptions.Builder()
                .setSourceLanguage(from)
                .setTargetLanguage(to)
                .build())
        }
    }

    suspend fun translate(text: String, source: String, target: String): TranslationResult {
        val src = if (source == "auto") detect(text) else source
        val tr = translator(lang(src), lang(target))
        tr.downloadModelIfNeeded(DownloadConditions.Builder().build())
        val out = suspendCancellableCoroutine<String> { cont ->
            tr.translate(text)
                .addOnSuccessListener { cont.resume(it) }
                .addOnFailureListener { cont.resumeWithException(it) }
        }
        return TranslationResult(out, src)
    }

    private fun detect(text: String): String {
        val arabic = text.count { it in '\u0600'..'\u06FF' }
        return if (arabic > text.length / 4) "ar" else "en"
    }

    private fun lang(code: String): String = when (code) {
        "ar" -> TranslateLanguage.ARABIC
        "en" -> TranslateLanguage.ENGLISH
        "fr" -> TranslateLanguage.FRENCH
        "es" -> TranslateLanguage.SPANISH
        "de" -> TranslateLanguage.GERMAN
        "tr" -> TranslateLanguage.TURKISH
        "ur" -> TranslateLanguage.URDU
        "id" -> TranslateLanguage.INDONESIAN
        "ru" -> TranslateLanguage.RUSSIAN
        "zh" -> TranslateLanguage.CHINESE
        else -> TranslateLanguage.ENGLISH
    }
}
