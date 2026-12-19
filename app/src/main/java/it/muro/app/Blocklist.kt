package it.muro.app

import android.content.Context

object Blocklist {
    /** Parole che nel nome di un dominio indicano contenuti per adulti. */
    val adultWords = listOf(
        "porn", "xxx", "hentai", "xvideo", "xnxx", "xhamster", "redtube", "youporn",
        "brazzers", "chaturbate", "stripchat", "spankbang", "livejasmin", "camsoda",
        "bongacams", "onlyfans", "fansly", "motherless", "rule34", "nhentai", "tnaflix",
        "tube8", "xtube", "beeg", "eporner", "thumbzilla", "sexcam", "camgirl", "nsfw",
        "fapello", "porntrex", "xmovies", "youjizz"
    )

    private val adultTlds = listOf(".xxx", ".porn", ".sex", ".adult", ".sexy")

    private val adultDomains = listOf(
        "sex.com", "erome.com", "efukt.com", "heavy-r.com", "kink.com", "bangbros.com",
        "naughtyamerica.com", "realitykings.com", "fakehub.com", "mofos.com", "dorcel.com",
        "reddit-nsfw.com", "camwhores.tv", "sxyprn.com", "ixxx.com", "txxx.com"
    )

    val tiktok = listOf(
        "tiktok.com", "tiktokv.com", "tiktokcdn.com", "tiktokcdn-us.com", "musical.ly",
        "byteoversea.com", "ibytedtos.com", "muscdn.com", "tiktokw.us", "ttlivecdn.com"
    )
    val facebook = listOf("facebook.com", "fb.com", "fb.me")
    val instagram = listOf("instagram.com", "cdninstagram.com", "instagr.am", "igcdn.com")
    val youtube = listOf(
        "youtube.com", "youtu.be", "ytimg.com", "googlevideo.com",
        "youtube-nocookie.com", "yt3.ggpht.com", "youtubei.googleapis.com"
    )

    private fun inList(host: String, list: List<String>): Boolean =
        list.any { host == it || host.endsWith(".$it") }

    fun isAdultText(s: String): Boolean {
        val t = s.lowercase()
        return adultWords.any { t.contains(it) }
    }

    /** true = il dominio va bloccato. */
    fun blocked(c: Context, rawHost: String): Boolean {
        val h = rawHost.lowercase().trimEnd('.')
        if (h.isEmpty()) return false
        if (adultTlds.any { h.endsWith(it) }) return true
        if (inList(h, adultDomains)) return true
        if (adultWords.any { h.contains(it) }) return true
        return false
    }

    fun isSocialHost(h: String): Boolean =
        inList(h, tiktok) || inList(h, instagram) || inList(h, youtube)
}
