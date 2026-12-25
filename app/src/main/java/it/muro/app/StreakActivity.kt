package it.muro.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Pagina della serie: numero grande, scudo, calendario del mese. */
class StreakActivity : Activity() {
    private lateinit var col: LinearLayout

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(L.wrap(newBase))
    }

    private fun dp(v: Int) = Kit.dp(this, v)

    private fun lp(top: Int): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        p.topMargin = dp(top)
        return p
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Kit.bg
        window.navigationBarColor = Kit.bg
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Kit.bg)
        root.fitsSystemWindows = true

        val top = FrameLayout(this)
        top.setPadding(dp(12), dp(8), dp(12), dp(8))
        val x = FrameLayout(this)
        x.addView(IconView(this, Ic.CLOSE, Kit.dim), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        x.setOnClickListener { finish() }
        top.addView(x, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.START or Gravity.CENTER_VERTICAL))
        val tt = Kit.label(this, L.t("Serie"), 18f, Kit.text, true)
        top.addView(tt, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        val sh = FrameLayout(this)
        sh.addView(IconView(this, Ic.SHARE, Kit.blue), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        sh.setOnClickListener {
            val i = Intent(Intent.ACTION_SEND)
            i.type = "text/plain"
            i.putExtra(Intent.EXTRA_TEXT, L.f("%s con Argina. Niente Shorts, niente Reels.", Streak.label(Streak.current(this))))
            startActivity(Intent.createChooser(i, L.t("Condividi la serie")))
        }
        top.addView(sh, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.END or Gravity.CENTER_VERTICAL))
        root.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(4), dp(16), dp(28))
        sv.addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(sv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    private fun card(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(dp(18), dp(16), dp(18), dp(16) + dp(3))
        c.background = Kit.cardBg(this)
        c.layoutParams = lp(14)
        col.addView(c)
        return c
    }

    private fun build() {
        col.removeAllViews()
        val n = Streak.current(this)
        val fire = n >= 5
        val face = if (fire) Color.parseColor("#7A2E08") else Color.parseColor("#12365C")
        val lip = if (fire) Color.parseColor("#4F1C04") else Color.parseColor("#0B2440")

        val hero = LinearLayout(this)
        hero.orientation = LinearLayout.HORIZONTAL
        hero.gravity = Gravity.CENTER_VERTICAL
        hero.background = android.graphics.drawable.LayerDrawable(arrayOf(Kit.chunk(this, face, lip, 24, 6, 0, 0, false), FlameBg(fire, n, dp(24).toFloat())))
        hero.setPadding(dp(22), dp(22), dp(10), dp(12))
        val tl = LinearLayout(this)
        tl.orientation = LinearLayout.VERTICAL
        tl.addView(Kit.label(this, n.toString(), 64f, Color.WHITE, true))
        tl.addView(Kit.label(this, if (n == 1) L.t("giorno senza scroll") else L.t("giorni senza scroll"), 15f, Color.parseColor("#EEFFFFFF"), true).also { it.setPadding(0, dp(4), 0, 0) })
        hero.addView(tl, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val fi = ArgiView(this)
        fi.expr = Argi.exprNow(this)
        hero.addView(fi, LinearLayout.LayoutParams(dp(130), dp(140)))
        hero.layoutParams = lp(0)
        col.addView(hero)

        // scudo
        val sc = card()
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.addView(IconView(this, Ic.SHIELD, Kit.blue, Color.WHITE), LinearLayout.LayoutParams(dp(40), dp(40)))
        val mid = LinearLayout(this)
        mid.orientation = LinearLayout.VERTICAL
        mid.setPadding(dp(14), 0, dp(8), 0)
        mid.addView(Kit.label(this, L.t("Scudo per la serie"), 16f, Kit.text, true))
        mid.addView(Kit.label(this, L.f("Ne hai %d. Salva la serie da un Recupero o da uno sblocco.", Game.shields(this)), 12.5f, Kit.dim, false).also { it.setPadding(0, dp(4), 0, 0) })
        r.addView(mid, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        sc.addView(r)
        sc.addView(Kit.button(this, L.f("Aggiungi · %d", Game.SHIELD_COST), Kit.Style.OUTLINE) {
            if (Game.buyShield(this)) {
                Toast.makeText(this, L.t("Acquistato!"), Toast.LENGTH_SHORT).show()
                build()
            } else {
                Toast.makeText(this, L.t("Non hai abbastanza punti."), Toast.LENGTH_SHORT).show()
            }
        }.also { it.layoutParams = lp(14) })
        if (Entitlements.isPro(this)) {
            sc.addView(Kit.label(this, if (Streak.shieldReady(this)) L.t("Scudo Pro pronto: protegge la serie una volta a settimana.") else L.t("Scudo Pro usato: torna tra pochi giorni."), 12.5f, Kit.dim, false).also { it.setPadding(0, dp(12), 0, 0) })
        }

        // calendario
        val cal = card()
        val ym = java.time.YearMonth.now()
        val name = ym.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale(L.lang))
        cal.addView(Kit.label(this, name.replaceFirstChar { it.uppercase() } + " " + ym.year, 17f, Kit.text, true))
        val done = Streak.days(this)
        val today = java.time.LocalDate.now()
        val first = ym.atDay(1)
        val lead = first.dayOfWeek.value - 1
        val hdr = LinearLayout(this)
        hdr.orientation = LinearLayout.HORIZONTAL
        for (i in 0 until 7) {
            val d = java.time.DayOfWeek.of(i + 1).getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale(L.lang)).uppercase()
            val t = Kit.label(this, d, 11.5f, Kit.dim, true)
            t.gravity = Gravity.CENTER
            hdr.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        cal.addView(hdr, lp(14))
        val total = lead + ym.lengthOfMonth()
        val rows = (total + 6) / 7
        for (rw in 0 until rows) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (cc in 0 until 7) {
                val idx = rw * 7 + cc
                val day = idx - lead + 1
                val cell = FrameLayout(this)
                if (day in 1..ym.lengthOfMonth()) {
                    val date = ym.atDay(day)
                    val on = done.contains(date.toEpochDay())
                    val t = Kit.label(this, day.toString(), 13.5f, if (on) Color.WHITE else if (date.isAfter(today)) Kit.grey else Kit.dim, true)
                    t.gravity = Gravity.CENTER
                    val g = GradientDrawable()
                    g.shape = GradientDrawable.OVAL
                    if (on) g.setColor(face) else g.setColor(Color.TRANSPARENT)
                    if (date == today) g.setStroke(dp(2), Kit.blue)
                    t.background = g
                    cell.addView(t, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER))
                }
                row.addView(cell, LinearLayout.LayoutParams(0, dp(42), 1f))
            }
            cal.addView(row, lp(2))
        }

        val rec = card()
        rec.addView(Kit.label(this, L.f("Record personale: %d", Streak.best(this)), 15f, Kit.text, true))
    }
}
