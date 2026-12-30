package it.muro.app

import android.content.Context
import java.time.LocalDate

/**
 * Punti, livelli e negozio. I punti si guadagnano con i giorni puliti, le chiusure e i traguardi;
 * si spendono in sfondi, sfondo del telefono, scudi e pass senza pubblicita'. Il livello dipende dai
 * punti guadagnati in totale (non scende mai quando spendi).
 */
object Game {
    const val PASS_COST = 120
    const val SHIELD_COST = 80
    const val ADS_PER_PASS = 2
    const val BOOST_COST = 150
    const val CHEST_COST = 120
    const val THEME_COST = 200
    const val TOKEN_COST = 250
    const val TOKEN_MIN = 10

    /** Punti doppi per 24 ore. */
    fun buyBoost(c: Context): Boolean {
        if (boostLeftMs(c) > 0L) return false
        if (!spend(c, BOOST_COST)) return false
        Store.setL(c, "x2_until", System.currentTimeMillis() + 24L * 3600_000L)
        return true
    }

    /** Baule d'oro: tra 60 e 250 punti, a sorpresa. Ritorna i punti vinti, 0 se non si puo'. */
    fun buyChest(c: Context): Int {
        if (!spend(c, CHEST_COST)) return 0
        val k = 60 + java.util.Random(System.nanoTime()).nextInt(191)
        Store.setL(c, "g_pts", pts(c) + k.toLong())
        return k
    }

    /** Temi del widget: 0 = base, 1 = tramonto, 2 = notte, 3 = foresta. */
    fun themeOwned(c: Context, t: Int): Boolean = t == 0 || Store.b(c, "wt_own_$t")
    fun themeSel(c: Context): Int = if (themeOwned(c, Store.i(c, "wt_sel"))) Store.i(c, "wt_sel") else 0
    fun buyTheme(c: Context, t: Int): Boolean {
        if (themeOwned(c, t)) {
            Store.setI(c, "wt_sel", t)
            return true
        }
        if (!spend(c, THEME_COST)) return false
        Store.setB(c, "wt_own_$t", true)
        Store.setI(c, "wt_sel", t)
        return true
    }

    /** Gettone Tempo: 10 minuti di feed liberi, guadagnati con i punti. Uno al giorno. */
    fun buyToken(c: Context): Boolean {
        if (Gates.tokenUsedToday(c) || Gates.tokenActive(c)) return false
        if (!spend(c, TOKEN_COST)) return false
        Store.setL(c, "tk_day", java.time.LocalDate.now().toEpochDay())
        Store.setL(c, "tk_until", System.currentTimeMillis() + TOKEN_MIN * 60_000L)
        return true
    }

    fun pts(c: Context): Int = Store.l(c, "g_pts").toInt()
    fun xp(c: Context): Int = Store.l(c, "g_xp").toInt()

    private fun mult(c: Context): Int {
        var m = if (Edition.MONETIZATION && Entitlements.isPro(c)) 2 else 1
        if (System.currentTimeMillis() < Store.l(c, "x2_until")) m *= 2
        return m
    }

    fun boostLeftMs(c: Context): Long = Math.max(0L, Store.l(c, "x2_until") - System.currentTimeMillis())

    /** Guadagna punti (doppi con Pro). */
    fun earn(c: Context, n: Int) {
        val k = Math.max(1, Math.round(n * mult(c) * Level.pointsF(c)))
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

    private val bonuses = mapOf(
        3 to 30, 7 to 100, 14 to 200, 21 to 250, 30 to 400, 45 to 500, 60 to 600, 80 to 800,
        100 to 1000, 125 to 1200, 150 to 1400, 180 to 1700, 210 to 2000, 250 to 2500, 300 to 3200, 365 to 6000
    )
    private val shieldGifts = mapOf(30 to 1, 60 to 1, 100 to 2, 150 to 1, 210 to 2, 300 to 3, 365 to 10)

    fun bonusFor(step: Int): Int = bonuses[step] ?: 30

    /** Scudi regalati a un traguardo della serie. */
    fun shieldsFor(step: Int): Int = shieldGifts[step] ?: 0

    fun addShields(c: Context, n: Int) {
        Store.setI(c, "g_shields", shields(c) + n)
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

    /** Livello della medaglia, da 1 (Mattoncino) a 6 (Leggenda). */
    fun tier(l: Int): Int = when {
        l >= 15 -> 6
        l >= 10 -> 5
        l >= 7 -> 4
        l >= 5 -> 3
        l >= 3 -> 2
        else -> 1
    }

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
        val h = Store.s(c, "sh_days")
        val t = java.time.LocalDate.now().toEpochDay().toString()
        Store.setS(c, "sh_days", (if (h.isEmpty()) t else "$h;$t").split(";").takeLast(60).joinToString(";"))
        return true
    }
}
