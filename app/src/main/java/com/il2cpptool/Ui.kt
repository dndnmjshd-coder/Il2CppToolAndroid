package com.il2cpptool

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** الحقوق */
object Credits {
    const val NAME = "YAM\u0130"
    const val TIKTOK = "yami_sokehiro"
}

/** ألوان التطبيق: بنفسجي غامق مع أسود */
object Theme {
    val bg = Color.parseColor("#06030D")
    val card = Color.parseColor("#120A26")
    val stroke = Color.parseColor("#6D28D9")
    val accent = Color.parseColor("#A855F7")
    val accentDark = Color.parseColor("#5B21B6")
    val text = Color.parseColor("#F3E8FF")
    val dim = Color.parseColor("#A394C4")
    val consoleBg = Color.parseColor("#05020B")
    val consoleText = Color.parseColor("#D8B4FE")
}

/** خلفية متحركة: بقع ضوء بنفسجية تتحرك ببطء + جسيمات تطفو للأعلى */
class AnimatedBackground(ctx: Context) : View(ctx) {

    private class P(var x: Float, var y: Float, val r: Float, val vx: Float, val vy: Float, val a: Int)

    private val rnd = Random(7)
    private val ps = List(48) {
        P(
            rnd.nextFloat(), rnd.nextFloat(),
            1.5f + rnd.nextFloat() * 3f,
            (rnd.nextFloat() - 0.5f) * 0.02f,
            0.015f + rnd.nextFloat() * 0.04f,
            50 + rnd.nextInt(130)
        )
    }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var blobs: List<Shader> = emptyList()
    private var blobR = 0f
    private var t = 0f
    private var lastNs = 0L
    private var anim: ValueAnimator? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1000
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { advance(); invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (w <= 0 || h <= 0) return
        blobR = max(w, h) * 0.6f
        fun g(a: Int, r: Int, gr: Int, b: Int): Shader = RadialGradient(
            0f, 0f, blobR,
            intArrayOf(Color.argb(a, r, gr, b), Color.argb(0, r, gr, b)),
            null, Shader.TileMode.CLAMP
        )
        blobs = listOf(g(110, 124, 58, 237), g(130, 76, 29, 149), g(70, 162, 28, 175))
    }

    private fun advance() {
        val now = System.nanoTime()
        val dt = if (lastNs == 0L) 0f else min(0.1f, (now - lastNs) / 1e9f)
        lastNs = now
        t += dt
        for (p in ps) {
            p.y -= p.vy * dt
            p.x += p.vx * dt
            if (p.y < -0.02f) { p.y = 1.02f; p.x = rnd.nextFloat() }
            if (p.x < 0f) p.x += 1f
            if (p.x > 1f) p.x -= 1f
        }
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Theme.bg)
        val w = width.toFloat()
        val h = height.toFloat()
        for (i in blobs.indices) {
            val x = w * (0.5f + 0.35f * sin(t * 0.25f + i * 2.1f))
            val y = h * (0.5f + 0.35f * cos(t * 0.20f + i * 1.7f))
            paint.shader = blobs[i]
            c.save()
            c.translate(x, y)
            c.drawCircle(0f, 0f, blobR, paint)
            c.restore()
        }
        paint.shader = null
        for (p in ps) {
            val a = (p.a * (0.6f + 0.4f * sin(t * 2f + p.x * 20f))).toInt().coerceIn(0, 255)
            paint.color = Color.argb(a, 196, 148, 252)
            c.drawCircle(p.x * w, p.y * h, p.r, paint)
        }
    }
}

/** شعار سداسي بسهم تحميل، ومعه حلقة تدور (لشاشة الافتتاح) */
class LogoView(ctx: Context, private val spin: Boolean = false) : View(ctx) {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Theme.accent
    }
    private val hex = Path()
    private var angle = 0f
    private var anim: ValueAnimator? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (spin) {
            anim = ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 1400
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener { angle = it.animatedValue as Float; invalidate() }
                start()
            }
        }
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        fill.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            Theme.accentDark, Theme.accent, Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f * 0.78f

        hex.reset()
        for (i in 0 until 6) {
            val a = (-90.0 + 60.0 * i) * PI / 180.0
            val x = cx + r * cos(a).toFloat()
            val y = cy + r * sin(a).toFloat()
            if (i == 0) hex.moveTo(x, y) else hex.lineTo(x, y)
        }
        hex.close()
        c.drawPath(hex, fill)

        line.strokeWidth = r * 0.13f
        c.drawLine(cx, cy - r * 0.42f, cx, cy + r * 0.12f, line)
        c.drawLine(cx - r * 0.28f, cy - r * 0.14f, cx, cy + r * 0.16f, line)
        c.drawLine(cx + r * 0.28f, cy - r * 0.14f, cx, cy + r * 0.16f, line)
        c.drawLine(cx - r * 0.38f, cy + r * 0.45f, cx + r * 0.38f, cy + r * 0.45f, line)

        if (spin) {
            ring.strokeWidth = r * 0.06f
            val rr = min(width, height) / 2f * 0.96f
            c.drawArc(RectF(cx - rr, cy - rr, cx + rr, cy + rr), angle, 100f, false, ring)
        }
    }
}

