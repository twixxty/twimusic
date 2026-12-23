/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package app.vitune.android.lyrics

object LyricsProviderRegistry {
    private val providerMap = mapOf(
        "Musixmatch" to MusixmatchLyricsProvider,
        "YouLyPlus" to YouLyPlusLyricsProvider,
        "Paxsenix" to PaxsenixLyricsProvider,
        "BetterLyrics" to BetterLyricsProvider,
        "LrcLib" to LrcLibLyricsProvider,
        "KuGou" to KuGouLyricsProvider,
        "Unison" to UnisonLyricsProvider,
        "BiniLyrics" to BiniLyricsProvider,
        "Spotify" to SpotifyLyricsProvider,
        "LrcRed" to LrcRedLyricsProvider,
        "lrc.red" to LrcRedLyricsProvider,
        "YouTubeSubtitle" to YouTubeSubtitleLyricsProvider,
        "YouTube" to YouTubeLyricsProvider,
        "YouTubeMusic" to YouTubeLyricsProvider,
        "LyricsPlus" to LyricsPlusProvider,
        "Zemer" to ZemerLyricsProvider,
    )

    val providerNames = listOf(
        "BetterLyrics",
        "LrcRed",
        "Paxsenix",
        "YouLyPlus",
        "Unison",
        "BiniLyrics",
        "Musixmatch",
        "LrcLib",
        "KuGou",
        "Spotify",
        "YouTubeSubtitle",
        "YouTube",
        "LyricsPlus",
        "Zemer",
    )

    fun getProviderByName(name: String): LyricsProvider? = providerMap[name]

    fun getProviderName(provider: LyricsProvider): String? =
        providerMap.entries.find { it.value == provider }?.key

    fun deserializeProviderOrder(orderString: String): List<String> {
        if (orderString.isBlank() || orderString.startsWith("Musixmatch,YouLyPlus") || orderString.startsWith("BetterLyrics,Paxsenix")) {
            return getDefaultProviderOrder()
        }
        val saved = orderString.split(",").map { it.trim() }.filter { it in providerNames }
        return saved + getDefaultProviderOrder().filter { it !in saved }
    }

    fun serializeProviderOrder(providers: List<String>): String {
        return providers.filter { it in providerNames }.joinToString(",")
    }

    // Order taken from Mochy Music's default provider list
    fun getDefaultProviderOrder(): List<String> = listOf(
        "BetterLyrics",
        "Unison",
        "YouLyPlus",
        "Paxsenix",
        "LrcRed",
        "BiniLyrics",
        "Musixmatch",
        "Spotify",
        "LrcLib",
        "YouTubeSubtitle",
        "YouTube",
        "KuGou",
        "LyricsPlus",
        "Zemer",
    )

    fun getOrderedProviders(orderString: String): List<LyricsProvider> {
        val order = deserializeProviderOrder(orderString)
        val seen = mutableSetOf<LyricsProvider>()
        return order.mapNotNull { getProviderByName(it) }.filter { seen.add(it) }
    }
}
