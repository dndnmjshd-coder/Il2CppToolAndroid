package com.il2cpptool

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Stats {
    val assemblies = mutableListOf<String>()
    var classes = 0
    var structs = 0
    var enums = 0
    var interfaces = 0
    var methods = 0
    var genericNoRva = 0
    var fields = 0
    val ns = HashMap<String, Int>()
}

object Report {

    private val kindRe = Regex("\\b(enum|struct|interface|class)\\b")

    fun scan(f: File): Stats {
        val s = Stats()
        f.bufferedReader().useLines { lines ->
            for (line in lines) {
                if (line.startsWith("// Image ")) {
                    s.assemblies += line.removePrefix("// Image ").substringAfter(": ").substringBeforeLast(" - ")
                } else if (line.startsWith("// Namespace:")) {
                    val n = line.removePrefix("// Namespace:").trim().ifEmpty { "(global)" }
                    s.ns[n] = (s.ns[n] ?: 0) + 1
                } else if (line.contains("// TypeDefIndex:")) {
                    when (kindRe.find(line)?.value) {
                        "enum" -> s.enums++
                        "struct" -> s.structs++
                        "interface" -> s.interfaces++
                        else -> s.classes++
                    }
                } else if (line.contains("// RVA: 0x")) {
                    s.methods++
                } else if (line.contains("// RVA: -1")) {
                    s.genericNoRva++
                } else if (line.contains("; // 0x")) {
                    s.fields++
                }
            }
        }
        return s
    }

    private fun mb(f: File) = "%.1f MB".format(f.length() / 1048576.0)

    fun build(
        ar: Boolean, label: String,
        lib: File, meta: File, dump: File,
        engine: Map<String, String>, st: Stats, secs: Long
    ): String {
        fun tr(en: String, a: String) = if (ar) a else en

        val sb = StringBuilder()
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        sb.appendLine("==============================")
        sb.appendLine("  IL2CPP DUMPER - " + tr("REPORT", "التقرير"))
        sb.appendLine("  by ${Credits.NAME} | TikTok: ${Credits.TIKTOK}")
        sb.appendLine("==============================")
        sb.appendLine()
        sb.appendLine(tr("Source: ", "المصدر: ") + label)
        sb.appendLine(tr("Date: ", "التاريخ: ") + date)
        sb.appendLine(tr("Time taken: ${secs}s", "المدة: ${secs} ثانية"))
        sb.appendLine()
        sb.appendLine(tr("--- Input files ---", "--- الملفات المدخلة ---"))
        sb.appendLine("libil2cpp.so        : ${mb(lib)}")
        sb.appendLine("global-metadata.dat : ${mb(meta)}")
        sb.appendLine()
        sb.appendLine(tr("--- Engine info ---", "--- معلومات المحرك ---"))
        if (engine.isEmpty()) sb.appendLine(tr("(not available)", "(غير متوفر)"))
        engine.values.forEach { sb.appendLine(it) }
        sb.appendLine()
        sb.appendLine(tr("--- What was extracted ---", "--- ما تم استخراجه ---"))
        sb.appendLine(tr("Assemblies: ", "المكتبات (Assemblies): ") + st.assemblies.size)
        sb.appendLine(tr("Types in dump.cs: ", "الأنواع في dump.cs: ") + (st.classes + st.structs + st.enums + st.interfaces))
        sb.appendLine(tr("  classes: ", "  كلاسات: ") + st.classes)
        sb.appendLine("  structs: ${st.structs}")
        sb.appendLine("  enums: ${st.enums}")
        sb.appendLine("  interfaces: ${st.interfaces}")
        sb.appendLine(tr("Methods with RVA: ", "الدوال بعنوان RVA: ") + st.methods)
        sb.appendLine(tr("Generic methods (RVA -1): ", "دوال جنريك (RVA -1): ") + st.genericNoRva)
        sb.appendLine(tr("Fields (approx.): ", "الحقول (تقريباً): ") + st.fields)
        sb.appendLine(tr("dump.cs size: ", "حجم dump.cs: ") + mb(dump))
        sb.appendLine()
        sb.appendLine(tr("--- Top namespaces ---", "--- أكبر الـ namespaces ---"))
        st.ns.entries.sortedByDescending { it.value }.take(10)
            .forEach { sb.appendLine("${it.key} : ${it.value}") }
        sb.appendLine()
        sb.appendLine(tr("--- Assemblies (first 20) ---", "--- المكتبات (أول 20) ---"))
        st.assemblies.take(20).forEach { sb.appendLine(it) }
        if (st.assemblies.size > 20) {
            val more = st.assemblies.size - 20
            sb.appendLine(tr("... +$more more", "... و $more أخرى"))
        }
        sb.appendLine()
        sb.appendLine(
            tr(
                "(counts come from a quick scan of dump.cs and may differ slightly)",
                "(الأرقام من فحص سريع لـ dump.cs وقد تختلف قليلاً)"
            )
        )
        return sb.toString()
    }
}
