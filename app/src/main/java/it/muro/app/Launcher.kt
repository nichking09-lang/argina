package it.muro.app

import android.content.Context
import android.content.Intent

/** Dati del launcher: preferiti, app bloccate da te, ritardo di avvio per app. */
object LauncherData {

    class App(val label: String, val pkg: String)

    private val socialDefault = setOf(
        "com.instagram.android", "com.instagram.lite",
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.facebook.katana", "com.snapchat.android"
    )

    private fun read(c: Context, k: String): MutableList<String> =
        Store.s(c, k, "").split("\n").filter { it.isNotBlank() }.toMutableList()

    private fun write(c: Context, k: String, l: List<String>) {
        Store.setS(c, k, l.joinToString("\n"))
    }

    fun favs(c: Context): List<String> = read(c, "favs")

    fun isFav(c: Context, pkg: String): Boolean = favs(c).contains(pkg)

    fun toggleFav(c: Context, pkg: String) {
        val l = read(c, "favs")
        if (!l.remove(pkg)) l.add(pkg)
        write(c, "favs", l)
    }

    fun moveFav(c: Context, pkg: String, dir: Int) {
        val l = read(c, "favs")
        val i = l.indexOf(pkg)
        val j = i + dir
        if (i < 0 || j < 0 || j >= l.size) return
        l.removeAt(i)
        l.add(j, pkg)
        write(c, "favs", l)
    }

    private fun lockMap(c: Context): MutableMap<String, Long> {
        val m = LinkedHashMap<String, Long>()
        val now = System.currentTimeMillis()
        for (line in read(c, "lockuntil")) {
            val p = line.split("=")
            val u = if (p.size == 2) p[1].toLongOrNull() else null
            if (u != null && u > now) m[p[0]] = u
        }
        return m
    }

    private fun saveLocks(c: Context, m: Map<String, Long>) {
        write(c, "lockuntil", m.map { it.key + "=" + it.value })
    }

    fun isLocked(c: Context, pkg: String): Boolean = lockMap(c).containsKey(pkg)

    /** Millisecondi che mancano alla fine del blocco (0 se non bloccata). */
    fun lockLeftMs(c: Context, pkg: String): Long {
        val u = lockMap(c)[pkg] ?: return 0L
        return Math.max(0L, u - System.currentTimeMillis())
    }

    fun lockFor(c: Context, pkg: String, hours: Int) = lockForMinutes(c, pkg, hours * 60)

    /** Durata precisa in minuti, usata dal selettore a rotella. */
    fun lockForMinutes(c: Context, pkg: String, minutes: Int) {
        val m = lockMap(c)
        m[pkg] = System.currentTimeMillis() + minutes.coerceAtLeast(1) * 60_000L
        saveLocks(c, m)
    }

    fun unlock(c: Context, pkg: String) {
        val m = lockMap(c)
        m.remove(pkg)
        saveLocks(c, m)
    }

    /** App bloccate da te adesso: (nome, millisecondi rimasti). */
    fun lockedList(c: Context): List<Pair<String, Long>> {
        val pm = c.packageManager
        val now = System.currentTimeMillis()
        val out = ArrayList<Pair<String, Long>>()
        for ((pkg, until) in lockMap(c)) {
            val label = try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
                pkg
            }
            out.add(Pair(label, Math.max(0L, until - now)))
        }
        return out.sortedBy { it.first.lowercase() }
    }

    fun lockText(ms: Long): String {
        val mins = (ms + 59_999L) / 60_000L
        val h = mins / 60
        val m = mins % 60
        return if (h > 0) L.f("%dh %dm", h, m) else L.f("%dm", m)
    }

    /** Secondi di attesa prima che l'app si apra dal launcher. */
    fun delay(c: Context, pkg: String): Int {
        for (line in read(c, "delays")) {
            val p = line.split("=")
            if (p.size == 2 && p[0] == pkg) return p[1].toIntOrNull() ?: 0
        }
        return if (pkg in socialDefault) 8 else 0
    }

    fun setDelay(c: Context, pkg: String, sec: Int) {
        val l = read(c, "delays").filter { !it.startsWith("$pkg=") }.toMutableList()
        l.add("$pkg=$sec")
        write(c, "delays", l)
    }

    fun apps(c: Context): List<App> {
        val pm = c.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0)
            .map { App(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.pkg != c.packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }
}
