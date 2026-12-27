package com.moqaren.translator

import android.content.Context
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class SpellSuggestion(val word: String, val suggestions: List<String>)

object SpellChecker {
    suspend fun check(ctx: Context, text: String): List<SpellSuggestion> = withContext(Dispatchers.Main) {
        if (text.isBlank()) return@withContext emptyList()
        val tsm = ctx.getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as TextServicesManager
        val isAr = text.count { it in '\u0600'..'\u06FF' } > text.length / 4
        val locale = if (isAr) Locale("ar") else Locale.US
        val words = text.split(Regex("[\\s،,.!?؟:؛\"()\\[\\]]+")).filter { it.length > 2 }
        val out = mutableListOf<SpellSuggestion>()
        for (w in words) {
            val sug = suspendCancellableCoroutine<List<String>> { cont ->
                val listener = object : SpellCheckerSession.SpellCheckerSessionListener {
                    override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
                        val info = results?.firstOrNull()
                        val list = if (info != null && info.suggestionsCount > 0)
                            (0 until info.suggestionsCount).map { info.getSuggestionAt(it) } else emptyList()
                        cont.resume(list)
                    }
                    override fun onGetSentenceSuggestions(results: Array<out android.view.textservice.SentenceSuggestionsInfo>?) {
                        cont.resume(emptyList())
                    }
                }
                val session: SpellCheckerSession = tsm.newSpellCheckerSession(null, locale, listener, true)
                session.getSuggestions(arrayOf(TextInfo(w)), 3, 1)
            }
            if (sug.isNotEmpty()) out.add(SpellSuggestion(w, sug))
        }
        out
    }
}
