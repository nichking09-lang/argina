package it.muro.app

import android.content.Context
import java.time.LocalDate

/** Contatori semplici: quante volte Argina ha chiuso qualcosa, oggi e in totale. Restano sul telefono. */
object Stats {
    /** Stima prudente: ogni chiusura risparmia circa un minuto di scroll. */
    private const val MIN_PER_BLOCK = 1

    private fun today(): Long = LocalDate.now().toEpochDay()

    fun add(c: Context) {
        val t = today()
        val d = if (Store.l(c, "sx_day", -1L) == t) Store.l(c, "sx_today") else 0L
        Store.setL(c, "sx_day", t)
        Store.setL(c, "sx_today", d + 1)
        Store.setL(c, "sx_total", Store.l(c, "sx_total") + 1)
        Game.closure(c)
        Widgets.refreshIfChanged(c)
    }

    fun today(c: Context): Int =
        if (Store.l(c, "sx_day", -1L) == today()) Store.l(c, "sx_today").toInt() else 0

    fun total(c: Context): Int = Store.l(c, "sx_total").toInt()

    fun minutesToday(c: Context): Int = today(c) * MIN_PER_BLOCK
    fun minutesTotal(c: Context): Int = total(c) * MIN_PER_BLOCK

    fun hours(min: Int): String =
        if (min >= 60) L.f("%dh %dm", min / 60, min % 60) else L.f("%dm", min)
}
