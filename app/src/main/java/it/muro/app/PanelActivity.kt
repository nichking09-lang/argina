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
import android.widget.ImageView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

import android.widget.FrameLayout

/**
 * Schermata principale di Argina: percorso della serie, missioni, blocchi e impostazioni.
 */
class PanelActivity : Activity() {

    private val fg = Kit.text
    private val acc = Kit.blue
    private val dim = Kit.dim
    private val cardC = Kit.surface
    private val soft = Kit.track
    private val red = Kit.red

    private val h = Handler(Looper.getMainLooper())
    private val schedTick = Runnable { lastSig = ""; refresh() }
    private lateinit var dyn: LinearLayout
    private var tvMsg: TextView? = null
    private var lastSig = ""
    private val lines = ArrayList<Pair<TextView, Gate>>()
    private val rings = ArrayList<Pair<RingView, Gate>>()
    private var mascot: ArgiView? = null
    private lateinit var navBox: LinearLayout
    private lateinit var navRow: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var tvStreak: TextView
    private lateinit var tvPts: TextView
    private lateinit var tvShield: TextView
    private lateinit var scroll: ScrollView
    private var tab = 0
    private lateinit var rootV: LinearLayout
    private var animNext = true
    private var levelUp = false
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

    private fun text(s: String, sp: Float, color: Int, bold: Boolean = false): TextView =
        Kit.label(this, s, sp, color, bold)

    private fun btn(label: String, primary: Boolean = false, danger: Boolean = false, onClick: () -> Unit): TextView {
        val b = Kit.button(this, label, if (primary) Kit.Style.PRIMARY else if (danger) Kit.Style.DANGER else Kit.Style.OUTLINE, onClick)
        b.layoutParams = lp(10)
        return b
    }

    private fun choice(label: String, on: Boolean, click: () -> Unit): TextView {
        val c = text(label, 13.5f, if (on) Color.WHITE else fg, true)
        c.gravity = Gravity.CENTER
        c.setPadding(dp(16), dp(10), dp(16), dp(10))
        val g = GradientDrawable()
        g.cornerRadius = dp(16).toFloat()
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
        val t = text(label, 14f, Kit.blue, true)
        t.setPadding(0, dp(10), dp(18), dp(10))
        t.setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (e: Exception) {
            }
        }
        return t
    }

    private fun statItem(ic: Ic, c: Int, accent: Int, tv: TextView, click: () -> Unit): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER
        r.addView(IconView(this, ic, c, accent), LinearLayout.LayoutParams(dp(26), dp(26)))
        tv.setPadding(dp(6), 0, 0, 0)
        r.addView(tv)
        r.setOnClickListener { click() }
        return r
    }

    private fun openStreak() = startActivity(Intent(this, StreakActivity::class.java))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Kit.bg)
        root.fitsSystemWindows = true
        rootV = root

        topBar = LinearLayout(this)
        topBar.orientation = LinearLayout.HORIZONTAL
        topBar.gravity = Gravity.CENTER_VERTICAL
        topBar.setPadding(dp(16), dp(8), dp(16), dp(8))
        val av = android.widget.ImageView(this)
        av.setImageResource(R.drawable.ic_launcher)
        av.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        topBar.addView(av, LinearLayout.LayoutParams(dp(40), dp(40)))
        tvStreak = text("0", 16f, Kit.fire, true)
        tvPts = text("0", 16f, Kit.gold, true)
        tvShield = text("0", 16f, Kit.blue, true)
        val w1 = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        topBar.addView(statItem(Ic.FLAME, Kit.fire, Kit.gold, tvStreak) { openStreak() }, w1)
        topBar.addView(statItem(Ic.COIN, Kit.gold, Kit.goldLip, tvPts) {
            toast(L.f("%d punti", Game.pts(this)))
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topBar.addView(statItem(Ic.SHIELD, Kit.blue, Color.WHITE, tvShield) { explainShield() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topBar.visibility = View.GONE
        root.addView(topBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val sv = ScrollView(this)
        scroll = sv
        sv.isVerticalScrollBarEnabled = false
        dyn = LinearLayout(this)
        dyn.orientation = LinearLayout.VERTICAL
        dyn.setPadding(dp(16), dp(8), dp(16), dp(24))
        sv.addView(dyn, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val stage = FrameLayout(this)
        stage.addView(sv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        stage.addView(WindView(this), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(stage, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        navBox = LinearLayout(this)
        navBox.orientation = LinearLayout.VERTICAL
        val line = View(this)
        line.setBackgroundColor(Color.TRANSPARENT)
        navBox.setBackgroundColor(Color.argb(228, 255, 255, 255))
        navBox.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)))
        navRow = LinearLayout(this)
        navRow.orientation = LinearLayout.HORIZONTAL
        navRow.gravity = Gravity.CENTER
        navRow.setPadding(dp(8), dp(8), dp(8), dp(8))
        navBox.addView(navRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        navBox.visibility = View.GONE
        root.addView(navBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        setContentView(root)
    }

    private fun buildTabs() {
        navRow.removeAllViews()
        val names = arrayOf(L.t("Oggi"), L.t("Cammino"), L.t("Missioni"), L.t("Blocchi"), L.t("Io"), L.t("Impostazioni"))
        val tops = arrayOf("#9FD4FF", "#A9E6A0", "#FFD39A", "#9BEBD0", "#FFC2D9", "#C6B8FF")
        val mids = arrayOf("#D6ECFF", "#DDF6D3", "#FFEBCB", "#D9F7EC", "#FFE3EE", "#E8E2FF")
        val bots = arrayOf("#FFF1DC", "#E6F7FF", "#FFE3EC", "#E3F2FF", "#FFF1DC", "#FFE8F4")
        val blobs = arrayOf("#66B7FF", "#6FD36B", "#FFB04A", "#3FD3A6", "#FF7FB0", "#9D86FF")
        val ti = Math.min(tab, tops.size - 1)
        val bc = Color.parseColor(blobs[ti])
        rootV.background = SoftBg(Color.parseColor(tops[ti]), Color.parseColor(mids[ti]), Color.parseColor(bots[ti]), Color.argb(110, Color.red(bc), Color.green(bc), Color.blue(bc)), Color.argb(80, 255, 150, 190))
        for (i in names.indices) {
            val icon = when (i) {
                0 -> IconView(this, Ic.HOME, Kit.fire, Color.parseColor("#8A3F00"))
                1 -> IconView(this, Ic.STAR, Kit.gold, Color.parseColor("#4A3500"))
                2 -> IconView(this, Ic.TARGET, Kit.red, Color.WHITE)
                3 -> IconView(this, Ic.LOCK, Kit.gold, Color.parseColor("#4A3500"))
                4 -> IconView(this, Ic.SHIELD, Kit.mint, Color.parseColor("#06463A"))
                else -> IconView(this, Ic.DOTS, Kit.blue, Color.WHITE)
            }
            val box = android.widget.FrameLayout(this)
            box.contentDescription = names[i]
            val g = GradientDrawable()
            g.cornerRadius = dp(14).toFloat()
            if (i == tab) {
                g.setColor(Color.parseColor("#E3F0FD"))
                g.setStroke(dp(2), Kit.blue)
            } else {
                g.setColor(Color.TRANSPARENT)
            }
            box.background = g
            box.addView(icon, android.widget.FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER))
            box.setOnClickListener {
                if (tab != i) {
                    animNext = true
                    tab = i
                    lastSig = ""
                    refresh()
                    scroll.scrollTo(0, 0)
                }
            }
            val p = LinearLayout.LayoutParams(0, dp(46), 1f)
            p.setMargins(dp(6), 0, dp(6), 0)
            navRow.addView(box, p)
        }
    }

    override fun onResume() {
        super.onResume()
        ClockGuard.check(this)
        AppIcon.refresh(this)
        Morning.schedule(this)
        Nudge.schedule(this)
        if (Build.VERSION.SDK_INT >= 33 && !Store.b(this, "notif_asked") &&
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
        ) {
            Store.setB(this, "notif_asked", true)
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 10)
        }
        refreshMessage()
        lastSig = ""
        h.removeCallbacks(tick)
        h.post(tick)
        if (Store.b(this, "onboarded")) {
            if (!Store.b(this, "intro_seen")) {
                startActivity(Intent(this, IntroActivity::class.java))
            } else if (!Store.b(this, "bl_set")) askBaseline()
            if (Edition.MONETIZATION) {
                Monetization.sync(this) {
                    lastSig = ""
                    refresh()
                }
                Monetization.prepareAds(this)
            }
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
        tvMsg?.text = Messages.bubble(this)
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

    private fun explain(title: String, msg: String) {
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
            .setTitle(title)
            .setMessage(msg)
            .setPositiveButton(L.t("Ho capito"), null)
            .show()
    }

    private fun explainShield() {
        explain(L.t("Cos'è uno Scudo?"),
            L.t("Lo Scudo protegge la tua serie di giorni.") + "\n\n" +
            L.t("Esempio: hai 20 giorni di serie e un giorno usi un Recupero per guardare i feed. Di solito la serie tornerebbe a zero.") + "\n\n" +
            L.t("Se hai uno Scudo, Argina lo usa al posto tuo: la serie resta a 20 e lo Scudo sparisce. Se non ne hai, la serie riparte da zero.") + "\n\n" +
            L.f("Ne hai %d. Ogni Scudo si compra con %d punti nella sezione Premi.", Game.shields(this), Game.SHIELD_COST))
    }

    private fun explainToken() {
        explain(L.t("Cos'è il Gettone Tempo?"),
            L.f("È un premio che compri con %d punti: ottieni %d minuti in cui feed e Reels sono liberi, senza aspettare.", Game.TOKEN_COST, Game.TOKEN_MIN) + "\n\n" +
            L.t("Puoi usarne uno solo al giorno. Non rompe la serie, perché i minuti te li sei guadagnati."))
    }

    private var askingBl = false

    /** Quanto tempo ci perdevi al giorno prima di Argina: serve a calcolare il tempo davvero recuperato. */
    private fun askBaseline() {
        if (askingBl) return
        askingBl = true
        val opts = intArrayOf(30, 60, 120, 180, 240)
        val names = arrayOf(L.t("circa 30 minuti"), L.t("circa 1 ora"), L.t("circa 2 ore"), L.t("circa 3 ore"), L.t("4 ore o più"))
        val hd = LinearLayout(this)
        hd.orientation = LinearLayout.VERTICAL
        hd.setPadding(dp(24), dp(20), dp(24), dp(8))
        hd.addView(text(L.t("Quanto tempo ci perdevi al giorno?"), 19f, fg, true))
        hd.addView(text(L.t("Feed, Reels, Shorts, TikTok: prima di Argina. Il tempo recuperato si calcola da qui, senza numeri inventati."), 13.5f, dim).also { it.setPadding(0, dp(8), 0, 0) })
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
            .setCustomTitle(hd)
            .setItems(names) { _, i ->
                Stats.setBaseline(this, opts[i])
                lastSig = ""
                refresh()
            }
            .setCancelable(false)
            .setOnDismissListener { askingBl = false }
            .show()
    }

    private fun celebrate() {
        if (celebrating || !Store.b(this, "onboarded") || !Gates.armed(this)) return
        val m = Streak.pendingMilestone(this)
        if (m == 0) return
        celebrating = true
        val rw = Streak.rewardSum(this, m)
        Streak.celebrated(this, m)
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
            .setTitle(Streak.label(m))
            .setMessage(L.t("Ce l'hai fatta. Questo è tempo che torna a te. Continua così.") + "\n\n" + L.f("Premio: +%d punti", rw[0]) + (if (rw[1] > 0) "\n" + L.f("+%d Scudi in regalo", rw[1]) else ""))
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

    private fun today(): Long = java.time.LocalDate.now().toEpochDay()

    private fun refresh() {
        Streak.update(this)
        celebrate()
        val lvNow = Game.level(this)
        if (lvNow > Store.i(this, "g_lvs", 1)) {
            Store.setI(this, "g_lvs", lvNow)
            toast(L.f("Livello %d · %s", lvNow, Game.title(lvNow)))
            levelUp = true
        }
        val sig = listOf(tab, Streak.current(this), Stats.today(this), Game.pts(this), Game.shields(this),
            Store.b(this, "onboarded"), Gates.armed(this), isAdmin(), VpnService.prepare(this) == null, accessOn(),
            Gates.pause.state(this), Gates.unlock.state(this), Entitlements.isPro(this), Entitlements.dayPassActive(this),
            L.lang, Modes.get(this), Morning.enabled(this), Store.l(this, "mi_tip", -1L)
        ).joinToString("|")
        if (sig != lastSig) {
            lastSig = sig
            rebuild()
        }
        val m = mascot
        if (m != null) {
            m.expr = Argi.exprNow(this)
            val day = today()
            if (levelUp) {
                levelUp = false
                m.flash(Expr.JOY, 2600L)
            } else if (Gates.armed(this) && Streak.current(this) == 0 && Store.l(this, "st_dirty", -1L) == day && Store.l(this, "g_lost") != day) {
                Store.setL(this, "g_lost", day)
                m.flash(Expr.SAD, 3500L)
            }
        }
        val n = Streak.current(this)
        tvStreak.text = n.toString()
        tvStreak.setTextColor(if (n > 0) Kit.fire else Kit.dim)
        tvPts.text = Game.pts(this).toString()
        tvShield.text = Game.shields(this).toString()
        Widgets.refreshIfChanged(this)
        for ((tv, g) in lines) tv.text = describe(g)
        for ((r, g) in rings) updateRing(r, g)
    }

    // ---------- interfaccia dinamica ----------

    /** Scheda scura con bordo e bordo inferiore piu' marcato. */
    private fun plainCard(top: Int = 14): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(dp(18), dp(16), dp(18), dp(16) + dp(3))
        c.background = Kit.cardBg(this)
        c.layoutParams = lp(top)
        dyn.addView(c)
        return c
    }

    private fun card(title: String, sub: String, g: Gate?, art: String? = null): LinearLayout {
        val c = plainCard()
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        left.addView(text(title, 17f, fg, true))
        if (sub.isNotEmpty()) {
            val s = text(sub, 13f, dim)
            s.setPadding(0, dp(5), dp(8), dp(6))
            left.addView(s)
        }
        if (g != null) {
            val t = text("", 14.5f, acc, true)
            t.setPadding(0, dp(4), 0, 0)
            left.addView(t)
            lines.add(Pair(t, g))
        }
        top.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (g != null) {
            val r = RingView(this)
            top.addView(r, LinearLayout.LayoutParams(dp(78), dp(78)))
            rings.add(Pair(r, g))
        }
        if (g == null && art != null) {
            ArtPack.get(this, "pose_" + art + "_01")?.let { b ->
                val iv = ImageView(this)
                iv.setImageBitmap(b)
                iv.adjustViewBounds = true
                top.addView(iv, LinearLayout.LayoutParams(dp(62), dp(62)))
            }
        }
        c.addView(top)
        return c
    }

    /** Ingresso: i blocchi salgono uno dopo l'altro. */
    private fun animateIn(first: Boolean) {
        val base = if (first) 250L else 0L
        for (i in 0 until dyn.childCount) {
            val v = dyn.getChildAt(i)
            v.alpha = 0f
            v.translationY = dp(24).toFloat()
            val tx = v.translationX
            v.animate().alpha(1f).translationY(0f).translationX(tx).setStartDelay(base + i * 70L).setDuration(360L)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
        }
        if (first && navBox.visibility == View.VISIBLE) {
            navBox.translationY = dp(90).toFloat()
            navBox.animate().translationY(0f).setStartDelay(500L).setDuration(420L)
                .setInterpolator(android.view.animation.OvershootInterpolator(1.1f)).start()
        }
    }

    private var introShown = false

    private fun rebuild() {
        rebuildInner()
        if (animNext && Store.b(this, "onboarded")) {
            animNext = false
            animateIn(!introShown)
            introShown = true
        }
    }

    private fun headMascot() {
        val head = LinearLayout(this)
        head.orientation = LinearLayout.VERTICAL
        head.gravity = Gravity.CENTER_HORIZONTAL
        val m = ArgiView(this)
        mascot = m
        head.addView(m, LinearLayout.LayoutParams(dp(210), dp(210)))
        val big = text("Argina", 26f, Kit.text, true)
        big.letterSpacing = 0.12f
        big.gravity = Gravity.CENTER
        big.setPadding(0, dp(4), 0, dp(6))
        head.addView(big)
        head.layoutParams = lp(0)
        dyn.addView(head)
    }

    private fun rebuildInner() {
        dyn.removeAllViews()
        lines.clear()
        rings.clear()
        ageOk = null
        mascot = null
        tvMsg = null
        if (!Store.b(this, "onboarded")) {
            topBar.visibility = View.GONE
            navBox.visibility = View.GONE
            headMascot()
            buildOnboarding()
            return
        }
        if (!Gates.armed(this)) {
            topBar.visibility = View.GONE
            navBox.visibility = View.GONE
            headMascot()
            buildSetup()
            buildSettings()
            return
        }
        topBar.visibility = View.VISIBLE
        navBox.visibility = View.VISIBLE
        buildTabs()
        when (tab) {
            0 -> buildHome()
            1 -> buildCammino()
            2 -> buildMissions()
            3 -> buildBlocksTab()
            4 -> buildMe()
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
        cb.buttonTintList = android.content.res.ColorStateList.valueOf(Kit.blue)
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
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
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
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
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
                L.t("Argina diventa amministratore del dispositivo, così non si disinstalla con un tocco. Puoi sempre rimuoverlo: chiedi lo sblocco dentro Argina e aspetti 1 ora. Argina non può cancellare i tuoi dati né controllare il telefono.")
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

    private fun refreshNow() {
        lastSig = ""
        refresh()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    // ---------- home: serie e percorso ----------

    /** Scheda "Io": percorso, settimana, quaderno, collezione. Tiene la Home corta. */
    private fun buildMe() {
        val n = Streak.current(this)
        val fire = n >= 5
        val hd = card(L.t("Il tuo percorso"), L.f("Titolo: %s", Keepsakes.title(this)) + "  ·  " + L.f("Serie di %d giorni", n), null, "crown")
        hd.addView(btn(L.t("Condividi i tuoi progressi")) { ShareCard.choose(this) })
        val wk = card(L.t("La tua settimana"), L.f("%d giorni puliti su 7", Rituals.weekClean(this)), null, "trophy")
        wk.addView(btn(L.t("Guarda"), primary = true) { startActivity(Intent(this, WeekActivity::class.java)) })
        val wr = plainCard(6)
        wr.addView(weekRow(n, fire))
        val nb = card(L.t("Il tuo quaderno"), if (Diary.has(this, java.time.LocalDate.now().toEpochDay())) L.t("Oggi hai già scritto. Bravo.") else L.t("Cosa farai oggi invece di scrollare? Scrivilo: vale 15 punti."), null)
        nb.addView(btn(L.t("Apri il quaderno"), primary = true) { startActivity(Intent(this, NotebookActivity::class.java)) })
        val th = plainCard(10)
        th.addView(text(Thoughts.today(this), 15f, fg, true))
        if (!Thoughts.read(this)) {
            th.addView(btn(L.t("Letto · +5 punti"), primary = true) {
                if (Thoughts.claim(this)) {
                    toast(L.t("+5 punti"))
                    refreshNow()
                }
            }.also { it.layoutParams = lp(10) })
        } else {
            th.addView(text(L.t("Letto. Torna domani per il prossimo."), 12.5f, Kit.mint, true).also { it.setPadding(0, dp(8), 0, 0) })
        }

        val wc = plainCard(6)
        wc.addView(weekRow(n, fire))

        if (Store.b(this, "bl_set") && Stats.baseline(this) >= 30 && true) {
            val bm = Stats.baseline(this)
            val bc = card(L.t("Il tuo punto di partenza"), L.f("Prima di Argina i feed ti prendevano circa %s al giorno. In un anno sono %d giorni interi.", Stats.hours(bm), Math.max(1, bm * 365 / 1440)), null, "hourglass")
        }
        val bt = card(L.t("Come cambierà il tuo cervello"), L.t("1 settimana, 1 mese, 3 mesi: guarda l'evoluzione."), null, "brain")
        bt.addView(btn(L.t("Guarda l'animazione")) { startActivity(Intent(this, IntroActivity::class.java).putExtra("only", true)) })
        buildCollection()
    }

    private fun buildHome() {
        val n = Streak.current(this)
        val fire = n >= 5
        val face = if (fire) Color.parseColor("#7A2E08") else Color.parseColor("#12365C")
        val lip = if (fire) Color.parseColor("#4F1C04") else Color.parseColor("#0B2440")

        val bh = BrainHero(this, n)
        bh.layoutParams = lp(0)
        bh.setOnClickListener { startActivity(Intent(this, BrainActivity::class.java)) }
        dyn.addView(bh)

        val sh = SavedHero(this)
        sh.layoutParams = lp(12)
        dyn.addView(sh)
        Rituals.worth(this)?.let { w ->
            val wt = text(w, 13.5f, dim, false)
            wt.gravity = Gravity.CENTER
            wt.layoutParams = lp(8)
            dyn.addView(wt)
        }

        val whyQ = Store.s(this, "why", "").trim()
        if (whyQ.isNotEmpty()) {
            val wq = text("«" + (if (whyQ.length > 90) whyQ.take(87) + "…" else whyQ) + "»", 13.5f, acc, true)
            wq.gravity = Gravity.CENTER
            wq.layoutParams = lp(6)
            dyn.addView(wq)
        }
        Keepsakes.fresh(this)?.let { toast(L.f("Nuovo ricordo sbloccato: %s", it)) }
        if (!Usage.granted(this)) {
            val uc = card(L.t("Misura il tempo vero"), L.t("Con l'accesso ai dati di utilizzo Argina legge dal telefono quanto usavi feed e video prima e quanto li usi adesso. Il tempo risparmiato e il cervello diventano precisi. Resta tutto sul telefono."), null)
            uc.addView(btn(L.t("Attiva"), primary = true) {
                AlertDialog.Builder(this)
                    .setTitle(L.t("Accesso ai dati di utilizzo"))
                    .setMessage(L.t("Nella lista scegli Argina e attiva \"Consenti accesso\".\n\nSe Android dice \"Impostazione limitata\" o \"Impostazioni protette\": è normale per le app installate fuori dal Play Store. Apri \"Info app\" di Argina, tocca i tre puntini in alto a destra, scegli \"Consenti impostazioni limitate\" e poi riprova."))
                    .setPositiveButton(L.t("Apri accesso ai dati")) { _, _ ->
                        try {
                            Store.setL(this, "usage_win", System.currentTimeMillis() + 240000L)
                            startActivity(Usage.settingsIntent())
                        } catch (e: Exception) {
                            toast(L.t("Non riesco ad aprire le impostazioni."))
                        }
                    }
                    .setNeutralButton(L.t("Info app")) { _, _ ->
                        try {
                            Store.setL(this, "usage_win", System.currentTimeMillis() + 240000L)
                            startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + packageName)))
                        } catch (e: Exception) {
                            toast(L.t("Non riesco ad aprire le impostazioni."))
                        }
                    }
                    .setNegativeButton(L.t("Annulla"), null)
                    .show()
            })
        } else {
            Usage.measureBaseline(this)
        }

        val lostN = Streak.lostRecoverable(this)
        if (lostN == 0 && Gates.armed(this) && Store.l(this, "st_dirty", -1L) == java.time.LocalDate.now().toEpochDay()) {
            card(L.t("Oggi è andata così"), L.f("Succede a tutti. I giorni di prima restano tuoi (record: %d) e da domani si riparte.", Streak.best(this)), null)
        }
        if (lostN > 0) {
            val rc = card(L.f("Hai perso %d giorni di serie", lostN), L.f("Un giorno storto non cancella quello che hai fatto: il tuo record di %d giorni resta tuo. Puoi rimettere la serie al suo posto, ma solo per oggi e domani.", Streak.best(this)), null)
            val why0 = Store.s(this, "why", "").trim()
            if (why0.isNotEmpty()) rc.addView(text("«" + why0 + "»", 15f, acc, false).also { it.setPadding(0, dp(2), 0, dp(10)) })
            ArtPack.get(this, "pose_plead_01")?.let { bmp ->
                val iv = ImageView(this)
                iv.setImageBitmap(bmp)
                iv.adjustViewBounds = true
                rc.addView(iv, LinearLayout.LayoutParams(dp(150), dp(150)).also { it.gravity = Gravity.CENTER_HORIZONTAL })
            }
            rc.addView(btn(if (Edition.MONETIZATION) L.t("Recupera la serie guardando un annuncio") else L.t("Recupera la serie"), primary = true) {
                if (Edition.MONETIZATION) {
                    Monetization.watchAdForDayPass(this) { ok ->
                        if (ok) {
                            Streak.recover(this)
                            toast(L.t("Serie recuperata."))
                        }
                        lastSig = ""
                        refresh()
                    }
                } else {
                    Streak.recover(this)
                    toast(L.t("Serie recuperata."))
                    lastSig = ""
                    refresh()
                }
            })
        }

        if (Edition.MONETIZATION && lostN == 0 && Gates.armed(this) && (!Entitlements.isPro(this) || BuildConfig.UNLIMITED) &&
            Stats.daysSinceInstall(this) >= 3 && Streak.current(this) >= 3 &&
            Store.l(this, "st_dirty", -1L) != today() && today() - Store.l(this, "promo_last", -100L) >= 5L
        ) {
            val pc = card(L.t("Argina Pro"), L.t("Niente pubblicità, punti doppi e uno scudo ogni settimana. Sostieni Argina e vai ancora più lontano."), null, "gift")
            pc.addView(btn(L.t("Scopri Pro"), primary = true) { Monetization.buyPro(this) { } })
            pc.addView(btn(L.t("Più tardi")) {
                Store.setL(this, "promo_last", today())
                lastSig = ""
                refresh()
            })
        }
        if (Gates.armed(this)) {
            val gi = Rituals.goalIdx(this)
            if (gi == 5 && Diary.has(this, java.time.LocalDate.now().toEpochDay())) Rituals.complete(this)
            val gdone = Rituals.goalDone(this)
            val gc = card(if (gdone) L.t("Obiettivo di oggi: fatto") else L.t("Obiettivo del giorno"), Rituals.goalText(gi), null, if (gdone) "thumb" else "calendar")
            if (!gdone) {
                if (gi == 5) {
                    gc.addView(btn(L.t("Apri il quaderno"), primary = true) { startActivity(Intent(this, NotebookActivity::class.java)) })
                } else {
                    gc.addView(btn(L.t("Fatto"), primary = true) {
                        Rituals.complete(this)
                        toast(L.t("+10 punti"))
                        lastSig = ""
                        refresh()
                    })
                }
            }
        }
        if (Rituals.isWeekDay() && Gates.armed(this)) {
            val wc = card(L.t("La tua settimana è pronta"), L.t("Guarda quanti giorni puliti hai fatto e quanto tempo hai riconquistato."), null, "trophy")
            wc.addView(btn(L.t("Guarda"), primary = true) { startActivity(Intent(this, WeekActivity::class.java)) })
        }

        val ban = LinearLayout(this)
        ban.orientation = LinearLayout.HORIZONTAL
        ban.gravity = Gravity.CENTER_VERTICAL
        ban.background = android.graphics.drawable.LayerDrawable(arrayOf(Kit.chunk(this, face, lip, 20, 5, 0, 0, false), FlameBg(fire, n, dp(20).toFloat())))
        ban.setPadding(dp(20), dp(22), dp(14), dp(22) + dp(5))
        val bl = LinearLayout(this)
        bl.orientation = LinearLayout.VERTICAL
        bl.addView(text(L.t("La tua serie"), 12.5f, Color.parseColor("#CCFFFFFF"), true))
        val bt = text(Streak.label(n), 20f, Color.WHITE, true)
        bt.setPadding(0, dp(4), 0, 0)
        bl.addView(bt)
        ban.addView(bl, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val fb = android.widget.FrameLayout(this)
        fb.background = Kit.chunk(this, Color.parseColor("#33FFFFFF"), Color.parseColor("#22000000"), 14, 3, 0, 0, false)
        fb.addView(IconView(this, Ic.FLAME, Color.WHITE, face), android.widget.FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        ban.addView(fb, LinearLayout.LayoutParams(dp(48), dp(48)))
        ban.setOnClickListener { openStreak() }
        ban.layoutParams = lp(12)
        dyn.addView(ban)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.layoutParams = lp(10)
        val am = ArgiView(this)
        mascot = am
        row.addView(am, LinearLayout.LayoutParams(dp(150), dp(170)))
        val bub = text(Messages.bubble(this), 14.5f, fg, false)
        bub.setLineSpacing(0f, 1.25f)
        bub.setPadding(dp(16), dp(14), dp(16), dp(14) + dp(3))
        bub.background = Kit.cardBg(this)
        bub.setOnClickListener {
            Messages.bump(this)
            Store.setL(this, "mi_tip", today())
            refreshMessage()
        }
        tvMsg = bub
        row.addView(bub, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        dyn.addView(row)

        val nxS = Streak.steps.firstOrNull { n < it }
        if (nxS != null) {
            val nc = card(L.t("Prossimo traguardo"), L.f("Mancano %d giorni · bonus %d punti", nxS - n, Game.bonusFor(nxS)), null)
            val bar = BarView(this)
            bar.frac = n.toFloat() / nxS
            bar.color = Kit.mint
            nc.addView(bar, lp(10).also { it.height = dp(14) })
            nc.addView(btn(L.t("Apri il cammino"), primary = true) {
                animNext = true
                tab = 1
                lastSig = ""
                refresh()
                scroll.scrollTo(0, 0)
            })
        }

        buildLevel()
        val tot = Stats.total(this)
        val sc = card(L.t("I tuoi risultati"), "", null)
        sc.addView(text(L.f("Oggi: circa %s recuperati", Stats.hours(Stats.minutesToday(this))), 15f, fg, true))
        sc.addView(text(L.f("Argina ti ha fermato %d volte oggi", Stats.today(this)), 13.5f, dim).also { it.setPadding(0, dp(4), 0, 0) })
        var days = 1L
        try {
            days = (System.currentTimeMillis() - packageManager.getPackageInfo(packageName, 0).firstInstallTime) / 86_400_000L + 1L
        } catch (e: Exception) {
        }
        sc.addView(text(L.f("Da quando hai Argina (%d giorni): circa %s", days.toInt(), Stats.hours(Stats.minutesTotal(this))), 15f, Kit.mint, true).also { it.setPadding(0, dp(8), 0, 0) })
        sc.addView(btn(L.t("Condividi i miei risultati")) { ShareCard.choose(this) }.also { it.layoutParams = lp(12) })
        buildPlan()
        val st = text("●  " + L.t("Protezione attiva"), 13.5f, Kit.mint, true)
        st.gravity = Gravity.CENTER
        st.layoutParams = lp(22)
        dyn.addView(st)
    }

    private fun buildPath(n: Int) {
        val steps = Streak.steps
        val next = steps.indexOfFirst { n < it }
        for (i in steps.indices) {
            val s = steps[i]
            val last = i == steps.size - 1
            val state = if (n >= s) 0 else if (i == next) 1 else 2
            val wrap = LinearLayout(this)
            wrap.orientation = LinearLayout.VERTICAL
            wrap.gravity = Gravity.CENTER_HORIZONTAL
            wrap.layoutParams = lp(if (i == 0) 14 else 20)
            wrap.translationX = if (last) 0f else (Math.sin(i * Math.PI / 2.0) * dp(58)).toFloat()
            if (state == 1) {
                val pill = text(String.format("%d / %d", n, s), 12.5f, Kit.blue, true)
                pill.setPadding(dp(14), dp(6), dp(14), dp(6) + dp(2))
                pill.background = Kit.chunk(this, Kit.surface, Kit.border, 12, 2, Kit.border, 2, false)
                wrap.addView(pill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                wrap.addView(Kit.gap(this, 6))
            }
            val node = ArtView(this, msRes(s), state == 2)
            if (state == 1 || last) Kit.pulse(node)
            node.setOnClickListener {
                if (state == 0) toast(L.f("Traguardo raggiunto: %s", Streak.label(s)))
                else toast(L.f("Mancano %d giorni · bonus %d punti", s - n, Game.bonusFor(s)))
            }
            val sz = if (last) 140 else 92
            wrap.addView(node, LinearLayout.LayoutParams(dp(sz), dp(sz)))
            val lb = text(Streak.label(s), 12f, if (state == 2) Kit.grey else dim, true)
            lb.gravity = Gravity.CENTER
            lb.setPadding(0, dp(8), 0, 0)
            wrap.addView(lb)
            val bn = text(L.f("+%d punti", Game.bonusFor(s)), 12f, if (state == 2) Kit.grey else Kit.goldLip, true)
            bn.gravity = Gravity.CENTER
            wrap.addView(bn)
            dyn.addView(wrap)
            if (last) {
                val fin = text(L.f("Premio finale: +%d punti e %d Scudi. Solo chi non molla arriva qui.", Game.bonusFor(s), Game.shieldsFor(s)), 14f, Color.parseColor("#5A3F00"), true)
                fin.gravity = Gravity.CENTER
                fin.setPadding(dp(18), dp(14), dp(18), dp(14) + dp(4))
                fin.background = Kit.chunk(this, Kit.gold, Kit.goldLip, 18, 4, 0, 0, false)
                fin.layoutParams = lp(16)
                dyn.addView(fin)
            }
        }
    }

    private fun buildCammino() {
        val n = Streak.current(this)
        val hd = LinearLayout(this)
        hd.orientation = LinearLayout.VERTICAL
        hd.background = Kit.chunk(this, Color.parseColor("#2E8B57"), Color.parseColor("#1D5E3A"), 22, 5, 0, 0, false)
        hd.setPadding(dp(20), dp(16), dp(20), dp(16) + dp(5))
        hd.addView(text(L.t("Il tuo cammino"), 22f, Color.WHITE, true))
        val last = Streak.steps[Streak.steps.size - 1]
        hd.addView(text(L.f("Premio finale: +%d punti e %d Scudi. Solo chi non molla arriva qui.", Game.bonusFor(last), Game.shieldsFor(last)), 13f, Color.parseColor("#FFE9A0"), true).also { it.setPadding(0, dp(10), 0, 0) })
        hd.layoutParams = lp(0)
        dyn.addView(hd)

        val frame = FrameLayout(this)
        val gd = GradientDrawable()
        gd.setColor(Color.parseColor("#86CF63"))
        frame.background = gd
        val mv = MapView(this, n) { i ->
            val s = Streak.steps[i - 1]
            if (n >= s) toast(L.f("Traguardo raggiunto: %s", Streak.label(s)))
            else toast(L.f("Mancano %d giorni · bonus %d punti", s - n, Game.bonusFor(s)))
        }
        frame.addView(mv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val fl = lp(14)
        fl.leftMargin = -dp(16)
        fl.rightMargin = -dp(16)
        frame.layoutParams = fl
        dyn.clipToPadding = false
        dyn.addView(frame)
        scroll.post {
            val y = frame.top + mv.markerY() - scroll.height / 2
            scroll.scrollTo(0, Math.max(0, y))
        }
    }

    private fun msRes(s: Int): Int = when (s) {
        3 -> R.drawable.ms_003
        7 -> R.drawable.ms_007
        14 -> R.drawable.ms_014
        30 -> R.drawable.ms_030
        60 -> R.drawable.ms_060
        100, 150 -> R.drawable.ms_100
        200, 250, 300 -> R.drawable.ms_100
        else -> R.drawable.ms_365
    }

    private fun lvRes(t: Int): Int = when (t) {
        1 -> R.drawable.lv_01
        2 -> R.drawable.lv_02
        3 -> R.drawable.lv_03
        4 -> R.drawable.lv_04
        5 -> R.drawable.lv_05
        else -> R.drawable.lv_06
    }

    private fun weekRow(n: Int, fire: Boolean): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        for (i in 6 downTo 0) {
            val day = java.time.LocalDate.now().minusDays(i.toLong())
            val letter = day.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale(L.lang))
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.gravity = Gravity.CENTER
            val l = text(letter.uppercase(), 11.5f, dim, true)
            l.gravity = Gravity.CENTER
            col.addView(l)
            val on = i < n
            val dot = FrameLayout(this)
            val g = GradientDrawable()
            g.shape = GradientDrawable.OVAL
            if (on) g.setColor(if (fire) Kit.fire else Kit.blue) else g.setColor(Kit.track)
            dot.background = g
            if (on) dot.addView(IconView(this, Ic.CHECK, Color.WHITE), FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
            val dlp = LinearLayout.LayoutParams(dp(34), dp(34))
            dlp.topMargin = dp(6)
            col.addView(dot, dlp)
            row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        return row
    }

    private fun buildLevel() {
        val lv = Game.level(this)
        val c = plainCard()
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.addView(ArtView(this, lvRes(Game.tier(lv))), LinearLayout.LayoutParams(dp(64), dp(64)))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(14), 0, 0, 0)
        col.addView(text(L.f("Livello %d · %s", lv, Game.title(lv)), 17f, fg, true))
        col.addView(text(L.f("%d punti", Game.pts(this)), 13f, dim).also { it.setPadding(0, dp(4), 0, 0) })
        top.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        c.addView(top)
        val bar = BarView(this)
        bar.frac = Game.progress(this)
        bar.color = Kit.gold
        c.addView(bar, lp(14).also { it.height = dp(14) })
        c.addView(text(L.f("Mancano %d punti al livello successivo", Game.toNext(this)), 13f, dim).also { it.setPadding(0, dp(8), 0, 0) })
    }

    private fun buildPlan() {
        if (!Edition.MONETIZATION) return
        val pro = Entitlements.isPro(this) && !BuildConfig.UNLIMITED
        val pass = Entitlements.dayPassActive(this)
        val sub = when {
            BuildConfig.UNLIMITED -> L.t("Versione di prova: tutto sbloccato")
            pro -> L.t("Pro attivo")
            pass -> L.f("Attivo ancora %s", LauncherData.lockText(Entitlements.dayPassUntil(this) - System.currentTimeMillis()))
            else -> L.t("Spento")
        }
        val c = card(L.t("Blocco di feed, Reels e Shorts"), sub, null)
        if (!pro) {
            val strip = text("PRO", 12f, Color.parseColor("#4A3500"), true)
            strip.letterSpacing = 0.15f
            strip.setPadding(dp(12), dp(5), dp(12), dp(5))
            val sb = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Kit.gold, Kit.fire))
            sb.cornerRadius = dp(10).toFloat()
            strip.background = sb
            c.addView(strip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(4) })
            for (t in arrayOf(L.t("Niente pubblicità"), L.t("Punti doppi"), L.t("Uno scudo ogni settimana"))) {
                val r = LinearLayout(this)
                r.orientation = LinearLayout.HORIZONTAL
                r.gravity = Gravity.CENTER_VERTICAL
                r.addView(IconView(this, Ic.CHECK, Kit.mint), LinearLayout.LayoutParams(dp(18), dp(18)))
                r.addView(text(t, 14f, fg, true).also { it.setPadding(dp(10), 0, 0, 0) })
                c.addView(r, lp(10))
            }
            c.addView(Kit.button(this, L.t("Passa a Pro"), Kit.Style.PRIMARY) {
                Monetization.buyPro(this) { }
            }.also { it.layoutParams = lp(16) })
            c.addView(Kit.button(this, L.t("Guarda 2 annunci (circa 1 minuto) · attivo 24 h"), Kit.Style.OUTLINE) {
                Monetization.watchAdsForPass(this, Game.ADS_PER_PASS) { ok ->
                    if (ok) {
                        Entitlements.grantDayPass(this)
                        lastSig = ""
                        refresh()
                    }
                }
            }.also { it.layoutParams = lp(10) })
            c.addView(Kit.button(this, L.t("Pass 24 h senza pubblicità") + " · " + L.f("%d punti", Game.PASS_COST), Kit.Style.OUTLINE) {
                if (Game.spend(this, Game.PASS_COST)) {
                    Entitlements.grantDayPass(this)
                    toast(L.t("Acquistato!"))
                    refreshNow()
                } else {
                    toast(L.t("Non hai abbastanza punti."))
                }
            }.also { it.layoutParams = lp(10) })
        }
        c.addView(text(L.t("Gestisci abbonamento"), 13.5f, Kit.blue, true).also {
            it.setPadding(0, dp(14), 0, dp(2))
            it.setOnClickListener {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions")))
                } catch (e: Exception) {
                }
            }
        })
    }

    // ---------- missioni ----------

    private class Mis(val id: String, val title: String, val desc: String, val have: Int, val need: Int, val reward: Int)

    private fun monthClean(): Int {
        val t = today()
        var k = 0
        for (d in Streak.days(this)) if (d >= t - 29 && d <= t) k++
        return k
    }

    private fun weekClean(): Int {
        val t = today()
        var k = 0
        for (d in Streak.days(this)) if (d >= t - 6 && d <= t) k++
        return k
    }

    private fun missions(): List<Mis> {
        val hr = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val clean = Store.l(this, "st_dirty", -1L) != today()
        return listOf(
            Mis("a", L.t("Ferma 2 sessioni di feed"), L.t("Ogni volta che Argina ti ferma da un feed conta come una sessione."), Math.min(Stats.today(this), 2), 2, 15),
            Mis("d", L.t("Ferma 5 sessioni di feed"), L.t("Più feed fermi, più tempo torna a te."), Math.min(Stats.today(this), 5), 5, 30),
            Mis("b", L.t("Nessun Recupero fino alle 18"), L.t("Resisti fino a sera senza usare un Recupero o lo sblocco."), if (clean && hr >= 18) 1 else 0, 1, 20),
            Mis("c", L.t("Tocca il fumetto di Argi"), L.t("Nella schermata Oggi, tocca il fumetto accanto ad Argi."), if (Store.l(this, "mi_tip", -1L) == today()) 1 else 0, 1, 5)
        )
    }

    private fun stamp(id: String): Long = if (id == "w") today() / 7 else if (id == "m") today() / 30 else today()

    private fun claimed(id: String) = Store.l(this, "ms_$id", -1L) == stamp(id)

    private fun misRow(parent: LinearLayout, title: String, have: Int, need: Int, reward: Int, claimId: String?, first: Boolean, locked: Boolean, desc: String = "") {
        if (!first) {
            val d = View(this)
            d.setBackgroundColor(Kit.border)
            parent.addView(d, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
        }
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(14), 0, dp(14))
        val mid = LinearLayout(this)
        mid.orientation = LinearLayout.VERTICAL
        mid.addView(text(title, 15f, if (locked) dim else fg, true))
        if (desc.isNotEmpty()) mid.addView(text(desc, 12.5f, dim).also { it.setPadding(0, dp(3), 0, 0) })
        if (reward > 0) mid.addView(text(L.f("Premio: %d punti", reward), 12.5f, Kit.goldLip, true).also { it.setPadding(0, dp(3), 0, 0) })
        val pr = LinearLayout(this)
        pr.orientation = LinearLayout.HORIZONTAL
        pr.gravity = Gravity.CENTER_VERTICAL
        val bar = BarView(this)
        bar.frac = if (need > 0) have.toFloat() / need else 0f
        bar.color = if (locked) Kit.grey else Kit.mint
        pr.addView(bar, LinearLayout.LayoutParams(0, dp(12), 1f))
        pr.addView(text(String.format("%d/%d", Math.min(have, need), need), 12f, dim, true).also { it.setPadding(dp(10), 0, 0, 0) })
        mid.addView(pr, lp(10))
        row.addView(mid, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val done = have >= need
        if (claimId != null && done && claimed(claimId)) {
            val ck = FrameLayout(this)
            val g = GradientDrawable()
            g.shape = GradientDrawable.OVAL
            g.setColor(Kit.mint)
            ck.background = g
            ck.addView(IconView(this, Ic.CHECK, Color.parseColor("#06382A")), FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
            row.addView(ck, LinearLayout.LayoutParams(dp(34), dp(34)).also { it.leftMargin = dp(14) })
        } else if (claimId != null && done) {
            val b = Kit.button(this, L.t("Riscuoti") + " +" + reward, Kit.Style.GOLD) {
                Store.setL(this, "ms_$claimId", stamp(claimId))
                Game.earn(this, reward)
                toast(L.f("Missione completata! +%d punti", reward))
                refreshNow()
                mascot?.flash(Expr.JOY, 1800L)
            }
            b.textSize = 12f
            b.setPadding(dp(12), dp(9), dp(12), dp(9) + dp(4))
            row.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(12) })
        } else {
            row.addView(IconView(this, Ic.CHEST, Kit.grey, Kit.greyLip).also { it.dimmed = !done }, LinearLayout.LayoutParams(dp(40), dp(40)).also { it.leftMargin = dp(14) })
        }
        parent.addView(row)
    }

    /** Baule del giorno: un premio a sorpresa ogni giorno, e piu' giorni di fila apri, piu' ricco e'. */
    private fun buildChest() {
        val t = today()
        val opened = Store.l(this, "ch_day", -1L) == t
        val streak = if (opened || Store.l(this, "ch_day", -1L) == t - 1) Store.i(this, "ch_n") else 0
        val c = plainCard(14)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        val art = ArtView(this, R.drawable.ai_chest, opened)
        if (!opened) Kit.pulse(art)
        row.addView(art, LinearLayout.LayoutParams(dp(84), dp(84)))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(14), 0, 0, 0)
        col.addView(text(L.t("Baule del giorno"), 17f, fg, true))
        val sub = if (opened) L.t("Aperto! Torna domani per un altro premio.") else L.t("Un premio a sorpresa ti aspetta. Aprilo!")
        col.addView(text(sub, 13f, dim).also { it.setPadding(0, dp(4), 0, 0) })
        col.addView(text(L.f("Giorni di fila: %d · più ne fai, più è ricco", streak), 12.5f, Kit.goldLip, true).also { it.setPadding(0, dp(4), 0, 0) })
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        c.addView(row)
        if (!opened) {
            val b = Kit.button(this, L.t("Apri il baule"), Kit.Style.GOLD) {
                val n = if (Store.l(this, "ch_day", -1L) == t - 1) Store.i(this, "ch_n") + 1 else 1
                Store.setL(this, "ch_day", t)
                Store.setI(this, "ch_n", n)
                val r = java.util.Random(t * 31L + Game.xp(this))
                val pts = 10 + r.nextInt(41) + Math.min(n, 10) * 2
                Game.earn(this, pts)
                val sh = r.nextInt(8) == 0
                if (sh) Game.addShields(this, 1)
                ChestFx.show(this, if (sh) R.drawable.ai_shield else R.drawable.ai_coin, L.f("+%d punti", pts), if (sh) L.t("E uno Scudo in regalo!") else L.t("Baule del giorno")) {
                    mascot?.flash(Expr.JOY, 1800L)
                    refreshNow()
                }
            }
            b.layoutParams = lp(14)
            c.addView(b)
        }
    }

    private fun shopRow(parent: LinearLayout, res: Int, title: String, desc: String, cost: Int, enabled: Boolean, note: String, label: String, info: () -> Unit, onBuy: () -> Unit) {
        val d = View(this)
        d.setBackgroundColor(Kit.border)
        parent.addView(d, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(0, dp(12), 0, dp(12))
        r.addView(ArtView(this, res, !enabled), LinearLayout.LayoutParams(dp(54), dp(54)))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(12), 0, dp(8), 0)
        col.addView(text(title, 15f, fg, true))
        col.addView(text(desc, 12.5f, dim).also { it.setPadding(0, dp(3), 0, 0) })
        if (note.isNotEmpty()) col.addView(text(note, 12f, Kit.goldLip, true).also { it.setPadding(0, dp(3), 0, 0) })
        col.setOnClickListener { info() }
        r.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val b = Kit.button(this, if (label.isNotEmpty()) label else L.f("Prendi · %d", cost), if (enabled) Kit.Style.GOLD else Kit.Style.OUTLINE) { onBuy() }
        b.textSize = 12f
        b.setPadding(dp(12), dp(9), dp(12), dp(9) + dp(4))
        r.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        parent.addView(r)
    }

    private fun buildPointsInfo() {
        val c = card(L.t("Negozio"), L.f("Hai %d punti", Game.pts(this)), null)
        val pts = Game.pts(this)
        shopRow(c, R.drawable.ai_shield, L.t("Scudo"), L.t("Salva la tua serie."), Game.SHIELD_COST,
            pts >= Game.SHIELD_COST, L.f("Ne hai: %d", Game.shields(this)), "", { explainShield() }) {
            if (Game.buyShield(this)) {
                toast(L.t("Scudo aggiunto!"))
                refreshNow()
            } else toast(L.t("Non hai abbastanza punti"))
        }
        val boostOn = Game.boostLeftMs(this) > 0L
        shopRow(c, R.drawable.ai_party, L.t("Punti doppi · 24 ore"), L.t("Ogni punto vale il doppio."), Game.BOOST_COST,
            pts >= Game.BOOST_COST && !boostOn, if (boostOn) L.t("Attivo adesso") else "", "", { explain(L.t("Punti doppi"), L.t("Per 24 ore ogni punto che guadagni vale il doppio: missioni, baule, giorni puliti.")) }) {
            if (Game.buyBoost(this)) {
                toast(L.t("Punti doppi attivi per 24 ore"))
                refreshNow()
            } else toast(if (boostOn) L.t("Già attivo") else L.t("Non hai abbastanza punti"))
        }
        shopRow(c, R.drawable.ai_chest, L.t("Baule d'oro"), L.t("Da 60 a 250 punti a sorpresa."), Game.CHEST_COST,
            pts >= Game.CHEST_COST, "", "", { explain(L.t("Baule d'oro"), L.t("Un baule a sorpresa: dentro ci sono da 60 a 250 punti.")) }) {
            if (pts < Game.CHEST_COST) toast(L.t("Non hai abbastanza punti"))
            else {
                val k = Game.buyChest(this)
                if (k > 0) ChestFx.show(this, R.drawable.ai_coin, L.f("+%d punti", k), L.t("Baule d'oro")) { refreshNow() }
            }
        }
        val tn = arrayOf(L.t("Base"), L.t("Tramonto"), L.t("Notte"), L.t("Foresta"))
        for (t in 1..3) {
            val own = Game.themeOwned(this, t)
            val sel = Game.themeSel(this) == t
            shopRow(c, R.drawable.ai_crown, L.f("Widget %s", tn[t]), L.t("Nuovi colori per il widget."), Game.THEME_COST,
                own || pts >= Game.THEME_COST, if (sel) L.t("In uso") else "", if (own) (if (sel) L.t("In uso") else L.t("Usa")) else "", { }) {
                if (Game.buyTheme(this, t)) {
                    Widgets.updateAll(this)
                    toast(L.t("Tema widget attivo"))
                    refreshNow()
                } else toast(L.t("Non hai abbastanza punti"))
            }
        }
    }

    private fun buildMissions() {
        val hd = LinearLayout(this)
        hd.orientation = LinearLayout.HORIZONTAL
        hd.gravity = Gravity.CENTER_VERTICAL
        hd.background = Kit.chunk(this, Kit.blue, Kit.blueLip, 22, 5, 0, 0, false)
        hd.setPadding(dp(20), dp(14), dp(8), dp(5))
        val tl = LinearLayout(this)
        tl.orientation = LinearLayout.VERTICAL
        tl.addView(text(L.t("Missioni"), 24f, Color.WHITE, true))
        hd.addView(tl, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val hi = ArgiView(this)
        mascot = hi
        hd.addView(hi, LinearLayout.LayoutParams(dp(120), dp(120)))
        hd.layoutParams = lp(0)
        dyn.addView(hd)

        buildChest()

        val c = card(L.t("Missioni di oggi"), "", null)
        val list = missions()
        for (i in list.indices) {
            val x = list[i]
            misRow(c, x.title, x.have, x.need, x.reward, x.id, i == 0, false, "")
        }

        val wk = card(L.t("Sfide"), "", null)
        misRow(wk, L.t("5 giorni puliti su 7"), Math.min(weekClean(), 5), 5, 150, "w", true, false, "")
        misRow(wk, L.t("20 giorni puliti su 30"), Math.min(monthClean(), 20), 20, 600, "m", false, false, "")

        val n = Streak.current(this)
        val up = card(L.t("Prossimi premi della serie"), "", null)
        var shown = 0
        for (s in Streak.steps) {
            if (n >= s || shown >= 3) continue
            misRow(up, L.f("Serie di %d giorni", s), n, s, Game.bonusFor(s), null, shown == 0, true)
            shown++
        }

        buildPointsInfo()
    }

    private fun buildCollection() {
        val items = Keepsakes.items(this)
        val got = items.count { it.done }
        val cc = card(L.t("La tua collezione"), L.f("Titolo: %s", Keepsakes.title(this)) + "  ·  " + L.f("%d di %d", got, items.size), null, "medal")
        var row: LinearLayout? = null
        for (i in items.indices) {
            if (i % 4 == 0) {
                row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                cc.addView(row, lp(10))
            }
            val it = items[i]
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL
            cell.gravity = Gravity.CENTER_HORIZONTAL
            val iv = ImageView(this)
            ArtPack.get(this, "pose_" + it.pose + "_01")?.let { b -> iv.setImageBitmap(b) }
            if (!it.done) {
                val cm = android.graphics.ColorMatrix(floatArrayOf(0f, 0f, 0f, 0f, 70f, 0f, 0f, 0f, 0f, 78f, 0f, 0f, 0f, 0f, 100f, 0f, 0f, 0f, 0.55f, 0f))
                iv.colorFilter = android.graphics.ColorMatrixColorFilter(cm)
            }
            cell.addView(iv, LinearLayout.LayoutParams(dp(64), dp(64)))
            cell.addView(text(if (it.done) it.title else "?", 11f, if (it.done) fg else dim, true).also { t -> t.gravity = Gravity.CENTER })
            cell.setOnClickListener { _ -> toast(if (it.done) it.title else it.how) }
            row!!.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        val rest = items.size % 4
        if (rest != 0) for (k in rest until 4) row!!.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
    }

    private fun editSchedule(idx: Int) {
        val cur = Schedule.list(this)
        val x = if (idx >= 0) cur[idx] else Sch(true, 360, 720, 127)
        var st = x.s
        var en = x.e
        var on = x.on
        var mask = x.mask
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), dp(4))
        val sw = CheckBox(this)
        sw.text = L.t("Fascia attiva")
        sw.isChecked = on
        sw.setOnCheckedChangeListener { _, v -> on = v }
        box.addView(sw)
        val b1 = Button(this)
        val b2 = Button(this)
        b1.text = L.t("Inizio") + "  " + Schedule.fmt(st)
        b2.text = L.t("Fine") + "  " + Schedule.fmt(en)
        b1.setOnClickListener {
            TimePickerDialog(this, { _, h, m -> st = h * 60 + m; b1.text = L.t("Inizio") + "  " + Schedule.fmt(st) }, st / 60, st % 60, true).show()
        }
        b2.setOnClickListener {
            TimePickerDialog(this, { _, h, m -> en = h * 60 + m; b2.text = L.t("Fine") + "  " + Schedule.fmt(en) }, en / 60, en % 60, true).show()
        }
        box.addView(b1)
        box.addView(b2)
        val names = arrayOf(L.t("Lun"), L.t("Mar"), L.t("Mer"), L.t("Gio"), L.t("Ven"), L.t("Sab"), L.t("Dom"))
        val dr = LinearLayout(this)
        dr.orientation = LinearLayout.HORIZONTAL
        for (i in 0 until 7) {
            val cb = CheckBox(this)
            cb.text = names[i].take(1)
            cb.isChecked = (mask shr i) and 1 == 1
            cb.setOnCheckedChangeListener { _, v -> mask = if (v) mask or (1 shl i) else mask and (1 shl i).inv() }
            dr.addView(cb, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        box.addView(dr)
        val b = AlertDialog.Builder(this)
            .setTitle(L.t("Orari protetti"))
            .setView(box)
            .setPositiveButton(L.t("Salva")) { _, _ ->
                val nl = cur.toMutableList()
                val ns = Sch(on, st, en, if (mask == 0) 127 else mask)
                if (idx >= 0) nl[idx] = ns else nl.add(ns)
                val now = Schedule.propose(this, nl)
                toast(if (now) L.t("Salvato.") else L.t("Modifica tra 5 minuti. Puoi annullarla."))
                lastSig = ""
                refresh()
            }
            .setNegativeButton(L.t("Annulla"), null)
        if (idx >= 0) b.setNeutralButton(L.t("Elimina")) { _, _ ->
            val nl = cur.toMutableList()
            nl.removeAt(idx)
            val now = Schedule.propose(this, nl)
            toast(if (now) L.t("Salvato.") else L.t("Modifica tra 5 minuti. Puoi annullarla."))
            lastSig = ""
            refresh()
        }
        b.show()
    }

    private fun askHandle(key: String, label: String) {
        val et = EditText(this)
        et.setText(Store.s(this, key))
        et.hint = "@nome1, @nome2"
        et.setPadding(dp(18), dp(12), dp(18), dp(12))
        android.app.AlertDialog.Builder(this)
            .setTitle(label)
            .setMessage(L.t("Scrivi i tuoi nomi utente, anche più di uno, separati da virgola. Se il video in corso è di uno di questi profili resta libero, ovunque; se è di altri si chiude."))
            .setView(et)
            .setPositiveButton(L.t("Salva")) { _, _ ->
                Store.setS(this, key, et.text.toString().trim())
                lastSig = ""
                refresh()
            }
            .setNegativeButton(L.t("Annulla"), null)
            .show()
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

        val sch = card(L.t("Orari protetti"), if (Schedule.active(this)) L.f("Attivi adesso fino alle %s", Schedule.fmt(Schedule.activeEnd(this))) else L.t("Feed e Reels restano chiusi in queste ore. Per vederli: 5 minuti di attesa."), null)
        val sl = Schedule.list(this)
        for (i in sl.indices) {
            val x = sl[i]
            val row = LinearLayout(this)
            row.orientation = LinearLayout.VERTICAL
            row.setPadding(dp(2), dp(6), dp(2), dp(6))
            row.addView(text(Schedule.fmt(x.s) + " – " + Schedule.fmt(x.e) + (if (x.on) "" else "  ·  " + L.t("spenta")), 16f, if (x.on) fg else dim, true))
            row.addView(text(Schedule.daysText(x.mask), 13f, dim, false))
            row.setOnClickListener { editSchedule(i) }
            sch.addView(row)
        }
        val pend = Schedule.pendingList(this)
        if (pend != null) {
            val left = Math.max(1, ((Schedule.pendingLeftMs(this) + 59_999L) / 60_000L).toInt())
            sch.addView(text(L.f("Modifica in attesa: tra %d min", left), 14f, Kit.mint, true).also { it.setPadding(0, dp(6), 0, dp(2)) })
            sch.addView(btn(L.t("Annulla la modifica")) {
                Schedule.cancelPending(this)
                lastSig = ""
                refresh()
            })
            h.removeCallbacks(schedTick)
            h.postDelayed(schedTick, 30_000L)
        }
        if (sl.size < Schedule.MAX) {
            sch.addView(btn(L.t("Aggiungi una fascia"), primary = sl.none { it.on }) { editSchedule(-1) })
        }
        sch.addView(text(L.t("Accorciare, spegnere o togliere giorni richiede 5 minuti di attesa. Aggiungere protezione vale subito."), 12.5f, dim, false).also { it.setPadding(0, dp(6), 0, 0) })

        buildLevelCard()
        val waitMin = Math.max(1L, (Gates.pause.waitMs(this) + 59_999L) / 60_000L)
        val pau = card(L.t("Recupero"), (if (Schedule.active(this)) L.t("Fascia protetta") + " · " else "") + L.f("Attesa %d min · %d min · 1 ogni ora", waitMin, Level.pauseMin(this)), Gates.pause)
        pau.addView(text(L.f("Oggi: %d di %d minuti di recupero usati", (Level.usedMs(this) / 60_000L).toInt(), Level.budgetMin(this)), 13f, dim, true).also { it.setPadding(0, dp(6), 0, 0) })
        pau.addView(text(if (Level.budgetLeftMs(this) <= 0L) L.t("Hai finito i minuti di recupero di oggi: tornano domani.") else L.t("Più recuperi usi nella giornata, più l'attesa si allunga. Serve a non farne un'abitudine."), 12.5f, dim, false).also { it.setPadding(0, dp(4), 0, 0) })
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

        val unl = card(L.t("Sblocco e disattivazione"), L.t("Attesa 1 ora · poi 5 min"), Gates.unlock)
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

    private fun buildLevelCard() {
        val cur = Level.get(this)
        val c = card(L.t("Modalità"), L.t("Più è severa, più guadagni. Scegli quanto vuoi metterti alla prova."), null, "run")
        val names = arrayOf(L.t("Strict"), L.t("Media"), L.t("Easy"))
        val desc = arrayOf(
            L.t("Recupero da 10 min, punti ×1,5 e uno scudo extra ogni settimana d'oro."),
            L.t("Recupero da 20 min, punti normali."),
            L.t("Recupero da 30 min, punti ×0,5.")
        )
        for (i in 0..2) {
            c.addView(btn((if (cur == i) "✓ " else "") + names[i] + " · " + desc[i], primary = cur == i) {
                if (Level.set(this, i)) toast(L.t("Modalità cambiata")) else toast(L.t("Passare a una modalità più facile vale da domani."))
                lastSig = ""
                refresh()
            })
        }
        val nx = Store.i(this, "diff_next", -1)
        if (nx >= 0) c.addView(text(L.t("Da domani: ") + names[nx], 12.5f, dim, true).also { it.setPadding(0, dp(6), 0, 0) })
    }

    private fun buildSettings() {
        val c = card(L.t("Impostazioni"), "", null)
        c.addView(text(L.t("Lingua"), 15f, fg, true).also { it.layoutParams = lp(4) })
        c.addView(langRow())

        c.addView(text(L.t("Tempo che ci perdevi"), 15f, fg, true).also { it.layoutParams = lp(16) })
        c.addView(btn(L.f("Prima: %s al giorno · cambia", Stats.hours(Stats.baseline(this)))) { askBaseline() })

        c.addView(text(L.t("I miei profili"), 15f, fg, true).also { it.layoutParams = lp(16) })
        c.addView(text(L.t("I tuoi video restano liberi: ti blocchiamo solo sui contenuti degli altri."), 13f, dim))
        for (pr in arrayOf(Pair("own_yt", "YouTube"), Pair("own_ig", "Instagram"), Pair("own_tt", "TikTok"))) {
            val cur = Store.s(this, pr.first)
            c.addView(btn(pr.second + ": " + (if (cur.isEmpty()) L.t("non impostato") else cur.split(",", " ", ";").filter { it.isNotBlank() }.joinToString(", ") { "@" + it.trim().removePrefix("@") })) { askHandle(pr.first, pr.second) })
        }

        c.addView(text(L.t("Icona dell'app"), 15f, fg, true).also { it.layoutParams = lp(16) })
        c.addView(btn((if (AppIcon.enabled(this)) "✓ " else "") + L.t("Cambia con i tuoi risultati")) {
            Store.setB(this, "icon_dyn_off", AppIcon.enabled(this))
            AppIcon.refresh(this, true)
            lastSig = ""
            refresh()
        })
        c.addView(text(L.t("Il muro resta sempre: cambiano colore e badge."), 13f, dim))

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
        et.background = GradientDrawable().also { it.setColor(Kit.bg); it.setStroke(dp(2), Kit.border); it.cornerRadius = dp(14).toFloat() }
        et.setPadding(dp(18), dp(14), dp(18), dp(14))
        et.layoutParams = lp(8)
        c.addView(et)
        c.addView(btn(L.t("Salva")) {
            Store.setS(this, "goal", et.text.toString().trim())
            refreshMessage()
            Toast.makeText(this, L.t("Salvato"), Toast.LENGTH_SHORT).show()
        })

        val nOn = Nudge.enabled(this)
        val nRare = Store.b(this, "nudge_rare")
        c.addView(btn(L.t("Incoraggiamenti") + ": " + (if (!nOn) L.t("no") else if (nRare) L.t("ogni tanto") else L.t("ogni giorno"))) {
            if (!nOn) {
                Store.setB(this, "nudge_off", false)
                Store.setB(this, "nudge_rare", false)
            } else if (nRare) {
                Store.setB(this, "nudge_off", true)
            } else {
                Store.setB(this, "nudge_rare", true)
            }
            Nudge.schedule(this)
            if (!nOn && Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 10)
            }
            lastSig = ""
            refresh()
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

        if (Edition.MONETIZATION && Monetization.privacyOptionsRequired(this)) {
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
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
            .setMessage(L.t("Per toglierlo servirà lo sblocco con 1 ora di attesa. Continuare?"))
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
        val n = Streak.current(this)
        val why = Store.s(this, "why")
        val msg = (if (why.isNotEmpty()) L.t("Il tuo motivo:") + " \"" + why + "\"\n\n" else "") + L.t("Se disattivi perdi tutto questo:") + "\n\n" +
            "• " + L.f("la tua serie di %d giorni", n) + "\n" +
            "• " + L.f("circa %s recuperati finora", Stats.hours(Stats.minutesTotal(this))) + "\n" +
            "• " + L.f("%d punti e il livello %d", Game.pts(this), Game.level(this)) + "\n\n" +
            L.t("Argi non ti giudica. Ma sarebbe un peccato fermarsi adesso.")
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
            .setTitle(L.t("Prima di andare via"))
            .setMessage(msg)
            .setNegativeButton(L.t("Resto con Argina"), null)
            .setPositiveButton(L.t("Disattiva lo stesso")) { _, _ ->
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
            .show()
    }
}

