package com.moqaren.translator

object Improver {
    private val arFillers = listOf("يعني", "بصراحة", "في الحقيقة", "كما تعلم", "طبعا")

    fun improve(text: String, lang: String): String {
        if (text.isBlank()) return ""
        var s = text.trim()
        s = s.replace(Regex("\\s+"), " ")
        s = s.replace(Regex("\\s+([،,.;:!؟?])"), "$1")
        s = s.replace(Regex("([،,.;:!؟?])(?=\\S)"), "$1 ")
        s = s.replace(" ,", "،").replace(" ?", "؟").replace(" ;", "؛")
        if (lang == "en") {
            s = s.replaceFirstChar { it.uppercase() }
            s = s.replace(Regex("\\bi\\b"), "I")
        }
        for (f in arFillers) {
            s = s.replace(Regex("(^|[،.] )$f[، ]+"), "$1")
        }
        s = s.replace(Regex("(?<=[.!?؟۔])\\s*(?=\\S)"), " ")
        if (s.contains("هل ") || s.contains("ماذا ") || s.contains("لماذا ") || s.contains("كيف ")) {
            if (s.endsWith(".")) s = s.dropLast(1) + "؟"
        }
        if (!s.last().toString().matches(Regex("[.!?؟:،]"))) s += "."
        return s
    }
}
