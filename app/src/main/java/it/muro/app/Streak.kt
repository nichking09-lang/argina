package it.muro.app

import android.content.Context
import java.time.LocalDate

/**
 * Serie di giorni "puliti": un giorno e' pulito se con la protezione attiva
 * non hai usato ne' un Recupero ne' lo sblocco/disattivazione.
 * Funziona solo con la protezione armata; se la disattivi la serie riparte.
 */
object Streak {
    private fun today(): Long = LocalDate.now().toEpochDay()

    /** Chiamata quando si usa un Recupero o lo sblocco: la serie di oggi e' persa. */
    fun markDirty(c: Context) {
        // Pro: uno scudo a settimana protegge la serie da un Recupero o da uno sblocco
        if (shieldReady(c)) {
            Store.setL(c, "st_shield", today())
            return
        }
        if (Game.useShield(c)) return
        val shown = current(c)
        if (shown > 0) {
            Store.setL(c, "st_lost_n", shown.toLong())
            Store.setL(c, "st_lost_day", today())
        }
        Store.setL(c, "st_dirty", today())
        Store.setL(c, "st_cel", 0L)
    }

    fun shieldReady(c: Context): Boolean =
        Entitlements.isPro(c) && today() - Store.l(c, "st_shield", -7L) >= 7L

    /** Porta avanti il conteggio dei giorni completati. Si puo' chiamare quante volte si vuole. */
    fun update(c: Context) {
        val t = today()
        if (!Gates.armed(c)) {
            Store.setL(c, "st_n", 0L)
            Store.setL(c, "st_last", 0L)
            return
        }
        var last = Store.l(c, "st_last")
        var n = Store.l(c, "st_n")
        if (last == 0L) {
            Store.setL(c, "st_last", t - 1)
            Store.setL(c, "st_n", 0L)
            return
        }
        if (last > t) last = t - 1
        val dirty = Store.l(c, "st_dirty", -1L)
        var d = last + 1
        while (d < t) {
            n = if (dirty == d) 0L else n + 1
            Stats.addDay(c, dirty != d, d)
            if (dirty != d) {
                Game.earn(c, 10 + Math.min(n.toInt(), 10))
                addHist(c, d)
            }
            d++
        }
        Store.setL(c, "st_n", n)
        Store.setL(c, "st_last", t - 1)
        val shown = current(c)
        if (shown > Store.l(c, "st_best")) Store.setL(c, "st_best", shown.toLong())
    }

    private fun addHist(c: Context, d: Long) {
        val old = Store.s(c, "st_hist", "")
        val l = old.split(',').filter { it.isNotEmpty() }.takeLast(200).toMutableList()
        l.add(d.toString())
        Store.setS(c, "st_hist", l.joinToString(","))
    }

    /** Giorni puliti passati e quelli della serie in corso, per il calendario. */
    fun days(c: Context): Set<Long> {
        val set = HashSet<Long>()
        for (x in Store.s(c, "st_hist", "").split(',')) x.toLongOrNull()?.let { set.add(it) }
        val n = current(c)
        for (k in 0 until n) set.add(today() - k)
        return set
    }

    /** Giorni di fila mostrati (oggi compreso, se non l'hai ancora rotta). */
    fun current(c: Context): Int {
        if (!Gates.armed(c)) return 0
        if (Store.l(c, "st_dirty", -1L) == today()) return 0
        return Store.l(c, "st_n").toInt() + 1
    }

    /** Serie persa che si puo' ancora recuperare (entro la fine del giorno dopo): ritorna i giorni persi, altrimenti 0. */
    fun lostRecoverable(c: Context): Int {
        val n = Store.l(c, "st_lost_n").toInt()
        val day = Store.l(c, "st_lost_day", 0L)
        if (n <= 0 || day == 0L || !Gates.armed(c)) return 0
        return if (today() - day <= 1L) n else 0
    }

    /** Rimette in piedi la serie persa. Da chiamare solo dopo la ricompensa (o in prova, senza pubblicita'). */
    fun recover(c: Context) {
        val n = Store.l(c, "st_lost_n").toInt()
        val day = Store.l(c, "st_lost_day", 0L)
        if (n <= 0 || day == 0L) return
        if (Store.l(c, "st_dirty", -1L) == day) Store.setL(c, "st_dirty", -1L)
        if (day < today()) {
            Store.setL(c, "st_n", Store.l(c, "st_n") + n)
            addHist(c, day)
        }
        Store.setL(c, "st_lost_n", 0L)
        Store.setL(c, "st_cel", Math.min(Store.l(c, "st_cel"), (n - 1).toLong()))
    }

    val steps = intArrayOf(3, 7, 14, 21, 30, 45, 60, 80, 100, 125, 150, 180, 210, 250, 300, 365)

    /** Traguardo raggiunto e non ancora festeggiato (0 se nessuno). */
    fun pendingMilestone(c: Context): Int {
        val n = current(c)
        val done = Store.l(c, "st_cel").toInt()
        var hit = 0
        for (s in steps) if (n >= s && s > done) hit = s
        return hit
    }

    /** Punti totali e scudi dei traguardi appena raggiunti (per mostrarli nella festa). */
    fun rewardSum(c: Context, n: Int): IntArray {
        val done = Store.l(c, "st_cel").toInt()
        var pts = 0
        var sh = 0
        for (s in steps) if (s > done && s <= n) {
            pts += Game.bonusFor(s)
            sh += Game.shieldsFor(s)
        }
        return intArrayOf(pts, sh)
    }

    fun celebrated(c: Context, n: Int) {
        val done = Store.l(c, "st_cel").toInt()
        Store.setL(c, "st_cel", n.toLong())
        for (s in steps) if (s > done && s <= n) {
            Game.earn(c, Game.bonusFor(s))
            val k = Game.shieldsFor(s)
            if (k > 0) Game.addShields(c, k)
        }
    }

    fun best(c: Context): Int = Math.max(Store.l(c, "st_best").toInt(), current(c))

    fun label(n: Int): String =
        if (n == 1) L.t("1 giorno") else L.f("%d giorni", n)
}
