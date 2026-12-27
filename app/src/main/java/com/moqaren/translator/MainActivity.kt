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
import androidx.compose.runtime.CompositionLocalProvider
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = intent?.getStringExtra(Intent.EXTRA_TEXT)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AppTheme {
                    TranslatorScreen(initialText = shared ?: "")
                }
            }
        }
    }
}

@Composable
fun TranslatorScreen(initialText: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { TranslateRepo(ctx) }
    val store = remember { HistoryStore(ctx) }

    var input by remember { mutableStateOf(initialText) }
    var output by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("auto") }
    var target by remember { mutableStateOf("en") }
    var suggestions by remember { mutableStateOf(listOf<SpellSuggestion>()) }
    var history by remember { mutableStateOf(store.load()) }
    var busy by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

    val langs = listOf("auto", "ar", "en", "fr", "es", "de", "tr", "ur", "id", "ru", "zh")

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0B1220))
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("مترجمي", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color(0xFF67E8F9))
        Text("ترجمة وتدقيق وتحسين — بدون إعلانات ولا جمع بيانات", color = Color(0xFF94A3B8), fontSize = 12.sp)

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
            modifier = Modifier.fillMaxWidth().height(140.dp),
            placeholder = { Text("اكتب أو الصق النص هنا…", color = Color(0xFF64748B)) },
            colors = textFieldColors()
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

            OutlinedButton(onClick = {
                scope.launch { suggestions = SpellChecker.check(ctx, input) }
            }) { Text("تدقيق") }

            OutlinedButton(onClick = { output = Improver.improve(input, target) }) { Text("تحسين") }
        }

        if (suggestions.isNotEmpty()) {
            Text("أخطاء إملائية مقترحة:", color = Color(0xFF67E8F9))
            suggestions.forEach { s ->
                Text("${s.word} ← ${s.suggestions.joinToString("، ")}", color = Color(0xFFE2E8F0))
            }
        }

        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Color(0xFF22D3EE))

        OutlinedTextField(
            value = output, onValueChange = {},
            modifier = Modifier.fillMaxWidth().height(160.dp),
            readOnly = true,
            placeholder = { Text("النتيجة…", color = Color(0xFF64748B)) },
            colors = textFieldColors()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(onClick = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("ترجمة", output))
                Toast.makeText(ctx, "تم النسخ", Toast.LENGTH_SHORT).show()
            }) { Icon(Icons.Filled.ContentCopy, "نسخ", tint = Color(0xFFA78BFA)) }

            IconButton(onClick = {
                val i = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"; putExtra(Intent.EXTRA_TEXT, output)
                }
                ctx.startActivity(Intent.createChooser(i, "مشاركة"))
            }) { Icon(Icons.Filled.Share, "مشاركة", tint = Color(0xFFA78BFA)) }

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
        Spacer(Modifier.height(24.dp))
    }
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
fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color(0xFFE2E8F0), unfocusedTextColor = Color(0xFFE2E8F0),
    focusedBorderColor = Color(0xFF22D3EE), unfocusedBorderColor = Color(0xFF334155),
    cursorColor = Color(0xFF22D3EE)
)
