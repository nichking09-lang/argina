package it.muro.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.View
import android.view.animation.LinearInterpolator

/** Colori e utilità comuni: cielo azzurro, blu profondo, testo notte. */
object Ui {
    val skyTop = Color.parseColor("#F1F9FF")
    val skyMid = Color.parseColor("#C6E4FF")
    val skyLow = Color.parseColor("#7DB9F8")
    val azure = Color.parseColor("#2F80ED")
    val azure2 = Color.parseColor("#56CCF2")
    val deep = Color.parseColor("#1B4FA8")
    val ink = Color.parseColor("#0B2545")
    val dim = Color.parseColor("#4F6B8C")
    val glass = Color.parseColor("#B8FFFFFF")
    /** Testi su sfondo azzurro (home, elenco app, ritardo). */
    val fg = Color.WHITE
    val fgDim = Color.parseColor("#D9FFFFFF")
    val glassSky = Color.parseColor("#33FFFFFF")
    val glassEdge = Color.parseColor("#66FFFFFF")
    val red = Color.parseColor("#E5484D")

    fun dp(c: Context, v: Float): Float = v * c.resources.displayMetrics.density
    fun dpi(c: Context, v: Int): Int = (v * c.resources.displayMetrics.density).toInt()
    fun thin(): Typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
    fun light(): Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    fun medium(): Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
}

/** Pannello con l'angolo in alto a destra tagliato a 45 gradi, come il logo. */
class CutDrawable(
    private val fill: Int,
    private val stroke: Int = 0,
    private val cut: Float,
    private val gradTo: Int = 0,
    private val cutBoth: Boolean = false
) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val s = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    init {
        s.style = Paint.Style.STROKE
        s.strokeWidth = 2f
        s.color = stroke
    }

    override fun onBoundsChange(b: android.graphics.Rect) {
        val l = b.left.toFloat()
        val t = b.top.toFloat()
        val r = b.right.toFloat()
        val bt = b.bottom.toFloat()
        path.reset()
        path.moveTo(l, t)
        path.lineTo(r - cut, t)
        path.lineTo(r, t + cut)
        path.lineTo(r, bt)
        if (cutBoth) {
            path.lineTo(l + cut, bt)
            path.lineTo(l, bt - cut)
        } else {
            path.lineTo(l, bt)
        }
        path.close()
        if (gradTo != 0) {
            p.shader = LinearGradient(l, t, r, bt, fill, gradTo, Shader.TileMode.CLAMP)
        } else {
            p.shader = null
            p.color = fill
        }
    }

    override fun draw(canvas: Canvas) {
        canvas.drawPath(path, p)
        if (stroke != 0) canvas.drawPath(path, s)
    }

    override fun setAlpha(a: Int) {
        p.alpha = a
    }

    override fun setColorFilter(cf: ColorFilter?) {
        p.colorFilter = cf
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Azzurro profondo con aurora lenta e piccole luci che salgono. */
class SkyView(c: Context) : View(c) {
    private val bg = Paint()
    private val blob = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f
    private var shaders: Array<RadialGradient>? = null
    private val theme = object { val a = Color.parseColor("#6BD6F8"); val b = Color.parseColor("#2F80ED"); val c = Color.parseColor("#1B4FA8") }
    private val cols = intArrayOf(
        Color.parseColor("#8CBFF4FF"), Color.parseColor("#66FFFFFF"), (theme.b and 0x00FFFFFF) or 0x80000000.toInt()
    )
    private val n = 16
    private val dx = FloatArray(n)
    private val dy = FloatArray(n)
    private val dr = FloatArray(n)
    private val ds = FloatArray(n)
    private val da = IntArray(n)
    private val anim = ValueAnimator.ofFloat(0f, (Math.PI * 2).toFloat()).apply {
        duration = 42000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            t = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        val r = java.util.Random(7)
        for (i in 0 until n) {
            dx[i] = r.nextFloat()
            dy[i] = r.nextFloat()
            dr[i] = 2f + r.nextFloat() * 5f
            ds[i] = 0.4f + r.nextFloat() * 0.9f
            da[i] = 25 + r.nextInt(55)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        bg.shader = LinearGradient(
            0f, 0f, w * 0.35f, h.toFloat(),
            intArrayOf(theme.a, theme.b, theme.c),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        val r = Math.max(w, h) * 0.6f
        shaders = Array(3) { i ->
            RadialGradient(0f, 0f, r, cols[i], Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim.start()
    }

    override fun onDetachedFromWindow() {
        anim.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawRect(0f, 0f, w, h, bg)
        val sh = shaders ?: return
        val r = Math.max(w, h) * 0.6f
        val tt = t.toDouble()
        val cx = floatArrayOf(
            w * (0.2f + 0.22f * Math.sin(tt).toFloat()),
            w * (0.85f + 0.15f * Math.cos(tt + 1.0).toFloat()),
            w * (0.5f + 0.3f * Math.sin(tt + 3.0).toFloat())
        )
        val cy = floatArrayOf(
            h * (0.12f + 0.08f * Math.cos(tt).toFloat()),
            h * (0.5f + 0.1f * Math.sin(tt + 2.0).toFloat()),
            h * (1.0f + 0.05f * Math.cos(tt + 4.0).toFloat())
        )
        for (i in 0 until 3) {
            canvas.save()
            canvas.translate(cx[i], cy[i])
            blob.shader = sh[i]
            canvas.drawCircle(0f, 0f, r, blob)
            canvas.restore()
        }
        val phase = (t / (Math.PI * 2).toFloat())
        dot.color = Color.WHITE
        for (i in 0 until n) {
            val yy = ((dy[i] - phase * ds[i]) % 1f + 1f) % 1f
            dot.alpha = da[i]
            canvas.drawCircle(dx[i] * w + 12f * Math.sin(tt * 2 + i).toFloat(), yy * h, dr[i], dot)
        }
    }
}

/** Il logo Muro: un muro minimale a righe. I mattoni scivolano al loro posto, poi passa un riflesso. */
class LogoView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tintP = Paint()
    private val sheenP = Paint()
    private var prog = 1f
    private var sheen = -1f
    var onLight = false
    var loopShine = false
    private var anim: ValueAnimator? = null
    private var sheenAnim: ValueAnimator? = null
    private val loop = Runnable { shine(); scheduleLoop() }

    companion object {
        const val W = 100f
        const val H = 78f
        /** riga, da, a */
        val bricks = arrayOf(
            floatArrayOf(0f, 0f, 47f), floatArrayOf(0f, 53f, 100f),
            floatArrayOf(1f, 0f, 23f), floatArrayOf(1f, 29f, 71f), floatArrayOf(1f, 77f, 100f),
            floatArrayOf(2f, 0f, 47f), floatArrayOf(2f, 53f, 100f),
            floatArrayOf(3f, 0f, 23f), floatArrayOf(3f, 29f, 71f), floatArrayOf(3f, 77f, 100f)
        )
        fun drawBricks(canvas: Canvas, paint: Paint, ox: Float, oy: Float, sc: Float, prog: Float) {
            val n = bricks.size
            for (i in 0 until n) {
                val b = bricks[i]
                val st = i * 0.06f
                val lt = Math.max(0f, Math.min(1f, (prog - st) / 0.4f))
                if (lt <= 0f) continue
                val ease = 1f - (1f - lt) * (1f - lt) * (1f - lt)
                val row = b[0]
                val y = row * 21f
                val off = (if (row.toInt() % 2 == 0) -34f else 34f) * (1f - ease)
                val r = RectF(ox + (b[1] + off) * sc, oy + y * sc, ox + (b[2] + off) * sc, oy + (y + 15f) * sc)
                paint.alpha = (255 * ease).toInt()
                canvas.drawRoundRect(r, 3f * sc, 3f * sc, paint)
            }
        }
    }

    init {
        tintP.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        sheenP.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    }

    fun setProgress(v: Float) {
        prog = v
        invalidate()
    }

    fun play(ms: Long = 1700L) {
        anim?.cancel()
        prog = 0f
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ms
            interpolator = LinearInterpolator()
            addUpdateListener {
                prog = it.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) {
                    shine()
                }
            })
            start()
        }
    }

    fun shine() {
        sheenAnim?.cancel()
        sheenAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1100L
            addUpdateListener {
                sheen = it.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) {
                    sheen = -1f
                    invalidate()
                }
            })
            start()
        }
    }

    private fun scheduleLoop() {
        removeCallbacks(loop)
        if (loopShine) postDelayed(loop, 9000L)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scheduleLoop()
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        sheenAnim?.cancel()
        removeCallbacks(loop)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (prog <= 0f) return
        val w = width.toFloat()
        val h = height.toFloat()
        val sc = Math.min(w / W, h / H) * 0.96f
        val ox = (w - W * sc) / 2f
        val oy = (h - H * sc) / 2f
        val layer = canvas.saveLayer(0f, 0f, w, h, null)
        p.color = Color.WHITE
        drawBricks(canvas, p, ox, oy, sc, prog * 1.6f)
        if (onLight) {
            tintP.shader = LinearGradient(ox, oy, ox + W * sc, oy + H * sc, Ui.azure2, Ui.deep, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, tintP)
        }
        if (sheen >= 0f) {
            val bw = W * sc * 0.35f
            val x = ox - bw + (W * sc + bw * 2f) * sheen
            sheenP.shader = LinearGradient(
                x, oy, x + bw, oy + H * sc,
                intArrayOf(0x00FFFFFF, 0xCCFFFFFF.toInt(), 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, sheenP)
        }
        canvas.restoreToCount(layer)
    }
}

/** Anello di conto alla rovescia. */
class RingView(c: Context) : View(c) {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sub = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var onLight = false
    var fraction = 1f
        set(v) {
            field = v
            invalidate()
        }
    var big = ""
        set(v) {
            field = v
            invalidate()
        }
    var small = ""
        set(v) {
            field = v
            invalidate()
        }

    init {
        track.style = Paint.Style.STROKE
        arc.style = Paint.Style.STROKE
        arc.strokeCap = Paint.Cap.ROUND
        txt.textAlign = Paint.Align.CENTER
        txt.typeface = Ui.thin()
        sub.textAlign = Paint.Align.CENTER
        sub.typeface = Ui.light()
        applyColors()
    }

    /** Colori per superfici chiare (le schede bianche). */
    fun light(): RingView {
        onLight = true
        applyColors()
        return this
    }

    private fun applyColors() {
        track.color = if (onLight) Color.parseColor("#1F2F80ED") else Color.parseColor("#44FFFFFF")
        txt.color = if (onLight) Ui.ink else Color.WHITE
        sub.color = if (onLight) Ui.dim else Ui.fgDim
        if (width > 0) onSizeChanged(width, height, 0, 0)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val sw = Math.min(w, h) * 0.06f
        track.strokeWidth = sw
        arc.strokeWidth = sw
        rect.set(sw, sw, w - sw, h - sw)
        arc.shader = if (onLight)
            LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), Ui.azure2, Ui.deep, Shader.TileMode.CLAMP)
        else
            LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), Kit.blue, Kit.mint, Shader.TileMode.CLAMP)
        txt.textSize = Math.min(w, h) * 0.34f
        sub.textSize = Math.min(w, h) * 0.075f
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawArc(rect, 0f, 360f, false, track)
        if (fraction > 0f) canvas.drawArc(rect, -90f, 360f * fraction, false, arc)
        val cy = height / 2f
        canvas.drawText(big, width / 2f, cy + txt.textSize * 0.30f, txt)
        if (small.isNotEmpty()) canvas.drawText(small, width / 2f, cy + txt.textSize * 0.30f + sub.textSize * 2.2f, sub)
    }
}
