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
}

class StatsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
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
        listOf(Streak.current(c), Stats.today(c), Stats.total(c), Mascot.moodNow(c).name, L.lang, Game.themeId(c)).joinToString("|")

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

    fun updateAll(c: Context) {
        try {
            val ctx = c.applicationContext
            L.init(ctx)
            val mgr = AppWidgetManager.getInstance(ctx)
            for (id in mgr.getAppWidgetIds(ComponentName(ctx, StreakWidget::class.java))) {
                val v = RemoteViews(ctx.packageName, R.layout.widget_streak)
                v.setImageViewBitmap(R.id.art, art(ctx, 420, 420, false))
                v.setOnClickPendingIntent(R.id.root, open(ctx))
                mgr.updateAppWidget(id, v)
            }
            for (id in mgr.getAppWidgetIds(ComponentName(ctx, StatsWidget::class.java))) {
                val v = RemoteViews(ctx.packageName, R.layout.widget_stats)
                v.setImageViewBitmap(R.id.art, art(ctx, 840, 420, true))
                v.setOnClickPendingIntent(R.id.root, open(ctx))
                mgr.updateAppWidget(id, v)
            }
        } catch (e: Exception) {
        }
    }

    private fun fit(cv: Canvas, t: String, x: Float, y: Float, maxW: Float, size: Float, color: Int, center: Boolean, bold: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = color
        p.typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        p.textSize = size
        val w = p.measureText(t)
        if (w > maxW) p.textSize = size * maxW / w
        p.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        cv.drawText(t, x, y, p)
    }

    fun art(ctx: Context, w: Int, h: Int, wide: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val n = Streak.current(ctx)
        val fire = n >= 5
        val mood = Mascot.moodNow(ctx)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val rr = h * 0.13f
        val box = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val clip = Path()
        clip.addRoundRect(box, rr, rr, Path.Direction.CW)
        cv.clipPath(clip)

        val cols = if (fire) intArrayOf(Color.parseColor("#FFC107"), Color.parseColor("#FF6A1A"), Color.parseColor("#D92B2B"))
        else Game.theme(ctx).let { intArrayOf(it.a, it.b, it.c) }
        p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), cols, null, Shader.TileMode.CLAMP)
        cv.drawRect(box, p)
        p.shader = null
        p.color = Color.argb(46, 255, 255, 255)
        cv.drawCircle(w * 0.12f, -h * 0.05f, h * 0.75f, p)
        p.color = Color.argb(28, 255, 255, 255)
        cv.drawCircle(w * 0.95f, h * 1.05f, h * 0.6f, p)

        val num = if (n >= 1) "🔥 $n" else "🌱 0"
        val word = if (n == 1) L.t("giorno senza scroll") else L.t("giorni senza scroll")
        val white = Color.WHITE
        val soft = Color.argb(230, 255, 255, 255)

        if (!wide) {
            val m = Mascot.bitmap(ctx, mood, 2)
            val s = h * 0.50f
            cv.drawBitmap(m, null, RectF((w - s) / 2f, h * 0.03f, (w + s) / 2f, h * 0.03f + s), Paint(Paint.FILTER_BITMAP_FLAG))
            fit(cv, num, w / 2f, h * 0.80f, w * 0.88f, h * 0.27f, white, true, true)
            fit(cv, word, w / 2f, h * 0.93f, w * 0.88f, h * 0.075f, soft, true, false)
        } else {
            val m = Mascot.bitmap(ctx, mood, 1)
            val s = h * 0.86f
            cv.drawBitmap(m, null, RectF(h * 0.05f, h * 0.10f, h * 0.05f + s, h * 0.10f + s), Paint(Paint.FILTER_BITMAP_FLAG))
            val x0 = h * 0.98f
            val mw = w - x0 - h * 0.08f
            fit(cv, num, x0, h * 0.40f, mw, h * 0.30f, white, false, true)
            fit(cv, word, x0, h * 0.52f, mw, h * 0.09f, soft, false, false)
            p.color = Color.argb(70, 255, 255, 255)
            cv.drawRect(x0, h * 0.58f, x0 + mw, h * 0.585f, p)
            fit(cv, L.f("%d chiusure oggi", Stats.today(ctx)), x0, h * 0.72f, mw, h * 0.10f, white, false, true)
            fit(cv, L.f("circa %s risparmiati", Stats.hours(Stats.minutesToday(ctx))), x0, h * 0.82f, mw, h * 0.08f, soft, false, false)
            val r = h * 0.032f
            for (i in 0 until 7) {
                val cx = x0 + r + i * (r * 2f + h * 0.03f)
                p.color = if (i < n) white else Color.argb(80, 255, 255, 255)
                cv.drawCircle(cx, h * 0.93f, r, p)
            }
        }
        return bmp
    }
}
