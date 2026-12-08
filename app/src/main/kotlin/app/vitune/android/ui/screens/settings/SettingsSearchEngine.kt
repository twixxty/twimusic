package app.vitune.android.ui.screens.settings

import java.text.Normalizer

/**
 * Ranked, typo-tolerant search over the settings.
 *
 * Every word of the query has to match something (title, description, section or a synonym); the
 * best match per word decides the score: exact title word > title prefix > title substring >
 * description/section matches > near-misses (one or two typos). Whole-phrase hits in the title get a
 * bonus, so "dark theme" lists settings that contain both words first.
 */
internal class SearchDoc(
    val index: Int,
    title: String,
    description: String?,
    category: String
) {
    val titleNorm = normalizeForSearch(title)
    val titleTokens = tokenize(titleNorm)
    val restTokens = tokenize(normalizeForSearch("${description.orEmpty()} $category"))
}

private val combiningMarks = Regex("\\p{Mn}+")
private val nonAlphanumeric = Regex("[^\\p{L}\\p{N}]+")

internal fun normalizeForSearch(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(combiningMarks, "")
        .replace(nonAlphanumeric, " ")
        .trim()

private fun tokenize(normalized: String): List<String> =
    if (normalized.isEmpty()) emptyList() else normalized.split(' ').filter { it.isNotEmpty() }

private val synonyms: Map<String, List<String>> = mapOf(
    "dark" to listOf("darkness", "amoled", "theme", "mode"),
    "amoled" to listOf("darkness", "black"),
    "black" to listOf("darkness", "amoled"),
    "light" to listOf("theme", "mode"),
    "theme" to listOf("style", "color", "mode", "darkness"),
    "colour" to listOf("color"),
    "colours" to listOf("color"),
    "color" to listOf("accent", "theme"),
    "accent" to listOf("color"),
    "sound" to listOf("audio", "equalizer", "volume", "bass"),
    "audio" to listOf("sound", "equalizer", "loudness", "normalization"),
    "volume" to listOf("loudness", "normalization", "gain", "boost"),
    "eq" to listOf("equalizer"),
    "bass" to listOf("boost", "equalizer"),
    "speed" to listOf("audio", "playback"),
    "cache" to listOf("storage", "size", "download"),
    "storage" to listOf("cache", "size"),
    "download" to listOf("cache"),
    "backup" to listOf("restore", "export", "database"),
    "restore" to listOf("backup", "import", "database"),
    "export" to listOf("backup"),
    "import" to listOf("restore"),
    "login" to listOf("account", "sign", "cookie"),
    "account" to listOf("login", "sign", "youtube"),
    "cover" to listOf("artwork", "thumbnail", "image"),
    "artwork" to listOf("cover", "thumbnail", "canvas"),
    "thumbnail" to listOf("cover", "artwork"),
    "background" to listOf("backdrop", "blur", "lava", "liquid"),
    "bg" to listOf("background"),
    "blur" to listOf("optimised", "optimized", "background"),
    "gpu" to listOf("blur", "optimised"),
    "optimized" to listOf("optimised"),
    "optimised" to listOf("optimized", "blur"),
    "privacy" to listOf("incognito", "history", "pause"),
    "private" to listOf("incognito"),
    "history" to listOf("pause", "search", "playback"),
    "battery" to listOf("optimization", "service", "background"),
    "notification" to listOf("service", "lifetime"),
    "pip" to listOf("picture"),
    "swipe" to listOf("gesture", "close", "remove"),
    "gesture" to listOf("swipe"),
    "lyric" to listOf("lyrics"),
    "translate" to listOf("translation"),
    "romanize" to listOf("romanization", "romanized"),
    "karaoke" to listOf("lyrics", "word"),
    "mini" to listOf("collapsed", "miniplayer"),
    "miniplayer" to listOf("collapsed", "player"),
    "nsfw" to listOf("explicit"),
    "adult" to listOf("explicit"),
    "language" to listOf("lang", "translation"),
    "lang" to listOf("language"),
    "font" to listOf("text", "typeface"),
    "icon" to listOf("symbols", "app"),
    "animation" to listOf("motion", "effect", "bounce"),
    "discord" to listOf("rich", "presence", "rpc"),
    "rpc" to listOf("discord", "presence"),
    "update" to listOf("version", "check"),
    "crossfade" to listOf("fade", "transition")
)

/** Levenshtein distance, giving up as soon as it is certainly above [limit]. */
private fun editDistance(a: String, b: String, limit: Int): Int {
    if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
    var previous = IntArray(b.length + 1) { it }
    var current = IntArray(b.length + 1)
    for (i in 1..a.length) {
        current[0] = i
        var rowMin = current[0]
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
            if (current[j] < rowMin) rowMin = current[j]
        }
        if (rowMin > limit) return limit + 1
        val swap = previous
        previous = current
        current = swap
    }
    return previous[b.length]
}

private fun matchWord(query: String, tokens: List<String>, exact: Int, prefix: Int, inside: Int, fuzzy: Int): Int {
    var best = 0
    for (token in tokens) {
        val score = when {
            token == query -> exact
            token.startsWith(query) -> prefix
            query.length >= 3 && token.contains(query) -> inside
            query.length >= 4 && token.length >= 4 -> {
                val limit = if (query.length >= 8) 2 else 1
                val whole = editDistance(query, token, limit)
                val head = if (token.length > query.length) {
                    editDistance(query, token.substring(0, query.length), limit)
                } else limit + 1
                if (whole <= limit || head <= limit) fuzzy else 0
            }
            else -> 0
        }
        if (score > best) best = score
    }
    return best
}

/** Score for one query word against one setting, 0 = no match. */
private fun scoreWord(word: String, doc: SearchDoc): Int {
    var best = maxOf(
        matchWord(word, doc.titleTokens, exact = 100, prefix = 80, inside = 55, fuzzy = 45),
        matchWord(word, doc.restTokens, exact = 40, prefix = 30, inside = 18, fuzzy = 15)
    )
    synonyms[word]?.forEach { alias ->
        val aliasScore = maxOf(
            matchWord(alias, doc.titleTokens, exact = 60, prefix = 48, inside = 30, fuzzy = 0),
            matchWord(alias, doc.restTokens, exact = 24, prefix = 18, inside = 10, fuzzy = 0)
        )
        if (aliasScore > best) best = aliasScore
    }
    return best
}

/** Returns the indices of matching documents, best first. */
internal fun searchSettings(query: String, docs: List<SearchDoc>): List<Int> {
    val normalizedQuery = normalizeForSearch(query)
    val words = tokenize(normalizedQuery)
    if (words.isEmpty()) return emptyList()

    return docs.mapNotNull { doc ->
        var total = 0
        for (word in words) {
            val score = scoreWord(word, doc)
            if (score == 0) return@mapNotNull null
            total += score
        }
        if (doc.titleNorm.contains(normalizedQuery)) total += 40
        if (doc.titleNorm.startsWith(normalizedQuery)) total += 20
        doc.index to total
    }.sortedWith(compareByDescending<Pair<Int, Int>> { it.second }.thenBy { it.first })
        .map { it.first }
}

/** True when two entries describe the same setting (most meaningful words shared). */
internal fun looksLikeSameSetting(a: String, b: String): Boolean {
    val ignored = setOf("the", "and", "for", "with", "when", "your", "use", "app", "show")
    fun words(text: String) = tokenize(normalizeForSearch(text))
        .filter { it.length >= 3 && it !in ignored }
        .map { it.removeSuffix("s") }
        .toSet()
    val first = words(a)
    val second = words(b)
    if (first.isEmpty() || second.isEmpty()) return false
    val shared = first.intersect(second).size
    return shared >= 2 && shared.toFloat() / minOf(first.size, second.size) >= 0.66f ||
        first == second
}
