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
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Widgets.updateAll(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: android.os.Bundle) {
        Widgets.updateAll(context)
    }
}

class StatsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Widgets.updateAll(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: android.os.Bundle) {
        Widgets.updateAll(context)
    }
}

/** Widget per la Home: tutta la grafica e' disegnata in un'unica immagine ad alta definizione. */
object Widgets {
    private fun open(c: Context): PendingIntent {
        val i = Intent(c, PanelActivity::class.java)
        i.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun sig(c: Context): String =
        listOf(Streak.current(c), Stats.today(c), Stats.minutesTotal(c), Game.level(c), Game.shields(c), Argi.exprNow(c).name, L.lang).joinToString("|")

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
                mgr.updateAppWidget(id, v)
            }
            for (id in mgr.getAppWidgetIds(ComponentName(ctx, StatsWidget::class.java))) {
                val v = RemoteViews(ctx.packageName, R.layout.widget_stats)
                val sz = sizeOf(ctx, mgr, id, 840, 420)
                v.setImageViewBitmap(R.id.art, art(ctx, sz[0], sz[1], true))
                v.setOnClickPendingIntent(R.id.root, open(ctx))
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

    private fun rowBar(cv: Canvas, p: Paint, x: Float, y: Float, w: Float, hh: Float, frac: Float, color: Int) {
        p.color = Color.parseColor("#E6EEF6")
        cv.drawRoundRect(RectF(x, y, x + w, y + hh), hh / 2f, hh / 2f, p)
        val f = Math.max(hh, w * frac.coerceIn(0f, 1f))
        if (frac > 0f) {
            p.color = color
            cv.drawRoundRect(RectF(x, y, x + f, y + hh), hh / 2f, hh / 2f, p)
            p.color = Color.argb(70, 255, 255, 255)
            cv.drawRoundRect(RectF(x + hh * 0.4f, y + hh * 0.18f, x + f - hh * 0.4f, y + hh * 0.42f), hh * 0.2f, hh * 0.2f, p)
        }
    }

    private fun nextStep(n: Int): Int {
        for (s in Streak.steps) if (n < s) return s
        return Streak.steps[Streak.steps.size - 1]
    }

    fun art(ctx: Context, w: Int, h: Int, wide: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val n = Streak.current(ctx)
        val fire = n >= 5
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val ink = Color.parseColor("#1F3347")
        val dimc = Color.parseColor("#6F859B")
        val rr = Math.min(w, h) * 0.18f
        val box = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val clip = Path()
        clip.addRoundRect(box, rr, rr, Path.Direction.CW)
        cv.clipPath(clip)

        // fondo chiaro con un velo di colore in alto, come i widget piu' puliti
        val top = if (fire) Color.parseColor("#FFEBD2") else Color.parseColor("#DFF2FF")
        p.shader = LinearGradient(0f, 0f, w, h, top, if (fire) Color.parseColor("#FFF8EC") else Color.parseColor("#F4FBFF"), Shader.TileMode.CLAMP)
        cv.drawRect(box, p)
        p.shader = null
        // alone di luce morbida nell'angolo superiore
        p.shader = android.graphics.RadialGradient(w * 0.18f, h * 0.18f, Math.max(w, h) * 0.72f,
            intArrayOf(Color.argb(95, 255, 255, 255), Color.argb(0, 255, 255, 255)), null, Shader.TileMode.CLAMP)
        cv.drawRect(box, p)
        p.shader = null

        val st = Argi.still(ctx, Argi.exprNow(ctx))
        val pt = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val accent = if (fire) Color.parseColor("#FF8A1F") else Color.parseColor("#2BD9A0")

        if (!wide) {
            val sz = Math.min(w * 0.88f, h * 0.70f)
            if (st != null) cv.drawBitmap(st, android.graphics.Rect(0, 0, st.width, (st.height * 0.78f).toInt()),
                RectF((w - sz) / 2f, h * 0.01f, (w - sz) / 2f + sz, h * 0.01f + sz), pt)
            val label = if (n == 0) L.t("Inizia oggi") else if (n == 1) L.t("1 giorno") else L.f("%d giorni", n)
            fit(ctx, cv, label, w * 0.09f, h * 0.835f, w * 0.82f, h * 0.075f, ink, false, true)
            val nx = nextStep(n)
            rowBar(cv, p, w * 0.09f, h * 0.87f, w * 0.82f, h * 0.075f, n.toFloat() / nx, accent)
        } else {
            val sz = Math.min(h * 1.18f, w * 0.46f)
            if (st != null) {
                // Close-up: Argi diventa il fulcro del widget, senza schiacciarsi nelle statistiche.
                cv.save()
                cv.clipRect(0f, 0f, w * 0.43f, h)
                cv.drawBitmap(st, android.graphics.Rect(0, 0, st.width, (st.height * 0.78f).toInt()),
                    RectF(-w * 0.055f, -h * 0.055f, -w * 0.055f + sz * 1.22f, -h * 0.055f + sz * 1.22f), pt)
                cv.restore()
            }
            val x0 = Math.max(sz * 0.78f + w * 0.025f, w * 0.40f)
            val x1 = w * 0.955f
            val rows = 2
            val rh = h * 0.36f
            val y0 = (h - rh * rows) / 2f
            val nx = nextStep(n)
            val fracs = floatArrayOf(n.toFloat() / nx, Stats.minutesTotal(ctx) / (Stats.baseline(ctx) * 30f).coerceAtLeast(1f))
            val cols = intArrayOf(Color.parseColor("#2BD9A0"), Color.parseColor("#FF9B42"))
            val ico = intArrayOf(R.drawable.ai_flame, R.drawable.ai_target)
            val vals = arrayOf(
                if (n == 0) "0" else L.f("%d gg", n),
                Stats.hours(Stats.minutesTotal(ctx))
            )
            val isz = rh * 0.80f
            val tw = (x1 - x0) * 0.24f
            for (i in 0 until rows) {
                val cy = y0 + rh * i + rh / 2f
                val b = ArtCache.get(ctx, ico[i])
                if (b != null) cv.drawBitmap(b, null, RectF(x0, cy - isz / 2f, x0 + isz, cy + isz / 2f), pt)
                val bx = x0 + isz + w * 0.02f
                val bw = x1 - tw - bx - w * 0.01f
                rowBar(cv, p, bx, cy - rh * 0.17f, bw, rh * 0.34f, fracs[i], cols[i])
                fit(ctx, cv, vals[i], x1 - tw, cy + rh * 0.14f, tw, rh * 0.42f, ink, false, true)
            }
        }
        return bmp
    }
}
