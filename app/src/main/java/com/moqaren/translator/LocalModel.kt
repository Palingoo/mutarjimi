package com.moqaren.translator

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class LocalModel(private val ctx: Context) {
    val file = File(ctx.filesDir, "qwen2.5-0.5b-instruct.task")
    private var engine: LlmInference? = null

    private val url =
        "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"

    fun isReady(): Boolean = file.exists() && file.length() > 300_000_000L

    suspend fun download(onProgress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val tmp = File(ctx.filesDir, "qwen.part")
        val conn = (URL(url).openConnection() as HttpURLConnection)
        conn.connectTimeout = 30000
        conn.readTimeout = 60000
        conn.instanceFollowRedirects = true
        conn.connect()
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
                        val pct = if (total > 0) ((done * 100) / total).toInt() else 0
                        onProgress(pct)
                    }
                }
            }
        }
        conn.disconnect()
        tmp.renameTo(file)
        onProgress(100)
    }

    suspend fun improve(text: String, isArabic: Boolean): String = withContext(Dispatchers.IO) {
        val inf = engine ?: LlmInference.createFromOptions(
            ctx,
            LlmInference.LlmInferenceOptions.builder()
                .setModelPath(file.absolutePath)
                .setMaxTokens(512)
                .setPreferredBackend(LlmInference.Backend.CPU)
                .build()
        ).also { engine = it }
        val prompt = if (isArabic)
            "حسّن الجملة التالية: صحّح الإملاء والنحو والترقيم، وأعد الصياغة بوضوح. أخرج الجملة المحسّنة فقط بدون شرح:\n$text"
        else
            "Improve the following sentence: fix spelling, grammar and punctuation, and rewrite clearly. Output only the improved sentence:\n$text"
        inf.generateResponse(prompt).trim()
    }

    fun close() {
        engine?.close()
        engine = null
    }
}
