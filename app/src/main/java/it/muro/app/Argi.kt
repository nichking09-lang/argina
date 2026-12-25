package it.muro.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.MotionEvent
import android.view.View

/** Immagini di Argi impacchettate negli asset (un file per gruppo, per tenere pochi file). */
object Art {
    private val data = HashMap<String, ByteArray>()
    private val index = HashMap<String, HashMap<String, IntArray>>()
    private val cache = object : LruCache<String, Bitmap>(64 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    @Synchronized
    private fun load(c: Context, file: String) {
        if (data.containsKey(file)) return
        val b = c.assets.open("argi2/$file.bin").use { it.readBytes() }
        val bb = java.nio.ByteBuffer.wrap(b)
        val n = bb.int
        val m = HashMap<String, IntArray>()
        for (i in 0 until n) {
            val l = bb.short.toInt() and 0xFFFF
            val nm = String(b, bb.position(), l, Charsets.UTF_8)
            bb.position(bb.position() + l)
            val len = bb.int
            m[nm] = intArrayOf(bb.position(), len)
            bb.position(bb.position() + len)
        }
        data[file] = b
        index[file] = m
    }

    @Synchronized
    fun get(c: Context, file: String, name: String): Bitmap? {
        val key = "$file/$name"
        cache.get(key)?.let { return it }
        return try {
            load(c, file)
            val e = index[file]?.get(name) ?: return null
            val bm = BitmapFactory.decodeByteArray(data[file], e[0], e[1]) ?: return null
            cache.put(key, bm)
            bm
        } catch (e: Exception) {
            null
        }
    }

    fun face(c: Context, n: String) = get(c, "face", n)
    fun pose(c: Context, n: String) = get(c, "poses", n)
}

enum class Expr { NEUTRAL, HAPPY, JOY, PROUD, SLEEPY, SLEEP, WORRIED, SAD, IRRITATED, ANGRY, FURIOUS, SURPRISED, SHY, SUSPICIOUS, FIRE }

object Argi {
    private class Face(val eye: String, val pupils: Boolean, val brow: String, val mouth: String, val cheeks: String, val fx: Array<String> = emptyArray())

    private fun face(e: Expr): Face = when (e) {
        Expr.NEUTRAL, Expr.FIRE -> Face("aperto", true, "neutre", "sorriso", "normali")
        Expr.HAPPY -> Face("aperto", true, "neutre", "felice", "normali")
        Expr.JOY -> Face("felice", false, "alzate", "felice", "arrossate")
        Expr.PROUD -> Face("aperto", true, "alzate", "sorriso", "normali")
        Expr.SLEEPY -> Face("semichiuso", true, "neutre", "sbadiglio", "normali")
        Expr.SLEEP -> Face("sonno", false, "neutre", "o", "normali")
        Expr.WORRIED -> Face("aperto", true, "preoccupate", "ondulata", "normali", arrayOf("sudore"))
        Expr.SAD -> Face("aperto", true, "tristi", "triste", "normali", arrayOf("lacrima"))
        Expr.IRRITATED -> Face("stretto", true, "irritate", "ondulata", "normali")
        Expr.ANGRY -> Face("stretto", true, "arrabbiate", "serrata", "normali")
        Expr.FURIOUS -> Face("stretto", true, "arrabbiate", "denti", "arrossate", arrayOf("vena", "fumo"))
        Expr.SURPRISED -> Face("enorme", true, "alzate", "o", "normali")
        Expr.SHY -> Face("aperto", true, "neutre", "sorriso", "arrossate")
        Expr.SUSPICIOUS -> Face("stretto", true, "irritate", "serrata", "normali")
    }

    /** L'espressione di Argi adesso: dipende da serie, ora e da quante sessioni di feed hai tentato oggi. */
    fun exprNow(c: Context): Expr {
        val m = Mascot.moodNow(c)
        if (m == Mood.FIRE) return Expr.FIRE
        if (Gates.armed(c)) {
            val s = Stats.today(c)
            if (s >= 6) return Expr.FURIOUS
            if (s >= 4) return Expr.ANGRY
            if (s >= 2) return Expr.IRRITATED
        }
        return when (m) {
            Mood.SLEEPY -> Expr.SLEEPY
            Mood.WORRIED -> Expr.WORRIED
            Mood.PROUD -> Expr.PROUD
            else -> Expr.HAPPY
        }
    }

    /** Immagine ferma dell'espressione (widget, schermata di attesa). */
    fun still(c: Context, e: Expr): Bitmap? = when (e) {
        Expr.FIRE -> Art.pose(c, "p23")
        Expr.SLEEPY -> Art.pose(c, "e_assonnata")
        Expr.SLEEP -> Art.pose(c, "e_dorme")
        Expr.WORRIED -> Art.pose(c, "e_preoccupata")
        Expr.SAD -> Art.pose(c, "e_triste")
        Expr.IRRITATED -> Art.pose(c, "e_irritata")
        Expr.ANGRY -> Art.pose(c, "e_arrabbiata")
        Expr.FURIOUS -> Art.pose(c, "e_furiosa")
        Expr.SURPRISED -> Art.pose(c, "e_stupita")
        Expr.SHY -> Art.pose(c, "e_timida")
        Expr.SUSPICIOUS -> Art.pose(c, "e_sospettosa")
        Expr.PROUD -> Art.pose(c, "e_orgogliosa")
        Expr.JOY -> Art.pose(c, "e_felice")
        Expr.NEUTRAL -> Art.pose(c, "e_neutra")
        else -> Art.pose(c, "e_contenta")
    }

    fun eyeOf(e: Expr): String = face(e).eye
    fun pupilsOf(e: Expr): Boolean = face(e).pupils

    fun draw(c: Context, cv: Canvas, e: Expr, eyeName: String, pupils: Boolean, px: Float, py: Float, p: Paint, atop: Paint, tmp: Bitmap?) {
        val f = face(e)
        val body = Art.face(c, "CORPO-SENZA-FACCIA") ?: return
        cv.drawBitmap(body, 0f, 0f, p)
        Art.face(c, "guance-" + f.cheeks)?.let { cv.drawBitmap(it, 0f, 0f, p) }
        for (side in arrayOf("sx", "dx")) {
            val eye = Art.face(c, "$eyeName-$side") ?: continue
            val pu = if (pupils) Art.face(c, "pupilla-$side") else null
            if (pu != null) {
                // strato isolato: la pupilla resta dentro la forma dell'occhio (vale anche con l'accelerazione hardware)
                val sc = cv.saveLayer(0f, 0f, body.width.toFloat(), body.height.toFloat(), null)
                cv.drawBitmap(eye, 0f, 0f, p)
                cv.drawBitmap(pu, 15f * px * (body.width / 512f), 11f * py * (body.width / 512f), atop)
                cv.restoreToCount(sc)
            } else {
                cv.drawBitmap(eye, 0f, 0f, p)
            }
        }
        Art.face(c, "sopracciglia-" + f.brow)?.let { cv.drawBitmap(it, 0f, 0f, p) }
        Art.face(c, "bocca-" + f.mouth)?.let { cv.drawBitmap(it, 0f, 0f, p) }
        for (x in f.fx) Art.face(c, x)?.let { cv.drawBitmap(it, 0f, 0f, p) }
    }
}

/**
 * Argi nell'app: resta ferma. Sbatte le palpebre, guarda in giro e segue il dito con gli occhi;
 * l'espressione cambia secondo la situazione.
 */
class ArgiView(private val ctx: Context) : View(ctx) {
    var expr: Expr = Expr.NEUTRAL
        set(v) {
            if (field != v) {
                field = v
                invalidate()
            }
        }
    private var flashE: Expr? = null
    private var blink = 0
    private var px = 0f
    private var py = 0f
    private var touching = false
    private val h = Handler(Looper.getMainLooper())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val atop = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var tmp: Bitmap? = null
    private var anim: android.animation.ValueAnimator? = null

    init {
        atop.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    }

    private val look = object : Runnable {
        override fun run() {
            if (!touching) {
                moveTo((Math.random() * 2 - 1).toFloat(), (Math.random() * 1.2 - 0.6).toFloat())
            }
            h.postDelayed(this, 1500L + (Math.random() * 2400).toLong())
        }
    }

    private val blinker = object : Runnable {
        override fun run() {
            val e = current()
            if (e != Expr.FIRE && (Argi.eyeOf(e) == "aperto" || Argi.eyeOf(e) == "enorme")) {
                blink = 1
                invalidate()
                h.postDelayed({ blink = 2; invalidate() }, 70L)
                h.postDelayed({ blink = 1; invalidate() }, 150L)
                h.postDelayed({ blink = 0; invalidate() }, 220L)
            }
            h.postDelayed(this, 2200L + (Math.random() * 3200).toLong())
        }
    }

    private fun current(): Expr = flashE ?: expr

    private fun moveTo(tx: Float, ty: Float) {
        anim?.cancel()
        val sx = px
        val sy = py
        val a = android.animation.ValueAnimator.ofFloat(0f, 1f)
        a.duration = 240L
        a.addUpdateListener {
            val f = it.animatedValue as Float
            px = sx + (tx - sx) * f
            py = sy + (ty - sy) * f
            invalidate()
        }
        anim = a
        a.start()
    }

    private val clear = Runnable {
        flashE = null
        invalidate()
    }

    /** Reazione breve: espressione temporanea e un piccolo saltello. */
    fun flash(e: Expr, ms: Long) {
        flashE = e
        invalidate()
        animate().cancel()
        animate().scaleY(0.94f).scaleX(1.04f).setDuration(90L).withEndAction {
            animate().scaleY(1f).scaleX(1f).setDuration(260L)
                .setInterpolator(android.view.animation.OvershootInterpolator(3f)).start()
        }.start()
        h.removeCallbacks(clear)
        h.postDelayed(clear, ms)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        h.postDelayed(look, 900L)
        h.postDelayed(blinker, 1800L)
    }

    override fun onDetachedFromWindow() {
        h.removeCallbacksAndMessages(null)
        anim?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, hh: Int, ow: Int, oh: Int) {
        pivotX = w / 2f
        pivotY = hh.toFloat()
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                touching = true
                val s = Math.min(width, height).toFloat()
                px = Math.max(-1f, Math.min(1f, (ev.x - width / 2f) / (s * 0.5f)))
                py = Math.max(-1f, Math.min(1f, (ev.y - (height - s * 0.6f)) / (s * 0.5f)))
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                touching = false
                flash(Expr.JOY, 1300L)
                moveTo(0f, 0f)
            }
            MotionEvent.ACTION_CANCEL -> touching = false
        }
        return true
    }

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(cv: Canvas) {
        val e = current()
        val s = Math.min(width, height).toFloat()
        // ombra morbida a terra sotto Argi
        val sw = s * 0.34f
        val scx = width / 2f
        val scy = height - s * 0.045f
        shadowPaint.shader = RadialGradient(scx, scy, sw, Color.argb(64, 20, 50, 90), Color.argb(0, 20, 50, 90), Shader.TileMode.CLAMP)
        cv.save()
        cv.translate(0f, scy)
        cv.scale(1f, 0.16f)
        cv.translate(0f, -scy)
        cv.drawCircle(scx, scy, sw, shadowPaint)
        cv.restore()
        cv.save()
        cv.translate((width - s) / 2f, height - s)
        if (expr == Expr.FIRE) {
            val b = Art.pose(ctx, if (flashE != null) "p25" else "p23")
            if (b != null) cv.drawBitmap(b, null, RectF(0f, 0f, s, s), paint)
        } else {
            val body = Art.face(ctx, "CORPO-SENZA-FACCIA")
            if (body != null) {
                val k = s / body.width
                cv.scale(k, k)
                var tb = tmp
                if (tb == null || tb.width != body.width) { tb = Bitmap.createBitmap(body.width, body.height, Bitmap.Config.ARGB_8888); tmp = tb }
                val eyeName = when (blink) {
                    1 -> "semichiuso"
                    2 -> "sonno"
                    else -> Argi.eyeOf(e)
                }
                Argi.draw(ctx, cv, e, eyeName, Argi.pupilsOf(e) && blink != 2, px, py, paint, atop, tb)
            }
        }
        cv.restore()
    }
}
