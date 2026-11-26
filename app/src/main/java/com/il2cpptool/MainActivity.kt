package com.il2cpptool

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    private var metaUri: Uri? = null
    private var soUri: Uri? = null
    private lateinit var metaText: TextView
    private lateinit var soText: TextView
    private lateinit var status: TextView

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun makeButton(label: String, color: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 16f
            setTextColor(Color.WHITE)
            isAllCaps = false
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor(color))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56)
            ).apply { topMargin = dp(12) }
            setOnClickListener { onClick() }
        }
    }

    private fun makeText(size: Float, color: String): TextView {
        return TextView(this).apply {
            textSize = size
            setTextColor(Color.parseColor(color))
            gravity = Gravity.START
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#0D1117")
        window.navigationBarColor = Color.parseColor("#0D1117")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Color.parseColor("#0D1117"))
            setPadding(dp(20), dp(48), dp(20), dp(20))
        }

        root.addView(makeText(26f, "#FFFFFF").apply {
            text = "أداة Il2Cpp"
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        root.addView(makeText(14f, "#8B949E").apply {
            text = "اختر الملفين ثم اضغط استخراج"
        })

        root.addView(makeButton("اختيار global-metadata.dat", "#21262D") { pick(1) })
        metaText = makeText(13f, "#58A6FF").apply { text = "لم يتم اختيار ملف" }
        root.addView(metaText)

        root.addView(makeButton("اختيار libil2cpp.so", "#21262D") { pick(2) })
        soText = makeText(13f, "#58A6FF").apply { text = "لم يتم اختيار ملف" }
        root.addView(soText)

        root.addView(makeButton("استخراج", "#238636") { startDump() })

        status = makeText(14f, "#C9D1D9").apply { text = "" }
        root.addView(status)

        setContentView(root)
    }

    private fun pick(code: Int) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(i, code)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val name = fileName(uri)
        if (requestCode == 1) {
            metaUri = uri
            metaText.text = name
        } else if (requestCode == 2) {
            soUri = uri
            soText.text = name
        }
    }

    private fun fileName(uri: Uri): String {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) return c.getString(idx)
        }
        return uri.lastPathSegment ?: "ملف"
    }

    private fun startDump() {
        val m = metaUri
        if (m == null) {
            status.text = "اختر ملف global-metadata.dat أولاً"
            return
        }
        try {
            contentResolver.openInputStream(m)!!.use { s ->
                val b = ByteArray(8)
                if (s.read(b) < 8) {
                    status.text = "الملف صغير جداً"
                    return
                }
                val v = IntArray(8) { b[it].toInt() and 0xFF }
                val magic = (v[3].toLong() shl 24) or (v[2].toLong() shl 16) or
                        (v[1].toLong() shl 8) or v[0].toLong()
                val ver = (v[7] shl 24) or (v[6] shl 16) or (v[5] shl 8) or v[4]
                status.text = if (magic == 0xFAB11BAFL) {
                    "ملف سليم ✅ إصدار metadata: $ver"
                } else {
                    "الملف غير معروف أو مشفّر ❌ (البداية: " +
                        v.joinToString(" ") { "%02X".format(it) } + ")"
                }
            }
        } catch (e: Exception) {
            status.text = "خطأ: ${e.message}"
        }
    }
}

