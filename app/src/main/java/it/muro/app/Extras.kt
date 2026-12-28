package it.muro.app

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.LruCache
import java.io.File
import java.io.RandomAccessFile
import java.util.Calendar


/** Illustrazioni (alberi, pose di Argi, sfondi...) impacchettate in un solo file con un indice. */
object ArtPack {
    private const val VER = 4
    private var idx: HashMap<String, IntArray>? = null
    private var file: File? = null
    private val cache = object : LruCache<String, Bitmap>(40 * 1024 * 1024) {
        override fun sizeOf(k: String, v: Bitmap): Int = v.byteCount
    }

    @Synchronized
    private fun init(c: Context) {
        if (idx != null) return
        val map = HashMap<String, IntArray>()
        try {
            val f = File(c.filesDir, "art_v$VER.bin")
            if (!f.exists() || f.length() < 1000L) {
                val tmp = File(c.filesDir, "art_tmp.bin")
                c.assets.open("art/pack.bin").use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                tmp.renameTo(f)
            }
            file = f
            c.assets.open("art/index.txt").bufferedReader().useLines { ls ->
                for (l in ls) {
                    val t = l.trim().split(" ")
                    if (t.size == 3) map[t[0]] = intArrayOf(t[1].toInt(), t[2].toInt())
                }
            }
        } catch (e: Exception) {
        }
        idx = map
    }

    private val nameCache = HashMap<String, List<String>>()

    @Synchronized
    fun names(c: Context, prefix: String): List<String> {
        init(c)
        return nameCache.getOrPut(prefix) { idx!!.keys.filter { it.startsWith(prefix) }.sorted() }
    }

    @Synchronized
    fun get(c: Context, name: String): Bitmap? {
        init(c)
        cache.get(name)?.let { return it }
        val e = idx!![name] ?: return null
        val f = file ?: return null
        return try {
            val buf = ByteArray(e[1])
            RandomAccessFile(f, "r").use { r ->
                r.seek(e[0].toLong())
                r.readFully(buf)
            }
            val b = BitmapFactory.decodeByteArray(buf, 0, buf.size)
            if (b != null) cache.put(name, b)
            b
        } catch (e2: Exception) {
            null
        }
    }

    /** Sceglie una variante numerata: pick(c, "alberi", 7) -> "alberi_0N". */
    fun pick(c: Context, prefix: String, seed: Int): Bitmap? {
        val l = names(c, prefix)
        if (l.isEmpty()) return null
        return get(c, l[Math.abs(seed) % l.size])
    }
}


/** L'icona mantiene sempre il muro: cambiano colore e badge secondo come stai andando. */
object AppIcon {
    private val names = arrayOf("IconMain", "IconHot", "IconGold", "IconCold")

    fun enabled(c: Context) = !Store.b(c, "icon_dyn_off")

    private fun want(c: Context): Int {
        val n = Streak.current(c)
        return if (n >= 30) 2 else if (n >= 5) 1 else 0
    }

    fun refresh(c: Context, force: Boolean = false) {
        try {
            val ctx = c.applicationContext
            val w = if (enabled(ctx)) want(ctx) else 0
            val cur = Store.l(ctx, "icon_cur", 0L).toInt()
            val now = System.currentTimeMillis()
            if (w == cur) return
            // al massimo un cambio ogni 6 ore, cosi' il launcher non sfarfalla
            if (!force && enabled(ctx) && now - Store.l(ctx, "icon_t") < 6 * 3600_000L) return
            val pm = ctx.packageManager
            pm.setComponentEnabledSetting(ComponentName(ctx.packageName, "it.muro.app." + names[w]), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            for (i in names.indices) if (i != w) {
                pm.setComponentEnabledSetting(ComponentName(ctx.packageName, "it.muro.app." + names[i]), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            }
            Store.setL(ctx, "icon_cur", w.toLong())
            Store.setL(ctx, "icon_t", now)
        } catch (e: Exception) {
        }
    }
}


/** Riquadri delle impostazioni rapide: blocca l'app che stavi usando per 1, 2 o 3 ore con un tocco. */
abstract class QuickLockTile(private val hours: Int) : TileService() {
    override fun onStartListening() {
        val t = qsTile ?: return
        t.state = Tile.STATE_INACTIVE
        t.label = L.f("Blocca app %d h", hours)
        t.updateTile()
    }

    override fun onClick() {
        L.init(applicationContext)
        val pkg = GuardService.lastApp
        val t = qsTile
        if (pkg.isEmpty() || pkg == packageName) {
            t?.label = L.t("Nessuna app")
            t?.updateTile()
            return
        }
        LauncherData.lockForMs(this, pkg, hours * 3_600_000L)
        t?.label = L.t("Bloccata")
        t?.updateTile()
        try {
            GuardService.inst?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        } catch (e: Exception) {
        }
    }
}

class QuickLock1 : QuickLockTile(1)
class QuickLock2 : QuickLockTile(2)
class QuickLock3 : QuickLockTile(3)


/**
 * Orari protetti (fino a 4 fasce, ognuna con i suoi giorni). Feed e Reels restano chiusi e il recupero
 * richiede 5 minuti di attesa. Ogni modifica che riduce la protezione (spegnere, accorciare, togliere giorni)
 * entra in vigore solo dopo 5 minuti e si puo' annullare; le modifiche che proteggono di piu' valgono subito.
 */
class Sch(val on: Boolean, val s: Int, val e: Int, val mask: Int)

object Schedule {
    const val WAIT_MS = 5 * 60_000L
    const val MAX = 4

    private fun parse(t: String): MutableList<Sch> {
        val out = ArrayList<Sch>()
        for (part in t.split(";")) {
            val f = part.split(",")
            if (f.size < 4) continue
            try {
                out.add(Sch(f[0] == "1", f[1].toInt(), f[2].toInt(), f[3].toInt()))
            } catch (x: Exception) {
            }
        }
        return out
    }

    private fun ser(l: List<Sch>): String = l.joinToString(";") { (if (it.on) "1" else "0") + "," + it.s + "," + it.e + "," + it.mask }

    /** Applica la modifica in attesa se i 5 minuti sono passati. */
    private fun settle(c: Context) {
        val t = Store.l(c, "sc_pend_t")
        if (t != 0L && System.currentTimeMillis() >= t) {
            Store.setS(c, "sc_list", Store.s(c, "sc_pend"))
            Store.setS(c, "sc_pend", "")
            Store.setL(c, "sc_pend_t", 0L)
        }
    }

    fun list(c: Context): MutableList<Sch> {
        settle(c)
        val t = Store.s(c, "sc_list", "")
        if (t.isEmpty() && !Store.b(c, "sc_init")) {
            return mutableListOf(Sch(false, 360, 720, 127))
        }
        return parse(t)
    }

    fun pendingList(c: Context): List<Sch>? {
        settle(c)
        if (Store.l(c, "sc_pend_t") == 0L) return null
        return parse(Store.s(c, "sc_pend"))
    }

    fun pendingLeftMs(c: Context): Long {
        settle(c)
        val t = Store.l(c, "sc_pend_t")
        return if (t == 0L) 0L else Math.max(0L, t - System.currentTimeMillis())
    }

    fun cancelPending(c: Context) {
        Store.setS(c, "sc_pend", "")
        Store.setL(c, "sc_pend_t", 0L)
    }

    private fun dayIdx(k: Calendar): Int = (k.get(Calendar.DAY_OF_WEEK) + 5) % 7

    fun active(c: Context): Boolean {
        val k = Calendar.getInstance()
        val d = dayIdx(k)
        val n = k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE)
        for (x in list(c)) {
            if (!x.on || x.s == x.e) continue
            if (x.s < x.e) {
                if (n in x.s until x.e && (x.mask shr d) and 1 == 1) return true
            } else {
                if (n >= x.s && (x.mask shr d) and 1 == 1) return true
                if (n < x.e && (x.mask shr ((d + 6) % 7)) and 1 == 1) return true
            }
        }
        return false
    }

    /** Fine della fascia attiva adesso, in minuti dal giorno (per mostrarla). */
    fun activeEnd(c: Context): Int {
        val k = Calendar.getInstance()
        val d = dayIdx(k)
        val n = k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE)
        for (x in list(c)) {
            if (!x.on || x.s == x.e) continue
            if (x.s < x.e) {
                if (n in x.s until x.e && (x.mask shr d) and 1 == 1) return x.e
            } else {
                if (n >= x.s && (x.mask shr d) and 1 == 1) return x.e
                if (n < x.e && (x.mask shr ((d + 6) % 7)) and 1 == 1) return x.e
            }
        }
        return 0
    }

    private fun coverage(l: List<Sch>): BooleanArray {
        val a = BooleanArray(7 * 1440)
        for (x in l) {
            if (!x.on || x.s == x.e) continue
            for (d in 0 until 7) {
                if ((x.mask shr d) and 1 == 0) continue
                if (x.s < x.e) {
                    for (m in x.s until x.e) a[d * 1440 + m] = true
                } else {
                    for (m in x.s until 1440) a[d * 1440 + m] = true
                    for (m in 0 until x.e) a[((d + 1) % 7) * 1440 + m] = true
                }
            }
        }
        return a
    }

    /** Vero se la nuova lista protegge almeno tutto quello che proteggeva la vecchia. */
    private fun covers(newL: List<Sch>, old: List<Sch>): Boolean {
        val n = coverage(newL)
        val o = coverage(old)
        for (i in n.indices) if (o[i] && !n[i]) return false
        return true
    }

    /** Ritorna true se la modifica e' stata applicata subito, false se e' in attesa di 5 minuti. */
    fun propose(c: Context, newL: List<Sch>): Boolean {
        val old = list(c)
        Store.setB(c, "sc_init", true)
        if (covers(newL, old)) {
            Store.setS(c, "sc_list", ser(newL))
            cancelPending(c)
            return true
        }
        Store.setS(c, "sc_pend", ser(newL))
        Store.setL(c, "sc_pend_t", System.currentTimeMillis() + WAIT_MS)
        return false
    }

    fun fmt(m: Int): String = String.format("%02d:%02d", (m / 60) % 24, m % 60)

    fun daysText(mask: Int): String {
        if (mask == 127) return L.t("Ogni giorno")
        val names = arrayOf(L.t("Lun"), L.t("Mar"), L.t("Mer"), L.t("Gio"), L.t("Ven"), L.t("Sab"), L.t("Dom"))
        val sb = ArrayList<String>()
        for (i in 0 until 7) if ((mask shr i) and 1 == 1) sb.add(names[i])
        return sb.joinToString(" ")
    }
}
