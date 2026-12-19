package it.muro.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Due modi di usare Muro:
 *  - "launcher": Muro e' la schermata Home (orologio, preferiti, elenco app) e applica i blocchi;
 *  - "blocks": si continua a usare la propria Home; Muro applica solo i blocchi, i ritardi e i feed.
 */
object Modes {
    const val LAUNCHER = "launcher"
    const val BLOCKS = "blocks"

    fun get(c: Context): String = Store.s(c, "mode", BLOCKS).let { if (it == LAUNCHER) LAUNCHER else BLOCKS }

    fun blocksOnly(c: Context): Boolean = get(c) == BLOCKS

    fun set(c: Context, mode: String) {
        val m = if (mode == LAUNCHER) LAUNCHER else BLOCKS
        Store.setS(c, "mode", m)
        try {
            c.packageManager.setComponentEnabledSetting(
                ComponentName(c.packageName, "it.muro.app.HomeAlias"),
                if (m == LAUNCHER) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        } catch (e: Exception) {
        }
    }
}
