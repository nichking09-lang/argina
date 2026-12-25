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
    const val TOKEN_COST = 250
    const val TOKEN_MIN = 10
    const val TOKEN_XL_COST = 600
    const val TOKEN_XL_MIN = 30
    const val SHIELD_PACK_COST = 210

    /** Gettone Tempo: 10 minuti di feed liberi, guadagnati con i punti. Uno al giorno. */
    fun buyToken(c: Context): Boolean = buyToken(c, TOKEN_COST, TOKEN_MIN)

    fun buyTokenXL(c: Context): Boolean = buyToken(c, TOKEN_XL_COST, TOKEN_XL_MIN)

    private fun buyToken(c: Context, cost: Int, minutes: Int): Boolean {
        if (Gates.tokenUsedToday(c) || Gates.tokenActive(c)) return false
        if (!spend(c, cost)) return false
        Store.setL(c, "tk_day", java.time.LocalDate.now().toEpochDay())
        Store.setL(c, "tk_until", System.currentTimeMillis() + minutes * 60_000L)
        Store.setI(c, "tk_min", minutes)
        return true
    }

    fun buyShieldPack(c: Context): Boolean {
        if (!spend(c, SHIELD_PACK_COST)) return false
        addShields(c, 3)
        return true
    }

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
        step >= 365 -> 6000
        step >= 300 -> 3000
        step >= 250 -> 2200
        step >= 200 -> 1700
        step >= 150 -> 1300
        step >= 100 -> 1000
        step >= 60 -> 600
        step >= 30 -> 400
        step >= 14 -> 200
        step >= 7 -> 100
        else -> 30
    }

    /** Scudi regalati a un traguardo della serie. */
    fun shieldsFor(step: Int): Int = when {
        step >= 365 -> 10
        step >= 200 -> 2
        step >= 100 -> 2
        step >= 30 -> 1
        else -> 0
    }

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
        return true
    }
}
