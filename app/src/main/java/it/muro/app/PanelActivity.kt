package it.muro.app

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Schermata principale di Muro: prima configurazione, protezione, recuperi, impostazioni.
 */
class PanelActivity : Activity() {

    private val fg = Ui.ink
    private val acc = Ui.azure
    private val dim = Ui.dim
    private val cardC = Color.parseColor("#FFFFFF")
    private val soft = Color.parseColor("#E3F0FD")
    private val red = Ui.red

    private val h = Handler(Looper.getMainLooper())
    private lateinit var dyn: LinearLayout
    private lateinit var tvMsg: TextView
    private var lastSig = ""
    private val lines = ArrayList<Pair<TextView, Gate>>()
    private val rings = ArrayList<Pair<RingView, Gate>>()
    private lateinit var mascot: MascotView
    private lateinit var tabBar: LinearLayout
    private lateinit var scroll: ScrollView
    private var tab = 0
    private var ageOk: CheckBox? = null
    private var ageChecked = false

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            h.postDelayed(this, 1000L)
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(L.wrap(newBase))
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun lp(top: Int): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        p.topMargin = dp(top)
        return p
    }

    private fun text(s: String, sp: Float, color: Int, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = sp
        t.setTextColor(color)
        if (bold) t.setTypeface(null, Typeface.BOLD)
        return t
    }

    private fun btn(label: String, primary: Boolean = false, danger: Boolean = false, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = label
        b.isAllCaps = false
        b.textSize = 15f
        b.stateListAnimator = null
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        b.setTextColor(if (primary) Color.WHITE else if (danger) red else fg)
        b.background = if (primary) CutDrawable(acc, 0, dp(10).toFloat(), Ui.deep)
        else CutDrawable(soft, 0, dp(10).toFloat())
        b.setPadding(dp(18), dp(14), dp(24), dp(14))
        b.layoutParams = lp(10)
        b.setOnClickListener { onClick() }
        return b
    }

    private fun choice(label: String, on: Boolean, click: () -> Unit): TextView {
        val c = text(label, 14f, if (on) Color.WHITE else fg, true)
        c.gravity = Gravity.CENTER
        c.setPadding(dp(16), dp(10), dp(16), dp(10))
        val g = GradientDrawable()
        g.cornerRadius = dp(18).toFloat()
        g.setColor(if (on) acc else soft)
        c.background = g
        val p = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        p.rightMargin = dp(8)
        c.layoutParams = p
        c.setOnClickListener { click() }
        return c
    }

    private fun langRow(): View {
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(this)
        for (code in L.codes) {
            row.addView(choice(L.names[code] ?: code, L.lang == code) {
                if (L.lang != code) {
                    L.set(this, code)
                    recreate()
                }
            })
        }
        hs.addView(row)
        hs.layoutParams = lp(10)
        return hs
    }

    private fun link(label: String, url: String): TextView {
        val t = text(label, 14f, Ui.deep, true)
        t.setPadding(0, dp(10), dp(18), dp(10))
        t.setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (e: Exception) {
            }
        }
        return t
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        val frame = android.widget.FrameLayout(this)
        frame.addView(SkyView(this), ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        val sv = ScrollView(this)
        scroll = sv
        sv.isVerticalScrollBarEnabled = false
        frame.addView(sv, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(22), dp(48), dp(22), dp(120))
        sv.addView(col)

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        mascot = MascotView(this)
        head.addView(mascot, LinearLayout.LayoutParams(dp(124), dp(124)))
        val big = text("Argina", 42f, Color.WHITE)
        big.setTypeface(Ui.thin())
        big.setPadding(dp(6), 0, 0, 0)
        head.addView(big)
        col.addView(head)

        tvMsg = text("", 19f, Color.WHITE)
        tvMsg.setPadding(dp(24), dp(26), dp(30), dp(28))
        tvMsg.background = CutDrawable(Ui.glassSky, Ui.glassEdge, dp(26).toFloat())
        tvMsg.typeface = Ui.light()
        tvMsg.setLineSpacing(0f, 1.22f)
        tvMsg.elevation = dp(8).toFloat()
        tvMsg.layoutParams = lp(20)
        col.addView(tvMsg)

        dyn = LinearLayout(this)
        dyn.orientation = LinearLayout.VERTICAL
        dyn.layoutParams = lp(0)
        col.addView(dyn)

        tabBar = LinearLayout(this)
        tabBar.orientation = LinearLayout.HORIZONTAL
        tabBar.gravity = Gravity.CENTER
        tabBar.setPadding(dp(8), dp(8), dp(8), dp(8))
        val tbg = GradientDrawable()
        tbg.cornerRadius = dp(30).toFloat()
        tbg.setColor(Color.parseColor("#F2FFFFFF"))
        tabBar.background = tbg
        tabBar.elevation = dp(10).toFloat()
        val tlp = android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(66), Gravity.BOTTOM)
        tlp.setMargins(dp(16), 0, dp(16), dp(18))
        frame.addView(tabBar, tlp)
        tabBar.visibility = View.GONE

        setContentView(frame)
    }

    private fun buildTabs() {
        tabBar.removeAllViews()
        val names = arrayOf("🏠  " + L.t("Oggi"), "🧱  " + L.t("Blocchi"), "⚙️  " + L.t("Impostazioni"))
        for (i in names.indices) {
            val t = text(names[i], 13f, if (i == tab) Color.WHITE else dim, true)
            t.gravity = Gravity.CENTER
            t.setSingleLine(true)
            val g = GradientDrawable()
            g.cornerRadius = dp(24).toFloat()
            g.setColor(if (i == tab) acc else Color.TRANSPARENT)
            t.background = g
            t.setOnClickListener {
                if (tab != i) {
                    tab = i
                    lastSig = ""
                    refresh()
                    scroll.scrollTo(0, 0)
                }
            }
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            lp.setMargins(dp(3), 0, dp(3), 0)
            tabBar.addView(t, lp)
        }
    }

    override fun onResume() {
        super.onResume()
        ClockGuard.check(this)
        Morning.schedule(this)
        refreshMessage()
        lastSig = ""
        h.removeCallbacks(tick)
        h.post(tick)
        if (Store.b(this, "onboarded")) {
            Monetization.sync(this) {
                lastSig = ""
                refresh()
            }
            Monetization.prepareAds(this)
        }
    }

    override fun onPause() {
        h.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroy() {
        Monetization.detach()
        super.onDestroy()
    }

    private fun refreshMessage() {
        if (Store.b(this, "onboarded") && (!Gates.armed(this) || tab == 0)) {
            tvMsg.visibility = View.VISIBLE
            tvMsg.text = Messages.today(this)
        } else {
            tvMsg.visibility = View.GONE
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1 && resultCode == RESULT_OK) DnsVpnService.start(this)
        lastSig = ""
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        lastSig = ""
    }

    // ---------- stato ----------

    private fun adminCn() = ComponentName(this, AdminReceiver::class.java)

    private fun isAdmin(): Boolean {
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(adminCn())
    }

    private fun accessOn(): Boolean {
        val s = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val cn = ComponentName(this, GuardService::class.java)
        return s.contains(cn.flattenToString()) || s.contains(cn.flattenToShortString())
    }

    private fun fmt(ms: Long): String {
        val s = if (ms < 0L) 0L else ms / 1000L
        return String.format("%02d:%02d", s / 60L, s % 60L)
    }

    private fun updateRing(r: RingView, g: Gate) {
        val rem = g.remainingMs(this).toFloat()
        val min = L.t("min")
        when (g.state(this)) {
            GState.ACTIVE -> {
                r.fraction = Math.min(1f, rem / g.lenMs)
                r.big = Math.ceil(rem / 60000.0).toInt().toString()
                r.small = min
            }
            GState.WAITING -> {
                r.fraction = 1f - Math.min(1f, rem / g.delayMs)
                r.big = Math.ceil(rem / 60000.0).toInt().toString()
                r.small = min
            }
            GState.READY -> {
                r.fraction = Math.min(1f, rem / 600000f)
                r.big = Math.ceil(rem / 60000.0).toInt().toString()
                r.small = min
            }
            GState.LIMIT -> {
                if (g.cooldownMs > 0L) {
                    r.fraction = 1f - Math.min(1f, rem / g.cooldownMs)
                    r.big = Math.ceil(rem / 60000.0).toInt().toString()
                    r.small = min
                } else {
                    r.fraction = 0f
                    r.big = "0"
                    r.small = L.t("oggi")
                }
            }
            GState.IDLE -> {
                r.fraction = 1f
                r.big = g.left(this).toString()
                r.small = L.t("oggi")
            }
        }
    }

    private fun describe(g: Gate): String {
        return when (g.state(this)) {
            GState.ACTIVE -> L.f("Attivo · restano %s", fmt(g.remainingMs(this)))
            GState.WAITING -> L.f("In attesa · mancano %s", fmt(g.remainingMs(this)))
            GState.READY -> L.f("Pronto · conferma entro %s", fmt(g.remainingMs(this)))
            GState.LIMIT -> if (g.cooldownMs > 0L) L.f("Di nuovo tra %s", fmt(g.remainingMs(this))) else L.t("Limite di oggi raggiunto")
            GState.IDLE -> if (g.cooldownMs > 0L) L.t("Disponibile") else L.f("Disponibile · %d rimaste oggi", g.left(this))
        }
    }

    private var celebrating = false

    private fun celebrate() {
        if (celebrating || !Store.b(this, "onboarded") || !Gates.armed(this)) return
        val m = Streak.pendingMilestone(this)
        if (m == 0) return
        celebrating = true
        Streak.celebrated(this, m)
        AlertDialog.Builder(this)
            .setTitle(Streak.label(m))
            .setMessage(L.t("Ce l'hai fatta. Questo è tempo che torna a te. Continua così."))
            .setPositiveButton(L.t("Condividi la serie")) { _, _ ->
                val i = Intent(Intent.ACTION_SEND)
                i.type = "text/plain"
                i.putExtra(Intent.EXTRA_TEXT, L.f("%s con Argina. Niente Shorts, niente Reels.", Streak.label(m)))
                startActivity(Intent.createChooser(i, L.t("Condividi la serie")))
            }
            .setNegativeButton(L.t("Chiudi"), null)
            .setOnDismissListener { celebrating = false }
            .show()
    }

    private fun refresh() {
        Streak.update(this)
        celebrate()
        val sig = listOf(tab, Streak.current(this), Stats.today(this),
            Store.b(this, "onboarded"), Gates.armed(this), isAdmin(), VpnService.prepare(this) == null, accessOn(),
            Gates.pause.state(this), Gates.unlock.state(this), Entitlements.isPro(this), Entitlements.dayPassActive(this),
            L.lang, Modes.get(this), Morning.enabled(this)
        ).joinToString("|")
        if (sig != lastSig) {
            lastSig = sig
            rebuild()
        }
        mascot.mood = Mascot.moodNow(this)
        Widgets.refreshIfChanged(this)
        for ((tv, g) in lines) tv.text = describe(g)
        for ((r, g) in rings) updateRing(r, g)
    }

    // ---------- interfaccia dinamica ----------

    private fun card(title: String, sub: String, g: Gate?): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(dp(22), dp(20), dp(26), dp(20))
        c.background = CutDrawable(Color.parseColor("#EBFFFFFF"), Color.parseColor("#55FFFFFF"), dp(18).toFloat())
        c.elevation = dp(3).toFloat()
        c.layoutParams = lp(16)
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        left.addView(text(title, 17f, fg, true))
        if (sub.isNotEmpty()) {
            val s = text(sub, 12.5f, dim)
            s.setPadding(0, dp(4), dp(8), dp(6))
            left.addView(s)
        }
        if (g != null) {
            val t = text("", 14.5f, acc, true)
            left.addView(t)
            lines.add(Pair(t, g))
        }
        top.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (g != null) {
            val r = RingView(this).light()
            top.addView(r, LinearLayout.LayoutParams(dp(78), dp(78)))
            rings.add(Pair(r, g))
        }
        c.addView(top)
        dyn.addView(c)
        return c
    }

    private fun rebuild() {
        dyn.removeAllViews()
        lines.clear()
        rings.clear()
        ageOk = null
        refreshMessage()
        if (!Store.b(this, "onboarded")) {
            buildOnboarding()
            return
        }
        if (!Gates.armed(this)) {
            tabBar.visibility = View.GONE
            buildSetup()
            buildSettings()
            return
        }
        tabBar.visibility = View.VISIBLE
        buildTabs()
        when (tab) {
            0 -> buildArmed()
            1 -> buildBlocksTab()
            else -> buildSettings()
        }
    }

    // ---------- primo avvio ----------

    private fun buildOnboarding() {
        val c = card(L.t("Benvenuto"), L.t("Scegli la lingua e come vuoi usare Argina."), null)
        c.addView(langRow())

        val mode = Modes.get(this)
        c.addView(text(L.t("Come vuoi usarlo?"), 15f, fg, true).also { it.layoutParams = lp(18) })
        c.addView(btn((if (mode == Modes.BLOCKS) "✓ " else "") + L.t("Solo blocchi · tieni la tua schermata Home")) {
            Modes.set(this, Modes.BLOCKS)
            lastSig = ""
            refresh()
        })
        c.addView(btn((if (mode == Modes.LAUNCHER) "✓ " else "") + L.t("Launcher Argina · Home minimale con blocchi")) {
            Modes.set(this, Modes.LAUNCHER)
            lastSig = ""
            refresh()
        })
        c.addView(text(L.t("Puoi cambiare scelta in qualsiasi momento dalle impostazioni."), 12.5f, dim).also { it.layoutParams = lp(8) })

        val cb = CheckBox(this)
        cb.text = L.t("Ho almeno 16 anni e accetto Termini e Privacy")
        cb.setTextColor(fg)
        cb.textSize = 14f
        cb.layoutParams = lp(18)
        cb.isChecked = ageChecked
        cb.setOnCheckedChangeListener { _, v -> ageChecked = v }
        ageOk = cb
        c.addView(cb)
        val links = LinearLayout(this)
        links.addView(link(L.t("Informativa privacy"), BuildConfig.PRIVACY_URL))
        links.addView(link(L.t("Termini d'uso"), BuildConfig.TERMS_URL))
        c.addView(links)

        c.addView(btn(L.t("Continua"), primary = true) {
            if (ageOk?.isChecked != true) {
                Toast.makeText(this, L.t("Per continuare serve la tua conferma."), Toast.LENGTH_SHORT).show()
            } else {
                Store.setB(this, "onboarded", true)
                Modes.set(this, Modes.get(this))
                if (Modes.get(this) == Modes.LAUNCHER) askDefaultHome()
                onResume()
            }
        })
    }

    private fun askDefaultHome() {
        AlertDialog.Builder(this)
            .setMessage(L.t("Per usare Argina come schermata Home scegli Argina nella prossima schermata."))
            .setPositiveButton(L.t("Apri")) { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                } catch (e: Exception) {
                }
            }
            .setNegativeButton(L.t("Dopo"), null)
            .show()
    }

    // ---------- configurazione ----------

    private fun disclose(key: String, title: String, msg: String, go: () -> Unit) {
        if (Store.b(this, key)) {
            go()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(msg)
            .setPositiveButton(L.t("Accetto")) { _, _ ->
                Store.setB(this, key, true)
                go()
            }
            .setNegativeButton(L.t("No"), null)
            .show()
    }

    private fun buildSetup() {
        val admin = isAdmin()
        val vpn = VpnService.prepare(this) == null
        val access = accessOn()
        val c = card(L.t("Configurazione"), L.t("Tre passaggi, uno alla volta."), null)
        c.addView(btn((if (admin) "✓ " else "") + L.t("1 · Protezione dalla rimozione (facoltativa)")) {
            disclose(
                "consent_admin", L.t("Protezione dalla rimozione"),
                L.t("Argina diventa amministratore del dispositivo, così non si disinstalla con un tocco. Puoi sempre rimuoverlo: chiedi lo sblocco dentro Argina e aspetti 30 minuti. Argina non può cancellare i tuoi dati né controllare il telefono.")
            ) {
                val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminCn())
                i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, L.t("Protegge Argina dalla disinstallazione."))
                startActivity(i)
            }
        })
        c.addView(btn((if (vpn) "✓ " else "") + L.t("2 · Filtro contenuti per adulti (VPN locale)")) {
            disclose(
                "consent_vpn", L.t("Filtro per adulti"),
                L.t("Argina crea una VPN locale sul telefono solo per filtrare i siti per adulti. Non instrada la tua navigazione e non la registra. Le richieste DNS vengono inoltrate ai server DNS con filtro famiglia di Cloudflare e CleanBrowsing, che le elaborano secondo le loro informative.")
            ) {
                val i = VpnService.prepare(this)
                if (i != null) startActivityForResult(i, 1) else DnsVpnService.start(this)
            }
        })
        c.addView(btn((if (access) "✓ " else "") + L.t("3 · Accessibilità (per ultima)")) {
            disclose(
                "consent_acc", L.t("Accessibilità"),
                L.t("Argina usa il servizio di accessibilità di Android per leggere, solo sul tuo telefono, nomi delle schede e indirizzi dei browser, e chiudere feed, Reels e Shorts, le app che hai bloccato e i siti per adulti.\n\nNon salva e non invia a nessuno quello che legge. Non lo usa per altri scopi.")
            ) {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        })
        val ready = vpn && access
        c.addView(btn(if (ready) L.t("ATTIVA PROTEZIONE") else L.t("Completa i 3 passaggi"), primary = ready) {
            if (ready) confirmArm()
        })
    }

    private fun buildPlan() {
        val pro = Entitlements.isPro(this)
        val pass = Entitlements.dayPassActive(this)
        val sub = when {
            pro -> L.t("Pro attivo")
            pass -> L.f("Attivo ancora %s", LauncherData.lockText(Entitlements.dayPassUntil(this) - System.currentTimeMillis()))
            else -> L.t("Spento")
        }
        val c = card(L.t("Blocco di feed, Reels e Shorts"), sub, null)
        if (!pro) {
            c.addView(btn(L.t("Guarda una pubblicità · attivo 24 h"), primary = true) {
                Monetization.watchAdForDayPass(this) { ok ->
                    if (ok) {
                        Entitlements.grantDayPass(this)
                        lastSig = ""
                        refresh()
                    }
                }
            })
            c.addView(btn(L.t("Passa a Pro")) {
                Monetization.buyPro(this) { }
            })
        }
        c.addView(btn(L.t("Gestisci abbonamento")) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions")))
            } catch (e: Exception) {
            }
        })
    }

    private fun buildStreakCards() {
        val tot = Stats.total(this)
        val sc = card(L.t("I tuoi risultati"), "", null)
        sc.addView(text(L.f("Oggi: %d chiusure · circa %s risparmiati", Stats.today(this), Stats.hours(Stats.minutesToday(this))), 15f, fg, true))
        sc.addView(text(L.f("Da sempre: %d chiusure · circa %s", tot, Stats.hours(Stats.minutesTotal(this))), 12.5f, dim))
        if (!Entitlements.isPro(this) && tot >= 20) {
            sc.addView(text(L.t("Con Pro chiudo anche feed e Reels: risparmi molto di più."), 12.5f, dim))
        }

        val sn = Streak.current(this)
        val str = card(L.t("Serie"), L.f("Record: %d · un Recupero o uno sblocco azzera la serie.", Streak.best(this)), null)
        str.addView(text(Streak.label(sn), 26f, acc, true))
        if (Entitlements.isPro(this)) {
            str.addView(text(if (Streak.shieldReady(this)) L.t("Scudo Pro pronto: protegge la serie una volta a settimana.") else L.t("Scudo Pro usato: torna tra pochi giorni."), 12.5f, dim))
        } else if (sn >= 3) {
            str.addView(text(L.t("Con Pro uno scudo settimanale protegge la serie se hai bisogno di un Recupero."), 12.5f, dim))
            str.addView(btn(L.t("Passa a Pro"), primary = true) { Monetization.buyPro(this) { } })
        }
        str.addView(btn(L.t("Condividi la serie")) {
            val msg = L.f("%s con Argina. Niente Shorts, niente Reels.", Streak.label(Streak.current(this)))
            val i = Intent(Intent.ACTION_SEND)
            i.type = "text/plain"
            i.putExtra(Intent.EXTRA_TEXT, msg)
            startActivity(Intent.createChooser(i, L.t("Condividi la serie")))
        })

    }

    private fun buildArmed() {
        buildStreakCards()
        buildPlan()
        val st = text("●  " + L.t("Protezione attiva"), 14f, acc, true)
        st.setPadding(dp(16), dp(8), dp(16), dp(8))
        st.background = CutDrawable(Color.parseColor("#CCFFFFFF"), 0, dp(8).toFloat())
        val stp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        stp.topMargin = dp(20)
        st.layoutParams = stp
        dyn.addView(st)
    }

    private fun buildBlocksTab() {
        val apps = card(L.t("App bloccate da te"), L.t("Tocca un'app nell'elenco per bloccarla, ritardarla o sbloccarla."), null)
        val locked = LauncherData.lockedList(this)
        if (locked.isEmpty()) {
            apps.addView(text(L.t("Nessuna app bloccata."), 14f, dim))
        } else {
            for (x in locked) {
                apps.addView(text("🔒  " + x.first + "  ·  " + LauncherData.lockText(x.second), 15f, fg, true).also { it.setPadding(0, dp(4), 0, dp(4)) })
            }
        }
        apps.addView(btn(L.t("Gestisci app"), primary = true) {
            startActivity(Intent(this, ManageActivity::class.java))
        })

        val pau = card(L.t("Recupero"), L.t("Attesa 1 min · 10 min · 1 ogni ora"), Gates.pause)
        when (Gates.pause.state(this)) {
            GState.IDLE -> pau.addView(btn(L.t("Richiedi recupero")) {
                Gates.pause.request(this)
                lastSig = ""
                refresh()
            })
            GState.WAITING -> pau.addView(btn(L.t("Annulla richiesta")) {
                Gates.pause.cancel(this)
                lastSig = ""
                refresh()
            })
            GState.READY -> pau.addView(btn(L.t("Inizia recupero"), primary = true) {
                Gates.pause.claim(this)
                lastSig = ""
                refresh()
            })
            GState.ACTIVE -> pau.addView(btn(L.t("Termina recupero")) {
                Gates.pause.cancel(this)
                lastSig = ""
                refresh()
            })
            else -> {}
        }

        val unl = card(L.t("Sblocco e disattivazione"), L.t("Attesa 30 min · poi 5 min"), Gates.unlock)
        when (Gates.unlock.state(this)) {
            GState.IDLE -> unl.addView(btn(L.t("Richiedi sblocco")) {
                Gates.unlock.request(this)
                lastSig = ""
                refresh()
            })
            GState.WAITING -> unl.addView(btn(L.t("Annulla richiesta")) {
                Gates.unlock.cancel(this)
                lastSig = ""
                refresh()
            })
            GState.READY -> unl.addView(btn(L.t("Apri la finestra di sblocco (5 min)"), primary = true) {
                Gates.unlock.claim(this)
                lastSig = ""
                refresh()
            })
            GState.ACTIVE -> {
                unl.addView(btn(L.t("Disattiva protezione definitivamente"), danger = true) { confirmDisarm() })
                unl.addView(btn(L.t("Chiudi la finestra")) {
                    Gates.unlock.cancel(this)
                    lastSig = ""
                    refresh()
                })
            }
            else -> {}
        }
    }

    // ---------- impostazioni ----------

    private fun buildSettings() {
        val c = card(L.t("Impostazioni"), "", null)
        c.addView(text(L.t("Lingua"), 15f, fg, true).also { it.layoutParams = lp(4) })
        c.addView(langRow())

        val mode = Modes.get(this)
        c.addView(text(L.t("Modalità"), 15f, fg, true).also { it.layoutParams = lp(16) })
        c.addView(btn((if (mode == Modes.BLOCKS) "✓ " else "") + L.t("Solo blocchi")) {
            Modes.set(this, Modes.BLOCKS)
            lastSig = ""
            refresh()
        })
        c.addView(btn((if (mode == Modes.LAUNCHER) "✓ " else "") + L.t("Launcher Argina")) {
            Modes.set(this, Modes.LAUNCHER)
            lastSig = ""
            refresh()
            askDefaultHome()
        })
        if (mode == Modes.LAUNCHER) {
            c.addView(btn(L.t("Imposta Argina come Home")) {
                try {
                    startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                } catch (e: Exception) {
                }
            })
        }

        c.addView(text(L.t("Il tuo perché"), 15f, fg, true).also { it.layoutParams = lp(16) })
        val et = EditText(this)
        et.setText(Store.s(this, "goal", ""))
        et.hint = L.t("es. più tempo per la mia famiglia")
        et.setTextColor(fg)
        et.setHintTextColor(dim)
        et.maxLines = 3
        et.filters = arrayOf(android.text.InputFilter.LengthFilter(200))
        et.background = CutDrawable(cardC, Color.parseColor("#33000000"), dp(10).toFloat())
        et.setPadding(dp(18), dp(14), dp(18), dp(14))
        et.layoutParams = lp(8)
        c.addView(et)
        c.addView(btn(L.t("Salva")) {
            Store.setS(this, "goal", et.text.toString().trim())
            refreshMessage()
            Toast.makeText(this, L.t("Salvato"), Toast.LENGTH_SHORT).show()
        })

        val on = Morning.enabled(this)
        c.addView(btn(L.t("Promemoria del mattino") + ": " + if (on) L.t("sì") else L.t("no")) {
            if (on) {
                Store.setB(this, "morning_on", false)
                Morning.cancel(this)
            } else {
                Store.setB(this, "morning_on", true)
                Morning.schedule(this)
                if (Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
                ) {
                    requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 10)
                }
            }
            lastSig = ""
            refresh()
        })
        if (on) {
            val hh = Store.i(this, "wake_h", 7)
            val mm = Store.i(this, "wake_m", 30)
            c.addView(btn(String.format("%02d:%02d", hh, mm)) {
                TimePickerDialog(this, { _, nh, nm ->
                    Store.setI(this, "wake_h", nh)
                    Store.setI(this, "wake_m", nm)
                    Morning.schedule(this)
                    lastSig = ""
                    refresh()
                }, hh, mm, true).show()
            })
        }

        if (Monetization.privacyOptionsRequired(this)) {
            c.addView(btn(L.t("Opzioni privacy per la pubblicità")) { Monetization.showPrivacyOptions(this) })
        }

        val links = LinearLayout(this)
        links.addView(link(L.t("Informativa privacy"), BuildConfig.PRIVACY_URL))
        links.addView(link(L.t("Termini d'uso"), BuildConfig.TERMS_URL))
        links.addView(link(L.t("Supporto"), "mailto:" + BuildConfig.SUPPORT_MAIL))
        c.addView(links)
        val ver = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
        c.addView(text("Argina $ver", 12f, dim))
    }

    // ---------- azioni ----------

    private fun confirmArm() {
        AlertDialog.Builder(this)
            .setMessage(L.t("Per toglierlo servirà lo sblocco con 30 minuti di attesa. Continuare?"))
            .setPositiveButton(L.t("Attiva")) { _, _ ->
                Gates.resetAll(this)
                Store.setB(this, "armed", true)
                DnsVpnService.start(this)
                Morning.schedule(this)
                lastSig = ""
                refresh()
            }
            .setNegativeButton(L.t("No"), null)
            .show()
    }

    private fun confirmDisarm() {
        AlertDialog.Builder(this)
            .setMessage(L.t("Disattivare Argina del tutto?"))
            .setPositiveButton(L.t("Disattiva")) { _, _ ->
                Store.setB(this, "armed", false)
                Gates.resetAll(this)
                DnsVpnService.stop(this)
                try {
                    val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                    dpm.removeActiveAdmin(adminCn())
                } catch (e: Exception) {
                }
                Toast.makeText(this, L.t("Argina disattivato"), Toast.LENGTH_LONG).show()
                lastSig = ""
                refresh()
            }
            .setNegativeButton(L.t("No"), null)
            .show()
    }
}
