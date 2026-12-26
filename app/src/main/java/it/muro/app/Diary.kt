package it.muro.app

import android.app.Activity
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.OpenableColumns
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.time.LocalDate
import java.util.Locale

/** Quaderno personale: una pagina per giorno. */
object Diary {
    private fun key(day: Long) = "nt_$day"
    fun get(c: Context, day: Long): String = Store.s(c, key(day))
    fun set(c: Context, day: Long, t: String) = Store.setS(c, key(day), t)
    fun append(c: Context, day: Long, t: String) {
        val o = get(c, day)
        set(c, day, if (o.isEmpty()) t else o + "\n" + t)
    }
    fun has(c: Context, day: Long) = get(c, day).isNotBlank()

    fun count(c: Context): Int {
        var n = 0
        val today = LocalDate.now().toEpochDay()
        for (k in 0 until 400) if (has(c, today - k)) n++
        return n
    }

    /** Salva la pagina; se e' oggi e non e' ancora stata premiata guadagni punti. Restituisce i punti dati. */
    fun save(c: Context, day: Long, t: String): Int {
        set(c, day, t.trim())
        if (day == LocalDate.now().toEpochDay() && t.trim().length >= 8 && Store.l(c, "ntp_day", -1L) != day) {
            Store.setL(c, "ntp_day", day)
            Game.earn(c, 15)
            return 15
        }
        return 0
    }
}

internal fun artFont(c: Context, bold: Boolean): Typeface = try {
    c.resources.getFont(if (bold) R.font.poppins_bold else R.font.poppins_medium)
} catch (e: Exception) {
    Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
}

internal fun ease3(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

internal fun dayLabel(day: Long, withYear: Boolean): String {
    val d = LocalDate.ofEpochDay(day)
    val dow = d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale(L.lang))
    val mo = d.month.getDisplayName(java.time.format.TextStyle.FULL, Locale(L.lang))
    return dow.replaceFirstChar { it.uppercase() } + " " + d.dayOfMonth + " " + mo + (if (withYear) " " + d.year else "")
}

// ------------------------------------------------------------------ tempo risparmiato (scheda grande)

class SavedHero(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val t0 = SystemClock.uptimeMillis()
    private val fb = artFont(ctx, true)
    private val fm = artFont(ctx, false)

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), (250 * d).toInt())
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = (SystemClock.uptimeMillis() - t0) / 1000f
        val k = ease3(t / 1.3f)
        val clip = Path()
        clip.addRoundRect(RectF(0f, 0f, w, h), 26 * d, 26 * d, Path.Direction.CW)
        cv.clipPath(clip)
        p.shader = LinearGradient(0f, 0f, w, h, intArrayOf(Color.parseColor("#0B6E6B"), Color.parseColor("#1FA3C9"), Color.parseColor("#2D6CDF")), null, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        p.shader = RadialGradient(w * 0.85f, h * 0.2f, w * 0.6f, Color.argb(120, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        p.shader = RadialGradient(w * 0.05f, h * 1.0f, w * 0.7f, Color.argb(110, 43, 217, 160), Color.argb(0, 43, 217, 160), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        p.shader = null
        val art = ArtPack.get(context, "pose_hourglass_01")
        if (art != null) {
            val ah = h * 0.78f
            val aw = ah * art.width / art.height
            val bob = Math.sin(t * 1.8).toFloat() * 3 * d
            cv.drawBitmap(art, null, RectF(w - aw - 6 * d, h - ah - 6 * d + bob, w - 6 * d, h - 6 * d + bob), p)
        }
        val x0 = 20 * d
        p.typeface = fm
        p.color = Color.argb(230, 255, 255, 255)
        p.textSize = 14 * d
        cv.drawText(L.t("Tempo risparmiato"), x0, 34 * d, p)
        val total = Stats.minutesTotal(context)
        p.typeface = fb
        p.color = Color.WHITE
        p.textSize = 46 * d
        p.setShadowLayer(10 * d, 0f, 3 * d, Color.argb(90, 0, 40, 80))
        val txt = Stats.hours((total * k).toInt())
        val maxW = w * 0.62f
        val wd = p.measureText(txt)
        if (wd > maxW) p.textSize = p.textSize * maxW / wd
        cv.drawText(txt, x0, 88 * d, p)
        p.clearShadowLayer()
        p.typeface = fm
        p.textSize = 12.5f * d
        p.color = Color.argb(230, 255, 255, 255)
        cv.drawText(L.f("da quando hai Argina · %d giorni", Stats.daysSinceInstall(context)), x0, 112 * d, p)

        // formula: prima - oggi
        val b = Stats.baseline(context)
        val today = Stats.minutesToday(context)
        val bx = x0
        val by = 126 * d
        val rr = RectF(bx, by, w - 20 * d, by + 34 * d)
        p.color = Color.argb(60, 255, 255, 255)
        cv.drawRoundRect(rr, 14 * d, 14 * d, p)
        p.color = Color.WHITE
        p.typeface = fb
        p.textSize = 12.5f * d
        val f = L.f("Prima %s al giorno  ·  oggi +%s", Stats.hours(b), Stats.hours(today))
        val fw = p.measureText(f)
        if (fw > rr.width() - 20 * d) p.textSize = p.textSize * (rr.width() - 20 * d) / fw
        cv.drawText(f, bx + 12 * d, by + 22 * d, p)

        // ultimi 7 giorni
        val baseDay = LocalDate.now().toEpochDay()
        val maxV = Math.max(b, 30).toFloat()
        val barW = (w - 40 * d) / 7f
        for (i in 6 downTo 0) {
            val day = baseDay - i
            val v = Stats.savedOn(context, day)
            val x = 20 * d + (6 - i) * barW
            val bh = Math.max(4 * d, 40 * d * (v / maxV).coerceIn(0f, 1f) * k)
            p.color = if (i == 0) Color.parseColor("#FFE27A") else Color.argb(170, 255, 255, 255)
            val br = RectF(x + barW * 0.22f, h - 24 * d - bh, x + barW * 0.78f, h - 24 * d)
            cv.drawRoundRect(br, 5 * d, 5 * d, p)
            p.typeface = fm
            p.textSize = 10 * d
            p.color = Color.argb(210, 255, 255, 255)
            val l = LocalDate.ofEpochDay(day).dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale(L.lang))
            p.textAlign = Paint.Align.CENTER
            cv.drawText(l.uppercase(), x + barW / 2f, h - 8 * d, p)
            p.textAlign = Paint.Align.LEFT
        }
        if (k < 1f) postInvalidateOnAnimation()
    }
}

// ------------------------------------------------------------------ pagina del fuoco

class GloryView(ctx: Context, private val n: Int) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val t0 = SystemClock.uptimeMillis()
    private val fb = artFont(ctx, true)
    private val fm = artFont(ctx, false)
    private val fire = n >= 5
    private val rnd = java.util.Random(99)
    private val ex = FloatArray(46) { rnd.nextFloat() }
    private val ey = FloatArray(46) { rnd.nextFloat() }
    private val es = FloatArray(46) { 0.05f + rnd.nextFloat() * 0.12f }
    private val ez = FloatArray(46) { 1.5f + rnd.nextFloat() * 4f }
    private val rf = RectF()

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), (470 * d).toInt())
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        postInvalidateOnAnimation()
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = (SystemClock.uptimeMillis() - t0) / 1000f
        val cols = if (fire) intArrayOf(Color.parseColor("#1E0603"), Color.parseColor("#6B1A05"), Color.parseColor("#F2701A")) else intArrayOf(Color.parseColor("#050E24"), Color.parseColor("#12365C"), Color.parseColor("#2B8BE0"))
        cv.drawRect(0f, 0f, w, h, p.also { it.shader = LinearGradient(0f, 0f, 0f, h, cols, floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP) })
        val pulse = 1f + 0.06f * Math.sin(t * 2.2).toFloat()
        val gx = w / 2f
        val gy = h * 0.46f
        // alone luminoso gigante
        p.shader = RadialGradient(gx, gy, w * 0.95f * pulse, intArrayOf(if (fire) Color.argb(235, 255, 214, 90) else Color.argb(200, 170, 225, 255), if (fire) Color.argb(150, 255, 110, 20) else Color.argb(110, 60, 150, 255), Color.argb(0, 255, 90, 0)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        p.shader = null
        // raggi che girano piano
        cv.save()
        cv.rotate(t * 7f, gx, gy)
        p.color = Color.argb(if (fire) 34 else 26, 255, 235, 170)
        val tri = Path()
        for (k in 0 until 14) {
            val a1 = Math.toRadians(k * 360.0 / 14)
            val a2 = Math.toRadians(k * 360.0 / 14 + 9.0)
            tri.reset()
            tri.moveTo(gx, gy)
            tri.lineTo(gx + Math.cos(a1).toFloat() * h * 1.4f, gy + Math.sin(a1).toFloat() * h * 1.4f)
            tri.lineTo(gx + Math.cos(a2).toFloat() * h * 1.4f, gy + Math.sin(a2).toFloat() * h * 1.4f)
            tri.close()
            cv.drawPath(tri, p)
        }
        cv.restore()
        // fiamma gigante sfumata dietro
        val fl = ArtCache.get(context, R.drawable.ai_flame)
        if (fl != null) {
            val fh = h * 0.95f * pulse
            val fw = fh * fl.width / fl.height
            p.alpha = if (fire) 70 else 40
            cv.drawBitmap(fl, null, RectF(gx - fw / 2f, h * 0.98f - fh, gx + fw / 2f, h * 0.98f), p)
            p.alpha = 255
        }
        // braci che salgono
        val em = ArtPack.get(context, "ember_01")
        for (i in ex.indices) {
            val prog = ((t * es[i] + ey[i]) % 1f)
            val x = ex[i] * w + Math.sin((t * 1.3f + ez[i]).toDouble()).toFloat() * 14 * d
            val y = h * (1.05f - prog * 1.15f)
            val a = (Math.sin(prog * Math.PI).toFloat() * (if (fire) 230 else 160)).toInt()
            val r = ez[i] * d
            p.color = Color.argb(a, 255, if (fire) 190 else 230, if (fire) 70 else 255)
            cv.drawCircle(x, y, r, p)
            p.color = Color.argb(a / 4, 255, 160, 40)
            cv.drawCircle(x, y, r * 3f, p)
        }
        if (em != null) {
            // qualche brace grande, vera
            for (i in 0 until 5) {
                val prog = ((t * 0.06f + i * 0.2f) % 1f)
                val s = (16 + i * 4) * d
                p.alpha = (Math.sin(prog * Math.PI).toFloat() * 255).toInt()
                rf.set(w * (0.12f + i * 0.19f) - s, h * (1f - prog) - s, w * (0.12f + i * 0.19f) + s, h * (1f - prog) + s)
                cv.drawBitmap(em, null, rf, p)
            }
            p.alpha = 255
        }
        // Argi
        val pose = if (n >= 30) "crown" else if (n >= 14) "gold" else if (n >= 5) "flame" else if (n >= 1) "thumb" else "wave"
        val art = ArtPack.get(context, "pose_" + pose + "_01")
        if (art != null) {
            val ah = h * 0.50f
            val aw = ah * art.width / art.height
            val enter = ease3(t / 0.9f)
            val bob = Math.sin(t * 2.0).toFloat() * 4 * d
            val yb = h * 0.80f + (1f - enter) * 80 * d
            p.alpha = (255 * enter).toInt()
            cv.drawBitmap(art, null, RectF(w * 0.5f - aw / 2f - w * 0.0f, yb - ah + bob, w * 0.5f + aw / 2f, yb + bob), p)
            p.alpha = 255
        }
        // numero gigante
        p.typeface = fb
        p.textAlign = Paint.Align.CENTER
        val cnt = (n * ease3(t / 1.1f)).toInt()
        p.textSize = 120 * d
        p.setShadowLayer(26 * d, 0f, 0f, Color.argb(220, 255, 140, 20))
        p.color = Color.WHITE
        cv.drawText(cnt.toString(), gx, h * 0.30f, p)
        p.clearShadowLayer()
        p.typeface = fm
        p.textSize = 17 * d
        p.color = Color.argb(240, 255, 255, 255)
        cv.drawText(if (n == 1) L.t("giorno senza scroll") else L.t("giorni senza scroll"), gx, h * 0.30f + 28 * d, p)
        // prossimo traguardo
        val nx = Streak.steps.firstOrNull { n < it }
        if (nx != null) {
            val bw = w - 56 * d
            val bx = 28 * d
            val by = h - 46 * d
            p.color = Color.argb(70, 0, 0, 0)
            cv.drawRoundRect(RectF(bx, by, bx + bw, by + 14 * d), 7 * d, 7 * d, p)
            p.shader = LinearGradient(bx, 0f, bx + bw, 0f, Color.parseColor("#FFE27A"), Color.parseColor("#FF8A1F"), Shader.TileMode.CLAMP)
            cv.drawRoundRect(RectF(bx, by, bx + bw * (n.toFloat() / nx) * ease3(t / 1.2f), by + 14 * d), 7 * d, 7 * d, p)
            p.shader = null
            p.textSize = 13 * d
            p.typeface = fb
            p.color = Color.WHITE
            cv.drawText(L.f("Prossimo traguardo: %d giorni · mancano %d", nx, nx - n), gx, by - 10 * d, p)
        }
        p.textAlign = Paint.Align.LEFT
        postInvalidateOnAnimation()
    }
}

// ------------------------------------------------------------------ quaderno

private class LinedEdit(ctx: Context) : EditText(ctx) {
    private val lp = Paint().also { it.color = Color.parseColor("#BFD3EA"); it.strokeWidth = 2f }

    override fun onDraw(cv: Canvas) {
        val lh = lineHeight
        var y = (paddingTop + lh).toFloat() + 6f
        while (y < height) {
            cv.drawLine(0f, y, width.toFloat(), y, lp)
            y += lh
        }
        super.onDraw(cv)
    }
}

private class CalView(ctx: Context, var ym: java.time.YearMonth, var sel: Long, val onPick: (Long) -> Unit, val onMonth: (Int) -> Unit) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val hand = Typeface.create("cursive", Typeface.NORMAL)
    private val ink = Color.parseColor("#2B3A67")
    private val head = 56 * d
    private val cellH = 52 * d

    override fun onMeasure(w: Int, h: Int) {
        val rows = ((ym.atDay(1).dayOfWeek.value - 1) + ym.lengthOfMonth() + 6) / 7
        setMeasuredDimension(MeasureSpec.getSize(w), (head + rows * cellH + 8 * d).toInt())
    }

    private fun wobble(cv: Canvas, cx: Float, cy: Float, r: Float, seed: Int, col: Int) {
        val path = Path()
        val rnd = java.util.Random(seed.toLong())
        for (i in 0..24) {
            val a = i / 24.0 * Math.PI * 2.0 + 0.4
            val rr = r * (1f + (rnd.nextFloat() - 0.5f) * 0.12f) + i * 0.12f * d
            val x = cx + Math.cos(a).toFloat() * rr * 1.05f
            val y = cy + Math.sin(a).toFloat() * rr * 0.85f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.2f * d
        p.color = col
        cv.drawPath(path, p)
        p.style = Paint.Style.FILL
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val cw = w / 7f
        p.typeface = hand
        p.textAlign = Paint.Align.CENTER
        p.color = ink
        p.textSize = 26 * d
        val mo = ym.month.getDisplayName(java.time.format.TextStyle.FULL, Locale(L.lang))
        cv.drawText(mo.replaceFirstChar { it.uppercase() } + " " + ym.year, w / 2f, 32 * d, p)
        p.textSize = 30 * d
        cv.drawText("‹", 22 * d, 33 * d, p)
        cv.drawText("›", w - 22 * d, 33 * d, p)
        p.textSize = 15 * d
        p.color = Color.parseColor("#7C8DB5")
        for (i in 0 until 7) {
            val l = java.time.DayOfWeek.of(i + 1).getDisplayName(java.time.format.TextStyle.NARROW, Locale(L.lang))
            cv.drawText(l.uppercase(), cw * i + cw / 2f, head - 6 * d, p)
        }
        val first = ym.atDay(1).dayOfWeek.value - 1
        val today = LocalDate.now().toEpochDay()
        val clean = Streak.days(context)
        val fl = ArtCache.get(context, R.drawable.ai_flame)
        for (dd in 1..ym.lengthOfMonth()) {
            val idx = first + dd - 1
            val cx = cw * (idx % 7) + cw / 2f
            val cy = head + cellH * (idx / 7) + cellH / 2f
            val day = ym.atDay(dd).toEpochDay()
            if (day == sel) {
                p.color = Color.argb(150, 255, 226, 90)
                cv.drawRoundRect(RectF(cx - cw * 0.42f, cy - 20 * d, cx + cw * 0.42f, cy + 16 * d), 6 * d, 6 * d, p)
            }
            p.typeface = hand
            p.textSize = 22 * d
            p.color = if (day > today) Color.parseColor("#B7C3DB") else ink
            cv.drawText(dd.toString(), cx, cy + 3 * d, p)
            if (day == today) {
                p.color = Color.parseColor("#2D6CDF")
                cv.drawRect(cx - 13 * d, cy + 7 * d, cx + 13 * d, cy + 9 * d, p)
            }
            if (Diary.has(context, day)) wobble(cv, cx, cy - 4 * d, 17 * d, dd * 7 + ym.monthValue, Color.parseColor("#E5484D"))
            if (clean.contains(day) && fl != null) {
                val s = 15 * d
                cv.drawBitmap(fl, null, RectF(cx - s / 2f, cy + 11 * d, cx + s / 2f, cy + 11 * d + s), p)
            }
        }
        p.textAlign = Paint.Align.LEFT
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action != MotionEvent.ACTION_UP) return true
        val w = width.toFloat()
        if (e.y < head - 14 * d) {
            if (e.x < w * 0.25f) onMonth(-1) else if (e.x > w * 0.75f) onMonth(1)
            return true
        }
        val col = (e.x / (w / 7f)).toInt().coerceIn(0, 6)
        val row = ((e.y - head) / cellH).toInt()
        if (row < 0) return true
        val idx = row * 7 + col - (ym.atDay(1).dayOfWeek.value - 1)
        if (idx in 0 until ym.lengthOfMonth()) {
            sel = ym.atDay(idx + 1).toEpochDay()
            onPick(sel)
            invalidate()
        }
        return true
    }
}

class NotebookActivity : Activity() {
    private lateinit var col: LinearLayout
    private var ym = java.time.YearMonth.now()
    private var sel = LocalDate.now().toEpochDay()
    private val hand = Typeface.create("cursive", Typeface.NORMAL)
    private val ink = Color.parseColor("#2B3A67")

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(L.wrap(newBase))
    }

    private fun dp(v: Int) = Kit.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L.init(this)
        window.statusBarColor = Color.parseColor("#FFF6DC")
        window.navigationBarColor = Color.parseColor("#FFF6DC")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val root = FrameLayout(this)
        root.background = object : android.graphics.drawable.Drawable() {
            val q = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun draw(cv: Canvas) {
                val w = bounds.width().toFloat()
                val h = bounds.height().toFloat()
                q.shader = LinearGradient(0f, 0f, 0f, h, Color.parseColor("#FFF8E6"), Color.parseColor("#FFEFC9"), Shader.TileMode.CLAMP)
                cv.drawRect(0f, 0f, w, h, q)
                q.shader = null
                q.color = Color.argb(120, 229, 72, 77)
                cv.drawRect(dp(44).toFloat(), 0f, dp(44).toFloat() + 2f * this@NotebookActivity.resources.displayMetrics.density, h, q)
                q.color = Color.argb(60, 120, 100, 60)
                var y = dp(70).toFloat()
                while (y < h) {
                    cv.drawCircle(dp(14).toFloat(), y, dp(6).toFloat(), q)
                    y += dp(110)
                }
            }
            override fun setAlpha(alpha: Int) {}
            override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
            @Suppress("DEPRECATION")
            override fun getOpacity(): Int = android.graphics.PixelFormat.OPAQUE
        }
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(58), dp(16), dp(18), dp(40))
        sv.addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(sv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val back = TextView(this)
        back.text = "‹"
        back.textSize = 34f
        back.setTextColor(ink)
        back.typeface = hand
        back.setPadding(dp(14), dp(2), dp(14), dp(6))
        back.setOnClickListener { finish() }
        root.addView(back, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START))
        root.fitsSystemWindows = true
        setContentView(root)
        build()
    }

    private fun ht(s: String, sp: Float, color: Int = ink): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = sp
        t.setTextColor(color)
        t.typeface = hand
        return t
    }

    private fun build() {
        col.removeAllViews()
        val title = ht(L.t("Il mio quaderno"), 34f)
        title.setPadding(0, dp(8), 0, dp(2))
        col.addView(title)
        col.addView(ht(L.t("Ogni giorno scrivi cosa hai fatto invece di scrollare."), 17f, Color.parseColor("#5A6B96")))
        val cal = CalView(this, ym, sel, { d -> sel = d; buildPage() }, { m -> ym = ym.plusMonths(m.toLong()); build() })
        col.addView(cal, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(10) })
        val page = LinearLayout(this)
        page.orientation = LinearLayout.VERTICAL
        page.tag = "page"
        col.addView(page, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(14) })
        buildPage()
    }

    private fun buildPage() {
        val page = col.findViewWithTag<LinearLayout>("page") ?: return
        page.removeAllViews()
        page.addView(ht(dayLabel(sel, true), 27f))
        val saved = Stats.savedOn(this, sel)
        val line = if (saved > 0) L.f("Quel giorno hai risparmiato circa %s.", Stats.hours(saved)) else L.t("Questa pagina è ancora bianca.")
        page.addView(ht(line, 18f, Color.parseColor("#E5484D")))
        page.addView(ht(L.t("Cosa hai fatto in quel tempo?"), 19f).also { it.setPadding(0, dp(10), 0, dp(2)) })
        val et = LinedEdit(this)
        et.setText(Diary.get(this, sel))
        et.typeface = hand
        et.textSize = 21f
        et.setTextColor(ink)
        et.setBackgroundColor(Color.TRANSPARENT)
        et.setPadding(0, dp(4), 0, dp(4))
        et.gravity = Gravity.TOP
        et.minLines = 7
        et.setLineSpacing(0f, 1.25f)
        et.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        et.hint = L.t("Ho letto, ho camminato, ho chiamato…")
        et.setHintTextColor(Color.parseColor("#A9B6D3"))
        page.addView(et, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val b = Kit.button(this, L.t("Segna sul quaderno"), Kit.Style.PRIMARY) {
            val pts = Diary.save(this, sel, et.text.toString())
            Toast.makeText(this, if (pts > 0) L.f("Scritto! +%d punti", pts) else L.t("Scritto!"), Toast.LENGTH_SHORT).show()
            build()
        }
        page.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(12) })
        if (sel == LocalDate.now().toEpochDay() && Store.l(this, "ntp_day", -1L) != sel) {
            page.addView(ht(L.t("Scrivere oggi vale 15 punti."), 16f, Color.parseColor("#5A6B96")).also { it.setPadding(0, dp(8), 0, 0) })
        }
    }
}

// ------------------------------------------------------------------ immagini da condividere

class ShareProvider : ContentProvider() {
    override fun onCreate() = true
    private fun f(uri: Uri): File = File(File(context!!.cacheDir, "share"), uri.lastPathSegment ?: "argina.png")
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(f(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    override fun getType(uri: Uri): String = "image/png"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor {
        val c = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE))
        c.addRow(arrayOf<Any>(f(uri).name, f(uri).length()))
        return c
    }
    override fun insert(uri: Uri, v: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int = 0
}

object ShareCard {
    private fun cover(cv: Canvas, b: Bitmap, w: Float, h: Float) {
        val sc = Math.max(w / b.width, h / b.height)
        val sw = w / sc
        val sh = h / sc
        val l = (b.width - sw) / 2f
        val t = (b.height - sh) / 2f
        cv.drawBitmap(b, Rect(l.toInt(), t.toInt(), (l + sw).toInt(), (t + sh).toInt()), RectF(0f, 0f, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
    }

    /** Umore e occasione: posa, sfondo, titolo e sottotitolo. */
    private fun mood(c: Context, kind: String): Array<String> {
        val n = Streak.current(c)
        val best = Streak.best(c)
        return when (kind) {
            "saved" -> {
                val m = Stats.minutesTotal(c)
                if (m >= 1440) arrayOf("treasure", "bg_golden", L.t("Un giorno intero"), L.t("riconquistato dagli schermi"))
                else arrayOf("hourglass", "bg_teal", L.t("Tempo mio"), L.t("e non lo regalo ai feed"))
            }
            "wrapped" -> arrayOf(if (n >= 14) "crown" else "celebrate", "bg_lavender", L.t("Il mio anno con Argina"), L.t("meno scroll, più vita"))
            else -> when {
                n > 0 && Streak.steps.contains(n) -> arrayOf("celebrate", "bg_golden", L.t("Traguardo raggiunto!"), L.f("%d giorni di fila", n))
                n >= 7 && n >= best -> arrayOf("crown", "bg_golden", L.t("Record personale"), L.f("%d giorni di fila", n))
                n >= 30 -> arrayOf("crown", "bg_golden", L.t("Inarrestabile"), L.f("%d giorni di fila", n))
                n >= 14 -> arrayOf("gold", "bg_sunrise", L.t("Una cosa seria"), L.f("%d giorni di fila", n))
                n >= 5 -> arrayOf("flame", "bg_sunrise", L.t("In fiamme"), L.f("%d giorni di fila", n))
                n >= 1 -> arrayOf("thumb", "bg_teal", L.t("Si comincia bene"), L.f("%d giorni di fila", n))
                best >= 7 -> arrayOf("climb", "bg_sunrise", L.t("Si ricomincia"), L.t("cadere fa parte della salita"))
                else -> arrayOf("wave", "bg_cobalt", L.t("Si parte"), L.t("giorno uno"))
            }
        }
    }

    fun make(c: Context, kind: String): Bitmap {
        val W = 1080
        val H = 1920
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val fb = artFont(c, true)
        val fm = artFont(c, false)
        val m = mood(c, kind)
        val bg = ArtPack.get(c, m[1] + "_01")
        if (bg != null) cover(cv, bg, W.toFloat(), H.toFloat()) else cv.drawColor(Color.parseColor("#1FA3C9"))
        p.shader = LinearGradient(0f, 0f, 0f, H.toFloat(), intArrayOf(Color.argb(70, 5, 12, 30), Color.argb(0, 5, 12, 30), Color.argb(200, 5, 12, 30)), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
        p.shader = null
        // logo + nome
        val logo = ArtCache.get(c, R.drawable.ic_launcher)
        if (logo != null) cv.drawBitmap(logo, null, RectF(64f, 70f, 184f, 190f), p)
        p.typeface = fb
        p.textSize = 54f
        p.color = Color.WHITE
        cv.drawText("Argina", 208f, 150f, p)
        // mascotte
        val art = ArtPack.get(c, "pose_" + m[0] + "_01")
        if (art != null) {
            val ah = 880f
            val aw = ah * art.width / art.height
            cv.drawBitmap(art, null, RectF(W / 2f - aw / 2f, 230f, W / 2f + aw / 2f, 230f + ah), p)
        }
        // titolo
        p.textAlign = Paint.Align.CENTER
        p.typeface = fb
        p.setShadowLayer(18f, 0f, 6f, Color.argb(140, 0, 0, 0))
        p.color = Color.WHITE
        p.textSize = 92f
        var tw = p.measureText(m[2])
        if (tw > W - 120) p.textSize = 92f * (W - 120) / tw
        cv.drawText(m[2], W / 2f, 1170f, p)
        p.textSize = 52f
        p.typeface = fm
        tw = p.measureText(m[3])
        if (tw > W - 120) p.textSize = 52f * (W - 120) / tw
        cv.drawText(m[3], W / 2f, 1240f, p)
        p.clearShadowLayer()

        // scheda in basso
        val card = RectF(56f, 1290f, W - 56f, 1780f)
        p.color = Color.argb(225, 255, 255, 255)
        cv.drawRoundRect(card, 44f, 44f, p)
        p.textAlign = Paint.Align.LEFT
        val ink = Color.parseColor("#1F3347")
        if (kind == "streak") {
            val ym = java.time.YearMonth.now()
            p.typeface = fb
            p.textSize = 40f
            p.color = ink
            val mo = ym.month.getDisplayName(java.time.format.TextStyle.FULL, Locale(L.lang))
            cv.drawText(mo.replaceFirstChar { it.uppercase() } + " " + ym.year, card.left + 40f, card.top + 66f, p)
            val clean = Streak.days(c)
            val first = ym.atDay(1).dayOfWeek.value - 1
            val cw = (card.width() - 60f) / 7f
            val fl = ArtCache.get(c, R.drawable.ai_flame)
            val today = LocalDate.now().toEpochDay()
            p.textAlign = Paint.Align.CENTER
            for (dd in 1..ym.lengthOfMonth()) {
                val idx = first + dd - 1
                val cx = card.left + 30f + cw * (idx % 7) + cw / 2f
                val cy = card.top + 130f + (idx / 7) * 62f
                val day = ym.atDay(dd).toEpochDay()
                if (clean.contains(day)) {
                    p.color = Color.parseColor("#FF8A1F")
                    cv.drawCircle(cx, cy, 25f, p)
                    p.color = Color.WHITE
                } else {
                    p.color = if (day > today) Color.parseColor("#C5D0DD") else Color.parseColor("#6F859B")
                }
                p.typeface = fb
                p.textSize = 28f
                cv.drawText(dd.toString(), cx, cy + 10f, p)
                if (day == today && fl != null) cv.drawBitmap(fl, null, RectF(cx - 16f, cy - 56f, cx + 16f, cy - 22f), p)
            }
        } else if (kind == "saved") {
            p.typeface = fb
            p.textAlign = Paint.Align.CENTER
            p.color = Color.parseColor("#0B6E6B")
            p.textSize = 130f
            cv.drawText(Stats.hours(Stats.minutesTotal(c)), W / 2f, card.top + 190f, p)
            p.typeface = fm
            p.textSize = 40f
            p.color = ink
            cv.drawText(L.f("risparmiate in %d giorni", Stats.daysSinceInstall(c)), W / 2f, card.top + 260f, p)
            val base = LocalDate.now().toEpochDay()
            val mx = Math.max(Stats.baseline(c), 30).toFloat()
            for (i in 13 downTo 0) {
                val v = Stats.savedOn(c, base - i)
                val x = card.left + 60f + (13 - i) * ((card.width() - 120f) / 14f)
                val bh = Math.max(8f, 130f * (v / mx).coerceIn(0f, 1f))
                p.color = if (i == 0) Color.parseColor("#FF8A1F") else Color.parseColor("#1FA3C9")
                cv.drawRoundRect(RectF(x, card.bottom - 50f - bh, x + 30f, card.bottom - 50f), 10f, 10f, p)
            }
        } else {
            p.typeface = fb
            val stats = arrayOf(
                arrayOf(Stats.hours(Stats.minutesTotal(c)), L.t("risparmiate")),
                arrayOf(Streak.best(c).toString(), L.t("giorni di record")),
                arrayOf(Stats.total(c).toString(), L.t("scroll fermati")),
                arrayOf(Diary.count(c).toString(), L.t("pagine scritte"))
            )
            for (i in 0 until 4) {
                val cx = card.left + card.width() * (if (i % 2 == 0) 0.27f else 0.73f)
                val cy = card.top + (if (i < 2) 150f else 340f)
                p.textAlign = Paint.Align.CENTER
                p.typeface = fb
                p.color = Color.parseColor("#6A2FD6")
                p.textSize = 68f
                val t = stats[i][0]
                val w = p.measureText(t)
                if (w > 400f) p.textSize = 68f * 400f / w
                cv.drawText(t, cx, cy, p)
                p.typeface = fm
                p.color = ink
                p.textSize = 34f
                cv.drawText(stats[i][1], cx, cy + 50f, p)
            }
        }
        p.textAlign = Paint.Align.CENTER
        p.typeface = fm
        p.textSize = 36f
        p.color = Color.WHITE
        p.setShadowLayer(10f, 0f, 3f, Color.argb(150, 0, 0, 0))
        cv.drawText(L.t("Niente Shorts, niente Reels."), W / 2f, 1850f, p)
        return bmp
    }

    fun share(a: Activity, kind: String) {
        try {
            val dir = File(a.cacheDir, "share")
            dir.mkdirs()
            val f = File(dir, "argina.png")
            f.outputStream().use { make(a, kind).compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = Uri.parse("content://" + a.packageName + ".share/argina.png")
            val i = Intent(Intent.ACTION_SEND)
            i.type = "image/png"
            i.putExtra(Intent.EXTRA_STREAM, uri)
            i.putExtra(Intent.EXTRA_TEXT, L.t("Niente Shorts, niente Reels.") + " #Argina")
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(Intent.createChooser(i, L.t("Condividi")))
        } catch (e: Exception) {
            Toast.makeText(a, L.t("Non riesco a creare l'immagine"), Toast.LENGTH_SHORT).show()
        }
    }

    fun choose(a: Activity) {
        val names = arrayOf(L.t("La mia serie"), L.t("Il tempo risparmiato"), L.t("Il mio anno (Wrapped)"))
        val kinds = arrayOf("streak", "saved", "wrapped")
        android.app.AlertDialog.Builder(a)
            .setTitle(L.t("Cosa vuoi condividere?"))
            .setItems(names) { _, w -> share(a, kinds[w]) }
            .show()
    }
}

// ------------------------------------------------------------------ Wrapped di fine anno

object Wrapped {
    fun target(): LocalDate {
        val t = LocalDate.now()
        val ny = LocalDate.of(t.year, 12, 31)
        return if (t.isAfter(ny)) LocalDate.of(t.year + 1, 12, 31) else ny
    }

    fun daysLeft(): Int = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), target()).toInt()
    fun ready(): Boolean = daysLeft() <= 0
}

private class WrapView(ctx: Context, val act: Activity) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fb = artFont(ctx, true)
    private val fm = artFont(ctx, false)
    private var idx = 0
    private var t0 = SystemClock.uptimeMillis()
    private val total = 7
    private val SLIDE = 5200L
    private val bgs = arrayOf("bg_lavender", "bg_sunrise", "bg_teal", "bg_night", "bg_golden", "bg_rose", "bg_cobalt")
    private val rf = RectF()

    private fun go(i: Int) {
        if (i < 0) return
        if (i >= total) {
            act.finish()
            return
        }
        idx = i
        t0 = SystemClock.uptimeMillis()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) {
            if (idx == total - 1 && e.y > height * 0.66f && e.y < height * 0.80f) {
                ShareCard.share(act, "wrapped")
            } else if (e.x < width * 0.3f) go(idx - 1) else go(idx + 1)
        }
        return true
    }

    private fun txt(cv: Canvas, s: String, x: Float, y: Float, size: Float, bold: Boolean, color: Int, maxW: Float) {
        p.typeface = if (bold) fb else fm
        p.textSize = size
        p.color = color
        val w = p.measureText(s)
        if (w > maxW) p.textSize = size * maxW / w
        cv.drawText(s, x, y, p)
    }

    override fun onDraw(cv: Canvas) {
        val c = context
        val w = width.toFloat()
        val h = height.toFloat()
        val now = SystemClock.uptimeMillis()
        val t = (now - t0) / 1000f
        if (now - t0 > SLIDE && idx < total - 1) go(idx + 1)
        val bg = ArtPack.get(c, bgs[idx] + "_01")
        if (bg != null) {
            val sc = Math.max(w / bg.width, h / bg.height) * (1f + 0.05f * t / 5f)
            val sw = w / sc
            val sh = h / sc
            val l = (bg.width - sw) / 2f
            val tp = (bg.height - sh) / 2f
            cv.drawBitmap(bg, Rect(l.toInt(), tp.toInt(), (l + sw).toInt(), (tp + sh).toInt()), RectF(0f, 0f, w, h), p)
        } else cv.drawColor(Color.parseColor("#2D1B69"))
        p.shader = LinearGradient(0f, 0f, 0f, h, Color.argb(90, 5, 8, 30), Color.argb(190, 5, 8, 30), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        p.shader = null
        // barre in alto
        for (i in 0 until total) {
            val bw = (w - 32 * d) / total
            val x = 16 * d + i * bw
            p.color = Color.argb(80, 255, 255, 255)
            cv.drawRoundRect(RectF(x + 2 * d, 44 * d, x + bw - 2 * d, 47 * d), 2 * d, 2 * d, p)
            val f = if (i < idx) 1f else if (i == idx) (now - t0).toFloat() / SLIDE else 0f
            p.color = Color.WHITE
            cv.drawRoundRect(RectF(x + 2 * d, 44 * d, x + 2 * d + (bw - 4 * d) * f.coerceIn(0f, 1f), 47 * d), 2 * d, 2 * d, p)
        }
        p.textAlign = Paint.Align.CENTER
        val cx = w / 2f
        val k = ease3(t / 0.9f)
        val mins = Stats.minutesTotal(c)
        val year = LocalDate.now().year
        var pose = "wave"
        var small = ""
        var big = ""
        var cap1 = ""
        var cap2 = ""
        when (idx) {
            0 -> { pose = "wave"; small = L.t("Argina Wrapped"); big = year.toString(); cap1 = L.t("Il tuo anno senza scroll."); cap2 = L.t("Tocca per cominciare") }
            1 -> { pose = "hourglass"; small = L.t("Hai risparmiato"); big = Stats.hours((mins * k).toInt()); cap1 = L.f("Sono circa %d giornate intere.", mins / 1440); cap2 = L.f("O %d film guardati davvero.", mins / 110) }
            2 -> { pose = "flame"; small = L.t("La tua serie migliore"); big = (Streak.best(c) * k).toInt().toString(); cap1 = L.t("giorni di fila"); cap2 = L.f("Giorni puliti in tutto: %d", Streak.days(c).size) }
            3 -> { pose = "shield"; small = L.t("Argina ti ha fermato"); big = (Stats.total(c) * k).toInt().toString(); cap1 = L.t("volte"); cap2 = L.t("Ogni volta hai scelto tu.") }
            4 -> { pose = "treasure"; small = L.t("Punti guadagnati"); big = (Game.pts(c) * k).toInt().toString(); cap1 = L.f("Livello %d", Game.level(c)); cap2 = Game.title(Game.level(c)) }
            5 -> { pose = "happy"; small = L.t("Il tuo quaderno"); big = (Diary.count(c) * k).toInt().toString(); cap1 = L.t("pagine scritte"); cap2 = L.t("Questo è ciò che hai fatto invece.") }
            else -> {
                val b = Streak.best(c)
                val title = if (b >= 100) L.t("Il Muro") else if (b >= 30) L.t("La Fiamma") else if (b >= 14) L.t("Lo Scalatore") else if (b >= 7) L.t("Il Costruttore") else L.t("L'Esploratore")
                pose = if (b >= 30) "crown" else "celebrate"
                small = L.t("Quest'anno sei stato")
                big = title
                cap1 = if (Wrapped.ready()) L.t("Grazie per esserci stato.") else L.f("Anteprima · il definitivo arriva tra %d giorni", Wrapped.daysLeft())
                cap2 = L.t("Condividi il tuo anno")
            }
        }
        val art = ArtPack.get(c, "pose_" + pose + "_01")
        if (art != null) {
            val ah = h * 0.34f
            val aw = ah * art.width / art.height
            val yb = h * 0.84f + (1f - k) * 120 * d + Math.sin(t * 2.0).toFloat() * 5 * d
            p.alpha = (255 * k).toInt()
            rf.set(cx - aw / 2f, yb - ah, cx + aw / 2f, yb)
            cv.drawBitmap(art, null, rf, p)
            p.alpha = 255
        }
        p.setShadowLayer(16 * d, 0f, 4 * d, Color.argb(150, 0, 0, 0))
        txt(cv, small, cx, h * 0.17f, 22 * d, false, Color.argb((255 * k).toInt(), 255, 255, 255), w - 48 * d)
        txt(cv, big, cx, h * 0.29f, 70 * d, true, Color.WHITE, w - 48 * d)
        p.clearShadowLayer()
        txt(cv, cap1, cx, h * 0.355f, 21 * d, true, Color.argb((255 * k).toInt(), 255, 240, 190), w - 48 * d)
        txt(cv, cap2, cx, h * 0.395f, 16 * d, false, Color.argb((230 * k).toInt(), 255, 255, 255), w - 48 * d)
        if (idx == total - 1) {
            val r = RectF(cx - 130 * d, h * 0.69f, cx + 130 * d, h * 0.69f + 54 * d)
            p.color = Color.WHITE
            cv.drawRoundRect(r, 27 * d, 27 * d, p)
            txt(cv, L.t("Condividi"), cx, r.centerY() + 7 * d, 18 * d, true, Color.parseColor("#6A2FD6"), 200 * d)
        }
        p.textAlign = Paint.Align.LEFT
        postInvalidateOnAnimation()
    }
}

class WrappedActivity : Activity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(L.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L.init(this)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        setContentView(WrapView(this, this))
    }
}

// ------------------------------------------------------------------ il tuo cervello

object Brain {
    /** (nome, giorni per arrivarci, colore, descrizione) */
    val parts = arrayOf(
        arrayOf("Sonno e calma", "21", "#5AA9FF", "Meno schermo prima di dormire, risvegli più tranquilli."),
        arrayOf("Umore", "30", "#FF8FB1", "Meno confronti continui, più giornate leggere."),
        arrayOf("Motivazione", "45", "#FFC83D", "Le cose normali tornano a dare soddisfazione."),
        arrayOf("Concentrazione", "60", "#2BD9A0", "Resti più a lungo su una cosa sola."),
        arrayOf("Memoria", "90", "#B58CFF", "Ricordi di più di ciò che vivi, non solo di ciò che scorri."),
        arrayOf("Pazienza", "120", "#FF8A1F", "La noia non fa più paura: diventa spazio per le idee.")
    )

    fun p(days: Int, i: Int): Float = (days.toFloat() / parts[i][1].toFloat()).coerceIn(0f, 1f)
    fun overall(days: Int): Float {
        var s = 0f
        for (i in parts.indices) s += p(days, i)
        return s / parts.size
    }
}

class BrainView(ctx: Context, private val days: Int) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val pt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t0 = SystemClock.uptimeMillis()
    private val rnd = java.util.Random(7)
    private val folds = Array(46) { floatArrayOf(rnd.nextFloat(), rnd.nextFloat(), rnd.nextFloat() * 6.28f, 0.03f + rnd.nextFloat() * 0.05f) }
    // regioni: cx, cy, rx, ry (normalizzati), indice in Brain.parts
    private val regs = arrayOf(
        floatArrayOf(0.27f, 0.42f, 0.22f, 0.22f, 3f),
        floatArrayOf(0.54f, 0.30f, 0.21f, 0.21f, 2f),
        floatArrayOf(0.77f, 0.47f, 0.15f, 0.18f, 4f),
        floatArrayOf(0.47f, 0.62f, 0.26f, 0.12f, 1f),
        floatArrayOf(0.72f, 0.73f, 0.14f, 0.09f, 0f),
        floatArrayOf(0.50f, 0.50f, 0.11f, 0.11f, 5f)
    )

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), (300 * d).toInt())
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = (SystemClock.uptimeMillis() - t0) / 1000f
        val bw = Math.min(w * 0.92f, h * 1.35f)
        val bh = bw * 0.72f
        val ox = (w - bw) / 2f
        val oy = (h - bh) / 2f - 4 * d
        val k = ease3(t / 1.4f)
        // alone
        pt.shader = RadialGradient(w / 2f, h / 2f, bw * 0.62f, Color.argb(90, 140, 120, 255), Color.argb(0, 140, 120, 255), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, pt)
        pt.shader = null
        // tronco
        pt.color = Color.parseColor("#3A3F63")
        cv.drawRoundRect(RectF(ox + bw * 0.55f, oy + bh * 0.78f, ox + bw * 0.62f, oy + bh * 1.02f), 6 * d, 6 * d, pt)
        // sagoma
        val clip = Path()
        for (r in regs) {
            clip.addOval(RectF(ox + bw * (r[0] - r[2]), oy + bh * (r[1] - r[3]), ox + bw * (r[0] + r[2]), oy + bh * (r[1] + r[3])), Path.Direction.CW)
        }
        pt.color = Color.parseColor("#3A3F63")
        cv.drawPath(clip, pt)
        cv.save()
        cv.clipPath(clip)
        for (r in regs) {
            val i = r[4].toInt()
            val pr = Brain.p(days, i) * k
            val col = Color.parseColor(Brain.parts[i][2])
            val pulse = 0.85f + 0.15f * Math.sin(t * 2.0 + i).toFloat()
            val cxp = ox + bw * r[0]
            val cyp = oy + bh * r[1]
            val rr = bw * Math.max(r[2], r[3])
            pt.shader = RadialGradient(cxp, cyp, rr * 1.15f, Color.argb((255 * (0.25f + 0.75f * pr) * pulse).toInt().coerceIn(0, 255), Color.red(col), Color.green(col), Color.blue(col)), Color.argb((70 + 120 * pr).toInt(), Color.red(col) / 2, Color.green(col) / 2, Color.blue(col) / 2), Shader.TileMode.CLAMP)
            cv.drawOval(RectF(cxp - bw * r[2], cyp - bh * r[3], cxp + bw * r[2], cyp + bh * r[3]), pt)
            pt.shader = null
        }
        // pieghe
        pt.style = Paint.Style.STROKE
        pt.strokeWidth = 2f * d
        pt.color = Color.argb(70, 10, 10, 40)
        for (f in folds) {
            val x = ox + bw * (0.1f + f[0] * 0.8f)
            val y = oy + bh * (0.1f + f[1] * 0.8f)
            val path = Path()
            path.moveTo(x, y)
            path.cubicTo(x + bw * f[3], y - bw * 0.03f, x + bw * f[3] * 1.5f, y + bw * 0.04f, x + bw * f[3] * 2.2f * Math.cos(f[2].toDouble()).toFloat(), y + bw * f[3] * 2f * Math.sin(f[2].toDouble()).toFloat())
            cv.drawPath(path, pt)
        }
        pt.style = Paint.Style.FILL
        cv.restore()
        // scintille tra le zone attive
        for (i in 0 until 14) {
            val r = regs[i % regs.size]
            val pr = Brain.p(days, r[4].toInt()) * k
            if (pr < 0.2f) continue
            val a = (t * 0.9f + i * 1.7f)
            val x = ox + bw * (r[0] + Math.cos(a.toDouble()).toFloat() * r[2] * 0.7f)
            val y = oy + bh * (r[1] + Math.sin(a.toDouble() * 1.3).toFloat() * r[3] * 0.7f)
            pt.color = Color.argb((160 * pr * (0.5f + 0.5f * Math.sin(t * 4.0 + i).toFloat())).toInt().coerceIn(0, 255), 255, 255, 255)
            cv.drawCircle(x, y, 2.4f * d, pt)
        }
        postInvalidateOnAnimation()
    }
}

class BrainActivity : Activity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(L.wrap(newBase))
    }

    private fun dp(v: Int) = Kit.dp(this, v)

    private fun tv(s: String, sp: Float, color: Int, bold: Boolean): TextView {
        val t = Kit.label(this, s, sp, color, bold)
        return t
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L.init(this)
        window.statusBarColor = Color.parseColor("#1B1740")
        window.navigationBarColor = Color.parseColor("#2A2570")
        val days = Streak.current(this)
        val root = FrameLayout(this)
        root.background = SoftBg(Color.parseColor("#1B1740"), Color.parseColor("#2A2570"), Color.parseColor("#3B2F8F"), Color.argb(90, 130, 100, 255), Color.argb(60, 255, 120, 180))
        root.fitsSystemWindows = true
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(18), dp(14), dp(18), dp(40))
        sv.addView(col)
        root.addView(sv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        fun lp(top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(top) }
        val x = tv("‹  " + L.t("Indietro"), 15f, Color.parseColor("#C9C2FF"), true)
        x.setOnClickListener { finish() }
        col.addView(x)
        col.addView(tv(L.t("Il tuo cervello"), 30f, Color.WHITE, true), lp(12))
        col.addView(tv(L.f("%d giorni senza feed", days), 15f, Color.parseColor("#C9C2FF"), false), lp(4))
        col.addView(BrainView(this, days), lp(8))
        val pct = (Brain.overall(days) * 100).toInt()
        val big = tv(pct.toString() + "%", 54f, Color.parseColor("#FFE27A"), true)
        big.gravity = Gravity.CENTER
        col.addView(big, lp(0))
        val sub = tv(L.t("di recupero stimato"), 15f, Color.WHITE, false)
        sub.gravity = Gravity.CENTER
        col.addView(sub, lp(2))

        for (i in Brain.parts.indices) {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.VERTICAL
            r.setPadding(dp(16), dp(12), dp(16), dp(12))
            val g = android.graphics.drawable.GradientDrawable()
            g.cornerRadius = dp(18).toFloat()
            g.setColor(Color.argb(40, 255, 255, 255))
            r.background = g
            val c = Color.parseColor(Brain.parts[i][2])
            val top = LinearLayout(this)
            top.orientation = LinearLayout.HORIZONTAL
            val nm = tv(L.t(Brain.parts[i][0]), 16f, c, true)
            top.addView(nm, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val pr = Brain.p(days, i)
            top.addView(tv((pr * 100).toInt().toString() + "%", 16f, Color.WHITE, true))
            r.addView(top)
            val bar = BarView(this)
            bar.frac = pr
            bar.color = c
            r.addView(bar, lp(8).also { it.height = dp(10) })
            r.addView(tv(L.t(Brain.parts[i][3]), 13.5f, Color.parseColor("#D8D3FF"), false), lp(8))
            col.addView(r, lp(10))
        }
        col.addView(tv(L.t("Stima indicativa, basata su ricerche generali sull'uso dei social. Non è una diagnosi."), 12f, Color.parseColor("#9A93D6"), false), lp(10))

        col.addView(tv(L.t("Cosa succede col tempo"), 20f, Color.WHITE, true), lp(26))
        val steps = arrayOf(
            arrayOf("7", "Una settimana", "Cala la voglia di controllare il telefono senza motivo."),
            arrayOf("30", "Un mese", "Restare su una cosa sola diventa meno faticoso."),
            arrayOf("90", "Tre mesi", "La noia non ti spaventa più. Le tue giornate hanno più spazio."),
            arrayOf("180", "Sei mesi", "Questo modo di stare non è più uno sforzo: è come sei fatto.")
        )
        for (s in steps) {
            val ok = days >= s[0].toInt()
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(dp(14), dp(12), dp(14), dp(12))
            val g = android.graphics.drawable.GradientDrawable()
            g.cornerRadius = dp(16).toFloat()
            g.setColor(if (ok) Color.argb(90, 43, 217, 160) else Color.argb(30, 255, 255, 255))
            r.background = g
            r.addView(tv(if (ok) "✓" else "○", 22f, if (ok) Color.parseColor("#2BD9A0") else Color.parseColor("#9A93D6"), true), LinearLayout.LayoutParams(dp(34), ViewGroup.LayoutParams.WRAP_CONTENT))
            val m = LinearLayout(this)
            m.orientation = LinearLayout.VERTICAL
            m.addView(tv(L.t(s[1]), 15f, Color.WHITE, true))
            m.addView(tv(L.t(s[2]), 13f, Color.parseColor("#D8D3FF"), false), lp(2))
            r.addView(m, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            col.addView(r, lp(8))
        }

        col.addView(tv(L.t("Perché lo scroll fa male"), 20f, Color.WHITE, true), lp(26))
        val why = arrayOf(
            "Il feed infinito non ha un punto di arrivo: è fatto per non lasciarti fermare.",
            "Ogni swipe è una piccola scommessa: a volte il video è bello, a volte no. È un meccanismo simile alle slot machine.",
            "Gli stimoli rapidi ti abituano alla fretta: poi le cose lente sembrano noiose.",
            "Il tempo che non torna indietro è quello passato a guardare vite e video di altri."
        )
        for (w in why) col.addView(tv("•  " + L.t(w), 14f, Color.parseColor("#E5E1FF"), false), lp(10))

        col.addView(tv(L.t("Il tuo motivo"), 20f, Color.WHITE, true), lp(26))
        col.addView(tv(L.t("Scrivilo qui. Te lo ricorderemo quando vorrai mollare."), 13.5f, Color.parseColor("#D8D3FF"), false), lp(4))
        val et = EditText(this)
        et.setText(Store.s(this, "why"))
        et.setTextColor(Color.WHITE)
        et.setHintTextColor(Color.parseColor("#9A93D6"))
        et.hint = L.t("Voglio più tempo per…")
        et.setPadding(dp(14), dp(12), dp(14), dp(12))
        val eg = android.graphics.drawable.GradientDrawable()
        eg.cornerRadius = dp(16).toFloat()
        eg.setColor(Color.argb(40, 255, 255, 255))
        et.background = eg
        col.addView(et, lp(10))
        col.addView(Kit.button(this, L.t("Salva"), Kit.Style.PRIMARY) {
            Store.setS(this, "why", et.text.toString().trim())
            Toast.makeText(this, L.t("Salvato"), Toast.LENGTH_SHORT).show()
        }, lp(10))
        setContentView(root)
    }
}
