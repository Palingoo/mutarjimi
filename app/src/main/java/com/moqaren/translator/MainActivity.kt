package com.moqaren.translator

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.runtime.CompositionLocalProvider

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = intent?.getStringExtra(Intent.EXTRA_TEXT)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AppTheme { MainScreen(shared ?: "") }
            }
        }
    }
}

@Composable
fun MainScreen(initialText: String) {
    var tab by remember { mutableStateOf(0) }
    val titles = listOf("ترجمة", "تحسين")
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0B1220)).padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text("مترجمي", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color(0xFF67E8F9))
        Spacer(Modifier.height(8.dp))
        TabRow(selectedTabIndex = tab, containerColor = Color(0xFF111A2E), contentColor = Color(0xFF22D3EE)) {
            titles.forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
            }
        }
        Spacer(Modifier.height(12.dp))
        when (tab) {
            0 -> TranslateTab(initialText)
            else -> ImproveTab(initialText)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun TranslateTab(initialText: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { TranslateRepo(ctx) }
    val store = remember { HistoryStore(ctx) }
    var input by remember { mutableStateOf(initialText) }
    var output by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("auto") }
    var target by remember { mutableStateOf("en") }
    var history by remember { mutableStateOf(store.load()) }
    var busy by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    val langs = listOf("auto", "ar", "en", "fr", "es", "de", "tr", "ur", "id", "ru", "zh")

    Row(verticalAlignment = Alignment.CenterVertically) {
        LangPicker(source, langs, { source = it }, Modifier.weight(1f))
        IconButton(onClick = {
            val t = target; val s = source
            if (s != "auto") { target = s; source = t } else { source = target; target = if (t == "ar") "en" else "ar" }
        }) { Icon(Icons.Filled.SwapHoriz, null, tint = Color(0xFFA78BFA)) }
        LangPicker(target, langs.drop(1), { target = it }, Modifier.weight(1f))
    }

    OutlinedTextField(
        value = input, onValueChange = { input = it },
        modifier = Modifier.fillMaxWidth().height(130.dp),
        placeholder = { Text("اكتب أو الصق النص هنا…", color = Color(0xFF64748B)) },
        colors = fieldColors()
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            scope.launch {
                busy = true
                try {
                    val res = repo.translate(input, source, target)
                    output = res.text
                    store.add(input, res.text)
                    history = store.load()
                } catch (e: Exception) {
                    Toast.makeText(ctx, "ما قدرت أترجم — النموذج ينزل أول مرة بالنت", Toast.LENGTH_LONG).show()
                }
                busy = false
            }
        }, enabled = input.isNotBlank() && !busy) { Text("ترجم") }
    }

    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Color(0xFF22D3EE))

    OutlinedTextField(
        value = output, onValueChange = {},
        modifier = Modifier.fillMaxWidth().height(140.dp),
        readOnly = true,
        placeholder = { Text("النتيجة…", color = Color(0xFF64748B)) },
        colors = fieldColors()
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButton(onClick = { copyToClipboard(ctx, output) }) { Icon(Icons.Filled.ContentCopy, "نسخ", tint = Color(0xFFA78BFA)) }
        IconButton(onClick = { shareText(ctx, output) }) { Icon(Icons.Filled.Share, "مشاركة", tint = Color(0xFFA78BFA)) }
        IconButton(onClick = { showHistory = true }) { Icon(Icons.Filled.History, "السجل", tint = Color(0xFFA78BFA)) }
    }

    if (showHistory) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("آخر الترجمات", color = Color(0xFF67E8F9), modifier = Modifier.weight(1f))
            TextButton(onClick = { store.clear(); history = emptyList() }) { Text("مسح السجل", color = Color(0xFFF87171)) }
            TextButton(onClick = { showHistory = false }) { Text("إخفاء", color = Color(0xFF94A3B8)) }
        }
        history.forEach { h ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(h.first, color = Color(0xFFE2E8F0), fontSize = 14.sp)
                Text(h.second, color = Color(0xFF94A3B8), fontSize = 13.sp)
            }
            HorizontalDivider(color = Color(0xFF1E293B))
        }
    }

    Spacer(Modifier.height(16.dp))
    HorizontalDivider(color = Color(0xFF1E293B))
    Spacer(Modifier.height(10.dp))
    SpellSection(pending = output, fallback = input)
}

@Composable
fun SpellSection(pending: String, fallback: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var checkText by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf(listOf<SpellSuggestion>()) }
    var diag by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("التدقيق الإملائي", color = Color(0xFF67E8F9), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TextButton(onClick = { checkText = if (pending.isNotBlank()) pending else fallback }) { Text("من الترجمة", color = Color(0xFFA78BFA), fontSize = 12.sp) }
    }
    OutlinedTextField(
        value = checkText, onValueChange = { checkText = it },
        modifier = Modifier.fillMaxWidth().height(110.dp),
        placeholder = { Text("النص اللي تبغى تدققه (عربي أو إنجليزي)…", color = Color(0xFF64748B)) },
        colors = fieldColors()
    )
    Row {
        Button(onClick = {
            scope.launch {
                busy = true
                suggestions = SpellChecker.check(ctx, checkText)
                diag = if (suggestions.isEmpty()) "ما لقيت أخطاء" else ""
                busy = false
            }
        }, enabled = checkText.isNotBlank() && !busy) { Text("تدقيق") }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Color(0xFF22D3EE))
    if (diag.isNotEmpty()) Text(diag, color = Color(0xFF67E8F9), fontSize = 12.sp)
    suggestions.forEach { s ->
        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111A2E))) {
            Column(Modifier.padding(10.dp)) {
                Text(s.word, color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                Text("بدائل: " + s.suggestions.joinToString("، "), color = Color(0xFFE2E8F0))
            }
        }
    }
}

@Composable
fun ImproveTab(initialText: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val model = remember { LocalModel(ctx) }
    var input by remember { mutableStateOf(initialText) }
    var output by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(model.selectedId()) }
    var versions by remember { mutableStateOf(MODELS.associate { it.id to model.isReady(it.id) }) }
    var progress by remember { mutableStateOf(-1) }
    var progressId by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var token by remember { mutableStateOf(model.token()) }
    var showToken by remember { mutableStateOf(false) }
    val ready = versions[selected] == true

    OutlinedTextField(
        value = input, onValueChange = { input = it },
        modifier = Modifier.fillMaxWidth().height(130.dp),
        placeholder = { Text("اكتب الجملة اللي تبغى تحسّنها…", color = Color(0xFF64748B)) },
        colors = fieldColors()
    )
    Button(onClick = {
        scope.launch {
            busy = true
            val isAr = input.count { it in '\u0600'..'\u06FF' } > input.length / 4
            output = if (ready) {
                try { model.improve(input, isAr, selected) } catch (e: Exception) { Improver.improve(input, if (isAr) "ar" else "en") }
            } else Improver.improve(input, if (isAr) "ar" else "en")
            busy = false
        }
    }, enabled = input.isNotBlank() && !busy) { Text(if (ready) "تحسين بالنموذج" else "تحسين (قواعد)") }

    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Color(0xFF22D3EE))

    OutlinedTextField(
        value = output, onValueChange = {},
        modifier = Modifier.fillMaxWidth().height(130.dp),
        readOnly = true,
        placeholder = { Text("النسخة المحسّنة…", color = Color(0xFF64748B)) },
        colors = fieldColors()
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButton(onClick = { copyToClipboard(ctx, output) }) { Icon(Icons.Filled.ContentCopy, "نسخ", tint = Color(0xFFA78BFA)) }
        IconButton(onClick = { shareText(ctx, output) }) { Icon(Icons.Filled.Share, "مشاركة", tint = Color(0xFFA78BFA)) }
    }

    Spacer(Modifier.height(8.dp))
    Text("نماذج التحسين المحلية", color = Color(0xFF67E8F9), fontWeight = FontWeight.Bold)
    MODELS.forEach { spec ->
        val isReady = versions[spec.id] == true
        val isSel = selected == spec.id
        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111A2E))) {
            Column(Modifier.padding(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(spec.label, color = Color(0xFFE2E8F0), modifier = Modifier.weight(1f))
                    Text(spec.sizeText, color = Color(0xFF94A3B8), fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isReady) {
                        Text(if (isSel) "المختار ✓" else "جاهز", color = if (isSel) Color(0xFF34D399) else Color(0xFF94A3B8), fontSize = 12.sp, modifier = Modifier.weight(1f))
                        if (!isSel) TextButton(onClick = { selected = spec.id; model.select(spec.id) }) { Text("اختيار") }
                        TextButton(onClick = { model.delete(spec.id); versions = MODELS.associate { it.id to model.isReady(it.id) } }) { Text("حذف", color = Color(0xFFF87171)) }
                    } else {
                        Text("غير منزّل", color = Color(0xFF94A3B8), fontSize = 12.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            scope.launch {
                                err = ""
                                if (spec.needsToken) model.saveToken(token)
                                progressId = spec.id
                                progress = 0
                                try {
                                    model.download(spec, token) { progress = it }
                                    versions = MODELS.associate { it.id to model.isReady(it.id) }
                                } catch (e: Exception) {
                                    err = "تعذّر تنزيل ${spec.label} — تأكد من الاتصال" + (if (spec.needsToken) " والتوكن" else "")
                                }
                                progress = -1
                                progressId = ""
                            }
                        }, enabled = progress < 0) { Text("تحميل") }
                    }
                }
                if (spec.needsToken && !isReady) {
                    if (showToken) {
                        OutlinedTextField(value = token, onValueChange = { token = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("توكن Hugging Face (hf_…)", color = Color(0xFF64748B)) }, colors = fieldColors(), singleLine = true)
                    } else {
                        TextButton(onClick = { showToken = true }) { Text("إدخال توكن Hugging Face", color = Color(0xFFA78BFA), fontSize = 12.sp) }
                    }
                }
                if (progressId == spec.id && progress >= 0) {
                    LinearProgressIndicator(progress = progress / 100f, modifier = Modifier.fillMaxWidth(), color = Color(0xFF22D3EE))
                    Text("تنزيل: $progress%", color = Color(0xFF94A3B8), fontSize = 12.sp)
                }
            }
        }
    }
    if (err.isNotEmpty()) Text(err, color = Color(0xFFF87171), fontSize = 12.sp)
}

fun copyToClipboard(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("نص", text))
    Toast.makeText(ctx, "تم النسخ", Toast.LENGTH_SHORT).show()
}

fun shareText(ctx: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    ctx.startActivity(Intent.createChooser(i, "مشاركة"))
}

@Composable
fun LangPicker(value: String, options: List<String>, onChange: (String) -> Unit, mod: Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(mod) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(langName(value), color = Color(0xFFE2E8F0))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { o -> DropdownMenuItem(text = { Text(langName(o)) }, onClick = { onChange(o); expanded = false }) }
        }
    }
}

fun langName(code: String) = when (code) {
    "auto" -> "كشف تلقائي"; "ar" -> "العربية"; "en" -> "الإنجليزية"; "fr" -> "الفرنسية"
    "es" -> "الإسبانية"; "de" -> "الألمانية"; "tr" -> "التركية"; "ur" -> "الأردية"
    "id" -> "الإندونيسية"; "ru" -> "الروسية"; "zh" -> "الصينية"; else -> code
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color(0xFFE2E8F0), unfocusedTextColor = Color(0xFFE2E8F0),
    focusedBorderColor = Color(0xFF22D3EE), unfocusedBorderColor = Color(0xFF334155),
    cursorColor = Color(0xFF22D3EE)
)
