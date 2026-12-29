package it.muro.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/** Stile dell'app: scuro, colori pieni, pulsanti "a mattone" con il bordo inferiore piu' scuro. */
object Kit {
    val bg = Color.parseColor("#FFFFFF")
    val surface = Color.parseColor("#FFFFFF")
    val border = Color.parseColor("#DCE6F0")
    val text = Color.parseColor("#1F3347")
    val dim = Color.parseColor("#6F859B")
    val blue = Color.parseColor("#3FA9F5")
    val blueLip = Color.parseColor("#1E6FB8")
    val fire = Color.parseColor("#FF8A1F")
    val fireLip = Color.parseColor("#C25A00")
    val gold = Color.parseColor("#FFC83D")
    val goldLip = Color.parseColor("#C99300")
    val mint = Color.parseColor("#2BD9A0")
    val mintLip = Color.parseColor("#14916B")
    val red = Color.parseColor("#FF6B6B")
    val track = Color.parseColor("#E6EEF6")
    val grey = Color.parseColor("#E1E8EF")
    val greyLip = Color.parseColor("#C8D3DE")

    fun dp(c: Context, v: Int): Int = (v * c.resources.displayMetrics.density).toInt()

    fun bold(c: Context): Typeface = try {
        c.resources.getFont(R.font.poppins_bold)
    } catch (e: Exception) {
        Typeface.create("sans-serif-medium", Typeface.BOLD)
    }

    fun medium(c: Context): Typeface = try {
        c.resources.getFont(R.font.poppins_medium)
    } catch (e: Exception) {
        Typeface.create("sans-serif", Typeface.NORMAL)
    }

    fun label(c: Context, s: String, sp: Float, color: Int, strong: Boolean): TextView {
        val t = TextView(c)
        t.text = s
        t.textSize = sp
        t.setTextColor(color)
        t.typeface = if (strong) bold(c) else medium(c)
        t.includeFontPadding = false
        t.setLineSpacing(0f, 1.15f)
        return t
    }

    /** Sfondo "mattone": faccia + bordo inferiore piu' scuro; premendo la faccia scende. */
    fun chunk(c: Context, face: Int, lip: Int, radius: Int, depth: Int = 4, stroke: Int = 0, strokeW: Int = 0, press: Boolean = true): ChunkDrawable =
        ChunkDrawable(face, lip, dp(c, radius).toFloat(), dp(c, depth).toFloat(), stroke, dp(c, strokeW).toFloat(), press)

    /** Scheda scura con bordo, come le schede di Duolingo ma con i nostri colori. */
    fun cardBg(c: Context): ChunkDrawable = chunk(c, surface, border, 20, 3, border, 2, false)

    enum class Style { PRIMARY, OUTLINE, GOLD, GREEN, DANGER }

    /** Pulsante grande, testo maiuscolo. */
    fun button(c: Context, label: String, style: Style, onClick: () -> Unit): TextView {
        val t = TextView(c)
        t.text = label.uppercase()
        t.textSize = 14f
        t.typeface = bold(c)
        t.letterSpacing = 0.05f
        t.gravity = Gravity.CENTER
        t.setSingleLine(false)
        val d = when (style) {
            Style.PRIMARY -> chunk(c, blue, blueLip, 16, 4)
            Style.GOLD -> chunk(c, gold, goldLip, 16, 4)
            Style.GREEN -> chunk(c, mint, mintLip, 16, 4)
            Style.OUTLINE, Style.DANGER -> chunk(c, surface, border, 16, 4, border, 2)
        }
        t.setTextColor(
            when (style) {
                Style.PRIMARY -> Color.WHITE
                Style.GOLD -> Color.parseColor("#4A3500")
                Style.GREEN -> Color.parseColor("#06382A")
                Style.OUTLINE -> blue
                Style.DANGER -> red
            }
        )
        t.background = d
        t.setPadding(dp(c, 18), dp(c, 14), dp(c, 18), dp(c, 14) + dp(c, 4))
        t.isClickable = true
        t.setOnClickListener { onClick() }
        return t
    }

    /** Disegna un'icona su un canvas (per i widget). */
    fun drawIcon(c: Context, cv: Canvas, ic: Ic, color: Int, accent: Int, x: Float, y: Float, size: Float) {
        val v = IconView(c, ic, color, accent)
        val s = size.toInt()
        v.measure(View.MeasureSpec.makeMeasureSpec(s, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(s, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, s, s)
        cv.save()
        cv.translate(x, y)
        v.draw(cv)
        cv.restore()
    }

    /** Piccolo battito continuo, per dare vita alle icone. */
    fun pulse(v: View) {
        val a = android.animation.ObjectAnimator.ofPropertyValuesHolder(
            v,
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.14f, 1f),
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.14f, 1f)
        )
        a.duration = 1600L
        a.repeatCount = android.animation.ValueAnimator.INFINITE
        a.interpolator = android.view.animation.AccelerateDecelerateInterpolator()
        a.start()
    }

    fun gap(c: Context, h: Int): View {
        val v = View(c)
        v.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, h))
        return v
    }
}

class ChunkDrawable(
    private val face: Int,
    private val lip: Int,
    private val radius: Float,
    private val depth: Float,
    private val stroke: Int,
    private val strokeW: Float,
    private val press: Boolean
) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var pressed = false
    private var circle = false

    fun round(): ChunkDrawable {
        circle = true
        return this
    }

    private fun mix(a: Int, b: Int, f: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt()
    )

    override fun isStateful(): Boolean = press

    override fun onStateChange(state: IntArray): Boolean {
        val now = state.contains(android.R.attr.state_pressed)
        if (now != pressed) {
            pressed = now
            invalidateSelf()
            return true
        }
        return false
    }

    override fun draw(cv: Canvas) {
        val b = bounds
        val r = if (circle) Math.min(b.width().toFloat(), b.height() - depth) / 2f else radius
        val shift = if (pressed) depth * 0.75f else 0f
        val lipRect = RectF(b.left.toFloat(), b.top + depth, b.right.toFloat(), b.bottom.toFloat())
        val faceRect = RectF(b.left.toFloat(), b.top + shift, b.right.toFloat(), b.bottom - depth + shift)
        p.style = Paint.Style.FILL
        p.color = if (stroke != 0) stroke else lip
        if (!pressed) cv.drawRoundRect(lipRect, r, r, p)
        val fh = faceRect.height()
        p.shader = LinearGradient(0f, faceRect.top, 0f, faceRect.bottom, mix(face, Color.WHITE, 0.12f), mix(face, Color.BLACK, 0.09f), Shader.TileMode.CLAMP)
        cv.drawRoundRect(faceRect, r, r, p)
        p.shader = null
        // riflesso lucido sulla meta' alta
        val g = Math.max(1.5f, r / 9f)
        p.shader = LinearGradient(0f, faceRect.top, 0f, faceRect.top + fh * 0.55f, Color.argb(if (press) 64 else 34, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        cv.drawRoundRect(RectF(faceRect.left + g * 2f, faceRect.top + g, faceRect.right - g * 2f, faceRect.top + fh * 0.52f), r * 0.8f, r * 0.8f, p)
        p.shader = null
        // luce di bordo in alto
        p.style = Paint.Style.STROKE
        p.strokeWidth = g
        p.shader = LinearGradient(0f, faceRect.top, 0f, faceRect.top + fh * 0.5f, Color.argb(if (press) 120 else 70, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        cv.drawRoundRect(RectF(faceRect.left + g / 2f, faceRect.top + g / 2f, faceRect.right - g / 2f, faceRect.bottom - g / 2f), r, r, p)
        p.shader = null
        p.style = Paint.Style.FILL
        if (stroke != 0 && strokeW > 0f) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = strokeW
            p.color = stroke
            val h = strokeW / 2f
            cv.drawRoundRect(RectF(faceRect.left + h, faceRect.top + h, faceRect.right - h, faceRect.bottom - h), r, r, p)
        }
    }

    override fun getPadding(out: android.graphics.Rect): Boolean {
        return false
    }

    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Barra di avanzamento piena e arrotondata. */
class BarView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    var frac = 0f
        set(v) {
            field = Math.max(0f, Math.min(1f, v))
            invalidate()
        }
    var color = Kit.blue
    var back = Kit.track

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        p.color = back
        cv.drawRoundRect(RectF(0f, 0f, w, h), h / 2f, h / 2f, p)
        if (frac > 0f) {
            p.color = color
            val fw = Math.max(h, w * frac)
            cv.drawRoundRect(RectF(0f, 0f, fw, h), h / 2f, h / 2f, p)
            p.color = Color.argb(70, 255, 255, 255)
            cv.drawRoundRect(RectF(h * 0.3f, h * 0.18f, Math.max(h * 0.7f, fw - h * 0.3f), h * 0.42f), h * 0.2f, h * 0.2f, p)
        }
    }
}

enum class Ic { FLAME, COIN, SHIELD, HOME, TARGET, LOCK, DOTS, CHECK, STAR, CHEST, CLOSE, SHARE }

/** Icone disegnate a codice, pulite e piatte. */
class IconView(c: Context, var kind: Ic, var color: Int = Color.WHITE, var accent: Int = Color.TRANSPARENT) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    var dimmed = false

    private fun artId(): Int = when (kind) {
        Ic.HOME -> R.drawable.ai_wall
        Ic.TARGET -> R.drawable.ai_target
        Ic.LOCK -> R.drawable.ai_lock
        Ic.DOTS -> R.drawable.ai_dots
        Ic.FLAME -> R.drawable.ai_flame
        Ic.COIN -> R.drawable.ai_coin
        Ic.SHIELD -> R.drawable.ai_shield
        Ic.CHEST -> R.drawable.ai_chest
        Ic.STAR -> R.drawable.ai_star
        else -> 0
    }

    private fun path(s: Float, pts: FloatArray): Path {
        val pa = Path()
        pa.moveTo(pts[0] * s, pts[1] * s)
        var i = 2
        while (i + 5 < pts.size) {
            pa.cubicTo(pts[i] * s, pts[i + 1] * s, pts[i + 2] * s, pts[i + 3] * s, pts[i + 4] * s, pts[i + 5] * s)
            i += 6
        }
        pa.close()
        return pa
    }

    override fun onDraw(cv: Canvas) {
        val s = Math.min(width, height).toFloat()
        val art = artId()
        if (art != 0) {
            val b = ArtCache.get(context, art)
            if (b != null) {
                if (dimmed) {
                    val m = android.graphics.ColorMatrix()
                    m.setSaturation(0f)
                    p.colorFilter = android.graphics.ColorMatrixColorFilter(m)
                    p.alpha = 150
                } else {
                    p.colorFilter = null
                    p.alpha = 255
                }
                val x = (width - s) / 2f
                val y = (height - s) / 2f
                cv.drawBitmap(b, null, RectF(x, y, x + s, y + s), p)
                p.colorFilter = null
                p.alpha = 255
                return
            }
        }
        cv.save()
        cv.translate((width - s) / 2f, (height - s) / 2f)
        p.style = Paint.Style.FILL
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        val acc = if (accent == Color.TRANSPARENT) Color.argb(120, 255, 255, 255) else accent
        when (kind) {
            Ic.FLAME -> {
                p.color = color
                cv.drawPath(path(s, floatArrayOf(0.5f, 0.04f, 0.62f, 0.26f, 0.84f, 0.36f, 0.86f, 0.64f, 0.88f, 0.86f, 0.70f, 0.96f, 0.5f, 0.96f, 0.30f, 0.96f, 0.12f, 0.86f, 0.14f, 0.64f, 0.16f, 0.42f, 0.30f, 0.34f, 0.40f, 0.18f, 0.44f, 0.12f, 0.46f, 0.08f, 0.5f, 0.04f)), p)
                p.color = acc
                cv.drawPath(path(s, floatArrayOf(0.5f, 0.50f, 0.58f, 0.62f, 0.70f, 0.66f, 0.70f, 0.80f, 0.70f, 0.90f, 0.60f, 0.94f, 0.5f, 0.94f, 0.40f, 0.94f, 0.30f, 0.90f, 0.30f, 0.80f, 0.30f, 0.66f, 0.44f, 0.60f, 0.5f, 0.50f)), p)
            }
            Ic.COIN -> {
                p.color = color
                cv.drawCircle(s / 2f, s / 2f, s * 0.46f, p)
                p.color = acc
                val w = s * 0.46f
                val h = s * 0.13f
                val x0 = s * 0.27f
                for (r in 0 until 3) {
                    val y = s * 0.28f + r * (h + s * 0.045f)
                    cv.drawRoundRect(x0, y, x0 + w, y + h, h / 3f, h / 3f, p)
                }
            }
            Ic.SHIELD -> {
                p.color = color
                cv.drawPath(path(s, floatArrayOf(0.5f, 0.04f, 0.65f, 0.14f, 0.78f, 0.18f, 0.9f, 0.18f, 0.9f, 0.5f, 0.9f, 0.5f, 0.9f, 0.5f, 0.9f, 0.75f, 0.7f, 0.9f, 0.5f, 0.97f, 0.3f, 0.9f, 0.1f, 0.75f, 0.1f, 0.5f, 0.1f, 0.5f, 0.1f, 0.5f, 0.1f, 0.18f, 0.22f, 0.18f, 0.35f, 0.14f, 0.5f, 0.04f)), p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.09f
                p.color = Color.WHITE
                val ck = Path()
                ck.moveTo(s * 0.32f, s * 0.5f)
                ck.lineTo(s * 0.45f, s * 0.63f)
                ck.lineTo(s * 0.69f, s * 0.36f)
                cv.drawPath(ck, p)
            }
            Ic.HOME -> {
                // muro di mattoni
                p.color = color
                val r = s * 0.14f
                cv.drawRoundRect(s * 0.08f, s * 0.14f, s * 0.92f, s * 0.86f, r, r, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.055f
                p.color = acc
                cv.drawLine(s * 0.08f, s * 0.38f, s * 0.92f, s * 0.38f, p)
                cv.drawLine(s * 0.08f, s * 0.62f, s * 0.92f, s * 0.62f, p)
                cv.drawLine(s * 0.5f, s * 0.14f, s * 0.5f, s * 0.38f, p)
                cv.drawLine(s * 0.3f, s * 0.38f, s * 0.3f, s * 0.62f, p)
                cv.drawLine(s * 0.7f, s * 0.38f, s * 0.7f, s * 0.62f, p)
                cv.drawLine(s * 0.5f, s * 0.62f, s * 0.5f, s * 0.86f, p)
            }
            Ic.TARGET -> {
                p.color = color
                cv.drawCircle(s / 2f, s / 2f, s * 0.44f, p)
                p.color = acc
                cv.drawCircle(s / 2f, s / 2f, s * 0.31f, p)
                p.color = color
                cv.drawCircle(s / 2f, s / 2f, s * 0.19f, p)
                p.color = acc
                cv.drawCircle(s / 2f, s / 2f, s * 0.07f, p)
            }
            Ic.LOCK -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.1f
                p.color = color
                cv.drawArc(RectF(s * 0.28f, s * 0.1f, s * 0.72f, s * 0.6f), 180f, 180f, false, p)
                cv.drawLine(s * 0.28f, s * 0.35f, s * 0.28f, s * 0.5f, p)
                cv.drawLine(s * 0.72f, s * 0.35f, s * 0.72f, s * 0.5f, p)
                p.style = Paint.Style.FILL
                cv.drawRoundRect(s * 0.16f, s * 0.46f, s * 0.84f, s * 0.9f, s * 0.12f, s * 0.12f, p)
                p.color = acc
                cv.drawCircle(s / 2f, s * 0.66f, s * 0.07f, p)
            }
            Ic.DOTS -> {
                p.color = color
                for (i in 0 until 3) cv.drawCircle(s * (0.22f + 0.28f * i), s / 2f, s * 0.09f, p)
            }
            Ic.CHECK -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.14f
                p.color = color
                val ck = Path()
                ck.moveTo(s * 0.2f, s * 0.54f)
                ck.lineTo(s * 0.42f, s * 0.74f)
                ck.lineTo(s * 0.8f, s * 0.28f)
                cv.drawPath(ck, p)
            }
            Ic.STAR -> {
                p.color = color
                val st = Path()
                for (i in 0 until 10) {
                    val a = -Math.PI / 2 + i * Math.PI / 5
                    val r = if (i % 2 == 0) s * 0.47f else s * 0.2f
                    val x = (s / 2f + Math.cos(a) * r).toFloat()
                    val y = (s * 0.54f + Math.sin(a) * r).toFloat()
                    if (i == 0) st.moveTo(x, y) else st.lineTo(x, y)
                }
                st.close()
                cv.drawPath(st, p)
            }
            Ic.CHEST -> {
                p.color = color
                cv.drawRoundRect(s * 0.1f, s * 0.38f, s * 0.9f, s * 0.88f, s * 0.08f, s * 0.08f, p)
                p.color = acc
                cv.drawRoundRect(s * 0.1f, s * 0.2f, s * 0.9f, s * 0.46f, s * 0.12f, s * 0.12f, p)
                p.color = Color.WHITE
                cv.drawRoundRect(s * 0.42f, s * 0.42f, s * 0.58f, s * 0.64f, s * 0.04f, s * 0.04f, p)
            }
            Ic.CLOSE -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.11f
                p.color = color
                cv.drawLine(s * 0.24f, s * 0.24f, s * 0.76f, s * 0.76f, p)
                cv.drawLine(s * 0.76f, s * 0.24f, s * 0.24f, s * 0.76f, p)
            }
            Ic.SHARE -> {
                p.color = color
                cv.drawCircle(s * 0.25f, s * 0.5f, s * 0.11f, p)
                cv.drawCircle(s * 0.75f, s * 0.24f, s * 0.11f, p)
                cv.drawCircle(s * 0.75f, s * 0.76f, s * 0.11f, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.06f
                cv.drawLine(s * 0.25f, s * 0.5f, s * 0.75f, s * 0.24f, p)
                cv.drawLine(s * 0.25f, s * 0.5f, s * 0.75f, s * 0.76f, p)
            }
        }
        cv.restore()
    }
}

object ArtCache {
    private val map = HashMap<Int, android.graphics.Bitmap>()
    fun get(c: Context, id: Int): android.graphics.Bitmap? {
        map[id]?.let { return it }
        val b = android.graphics.BitmapFactory.decodeResource(c.resources, id) ?: return null
        map[id] = b
        return b
    }
}

/** Immagine disegnata (medaglie, trofei), anche in versione spenta. */
class ArtView(c: Context, private val res: Int, dimmed: Boolean = false) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    init {
        if (dimmed) {
            val m = android.graphics.ColorMatrix()
            m.setSaturation(0f)
            p.colorFilter = android.graphics.ColorMatrixColorFilter(m)
            p.alpha = 130
        }
    }

    override fun onDraw(cv: Canvas) {
        val b = ArtCache.get(context, res) ?: return
        val s = Math.min(width, height).toFloat()
        val x = (width - s) / 2f
        val y = (height - s) / 2f
        cv.drawBitmap(b, null, RectF(x, y, x + s, y + s), p)
    }
}


/** Linee di vento sottili che scorrono lente sullo sfondo: movimento morbido, niente di invadente. */
class WindView(c: Context) : View(c) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val n = 9
    private val ph = FloatArray(n)
    private val yy = FloatArray(n)
    private val sp = FloatArray(n)
    private val ln = FloatArray(n)
    private var last = 0L
    private var running = false

    init {
        val r = java.util.Random(7)
        for (i in 0 until n) {
            ph[i] = r.nextFloat()
            yy[i] = 0.06f + 0.88f * (i + r.nextFloat() * 0.6f) / n
            sp[i] = 0.018f + r.nextFloat() * 0.03f
            ln[i] = 0.35f + r.nextFloat() * 0.35f
        }
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        last = 0L
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        running = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(cv: Canvas) {
        val now = android.os.SystemClock.uptimeMillis()
        val dt = if (last == 0L) 0f else Math.min(64L, now - last) / 1000f
        last = now
        val w = width.toFloat()
        val h = height.toFloat()
        val d = resources.displayMetrics.density
        for (i in 0 until n) {
            ph[i] = (ph[i] + sp[i] * dt) % 1.4f
            val len = w * ln[i]
            val x = w * 1.2f - ph[i] / 1.4f * (w * 1.2f + len * 2f) - 0f
            val y = h * yy[i]
            val a = if (i % 2 == 0) 34 else 22
            paint.strokeWidth = (1.6f + (i % 3) * 0.8f) * d
            paint.shader = LinearGradient(x, y, x + len, y, intArrayOf(Color.argb(0, 63, 169, 245), Color.argb(a, 63, 169, 245), Color.argb(0, 63, 169, 245)), null, Shader.TileMode.CLAMP)
            path.reset()
            path.moveTo(x, y)
            path.cubicTo(x + len * 0.3f, y - 10f * d, x + len * 0.6f, y + 10f * d, x + len, y - 2f * d)
            cv.drawPath(path, paint)
        }
        if (running) postInvalidateOnAnimation()
    }
}

/** Sfondo sfumato con macchie di colore morbide: niente bianco piatto. */
class SoftBg(private val top: Int, private val mid: Int, private val bot: Int, private val a: Int, private val b: Int) : android.graphics.drawable.Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(cv: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 0f || h <= 0f) return
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h, intArrayOf(top, mid, bot), floatArrayOf(0f, 0.5f, 1f), android.graphics.Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        blob(cv, w * 0.95f, h * 0.12f, w * 0.75f, a)
        blob(cv, w * 0.02f, h * 0.55f, w * 0.7f, b)
        blob(cv, w * 0.85f, h * 0.95f, w * 0.8f, a)
        p.shader = null
    }

    private fun blob(cv: Canvas, x: Float, y: Float, r: Float, col: Int) {
        p.shader = android.graphics.RadialGradient(x, y, r, col, Color.argb(0, Color.red(col), Color.green(col), Color.blue(col)), android.graphics.Shader.TileMode.CLAMP)
        cv.drawCircle(x, y, r, p)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
    @Suppress("DEPRECATION")
    override fun getOpacity(): Int = android.graphics.PixelFormat.OPAQUE
}
