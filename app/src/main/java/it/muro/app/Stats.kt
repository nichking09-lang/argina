package it.muro.app

import android.content.Context
import java.time.LocalDate

/** Contatori semplici: quante volte Argina ha chiuso qualcosa, oggi e in totale. Restano sul telefono. */
object Stats {
    /** Stima prudente: una sessione di feed evitata vale circa 7 minuti. */
    private const val MIN_PER_SESSION = 7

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

    fun minutesToday(c: Context): Int = today(c) * MIN_PER_SESSION
    fun minutesTotal(c: Context): Int = total(c) * MIN_PER_SESSION

    fun hours(min: Int): String =
        if (min >= 60) L.f("%dh %dm", min / 60, min % 60) else L.f("%dm", min)
}
