package it.muro.app

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Rect
import android.graphics.Shader
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup

/** Pensieri del giorno: leggerli vale punti, e a forza di leggerli restano. */
object Thoughts {
    private val keys = arrayOf(
        "Il tempo che non regali ai feed è tempo che torna a te.",
        "Ogni giorno pulito è un mattone in più nel tuo muro.",
        "Non devi essere perfetto. Devi solo tornare domani.",
        "Il feed non finisce mai. La tua giornata sì. Scegli tu.",
        "Cinque minuti di scroll sembrano pochi. Fanno una vita.",
        "Oggi qualcuno ti sta aspettando fuori dallo schermo.",
        "La noia è l'inizio di un'idea. Lasciala arrivare.",
        "La tua serie non è un numero: è una promessa mantenuta.",
        "Le abitudini si costruiscono nei giorni difficili.",
        "Quando senti l'impulso, respira. Dura meno di un minuto.",
        "Meno rumore, più te.",
        "Ogni stop di Argina è una scelta che hai già fatto per te.",
        "Hai già vinto contro l'impulso tante volte. Anche oggi.",
        "Il tuo tempo vale più dei like di un estraneo."
    )

    fun today(c: Context): String {
        val day = java.time.LocalDate.now().toEpochDay()
        return L.t(keys[(day % keys.size).toInt()])
    }

    fun read(c: Context): Boolean = Store.l(c, "th_day", -1L) == java.time.LocalDate.now().toEpochDay()

    fun claim(c: Context): Boolean {
        if (read(c)) return false
        Store.setL(c, "th_day", java.time.LocalDate.now().toEpochDay())
        Game.earn(c, 5)
        return true
    }
}

/** Quadrante a ghiera: si ruota il pomello e si sceglie quanto durera' il blocco. */
class DialView(ctx: Context, private val textColor: Int) : View(ctx) {
    private val steps = intArrayOf(10, 15, 20, 30, 45, 60, 90, 120, 180, 240, 360, 480, 720, 1440)
    private var idx = 5
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rf = RectF()
    private val d = ctx.resources.displayMetrics.density

    val minutes: Int get() = steps[idx]

    companion object {
        fun label(m: Int): String = if (m < 60) "$m min" else if (m % 60 == 0) "${m / 60} h" else "${m / 60} h ${m % 60} min"
    }

    private fun setFrom(x: Float, y: Float) {
        val dx = x - width / 2f
        val dy = y - height / 2f
        var a = Math.toDegrees(Math.atan2(dx.toDouble(), (-dy).toDouble()))
        if (a < 0) a += 360.0
        var n = Math.round(a / 360.0 * (steps.size - 1)).toInt()
        if (n < 0) n = 0
        if (n > steps.size - 1) n = steps.size - 1
        if (Math.abs(n - idx) > 7) n = if (idx > 6) steps.size - 1 else 0
        if (n != idx) {
            idx = n
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            invalidate()
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                setFrom(e.x, e.y)
            }
        }
        return true
    }

    override fun onDraw(cv: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = Math.min(width, height) / 2f - 26f * d
        val frac = idx.toFloat() / (steps.size - 1)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = 18f * d
        p.color = Color.argb(46, 128, 140, 160)
        rf.set(cx - r, cy - r, cx + r, cy + r)
        cv.drawArc(rf, 0f, 360f, false, p)
        p.color = Color.parseColor("#3FA9F5")
        if (frac > 0f) cv.drawArc(rf, -90f, frac * 360f, false, p)
        p.style = Paint.Style.FILL
        for (i in steps.indices) {
            val a = Math.toRadians(-90.0 + i * 360.0 / (steps.size - 1))
            p.color = if (i <= idx) Color.parseColor("#1E6FB8") else Color.argb(90, 128, 140, 160)
            cv.drawCircle(cx + Math.cos(a).toFloat() * (r - 22f * d), cy + Math.sin(a).toFloat() * (r - 22f * d), 2.4f * d, p)
        }
        val ka = Math.toRadians(-90.0 + frac * 360.0)
        val kx = cx + Math.cos(ka).toFloat() * r
        val ky = cy + Math.sin(ka).toFloat() * r
        p.color = Color.argb(60, 0, 20, 50)
        cv.drawCircle(kx, ky + 3f * d, 17f * d, p)
        p.color = Color.WHITE
        cv.drawCircle(kx, ky, 16f * d, p)
        p.color = Color.parseColor("#3FA9F5")
        cv.drawCircle(kx, ky, 8f * d, p)
        p.textAlign = Paint.Align.CENTER
        p.typeface = Kit.bold(context)
        p.color = textColor
        p.textSize = 40f * d
        cv.drawText(label(minutes), cx, cy + 10f * d, p)
        p.typeface = Kit.medium(context)
        p.textSize = 14f * d
        p.color = Color.argb(170, Color.red(textColor), Color.green(textColor), Color.blue(textColor))
        val end = java.util.Calendar.getInstance()
        end.add(java.util.Calendar.MINUTE, minutes)
        val hh = end.get(java.util.Calendar.HOUR_OF_DAY)
        val mm = end.get(java.util.Calendar.MINUTE)
        cv.drawText(L.f("fino alle %s", String.format("%02d:%02d", hh, mm)), cx, cy + 38f * d, p)
    }
}

/** Il forziere: grande davanti a tutto, trema, si apre, esce la luce e salta fuori il premio. */
object ChestFx {
    fun show(a: Activity, prizeRes: Int, line1: String, line2: String, onDone: () -> Unit) {
        val host = a.findViewById<ViewGroup>(android.R.id.content)
        val v = ChestView(a, prizeRes, line1, line2) { vw ->
            host.removeView(vw)
            onDone()
        }
        host.addView(v, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }
}

class ChestView(ctx: Context, prizeRes: Int, private val l1: String, private val l2: String, private val done: (View) -> Unit) : View(ctx) {
    private class Bit(var x: Float, var y: Float, var vx: Float, var vy: Float, var rot: Float, var vr: Float, val col: Int, val sz: Float)

    private val d = ctx.resources.displayMetrics.density
    private val t0 = SystemClock.uptimeMillis()
    private val chest = ArtCache.get(ctx, R.drawable.ic_launcher)
    private val prize = ArtCache.get(ctx, prizeRes)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bits = ArrayList<Bit>()
    private var burst = false
    private var lastT = 0f
    private val tri = Path()
    private val rf = RectF()
    private val src = Rect()

    init {
        isClickable = true
        setOnClickListener {
            if ((SystemClock.uptimeMillis() - t0) > 4000L) done(this)
        }
    }

    private fun ease(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    /** I 10 mattoni bianchi del logo (coordinate sul logo 432x432): x0, y0, x1, y1. */
    private val wall = arrayOf(
        floatArrayOf(81f, 111f, 208f, 152f), floatArrayOf(223f, 111f, 350f, 152f),
        floatArrayOf(81f, 167f, 144f, 208f), floatArrayOf(159f, 167f, 272f, 208f), floatArrayOf(287f, 167f, 350f, 208f),
        floatArrayOf(81f, 223f, 208f, 265f), floatArrayOf(223f, 223f, 350f, 265f),
        floatArrayOf(81f, 280f, 144f, 321f), floatArrayOf(159f, 280f, 272f, 321f), floatArrayOf(287f, 280f, 350f, 321f)
    )
    private val wallRow = intArrayOf(0, 0, 1, 1, 1, 2, 2, 3, 3, 3)
    private val tileP = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun back(x: Float): Float {
        val c = x.coerceIn(0f, 1f) - 1f
        return c * c * (2.6f * c + 1.6f) + 1f
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = (SystemClock.uptimeMillis() - t0) / 1000f
        val dt = Math.min(0.05f, t - lastT)
        lastT = t
        p.style = Paint.Style.FILL
        p.shader = null
        p.color = Color.argb((Math.min(1f, t * 3f) * 225).toInt(), 6, 16, 34)
        cv.drawRect(0f, 0f, w, h, p)

        val s = Math.min(w * 0.84f, h * 0.42f)
        val cx = w / 2f
        val cy = h * 0.52f
        val opened = ease((t - 1.9f) / 0.95f)

        // raggi di luce dietro
        if (opened > 0f) {
            val rot = t * 22f
            cv.save()
            cv.rotate(rot, cx, cy - s * 0.1f)
            p.color = Color.argb((90 * opened).toInt(), 255, 214, 90)
            for (k in 0 until 12) {
                val a1 = Math.toRadians(k * 30.0)
                val a2 = Math.toRadians(k * 30.0 + 11.0)
                tri.reset()
                tri.moveTo(cx, cy - s * 0.1f)
                tri.lineTo(cx + Math.cos(a1).toFloat() * h, cy - s * 0.1f + Math.sin(a1).toFloat() * h)
                tri.lineTo(cx + Math.cos(a2).toFloat() * h, cy - s * 0.1f + Math.sin(a2).toFloat() * h)
                tri.close()
                cv.drawPath(tri, p)
            }
            cv.restore()
            p.shader = RadialGradient(cx, cy - s * 0.1f, s * (0.4f + opened * 0.9f), intArrayOf(Color.argb((230 * opened).toInt(), 255, 236, 150), Color.argb((120 * opened).toInt(), 255, 180, 60), Color.argb(0, 255, 150, 0)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            cv.drawCircle(cx, cy - s * 0.1f, s * 1.4f, p)
            p.shader = null
        }

        // scintille mentre trema
        if (t > 0.9f && t < 2.3f) {
            for (k in 0 until 10) {
                val ph = t * 3f + k * 0.63f
                val a = k * 0.628f + t
                val rr = s * (0.5f + 0.18f * Math.sin(ph.toDouble()).toFloat())
                p.color = Color.argb(180, 255, 235, 140)
                cv.drawCircle(cx + Math.cos(a.toDouble()).toFloat() * rr, cy + Math.sin(a.toDouble()).toFloat() * rr * 0.6f, (2f + (k % 3)) * d, p)
            }
        }

        val pulse = if (t > 1.9f) 0.05f * Math.sin(((t - 1.9f) * 9f).toDouble()).toFloat() * (1f - ease((t - 1.9f) / 0.8f)) else 0f
        val sc = if (t < 0.6f) 0.15f + 0.85f * back(t / 0.6f) else 1f + pulse
        val shake = if (t in 0.9f..1.9f) Math.sin(t * 46.0).toFloat() * (1.5f + (t - 0.9f) * 6f) else 0f
        val bmp = chest
        val zoom = 1f + 0.55f * ease((t - 2.1f) / 1.5f)
        if (bmp != null) {
            val bw = bmp.width
            val bh = bmp.height
            cv.save()
            cv.translate(cx, cy)
            cv.rotate(shake)
            cv.scale(sc * zoom, sc * zoom)
            val rad = s * 0.2f
            // interno luminoso dietro la porta
            rf.set(-s / 2f, -s / 2f, s / 2f, s / 2f)
            p.shader = RadialGradient(0f, 0f, s * 0.62f, intArrayOf(Color.rgb(255, 250, 210), Color.rgb(255, 205, 70), Color.rgb(170, 80, 10)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            cv.drawRoundRect(rf, rad, rad, p)
            p.shader = null
            // la piastra blu del logo svanisce mentre i mattoni bianchi si aprono
            val u0 = s / 432f
            val tileA = 1f - ease((t - 2.05f) / 0.8f)
            if (tileA > 0.01f) {
                tileP.shader = LinearGradient(-s / 2f, -s / 2f, s / 2f, s / 2f, Color.parseColor("#5BC8F5"), Color.parseColor("#1F4BA8"), Shader.TileMode.CLAMP)
                tileP.alpha = (255 * tileA).toInt()
                rf.set(-s / 2f, -s / 2f, s / 2f, s / 2f)
                cv.drawRoundRect(rf, rad, rad, tileP)
                tileP.shader = null
            }
            // i mattoni bianchi: prima si allentano, poi scorrono verso l'esterno, riga dopo riga
            val loose = ease((t - 1.1f) / 0.7f)
            for (i in wall.indices) {
                val b = wall[i]
                val row = wallRow[i]
                val cxb = ((b[0] + b[2]) / 2f - 216f) * u0
                val cyb = ((b[1] + b[3]) / 2f - 216f) * u0
                val midBrick = (i == 3 || i == 8)
                val side = if (midBrick) 0f else if (cxb < 0f) -1f else 1f
                val delay = 0.07f * row + (if (i % 2 == 0) 0f else 0.04f)
                val u = ease(((t - 1.9f) / 1.3f - delay) / 0.55f)
                if (u >= 0.995f) continue
                cv.save()
                var tx = cxb + side * u * s * 1.05f
                var ty = cyb
                if (midBrick) ty += (if (i == 3) -1f else 1f) * u * s * 0.9f
                if (u == 0f) {
                    tx += Math.sin((t * 40f + i * 2f).toDouble()).toFloat() * loose * 1.2f * d
                }
                cv.translate(tx, ty)
                cv.rotate((if (side == 0f) (if (i == 3) -6f else 6f) else side * 9f) * u)
                val hw = (b[2] - b[0]) * u0 / 2f
                val hh = (b[3] - b[1]) * u0 / 2f
                val r = 10f * u0
                // ombra
                tileP.color = Color.argb((70 * u).toInt(), 10, 20, 40)
                rf.set(-hw + 2f * d, -hh + 5f * d, hw + 2f * d, hh + 5f * d)
                cv.drawRoundRect(rf, r, r, tileP)
                tileP.shader = LinearGradient(0f, -hh, 0f, hh, Color.WHITE, Color.rgb(222, 232, 245), Shader.TileMode.CLAMP)
                tileP.alpha = (255 * (1f - u * u * u)).toInt()
                rf.set(-hw, -hh, hw, hh)
                cv.drawRoundRect(rf, r, r, tileP)
                tileP.shader = null
                cv.restore()
            }
            tileP.alpha = 255
            // il premio esce dalla luce e ti viene incontro
            val pz = prize
            if (pz != null && t > 2.3f) {
                val u = ease((t - 2.3f) / 1.1f)
                val ps = s * (0.10f + 0.62f * back((t - 2.3f) / 1.0f))
                val py = -u * s * 0.06f + Math.sin(t * 3.0).toFloat() * s * 0.015f * u
                p.shader = RadialGradient(0f, py, ps * 0.9f, Color.argb((200 * u).toInt(), 255, 245, 190), Color.argb(0, 255, 220, 100), Shader.TileMode.CLAMP)
                cv.drawCircle(0f, py, ps * 0.9f, p)
                p.shader = null
                cv.save()
                cv.rotate(Math.sin(t * 2.0).toFloat() * 5f * u, 0f, py)
                rf.set(-ps / 2f, py - ps / 2f, ps / 2f, py + ps / 2f)
                cv.drawBitmap(pz, null, rf, p)
                cv.restore()
            }
            cv.restore()
        }

        // coriandoli
        if (t >= 2.6f && !burst) {
            burst = true
            val r = java.util.Random(11)
            val cols = intArrayOf(Color.parseColor("#FFC83D"), Color.parseColor("#FF6B6B"), Color.parseColor("#3FA9F5"), Color.parseColor("#2BD9A0"), Color.WHITE, Color.parseColor("#B58CFF"))
            for (i in 0 until 70) {
                bits.add(Bit(cx, cy - s * 0.2f, (r.nextFloat() - 0.5f) * 780f * d, -(260f + r.nextFloat() * 760f) * d, r.nextFloat() * 360f, (r.nextFloat() - 0.5f) * 720f, cols[i % cols.size], (4f + r.nextFloat() * 6f) * d))
            }
        }
        for (b in bits) {
            b.vy += 1100f * d * dt
            b.x += b.vx * dt
            b.y += b.vy * dt
            b.rot += b.vr * dt
            cv.save()
            cv.rotate(b.rot, b.x, b.y)
            p.color = b.col
            cv.drawRect(b.x - b.sz / 2f, b.y - b.sz / 4f, b.x + b.sz / 2f, b.y + b.sz / 4f, p)
            cv.restore()
        }

        // testi
        if (t > 2.9f) {
            val u = back((t - 2.9f) / 0.5f)
            p.textAlign = Paint.Align.CENTER
            p.typeface = Kit.bold(context)
            p.color = Color.WHITE
            p.textSize = 36f * d * u
            cv.drawText(l1, cx, cy + s * 0.78f, p)
            p.typeface = Kit.medium(context)
            p.color = Color.argb(220, 255, 255, 255)
            p.textSize = 15f * d * u
            cv.drawText(l2, cx, cy + s * 0.78f + 30f * d, p)
        }
        if (t > 3.5f) {
            p.textAlign = Paint.Align.CENTER
            p.typeface = Kit.medium(context)
            p.textSize = 13f * d
            p.color = Color.argb((120 + 100 * Math.sin(t * 4.0)).toInt().coerceIn(40, 255), 255, 255, 255)
            cv.drawText(L.t("Tocca per continuare"), cx, h - 64f * d, p)
        }
        postInvalidateOnAnimation()
    }
}
