package it.muro.app

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * Lingue dell'app. I testi nel codice sono scritti in italiano: L.t("testo") li traduce
 * con le tabelle TrEn, TrEs, TrFr, TrDe. Se manca la traduzione si mostra il testo italiano.
 */
object L {
    val codes = listOf("it", "en", "es", "fr", "de")
    val names = mapOf(
        "it" to "Italiano", "en" to "English", "es" to "Español", "fr" to "Français", "de" to "Deutsch"
    )

    @Volatile
    var lang: String = "it"
        private set

    private fun device(): String {
        val l = Locale.getDefault().language
        return if (l in codes) l else "en"
    }

    /** Legge la lingua scelta (o quella del telefono) e la rende attiva. */
    fun init(c: Context) {
        val saved = Store.s(c, "lang", "")
        lang = if (saved in codes) saved else device()
    }

    fun set(c: Context, code: String) {
        if (code !in codes) return
        Store.setS(c, "lang", code)
        lang = code
    }

    /** Da usare in attachBaseContext: lingua e formati (data, ora) seguono la scelta. */
    fun wrap(base: Context): Context {
        init(base)
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(Locale(lang))
        return base.createConfigurationContext(cfg)
    }

    fun t(s: String): String {
        val m: Map<String, String> = when (lang) {
            "en" -> TrEn.m
            "es" -> TrEs.m
            "fr" -> TrFr.m
            "de" -> TrDe.m
            else -> return s
        }
        return m[s] ?: s
    }

    /** Testo con parti variabili: L.f("Ancora %s", x). Il modello e' quello italiano. */
    fun f(fmt: String, vararg a: Any?): String =
        try {
            String.format(Locale(lang), t(fmt), *a)
        } catch (e: Exception) {
            String.format(fmt, *a)
        }
}
