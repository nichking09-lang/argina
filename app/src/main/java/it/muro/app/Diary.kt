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
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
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
        setMeasuredDimension(MeasureSpec.getSize(w), (200 * d).toInt())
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
        val x0 = 22 * d
        p.typeface = fm
        p.color = Color.argb(235, 255, 255, 255)
        p.textSize = 15 * d
        cv.drawText(L.t("Tempo risparmiato totale"), x0, 44 * d, p)
        val total = Stats.minutesTotal(context)
        p.typeface = fb
        p.color = Color.WHITE
        p.textSize = 58 * d
        p.setShadowLayer(10 * d, 0f, 3 * d, Color.argb(90, 0, 40, 80))
        val txt = Stats.hours((total * k).toInt())
        val maxW = w * 0.56f
        val wd = p.measureText(txt)
        if (wd > maxW) p.textSize = p.textSize * maxW / wd
        cv.drawText(txt, x0, h * 0.62f, p)
        p.clearShadowLayer()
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
        val pulse = 1f
        val gx = w / 2f
        val gy = h * 0.46f
        // alone luminoso gigante
        p.shader = RadialGradient(gx, gy, w * 0.95f * pulse, intArrayOf(if (fire) Color.argb(235, 255, 214, 90) else Color.argb(200, 170, 225, 255), if (fire) Color.argb(150, 255, 110, 20) else Color.argb(110, 60, 150, 255), Color.argb(0, 255, 90, 0)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        p.shader = null
        // la fiamma dell'app (illustrata, ferma): piu' grande man mano che la serie cresce
        val fk = when {
            n <= 0 -> 0.50f
            n < 3 -> 0.42f
            n < 7 -> 0.55f
            n < 14 -> 0.68f
            n < 30 -> 0.80f
            n < 60 -> 0.90f
            else -> 0.98f
        }
        val fl = ArtCache.get(context, R.drawable.ai_flame)
        if (fl != null) {
            val fh = h * fk
            val fw = fh * fl.width / fl.height
            val enterF = ease3(t / 1.0f)
            if (n <= 0) {
                val cm = android.graphics.ColorMatrix()
                cm.setSaturation(0f)
                p.colorFilter = android.graphics.ColorMatrixColorFilter(cm)
                p.alpha = (170 * enterF).toInt()
            } else if (n >= 200) {
                p.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(floatArrayOf(0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
                p.alpha = (255 * enterF).toInt()
            } else if (n >= 100) {
                p.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(floatArrayOf(1f, 0.55f, 0f, 0f, 0f, 0f, 1f, 0.2f, 0f, 20f, 0f, 0f, 0.5f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
                p.alpha = (255 * enterF).toInt()
            } else {
                p.alpha = (255 * enterF).toInt()
            }
            // la fiamma e' solo un velo luminoso dietro: Argi e la scritta restano chiari
            p.alpha = (p.alpha * 0.42f).toInt()
            cv.drawBitmap(fl, null, RectF(gx - fw / 2f, h * 0.97f - fh + (1f - enterF) * 30 * d, gx + fw / 2f, h * 0.97f + (1f - enterF) * 30 * d), p)
            p.colorFilter = null
            p.alpha = 255
        }
        // Argi
        val pose = if (n >= 30) "crown" else if (n >= 14) "gold" else if (n >= 5) "flame" else if (n >= 1) "thumb" else "wave"
        val art = ArtPack.get(context, "pose_" + pose + "_01")
        if (art != null) {
            val ah = h * 0.62f
            val aw = ah * art.width / art.height
            val enter = ease3(t / 0.9f)
            val bob = 0f
            val yb = h * 0.84f + (1f - enter) * 80 * d
            p.alpha = (255 * enter).toInt()
            cv.drawBitmap(art, null, RectF(w * 0.5f - aw / 2f - w * 0.0f, yb - ah + bob, w * 0.5f + aw / 2f, yb + bob), p)
            p.alpha = 255
        }
        // numero gigante (sopra Argi)
        p.shader = RadialGradient(gx, h * 0.24f, w * 0.42f, Color.argb(120, 0, 0, 0), Color.argb(0, 0, 0, 0), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h * 0.5f, p)
        p.shader = null
        p.typeface = fb
        p.textAlign = Paint.Align.CENTER
        val cnt = (n * ease3(t / 1.1f)).toInt()
        p.textSize = 120 * d
        p.setShadowLayer(14 * d, 0f, 3 * d, Color.argb(235, 90, 20, 0))
        p.color = Color.WHITE
        cv.drawText(cnt.toString(), gx, h * 0.30f, p)
        p.clearShadowLayer()
        p.typeface = fm
        p.textSize = 17 * d
        p.color = Color.argb(240, 255, 255, 255)
        cv.drawText(if (n == 1) L.t("giorno") else L.t("giorni"), gx, h * 0.30f + 28 * d, p)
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
        if (t < 2.2f) postInvalidateOnAnimation()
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

/** Contenitore che intercetta lo scorrimento orizzontale del dito per voltare pagina. */
private class SwipeFrame(ctx: Context, val onSwipe: (Int) -> Unit) : FrameLayout(ctx) {
    private var x0 = 0f
    private var y0 = 0f
    private var drag = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop * 2
    private val need = 70 * ctx.resources.displayMetrics.density

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; drag = false }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - x0
                val dy = e.y - y0
                if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 2f) drag = true
            }
        }
        return drag
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_UP -> {
                val dx = e.x - x0
                if (drag && Math.abs(dx) > need) onSwipe(if (dx < 0f) 1 else -1)
                drag = false
            }
            MotionEvent.ACTION_CANCEL -> drag = false
        }
        return true
    }
}

class NotebookActivity : Activity() {
    private lateinit var holder: FrameLayout
    private val today = LocalDate.now().toEpochDay()
    private var sel = today
    private var cur: View? = null
    private var curEt: EditText? = null
    private val hand = Typeface.create("cursive", Typeface.NORMAL)
    private val ink = Color.parseColor("#2B3A67")

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(L.wrap(newBase))
    }

    private fun dp(v: Int) = Kit.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L.init(this)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.parseColor("#FFF3D4")))
        window.statusBarColor = Color.parseColor("#FFF6DC")
        window.navigationBarColor = Color.parseColor("#FFF6DC")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val root = FrameLayout(this)
        root.setBackgroundColor(Color.parseColor("#FFF3D4"))
        holder = SwipeFrame(this) { dir -> turn(dir) }
        root.addView(holder, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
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
        val v = makePage(sel)
        holder.addView(v)
        cur = v
    }

    private fun paper(): android.graphics.drawable.Drawable {
        return object : android.graphics.drawable.Drawable() {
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
    }

    override fun onPause() {
        super.onPause()
        persist()
    }

    private fun persist() {
        val et = curEt ?: return
        val t = et.text.toString()
        if (t.trim() != Diary.get(this, sel).trim()) Diary.save(this, sel, t)
    }

    private fun ht(s: String, sp: Float, color: Int = ink): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = sp
        t.setTextColor(color)
        t.typeface = hand
        return t
    }

    private fun turn(dir: Int) {
        val nd = sel + dir
        if (nd > today || nd < today - 400) {
            cur?.animate()?.translationX(-dir * dp(24).toFloat())?.setDuration(90)?.withEndAction { cur?.animate()?.translationX(0f)?.setDuration(120)?.start() }?.start()
            return
        }
        persist()
        val old = cur
        sel = nd
        val v = makePage(sel)
        val w = holder.width.toFloat()
        val hh = holder.height.toFloat()
        val cd = 9000f * resources.displayMetrics.density
        if (dir > 0) {
            // la pagina corrente si gira come un foglio e scopre quella nuova
            holder.addView(v, 0)
            old?.let {
                it.cameraDistance = cd
                it.pivotX = 0f
                it.pivotY = hh / 2f
                it.animate().rotationY(-100f).setDuration(430).withEndAction { holder.removeView(it) }.start()
            }
        } else {
            holder.addView(v)
            v.cameraDistance = cd
            v.pivotX = 0f
            v.pivotY = hh / 2f
            v.rotationY = -100f
            v.animate().rotationY(0f).setDuration(430).withEndAction { old?.let { holder.removeView(it) } }.start()
        }
        cur = v
    }

    private fun dateTitle(day: Long): String {
        val d = LocalDate.ofEpochDay(day)
        val mo = d.month.getDisplayName(java.time.format.TextStyle.FULL, Locale(L.lang))
        return d.dayOfMonth.toString() + " " + mo
    }

    private fun makePage(day: Long): View {
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        sv.background = paper()
        val page = LinearLayout(this)
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(dp(58), dp(54), dp(18), dp(40))
        sv.addView(page, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        page.addView(ht(dateTitle(day), 38f))
        val saved = Stats.savedOn(this, day)
        val line = if (saved > 0) L.f("Quel giorno hai risparmiato circa %s.", Stats.hours(saved)) else if (day == today) L.t("Oggi, pagina nuova.") else L.t("Questa pagina è ancora bianca.")
        page.addView(ht(line, 18f, Color.parseColor("#E5484D")))
        page.addView(ht(L.t("Cosa hai fatto invece di scrollare?"), 19f).also { it.setPadding(0, dp(12), 0, dp(2)) })
        val et = LinedEdit(this)
        et.setText(Diary.get(this, day))
        et.typeface = hand
        et.textSize = 21f
        et.setTextColor(ink)
        et.setBackgroundColor(Color.TRANSPARENT)
        et.setPadding(0, dp(4), 0, dp(4))
        et.gravity = Gravity.TOP
        et.minLines = 9
        et.setLineSpacing(0f, 1.25f)
        et.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        et.hint = L.t("Ho letto, ho camminato, ho chiamato…")
        et.setHintTextColor(Color.parseColor("#A9B6D3"))
        page.addView(et, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        curEt = et
        val b = Kit.button(this, L.t("Segna sul quaderno"), Kit.Style.PRIMARY) {
            val pts = Diary.save(this, day, et.text.toString())
            Toast.makeText(this, if (pts > 0) L.f("Scritto! +%d punti", pts) else L.t("Scritto!"), Toast.LENGTH_SHORT).show()
        }
        page.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(12) })
        if (day == today && Store.l(this, "ntp_day", -1L) != day) {
            page.addView(ht(L.t("Scrivere oggi vale 15 punti."), 16f, Color.parseColor("#5A6B96")).also { it.setPadding(0, dp(8), 0, 0) })
        }
        page.addView(ht(L.t("Scorri col dito per cambiare giorno."), 15f, Color.parseColor("#8E9BC0")).also { it.setPadding(0, dp(14), 0, 0) })
        return sv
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
            "week" -> {
                val cl = Rituals.weekClean(c)
                if (cl >= 5) arrayOf("trophy", "bg_golden", L.t("Settimana d'oro"), L.f("%d giorni puliti su 7", cl))
                else if (cl >= 1) arrayOf("thumb", "bg_teal", L.t("La mia settimana"), L.f("%d giorni puliti su 7", cl))
                else arrayOf("climb", "bg_sunrise", L.t("Nuova settimana"), L.t("si riparte, un giorno alla volta"))
            }
            "saved" -> {
                val m = Stats.minutesTotal(c)
                if (m >= 1440) arrayOf("treasure", "bg_golden", L.t("Un giorno intero"), L.t("riconquistato dagli schermi"))
                else arrayOf("hourglass", "bg_teal", L.t("Tempo mio"), L.t("e non lo regalo ai feed"))
            }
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
        val card = RectF(56f, 1290f, W - 56f, 1765f)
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
        } else if (kind == "week") {
            val base = LocalDate.now().toEpochDay()
            val clean = Streak.days(c)
            val cw = (card.width() - 60f) / 7f
            p.textAlign = Paint.Align.CENTER
            for (i in 6 downTo 0) {
                val day = base - i
                val cx = card.left + 30f + cw * (6 - i) + cw / 2f
                val cy = card.top + 90f
                val ok = clean.contains(day)
                p.color = if (ok) Color.parseColor("#FF8A1F") else Color.parseColor("#D5DEE8")
                cv.drawCircle(cx, cy, 34f, p)
                p.typeface = fb
                p.textSize = 30f
                p.color = if (ok) Color.WHITE else Color.parseColor("#6F859B")
                val wd = java.time.LocalDate.ofEpochDay(day).dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale(L.lang))
                cv.drawText(wd.uppercase(), cx, cy + 11f, p)
            }
            p.typeface = fb
            p.color = Color.parseColor("#6A2FD6")
            p.textSize = 110f
            cv.drawText(Stats.hours(Rituals.weekSaved(c)), W / 2f, card.top + 270f, p)
            p.typeface = fm
            p.textSize = 40f
            p.color = ink
            cv.drawText(L.t("risparmiate questa settimana"), W / 2f, card.top + 335f, p)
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
        // promo Argina in basso
        p.clearShadowLayer()
        val pill = RectF(56f, 1788f, W - 56f, 1898f)
        p.color = Color.argb(235, 10, 26, 50)
        cv.drawRoundRect(pill, 55f, 55f, p)
        if (logo != null) cv.drawBitmap(logo, null, RectF(pill.left + 18f, pill.top + 15f, pill.left + 98f, pill.top + 95f), p)
        p.textAlign = Paint.Align.LEFT
        p.typeface = fb
        p.color = Color.WHITE
        p.textSize = 38f
        cv.drawText("Argina", pill.left + 120f, pill.top + 50f, p)
        p.typeface = fm
        p.textSize = 27f
        p.color = Color.parseColor("#BFD4EA")
        cv.drawText(Rituals.tagline(), pill.left + 120f, pill.top + 90f, p)
        p.textAlign = Paint.Align.RIGHT
        p.typeface = fb
        p.textSize = 27f
        p.color = Color.parseColor("#FFB347")
        cv.drawText(L.t("Scaricala su Google Play"), pill.right - 30f, pill.top + 66f, p)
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
            i.putExtra(Intent.EXTRA_TEXT, Rituals.tagline() + " " + Rituals.PLAY + " #Argina")
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val pi = android.app.PendingIntent.getBroadcast(a, 31, Intent(a, ShareReceiver::class.java), android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_MUTABLE)
            a.startActivity(Intent.createChooser(i, L.t("Condividi"), pi.intentSender))
        } catch (e: Exception) {
            Toast.makeText(a, L.t("Non riesco a creare l'immagine"), Toast.LENGTH_SHORT).show()
        }
    }

    fun choose(a: Activity) {
        val names = arrayOf(L.t("La mia serie"), L.t("Il tempo risparmiato"), L.t("La mia settimana"))
        val kinds = arrayOf("streak", "saved", "week")
        android.app.AlertDialog.Builder(a)
            .setTitle(L.t("Condividi e ricevi punti bonus"))
            .setItems(names) { _, w -> share(a, kinds[w]) }
            .show()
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

    /**
     * Recupero stimato per zona, con i dati veri: quanto hai ridotto ogni giorno rispetto a prima, i giorni "sbagliati",
     * gli scudi che hai dovuto usare, l'uso del telefono di notte. Ogni giorno vale in proporzione a quanto sei andato bene.
     */
    fun model(c: Context): FloatArray {
        val base = Math.max(1, Stats.baseline(c))
        val hist = Stats.hist(c).takeLast(200)
        var eff = 0f
        var cleanN = 0
        for (h in hist) {
            val f = (h.second.toFloat() / base).coerceIn(0f, 1f)
            eff += f
            if (f >= 0.6f) cleanN++
        }
        // giorni di serie precedenti allo storico
        eff += Math.max(0, Streak.current(c) - cleanN).toFloat()
        val last30 = hist.takeLast(30)
        val clean30 = if (last30.isEmpty()) 1f else last30.count { it.second >= 0.6f * base }.toFloat() / last30.size
        val last14 = hist.takeLast(14)
        val red14 = if (last14.isEmpty()) 1f else (last14.sumOf { it.second } .toFloat() / (last14.size * base)).coerceIn(0f, 1f)
        val today = java.time.LocalDate.now().toEpochDay()
        val shields = Store.s(c, "sh_days").split(";").count { (it.toLongOrNull() ?: 0L) >= today - 30 }
        eff = Math.max(0f, eff - 0.7f * shields)
        if (Store.l(c, "st_dirty", -1L) == today) eff = Math.max(0f, eff - 1f)
        val night = Usage.nightMinutes(c)
        val nightF = if (night < 0) 1f else (1f - (night / 90f)).coerceIn(0.4f, 1f)
        val mod = floatArrayOf(
            0.5f + 0.5f * nightF,
            0.7f + 0.3f * clean30,
            0.8f + 0.2f * red14,
            0.75f + 0.25f * red14,
            0.8f + 0.2f * clean30,
            1f - 0.06f * Math.min(5, shields)
        )
        val st = start(c)
        val out = FloatArray(6)
        for (i in 0 until 6) out[i] = Math.max(st * 0.9f, st + ((eff / parts[i][1].toFloat()) * mod[i]) * (1f - st)).coerceIn(0f, 1f)
        return out
    }

    fun overall(c: Context): Float = model(c).average().toFloat()

    /** Da dove parti: chi usava poco i feed ha gia' un buon cervello (0 = usavi tantissimo, 1 = quasi niente). */
    fun start(c: Context): Float = (1f - Stats.baseline(c) / 120f).coerceIn(0f, 0.8f)
}

/** Disegna il cervello vero (immagini ritagliate tutte con lo stesso riquadro, quindi allineate). */
object BrainImg {
    /** alphas: quanto e' acceso ciascuno dei 6 settori (0..1). */
    /** Il cervello "di prima": un colore spento e poco sano (grigio-oliva). */
    private val ugly: android.graphics.ColorFilter by lazy {
        val m = android.graphics.ColorMatrix()
        m.setSaturation(0.3f)
        m.postConcat(android.graphics.ColorMatrix(floatArrayOf(0.86f, 0f, 0f, 0f, -6f, 0f, 0.78f, 0f, 0f, -6f, 0f, 0f, 0.58f, 0f, -8f, 0f, 0f, 0f, 1f, 0f)))
        android.graphics.ColorMatrixColorFilter(m)
    }

    /** healthy: quanto il cervello torna rosa e sano (0..1), con il suo colore naturale sopra quello spento. */
    fun draw(cv: Canvas, c: Context, pt: Paint, box: RectF, alphas: FloatArray, healthy: Float = 0f, base: Float = 1f) {
        val off = ArtPack.get(c, "brain_off") ?: return
        val sc = Math.min(box.width() / off.width, box.height() / off.height)
        val w = off.width * sc
        val h = off.height * sc
        val dst = RectF(box.centerX() - w / 2f, box.centerY() - h / 2f, box.centerX() + w / 2f, box.centerY() + h / 2f)
        pt.alpha = (255 * base).toInt()
        pt.colorFilter = ugly
        cv.drawBitmap(off, null, dst, pt)
        pt.colorFilter = null
        if (healthy > 0.01f) {
            val on = ArtPack.get(c, "brain_on")
            if (on != null) {
                pt.alpha = (255 * healthy).toInt().coerceIn(0, 255)
                cv.drawBitmap(on, null, dst, pt)
            }
        }
        for (i in 0 until 6) {
            val a = alphas[i]
            if (a <= 0.01f) continue
            val z = ArtPack.get(c, "brain_zone_" + (i + 1)) ?: continue
            pt.alpha = (255 * a).toInt().coerceIn(0, 255)
            cv.drawBitmap(z, null, dst, pt)
        }
        pt.alpha = 255
    }

    fun fit(c: Context, box: RectF): RectF {
        val off = ArtPack.get(c, "brain_off") ?: return box
        val sc = Math.min(box.width() / off.width, box.height() / off.height)
        val w = off.width * sc
        val h = off.height * sc
        return RectF(box.centerX() - w / 2f, box.centerY() - h / 2f, box.centerX() + w / 2f, box.centerY() + h / 2f)
    }
}

/** Il cervello della pagina dedicata: le zone si accendono in base ai giorni; toccando una descrizione si illumina la sua. */
class BrainView(private val ctx: Context, private val days: Int) : View(ctx) {
    private val md = Brain.model(ctx)
    private val d = ctx.resources.displayMetrics.density
    private val pt = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val t0 = SystemClock.uptimeMillis()
    private val fb = artFont(ctx, true)
    private var sel = -1
    private var selT = 0L

    fun select(i: Int) {
        sel = if (i == sel) -1 else i
        selT = SystemClock.uptimeMillis()
        invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), (290 * d).toInt())
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = (SystemClock.uptimeMillis() - t0) / 1000f
        val k = ease3(t / 1.4f)
        val sk = ease3((SystemClock.uptimeMillis() - selT) / 260f)
        pt.shader = RadialGradient(w / 2f, h * 0.52f, w * 0.55f, Color.argb(80, 140, 120, 255), Color.argb(0, 140, 120, 255), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, pt)
        pt.shader = null
        val al = FloatArray(6)
        for (i in 0 until 6) {
            // anche un piccolo miglioramento si vede: colore leggero, pieno solo se il settore e' guarito del tutto
            val p = (if (md[i] > 0.02f) 0.3f + 0.7f * md[i].coerceIn(0f, 1f) else 0f) * k
            al[i] = if (sel < 0) p else if (i == sel) p + (1f - p) * sk else p * (1f - 0.7f * sk)
        }
        BrainImg.draw(cv, ctx, pt, RectF(8 * d, 24 * d, w - 8 * d, h - 8 * d), al, Brain.start(ctx) * k)
        if (sel >= 0) {
            pt.typeface = fb
            pt.textAlign = Paint.Align.CENTER
            pt.textSize = 16 * d
            pt.color = Color.parseColor(Brain.parts[sel][2])
            cv.drawText(L.t(Brain.parts[sel][0]), w / 2f, 20 * d, pt)
            pt.textAlign = Paint.Align.LEFT
        }
        if (t < 1.6f || SystemClock.uptimeMillis() - selT < 300) postInvalidateOnAnimation()
    }
}

/** Scheda della Home: lo stesso cervello, meta' grigia (prima) e meta' a colori (adesso). */
class BrainHero(private val ctx: Context, private val days: Int) : View(ctx) {
    private val md = Brain.model(ctx)
    private val d = ctx.resources.displayMetrics.density
    private val pt = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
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
        val k = ease3(t / 1.4f)
        val clip = Path()
        clip.addRoundRect(RectF(0f, 0f, w, h), 26 * d, 26 * d, Path.Direction.CW)
        cv.clipPath(clip)
        val half = w / 2f
        pt.shader = LinearGradient(0f, 0f, w, h, intArrayOf(Color.parseColor("#1B1740"), Color.parseColor("#2A2570"), Color.parseColor("#4B33A8")), null, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, pt)
        pt.shader = RadialGradient(w * 0.74f, h * 0.5f, w * 0.42f, Color.argb(120, 255, 140, 200), Color.argb(0, 255, 140, 200), Shader.TileMode.CLAMP)
        cv.drawRect(half, 0f, w, h, pt)
        pt.shader = null
        pt.color = Color.argb(110, 40, 44, 64)
        cv.drawRect(0f, 0f, half, h, pt)
        val box = RectF(10 * d, 46 * d, w - 10 * d, h - 40 * d)
        val none = FloatArray(6)
        val al = FloatArray(6)
        for (i in 0 until 6) al[i] = md[i] * 0.55f * k
        cv.save()
        cv.clipRect(0f, 0f, half, h)
        BrainImg.draw(cv, ctx, pt, box, none, Brain.start(ctx))
        cv.restore()
        cv.save()
        cv.clipRect(half, 0f, w, h)
        BrainImg.draw(cv, ctx, pt, box, al, md.average().toFloat() * 0.95f * k)
        cv.restore()
        pt.shader = LinearGradient(0f, 20 * d, 0f, h - 20 * d, Color.argb(0, 255, 255, 255), Color.argb(170, 255, 255, 255), Shader.TileMode.CLAMP)
        cv.drawRect(half - 1 * d, 20 * d, half + 1 * d, h - 20 * d, pt)
        pt.shader = null
        pt.textAlign = Paint.Align.CENTER
        pt.typeface = fm
        pt.textSize = 14 * d
        pt.color = Color.argb(210, 215, 218, 235)
        cv.drawText(L.t("Prima"), half / 2f, 32 * d, pt)
        pt.typeface = fb
        pt.color = Color.parseColor("#FFE27A")
        cv.drawText(L.t("Adesso"), half + half / 2f, 32 * d, pt)
        pt.textSize = 28 * d
        pt.color = Color.WHITE
        pt.setShadowLayer(12 * d, 0f, 0f, Color.argb(160, 255, 200, 90))
        cv.drawText((md.average() * 100).toInt().toString() + "%", half + half / 2f, h - 14 * d, pt)
        pt.clearShadowLayer()
        pt.typeface = fm
        pt.textSize = 13 * d
        pt.color = Color.argb(220, 255, 255, 255)
        cv.drawText(L.t("Il tuo cervello"), half / 2f, h - 16 * d, pt)
        pt.textAlign = Paint.Align.LEFT
        if (t < 1.6f) postInvalidateOnAnimation()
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
        col.addView(tv(if (days == 1) L.t("1 giorno senza feed") else L.f("%d giorni senza feed", days), 15f, Color.parseColor("#C9C2FF"), false), lp(4))
        val bv = BrainView(this, days)
        col.addView(bv, lp(8))
        val md = Brain.model(this)
        val pct = (md.average() * 100).toInt()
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
            val ic = ImageView(this)
            ArtPack.get(this, "zone_icon_" + (i + 1))?.let { ic.setImageBitmap(it) }
            top.gravity = Gravity.CENTER_VERTICAL
            top.addView(ic, LinearLayout.LayoutParams(dp(34), dp(34)).also { it.rightMargin = dp(10) })
            val nm = tv(L.t(Brain.parts[i][0]), 16f, c, true)
            top.addView(nm, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val pr = md[i]
            top.addView(tv((pr * 100).toInt().toString() + "%", 16f, Color.WHITE, true))
            r.addView(top)
            val bar = BarView(this)
            bar.frac = pr
            bar.color = c
            r.addView(bar, lp(8).also { it.height = dp(10) })
            r.addView(tv(L.t(Brain.parts[i][3]), 13.5f, Color.parseColor("#D8D3FF"), false), lp(8))
            r.setOnClickListener {
                bv.select(i)
                sv.smoothScrollTo(0, 0)
            }
            col.addView(r, lp(10))
        }
        col.addView(tv(L.t("Stima indicativa, basata su ricerche generali sull'uso dei social. Non è una diagnosi."), 12f, Color.parseColor("#9A93D6"), false), lp(10))

        col.addView(tv(L.t("Come cambierà il tuo cervello"), 20f, Color.WHITE, true), lp(26))
        col.addView(BrainTimeline(this), lp(8))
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


object Rituals {
    const val PLAY = "https://play.google.com/store/apps/details?id=it.argina.app"

    fun tagline(): String = when (Math.floorMod(LocalDate.now().toEpochDay().toInt(), 4)) {
        0 -> L.t("Niente Shorts, niente Reels.")
        1 -> L.t("Riprenditi il tuo tempo.")
        2 -> L.t("Il tuo cervello ti ringrazia.")
        else -> L.t("Scrolla meno, vivi di più.")
    }

    // ---- obiettivo del giorno
    fun goalIdx(c: Context): Int = Math.floorMod(LocalDate.now().toEpochDay().toInt(), 7)

    fun goalText(i: Int): String = when (i) {
        0 -> L.t("Nessun feed prima di pranzo.")
        1 -> L.t("Fai 10 minuti di camminata senza telefono.")
        2 -> L.t("Leggi 10 pagine di un libro.")
        3 -> L.t("Stasera il telefono resta fuori dalla camera.")
        4 -> L.t("Chiama o scrivi a qualcuno a cui tieni.")
        5 -> L.t("Scrivi due righe nel quaderno.")
        else -> L.t("Fai una pausa di 5 minuti senza schermi.")
    }

    fun goalDone(c: Context): Boolean = Store.l(c, "goal_done", -1L) == LocalDate.now().toEpochDay()

    fun complete(c: Context): Boolean {
        if (goalDone(c)) return false
        Store.setL(c, "goal_done", LocalDate.now().toEpochDay())
        Game.earn(c, 10)
        return true
    }

    // ---- cosa vale il tempo risparmiato
    fun worth(c: Context): String? {
        val m = Stats.minutesTotal(c)
        if (m < 60) return null
        val opts = ArrayList<String>()
        val b = m / 360
        if (b >= 1) opts.add(if (b == 1) L.t("circa un libro letto") else L.f("circa %d libri letti", b))
        val f = m / 110
        if (f >= 1) opts.add(if (f == 1) L.t("circa un film") else L.f("circa %d film", f))
        val w = m / 30
        if (w >= 1) opts.add(if (w == 1) L.t("una passeggiata da mezz'ora") else L.f("circa %d passeggiate da mezz'ora", w))
        val g = m / 45
        if (g >= 1) opts.add(if (g == 1) L.t("un allenamento da 45 minuti") else L.f("circa %d allenamenti da 45 minuti", g))
        if (opts.isEmpty()) return null
        return L.f("Per farti un'idea: %s.", opts[Math.floorMod(LocalDate.now().toEpochDay().toInt(), opts.size)])
    }

    // ---- settimana
    fun weekClean(c: Context): Int {
        val clean = Streak.days(c)
        val base = LocalDate.now().toEpochDay()
        var n = 0
        for (i in 0..6) if (clean.contains(base - i)) n++
        return n
    }

    fun weekSaved(c: Context): Int {
        val base = LocalDate.now().toEpochDay()
        var n = 0
        for (i in 0..6) n += Math.max(0, Stats.savedOn(c, base - i))
        return n
    }

    fun isWeekDay(): Boolean {
        val d = LocalDate.now().dayOfWeek
        return d == java.time.DayOfWeek.SUNDAY || d == java.time.DayOfWeek.MONDAY
    }

    /** Premio settimanale, una sola volta per settimana. Restituisce i punti dati. */
    fun weekReward(c: Context): Int {
        val cl = weekClean(c)
        val id = LocalDate.now().toEpochDay() / 7
        if (cl < 5 || Store.l(c, "wk_rew", -1L) == id) return 0
        Store.setL(c, "wk_rew", id)
        Game.earn(c, 20)
        if (cl >= 7 || Level.get(c) == Level.STRICT) Game.addShields(c, 1)
        return 20
    }

    /** Premio per la condivisione: al massimo uno ogni 3 giorni. */
    fun shareReward(c: Context): Int {
        val today = LocalDate.now().toEpochDay()
        if (today - Store.l(c, "share_rew", -100L) < 3) return 0
        Store.setL(c, "share_rew", today)
        Game.earn(c, 25)
        if (today - Store.l(c, "share_shield", -100L) >= 7) {
            Store.setL(c, "share_shield", today)
            Game.addShields(c, 1)
        }
        return 25
    }
}

class ShareReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) {
        L.init(c)
        if (Rituals.shareReward(c) > 0) Toast.makeText(c, L.t("Grazie! +25 punti bonus"), Toast.LENGTH_LONG).show()
    }
}

class WeekActivity : Activity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(L.wrap(newBase))
    }

    private fun dp(v: Int) = Kit.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L.init(this)
        val bgc = Color.parseColor("#12365C")
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bgc))
        window.statusBarColor = bgc
        window.navigationBarColor = bgc
        val cl = Rituals.weekClean(this)
        val rew = Rituals.weekReward(this)
        val sv = ScrollView(this)
        sv.setBackgroundColor(bgc)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        col.setPadding(dp(22), dp(40), dp(22), dp(30))
        sv.addView(col)

        fun tv(s: String, sp: Float, color: Int, bold: Boolean): TextView {
            val t = Kit.label(this, s, sp, color, bold)
            t.gravity = Gravity.CENTER
            return t
        }
        col.addView(tv(L.t("La tua settimana"), 26f, Color.WHITE, true))
        val pose = if (cl >= 5) "pose_trophy_01" else if (cl >= 1) "pose_thumb_01" else "pose_climb_01"
        ArtPack.get(this, pose)?.let { bmp ->
            val iv = ImageView(this)
            iv.setImageBitmap(bmp)
            iv.adjustViewBounds = true
            col.addView(iv, LinearLayout.LayoutParams(dp(220), dp(220)).also { it.topMargin = dp(10) })
        }
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        val clean = Streak.days(this)
        val base = LocalDate.now().toEpochDay()
        for (i in 6 downTo 0) {
            val day = base - i
            val ok = clean.contains(day)
            val d = tv(LocalDate.ofEpochDay(day).dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale(L.lang)).uppercase(), 14f, if (ok) Color.WHITE else Color.parseColor("#8FA6BF"), true)
            val g = android.graphics.drawable.GradientDrawable()
            g.shape = android.graphics.drawable.GradientDrawable.OVAL
            g.setColor(if (ok) Color.parseColor("#FF8A1F") else Color.parseColor("#24507F"))
            d.background = g
            row.addView(d, LinearLayout.LayoutParams(dp(38), dp(38)).also { it.setMargins(dp(3), 0, dp(3), 0) })
        }
        col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(8) })
        col.addView(tv(L.f("%d giorni puliti su 7", cl), 20f, Color.WHITE, true), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(20) })
        col.addView(tv(L.f("%s risparmiate questa settimana", Stats.hours(Rituals.weekSaved(this))), 16f, Color.parseColor("#BFD4EA"), false), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(6) })
        val line = when {
            cl >= 7 -> L.t("Settimana perfetta. Sei inarrestabile.")
            cl >= 5 -> L.t("Settimana d'oro! Argi è fiero di te.")
            cl >= 1 -> L.t("Una buona settimana. La prossima può andare ancora meglio.")
            else -> L.t("Settimana difficile, capita. Domani è un nuovo inizio.")
        }
        col.addView(tv(line, 16f, Color.parseColor("#FFB347"), true), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(16) })
        if (rew > 0) col.addView(tv(L.t("Premio settimanale: +20 punti"), 15f, Color.WHITE, true), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(10) })
        val sb = Kit.button(this, L.t("Condividi la settimana"), Kit.Style.PRIMARY) { ShareCard.share(this, "week") }
        col.addView(sb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(26) })
        val cb = Kit.button(this, L.t("Chiudi"), Kit.Style.OUTLINE) { finish() }
        col.addView(cb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(10) })
        setContentView(sv)
    }
}

/** Animazione: come cambia il cervello dopo 1 settimana, 1 mese, 3 e 6 mesi (stesso modello dell'app). */
class BrainTimeline(private val ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val pt = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fb = artFont(ctx, true)
    private val fm = artFont(ctx, false)
    private val days = intArrayOf(0, 7, 30, 90, 180)
    private val t0 = SystemClock.uptimeMillis()
    private var shift = 0L
    private val stepMs = 3200L

    private fun lv(phase: Int, i: Int): Float = if (phase <= 0) 0f else Brain.p(days[phase], i)

    private fun tick(i: Int): String = when (i) {
        0 -> L.t("Oggi")
        1 -> L.t("1 sett.")
        2 -> L.t("1 mese")
        3 -> L.t("3 mesi")
        else -> L.t("6 mesi")
    }

    private fun caption(i: Int): String = when (i) {
        0 -> L.t("Il punto di partenza: i feed tengono sotto pressione attenzione e umore.")
        1 -> L.t("Dopo 1 settimana: sonno e calma iniziano a rispondere.")
        2 -> L.t("Dopo 1 mese: sonno e umore sono ben avviati, la motivazione risale.")
        3 -> L.t("Dopo 3 mesi: concentrazione e memoria sono stabili. La differenza si sente.")
        else -> L.t("Dopo 6 mesi: la noia è tornata a essere spazio per le idee.")
    }

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), (500 * d).toInt())
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) {
            val w = width.toFloat()
            val x0 = 28 * d
            val x1 = w - 28 * d
            val ty = height - 50 * d
            if (e.y > ty - 28 * d) {
                val k = Math.round(((e.x - x0) / (x1 - x0)).coerceIn(0f, 1f) * 4f)
                shift = SystemClock.uptimeMillis() - t0 - k * stepMs
                invalidate()
            }
        }
        return true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        postInvalidateOnAnimation()
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val total = stepMs * 5 + 1800L
        val tt = ((SystemClock.uptimeMillis() - t0 - shift) % total + total) % total
        val pos = Math.min(tt.toFloat() / stepMs, 4f)
        val a = Math.min(pos.toInt(), 3)
        val f = if (pos >= 4f) 1f else ease3(pos - a)
        val cur = if (pos >= 4f) 4 else if (f > 0.5f) a + 1 else a
        val al = FloatArray(6)
        val cur6 = FloatArray(6)
        for (i in 0 until 6) {
            val v = lv(a, i) + (lv(Math.min(a + 1, 4), i) - lv(a, i)) * f
            cur6[i] = v
            al[i] = if (v > 0.02f) 0.3f + 0.7f * v else 0f
        }
        val sec = tt / 1000f
        val breath = 1f + 0.018f * Math.sin(sec * 2.4).toFloat()
        // impulso a ogni cambio di tappa: lampo e piccolo "zoom"
        val phaseFrac = if (pos >= 4f) 1f else pos - a
        val kick = if (phaseFrac > 0.35f && phaseFrac < 0.75f) Math.sin((phaseFrac - 0.35f) / 0.4f * Math.PI).toFloat() else 0f
        val box0 = RectF(10 * d, 6 * d, w - 10 * d, 226 * d)
        val sc = breath + 0.035f * kick
        val box = RectF(box0.centerX() - box0.width() / 2f * sc, box0.centerY() - box0.height() / 2f * sc, box0.centerX() + box0.width() / 2f * sc, box0.centerY() + box0.height() / 2f * sc)
        val glowA = (90 + 90 * kick + 25 * Math.sin(sec * 3.0).toFloat()).toInt().coerceIn(0, 255)
        pt.shader = RadialGradient(w / 2f, 116 * d, w * (0.5f + 0.12f * kick), Color.argb(glowA, 150, 130, 255), Color.argb(0, 150, 130, 255), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, 240 * d, pt)
        pt.shader = null
        // anello luminoso che si espande a ogni tappa
        if (kick > 0f) {
            pt.style = Paint.Style.STROKE
            pt.strokeWidth = 3f * d
            pt.color = Color.argb((160 * (1f - phaseFrac)).toInt().coerceIn(0, 255), 255, 226, 122)
            cv.drawCircle(w / 2f, 116 * d, (60 + 150 * phaseFrac) * d, pt)
            pt.style = Paint.Style.FILL
        }
        val avg = cur6.average().toFloat()
        BrainImg.draw(cv, ctx, pt, box, al, Brain.start(ctx) * 0.5f + avg * 0.5f)
        // scintille che salgono mentre il cervello guarisce
        for (k in 0 until 14) {
            val sp = (sec * 0.35f + k * 0.137f) % 1f
            val sx = w / 2f + Math.sin((k * 2.1 + sec * 0.8)).toFloat() * w * 0.30f
            val sy = (226f - 210f * sp) * d
            pt.color = Color.argb((190 * Math.sin(sp * Math.PI).toFloat() * (0.35f + 0.65f * avg)).toInt().coerceIn(0, 255), 255, 240, 170)
            cv.drawCircle(sx, sy, (1.4f + (k % 3)) * d, pt)
        }
        // indicatori: una barra per settore
        pt.textAlign = Paint.Align.LEFT
        for (i in 0 until 6) {
            val col = i % 2
            val row = i / 2
            val x = if (col == 0) 18f * d else w / 2f + 6f * d
            val y = (240f + row * 30f) * d
            val c = Color.parseColor(Brain.parts[i][2])
            val bw = w / 2f - 30 * d
            pt.color = Color.argb(50, 255, 255, 255)
            cv.drawRoundRect(RectF(x, y + 12 * d, x + bw, y + 18 * d), 3 * d, 3 * d, pt)
            pt.color = c
            cv.drawRoundRect(RectF(x, y + 12 * d, x + bw * cur6[i].coerceIn(0.02f, 1f), y + 18 * d), 3 * d, 3 * d, pt)
            pt.typeface = fm
            pt.textSize = 11.5f * d
            pt.color = Color.WHITE
            cv.drawText(L.t(Brain.parts[i][0]), x, y + 8 * d, pt)
            pt.textAlign = Paint.Align.RIGHT
            pt.typeface = fb
            cv.drawText((cur6[i] * 100).toInt().toString() + "%", x + bw, y + 8 * d, pt)
            pt.textAlign = Paint.Align.LEFT
        }
        // linea del tempo
        val x0 = 28 * d
        val x1 = w - 28 * d
        val ty = h - 50 * d
        pt.color = Color.argb(70, 255, 255, 255)
        cv.drawRoundRect(RectF(x0, ty - 3 * d, x1, ty + 3 * d), 3 * d, 3 * d, pt)
        pt.shader = LinearGradient(x0, 0f, x1, 0f, Color.parseColor("#FFE27A"), Color.parseColor("#FF8A1F"), Shader.TileMode.CLAMP)
        val px = x0 + (x1 - x0) * pos / 4f
        cv.drawRoundRect(RectF(x0, ty - 3 * d, px, ty + 3 * d), 3 * d, 3 * d, pt)
        pt.shader = null
        pt.textAlign = Paint.Align.CENTER
        for (i in 0..4) {
            val x = x0 + (x1 - x0) * i / 4f
            val on = pos >= i - 0.01f
            pt.color = if (on) Color.parseColor("#FFE27A") else Color.argb(120, 255, 255, 255)
            cv.drawCircle(x, ty, if (i == cur) 8 * d else 5 * d, pt)
            pt.typeface = if (i == cur) fb else fm
            pt.textSize = 12f * d
            cv.drawText(tick(i), x, ty + 24 * d, pt)
        }
        pt.typeface = fm
        pt.textSize = 14f * d
        pt.color = Color.parseColor("#FFE27A")
        pt.alpha = (255 * (0.55f + 0.45f * Math.min(1f, Math.abs(phaseFrac - 0.5f) * 2f + 0.2f))).toInt().coerceIn(0, 255)
        val cap = caption(cur)
        val words = cap.split(" ")
        var line = ""
        val lines = ArrayList<String>()
        for (wd in words) {
            val t2 = if (line.isEmpty()) wd else "$line $wd"
            if (pt.measureText(t2) > w - 40 * d && line.isNotEmpty()) {
                lines.add(line)
                line = wd
            } else line = t2
        }
        lines.add(line)
        // spazio riservato sotto le barre: nessuna sovrapposizione
        var y = 346 * d
        for (ln in lines) {
            cv.drawText(ln, w / 2f, y, pt)
            y += 19 * d
        }
        pt.alpha = 255
        pt.textAlign = Paint.Align.LEFT
        postInvalidateOnAnimation()
    }
}

/** Presentazione: cosa fanno i feed, cosa cambia con Argina, come cambia il cervello, perche' serve il permesso. */
class IntroActivity : Activity() {
    private lateinit var holder: FrameLayout
    private lateinit var next: TextView
    private lateinit var dots: LinearLayout
    private var page = 0
    private var only = false
    private val total = 5

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(L.wrap(newBase))
    }

    private fun dp(v: Int) = Kit.dp(this, v)

    private fun tv(s: String, sp: Float, color: Int, bold: Boolean): TextView {
        val t = Kit.label(this, s, sp, color, bold)
        t.gravity = Gravity.CENTER
        return t
    }

    private fun lp(top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(top) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L.init(this)
        window.statusBarColor = Color.parseColor("#1B1740")
        window.navigationBarColor = Color.parseColor("#2A2570")
        only = intent.getBooleanExtra("only", false)
        val root = FrameLayout(this)
        root.background = SoftBg(Color.parseColor("#1B1740"), Color.parseColor("#2A2570"), Color.parseColor("#3B2F8F"), Color.argb(90, 130, 100, 255), Color.argb(60, 255, 120, 180))
        root.fitsSystemWindows = true
        holder = FrameLayout(this)
        root.addView(holder, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).also { it.bottomMargin = dp(120) })
        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.VERTICAL
        bottom.gravity = Gravity.CENTER_HORIZONTAL
        bottom.setPadding(dp(22), 0, dp(22), dp(18))
        dots = LinearLayout(this)
        dots.gravity = Gravity.CENTER
        bottom.addView(dots, lp(0))
        next = Kit.button(this, "", Kit.Style.PRIMARY) { go() }
        bottom.addView(next, lp(12))
        val skip = tv(L.t("Salta"), 14f, Color.parseColor("#C9C2FF"), true)
        skip.setPadding(0, dp(12), 0, dp(4))
        skip.setOnClickListener { finishIntro() }
        bottom.addView(skip, lp(0))
        root.addView(bottom, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        setContentView(root)
        if (only) page = 3
        show(false)
    }

    private fun finishIntro() {
        Store.setB(this, "intro_seen", true)
        finish()
    }

    private fun go() {
        if (only || page >= total - 1) {
            finishIntro()
            return
        }
        page++
        show(true)
    }

    override fun onBackPressed() {
        if (!only && page > 0) {
            page--
            show(true)
        } else finishIntro()
    }

    private fun bullets(col: LinearLayout, items: Array<String>, mark: String, color: Int) {
        for (s in items) {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.setPadding(dp(14), dp(11), dp(14), dp(11))
            val g = android.graphics.drawable.GradientDrawable()
            g.cornerRadius = dp(16).toFloat()
            g.setColor(Color.argb(38, 255, 255, 255))
            r.background = g
            r.addView(tv(mark, 18f, color, true), LinearLayout.LayoutParams(dp(30), ViewGroup.LayoutParams.WRAP_CONTENT))
            val t = Kit.label(this, s, 14.5f, Color.WHITE, false)
            r.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            col.addView(r, lp(8))
        }
    }

    private fun pose(col: LinearLayout, name: String, size: Int) {
        ArtPack.get(this, "pose_" + name + "_01")?.let { bmp ->
            val iv = ImageView(this)
            iv.setImageBitmap(bmp)
            iv.adjustViewBounds = true
            col.addView(iv, LinearLayout.LayoutParams(dp(size), dp(size)).also { it.gravity = Gravity.CENTER_HORIZONTAL; it.topMargin = dp(6) })
        }
    }

    private fun build(i: Int): View {
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(22), dp(24), dp(22), dp(10))
        sv.addView(col)
        when (i) {
            0 -> {
                col.addView(tv(L.t("Quanto tempo ti rubano?"), 28f, Color.WHITE, true), lp(0))
                pose(col, "think", 190)
                col.addView(tv(L.t("Feed infiniti, Shorts e Reels sono fatti per non farti smettere."), 16f, Color.parseColor("#E5E1FF"), false), lp(6))
                col.addView(tv(L.t("Se ne perdi 2 ore al giorno, in un anno sono più di 30 giorni interi."), 18f, Color.parseColor("#FFE27A"), true), lp(18))
                col.addView(tv(L.t("Giorni che non tornano. Argina serve a riprenderli."), 15f, Color.parseColor("#C9C2FF"), false), lp(14))
            }
            1 -> {
                col.addView(tv(L.t("Cosa può fare lo scroll continuo"), 26f, Color.WHITE, true), lp(0))
                col.addView(tv(L.t("L'uso eccessivo è spesso legato a questi effetti:"), 14f, Color.parseColor("#C9C2FF"), false), lp(6))
                bullets(col, arrayOf(
                    L.t("Attenzione più corta: faticare a restare su una cosa sola."),
                    L.t("Sonno peggiore, soprattutto se scrolli prima di dormire."),
                    L.t("Umore: confronti continui con vite che sembrano perfette."),
                    L.t("Tempo che sparisce senza che te ne accorga."),
                    L.t("Meno pazienza: le cose lente sembrano noiose.")
                ), "✕", Color.parseColor("#FF8FB1"))
            }
            2 -> {
                col.addView(tv(L.t("Cosa cambia con Argina"), 26f, Color.WHITE, true), lp(0))
                pose(col, "celebrate", 150)
                bullets(col, arrayOf(
                    L.t("Blocca Shorts, Reels e feed infiniti. I tuoi video restano liberi."),
                    L.t("Ti mostra il tempo che riconquisti, senza numeri inventati."),
                    L.t("Il cervello recupera zona dopo zona, e lo vedi."),
                    L.t("Serie, obiettivi del giorno e premi per restare costante."),
                    L.t("Una giornata storta non cancella i tuoi progressi.")
                ), "✓", Color.parseColor("#2BD9A0"))
            }
            3 -> {
                col.addView(tv(L.t("Come cambierà il tuo cervello"), 26f, Color.WHITE, true), lp(0))
                col.addView(BrainTimeline(this), lp(8))
                col.addView(tv(L.t("Esempio indicativo di come Argina misura i tuoi progressi. Non è una diagnosi."), 12f, Color.parseColor("#9A93D6"), false), lp(4))
            }
            else -> {
                col.addView(tv(L.t("Per misurare il tempo vero"), 26f, Color.WHITE, true), lp(0))
                pose(col, "key", 170)
                bullets(col, arrayOf(
                    L.t("Argina legge solo quanto tempo passi nelle app, non cosa guardi."),
                    L.t("I dati restano sul tuo telefono."),
                    L.t("Il permesso è facoltativo, ma rende tempo risparmiato e cervello precisi."),
                    L.t("Lo attivi dalla Home quando vuoi.")
                ), "•", Color.parseColor("#FFE27A"))
                col.addView(tv(L.t("Scegli la tua modalità"), 20f, Color.WHITE, true), lp(22))
                col.addView(tv(L.t("Più è severa, più guadagni. Puoi cambiarla dalle impostazioni."), 13f, Color.parseColor("#C9C2FF"), false), lp(4))
                val mn = arrayOf(L.t("Strict"), L.t("Media"), L.t("Easy"))
                val md = arrayOf(L.t("Recupero 10 min · punti ×1,5 · più premi"), L.t("Recupero 20 min · punti normali"), L.t("Recupero 30 min · punti ×0,5"))
                val btns = ArrayList<TextView>()
                for (k in 0..2) {
                    val b = Kit.button(this, mn[k] + " · " + md[k], if (Level.get(this) == k) Kit.Style.PRIMARY else Kit.Style.OUTLINE) {
                        Level.set(this, k, true)
                        show(false)
                    }
                    col.addView(b, lp(8))
                }
            }
        }
        return sv
    }

    private fun show(anim: Boolean) {
        val v = build(page)
        val old = if (holder.childCount > 0) holder.getChildAt(0) else null
        holder.addView(v)
        if (anim) {
            v.alpha = 0f
            v.translationX = dp(40).toFloat()
            v.animate().alpha(1f).translationX(0f).setDuration(260).start()
            old?.animate()?.alpha(0f)?.setDuration(180)?.withEndAction { holder.removeView(old) }?.start()
        } else old?.let { holder.removeView(it) }
        next.text = if (only) L.t("Chiudi") else if (page >= total - 1) L.t("Inizia") else L.t("Avanti")
        dots.removeAllViews()
        if (!only) for (k in 0 until total) {
            val dv = View(this)
            val g = android.graphics.drawable.GradientDrawable()
            g.shape = android.graphics.drawable.GradientDrawable.OVAL
            g.setColor(if (k == page) Color.parseColor("#FFE27A") else Color.argb(90, 255, 255, 255))
            dv.background = g
            dots.addView(dv, LinearLayout.LayoutParams(dp(if (k == page) 10 else 7), dp(if (k == page) 10 else 7)).also { it.setMargins(dp(4), 0, dp(4), 0) })
        }
    }
}

/** Collezione di Argi: ogni traguardo sblocca una posa e un titolo. */
object Keepsakes {
    class Item(val pose: String, val title: String, val how: String, val done: Boolean)

    fun items(c: Context): List<Item> {
        val best = Streak.best(c)
        val md = try {
            Brain.model(c).average()
        } catch (e: Exception) {
            0.0
        }
        return listOf(
            Item("wave", L.t("Nuovo arrivato"), L.t("Installa Argina"), true),
            Item("thumb", L.t("Primo giorno"), L.t("Fai 1 giorno senza feed"), best >= 1),
            Item("flame", L.t("In fiamme"), L.t("Serie di 5 giorni"), best >= 5),
            Item("climb", L.t("Scalatore"), L.t("Serie di 7 giorni"), best >= 7),
            Item("gold", L.t("Una cosa seria"), L.t("Serie di 14 giorni"), best >= 14),
            Item("crown", L.t("Custode del tempo"), L.t("Serie di 30 giorni"), best >= 30),
            Item("notebook", L.t("Scrittore"), L.t("Scrivi 7 pagine nel quaderno"), Diary.count(c) >= 7),
            Item("hourglass", L.t("Dieci ore tue"), L.t("Riconquista 10 ore"), Stats.minutesTotal(c) >= 600),
            Item("trophy", L.t("Settimana d'oro"), L.t("5 giorni puliti in una settimana"), Store.l(c, "wk_rew", -1L) >= 0L),
            Item("medal", L.t("Veterano"), L.t("Raggiungi il livello 5"), Game.level(c) >= 5),
            Item("brain", L.t("Mente lucida"), L.t("Cervello recuperato al 50%"), md >= 0.5)
        )
    }

    fun title(c: Context): String {
        val l = items(c).filter { it.done }
        return if (l.isEmpty()) L.t("Nuovo arrivato") else l.last().title
    }

    /** Nuovo ricordo sbloccato dall'ultima volta: restituisce il titolo, una sola volta. */
    fun fresh(c: Context): String? {
        val l = items(c).filter { it.done }
        val seen = Store.i(c, "col_seen", 0)
        if (seen == 0) {
            Store.setI(c, "col_seen", l.size)
            return null
        }
        if (l.size > seen) {
            Store.setI(c, "col_seen", l.size)
            return l.last().title
        }
        return null
    }
}
