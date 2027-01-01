package com.moqaren.translator

import android.content.Context
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

data class SpellSuggestion(val word: String, val suggestions: List<String>)

object SpellChecker {
    private fun fromInfo(info: SuggestionsInfo?): List<String> {
        if (info == null || info.suggestionsCount <= 0) return emptyList()
        return (0 until info.suggestionsCount).map { info.getSuggestionAt(it) }
    }

    private fun fromSentence(res: Array<out SentenceSuggestionsInfo>?): List<String> {
        val out = mutableListOf<String>()
        res?.forEach { s ->
            var i = 0
            while (i < 64) {
                val info = try { s.getSuggestionsInfoAt(i) } catch (e: Exception) { null }
                if (info == null) break
                out.addAll(fromInfo(info))
                i++
            }
        }
        return out.distinct()
    }

    private suspend fun checkWord(ctx: Context, word: String, locale: Locale): List<String> =
        suspendCancellableCoroutine<List<String>> { cont ->
            val tsm = ctx.getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as TextServicesManager
            val done = AtomicBoolean(false)
            val listener = object : SpellCheckerSession.SpellCheckerSessionListener {
                override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
                    if (done.compareAndSet(false, true)) cont.resume(fromInfo(results?.firstOrNull()))
                }
                override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {
                    if (done.compareAndSet(false, true)) cont.resume(fromSentence(results))
                }
            }
            val session = tsm.newSpellCheckerSession(null, locale, listener, true)
            if (session == null) {
                if (done.compareAndSet(false, true)) cont.resume(emptyList())
            } else {
                try {
                    session.getSentenceSuggestions(arrayOf(TextInfo(word)), 3)
                } catch (e: Exception) {
                    try {
                        session.getSuggestions(arrayOf(TextInfo(word)), 3, true)
                    } catch (e2: Exception) {
                        if (done.compareAndSet(false, true)) cont.resume(emptyList())
                    }
                }
            }
        }

    suspend fun check(ctx: Context, text: String): List<SpellSuggestion> = withContext(Dispatchers.Main) {
        if (text.isBlank()) return@withContext emptyList()
        val isAr = text.count { it in '\u0600'..'\u06FF' } > text.length / 4
        val primary = if (isAr) Locale("ar") else Locale.US
        val fallback = Locale.getDefault()
        val words = text.split(Regex("[\\s،,.!?؟:؛\"()\\[\\]]+")).filter { it.length > 2 }
        val out = mutableListOf<SpellSuggestion>()
        for (w in words) {
            var sug = checkWord(ctx, w, primary)
            if (sug.isEmpty() && fallback != primary) sug = checkWord(ctx, w, fallback)
            if (sug.isNotEmpty()) out.add(SpellSuggestion(w, sug))
        }
        out
    }
}
