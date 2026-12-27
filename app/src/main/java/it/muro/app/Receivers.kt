package it.muro.app

import android.app.admin.DeviceAdminReceiver
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService

class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        L.init(context)
        return L.t("Argina è attivo: disattivarlo richiede l'attesa di sblocco dentro l'app.")
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) {
        L.init(c)
        ClockGuard.check(c)
        Streak.update(c)
        Modes.set(c, Modes.get(c))
        Morning.schedule(c)
        Nudge.schedule(c)
        if (Gates.armed(c) && VpnService.prepare(c) == null) {
            DnsVpnService.start(c)
        }
    }
}
