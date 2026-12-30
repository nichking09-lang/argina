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

    private val goodPoses = arrayOf("happy", "celebrate", "dance", "wave", "thumb", "flag", "sunglasses", "crown", "shield", "treasure", "hourglass", "happy", "celebrate", "thumb", "trophy", "medal", "run", "wake", "heart", "gift", "read", "brain", "key")
    private val sadPoses = arrayOf("sad", "worried", "droop", "alone", "yawn", "plead", "flame_out")
    private val startPoses = arrayOf("wave", "wall", "climb", "thumb", "happy", "wake", "run")

    fun art(ctx: Context, w: Int, h: Int, wide: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val n = Streak.current(ctx)
        val seed = Math.abs((System.currentTimeMillis() / (3L * 3600_000L)).toInt() * 31 + (if (wide) 7 else 0) + n)
        val theme = Game.themeSel(ctx)

        // sempre positivo: Argi e' felice di quello che hai risparmiato
        val list = ArrayList<String>()
        // triste solo se oggi hai scrollato troppo (hai usato un Recupero o un'emergenza)
        val slipped = Store.l(ctx, "st_dirty", -1L) == java.time.LocalDate.now().toEpochDay()
        if (slipped) {
            for (x in sadPoses) list.add(x)
        } else {
            for (x in if (n == 0) startPoses else goodPoses) list.add(x)
            if (n >= 5) { list.add("flame"); list.add("flame") }
            if (n >= 14) { list.add("gold"); list.add("crown") }
            if (n >= 7) list.add("climb")
        }
        val pose = list[seed % list.size]
        val bgName = when {
            slipped -> "slip"
            theme == 1 -> "sunrise"
            theme == 2 -> "icy"
            theme == 3 -> "mint"
            n >= 14 -> "gold"
            else -> arrayOf("cobalt", "sunrise", "teal", "mint", "rose", "lavender")[seed % 6]
        }
        val cols = when (bgName) {
            "cobalt" -> intArrayOf(0xFF3A74FF.toInt(), 0xFF6A3FE0.toInt())
            "sunrise" -> intArrayOf(0xFFFFA23F.toInt(), 0xFFFF4F8B.toInt())
            "teal" -> intArrayOf(0xFF1CC8BC.toInt(), 0xFF2B78E6.toInt())
            "mint" -> intArrayOf(0xFF4FDC9C.toInt(), 0xFF1FA0CC.toInt())
            "rose" -> intArrayOf(0xFFFF80B8.toInt(), 0xFF8A5CF5.toInt())
            "lavender" -> intArrayOf(0xFFA384FF.toInt(), 0xFF4C6BFF.toInt())
            "icy" -> intArrayOf(0xFF7FD6FF.toInt(), 0xFF3D6FE0.toInt())
            "gold" -> intArrayOf(0xFFFFCB45.toInt(), 0xFFFF7A1F.toInt())
            else -> intArrayOf(0xFF6A7DC0.toInt(), 0xFF2F3A78.toInt())
        }
        val box = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val rr = Math.min(w, h) * 0.16f
        val clip = Path()
        clip.addRoundRect(box, rr, rr, Path.Direction.CW)
        cv.clipPath(clip)
        val dd = ctx.resources.displayMetrics.density
        p.shader = null
        p.color = cols[1]
        p.alpha = 255
        cv.drawRect(box, p)
        p.shader = LinearGradient(0f, 0f, w * 0.7f, h.toFloat(), cols[0], cols[1], Shader.TileMode.CLAMP)
        cv.drawRect(box, p)
        // luci morbide: una calda in alto a sinistra, una scura in basso a destra
        p.shader = android.graphics.RadialGradient(w * 0.2f, h * 0.05f, Math.max(w, h) * 0.75f, Color.argb(95, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        cv.drawRect(box, p)
        p.shader = android.graphics.RadialGradient(w * 0.95f, h * 1.0f, Math.max(w, h) * 0.8f, Color.argb(90, 10, 10, 50), Color.argb(0, 10, 10, 50), Shader.TileMode.CLAMP)
        cv.drawRect(box, p)
        // aloncino dietro Argi
        val gcx = if (wide) w * 0.78f else w * 0.5f
        val gcy = if (wide) h * 0.5f else h * 0.40f
        p.shader = android.graphics.RadialGradient(gcx, gcy, Math.min(w, h) * 0.55f, Color.argb(70, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        cv.drawRect(box, p)
        p.shader = null
        // scintille fisse
        val rnd = java.util.Random((seed % 50).toLong() + 11L)
        p.color = Color.WHITE
        for (i in 0 until 9) {
            val sx = rnd.nextFloat() * w
            val sy = rnd.nextFloat() * h * 0.75f
            val sr = (1.2f + rnd.nextFloat() * 2.2f) * dd
            p.alpha = 70 + rnd.nextInt(110)
            cv.drawCircle(sx, sy, sr, p)
            if (i % 3 == 0) {
                p.strokeWidth = dd
                cv.drawLine(sx - sr * 2.6f, sy, sx + sr * 2.6f, sy, p)
                cv.drawLine(sx, sy - sr * 2.6f, sx, sy + sr * 2.6f, p)
            }
        }
        p.alpha = 255

        val full = ArtPack.get(ctx, "pose_" + pose + "_01")
        if (full != null) {
            val ph = if (wide) h * 1.02f else h * 0.78f
            val pw = ph * full.width / full.height
            val x0 = if (wide) w - pw * 0.98f else (w - pw) / 2f
            val y0 = if (wide) h - ph * 0.98f else h * 0.03f
            // ombra a terra
            p.color = Color.argb(70, 10, 10, 50)
            cv.drawOval(RectF(x0 + pw * 0.2f, y0 + ph * 0.90f, x0 + pw * 0.8f, y0 + ph * 1.0f), p)
            val dst = RectF(x0, y0, x0 + pw, y0 + ph)
            // disco scuro morbido dietro: stacca Argi dallo sfondo
            val dcx = x0 + pw / 2f
            val dcy = y0 + ph * 0.5f
            p.shader = android.graphics.RadialGradient(dcx, dcy, ph * 0.62f, Color.argb(95, 8, 10, 50), Color.argb(0, 8, 10, 50), Shader.TileMode.CLAMP)
            cv.drawCircle(dcx, dcy, ph * 0.62f, p)
            p.shader = null
            // contorno bianco "adesivo" intorno ad Argi + ombra: sempre ben visibile
            val wp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            wp.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(floatArrayOf(0f, 0f, 0f, 0f, 255f, 0f, 0f, 0f, 0f, 255f, 0f, 0f, 0f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)))
            val ro = 3.2f * dd
            for (k in 0 until 16) {
                val ang = k * Math.PI * 2.0 / 16.0
                val ox = (Math.cos(ang) * ro).toFloat()
                val oy = (Math.sin(ang) * ro).toFloat()
                cv.drawBitmap(full, null, RectF(dst.left + ox, dst.top + oy, dst.right + ox, dst.bottom + oy), wp)
            }
            p.alpha = 255
            cv.drawBitmap(full, null, dst, p)
        }

        // velo leggero per leggere il testo
        p.shader = LinearGradient(0f, h * 0.55f, 0f, h.toFloat(), Color.argb(0, 8, 10, 50), Color.argb(120, 8, 10, 50), Shader.TileMode.CLAMP)
        cv.drawRect(box, p)
        // riflesso lucido in alto e luce sul bordo
        p.shader = LinearGradient(0f, 0f, 0f, h * 0.5f, Color.argb(60, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        cv.drawRoundRect(RectF(w * 0.03f, h * 0.02f, w * 0.97f, h * 0.48f), rr * 0.8f, rr * 0.8f, p)
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), Color.argb(120, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f * dd
        cv.drawRoundRect(RectF(dd, dd, w - dd, h - dd), rr, rr, p)
        p.style = Paint.Style.FILL
        p.shader = null

        // testo: solo il tempo risparmiato
        val white = Color.WHITE
        val soft = Color.argb(225, 255, 255, 255)
        val wasted = if (slipped && Usage.granted(ctx)) Usage.minutesOn(ctx, java.time.LocalDate.now().toEpochDay()) else 0
        val big = if (slipped && wasted > 0) Stats.hours(wasted) else Stats.hours(Stats.minutesToday(ctx))
        val cap = if (slipped && wasted > 0) L.t("buttati a scrollare oggi") else if (slipped) L.t("risparmiato, ma oggi c'è stato uno sblocco") else L.t("risparmiati oggi perché non scrolli")
        val x0 = w * (if (wide) 0.06f else 0.08f)
        val mw = w * (if (wide) 0.5f else 0.84f)
        fit(ctx, cv, big, x0, h * 0.86f, mw, h * (if (wide) 0.26f else 0.17f), white, false, true)
        fit(ctx, cv, cap, x0, h * 0.945f, mw, h * 0.07f, soft, false, false)
        return bmp
    }
}
