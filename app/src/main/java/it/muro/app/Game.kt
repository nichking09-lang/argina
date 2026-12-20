package it.muro.app

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.time.LocalDate

/** Un tema colore dell'app: tre colori dall'alto al basso. */
class Theme(val id: String, val name: String, val cost: Int, val pro: Boolean, val a: Int, val b: Int, val c: Int)

/**
 * Punti, livelli e negozio. I punti si guadagnano con i giorni puliti, le chiusure e i traguardi;
 * si spendono in sfondi, sfondo del telefono, scudi e pass senza pubblicita'. Il livello dipende dai
 * punti guadagnati in totale (non scende mai quando spendi).
 */
object Game {
    val themes = listOf(
        Theme("sky", "Cielo", 0, false, Color.parseColor("#6BD6F8"), Color.parseColor("#2F80ED"), Color.parseColor("#1B4FA8")),
        Theme("sunset", "Tramonto", 150, false, Color.parseColor("#FFB88A"), Color.parseColor("#E8567A"), Color.parseColor("#5B2A86")),
        Theme("night", "Notte", 200, false, Color.parseColor("#4A5BB0"), Color.parseColor("#1F2A6B"), Color.parseColor("#0B1030")),
        Theme("forest", "Bosco", 250, false, Color.parseColor("#86DDB0"), Color.parseColor("#2E9E6B"), Color.parseColor("#146041")),
        Theme("candy", "Zucchero", 300, false, Color.parseColor("#FFC1E3"), Color.parseColor("#F27BC0"), Color.parseColor("#9B5DE5")),
        Theme("gold", "Oro", 500, true, Color.parseColor("#FFE29A"), Color.parseColor("#F5A623"), Color.parseColor("#B8651B"))
    )

    const val PASS_COST = 120
    const val SHIELD_COST = 80
    const val WALLPAPER_COST = 100
    const val ADS_PER_PASS = 2

    fun pts(c: Context): Int = Store.l(c, "g_pts").toInt()
    fun xp(c: Context): Int = Store.l(c, "g_xp").toInt()

    private fun mult(c: Context) = if (Edition.MONETIZATION && Entitlements.isPro(c)) 2 else 1

    /** Guadagna punti (doppi con Pro). */
    fun earn(c: Context, n: Int) {
        val k = n * mult(c)
        Store.setL(c, "g_pts", pts(c) + k.toLong())
        Store.setL(c, "g_xp", xp(c) + k.toLong())
    }

    fun spend(c: Context, n: Int): Boolean {
        if (pts(c) < n) return false
        Store.setL(c, "g_pts", (pts(c) - n).toLong())
        return true
    }

    /** +1 punto per chiusura, al massimo 15 al giorno (niente trucchi aprendo e chiudendo). */
    fun closure(c: Context) {
        val t = LocalDate.now().toEpochDay()
        val n = if (Store.l(c, "g_cd", -1L) == t) Store.l(c, "g_cn") else 0L
        if (n >= 15) return
        Store.setL(c, "g_cd", t)
        Store.setL(c, "g_cn", n + 1)
        earn(c, 1)
    }

    fun bonusFor(step: Int): Int = when {
        step >= 365 -> 3000
        step >= 100 -> 1000
        step >= 60 -> 600
        step >= 30 -> 400
        step >= 14 -> 200
        step >= 7 -> 100
        else -> 30
    }

    // livello L richiede 25*(L-1)*L punti totali: 50, 150, 300, 500, 750...
    private fun need(l: Int) = 25 * (l - 1) * l

    fun level(c: Context): Int {
        val x = xp(c)
        var l = 1
        while (x >= need(l + 1)) l++
        return l
    }

    /** Frazione verso il livello successivo, 0..1. */
    fun progress(c: Context): Float {
        val l = level(c)
        val a = need(l)
        val b = need(l + 1)
        return ((xp(c) - a).toFloat() / (b - a)).coerceIn(0f, 1f)
    }

    fun toNext(c: Context): Int = need(level(c) + 1) - xp(c)

    fun title(l: Int): String = when {
        l >= 15 -> L.t("Leggenda")
        l >= 10 -> L.t("Fortezza")
        l >= 7 -> L.t("Guardiano")
        l >= 5 -> L.t("Capomastro")
        l >= 3 -> L.t("Muratore")
        else -> L.t("Mattoncino")
    }

    // ---- temi ----
    fun owns(c: Context, id: String) = id == "sky" || Store.b(c, "g_own_$id")
    fun themeId(c: Context): String = Store.s(c, "g_theme", "sky")

    fun theme(c: Context): Theme {
        val t = themes.firstOrNull { it.id == themeId(c) } ?: themes[0]
        return if (t.pro && Edition.MONETIZATION && !Entitlements.isPro(c)) themes[0] else t
    }

    fun buyTheme(c: Context, t: Theme): Boolean {
        if (owns(c, t.id)) return true
        if (t.pro && Edition.MONETIZATION && !Entitlements.isPro(c)) return false
        if (!spend(c, t.cost)) return false
        Store.setB(c, "g_own_${t.id}", true)
        return true
    }

    fun useTheme(c: Context, id: String) = Store.setS(c, "g_theme", id)

    // ---- scudi extra ----
    fun shields(c: Context): Int = Store.i(c, "g_shields")
    fun buyShield(c: Context): Boolean {
        if (!spend(c, SHIELD_COST)) return false
        Store.setI(c, "g_shields", shields(c) + 1)
        return true
    }

    /** Usa uno scudo extra se c'e': la serie di oggi non si rompe. */
    fun useShield(c: Context): Boolean {
        val n = shields(c)
        if (n <= 0) return false
        Store.setI(c, "g_shields", n - 1)
        return true
    }

    // ---- sfondo del telefono ----
    fun wallpaperOwned(c: Context) = Store.b(c, "g_own_wall")
    fun buyWallpaper(c: Context): Boolean {
        if (wallpaperOwned(c)) return true
        if (!spend(c, WALLPAPER_COST)) return false
        Store.setB(c, "g_own_wall", true)
        return true
    }

    fun wallpaperBitmap(c: Context): Bitmap {
        val w = 1080
        val h = 2340
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val t = theme(c)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, w * 0.4f, h.toFloat(), intArrayOf(t.a, t.b, t.c), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        p.color = Color.argb(34, 255, 255, 255)
        cv.drawCircle(w * 0.15f, h * 0.10f, w * 0.7f, p)
        p.color = Color.argb(22, 255, 255, 255)
        cv.drawCircle(w * 0.95f, h * 0.78f, w * 0.55f, p)
        val n = Streak.current(c)
        val m = Mascot.bitmap(c, Mascot.moodNow(c), 1)
        val s = w * 0.78f
        cv.drawBitmap(m, null, RectF((w - s) / 2f, h * 0.52f - s / 2f, (w + s) / 2f, h * 0.52f + s / 2f), Paint(Paint.FILTER_BITMAP_FLAG))
        val tp = Paint(Paint.ANTI_ALIAS_FLAG)
        tp.color = Color.WHITE
        tp.textAlign = Paint.Align.CENTER
        tp.typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
        tp.textSize = 300f
        cv.drawText(n.toString(), w / 2f, h * 0.24f, tp)
        tp.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        tp.textSize = 52f
        tp.color = Color.argb(230, 255, 255, 255)
        cv.drawText(if (n == 1) L.t("giorno senza scroll") else L.t("giorni senza scroll"), w / 2f, h * 0.24f + 90f, tp)
        tp.textSize = 46f
        tp.color = Color.argb(200, 255, 255, 255)
        cv.drawText(L.f("Livello %d · %s", level(c), title(level(c))), w / 2f, h * 0.84f, tp)
        return bmp
    }

    fun setWallpaper(c: Context): Boolean = try {
        val wm = WallpaperManager.getInstance(c)
        wm.setBitmap(wallpaperBitmap(c), null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
        true
    } catch (e: Exception) {
        false
    }
}
