package dev.il2cpp.dumper

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

class MainActivity : Activity() {

    // الحقوق
    private val creditName = "YAM\u0130"
    private val creditTiktok = "yami_sokehiro"

    private class Card(val root: LinearLayout, val title: TextView, val sub: TextView)

    private class Stats {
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

    private lateinit var logView: TextView
    private lateinit var scroll: ScrollView
    private lateinit var dumpBtn: Button
    private lateinit var installedCard: Card
    private lateinit var apkCard: Card
    private lateinit var metaCard: Card
    private lateinit var libCard: Card

    private var selectedPkg: String? = null
    private var selectedUri: Uri? = null
    private var selectedLabel: String = ""

    private val pool = Executors.newSingleThreadExecutor()
    private val ansi = Regex("\u001B\\[[;?\\d]*[A-Za-z]")
    private val kindRe = Regex("\\b(enum|struct|interface|class)\\b")
    private val reqApk = 11

    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    private val isAr: Boolean
        get() = prefs.getString("lang", if (Locale.getDefault().language == "ar") "ar" else "en") == "ar"

    private fun tr(en: String, ar: String) = if (isAr) ar else en

    companion object { private var splashShown = false }

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun rounded(fill: Int, stroke: Int?, radiusDp: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radiusDp).toFloat()
        if (stroke != null) setStroke(dp(2), stroke)
    }

    // ───────────────────────── الواجهة ─────────────────────────

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)

        val frame = FrameLayout(this)
        frame.layoutDirection = if (isAr) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        frame.addView(AnimatedBackground(this), FrameLayout.LayoutParams(MATCH, MATCH))

        val main = buildMain()
        main.alpha = if (splashShown) 1f else 0f
        frame.addView(main, FrameLayout.LayoutParams(MATCH, MATCH))

        if (!splashShown) {
            splashShown = true
            val splash = buildSplash()
            frame.addView(splash, FrameLayout.LayoutParams(MATCH, MATCH))
            splash.postDelayed({
                main.animate().alpha(1f).setDuration(500).start()
                splash.animate().alpha(0f).setDuration(500)
                    .withEndAction { splash.visibility = View.GONE }.start()
            }, 2600)
        }

        setContentView(frame)

        log(tr("Ready. Pick a game, then press DUMP.", "جاهز. اختر اللعبة ثم اضغط DUMP."))
    }

    private fun buildSplash(): LinearLayout {
        val l = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        l.addView(LogoView(this, true), LinearLayout.LayoutParams(dp(130), dp(130)))
        l.addView(TextView(this).apply {
            text = "IL2CPP DUMPER"
            textSize = 22f
            setTextColor(Theme.text)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.12f
        }, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(24) })
        l.addView(TextView(this).apply {
            text = "NATIVE METADATA ENGINE"
            textSize = 11f
            setTextColor(Theme.accent)
            letterSpacing = 0.15f
        }, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(6) })

        val credit = TextView(this).apply {
            text = "by $creditName\nTikTok: $creditTiktok"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Theme.dim)
            alpha = 0f
        }
        credit.animate().alpha(1f).setStartDelay(700).setDuration(700).start()
        l.addView(credit, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(28) })
        return l
    }

    private fun buildMain(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(36), dp(16), dp(12))
        }

        // البطاقة العلوية
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Theme.card, Theme.stroke, 22)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        header.addView(LogoView(this), LinearLayout.LayoutParams(dp(56), dp(56)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(this).apply {
            text = "IL2CPP DUMPER"
            textSize = 20f
            setTextColor(Theme.text)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.06f
        })
        col.addView(TextView(this).apply {
            text = "UNITY IL2CPP · ARM64 · by $creditName"
            textSize = 10f
            setTextColor(Theme.accent)
            letterSpacing = 0.08f
        })
        header.addView(col, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(12) })
        header.addView(TextView(this).apply {
            text = if (isAr) "EN" else "عربي"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Theme.accent)
            gravity = Gravity.CENTER
            background = rounded(Color.TRANSPARENT, Theme.accent, 16)
            setPadding(dp(14), dp(7), dp(14), dp(7))
            setOnClickListener {
                prefs.edit().putString("lang", if (isAr) "en" else "ar").apply()
                recreate()
            }
        }, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(8) })
        root.addView(header, LinearLayout.LayoutParams(MATCH, WRAP))

        // بطاقات الاختيار
        installedCard = card("APP", tr("Pick Installed Game", "اختيار لعبة منصّبة"), tr("Choose an installed game", "اختر لعبة منصّبة على الجوال")) { pickInstalled() }
        apkCard = card("APK", tr("Pick APK File", "اختيار ملف APK"), tr("Or choose an APK file", "أو اختر ملف APK")) { pickApk() }
        metaCard = card("1", "global-metadata.dat", tr("Waiting for dump", "بانتظار الـ dump"), null)
        libCard = card("2", "libil2cpp.so", tr("Waiting for dump", "بانتظار الـ dump"), null)
        root.addView(installedCard.root)
        root.addView(apkCard.root)
        root.addView(metaCard.root)
        root.addView(libCard.root)

        // الكونسول
        logView = TextView(this).apply {
            setTextColor(Theme.consoleText)
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        scroll = ScrollView(this).apply {
            background = rounded(Theme.consoleBg, Theme.stroke, 18)
            addView(logView)
        }
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = dp(12) })

        // زر DUMP
        dumpBtn = Button(this).apply {
            text = "▶  DUMP"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            isAllCaps = false
            stateListAnimator = null
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Theme.accentDark, Theme.accent)
            ).apply { cornerRadius = dp(28).toFloat() }
            setOnClickListener { runDump() }
        }
        root.addView(dumpBtn, LinearLayout.LayoutParams(MATCH, dp(56)).apply { topMargin = dp(12) })

        // الحقوق (ثابتة)
        root.addView(TextView(this).apply {
            text = "$creditName  •  TikTok: $creditTiktok"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Theme.dim)
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })

        return root
    }

    private fun card(badge: String, titleText: String, subText: String, onClick: (() -> Unit)?): Card {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Theme.card, Theme.stroke, 18)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) }
            if (onClick != null) setOnClickListener { onClick() }
        }
        val circle = TextView(this).apply {
            text = badge
            gravity = Gravity.CENTER
            setTextColor(Theme.accent)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(dp(2), Theme.accent)
            }
        }
        row.addView(circle, LinearLayout.LayoutParams(dp(42), dp(42)))

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val t = TextView(this).apply {
            text = titleText
            setTextColor(Theme.text)
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
        }
        val s = TextView(this).apply {
            text = subText
            setTextColor(Theme.dim)
            textSize = 12f
        }
        col.addView(t)
        col.addView(s)
        row.addView(col, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(12) })
        return Card(row, t, s)
    }

    private fun log(msg: String) {
        runOnUiThread {
            logView.append(msg + "\n")
            scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        }
    }

    private fun status(c: Card, msg: String) = runOnUiThread { c.sub.text = msg }

    private fun setBusy(busy: Boolean) = runOnUiThread {
        dumpBtn.isEnabled = !busy
        dumpBtn.alpha = if (busy) 0.6f else 1f
        dumpBtn.text = if (busy) tr("DUMPING...", "جاري الاستخراج...") else "▶  DUMP"
    }

    // ───────────────────────── الاختيار ─────────────────────────

    private fun pickInstalled() {
        val apps = packageManager.getInstalledApplications(0)
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
            .sortedBy { packageManager.getApplicationLabel(it).toString().lowercase() }
        val labels = apps.map { packageManager.getApplicationLabel(it).toString() }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(tr("Choose the game", "اختر اللعبة"))
            .setItems(labels) { _, i ->
                selectedPkg = apps[i].packageName
                selectedUri = null
                selectedLabel = "${labels[i]} (${apps[i].packageName})"
                installedCard.sub.text = selectedLabel
                apkCard.sub.text = tr("Or choose an APK file", "أو اختر ملف APK")
            }
            .show()
    }

    private fun pickApk() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(i, reqApk)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == reqApk && res == RESULT_OK && data?.data != null) {
            selectedUri = data.data
            selectedPkg = null
            selectedLabel = selectedUri?.lastPathSegment ?: "APK"
            apkCard.sub.text = selectedLabel
            installedCard.sub.text = tr("Choose an installed game", "اختر لعبة منصّبة على الجوال")
        }
    }

    // ───────────────────────── الـ Dump ─────────────────────────

    private fun runDump() {
        setBusy(true)
        runOnUiThread { logView.text = "" }
        pool.execute {
            try {
                doDump()
            } catch (e: Throwable) {
                log("[ERR] ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                setBusy(false)
            }
        }
    }

    private fun copyEntry(z: ZipFile, e: ZipEntry, dst: File) {
        z.getInputStream(e).use { i -> dst.outputStream().use { o -> i.copyTo(o) } }
    }

    private fun doDump() {
        val t0 = System.currentTimeMillis()
        val work = File(cacheDir, "work")
        work.deleteRecursively()
        work.mkdirs()

        val sources = mutableListOf<File>()
        var nativeDir: String? = null

        val pkg = selectedPkg
        val uri = selectedUri
        if (pkg != null) {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            sources += File(ai.sourceDir)
            ai.splitSourceDirs?.forEach { sources += File(it) }
            nativeDir = ai.nativeLibraryDir
        } else if (uri != null) {
            val f = File(work, "picked.apk")
            contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            sources += f
        } else {
            log(tr("Pick a game or an APK first.", "اختر لعبة أو APK أولاً."))
            return
        }

        status(metaCard, tr("Searching...", "جاري البحث..."))
        status(libCard, tr("Searching...", "جاري البحث..."))

        val lib = File(work, "libil2cpp.so")
        val meta = File(work, "global-metadata.dat")

        log(tr("[..] Searching for files inside ${sources.size} APK file(s)...", "[..] أبحث عن الملفات داخل ${sources.size} ملف APK..."))
        for (src in sources) {
            ZipFile(src).use { z ->
                val entries = z.entries().toList()
                if (!lib.exists()) {
                    entries.firstOrNull { it.name == "lib/arm64-v8a/libil2cpp.so" }
                        ?.let { copyEntry(z, it, lib) }
                }
                if (!meta.exists()) {
                    entries.firstOrNull { it.name.endsWith("global-metadata.dat") }
                        ?.let { copyEntry(z, it, meta) }
                }
            }
        }
        if (!lib.exists() && nativeDir != null) {
            val n = File(nativeDir, "libil2cpp.so")
            if (n.canRead()) n.copyTo(lib)
        }

        if (meta.exists()) status(metaCard, "✓ ${"%.1f".format(meta.length() / 1048576.0)} MB")
        else status(metaCard, tr("✗ Not found", "✗ غير موجود"))
        if (lib.exists()) status(libCard, "✓ ${"%.1f".format(lib.length() / 1048576.0)} MB")
        else status(libCard, tr("✗ Not found", "✗ غير موجود"))

        if (!lib.exists()) { log(tr("[ERR] libil2cpp.so (arm64) not found.", "[ERR] ما لقيت libil2cpp.so (arm64).")); return }
        if (!meta.exists()) { log(tr("[ERR] global-metadata.dat not found.", "[ERR] ما لقيت global-metadata.dat.")); return }

        val bin = File(applicationInfo.nativeLibraryDir, "libil2cppdumper.so")
        if (!bin.exists()) { log(tr("[ERR] The engine (il2cpp_dumper) is missing from the app.", "[ERR] المحرك (il2cpp_dumper) مو موجود داخل التطبيق.")); return }

        val out = File(work, "out")
        out.mkdirs()

        log(tr("[..] Starting the engine...", "[..] تشغيل المحرك..."))
        val p = ProcessBuilder(bin.absolutePath, lib.absolutePath, meta.absolutePath, out.absolutePath)
            .directory(work)
            .redirectErrorStream(true)
            .start()
        p.outputStream.close()

        val keys = listOf(
            "Unity Version", "Metadata Version", "IL2CPP Version",
            "Type Definitions", "Method Definitions",
            "CodeRegistration", "MetadataRegistration"
        )
        val engine = LinkedHashMap<String, String>()
        p.inputStream.bufferedReader().forEachLine { line ->
            val clean = ansi.replace(line, "").trim()
            if (clean.isNotEmpty()) {
                log(clean)
                for (k in keys) {
                    if (k !in engine && clean.contains("$k:")) {
                        engine[k] = clean.trimStart { !it.isLetterOrDigit() }
                    }
                }
            }
        }
        val code = p.waitFor()
        log(tr("[..] Engine finished with code $code", "[..] انتهى المحرك برمز $code"))

        val dumpCs = out.walkTopDown().firstOrNull { it.name == "dump.cs" }
        if (dumpCs == null) { log(tr("[ERR] dump.cs was not produced.", "[ERR] ما طلع dump.cs.")); return }

        log(tr("[..] Preparing the report...", "[..] أجهّز التقرير..."))
        val stats = scan(dumpCs)
        val secs = (System.currentTimeMillis() - t0) / 1000
        val report = File(dumpCs.parentFile, "report.txt")
        report.writeText(buildReport(lib, meta, dumpCs, engine, stats, secs))

        val n = export(listOf(dumpCs, report))
        log(tr("[OK] Saved $n files (dump.cs and report.txt) to Download/Dumper", "[OK] تم حفظ $n ملفات (dump.cs و report.txt) في Download/Dumper"))
        work.deleteRecursively()
    }

    // ───────────────────────── التقرير ─────────────────────────

    private fun scan(f: File): Stats {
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

    private fun buildReport(
        lib: File, meta: File, dump: File,
        engine: Map<String, String>, st: Stats, secs: Long
    ): String {
        val sb = StringBuilder()
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        sb.appendLine("==============================")
        sb.appendLine("  IL2CPP DUMPER - " + tr("REPORT", "التقرير"))
        sb.appendLine("  by $creditName | TikTok: $creditTiktok")
        sb.appendLine("==============================")
        sb.appendLine()
        sb.appendLine(tr("Source: ", "المصدر: ") + selectedLabel)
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

    // ───────────────────────── الحفظ ─────────────────────────

    private fun export(files: List<File>): Int {
        var n = 0
        for (f in files) {
            // امسح النسخة القديمة (لو تخصنا) عشان ما تتكرر الأسماء
            try {
                contentResolver.delete(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=?",
                    arrayOf("Download/Dumper/", f.name)
                )
            } catch (_: Throwable) { }

            val v = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, f.name)
                put(
                    MediaStore.Downloads.MIME_TYPE,
                    if (f.extension == "txt") "text/plain" else "application/octet-stream"
                )
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/Dumper")
            }
            val u = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: continue
            contentResolver.openOutputStream(u)?.use { o -> f.inputStream().use { it.copyTo(o) } }
            n++
        }
        return n
    }
}


