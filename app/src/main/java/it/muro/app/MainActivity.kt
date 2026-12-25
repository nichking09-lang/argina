package it.muro.app

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Switch
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast

/**
 * Home di Muro. Orologio al centro, preferiti, scorri su = Google, scorri di lato = tutte le app.
 * Tieni premuta un'app: preferito, posizione, ritardo di avvio, blocco deciso da te.
 */
open class MainActivity : Activity() {

    /** true = elenco per gestire blocchi e ritardi (modalita' solo blocchi), senza Home. */
    protected open val manage: Boolean = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(L.wrap(newBase))
    }

    private lateinit var root: FrameLayout
    private lateinit var home: View
    private lateinit var favBox: LinearLayout
    private lateinit var tvMuro: TextView
    private lateinit var logo: LogoView
    private lateinit var drawerLayer: FrameLayout
    private lateinit var search: EditText
    private lateinit var list: ListView
    private lateinit var count: TextView
    private lateinit var sheetLayer: FrameLayout
    private lateinit var sheetScrim: View
    private lateinit var sheet: LinearLayout
    private lateinit var overlay: FrameLayout
    private lateinit var ovName: TextView
    private lateinit var ovRing: RingView
    private lateinit var gestures: GestureDetector
    private lateinit var bubble: TextView

    private var all: List<LauncherData.App> = emptyList()
    private var shown: List<LauncherData.App> = emptyList()
    private var drawerOpen = false
    private var sheetOpen = false
    private var overlayOpen = false
    private var ovAnim: ValueAnimator? = null
    private var firstBuild = true

    private fun dp(v: Int): Int = Ui.dpi(this, v)

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    }

    private fun ripple(shape: android.graphics.drawable.Drawable?): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(Color.parseColor("#442F80ED")), shape, ColorDrawable(Color.WHITE))

    private fun tv(s: String, sp: Float, color: Int, face: android.graphics.Typeface? = null): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = sp
        t.setTextColor(color)
        if (face != null) t.typeface = face
        return t
    }

    private fun lp(w: Int, h: Int): LinearLayout.LayoutParams = LinearLayout.LayoutParams(w, h)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        root = FrameLayout(this)
        root.addView(SkyView(this), ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        home = buildHome()
        root.addView(home, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        root.addView(buildDrawer(), ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        root.addView(buildSheetLayer(), ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        root.addView(buildOverlay(), ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setContentView(root)

        gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null || sheetOpen || overlayOpen) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (drawerOpen) {
                    if (dx > dp(90) && Math.abs(vx) > 700f && Math.abs(vx) > Math.abs(vy) * 1.3f) {
                        closeDrawer()
                        return true
                    }
                    return false
                }
                if (-dy > dp(90) && Math.abs(vy) > 700f && Math.abs(vy) > Math.abs(vx) * 1.3f) {
                    openGoogle()
                    return true
                }
                if (Math.abs(dx) > dp(90) && Math.abs(vx) > 700f && Math.abs(vx) > Math.abs(vy) * 1.3f) {
                    openDrawer()
                    return true
                }
                return false
            }
        })
        logo.play(2100L)
        if (manage) {
            home.visibility = View.GONE
            openDrawer()
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        gestures.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onResume() {
        super.onResume()
        ClockGuard.check(this)
        Morning.schedule(this)
        tvMuro.text = if (Gates.armed(this)) L.t("Argina  ●") else L.t("Argina · configura")
        buildFavs()
        if (drawerOpen) applyFilter(search.text.toString())
    }

    override fun onStop() {
        if (overlayOpen) cancelOverlay()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (overlayOpen) cancelOverlay()
        if (sheetOpen) closeSheet()
        if (drawerOpen) closeDrawer()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            overlayOpen -> cancelOverlay()
            sheetOpen -> closeSheet()
            drawerOpen -> closeDrawer()
            manage -> finish()
        }
    }

    // ================= HOME =================

    private fun buildHome(): View {
        val home = LinearLayout(this)
        home.orientation = LinearLayout.VERTICAL
        home.gravity = Gravity.CENTER_HORIZONTAL
        home.setPadding(dp(28), dp(60), dp(28), dp(44))

        logo = LogoView(this)
        logo.loopShine = true
        home.addView(logo, lp(dp(96), dp(70)))

        val clock = TextClock(this)
        clock.format24Hour = "HH:mm"
        clock.format12Hour = "HH:mm"
        clock.textSize = 92f
        clock.typeface = Ui.thin()
        clock.setTextColor(Ui.fg)
        clock.gravity = Gravity.CENTER_HORIZONTAL
        clock.includeFontPadding = false
        clock.setOnClickListener { openClockApp() }
        clock.setOnLongClickListener {
            openPanel()
            true
        }
        val clp = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        clp.topMargin = dp(10)
        home.addView(clock, clp)

        val date = TextClock(this)
        date.format24Hour = "EEEE d MMMM"
        date.format12Hour = "EEEE d MMMM"
        date.textSize = 16f
        date.typeface = Ui.light()
        date.setTextColor(Ui.fgDim)
        date.gravity = Gravity.CENTER_HORIZONTAL
        home.addView(date, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val chip = tv(Messages.title(), 13f, Ui.fg, Ui.medium())
        chip.setPadding(dp(16), dp(7), dp(22), dp(7))
        chip.background = ripple(CutDrawable(Ui.glassSky, Ui.glassEdge, dp(8).toFloat()))
        chip.setOnClickListener { showMessageSheet() }
        val chp = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        chp.topMargin = dp(14)
        home.addView(chip, chp)

        favBox = LinearLayout(this)
        favBox.orientation = LinearLayout.VERTICAL
        favBox.gravity = Gravity.CENTER_VERTICAL
        home.addView(favBox, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0).also { it.weight = 1f })

        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.gravity = Gravity.CENTER_VERTICAL
        tvMuro = tv("Argina", 14f, Ui.fgDim, Ui.medium())
        tvMuro.setPadding(dp(4), dp(10), dp(16), dp(10))
        tvMuro.setOnClickListener { openPanel() }
        bottom.addView(tvMuro, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.weight = 1f })
        val tvAll = tv(L.t("Tutte le app  ›"), 14f, Ui.fg, Ui.medium())
        tvAll.setPadding(dp(16), dp(10), dp(4), dp(10))
        tvAll.setOnClickListener { openDrawer() }
        bottom.addView(tvAll, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        home.addView(bottom, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return home
    }

    private fun appLabel(pkg: String): String? = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        null
    }

    private fun badges(pkg: String): String {
        val b = ArrayList<String>()
        val d = LauncherData.delay(this, pkg)
        if (d > 0) b.add(L.f("%ds", d))
        val left = LauncherData.lockLeftMs(this, pkg)
        if (left > 0L) b.add(L.f("bloccata %s", LauncherData.lockText(left)))
        return b.joinToString("  ·  ")
    }

    private fun buildFavs() {
        favBox.removeAllViews()
        var n = 0
        for (pkg in LauncherData.favs(this)) {
            val label = appLabel(pkg) ?: continue
            val a = LauncherData.App(label, pkg)
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.background = ripple(null)
            row.setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90L).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
                }
                false
            }
            row.setPadding(dp(6), dp(10), dp(6), dp(10))

            val bar = View(this)
            val g = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.WHITE, Color.parseColor("#66FFFFFF")))
            bar.background = g
            row.addView(bar, lp(dp(3), dp(26)))

            val t = tv(label, 29f, Ui.fg, Ui.light())
            t.setPadding(dp(16), 0, dp(10), 0)
            t.maxLines = 1
            t.ellipsize = android.text.TextUtils.TruncateAt.END
            row.addView(t, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.weight = 1f })

            val b = badges(pkg)
            if (b.isNotEmpty()) row.addView(tv(b, 12f, Ui.fgDim, Ui.light()))

            row.setOnClickListener { launch(a) }
            row.setOnLongClickListener {
                showSheet(a)
                true
            }
            favBox.addView(row, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            if (firstBuild) {
                row.alpha = 0f
                row.translationX = -dp(24).toFloat()
                row.animate().alpha(1f).translationX(0f).setStartDelay(900L + n * 90L).setDuration(420L)
                    .setInterpolator(DecelerateInterpolator()).start()
            }
            n++
        }
        if (n == 0) {
            val t = tv(L.t("Nessun preferito.\nTocca la stella nelle app."), 15f, Ui.fgDim, Ui.light())
            t.gravity = Gravity.CENTER_HORIZONTAL
            t.setLineSpacing(0f, 1.2f)
            favBox.addView(t)
        }
        firstBuild = false
    }

    // ================= GOOGLE =================

    private fun openGoogle() {
        val i = packageManager.getLaunchIntentForPackage("com.google.android.googlequicksearchbox")
        try {
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
            } else {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } catch (e: Exception) {
            toast(L.t("Google non si apre"))
        }
    }

    // ================= ELENCO APP =================

    private fun buildDrawer(): View {
        drawerLayer = FrameLayout(this)
        drawerLayer.visibility = View.GONE
        drawerLayer.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#F23A8CF0"), Color.parseColor("#F21B4FA8")))

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, dp(58), 0, dp(20))

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.BOTTOM
        head.setPadding(dp(28), 0, dp(28), dp(12))
        head.addView(tv(if (manage) L.t("Gestisci app") else L.t("Le app"), 38f, Ui.fg, Ui.thin()), lp(0, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.weight = 1f })
        count = tv("", 13f, Ui.fgDim, Ui.light())
        head.addView(count)
        col.addView(head)

        search = EditText(this)
        search.hint = L.t("Cerca")
        search.setHintTextColor(Ui.fgDim)
        search.setTextColor(Ui.fg)
        search.textSize = 17f
        search.typeface = Ui.light()
        search.inputType = InputType.TYPE_CLASS_TEXT
        search.imeOptions = EditorInfo.IME_ACTION_GO
        search.isSingleLine = true
        search.background = CutDrawable(Ui.glassSky, Ui.glassEdge, dp(10).toFloat())
        search.setPadding(dp(18), dp(12), dp(24), dp(12))
        val sp = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        sp.setMargins(dp(24), 0, dp(40), dp(8))
        col.addView(search, sp)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                applyFilter(s?.toString() ?: "")
            }
        })
        search.setOnEditorActionListener { _, _, _ ->
            if (shown.isNotEmpty()) launch(shown[0])
            true
        }

        list = ListView(this)
        list.divider = null
        list.setBackgroundColor(Color.TRANSPARENT)
        list.cacheColorHint = Color.TRANSPARENT
        list.isVerticalScrollBarEnabled = false
        list.adapter = object : BaseAdapter() {
            override fun getCount(): Int = shown.size
            override fun getItem(position: Int): Any = shown[position]
            override fun getItemId(position: Int): Long = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val a = shown[position]
                val row = LinearLayout(this@MainActivity)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                row.setPadding(dp(14), 0, dp(40), 0)
                val fav = LauncherData.isFav(this@MainActivity, a.pkg)
                val star = tv(if (manage) "" else if (fav) "★" else "☆", 22f, if (fav) Color.WHITE else Color.parseColor("#99FFFFFF"))
                star.gravity = Gravity.CENTER
                if (!manage) {
                    star.setOnClickListener {
                        LauncherData.toggleFav(this@MainActivity, a.pkg)
                        notifyDataSetChanged()
                    }
                }
                row.addView(star, lp(if (manage) dp(8) else dp(48), dp(52)))
                val t = tv(a.label, 21f, Ui.fg, Ui.light())
                t.maxLines = 1
                t.ellipsize = android.text.TextUtils.TruncateAt.END
                row.addView(t, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.weight = 1f })
                val b = badges(a.pkg)
                if (b.isNotEmpty()) row.addView(tv(b, 11.5f, Ui.fgDim, Ui.light()))
                row.minimumHeight = dp(52)
                return row
            }
        }
        list.setOnItemClickListener { _, _, pos, _ -> if (pos < shown.size) launch(shown[pos]) }
        list.setOnItemLongClickListener { _, _, pos, _ ->
            if (pos < shown.size) showSheet(shown[pos])
            true
        }
        col.addView(list, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0).also { it.weight = 1f })
        drawerLayer.addView(col, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

        // scorrimento alfabetico
        val letters = "#ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.VERTICAL
        bar.gravity = Gravity.CENTER
        for (ch in letters) {
            val l = tv(ch.toString(), 10.5f, Ui.fg, Ui.medium())
            l.gravity = Gravity.CENTER
            bar.addView(l, lp(dp(28), 0).also { it.weight = 1f })
        }
        bar.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val idx = Math.max(0, Math.min(letters.length - 1, (ev.y / v.height * letters.length).toInt()))
                    jumpTo(letters[idx])
                    bubble.text = letters[idx].toString()
                    bubble.visibility = View.VISIBLE
                    v.parent.requestDisallowInterceptTouchEvent(true)
                }
                else -> bubble.visibility = View.GONE
            }
            true
        }
        val blp = FrameLayout.LayoutParams(dp(28), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END)
        blp.topMargin = dp(150)
        blp.bottomMargin = dp(40)
        blp.rightMargin = dp(4)
        drawerLayer.addView(bar, blp)

        bubble = tv("A", 44f, Color.WHITE, Ui.light())
        bubble.gravity = Gravity.CENTER
        bubble.background = CutDrawable(Color.parseColor("#55FFFFFF"), Ui.glassEdge, dp(18).toFloat())
        bubble.visibility = View.GONE
        drawerLayer.addView(bubble, FrameLayout.LayoutParams(dp(92), dp(92), Gravity.CENTER))
        return drawerLayer
    }

    private fun jumpTo(ch: Char) {
        val i = shown.indexOfFirst {
            val f = it.label.trim().firstOrNull()?.uppercaseChar() ?: '#'
            if (ch == '#') !f.isLetter() else f == ch
        }
        if (i >= 0) list.setSelection(i)
    }

    private fun applyFilter(q: String) {
        val t = q.trim()
        shown = if (t.isEmpty()) all else all.filter { it.label.contains(t, true) }
        (list.adapter as BaseAdapter).notifyDataSetChanged()
        count.text = "${shown.size}"
    }

    private fun openDrawer() {
        all = LauncherData.apps(this)
        search.setText("")
        applyFilter("")
        drawerOpen = true
        drawerLayer.translationX = resources.displayMetrics.widthPixels.toFloat()
        drawerLayer.visibility = View.VISIBLE
        drawerLayer.animate().translationX(0f).setDuration(260L).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun closeDrawer() {
        if (manage) {
            finish()
            return
        }
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(search.windowToken, 0)
        drawerOpen = false
        drawerLayer.animate().translationX(resources.displayMetrics.widthPixels.toFloat()).setDuration(220L)
            .withEndAction { drawerLayer.visibility = View.GONE }.start()
        buildFavs()
    }

    // ================= AVVIO CON RITARDO =================

    private fun buildOverlay(): View {
        overlay = FrameLayout(this)
        overlay.visibility = View.GONE
        overlay.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#F26BD6F8"), Color.parseColor("#F21B4FA8")))
        overlay.isClickable = true
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER
        ovName = tv("", 32f, Ui.fg, Ui.thin())
        ovName.gravity = Gravity.CENTER
        col.addView(ovName, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        ovRing = RingView(this)
        col.addView(ovRing, lp(dp(240), dp(240)).also { it.topMargin = dp(26) })
        val q = tv(L.t("Ti serve davvero adesso?"), 16f, Ui.fgDim, Ui.light())
        q.gravity = Gravity.CENTER
        col.addView(q, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(26) })
        val cancel = tv(L.t("Annulla"), 16f, Ui.fg, Ui.medium())
        cancel.gravity = Gravity.CENTER
        cancel.setPadding(dp(40), dp(14), dp(46), dp(14))
        cancel.background = ripple(CutDrawable(Ui.glassSky, Ui.glassEdge, dp(10).toFloat()))
        cancel.setOnClickListener { cancelOverlay() }
        col.addView(cancel, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(30) })
        overlay.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        return overlay
    }

    private fun cancelOverlay() {
        ovAnim?.cancel()
        ovAnim = null
        overlayOpen = false
        overlay.visibility = View.GONE
    }

    private fun open(pkg: String) {
        val i = packageManager.getLaunchIntentForPackage(pkg)
        if (i == null) {
            toast(L.t("Non riesco ad aprirla"))
            return
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
    }

    private fun launch(a: LauncherData.App) {
        if (manage) {
            showSheet(a)
            return
        }
        if (LauncherData.isLocked(this, a.pkg) && Gates.pass.state(this) != GState.ACTIVE) {
            toast(L.t("Bloccata. Tieni premuto per usare uno sblocco."))
            return
        }
        val d = LauncherData.delay(this, a.pkg)
        if (d <= 0) {
            open(a.pkg)
            return
        }
        ovName.text = a.label
        overlayOpen = true
        overlay.alpha = 0f
        overlay.visibility = View.VISIBLE
        overlay.animate().alpha(1f).setDuration(220L).start()
        ovRing.fraction = 1f
        ovRing.big = "$d"
        ovRing.small = L.t("secondi")
        val total = d * 1000L
        ovAnim?.cancel()
        ovAnim = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = total
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener {
                val f = it.animatedValue as Float
                ovRing.fraction = f
                ovRing.big = Math.max(1, Math.ceil((f * d).toDouble()).toInt()).toString()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: android.animation.Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (cancelled) return
                    overlayOpen = false
                    overlay.visibility = View.GONE
                    open(a.pkg)
                }
            })
            start()
        }
    }

    // ================= FOGLIO (tieni premuto) =================

    private fun buildSheetLayer(): View {
        sheetLayer = FrameLayout(this)
        sheetLayer.visibility = View.GONE
        sheetScrim = View(this)
        sheetScrim.setBackgroundColor(Color.parseColor("#660B2545"))
        sheetScrim.setOnClickListener { closeSheet() }
        sheetLayer.addView(sheetScrim, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        sheet = LinearLayout(this)
        sheet.orientation = LinearLayout.VERTICAL
        sheet.setPadding(dp(26), dp(26), dp(26), dp(40))
        sheet.background = CutDrawable(Color.parseColor("#FAFFFFFF"), 0, dp(26).toFloat())
        sheet.isClickable = true
        sheetLayer.addView(sheet, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        return sheetLayer
    }

    private fun presentSheet() {
        sheetOpen = true
        sheetLayer.visibility = View.VISIBLE
        sheetScrim.alpha = 0f
        sheetScrim.animate().alpha(1f).setDuration(200L).start()
        sheet.translationY = dp(420).toFloat()
        sheet.animate().translationY(0f).setDuration(260L).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun closeSheet() {
        sheetOpen = false
        sheetScrim.animate().alpha(0f).setDuration(160L).start()
        sheet.animate().translationY(dp(420).toFloat()).setDuration(200L)
            .withEndAction { sheetLayer.visibility = View.GONE }.start()
        buildFavs()
        if (drawerOpen) (list.adapter as BaseAdapter).notifyDataSetChanged()
    }

    private fun styleSwitch(s: Switch) {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        s.thumbTintList = ColorStateList(states, intArrayOf(Ui.azure, Color.parseColor("#9FB4CC")))
        s.trackTintList = ColorStateList(states, intArrayOf(Color.parseColor("#802F80ED"), Color.parseColor("#33000000")))
    }

    private fun switchRow(title: String, sub: String?, on: Boolean, onChange: (Boolean) -> Boolean): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.addView(tv(title, 17f, Ui.ink, Ui.light()))
        if (sub != null) c.addView(tv(sub, 12f, Ui.dim, Ui.light()))
        r.addView(c, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.weight = 1f })
        val s = Switch(this)
        styleSwitch(s)
        s.isChecked = on
        var reverting = false
        s.setOnCheckedChangeListener { b, v ->
            if (!reverting && !onChange(v)) {
                reverting = true
                b.isChecked = !v
                reverting = false
            }
        }
        r.addView(s)
        r.setPadding(0, dp(10), 0, dp(10))
        return r
    }

    private fun showSheet(a: LauncherData.App) {
        if (!sheetOpen) sheet.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        sheet.removeAllViews()
        sheet.addView(tv(a.label, 30f, Ui.ink, Ui.thin()))

        val fav = LauncherData.isFav(this, a.pkg)
        if (!manage) sheet.addView(switchRow(L.t("Preferito"), null, fav) { v ->
            if (v != LauncherData.isFav(this, a.pkg)) LauncherData.toggleFav(this, a.pkg)
            showSheetSoft(a)
            true
        })

        if (fav && !manage) {
            val r = LinearLayout(this)
            r.gravity = Gravity.CENTER_VERTICAL
            r.addView(tv(L.t("Posizione"), 17f, Ui.ink, Ui.light()), lp(0, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.weight = 1f })
            val up = chip("▲", false) {
                LauncherData.moveFav(this, a.pkg, -1)
                buildFavs()
            }
            val dn = chip("▼", false) {
                LauncherData.moveFav(this, a.pkg, 1)
                buildFavs()
            }
            r.addView(up)
            r.addView(dn)
            r.setPadding(0, dp(6), 0, dp(6))
            sheet.addView(r)
        }

        sheet.addView(tv(L.t("Ritardo di avvio"), 17f, Ui.ink, Ui.light()).also { it.setPadding(0, dp(12), 0, dp(8)) })
        val cur = LauncherData.delay(this, a.pkg)
        val chips = LinearLayout(this)
        val opts = intArrayOf(0, 5, 10, 20, 30, 60)
        val views = ArrayList<TextView>()
        for (o in opts) {
            val c = chip(if (o == 0) L.t("no") else L.f("%ds", o), o == cur) {
                LauncherData.setDelay(this, a.pkg, o)
                for ((i, v) in views.withIndex()) styleChip(v, opts[i] == o)
            }
            views.add(c)
            chips.addView(c)
        }
        sheet.addView(chips)

        val leftMs = LauncherData.lockLeftMs(this, a.pkg)
        if (leftMs > 0L) {
            sheet.addView(tv(L.f("Bloccata ancora %s", LauncherData.lockText(leftMs)), 17f, Ui.ink, Ui.medium()).also { it.setPadding(0, dp(14), 0, dp(2)) })
            val passOn = Gates.pass.state(this) == GState.ACTIVE
            if (passOn) {
                sheet.addView(chip(L.f("Sbloccata ancora %s", LauncherData.lockText(Gates.pass.remainingMs(this))), false) {
                    toast(L.t("Già sbloccata"))
                }.also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(10) })
            } else if (Gates.pass.left(this) <= 0) {
                sheet.addView(chip(L.t("Sblocco già usato oggi"), false) {
                    toast(L.t("Sblocco già usato oggi"))
                }.also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(10) })
            } else {
                sheet.addView(tv(L.t("Sblocca per · una sola volta al giorno"), 15f, Ui.dim, Ui.light()).also { it.setPadding(0, dp(10), 0, dp(6)) })
                val row = LinearLayout(this)
                for (hrs in intArrayOf(1, 2, 3)) {
                    row.addView(chip(L.f("%d h", hrs), true) {
                        Gates.pass.request(this, hrs * 3_600_000L)
                        showSheetSoft(a)
                    })
                }
                sheet.addView(row)
            }
        } else {
            sheet.addView(tv(L.t("Blocca per"), 17f, Ui.ink, Ui.light()).also { it.setPadding(0, dp(14), 0, dp(8)) })
            val quick = LinearLayout(this)
            for (hrs in intArrayOf(1, 2, 3, 6, 12, 24)) {
                val c = chip(L.f("%d h", hrs), true) { askLock(a, hrs) }
                quick.addView(c)
            }
            sheet.addView(quick)
            val hs = android.widget.HorizontalScrollView(this)
            hs.isHorizontalScrollBarEnabled = false
            val allH = LinearLayout(this)
            for (hrs in 1..24) allH.addView(chip("${hrs}", false) { askLock(a, hrs) })
            hs.addView(allH)
            sheet.addView(hs, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(8) })
            sheet.addView(tv(L.t("ore"), 12f, Ui.dim, Ui.light()).also { it.setPadding(0, dp(4), 0, 0) })
        }

        val info = tv(L.t("Info app"), 15f, Ui.deep, Ui.medium())
        info.setPadding(0, dp(14), 0, dp(4))
        info.setOnClickListener {
            closeSheet()
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg)))
        }
        sheet.addView(info)
        presentSheet()
    }

    private fun askLock(a: LauncherData.App, hrs: Int) {
        val options = intArrayOf(10, 20, 30, 45, 60, 90, 120, 180, 240, 360, 480, 720, 1440)
        val labels = arrayOf("10 min", "20 min", "30 min", "45 min", "1 ora", "1 h 30", "2 ore", "3 ore", "4 ore", "6 ore", "8 ore", "12 ore", "24 ore")
        val start = when {
            hrs <= 0 -> 4
            hrs >= 24 -> options.lastIndex
            else -> options.indices.minByOrNull { kotlin.math.abs(options[it] - hrs * 60) } ?: 4
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(12), dp(24), dp(4))
        }
        val title = tv(L.t("Scegli per quanto bloccarla"), 17f, Ui.ink, Ui.medium())
        title.gravity = Gravity.CENTER
        wrap.addView(title)
        val wheel = android.widget.NumberPicker(this).apply {
            minValue = 0
            maxValue = labels.lastIndex
            displayedValues = labels
            value = start
            wrapSelectorWheel = true
            descendantFocusability = android.widget.NumberPicker.FOCUS_BLOCK_DESCENDANTS
        }
        wrap.addView(wheel, LinearLayout.LayoutParams(dp(220), dp(150)))
        val dlg = android.app.AlertDialog.Builder(this)
            .setTitle(a.label)
            .setView(wrap)
            .setPositiveButton(L.t("Blocca")) { _, _ ->
                val minutes = options[wheel.value]
                LauncherData.lockForMinutes(this, a.pkg, minutes)
                showSheetSoft(a)
            }
            .setNegativeButton(L.t("Annulla"), null)
            .create()
        dlg.show()
    }

    private fun showSheetSoft(a: LauncherData.App) {
        // ricostruisce il foglio senza animare di nuovo
        val wasOpen = sheetOpen
        showSheet(a)
        if (wasOpen) {
            sheet.animate().cancel()
            sheet.translationY = 0f
            sheetScrim.animate().cancel()
            sheetScrim.alpha = 1f
        }
    }

    private fun chip(label: String, on: Boolean, click: () -> Unit): TextView {
        val c = tv(label, 14f, Ui.ink, Ui.medium())
        c.gravity = Gravity.CENTER
        c.setPadding(dp(16), dp(9), dp(16), dp(9))
        val p = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        p.rightMargin = dp(8)
        c.layoutParams = p
        styleChip(c, on)
        c.setOnClickListener { click() }
        return c
    }

    private fun styleChip(c: TextView, on: Boolean) {
        val g = GradientDrawable()
        g.cornerRadius = dp(18).toFloat()
        g.setColor(if (on) Ui.azure else Color.parseColor("#E3F0FD"))
        c.background = g
        c.setTextColor(if (on) Color.WHITE else Ui.ink)
    }

    private fun showMessageSheet() {
        sheet.removeAllViews()
        val l = LogoView(this)
        l.onLight = true
        sheet.addView(l, lp(dp(90), dp(66)))
        l.play(1500L)
        sheet.addView(tv(Messages.title(), 14f, Ui.deep, Ui.medium()).also { it.setPadding(0, dp(14), 0, dp(6)) })
        val m = tv(Messages.today(this), 22f, Ui.ink, Ui.light())
        m.setLineSpacing(0f, 1.2f)
        sheet.addView(m)
        val ok = tv(L.t("Ok"), 16f, Color.WHITE, Ui.medium())
        ok.gravity = Gravity.CENTER
        ok.setPadding(dp(40), dp(13), dp(46), dp(13))
        ok.background = CutDrawable(Ui.azure, 0, dp(10).toFloat(), Ui.deep)
        ok.setOnClickListener { closeSheet() }
        sheet.addView(ok, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(22) })
        presentSheet()
    }

    private fun openClockApp() {
        try {
            startActivity(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            val i = LauncherData.apps(this).firstOrNull {
                it.pkg.contains("deskclock") || it.pkg.contains("clock")
            }
            if (i != null) open(i.pkg) else toast(L.t("App orologio non trovata"))
        }
    }

    private fun openPanel() {
        startActivity(Intent(this, PanelActivity::class.java))
    }
}
