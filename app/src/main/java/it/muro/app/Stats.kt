package it.muro.app

import android.content.Context
import java.time.LocalDate

/** Contatori semplici: quante volte Argina ha chiuso qualcosa, oggi e in totale. Restano sul telefono. */
object Stats {
    /** Quanto tempo al giorno ci perdevi prima (lo dici tu). Il tempo recuperato e' la differenza rispetto a prima. */
    fun baseline(c: Context): Int = Store.i(c, "bl_min", 60)
    fun setBaseline(c: Context, m: Int) {
        Store.setI(c, "bl_min", m)
        Store.setB(c, "bl_set", true)
    }

    /** Giorno passato: se e' stato pulito si somma tutto il tempo di prima, altrimenti la meta'. */
    fun addDay(c: Context, clean: Boolean) {
        val b = baseline(c)
        Store.setL(c, "sv_total", Store.l(c, "sv_total") + (if (clean) b else b / 2))
    }

    /** Chiusure ravvicinate (entro 10 minuti) contano come una sola sessione: niente numeri da terrore. */
    private const val GAP_MS = 10L * 60_000L

    private fun today(): Long = LocalDate.now().toEpochDay()

    fun add(c: Context) {
        val t = today()
        val now = System.currentTimeMillis()
        val newSession = now - Store.l(c, "sx_last") > GAP_MS
        Store.setL(c, "sx_last", now)
        if (newSession) {
            val d = if (Store.l(c, "sx_day", -1L) == t) Store.l(c, "sx_today") else 0L
            Store.setL(c, "sx_day", t)
            Store.setL(c, "sx_today", d + 1)
            Store.setL(c, "sx_total", Store.l(c, "sx_total") + 1)
        }
        Game.closure(c)
        Widgets.refreshIfChanged(c)
    }

    /** Sessioni di feed fermate oggi (non chiusure singole). */
    fun today(c: Context): Int =
        if (Store.l(c, "sx_day", -1L) == today()) Store.l(c, "sx_today").toInt() else 0

    fun total(c: Context): Int = Store.l(c, "sx_total").toInt()

    /** Tempo recuperato oggi finora: la parte di giornata passata x quanto ci perdevi prima (meta' se hai usato un Recupero). */
    fun minutesToday(c: Context): Int {
        if (!Gates.armed(c)) return 0
        val cal = java.util.Calendar.getInstance()
        val mins = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        val frac = (mins - 7 * 60).coerceIn(0, 16 * 60).toFloat() / (16 * 60)
        var v = baseline(c) * frac
        if (Store.l(c, "st_dirty", -1L) == today()) v /= 2f
        return v.toInt()
    }

    /** Totale cumulativo da quando Argina è stata attivata: giorni conclusi + stima aggiornata di oggi. */
    fun minutesTotal(c: Context): Int {
        val completed = Store.l(c, "sv_total").coerceAtLeast(0L)
        return (completed + minutesToday(c).toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    fun hours(min: Int): String =
        if (min >= 60) L.f("%dh %dm", min / 60, min % 60) else L.f("%dm", min)
}
