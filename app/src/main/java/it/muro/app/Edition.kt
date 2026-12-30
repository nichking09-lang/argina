package it.muro.app

import android.content.Context

/**
 * Versione per il Play Store. Blocco delle app, ritardo di avvio, sblocchi rapidi, filtro adulti
 * sono gratuiti. Il blocco di feed, Reels e Shorts richiede Pro oppure un pass di 24 ore
 * ottenuto guardando una pubblicita'.
 */
object Edition {
    const val PUBLIC = true

    /** Falso durante i test: niente pubblicita' ne' Pro, tutte le funzioni sono libere. */
    val MONETIZATION: Boolean = BuildConfig.MONETIZATION
}

object Entitlements {
    fun isPro(c: Context): Boolean = !Edition.MONETIZATION || BuildConfig.UNLIMITED || Store.b(c, "pro")
    fun setPro(c: Context, v: Boolean) = Store.setB(c, "pro", v)

    fun dayPassUntil(c: Context): Long = Store.l(c, "daypass_until")
    fun dayPassActive(c: Context): Boolean = System.currentTimeMillis() < dayPassUntil(c)
    fun grantDayPass(c: Context) = Store.setL(c, "daypass_until", System.currentTimeMillis() + 24L * 3_600_000L)

    /** Il controllo di feed, Reels e Shorts e' acceso? */
    fun feedBlocking(c: Context): Boolean = !Edition.PUBLIC || isPro(c) || dayPassActive(c)
}
