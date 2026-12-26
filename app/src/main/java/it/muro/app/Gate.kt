package it.muro.app

import android.content.Context
import android.os.SystemClock
import java.time.LocalDate

enum class GState { IDLE, WAITING, READY, ACTIVE, LIMIT }

/**
 * Una "porta" temporizzata: richiesta -> attesa -> pronto (finestra di 10 min per confermare) -> attivo.
 * Con delayMs = 0 la richiesta diventa subito attiva.
 */
class Gate(
    private val key: String,
    val delayMs: Long,
    val lenMs: Long,
    val maxPerDay: Int,
    val cooldownMs: Long = 0L
) {
    private val claimWindow = 10 * 60_000L
    var dyn: ((Context) -> Long)? = null
    private fun dl(c: Context): Long = dyn?.invoke(c) ?: delayMs

    private fun today(): Long = LocalDate.now().toEpochDay()

    private fun count(c: Context): Int =
        if (Store.l(c, key + "_day", -1L) == today()) Store.l(c, key + "_cnt").toInt() else 0

    fun left(c: Context): Int = maxPerDay - count(c)

    private fun until(c: Context) = Store.l(c, key + "_until")
    private fun req(c: Context) = Store.l(c, key + "_req")
    private fun lastStart(c: Context) = Store.l(c, key + "_last")

    private fun cooldownLeft(c: Context): Long {
        if (cooldownMs <= 0L) return 0L
        return Math.max(0L, lastStart(c) + cooldownMs - System.currentTimeMillis())
    }

    fun state(c: Context): GState {
        val now = System.currentTimeMillis()
        if (now < until(c)) return GState.ACTIVE
        val r = req(c)
        if (r > 0) {
            val ready = r + dl(c)
            if (now < ready) return GState.WAITING
            if (now < ready + claimWindow) return GState.READY
        }
        if (cooldownLeft(c) > 0L) return GState.LIMIT
        return if (count(c) >= maxPerDay) GState.LIMIT else GState.IDLE
    }

    fun remainingMs(c: Context): Long {
        val now = System.currentTimeMillis()
        return when (state(c)) {
            GState.ACTIVE -> until(c) - now
            GState.WAITING -> req(c) + dl(c) - now
            GState.READY -> req(c) + dl(c) + claimWindow - now
            GState.LIMIT -> cooldownLeft(c)
            else -> 0L
        }
    }

    fun request(c: Context, customLenMs: Long = 0L) {
        if (state(c) != GState.IDLE) return
        Store.setL(c, key + "_len", customLenMs)
        Store.setL(c, key + "_req", System.currentTimeMillis())
        if (dl(c) == 0L) claim(c)
    }

    fun claim(c: Context) {
        if (state(c) != GState.READY) return
        val n = count(c) + 1
        val custom = Store.l(c, key + "_len")
        Store.setL(c, key + "_until", System.currentTimeMillis() + (if (custom > 0L) custom else lenMs))
        Store.setL(c, key + "_len", 0L)
        Store.setL(c, key + "_req", 0L)
        Store.setL(c, key + "_day", today())
        Store.setL(c, key + "_cnt", n.toLong())
        Store.setL(c, key + "_last", System.currentTimeMillis())
        if (key == "pau" || key == "unl") Streak.markDirty(c)
    }

    /** Annulla la richiesta in attesa oppure chiude in anticipo la finestra attiva. */
    fun cancel(c: Context) {
        Store.setL(c, key + "_req", 0L)
        Store.setL(c, key + "_until", 0L)
    }
}

object Gates {
    /** Recupero: un minuto di attesa, poi 10 minuti, al massimo una volta all'ora. */
    val pause = Gate("pau", 60_000L, 10 * 60_000L, 24, 60 * 60_000L).also { it.dyn = { c -> if (Schedule.active(c)) 5 * 60_000L else 60_000L } }
    val unlock = Gate("unl", 60 * 60_000L, 5 * 60_000L, 1)
    /** Sblocco di un'app che hai bloccato: subito, durata a scelta (1, 2 o 3 ore), una sola volta al giorno. */
    val pass = Gate("pas", 0L, 60 * 60_000L, 1)

    fun armed(c: Context) = Store.b(c, "armed")

    /** Feed e Reels si vedono solo durante un recupero. */
    fun socialOpen(c: Context) = pause.state(c) == GState.ACTIVE || emergencyActive(c)

    /** Emergenza: 5 minuti di feed liberi, una volta al giorno, solo scrivendo il motivo. */
    fun emergencyActive(c: Context): Boolean = System.currentTimeMillis() < Store.l(c, "em_until")
    fun emergencyUsedToday(c: Context): Boolean = Store.l(c, "em_day", -1L) == LocalDate.now().toEpochDay()
    fun emergencyLeftMs(c: Context): Long = Math.max(0L, Store.l(c, "em_until") - System.currentTimeMillis())
    fun startEmergency(c: Context, reason: String) {
        if (emergencyUsedToday(c)) return
        Store.setL(c, "em_until", System.currentTimeMillis() + 5 * 60_000L)
        Store.setL(c, "em_day", LocalDate.now().toEpochDay())
        Diary.append(c, LocalDate.now().toEpochDay(), "\uD83D\uDEA8 " + reason)
        Streak.markDirty(c)
    }

    /** Gettone Tempo: minuti di visione guadagnati con i punti. */
    fun tokenActive(c: Context): Boolean = System.currentTimeMillis() < Store.l(c, "tk_until")
    fun tokenLeftMs(c: Context): Long = Math.max(0L, Store.l(c, "tk_until") - System.currentTimeMillis())
    fun tokenUsedToday(c: Context): Boolean = Store.l(c, "tk_day", -1L) == LocalDate.now().toEpochDay()

    fun unlockActive(c: Context) = unlock.state(c) == GState.ACTIVE

    fun resetAll(c: Context) {
        pause.cancel(c)
        unlock.cancel(c)
        pass.cancel(c)
    }
}

/** Se l'orologio viene spostato (per saltare le attese) tutte le richieste e le finestre vengono annullate. */
object ClockGuard {
    fun check(c: Context) {
        val wall = System.currentTimeMillis()
        val el = SystemClock.elapsedRealtime()
        val lastWall = Store.l(c, "cg_wall")
        val lastEl = Store.l(c, "cg_el")
        if (lastWall > 0L && el >= lastEl) {
            val drift = (wall - lastWall) - (el - lastEl)
            if (Math.abs(drift) > 90_000L) {
                Gates.resetAll(c)
                // orologio portato indietro: il pass pubblicitario non si allunga
                if (drift < 0L) Store.setL(c, "daypass_until", 0L)
            }
        }
        Store.setL(c, "cg_wall", wall)
        Store.setL(c, "cg_el", el)
    }
}
