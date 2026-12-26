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
    private const val VER = 1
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
        val grp = try {
            when (Argi.exprNow(c)) {
                Expr.IRRITATED, Expr.ANGRY, Expr.FURIOUS, Expr.SUSPICIOUS, Expr.SAD, Expr.WORRIED, Expr.SLEEPY, Expr.SLEEP -> 1
                else -> 0
            }
        } catch (e: Exception) {
            0
        }
        val n = Streak.current(c)
        return if (grp == 1) 3 else if (n >= 30) 2 else if (n >= 5) 1 else 0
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


/** Fascia oraria protetta: feed e Reels restano chiusi e il recupero richiede 5 minuti di attesa. */
object Schedule {
    fun on(c: Context) = Store.b(c, "sc_on")
    fun startMin(c: Context): Int = Store.l(c, "sc_s", 360L).toInt()
    fun endMin(c: Context): Int = Store.l(c, "sc_e", 720L).toInt()

    private fun nowMin(): Int {
        val k = Calendar.getInstance()
        return k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE)
    }

    fun active(c: Context): Boolean {
        if (!on(c)) return false
        val s = startMin(c)
        val e = endMin(c)
        val n = nowMin()
        if (s == e) return false
        return if (s < e) n in s until e else (n >= s || n < e)
    }

    fun fmt(m: Int): String = String.format("%02d:%02d", (m / 60) % 24, m % 60)

    fun set(c: Context, enabled: Boolean, s: Int, e: Int) {
        Store.setB(c, "sc_on", enabled)
        Store.setL(c, "sc_s", s.toLong())
        Store.setL(c, "sc_e", e.toLong())
    }
}
