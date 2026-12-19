package it.muro.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import android.view.animation.LinearInterpolator

enum class Mood { HAPPY, PROUD, SLEEPY, WORRIED }

/** "Argi", la mascotte azzurra di Argina: una piccola creatura-muretto. Disegnata a mano nel codice. */
object Mascot {
    private val body1 = Color.parseColor("#6FD6FF")
    private val body2 = Color.parseColor("#2F80ED")
    private val dark = Color.parseColor("#1B4FA8")
    private val ink = Color.parseColor("#0B2545")
    private val belly = Color.parseColor("#E8F6FF")
    private val brick = Color.parseColor("#9CCBF5")
    private val cheek = Color.argb(110, 255, 140, 170)

    fun moodNow(c: Context): Mood {
        if (!Gates.armed(c)) return Mood.HAPPY
        val n = Streak.current(c)
        val hr = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        return when {
            n == 0 -> Mood.WORRIED
            hr < 6 || hr >= 23 -> Mood.SLEEPY
            n >= 7 -> Mood.PROUD
            else -> Mood.HAPPY
        }
    }

    fun render(px: Int, mood: Mood): Bitmap {
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        paint(Canvas(b), px.toFloat(), mood, false, 0f)
        return b
    }

    private fun arm(cv: Canvas, p: Paint, s: Float, left: Boolean, up: Boolean) {
        p.style = Paint.Style.FILL
        p.color = body2
        cv.save()
        if (left) {
            cv.rotate(if (up) -60f else 35f, 0.13f * s, 0.60f * s)
            cv.drawOval(RectF(0.03f * s, 0.56f * s, 0.19f * s, 0.65f * s), p)
        } else {
            cv.rotate(if (up) 60f else -35f, 0.87f * s, 0.60f * s)
            cv.drawOval(RectF(0.81f * s, 0.56f * s, 0.97f * s, 0.65f * s), p)
        }
        cv.restore()
    }

    private fun sparkle(cv: Canvas, p: Paint, cx: Float, cy: Float, r: Float) {
        val path = Path()
        path.moveTo(cx, cy - r)
        path.quadTo(cx, cy, cx + r, cy)
        path.quadTo(cx, cy, cx, cy + r)
        path.quadTo(cx, cy, cx - r, cy)
        path.quadTo(cx, cy, cx, cy - r)
        p.style = Paint.Style.FILL
        p.color = Color.parseColor("#FFD84D")
        cv.drawPath(path, p)
    }

    fun paint(cv: Canvas, s: Float, mood: Mood, blink: Boolean, bounce: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        cv.save()
        cv.translate(0f, bounce * s)

        // ombra
        p.style = Paint.Style.FILL
        p.color = Color.argb(40, 11, 37, 69)
        cv.drawOval(RectF(0.22f * s, 0.93f * s, 0.78f * s, 0.99f * s), p)

        // piedini
        p.color = dark
        cv.drawOval(RectF(0.26f * s, 0.86f * s, 0.47f * s, 0.96f * s), p)
        cv.drawOval(RectF(0.53f * s, 0.86f * s, 0.74f * s, 0.96f * s), p)

        // braccia
        val up = mood == Mood.PROUD
        arm(cv, p, s, true, up)
        arm(cv, p, s, false, up)

        // corpo
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0.2f * s, 0f, 0.95f * s, body1, body2, Shader.TileMode.CLAMP)
        cv.drawOval(RectF(0.10f * s, 0.20f * s, 0.90f * s, 0.92f * s), p)
        p.shader = null

        // ciuffo
        p.color = body1
        cv.drawCircle(0.42f * s, 0.21f * s, 0.06f * s, p)
        cv.drawCircle(0.50f * s, 0.16f * s, 0.07f * s, p)
        cv.drawCircle(0.58f * s, 0.21f * s, 0.06f * s, p)

        // pancia a mattoncini
        val bp = Path()
        bp.addOval(RectF(0.28f * s, 0.56f * s, 0.72f * s, 0.89f * s), Path.Direction.CW)
        cv.save()
        cv.clipPath(bp)
        p.color = belly
        cv.drawRect(0f, 0f, s, s, p)
        p.color = brick
        p.style = Paint.Style.STROKE
        p.strokeWidth = 0.014f * s
        val ys = floatArrayOf(0.64f, 0.72f, 0.80f)
        for (y in ys) cv.drawLine(0.28f * s, y * s, 0.72f * s, y * s, p)
        cv.drawLine(0.42f * s, 0.56f * s, 0.42f * s, 0.64f * s, p)
        cv.drawLine(0.58f * s, 0.56f * s, 0.58f * s, 0.64f * s, p)
        cv.drawLine(0.35f * s, 0.64f * s, 0.35f * s, 0.72f * s, p)
        cv.drawLine(0.50f * s, 0.64f * s, 0.50f * s, 0.72f * s, p)
        cv.drawLine(0.65f * s, 0.64f * s, 0.65f * s, 0.72f * s, p)
        cv.drawLine(0.42f * s, 0.72f * s, 0.42f * s, 0.80f * s, p)
        cv.drawLine(0.58f * s, 0.72f * s, 0.58f * s, 0.80f * s, p)
        cv.drawLine(0.35f * s, 0.80f * s, 0.35f * s, 0.89f * s, p)
        cv.drawLine(0.50f * s, 0.80f * s, 0.50f * s, 0.89f * s, p)
        cv.drawLine(0.65f * s, 0.80f * s, 0.65f * s, 0.89f * s, p)
        cv.restore()

        // guance
        p.style = Paint.Style.FILL
        p.color = cheek
        cv.drawCircle(0.25f * s, 0.54f * s, 0.045f * s, p)
        cv.drawCircle(0.75f * s, 0.54f * s, 0.045f * s, p)

        // occhi
        val ex = floatArrayOf(0.37f, 0.63f)
        val ey = 0.43f
        val closed = blink || mood == Mood.SLEEPY
        for (x in ex) {
            val cx = x * s
            val cy = ey * s
            if (mood == Mood.PROUD) {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 0.025f * s
                p.strokeCap = Paint.Cap.ROUND
                p.color = ink
                cv.drawArc(RectF(cx - 0.07f * s, cy - 0.04f * s, cx + 0.07f * s, cy + 0.06f * s), 200f, 140f, false, p)
            } else if (closed) {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 0.025f * s
                p.strokeCap = Paint.Cap.ROUND
                p.color = ink
                cv.drawArc(RectF(cx - 0.07f * s, cy - 0.05f * s, cx + 0.07f * s, cy + 0.05f * s), 20f, 140f, false, p)
            } else {
                p.style = Paint.Style.FILL
                p.color = Color.WHITE
                cv.drawCircle(cx, cy, 0.09f * s, p)
                p.color = ink
                cv.drawCircle(cx, cy + 0.012f * s, 0.05f * s, p)
                p.color = Color.WHITE
                cv.drawCircle(cx + 0.018f * s, cy - 0.012f * s, 0.016f * s, p)
            }
        }
        if (mood == Mood.WORRIED) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = 0.02f * s
            p.strokeCap = Paint.Cap.ROUND
            p.color = ink
            cv.drawLine(0.29f * s, 0.30f * s, 0.43f * s, 0.34f * s, p)
            cv.drawLine(0.71f * s, 0.30f * s, 0.57f * s, 0.34f * s, p)
        }

        // bocca
        when (mood) {
            Mood.PROUD -> {
                p.style = Paint.Style.FILL
                p.color = ink
                cv.drawArc(RectF(0.42f * s, 0.50f * s, 0.58f * s, 0.63f * s), 0f, 180f, true, p)
            }
            Mood.WORRIED -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 0.02f * s
                p.strokeCap = Paint.Cap.ROUND
                p.color = ink
                cv.drawArc(RectF(0.44f * s, 0.56f * s, 0.56f * s, 0.63f * s), 200f, 140f, false, p)
            }
            Mood.SLEEPY -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 0.02f * s
                p.strokeCap = Paint.Cap.ROUND
                p.color = ink
                cv.drawLine(0.46f * s, 0.57f * s, 0.54f * s, 0.57f * s, p)
            }
            else -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 0.022f * s
                p.strokeCap = Paint.Cap.ROUND
                p.color = ink
                cv.drawArc(RectF(0.43f * s, 0.49f * s, 0.57f * s, 0.61f * s), 20f, 140f, false, p)
            }
        }

        if (mood == Mood.PROUD) {
            sparkle(cv, p, 0.10f * s, 0.16f * s, 0.07f * s)
            sparkle(cv, p, 0.90f * s, 0.12f * s, 0.09f * s)
            sparkle(cv, p, 0.82f * s, 0.30f * s, 0.045f * s)
        }
        if (mood == Mood.SLEEPY) {
            p.style = Paint.Style.FILL
            p.color = dark
            p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            p.textSize = 0.16f * s
            cv.drawText("z", 0.80f * s, 0.20f * s, p)
            p.textSize = 0.11f * s
            cv.drawText("z", 0.90f * s, 0.10f * s, p)
        }
        cv.restore()
    }
}

/** Mascotte animata: respira e ogni tanto sbatte le palpebre. */
class MascotView(c: Context) : View(c) {
    var mood: Mood = Mood.HAPPY
        set(v) {
            if (field != v) {
                field = v
                invalidate()
            }
        }
    private var t = 0f
    private var anim: ValueAnimator? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 3200L
        a.repeatCount = ValueAnimator.INFINITE
        a.interpolator = LinearInterpolator()
        a.addUpdateListener {
            t = it.animatedValue as Float
            invalidate()
        }
        a.start()
        anim = a
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        anim = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val s = Math.min(width, height).toFloat()
        if (s <= 0f) return
        canvas.save()
        canvas.translate((width - s) / 2f, (height - s) / 2f)
        val bounce = (Math.sin(t * 2.0 * Math.PI) * 0.012).toFloat()
        Mascot.paint(canvas, s, mood, t > 0.90f && t < 0.95f, bounce)
        canvas.restore()
    }
}
