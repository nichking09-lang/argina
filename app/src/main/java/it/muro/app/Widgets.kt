package it.muro.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class StreakWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Widgets.updateAll(context)
    }
}

class StatsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Widgets.updateAll(context)
    }
}

/** Widget per la schermata Home: serie di giorni e risultati, con la mascotte. */
object Widgets {
    private fun open(c: Context): PendingIntent {
        val i = Intent(c, PanelActivity::class.java)
        i.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun sig(c: Context): String =
        listOf(Streak.current(c), Stats.today(c), Stats.total(c), Mascot.moodNow(c).name, L.lang).joinToString("|")

    /** Aggiorna i widget solo se qualcosa e' cambiato. Costa poco: si puo' chiamare spesso. */
    fun refreshIfChanged(c: Context) {
        try {
            val ctx = c.applicationContext
            val s = sig(ctx)
            if (s == Store.s(ctx, "wg_sig")) return
            Store.setS(ctx, "wg_sig", s)
            updateAll(ctx)
        } catch (e: Exception) {
        }
    }

    fun updateAll(c: Context) {
        try {
            val ctx = c.applicationContext
            L.init(ctx)
            val mgr = AppWidgetManager.getInstance(ctx)
            val mood = Mascot.moodNow(ctx)
            val n = Streak.current(ctx)

            for (id in mgr.getAppWidgetIds(ComponentName(ctx, StreakWidget::class.java))) {
                val v = RemoteViews(ctx.packageName, R.layout.widget_streak)
                v.setImageViewBitmap(R.id.mascot, Mascot.render(240, mood))
                v.setTextViewText(R.id.num, n.toString())
                v.setTextViewText(R.id.lbl, if (n == 1) L.t("giorno senza scroll") else L.t("giorni senza scroll"))
                v.setOnClickPendingIntent(R.id.root, open(ctx))
                mgr.updateAppWidget(id, v)
            }
            for (id in mgr.getAppWidgetIds(ComponentName(ctx, StatsWidget::class.java))) {
                val v = RemoteViews(ctx.packageName, R.layout.widget_stats)
                v.setImageViewBitmap(R.id.mascot, Mascot.render(260, mood))
                v.setTextViewText(R.id.streak, Streak.label(n))
                v.setTextViewText(R.id.today, L.f("%d chiusure oggi", Stats.today(ctx)))
                v.setTextViewText(R.id.saved, L.f("circa %s risparmiati", Stats.hours(Stats.minutesToday(ctx))))
                v.setOnClickPendingIntent(R.id.root, open(ctx))
                mgr.updateAppWidget(id, v)
            }
        } catch (e: Exception) {
        }
    }
}
