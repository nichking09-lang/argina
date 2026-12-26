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
            AppIcon.refresh(ctx)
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

    private fun cover(cv: Canvas, bmp: Bitmap, dst: RectF, fx: Float, fy: Float, zoom: Float) {
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val sc = Math.max(dst.width() / bw, dst.height() / bh) * zoom
        val sw = Math.min(bw, dst.width() / sc)
        val sh = Math.min(bh, dst.height() / sc)
        val l = (fx * bw - sw / 2f).coerceIn(0f, bw - sw)
        val t = (fy * bh - sh / 2f).coerceIn(0f, bh - sh)
        cv.drawBitmap(bmp, android.graphics.Rect(l.toInt(), t.toInt(), (l + sw).toInt(), (t + sh).toInt()), dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    private val goodPoses = arrayOf("happy", "celebrate", "dance", "wave", "thumb", "flag", "sunglasses", "crown", "wall", "hourglass", "shield", "treasure", "sideways", "peek")
    private val sadPoses = arrayOf("sad", "alone", "droop", "lying", "rain", "worried", "sleep", "cold", "broken", "hungry", "cloud", "yawn", "hot", "corner")
    private val badPoses = arrayOf("angry", "suspicious", "crossed", "stare", "shocked", "stare")

    fun art(ctx: Context, w: Int, h: Int, wide: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val n = Streak.current(ctx)
        val base = Argi.exprNow(ctx)
        val grp = group(base)
        val seed = Math.abs((System.currentTimeMillis() / (3L * 3600_000L)).toInt() * 31 + (if (wide) 7 else 0) + n)
        val theme = Game.themeSel(ctx)

        // posa del giorno secondo l'umore
        val list = ArrayList<String>()
        for (x in when (grp) { 2 -> badPoses; 1 -> sadPoses; else -> goodPoses }) list.add(x)
        if (grp == 0 && n >= 5) { list.add("flame"); list.add("flame") }
        if (grp == 0 && n >= 14) { list.add("gold"); list.add("crown") }
        if (grp == 0 && n >= 7) list.add("climb")
        val pose = list[seed % list.size]
        val mode = (seed / 3) % 4 // 0 viso intero, 1 solo occhi, 2 posa intera, 3 posa intera

        // sfondo
        val bgName = when {
            theme == 1 -> "bg_sunrise"
            theme == 2 -> "bg_night"
            theme == 3 -> "bg_forest"
            grp == 2 -> if (seed % 2 == 0) "bg_magma" else "bg_storm"
            grp == 1 -> arrayOf("bg_storm", "bg_night", "bg_icy")[seed % 3]
            n >= 14 -> "bg_golden"
            else -> arrayOf("bg_cobalt", "bg_sunrise", "bg_teal", "bg_mint", "bg_rose", "bg_lavender")[seed % 6]
        }
        val box = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val rr = Math.min(w, h) * 0.16f
        val clip = Path()
        clip.addRoundRect(box, rr, rr, Path.Direction.CW)
        cv.clipPath(clip)
        val bgB = ArtPack.get(ctx, if (wide) bgName + "_wide_01" else bgName + "_01") ?: ArtPack.get(ctx, bgName + "_01")
        if (bgB != null) cover(cv, bgB, box, 0.5f, 0.5f, 1f) else {
            p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), Color.parseColor("#0E3A66"), Color.parseColor("#1FA3C9"), Shader.TileMode.CLAMP)
            cv.drawRect(box, p)
            p.shader = null
        }

        val face = ArtPack.get(ctx, "face_" + pose + "_01")
        val full = ArtPack.get(ctx, "pose_" + pose + "_01")
        if (mode == 0 && face != null) {
            cover(cv, face, box, 0.5f, 0.45f, 1f)
        } else if (mode == 1) {
            val eyes = ArtPack.get(ctx, String.format("eyes_%02d", 1 + (seed % 6)))
            if (eyes != null) {
                val ew = w * 1.02f
                val eh = ew * eyes.height / eyes.width
                val ey = h * (if (wide) 0.30f else 0.34f)
                cv.drawBitmap(eyes, null, RectF(-w * 0.01f, ey - eh / 2f, -w * 0.01f + ew, ey + eh / 2f), p)
            }
        } else if (full != null) {
            val ph = if (wide) h * 1.08f else h * 0.80f
            val pw = ph * full.width / full.height
            val x0 = if (wide) w - pw * 0.95f else (w - pw) / 2f
            val y0 = if (wide) h - ph * 0.97f else h * 0.02f
            cv.drawBitmap(full, null, RectF(x0, y0, x0 + pw, y0 + ph), p)
        }

        // velo per far leggere il testo + profondita'
        p.shader = LinearGradient(0f, h * 0.45f, 0f, h.toFloat(), Color.argb(0, 4, 12, 30), Color.argb(215, 4, 12, 30), Shader.TileMode.CLAMP)
        cv.drawRect(box, p)
        p.shader = android.graphics.RadialGradient(w / 2f, h / 2f, Math.max(w, h) * 0.78f, Color.argb(0, 0, 0, 0), Color.argb(80, 0, 0, 0), Shader.TileMode.CLAMP)
        cv.drawRect(box, p)
        p.shader = null

        // testo: solo il tempo risparmiato
        val white = Color.WHITE
        val soft = Color.argb(225, 255, 255, 255)
        val big = Stats.hours(Stats.minutesTotal(ctx))
        val cap = L.t("tempo risparmiato")
        val x0 = w * (if (wide) 0.06f else 0.08f)
        val mw = w * (if (wide) 0.5f else 0.84f)
        fit(ctx, cv, big, x0, h * 0.86f, mw, h * (if (wide) 0.26f else 0.17f), white, false, true)
        fit(ctx, cv, cap, x0, h * 0.945f, mw, h * 0.07f, soft, false, false)
        return bmp
    }
}
