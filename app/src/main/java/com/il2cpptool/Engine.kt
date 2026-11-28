package com.il2cpptool

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

object Engine {

    private val ansi = Regex("\u001B\\[[;?\\d]*[A-Za-z]")

    private val keys = listOf(
        "Unity Version", "Metadata Version", "IL2CPP Version",
        "Type Definitions", "Method Definitions",
        "CodeRegistration", "MetadataRegistration"
    )

    private fun copyEntry(z: ZipFile, e: ZipEntry, dst: File) {
        z.getInputStream(e).use { i -> dst.outputStream().use { o -> i.copyTo(o) } }
    }

    /** يستخرج libil2cpp.so و global-metadata.dat من ملفات الـ APK */
    fun extractFiles(sources: List<File>, nativeDir: String?, lib: File, meta: File) {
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
    }

    /** يشغّل المحرك، ويرسل كل سطر للشاشة، ويرجع (رمز الخروج، معلومات المحرك) */
    fun run(
        bin: File, lib: File, meta: File, out: File, work: File,
        onLine: (String) -> Unit
    ): Pair<Int, Map<String, String>> {
        val p = ProcessBuilder(bin.absolutePath, lib.absolutePath, meta.absolutePath, out.absolutePath)
            .directory(work)
            .redirectErrorStream(true)
            .start()
        p.outputStream.close() // ما فيه إدخال، عشان ما يعلق لو طلب شي

        val engine = LinkedHashMap<String, String>()
        p.inputStream.bufferedReader().forEachLine { line ->
            val clean = ansi.replace(line, "").trim()
            if (clean.isNotEmpty()) {
                onLine(clean)
                for (k in keys) {
                    if (k !in engine && clean.contains("$k:")) {
                        engine[k] = clean.trimStart { !it.isLetterOrDigit() }
                    }
                }
            }
        }
        return Pair(p.waitFor(), engine)
    }

    /** ينسخ الملفات إلى Download/Dumper */
    fun export(ctx: Context, files: List<File>): Int {
        val cr = ctx.contentResolver
        var n = 0
        for (f in files) {
            try {
                cr.delete(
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
            val u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: continue
            cr.openOutputStream(u)?.use { o -> f.inputStream().use { it.copyTo(o) } }
            n++
        }
        return n
    }
}
