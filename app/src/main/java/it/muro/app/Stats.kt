package it.muro.app

import android.content.Context
import java.time.LocalDate

/** Contatori semplici: quante volte Argina ha chiuso qualcosa, oggi e in totale. Restano sul telefono. */
/** Tempo di schermo vero, letto dal telefono (serve il permesso "Accesso ai dati di utilizzo"). */
object Usage {
    /** App di feed e video brevi: e' il tempo che Argina vuole ridurre. */
    val pkgs = setOf(
        "com.instagram.android", "com.instagram.lite",
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go", "com.ss.android.ugc.tiktok.lite",
        "com.google.android.youtube", "com.facebook.katana", "com.facebook.lite", "com.snapchat.android",
        "com.twitter.android", "com.reddit.frontpage"
    )

    fun granted(c: Context): Boolean = try {
        val ao = c.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        val mode = ao.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.packageName)
        mode == android.app.AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) {
        false
    }

    fun settingsIntent(): android.content.Intent = android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)

    private fun mgr(c: Context) = c.getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager

    /** Minuti di feed/video brevi tra due istanti. */
    fun minutes(c: Context, from: Long, to: Long): Int {
        if (!granted(c)) return 0
        return try {
            val m = mgr(c).queryAndAggregateUsageStats(from, to)
            var ms = 0L
            for (p in pkgs) ms += m[p]?.totalTimeInForeground ?: 0L
            (ms / 60_000L).toInt()
        } catch (e: Exception) {
            0
        }
    }

    fun dayStart(day: Long): Long = java.time.LocalDate.ofEpochDay(day).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun minutesOn(c: Context, day: Long): Int = minutes(c, dayStart(day), dayStart(day + 1))

    /** Usa il telefono la notte (23-6)? Minuti medi al giorno negli ultimi 3 giorni, su tutte le app. */
    fun nightMinutes(c: Context): Int {
        if (!granted(c)) return -1
        return try {
            val now = System.currentTimeMillis()
            val ev = mgr(c).queryEvents(now - 3L * 86_400_000L, now)
            val e = android.app.usage.UsageEvents.Event()
            var open = 0L
            var total = 0L
            val zone = java.time.ZoneId.systemDefault()
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e)
                if (e.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) open = e.timeStamp
                else if ((e.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED) && open > 0L) {
                    val hr = java.time.Instant.ofEpochMilli(open).atZone(zone).hour
                    if (hr >= 23 || hr < 6) total += e.timeStamp - open
                    open = 0L
                }
            }
            (total / 60_000L / 3L).toInt()
        } catch (x: Exception) {
            -1
        }
    }

    /** Alla prima concessione: la tua media dei 7 giorni prima di oggi diventa il "prima". */
    fun measureBaseline(c: Context) {
        if (!granted(c) || Store.b(c, "bl_auto")) return
        val today = java.time.LocalDate.now().toEpochDay()
        val avg = minutes(c, dayStart(today - 7), dayStart(today)) / 7
        Store.setB(c, "bl_auto", true)
        if (avg >= 10) Stats.setBaseline(c, avg)
    }
}

object Stats {
    /** Quanto tempo al giorno ci perdevi prima (lo dici tu). Il tempo recuperato e' la differenza rispetto a prima. */
    fun baseline(c: Context): Int = Store.i(c, "bl_min", 60)
    fun setBaseline(c: Context, m: Int) {
        Store.setI(c, "bl_min", m)
        Store.setB(c, "bl_set", true)
    }

    /** Giorno passato: se e' stato pulito si somma tutto il tempo di prima, altrimenti la meta'. */
    fun addDay(c: Context, clean: Boolean, day: Long = -1L) {
        val b = baseline(c)
        var v = if (clean) b else b / 2
        if (day > 0L && Usage.granted(c)) {
            val u = Usage.minutesOn(c, day)
            if (u > 0 || clean) v = (b - u).coerceIn(0, b)
        }
        Store.setL(c, "sv_total", Store.l(c, "sv_total") + v)
        if (day > 0L) {
            val h = Store.s(c, "sv_hist")
            val all = if (h.isEmpty()) day.toString() + ":" + v else h + ";" + day + ":" + v
            val parts = all.split(";")
            Store.setS(c, "sv_hist", if (parts.size > 400) parts.takeLast(400).joinToString(";") else all)
        }
    }

    /** Giorni passati: (giorno, minuti risparmiati). */
    fun hist(c: Context): List<Pair<Long, Int>> {
        val out = ArrayList<Pair<Long, Int>>()
        for (x in Store.s(c, "sv_hist").split(";")) {
            val t = x.split(":")
            if (t.size == 2) out.add(Pair(t[0].toLongOrNull() ?: continue, t[1].toIntOrNull() ?: continue))
        }
        return out
    }

    /** Minuti risparmiati in un dato giorno (oggi: stima in corso). */
    fun savedOn(c: Context, day: Long): Int {
        if (day == LocalDate.now().toEpochDay()) return minutesToday(c)
        return hist(c).lastOrNull { it.first == day }?.second ?: 0
    }

    fun daysSinceInstall(c: Context): Int = try {
        ((System.currentTimeMillis() - c.packageManager.getPackageInfo(c.packageName, 0).firstInstallTime) / 86_400_000L).toInt() + 1
    } catch (e: Exception) {
        1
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
        if (Usage.granted(c)) {
            val calm = java.util.Calendar.getInstance()
            val mm = calm.get(java.util.Calendar.HOUR_OF_DAY) * 60 + calm.get(java.util.Calendar.MINUTE)
            val fr = (mm - 7 * 60).coerceIn(0, 16 * 60).toFloat() / (16 * 60)
            val used = Usage.minutesOn(c, today())
            return Math.max(0, (baseline(c) * fr).toInt() - used)
        }
        val cal = java.util.Calendar.getInstance()
        val mins = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        val frac = (mins - 7 * 60).coerceIn(0, 16 * 60).toFloat() / (16 * 60)
        var v = baseline(c) * frac
        if (Store.l(c, "st_dirty", -1L) == today()) v /= 2f
        return v.toInt()
    }

    fun minutesTotal(c: Context): Int = Store.l(c, "sv_total").toInt() + minutesToday(c)

    fun hours(min: Int): String =
        if (min >= 60) L.f("%dh %dm", min / 60, min % 60) else L.f("%dm", min)
}
