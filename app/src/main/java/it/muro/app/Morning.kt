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
        return s.replace("{n} giorni", if (n == 1) "1 giorno" else "{n} giorni").replace("{why}", reason(c)).replace("{n1}", (n + 1).toString()).replace("{n}", n.toString())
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
        val lessPi = PendingIntent.getBroadcast(c, 23, Intent(c, NudgeReceiver::class.java).putExtra("less", true), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val less = Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(c, R.drawable.ic_stat), L.t("Meno spesso"), lessPi).build()
        val n = Notification.Builder(c, CH)
            .addAction(less)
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

/** Notifiche di incoraggiamento: due al giorno (mattina e sera), con la serie in pericolo o persa. */
object Nudge {
    private const val CH = "muro_nudge"

    fun enabled(c: Context): Boolean = !Store.b(c, "nudge_off")

    private fun slot(c: Context, code: Int, h: Int, m: Int, slotId: Int) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val t = Calendar.getInstance()
        t.set(Calendar.HOUR_OF_DAY, h)
        t.set(Calendar.MINUTE, m)
        t.set(Calendar.SECOND, 0)
        t.set(Calendar.MILLISECOND, 0)
        if (t.timeInMillis <= System.currentTimeMillis() + 1000L) t.add(Calendar.DAY_OF_YEAR, 1)
        val i = Intent(c, NudgeReceiver::class.java)
        i.putExtra("slot", slotId)
        val fire = PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        try {
            if (enabled(c)) am.setAndAllowWhileIdle(AlarmManager.RTC, t.timeInMillis, fire) else am.cancel(fire)
        } catch (e: Exception) {
        }
    }

    fun schedule(c: Context) {
        slot(c, 21, 10, 30, 0)
        slot(c, 22, 20, 0, 1)
    }

    private fun pick(c: Context, a: Array<String>, salt: Int): String {
        val d = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        return a[Math.floorMod(d * 7 + salt, a.size)]
    }

    /** Titolo e testo, oppure null se oggi non serve disturbare. */
    fun build(c: Context, slotId: Int): Array<String>? {
        if (!Gates.armed(c)) return null
        val lost = Streak.lostRecoverable(c)
        if (lost > 0) {
            return arrayOf(L.t("La tua serie si è fermata"), L.f("Hai perso %d giorni di serie, ma i giorni fatti restano tuoi. Puoi recuperarli entro domani sera: apri Argina.", lost))
        }
        if (slotId == 1 && Calendar.getInstance().get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
            return arrayOf(L.t("La tua settimana è pronta"), L.t("Guarda quanti giorni puliti hai fatto e quanto tempo hai riconquistato."))
        }
        val n = Streak.current(c)
        if (slotId == 1 && n >= 1) {
            val why = Store.s(c, "why", "").trim()
            val risk = ArrayList<String>()
            risk.add(L.f("La tua serie di %d giorni è in gioco stasera. Non scrollare fino a mezzanotte.", n))
            risk.add(L.t("Ancora poche ore e anche oggi è tuo. Resisti."))
            risk.add(L.f("%d giorni di fila. Non buttarli per un video.", n))
            if (why.isNotEmpty()) {
                // il tuo motivo, con le tue parole, vale piu' di qualunque frase nostra
                risk.add(L.f("Ricordi perché hai iniziato? «%s»", if (why.length > 110) why.take(107) + "…" else why))
                risk.add(L.f("«%s» Resisti ancora stasera.", if (why.length > 90) why.take(87) + "…" else why))
            }
            val d = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
            val idx = if (why.isNotEmpty() && d % 2 == 0) 3 + (d / 2) % 2 else Math.floorMod(d * 7 + 1, 3)
            return arrayOf(L.t("Argi ci conta"), risk[idx])
        }
        val mot = arrayOf(
            L.t("Ogni minuto senza feed è un minuto tuo."),
            L.t("Oggi puoi fare qualcosa di meglio che scrollare. Cosa?"),
            L.t("Il tuo cervello ti ringrazia. Continua così."),
            L.t("Una giornata alla volta: oggi tocca a te."),
            L.t("Quando ti viene voglia di aprire un feed, respira. Passa.")
        )
        return arrayOf(if (n >= 1) L.f("Giorno %d con Argina", n) else L.t("Argina"), pick(c, mot, slotId))
    }

    fun show(c: Context, slotId: Int) {
        // al massimo una notifica al giorno
        val today = LocalDate.now().toEpochDay()
        if (Store.l(c, "nudge_last", -100L) == today) return
        val lost = Streak.lostRecoverable(c) > 0
        val week = slotId == 1 && Calendar.getInstance().get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
        if (!lost && !week) {
            if (slotId == 0) return
            if (Store.b(c, "nudge_rare") && today - Store.l(c, "nudge_last", -100L) < 3) return
        }
        val msg = build(c, slotId) ?: return
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CH, L.t("Incoraggiamenti"), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(c, 4, Intent(c, PanelActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, CH)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(msg[0])
            .setContentText(msg[1])
            .setStyle(Notification.BigTextStyle().bigText(msg[1]))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            nm.notify(2, n)
            Store.setL(c, "nudge_last", today)
        } catch (e: Exception) {
        }
    }
}

class NudgeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) {
        L.init(c)
        if (i?.getBooleanExtra("less", false) == true) {
            Store.setB(c, "nudge_rare", true)
            try {
                (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(2)
            } catch (e: Exception) {
            }
            return
        }
        if (!Nudge.enabled(c)) return
        Nudge.show(c, i?.getIntExtra("slot", 0) ?: 0)
        Nudge.schedule(c)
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
