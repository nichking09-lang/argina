package it.muro.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.RemoteViews

class StreakWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Widgets.ACTION_POKE) Widgets.onPoke(context.applicationContext, goAsync()) else super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Widgets.updateAll(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: android.os.Bundle) {
        Widgets.updateAll(context)
    }
}

class StatsWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Widgets.ACTION_POKE) Widgets.onPoke(context.applicationContext, goAsync()) else super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Widgets.updateAll(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: android.os.Bundle) {
        Widgets.updateAll(context)
    }
}

/** Widget per la Home: tutta la grafica e' disegnata in un'unica immagine ad alta definizione. */
object Widgets {
    const val ACTION_POKE = "it.muro.app.WIDGET_POKE"

    private fun pokePI(c: Context, cls: Class<*>): PendingIntent {
        val i = Intent(c, cls)
        i.action = ACTION_POKE
        return PendingIntent.getBroadcast(c, if (cls == StreakWidget::class.java) 11 else 12, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Tocchi Argi sul widget: per qualche secondo e' contento e luccica. */
    fun onPoke(c: Context, r: android.content.BroadcastReceiver.PendingResult?) {
        Store.setL(c, "wg_poke", System.currentTimeMillis() + 2600L)
        updateAll(c)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            updateAll(c)
            r?.finish()
        }, 2700L)
    }

    private fun open(c: Context): PendingIntent {
        val i = Intent(c, PanelActivity::class.java)
        i.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun sig(c: Context): String =
        listOf(Streak.current(c), Stats.today(c), Stats.minutesToday(c), Game.level(c), Game.shields(c), Argi.exprNow(c).name, L.lang).joinToString("|")

    /** Aggiorna i widget solo se qualcosa e' cambiato. Costa poco: si puo' chiamare spesso. */
    fun refreshIfChanged(c: Context) {
        try {
            val ctx = c.applicationContext
            val s = sig(ctx)
            if (s == Store.s(ctx, "wg_sig")) return
            Store.setS(ctx, "wg_sig", s)
            updateAll(ctx)
        } catch (e: Exception) {
        }
    }

    /** Dimensione reale del widget in pixel: si disegna a quella misura, cosi' non viene mai schiacciato. */
    private fun sizeOf(ctx: Context, mgr: AppWidgetManager, id: Int, defW: Int, defH: Int): IntArray {
        var w = defW
        var h = defH
        try {
            val o = mgr.getAppWidgetOptions(id)
            val d = ctx.resources.displayMetrics.density
            val mw = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val mh = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            if (mw > 0 && mh > 0) {
                w = (mw * d).toInt()
                h = (mh * d).toInt()
            }
        } catch (e: Exception) {
        }
        val big = Math.max(w, h)
        if (big > 900) {
            val k = 900f / big
            w = (w * k).toInt()
            h = (h * k).toInt()
        }
        return intArrayOf(Math.max(w, 200), Math.max(h, 200))
    }

    fun updateAll(c: Context) {
        try {
            val ctx = c.applicationContext
            L.init(ctx)
            val mgr = AppWidgetManager.getInstance(ctx)
            for (id in mgr.getAppWidgetIds(ComponentName(ctx, StreakWidget::class.java))) {
                val v = RemoteViews(ctx.packageName, R.layout.widget_streak)
                val sz = sizeOf(ctx, mgr, id, 420, 420)
                v.setImageViewBitmap(R.id.art, art(ctx, sz[0], sz[1], false))
                v.setOnClickPendingIntent(R.id.root, open(ctx))
                v.setOnClickPendingIntent(R.id.poke, pokePI(ctx, StreakWidget::class.java))
                mgr.updateAppWidget(id, v)
            }
            for (id in mgr.getAppWidgetIds(ComponentName(ctx, StatsWidget::class.java))) {
                val v = RemoteViews(ctx.packageName, R.layout.widget_stats)
                val sz = sizeOf(ctx, mgr, id, 840, 420)
                v.setImageViewBitmap(R.id.art, art(ctx, sz[0], sz[1], true))
                v.setOnClickPendingIntent(R.id.root, open(ctx))
                v.setOnClickPendingIntent(R.id.poke, pokePI(ctx, StatsWidget::class.java))
                mgr.updateAppWidget(id, v)
            }
        } catch (e: Exception) {
        }
    }

    private fun font(ctx: Context, bold: Boolean): Typeface {
        return try {
            ctx.resources.getFont(if (bold) R.font.poppins_bold else R.font.poppins_medium)
        } catch (e: Exception) {
            Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun fit(ctx: Context, cv: Canvas, t: String, x: Float, y: Float, maxW: Float, size: Float, color: Int, center: Boolean, bold: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = color
        p.typeface = font(ctx, bold)
        p.textSize = size
        val w = p.measureText(t)
        if (w > maxW) p.textSize = size * maxW / w
        p.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        cv.drawText(t, x, y, p)
    }

    fun pokeActive(c: Context): Boolean = System.currentTimeMillis() < Store.l(c, "wg_poke")

    private fun group(e: Expr): Int = when (e) {
        Expr.IRRITATED, Expr.ANGRY, Expr.FURIOUS, Expr.SUSPICIOUS -> 2
        Expr.SAD, Expr.WORRIED, Expr.SLEEPY, Expr.SLEEP -> 1
        else -> 0
    }

    /** Ritaglia una zona del disegno di Argi (in frazioni) per riempire un rettangolo senza deformarlo. */
    private fun crop(cv: Canvas, bmp: Bitmap, dst: RectF, cx: Float, cy: Float, wFrac: Float) {
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val sw = bw * wFrac
        val sh = sw * dst.height() / dst.width()
        var l = cx * bw - sw / 2f
        var t = cy * bh - sh / 2f
        if (l < 0f) l = 0f
        if (t < 0f) t = 0f
        if (l + sw > bw) l = bw - sw
        if (t + sh > bh) t = bh - sh
        val src = android.graphics.Rect(l.toInt(), t.toInt(), (l + sw).toInt(), (t + sh).toInt())
        cv.drawBitmap(bmp, src, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    fun art(ctx: Context, w: Int, h: Int, wide: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val n = Streak.current(ctx)
        val poke = pokeActive(ctx)
        val base = Argi.exprNow(ctx)
        val grp = group(base)
        val seed = (System.currentTimeMillis() / (3L * 3600_000L)).toInt() + (if (wide) 1 else 0)
        val goodList = arrayOf(Expr.HAPPY, Expr.JOY, Expr.PROUD, Expr.SHY, Expr.SURPRISED, if (n >= 5) Expr.FIRE else Expr.HAPPY)
        val sadList = arrayOf(Expr.SAD, Expr.WORRIED, Expr.SLEEPY)
        val badList = arrayOf(Expr.IRRITATED, Expr.ANGRY, Expr.SUSPICIOUS, Expr.FURIOUS)
        val expr = if (poke) Expr.JOY else when (grp) {
            2 -> badList[Math.abs(seed) % badList.size]
            1 -> sadList[Math.abs(seed) % sadList.size]
            else -> if (base == Expr.FIRE) Expr.FIRE else goodList[Math.abs(seed) % goodList.size]
        }
        val mode = if (poke) 0 else Math.abs(seed / 2) % 3
        val theme = Game.themeSel(ctx)
        val c1: Int
        val c2: Int
        if (poke) {
            c1 = Color.parseColor("#C25A00"); c2 = Color.parseColor("#FFC83D")
        } else if (grp == 2) {
            c1 = Color.parseColor("#4A0F18"); c2 = Color.parseColor("#D2453F")
        } else if (grp == 1) {
            c1 = Color.parseColor("#232B3A"); c2 = Color.parseColor("#5E7089")
        } else when (theme) {
            1 -> { c1 = Color.parseColor("#6A2380"); c2 = Color.parseColor("#FF7A45") }
            2 -> { c1 = Color.parseColor("#090C2B"); c2 = Color.parseColor("#4A32A0") }
            3 -> { c1 = Color.parseColor("#0C4429"); c2 = Color.parseColor("#4FB06B") }
            else -> if (n >= 5) { c1 = Color.parseColor("#7A2E08"); c2 = Color.parseColor("#FF8A1F") } else { c1 = Color.parseColor("#0E3A66"); c2 = Color.parseColor("#1FA3C9") }
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val rr = Math.min(w, h) * 0.16f
        val box = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val clip = Path()
        clip.addRoundRect(box, rr, rr, Path.Direction.CW)
        cv.clipPath(clip)

        p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), c1, c2, Shader.TileMode.CLAMP)
        cv.drawRect(box, p)
        p.shader = null

        val st = Argi.still(ctx, expr)
        val pt = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (st != null) {
            if (mode == 0) {
                // il viso riempie tutto lo sfondo
                crop(cv, st, box, 0.5f, 0.40f, if (wide) 0.62f else 0.50f)
            } else if (mode == 1) {
                // solo gli occhi, enormi
                crop(cv, st, box, 0.5f, 0.375f, if (wide) 0.50f else 0.40f)
            } else {
                // tutto Argi, grande, che esce dal bordo
                val sz = if (wide) h * 1.25f else w * 0.95f
                val x0 = if (wide) w - sz * 0.88f else (w - sz) / 2f
                val y0 = if (wide) h - sz * 0.92f else h * 0.02f
                cv.drawBitmap(st, null, RectF(x0, y0, x0 + sz, y0 + sz), pt)
            }
        }
        // velo colore: legge meglio il testo e da' profondita'
        p.shader = if (wide) LinearGradient(0f, 0f, w * 0.75f, 0f, Color.argb(if (mode == 2) 60 else 200, Color.red(c1), Color.green(c1), Color.blue(c1)), Color.argb(0, Color.red(c1), Color.green(c1), Color.blue(c1)), Shader.TileMode.CLAMP)
        else LinearGradient(0f, h * 0.35f, 0f, h.toFloat(), Color.argb(0, Color.red(c1), Color.green(c1), Color.blue(c1)), Color.argb(235, Color.red(c1), Color.green(c1), Color.blue(c1)), Shader.TileMode.CLAMP)
        cv.drawRect(box, p)
        // vignetta
        p.shader = android.graphics.RadialGradient(w / 2f, h / 2f, Math.max(w, h) * 0.75f, Color.argb(0, 0, 0, 0), Color.argb(90, 0, 0, 0), Shader.TileMode.CLAMP)
        cv.drawRect(box, p)
        // fascio di luce dall'alto
        p.shader = LinearGradient(0f, 0f, w * 0.5f, h * 0.7f, Color.argb(46, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        val beam = Path()
        beam.moveTo(w * 0.05f, 0f)
        beam.lineTo(w * 0.42f, 0f)
        beam.lineTo(w * 0.70f, h.toFloat())
        beam.lineTo(w * 0.22f, h.toFloat())
        beam.close()
        cv.drawPath(beam, p)
        p.shader = null
        // bokeh
        val rb = java.util.Random(seed.toLong())
        for (i in 0 until 6) {
            p.color = Color.argb(22 + rb.nextInt(22), 255, 255, 255)
            cv.drawCircle(rb.nextFloat() * w, rb.nextFloat() * h, Math.min(w, h) * (0.03f + rb.nextFloat() * 0.07f), p)
        }
        if (poke) {
            for (i in 0 until 14) {
                p.color = Color.argb(220, 255, 240, 160)
                val sx = rb.nextFloat() * w
                val sy = rb.nextFloat() * h
                val q = Math.min(w, h) * (0.012f + rb.nextFloat() * 0.02f)
                cv.drawRect(sx - q * 2.2f, sy - q * 0.5f, sx + q * 2.2f, sy + q * 0.5f, p)
                cv.drawRect(sx - q * 0.5f, sy - q * 2.2f, sx + q * 0.5f, sy + q * 2.2f, p)
            }
        }

        // testi: serie e tempo risparmiato
        val white = Color.WHITE
        val soft = Color.argb(230, 255, 255, 255)
        val fl = ArtCache.get(ctx, R.drawable.ai_flame)
        val num = if (n == 0) L.t("Inizia oggi") else "" + n
        val unit = if (n == 0) "" else if (n == 1) L.t("giorno di serie") else L.t("giorni di serie")
        val tot = L.f("circa %s risparmiate", Stats.hours(Stats.minutesTotal(ctx)))
        val tod = L.f("oggi %s", Stats.hours(Stats.minutesToday(ctx)))
        if (!wide) {
            val x0 = w * 0.08f
            if (fl != null) cv.drawBitmap(fl, null, RectF(x0, h * 0.60f, x0 + h * 0.15f, h * 0.60f + h * 0.15f), pt)
            fit(ctx, cv, num, x0 + h * 0.17f, h * 0.735f, w * 0.7f, h * 0.17f, white, false, true)
            fit(ctx, cv, unit, x0, h * 0.815f, w * 0.84f, h * 0.06f, soft, false, false)
            val chip = RectF(x0, h * 0.85f, w - x0, h * 0.85f + h * 0.095f)
            p.color = Color.argb(70, 255, 255, 255)
            cv.drawRoundRect(chip, h * 0.05f, h * 0.05f, p)
            fit(ctx, cv, tot, x0 + h * 0.03f, h * 0.85f + h * 0.067f, w * 0.84f - h * 0.06f, h * 0.05f, white, false, true)
        } else {
            val x0 = w * 0.06f
            if (fl != null) cv.drawBitmap(fl, null, RectF(x0, h * 0.14f, x0 + h * 0.26f, h * 0.14f + h * 0.26f), pt)
            fit(ctx, cv, num, x0 + h * 0.30f, h * 0.40f, w * 0.40f, h * 0.30f, white, false, true)
            fit(ctx, cv, unit, x0 + 0f, h * 0.54f, w * 0.46f, h * 0.09f, soft, false, false)
            val chip = RectF(x0, h * 0.62f, x0 + w * 0.48f, h * 0.62f + h * 0.2f)
            p.color = Color.argb(70, 255, 255, 255)
            cv.drawRoundRect(chip, h * 0.1f, h * 0.1f, p)
            fit(ctx, cv, tot, x0 + h * 0.06f, h * 0.62f + h * 0.085f, w * 0.48f - h * 0.12f, h * 0.075f, white, false, true)
            fit(ctx, cv, tod, x0 + h * 0.06f, h * 0.62f + h * 0.165f, w * 0.48f - h * 0.12f, h * 0.06f, soft, false, false)
        }
        return bmp
    }
}
