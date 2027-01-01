package com.moqaren.translator

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ModelSpec(
    val id: String,
    val label: String,
    val url: String,
    val sizeText: String,
    val needsToken: Boolean = false
)

val MODELS = listOf(
    ModelSpec(
        id = "qwen05",
        label = "Qwen2.5 0.5B",
        url = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
        sizeText = "~٧٠٠ ميجا"
    ),
    ModelSpec(
        id = "smol135",
        label = "SmolLM 135M",
        url = "https://huggingface.co/litert-community/SmolLM-135M-Instruct/resolve/main/SmolLM-135M-Instruct_multi-prefill-seq_q8_ekv1280.task",
        sizeText = "~١٥٠ ميجا"
    )
)

class LocalModel(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("mutarjimi_model", Context.MODE_PRIVATE)
    private var engine: LlmInference? = null
    private var loadedId: String? = null

    fun file(id: String) = File(ctx.filesDir, "model_$id.task")

    fun isReady(id: String): Boolean = file(id).exists() && file(id).length() > 20_000_000L

    fun selectedId(): String = prefs.getString("selected", "qwen05") ?: "qwen05"

    fun select(id: String) {
        if (id != loadedId) { engine?.close(); engine = null }
        prefs.edit().putString("selected", id).apply()
    }

    fun token(): String = prefs.getString("hf_token", "") ?: ""

    fun saveToken(t: String) = prefs.edit().putString("hf_token", t.trim()).apply()

    fun delete(id: String) {
        if (loadedId == id) { engine?.close(); engine = null; loadedId = null }
        file(id).delete()
    }

    suspend fun download(spec: ModelSpec, token: String, onProgress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val tmp = File(ctx.filesDir, "model_${spec.id}.part")
        val conn = (URL(spec.url).openConnection() as HttpURLConnection)
        conn.connectTimeout = 30000
        conn.readTimeout = 60000
        conn.instanceFollowRedirects = true
        if (spec.needsToken && token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer $token")
        conn.connect()
        if (conn.responseCode !in 200..299) throw Exception("http ${conn.responseCode}")
        val total = conn.contentLengthLong
        conn.inputStream.use { input ->
            tmp.outputStream().use { out ->
                val buf = ByteArray(1 shl 16)
                var done = 0L
                var n: Int
                var lastT = 0L
                while (input.read(buf).also { n = it } > 0) {
                    out.write(buf, 0, n)
                    done += n
                    val now = System.currentTimeMillis()
                    if (now - lastT > 800) {
                        lastT = now
                        onProgress(if (total > 0) ((done * 100) / total).toInt() else 0)
                    }
                }
            }
        }
        conn.disconnect()
        tmp.renameTo(file(spec.id))
        onProgress(100)
    }

    private fun chatPrompt(instruction: String, text: String): String {
        val system = if (instruction.startsWith("Improve"))
            "You are a careful English copy editor. You only fix grammar, spelling and punctuation and make minimal edits. You reply with the corrected text only."
        else
            "أنت مدقق لغوي عربي دقيق. تصحح الإملاء والنحو والترقيم بأقل تعديل ممكن، وترد بالنص المصحح فقط."
        return "<|im_start|>system\n$system<|im_end|>\n<|im_start|>user\n$instruction\n$text<|im_end|>\n<|im_start|>assistant\n"
    }

    suspend fun improve(text: String, isArabic: Boolean, id: String): String = withContext(Dispatchers.IO) {
        val inf = if (loadedId == id && engine != null) engine!! else {
            engine?.close()
            LlmInference.createFromOptions(
                ctx,
                LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(file(id).absolutePath)
                    .setMaxTokens(256)
                    .setTemperature(0.3f)
                    .setTopK(20)
                    .setPreferredBackend(LlmInference.Backend.CPU)
                    .build()
            ).also { engine = it; loadedId = id }
        }
        val instruction = if (isArabic)
            "صحّح الإملاء والنحو والترقيم في هذا النص فقط ولا تغيّر معناه ولا تضف شيئاً. اكتب النص المصحح فقط:"
        else
            "Improve this English text: correct spelling, grammar and punctuation only, keep its meaning, do not add anything. Reply with the corrected text only:"
        val raw = inf.generateResponse(chatPrompt(instruction, text)).trim()
        cleanOutput(raw, text)
    }

    private fun cleanOutput(raw: String, original: String): String {
        var s = raw
        // drop prompt echo or template markers
        val marker = "<|im_start|>assistant"
        if (s.contains(marker)) s = s.substringAfter(marker).trim()
        s = s.replace("<|im_end|>", "").replace("<|im_start|>", "").trim()
        // drop leading labels
        for (prefix in listOf("Improved:", "Corrected:", "Output:", "النص المصحح:", "المصحح:")) {
            if (s.startsWith(prefix)) s = s.removePrefix(prefix).trim()
        }
        // keep first line only
        if (s.contains("\n")) s = s.substringBefore("\n").trim()
        // strip surrounding quotes
        if (s.length > 1 && ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("«") && s.endsWith("»")))) s = s.substring(1, s.length - 1).trim()
        // if it merely repeats the input, fall back to rule-based improvement
        val norm = { x: String -> x.replace(Regex("[\\s\\p{Punct}\\u060C\\u061B\\u061F]+"), " ").trim().lowercase() }
        if (s.isBlank() || norm(s) == norm(original)) return Improver.improve(original, if (original.any { it in '\u0600'..'\u06FF' }) "ar" else "en")
        return s
    }
}
