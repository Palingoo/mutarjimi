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

    suspend fun improve(text: String, isArabic: Boolean, id: String): String = withContext(Dispatchers.IO) {
        val inf = if (loadedId == id && engine != null) engine!! else {
            engine?.close()
            LlmInference.createFromOptions(
                ctx,
                LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(file(id).absolutePath)
                    .setMaxTokens(512)
                    .setPreferredBackend(LlmInference.Backend.CPU)
                    .build()
            ).also { engine = it; loadedId = id }
        }
        val prompt = if (isArabic)
            "حسّن الجملة التالية: صحّح الإملاء والنحو والترقيم، وأعد الصياغة بوضوح. أخرج الجملة المحسّنة فقط بدون شرح:\n$text"
        else
            "Improve the following sentence: fix spelling, grammar and punctuation, and rewrite clearly. Output only the improved sentence:\n$text"
        inf.generateResponse(prompt).trim()
    }
}
