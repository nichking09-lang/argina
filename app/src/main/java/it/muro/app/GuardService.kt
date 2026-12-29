package it.muro.app

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.VpnService
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

/**
 * Il "guardiano": guarda cosa c'e' sullo schermo e ti riporta alla home quando
 *  - sei dentro Shorts di YouTube (sempre) o su feed/Reels di Instagram, TikTok, Facebook (salvo recupero)
 *  - apri un'app che hai bloccato tu (salvo sblocco)
 *  - un browser mostra un indirizzo per adulti, Shorts, o feed/Reels
 *  - apri impostazioni / disinstallazione dove compare Muro (senza sblocco attivo)
 */
class GuardService : AccessibilityService() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(L.wrap(newBase))
    }

    private val h = Handler(Looper.getMainLooper())
    private val rescan = Runnable {
        try {
            val r = rootInActiveWindow
            val p = r?.packageName?.toString()
            if (r != null && p != null && p != packageName) handle(p, r)
        } catch (e: Exception) {
        }
    }
    private var ovView: View? = null
    private var ovPkg = ""
    private var ovAnim: ValueAnimator? = null
    private var ovFrac = 1f
    private var ovFull = 0
    /** Attesa interrotta (cambio scheda): il tempo gia' scorso non si perde. pkg -> (secondi rimasti, quando). */
    private val pending = HashMap<String, Pair<Long, Long>>()
    private val seen = HashMap<String, Long>()
    private var lastScan = 0L
    private var lastKick = 0L
    private var kicks = 0
    private var lastPkg = ""
    private var appSince = 0L
    private var curPkg = ""
    private var homePkgs: Set<String>? = null

    /** Sullo schermo c'e' il tuo nome (profilo/canale): i tuoi video restano liberi. */
    private fun ownShown(root: AccessibilityNodeInfo, key: String): Boolean {
        val hs = Store.s(this, key, "").split(",", " ", ";", "\n").map { it.trim().removePrefix("@") }.filter { it.length >= 2 }
        if (hs.isEmpty()) return false
        return try {
            hs.any { hnd -> root.findAccessibilityNodeInfosByText(hnd).any { it.isVisibleToUser } }
        } catch (e: Exception) {
            false
        }
    }

    private fun isHomePkg(pkg: String): Boolean {
        var h = homePkgs
        if (h == null) {
            val set = HashSet<String>()
            try {
                val i = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)
                for (r in packageManager.queryIntentActivities(i, 0)) set.add(r.activityInfo.packageName)
            } catch (e: Exception) {
            }
            homePkgs = set
            h = set
        }
        return h.contains(pkg)
    }

    companion object {
        @Volatile var lastApp: String = ""
        @Volatile var inst: GuardService? = null
    }

    private val ytPkgs = setOf(
        "com.google.android.youtube", "com.google.android.apps.youtube.creator",
        "app.revanced.android.youtube", "com.vanced.android.youtube"
    )
    private val fbPkgs = setOf("com.facebook.katana", "com.facebook.lite")
    private val igPkgs = setOf("com.instagram.android", "com.instagram.lite")
    private val ttPkgs = setOf(
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.zhiliaoapp.musically.go", "com.ss.android.ugc.tiktok.lite"
    )
    private val browserPkgs = setOf(
        "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
        "org.mozilla.firefox", "org.mozilla.fenix", "org.mozilla.focus", "org.mozilla.firefox_beta",
        "com.sec.android.app.sbrowser", "com.microsoft.emmx", "com.brave.browser",
        "com.opera.browser", "com.opera.mini.native", "com.duckduckgo.mobile.android",
        "com.kiwibrowser.browser", "com.vivaldi.browser", "com.google.android.googlequicksearchbox",
        "com.android.browser", "mark.via.gp", "com.UCMobile.intl"
    )
    private val ttTabs = listOf(
        "Per te", "For You", "Para ti", "Pour toi", "Für dich", "Seguiti", "Following", "Siguiendo",
        "Abonnements", "Folge ich", "Amici", "Friends", "Amigos", "Amis", "Freunde", "Home", "Inizio",
        "Inicio", "Accueil", "Startseite", "Esplora", "Discover", "Explorar", "Découvrir", "Entdecken"
    )
    private val fbTabs = listOf("Home", "Video", "Reels", "Watch", "Inizio", "Inicio", "Accueil", "Startseite")
    private val urlIds = listOf(
        "url_bar", "url_bar_title", "mozac_browser_toolbar_url_view", "location_bar_edit_text",
        "url_field", "omnibarTextInput", "urlbar", "toolbar_url", "browser_toolbar_url"
    )

    private val watchdog = object : Runnable {
        override fun run() {
            tick()
            h.postDelayed(this, 10_000L)
        }
    }

    private fun watched(p: String) =
        p in ytPkgs || p in fbPkgs || p in igPkgs || p in ttPkgs || p in browserPkgs

    /**
     * Controllo periodico: se stai in un'app social o in un browser lo schermo viene riletto anche
     * quando l'app non manda eventi (un video fermo non ne manda). Fuori da queste app non fa nulla.
     */
    private val poller = object : Runnable {
        override fun run() {
            val p = curPkg
            val on = p.isNotEmpty() && watched(p)
            if (on && ovView == null && Gates.armed(this@GuardService)) {
                try {
                    val r = rootInActiveWindow
                    if (r != null && r.packageName?.toString() == p) handle(p, r)
                } catch (e: Exception) {
                }
            }
            h.postDelayed(this, if (on) 1_500L else 4_000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        h.post(watchdog)
        h.post(poller)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        hideDelay()
        h.removeCallbacks(watchdog)
        h.removeCallbacks(poller)
        super.onDestroy()
    }

    private fun tick() {
        ClockGuard.check(this)
        Streak.update(this)
        Widgets.refreshIfChanged(this)
        if (!Gates.armed(this)) return
        if (!DnsVpnService.up && VpnService.prepare(this) == null) {
            DnsVpnService.start(this)
        }
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null) return
        if (!Gates.armed(this)) return
        val type = e.eventType

        if (type == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            val p = e.packageName?.toString() ?: return
            if (p in browserPkgs) {
                val t = e.text?.joinToString(" ") ?: ""
                if (t.isNotEmpty() && Blocklist.isAdultText(t)) {
                    kick(L.t("Argina: contenuto bloccato"), true)
                }
            }
            return
        }

        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) return

        val now = SystemClock.uptimeMillis()
        if (type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && now - lastScan < 300L) return
        lastScan = now

        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        curPkg = pkg
        if (pkg != packageName && pkg != "com.android.systemui" && !isHomePkg(pkg)) {
            lastApp = pkg
            inst = this
        }
        if (pkg == packageName) {
            lastPkg = ""
            return
        }
        handle(pkg, root)
    }

    private fun handle(pkg: String, root: AccessibilityNodeInfo) {
        // 1) protezione delle impostazioni di Muro
        val updateOk = pkg.contains("packageinstaller") && !isRemoveScreen(root)
        val grantWin = Store.l(this, "usage_win", 0L) > System.currentTimeMillis() && !Usage.granted(this) &&
            (hasText(root, "utilizzo") || hasText(root, "usage") || hasText(root, "limitat") || hasText(root, "restricted") ||
                hasText(root, "Info app") || hasText(root, "App info") || hasText(root, "Informazioni"))
        if (!Gates.unlockActive(this) && !updateOk && !grantWin && isGuardPkg(pkg) &&
            (hasText(root, "Argina") || hasText(root, "DNS privato") || hasText(root, "Private DNS"))
        ) {
            kick(L.t("Argina: impostazioni protette"), true)
            return
        }

        // 1a) niente nuovi account o nuovi utenti sul telefono (si sblocca solo con lo sblocco di Argina)
        if (!Gates.unlockActive(this) && isAccountScreenPkg(pkg) && isAddAccountScreen(root)) {
            kick(L.t("Argina: nuovi account bloccati"), true)
            return
        }

        // 1b) app bloccate da te dal launcher (si aprono solo con uno sblocco o un recupero)
        if (LauncherData.isLocked(this, pkg) && Gates.pass.state(this) != GState.ACTIVE) {
            kick(L.t("Argina: app bloccata da te"), true)
            return
        }

        // 1c) ritardo di avvio (solo modalita' senza launcher: il launcher di Muro ha il suo)
        if (delayGate(pkg)) return

        // 2) browser
        if (pkg in browserPkgs) {
            val url = readUrl(root, pkg)
            if (url != null) {
                val v = urlVerdict(url)
                if (v == 1) {
                    kick(L.t("Argina: pagina bloccata"), true)
                } else if (v == 3 && Entitlements.feedBlocking(this)) {
                    kick(L.t("Argina: Shorts bloccati"), true)
                } else if (v == 2 && Entitlements.feedBlocking(this) && !Gates.socialOpen(this)) {
                    kick(L.t("Argina: feed bloccato"), true)
                }
            }
            return
        }

        // 3) app social
        if (pkg != lastPkg) {
            lastPkg = pkg
            appSince = SystemClock.uptimeMillis()
        }
        if (pkg in ytPkgs) {
            // YouTube e Studio non vengono mai bloccati: si chiude solo quando si apre uno Short
            if (Entitlements.feedBlocking(this) && inYtShorts(root, pkg) && !ownShown(root, "own_yt")) kick(L.t("Argina: Shorts bloccati"), false)
            return
        }
        if (Gates.socialOpen(this) || !Entitlements.feedBlocking(this)) return
        val settled = SystemClock.uptimeMillis() - appSince > 2_600L
        if (!settled) {
            // pausa all'ingresso: per ~2,5 secondi non si chiude nulla, poi si ricontrolla la schermata
            h.removeCallbacks(rescan)
            h.postDelayed(rescan, 2_700L)
            return
        }
        if (pkg in igPkgs) {
            // I profili (griglia di foto) restano liberi. Si chiude appena si apre una foto, un video o un Reel
            // di un altro profilo. I contenuti del proprio profilo restano liberi.
            val feedSel = inIgFeed(root, pkg)
            val own = anySelected(root.findAccessibilityNodeInfosByViewId("$pkg:id/profile_tab")) && !feedSel
            val onProfile = visId(root, pkg, "profile_tab_layout") || visId(root, pkg, "profile_header_container") ||
                visId(root, pkg, "row_profile_header")
            if (inIgReels(root, pkg)) {
                if (!own && !ownShown(root, "own_ig")) kick(L.t("Argina: Reels bloccati"), false)
            } else if (!own && !onProfile && !ownShown(root, "own_ig") && inIgPost(root, pkg)) {
                kick(L.t("Argina: feed bloccato"), true)
            } else if (!own && !onProfile && !ownShown(root, "own_ig") && feedSel) {
                kick(L.t("Argina: feed bloccato"), true)
            }
            return
        }
        if (pkg in ttPkgs) {
            if (settled && selectedTab(root, ttTabs) && !ownShown(root, "own_tt")) {
                kick(L.t("Argina: feed bloccato"), true)
            }
            return
        }
        if (pkg in fbPkgs) {
            if (settled && selectedTab(root, fbTabs)) {
                kick(L.t("Argina: feed bloccato"), true)
            }
        }
    }

    /** Una scheda del menu in basso con questo nome risulta selezionata. */
    private fun selectedTab(root: AccessibilityNodeInfo, names: List<String>): Boolean {
        for (n in names) {
            if (anySelected(root.findAccessibilityNodeInfosByText(n))) return true
        }
        return false
    }

    private fun isGuardPkg(p: String): Boolean =
        p.contains("settings") || p.contains("packageinstaller") ||
            p.contains("permissioncontroller") || p == "com.android.vending" ||
            p.contains("securitycenter") || p.contains("devicecare") || p.contains("smartmanager")

    private fun isAccountScreenPkg(p: String): Boolean =
        isGuardPkg(p) || p == "com.google.android.gms" || p == "com.google.android.youtube" ||
            p == "com.google.android.gm"

    /** Schermate per aggiungere un account o creare un utente/profilo sul telefono. */
    private fun isAddAccountScreen(root: AccessibilityNodeInfo): Boolean {
        val t = arrayOf(
            "Aggiungi account", "Aggiungi un account", "Crea account", "Crea un account Google",
            "Aggiungi utente", "Aggiungi un utente", "Nuovo utente", "Aggiungi profilo",
            "Add account", "Add an account", "Create account", "Create a Google Account",
            "Add user", "Add a user", "New user", "Add profile",
            "Añadir cuenta", "Añadir usuario", "Crear cuenta",
            "Ajouter un compte", "Ajouter un utilisateur", "Créer un compte",
            "Konto hinzufügen", "Nutzer hinzufügen", "Konto erstellen"
        )
        for (x in t) if (hasText(root, x)) return true
        return false
    }

    /** Schermata che parla di disinstallare/rimuovere: quella resta protetta. */
    private fun isRemoveScreen(root: AccessibilityNodeInfo): Boolean =
        hasText(root, "disinstall") || hasText(root, "uninstall") ||
            hasText(root, "rimuov") || hasText(root, "remove") || hasText(root, "elimin") ||
            hasText(root, "delete")

    private fun hasText(root: AccessibilityNodeInfo, t: String): Boolean {
        val l = root.findAccessibilityNodeInfosByText(t)
        return l != null && l.isNotEmpty()
    }

    private fun hasId(root: AccessibilityNodeInfo, pkg: String, id: String): Boolean {
        val l = root.findAccessibilityNodeInfosByViewId("$pkg:id/$id")
        return l != null && l.isNotEmpty()
    }

    /** Come hasId, ma solo se la vista e' davvero visibile (Instagram tiene in memoria le schede che non si vedono). */
    private fun visId(root: AccessibilityNodeInfo, pkg: String, id: String): Boolean {
        val l = root.findAccessibilityNodeInfosByViewId("$pkg:id/$id")
        if (l == null) return false
        for (n in l) {
            if (n.isVisibleToUser) return true
        }
        return false
    }

    private fun anySelected(l: List<AccessibilityNodeInfo>?): Boolean {
        if (l == null) return false
        for (n in l) {
            if (n.isSelected) return true
        }
        return false
    }

    private fun inYtShorts(root: AccessibilityNodeInfo, pkg: String): Boolean {
        val ids = listOf(
            "reel_player_page_container", "reel_watch_fragment_root", "reel_channel_bar", "reel_dyn_remix"
        )
        for (id in ids) {
            if (hasId(root, pkg, id)) return true
        }
        // le liste di Shorts (home, canale, ricerca) restano libere: si chiude solo il lettore a schermo intero
        return false
    }

    private fun inIgReels(root: AccessibilityNodeInfo, pkg: String): Boolean {
        val ids = listOf(
            "clips_viewer_view_pager", "clips_viewer_video_layout", "root_clips_layout",
            "clips_swipe_refresh_container"
        )
        for (id in ids) {
            if (hasId(root, pkg, id)) return true
        }
        return anySelected(root.findAccessibilityNodeInfosByViewId("$pkg:id/clips_tab"))
    }

    /** Un post (foto o video) aperto a pieno schermo, per esempio da un profilo. */
    private fun inIgPost(root: AccessibilityNodeInfo, pkg: String): Boolean {
        val ids = listOf(
            "row_feed_button_like", "row_feed_view_group_buttons", "row_feed_photo_profile_name",
            "media_set_row_content_identifier"
        )
        for (id in ids) {
            if (visId(root, pkg, id)) return true
        }
        return false
    }

    private fun inIgFeed(root: AccessibilityNodeInfo, pkg: String): Boolean {
        return anySelected(root.findAccessibilityNodeInfosByViewId("$pkg:id/feed_tab"))
    }

    private fun readUrl(root: AccessibilityNodeInfo, pkg: String): String? {
        for (id in urlIds) {
            val l = root.findAccessibilityNodeInfosByViewId("$pkg:id/$id")
            if (l != null) {
                for (n in l) {
                    val t = n.text?.toString()
                    if (!t.isNullOrEmpty()) return t
                }
            }
        }
        return null
    }

    private fun hostIn(host: String, list: List<String>): Boolean =
        list.any { host == it || host.endsWith(".$it") }

    /** 0 = ok, 1 = sempre bloccato, 2 = bloccato salvo recupero (feed e Reels) */
    private fun urlVerdict(url: String): Int {
        val s = url.lowercase()
        if (Blocklist.isAdultText(s)) return 1
        if (s.contains("youtube") && s.contains("/shorts")) return 3
        val rest = s.substringAfter("://")
        val host = rest.substringBefore('/').substringBefore('?').substringBefore(':')
        val path = "/" + rest.substringAfter('/', "").substringBefore('?').trim('/')
        val root = path == "/"
        if (hostIn(host, Blocklist.instagram) && (root || path.startsWith("/reel") || path.startsWith("/explore"))) return 2
        if (hostIn(host, Blocklist.facebook) && (root || path.startsWith("/reel") || path.startsWith("/watch") || path.startsWith("/video"))) return 2
        if (hostIn(host, Blocklist.tiktok) && (root || path.startsWith("/foryou") || path.startsWith("/explore") || path.startsWith("/following") || path.startsWith("/live"))) return 2
        return 0
    }

    // ---------- ritardo di avvio con schermata sopra l'app ----------

    /** true = la schermata di attesa e' in corso e il resto dei controlli puo' aspettare. */
    private fun delayGate(pkg: String): Boolean {
        if (!Modes.blocksOnly(this)) {
            hideDelay()
            return false
        }
        if (ovView != null) {
            if (pkg == ovPkg) return true
            hideDelay()
        }
        val d = LauncherData.delay(this, pkg)
        val now = SystemClock.uptimeMillis()
        if (d <= 0) return false
        val last = seen[pkg]
        if (last != null && now - last < 45_000L) {
            seen[pkg] = now
            return false
        }
        showDelay(pkg, d)
        return ovView != null
    }

    private fun showDelay(pkg: String, fullSecs: Int) {
        val sv = pending.remove(pkg)
        val secs = if (sv != null && SystemClock.uptimeMillis() - sv.second < 10 * 60_000L && sv.first > 0L && sv.first < fullSecs) sv.first.toInt() else fullSecs
        ovFull = secs
        ovFrac = 1f
        val label = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg
        }
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val ctx: Context = this

        val rootV = FrameLayout(ctx)
        rootV.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#FF4FB8F2"), Color.parseColor("#FF1B4FA8"))
        )
        rootV.isClickable = true
        val col = LinearLayout(ctx)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER

        fun t(s: String, sp: Float, color: Int, face: android.graphics.Typeface): TextView {
            val v = TextView(ctx)
            v.text = s
            v.textSize = sp
            v.setTextColor(color)
            v.typeface = face
            v.gravity = Gravity.CENTER
            return v
        }
        val ag = ArgiView(ctx)
        ag.expr = Expr.SUSPICIOUS
        col.addView(ag, LinearLayout.LayoutParams(Ui.dpi(ctx, 120), Ui.dpi(ctx, 120)))
        col.addView(t(label, 32f, Ui.fg, Ui.thin()))
        val ring = RingView(ctx)
        val rl = LinearLayout.LayoutParams(Ui.dpi(ctx, 240), Ui.dpi(ctx, 240))
        rl.topMargin = Ui.dpi(ctx, 26)
        col.addView(ring, rl)
        val q = t(L.t("Ti serve davvero adesso?"), 16f, Ui.fgDim, Ui.light())
        val ql = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        ql.topMargin = Ui.dpi(ctx, 26)
        col.addView(q, ql)
        val cancel = t(L.t("Annulla"), 16f, Ui.fg, Ui.medium())
        cancel.setPadding(Ui.dpi(ctx, 40), Ui.dpi(ctx, 14), Ui.dpi(ctx, 46), Ui.dpi(ctx, 14))
        cancel.background = CutDrawable(Ui.glassSky, Ui.glassEdge, Ui.dpi(ctx, 10).toFloat())
        cancel.setOnClickListener {
            pending.remove(pkg)
            hideDelay(false)
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
        val cl = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        cl.topMargin = Ui.dpi(ctx, 30)
        col.addView(cancel, cl)
        rootV.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        try {
            wm.addView(rootV, lp)
        } catch (e: Exception) {
            return
        }
        ovView = rootV
        ovPkg = pkg

        ring.fraction = 1f
        ring.big = "$secs"
        ring.small = L.t("secondi")
        val total = secs * 1000L
        ovAnim?.cancel()
        ovAnim = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = total
            interpolator = LinearInterpolator()
            addUpdateListener {
                val f = it.animatedValue as Float
                ovFrac = f
                ring.fraction = f
                ring.big = Math.max(1, Math.ceil((f * secs).toDouble()).toInt()).toString()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: android.animation.Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (cancelled) return
                    // dopo l'attesa la tolleranza per il feed e' di appena ~2 secondi (il tempo di aprire l'app)
                    seen[pkg] = SystemClock.uptimeMillis()
                    lastPkg = pkg
                    appSince = SystemClock.uptimeMillis() + 800L
                    pending.remove(pkg)
                    hideDelay(false)
                }
            })
            start()
        }
    }

    private fun hideDelay(keep: Boolean = true) {
        if (keep && ovAnim != null && ovPkg.isNotEmpty()) {
            val left = Math.ceil((ovFrac * ovFull).toDouble()).toLong()
            if (left > 0L) pending[ovPkg] = Pair(left, SystemClock.uptimeMillis())
        }
        ovAnim?.cancel()
        ovAnim = null
        val v = ovView ?: return
        ovView = null
        ovPkg = ""
        try {
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v)
        } catch (e: Exception) {
        }
    }

    private fun kick(msg: String, hard: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (now - lastKick < 700L) return
        if (now - lastKick > 5000L) kicks = 0
        lastKick = now
        kicks++
        Stats.add(this)
        performGlobalAction(if (hard || kicks >= 2) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)
        try {
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
        }
    }
}
