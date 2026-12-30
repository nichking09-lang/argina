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
    var lenDyn: ((Context) -> Long)? = null
    var blocked: ((Context) -> Boolean)? = null
    var onClaim: ((Context, Long) -> Unit)? = null
    var onCancel: ((Context, Long) -> Unit)? = null
    fun used(c: Context): Int = count(c)
    fun waitMs(c: Context): Long = dl(c)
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
        if (blocked?.invoke(c) == true) return GState.LIMIT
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
        val len = if (custom > 0L) custom else (lenDyn?.invoke(c) ?: lenMs)
        Store.setL(c, key + "_until", System.currentTimeMillis() + len)
        onClaim?.invoke(c, len)
        Store.setL(c, key + "_len", 0L)
        Store.setL(c, key + "_req", 0L)
        Store.setL(c, key + "_day", today())
        Store.setL(c, key + "_cnt", n.toLong())
        Store.setL(c, key + "_last", System.currentTimeMillis())
        if (key == "pau" || key == "unl") Streak.markDirty(c)
    }

    /** Annulla la richiesta in attesa oppure chiude in anticipo la finestra attiva. */
    fun cancel(c: Context) {
        val left = until(c) - System.currentTimeMillis()
        if (left > 0L) onCancel?.invoke(c, left)
        Store.setL(c, key + "_req", 0L)
        Store.setL(c, key + "_until", 0L)
    }
}

/** Modalita': Strict (piu' vantaggi), Media, Easy. Il budget giornaliero di Recupero evita che diventi un'abitudine. */
object Level {
    const val STRICT = 0
    const val MEDIUM = 1
    const val EASY = 2

    private fun today(): Long = LocalDate.now().toEpochDay()

    fun get(c: Context): Int {
        val nx = Store.i(c, "diff_next", -1)
        if (nx >= 0 && today() >= Store.l(c, "diff_from", 0L)) {
            Store.setI(c, "diff", nx)
            Store.setI(c, "diff_next", -1)
        }
        return Store.i(c, "diff", STRICT)
    }

    /** Diventare piu' severi vale subito; diventare piu' facili vale da domani. Restituisce true se e' immediato. */
    fun set(c: Context, v: Int, instant: Boolean = false): Boolean {
        val cur = get(c)
        if (v <= cur || instant) {
            Store.setI(c, "diff", v)
            Store.setI(c, "diff_next", -1)
            return true
        }
        Store.setI(c, "diff_next", v)
        Store.setL(c, "diff_from", today() + 1L)
        return false
    }

    fun pauseMin(c: Context): Long = when (get(c)) {
        STRICT -> 10L
        MEDIUM -> 20L
        else -> 30L
    }

    fun budgetMin(c: Context): Int = when (get(c)) {
        STRICT -> 30
        MEDIUM -> 60
        else -> 120
    }

    fun extraWaitMs(c: Context): Long = when (get(c)) {
        STRICT -> 120_000L
        MEDIUM -> 60_000L
        else -> 0L
    }

    fun pointsF(c: Context): Float = when (get(c)) {
        STRICT -> 1.5f
        MEDIUM -> 1f
        else -> 0.5f
    }

    fun usedMs(c: Context): Long = if (Store.l(c, "rec_day", -1L) == today()) Store.l(c, "rec_ms") else 0L

    fun budgetLeftMs(c: Context): Long = Math.max(0L, budgetMin(c) * 60_000L - usedMs(c))

    fun refund(c: Context, ms: Long) {
        Store.setL(c, "rec_ms", Math.max(0L, usedMs(c) - ms))
    }

    fun addUsed(c: Context, ms: Long) {
        Store.setL(c, "rec_ms", usedMs(c) + ms)
        Store.setL(c, "rec_day", today())
    }
}

object Gates {
    /** Recupero: un minuto di attesa, poi 10 minuti, al massimo una volta all'ora. */
    val pause: Gate = Gate("pau", 60_000L, 10 * 60_000L, 24, 60 * 60_000L).also { g ->
        // l'attesa cresce a ogni recupero del giorno: serve a non farne un'abitudine
        g.dyn = { c -> (if (Schedule.active(c)) 5 * 60_000L else 60_000L) + Math.min(g.used(c), 6) * Level.extraWaitMs(c) }
        g.lenDyn = { c -> Math.min(Level.pauseMin(c) * 60_000L, Math.max(60_000L, Level.budgetLeftMs(c))) }
        g.blocked = { c -> Level.budgetLeftMs(c) <= 0L }
        g.onClaim = { c, len -> Level.addUsed(c, len) }
        // se chiudi prima, conta solo il tempo davvero usato
        g.onCancel = { c, left -> Level.refund(c, left) }
    }
    val unlock = Gate("unl", 60 * 60_000L, 5 * 60_000L, 1)
    /** Sblocco di un'app che hai bloccato: subito, durata a scelta (1, 2 o 3 ore), una sola volta al giorno. */
    val pass = Gate("pas", 0L, 60 * 60_000L, 1)

    fun armed(c: Context) = Store.b(c, "armed")

    /** Feed e Reels si vedono solo durante un recupero. */
    fun socialOpen(c: Context) = pause.state(c) == GState.ACTIVE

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
