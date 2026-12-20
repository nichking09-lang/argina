package it.muro.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.LocalDate
import java.util.Calendar

object Messages {
    /** Titolo del riquadro personale. */
    fun title(): String = L.t("Il tuo perché")

    fun reason(c: Context): String = Store.s(c, "goal", "").trim()

    private fun fill(s: String, c: Context, n: Int): String {
        val m = Stats.minutesToday(c)
        return s.replace("{why}", reason(c)).replace("{n1}", (n + 1).toString()).replace("{n}", n.toString())
            .replace("{left}", Math.max(1, 5 - n).toString()).replace("{c}", Stats.today(c).toString())
            .replace("{min}", m.toString()).replace("{t}", Stats.total(c).toString())
    }

    /** Frase del giorno di Argi: cambia ogni 3 ore, oppure toccando la mascotte. */
    fun bubble(c: Context): String {
        val pool = if (L.lang == "it") MsgPool.IT else MsgPool.EN
        val cal = java.util.Calendar.getInstance()
        val hr = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val armed = Gates.armed(c)
        val n = Streak.current(c)
        val list = ArrayList<String>(pool.generic)
        val time = when {
            hr in 5..11 -> pool.morning
            hr in 12..17 -> pool.afternoon
            hr in 18..22 -> pool.evening
            else -> pool.night
        }
        list.addAll(time)
        list.addAll(time)
        if (reason(c).isNotEmpty()) {
            list.addAll(pool.why)
            list.addAll(pool.why)
        }
        if (armed) {
            if (n == 0) {
                list.addAll(pool.worried)
                list.addAll(pool.worried)
            } else {
                list.addAll(pool.streak)
                if (n in 1..2) list.addAll(pool.start)
                if (n in 3..4) list.addAll(pool.near)
                if (n >= 5) {
                    list.addAll(pool.fire)
                    list.addAll(pool.fire)
                }
            }
            if (Stats.today(c) >= 1) list.addAll(pool.stats)
        }
        val seed = cal.get(java.util.Calendar.DAY_OF_YEAR) * 97L + hr / 3 + Store.l(c, "msg_bump") * 7L
        val i = Math.floorMod(seed, list.size.toLong()).toInt()
        return fill(list[i], c, n)
    }

    fun bump(c: Context) {
        Store.setL(c, "msg_bump", Store.l(c, "msg_bump") + 1)
    }

    /** La frase che hai scritto tu; se e' vuota, un invito a scriverla. */
    fun today(c: Context): String {
        val r = reason(c)
        return if (r.isEmpty()) L.t("Scrivi qui perché vuoi usare meno il telefono. Lo rivedrai ogni mattina.") else r
    }
}

object Morning {
    private const val CH = "muro_morning"

    fun enabled(c: Context): Boolean = Store.b(c, "morning_on")

    fun cancel(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val fire = PendingIntent.getBroadcast(
            c, 1, Intent(c, MorningReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            am.cancel(fire)
        } catch (e: Exception) {
        }
    }

    fun schedule(c: Context) {
        if (!enabled(c)) return
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val h = Store.i(c, "wake_h", 7)
        val m = Store.i(c, "wake_m", 30)
        val t = Calendar.getInstance()
        t.set(Calendar.HOUR_OF_DAY, h)
        t.set(Calendar.MINUTE, m)
        t.set(Calendar.SECOND, 0)
        t.set(Calendar.MILLISECOND, 0)
        if (t.timeInMillis <= System.currentTimeMillis() + 1000L) t.add(Calendar.DAY_OF_YEAR, 1)

        val fire = PendingIntent.getBroadcast(
            c, 1, Intent(c, MorningReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val show = PendingIntent.getActivity(
            c, 2, Intent(c, PanelActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(t.timeInMillis, show), fire)
        } catch (e: Exception) {
            // meglio niente che crashare
        }
    }

    fun notifyNow(c: Context) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CH, L.t("Promemoria del mattino"), NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val msg = Messages.today(c)
        val open = PendingIntent.getActivity(
            c, 3, Intent(c, PanelActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(c, CH)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(Messages.title())
            .setContentText(msg)
            .setStyle(Notification.BigTextStyle().bigText(msg))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            nm.notify(1, n)
        } catch (e: Exception) {
        }
    }
}

class MorningReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) {
        L.init(c)
        if (!Morning.enabled(c)) return
        Morning.notifyNow(c)
        Morning.schedule(c)
    }
}
