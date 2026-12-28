package app.vitune.android.ui.screens.settings

import java.text.Normalizer
import kotlin.math.ceil

/**
 * Ranked, typo-tolerant search over the settings.
 *
 * Every meaningful word of the query is matched against title, curated keywords, description,
 * section heading, and synonyms. Best match per word decides the score:
 * exact title word > title prefix/stem > keyword match > description/section > near-miss typo.
 * Whole-phrase hits in the title get a bonus. Natural-language filler words are ignored for
 * multi-word queries, and if a long query has no exact all-word match, a partial-match fallback
 * surfaces the closest settings instead of an empty screen.
 */
internal class SearchDoc(
    val index: Int,
    title: String,
    description: String?,
    category: String,
    keywords: String = ""
) {
    val titleNorm = normalizeForSearch(title)
    val titleTokens = tokenize(titleNorm)
    val keywordTokens = tokenize(normalizeForSearch(keywords))
    val restTokens = tokenize(normalizeForSearch("${description.orEmpty()} $category"))
}

private val combiningMarks = Regex("\\p{Mn}+")
private val nonAlphanumeric = Regex("[^\\p{L}\\p{N}]+")

private val compoundReplacements: List<Pair<Regex, String>> = listOf(
    Regex("\\binfront\\b") to "in front",
    Regex("\\bminiplayer\\b") to "mini player",
    Regex("\\bseekbar\\b") to "seek bar",
    Regex("\\bnavbar\\b") to "nav bar",
    Regex("\\bsidebar\\b") to "side bar",
    Regex("\\blockscreen\\b") to "lock screen",
    Regex("\\bstatusbar\\b") to "status bar",
    Regex("\\blongpress\\b") to "long press",
    Regex("\\bautoplay\\b") to "auto play",
    Regex("\\bfullscreen\\b") to "full screen",
    Regex("\\bwordbyword\\b") to "word by word",
    Regex("\\bwi\\s+fi\\b") to "wifi",
    Regex("\\bpop\\s+up\\b") to "popup",
    Regex("\\btool\\s+tips?\\b") to "tooltip"
)

private val stopWords: Set<String> = setOf(
    "the", "a", "an", "of", "in", "on", "to", "for", "at", "by", "with", "from",
    "is", "are", "be", "and", "or", "that", "this", "it", "my", "your",
    "option", "options", "setting", "settings", "turn", "put", "get", "make"
)

internal fun normalizeForSearch(text: String): String {
    var normalized = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(combiningMarks, "")
        .replace(nonAlphanumeric, " ")
        .trim()
    for ((pattern, replacement) in compoundReplacements) {
        normalized = normalized.replace(pattern, replacement)
    }
    return normalized.replace(nonAlphanumeric, " ").trim()
}

private fun tokenize(normalized: String): List<String> =
    if (normalized.isEmpty()) emptyList() else normalized.split(' ').filter { it.isNotEmpty() }

private fun stemWord(word: String): String = when {
    word.length >= 6 && word.endsWith("ing") -> word.removeSuffix("ing")
    word.length >= 5 && word.endsWith("es") -> word.removeSuffix("es")
    word.length >= 4 && word.endsWith("ed") -> word.removeSuffix("ed")
    word.length >= 4 && word.endsWith("s") && !word.endsWith("ss") -> word.removeSuffix("s")
    else -> word
}

private val synonyms: Map<String, List<String>> = mapOf(
    "dark" to listOf("darkness", "amoled", "theme", "mode"),
    "amoled" to listOf("darkness", "black", "oled"),
    "oled" to listOf("amoled", "black", "darkness"),
    "black" to listOf("darkness", "amoled"),
    "light" to listOf("theme", "mode"),
    "theme" to listOf("style", "color", "mode", "darkness", "expressive", "classic"),
    "colour" to listOf("color"),
    "colours" to listOf("color"),
    "color" to listOf("accent", "theme", "palette", "material"),
    "palette" to listOf("color", "material", "theme"),
    "accent" to listOf("color"),
    "sound" to listOf("audio", "equalizer", "volume", "bass"),
    "audio" to listOf("sound", "equalizer", "loudness", "normalization"),
    "volume" to listOf("loudness", "normalization", "gain", "boost"),
    "eq" to listOf("equalizer"),
    "bass" to listOf("boost", "equalizer"),
    "speed" to listOf("audio", "playback", "fps", "scroll"),
    "cache" to listOf("storage", "size", "download", "preload"),
    "storage" to listOf("cache", "size"),
    "download" to listOf("cache"),
    "backup" to listOf("restore", "export", "database"),
    "restore" to listOf("backup", "import", "database"),
    "export" to listOf("backup"),
    "import" to listOf("restore"),
    "login" to listOf("account", "sign", "cookie"),
    "account" to listOf("login", "sign", "youtube"),
    "cover" to listOf("artwork", "thumbnail", "image", "canvas"),
    "artwork" to listOf("cover", "thumbnail", "canvas"),
    "thumbnail" to listOf("cover", "artwork"),
    "canvas" to listOf("animated", "artwork", "video", "bleed"),
    "video" to listOf("canvas", "animated"),
    "background" to listOf("backdrop", "blur", "lava", "liquid", "borderless", "classic"),
    "borderless" to listOf("classic", "background", "buttons"),
    "classic" to listOf("borderless", "background", "theme", "layout"),
    "bg" to listOf("background"),
    "blur" to listOf("optimised", "optimized", "background", "bleed", "reveal"),
    "gpu" to listOf("blur", "optimised", "optimized"),
    "optimized" to listOf("optimised"),
    "optimised" to listOf("optimized", "blur"),
    "privacy" to listOf("incognito", "history", "pause"),
    "private" to listOf("incognito"),
    "incognito" to listOf("private", "privacy", "history"),
    "history" to listOf("pause", "search", "playback"),
    "battery" to listOf("optimization", "service", "background"),
    "notification" to listOf("service", "lifetime"),
    "pip" to listOf("picture"),
    "swipe" to listOf("gesture", "close", "remove", "hide"),
    "gesture" to listOf("swipe", "drag"),
    "drag" to listOf("swipe", "handle", "gesture"),
    "handle" to listOf("pill", "top", "indicator", "bar"),
    "pill" to listOf("handle", "floating", "mini"),
    "lyric" to listOf("lyrics"),
    "lyrics" to listOf("lyric"),
    "translate" to listOf("translation"),
    "translation" to listOf("translate"),
    "romanize" to listOf("romanization", "romanized", "romaji"),
    "romanized" to listOf("romanization", "romaji", "japanese"),
    "romaji" to listOf("romanized", "romanization", "japanese"),
    "karaoke" to listOf("lyrics", "word", "synced"),
    "synced" to listOf("sync", "word", "karaoke"),
    "mini" to listOf("collapsed", "miniplayer", "player"),
    "player" to listOf("playback", "controls"),
    "nsfw" to listOf("explicit"),
    "adult" to listOf("explicit"),
    "explicit" to listOf("badge", "nsfw", "e", "adult"),
    "badge" to listOf("explicit", "icon", "label"),
    "icon" to listOf("badge", "symbols", "app", "image", "logo"),
    "icons" to listOf("badge", "symbols", "app", "icon"),
    "logo" to listOf("icon", "app"),
    "front" to listOf("next", "before", "title", "left", "inline"),
    "before" to listOf("front", "next", "title"),
    "name" to listOf("title", "song", "artist"),
    "title" to listOf("name", "header", "song"),
    "tooltip" to listOf("tooltips", "hint", "label", "hover", "accessibility"),
    "tooltips" to listOf("tooltip", "hint", "label", "hover", "accessibility"),
    "hint" to listOf("tooltip", "indicator", "label"),
    "hints" to listOf("tooltip", "indicator", "label"),
    "label" to listOf("tooltip", "badge", "title"),
    "labels" to listOf("tooltip", "badge", "title"),
    "hover" to listOf("tooltip", "accessibility"),
    "accessibility" to listOf("tooltip", "label", "contrast"),
    "language" to listOf("lang", "translation"),
    "lang" to listOf("language"),
    "font" to listOf("text", "typeface"),
    "animation" to listOf("motion", "effect", "bounce", "transition", "slide", "zoom"),
    "transition" to listOf("animation", "morph", "reveal", "slide"),
    "morph" to listOf("transition", "cover"),
    "slide" to listOf("animation", "opening", "glide"),
    "loop" to listOf("repeat", "bottom", "controls"),
    "repeat" to listOf("loop", "bottom", "controls"),
    "discord" to listOf("rich", "presence", "rpc"),
    "rpc" to listOf("discord", "presence"),
    "update" to listOf("version", "check"),
    "crossfade" to listOf("fade", "transition", "gapless"),
    "drawer" to listOf("sidebar", "navigation", "menu", "rail"),
    "sidebar" to listOf("drawer", "navigation", "rail"),
    "rail" to listOf("navigation", "drawer", "sidebar"),
    "nav" to listOf("navigation", "rail", "drawer", "menu"),
    "menu" to listOf("navigation", "drawer", "buttons", "bottom"),
    "grain" to listOf("film", "noise", "texture", "overlay"),
    "noise" to listOf("grain", "film"),
    "film" to listOf("grain", "noise", "overlay"),
    "texture" to listOf("grain", "film"),
    "scroll" to listOf("marquee", "auto", "overflow"),
    "marquee" to listOf("scroll", "auto", "overflow"),
    "corner" to listOf("radius", "roundness", "rounded"),
    "corners" to listOf("radius", "roundness", "rounded"),
    "radius" to listOf("corner", "roundness", "rounded"),
    "roundness" to listOf("corner", "radius", "rounded"),
    "floating" to listOf("pill", "mini", "player"),
    "seek" to listOf("seekbar", "progress", "scrubber", "wave"),
    "progress" to listOf("seek", "bar", "thickness"),
    "scrubber" to listOf("seek", "bar"),
    "thickness" to listOf("width", "size", "height"),
    "button" to listOf("buttons", "controls", "action"),
    "buttons" to listOf("button", "controls", "action"),
    "align" to listOf("alignment", "position", "left", "right", "center"),
    "alignment" to listOf("align", "position", "left", "right", "center"),
    "blacklist" to listOf("hide", "reset", "hidden"),
    "like" to listOf("favorite", "heart"),
    "favorite" to listOf("like", "heart"),
    "favourite" to listOf("like", "favorite", "heart"),
    "dim" to listOf("opacity", "fade", "dark", "bottom")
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
    val qStem = stemWord(query)
    var best = 0
    for (token in tokens) {
        val tStem = stemWord(token)
        val score = when {
            token == query -> exact
            qStem == tStem && qStem.length >= 3 -> (exact * 92) / 100
            token.startsWith(query) -> prefix
            token.length >= 5 && query.startsWith(token) -> (prefix * 85) / 100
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
        matchWord(word, doc.keywordTokens, exact = 72, prefix = 58, inside = 38, fuzzy = 30),
        matchWord(word, doc.restTokens, exact = 40, prefix = 30, inside = 18, fuzzy = 15)
    )
    val aliases = buildSet {
        synonyms[word]?.let(::addAll)
        val stem = stemWord(word)
        if (stem != word) synonyms[stem]?.let(::addAll)
    }
    for (alias in aliases) {
        val aliasScore = maxOf(
            matchWord(alias, doc.titleTokens, exact = 62, prefix = 48, inside = 32, fuzzy = 0),
            matchWord(alias, doc.keywordTokens, exact = 46, prefix = 36, inside = 24, fuzzy = 0),
            matchWord(alias, doc.restTokens, exact = 26, prefix = 19, inside = 12, fuzzy = 0)
        )
        if (aliasScore > best) best = aliasScore
    }
    return best
}

/** Returns the indices of matching documents, best first. */
internal fun searchSettings(query: String, docs: List<SearchDoc>): List<Int> {
    val normalizedQuery = normalizeForSearch(query)
    val rawWords = tokenize(normalizedQuery)
    if (rawWords.isEmpty()) return emptyList()

    val contentWords = rawWords.filter { it !in stopWords }
    val words = (if (contentWords.isNotEmpty()) contentWords else rawWords).distinct()

    val strictMatches = docs.mapNotNull { doc ->
        var total = 0
        for (word in words) {
            val score = scoreWord(word, doc)
            if (score == 0) return@mapNotNull null
            total += score
        }
        if (doc.titleNorm.contains(normalizedQuery)) total += 45
        if (doc.titleNorm.startsWith(normalizedQuery)) total += 25
        if (words.size > 1) {
            val joined = words.joinToString(" ")
            if (joined != normalizedQuery && doc.titleNorm.contains(joined)) total += 25
        }
        doc.index to total
    }

    if (strictMatches.isNotEmpty() || words.size < 3) {
        return strictMatches
            .sortedWith(compareByDescending<Pair<Int, Int>> { it.second }.thenBy { it.first })
            .map { it.first }
    }

    // Soft fallback for long natural-language queries: keep settings matching most query words.
    val minMatched = ceil(words.size * 0.6).toInt().coerceAtLeast(2)
    return docs.mapNotNull { doc ->
        var matched = 0
        var total = 0
        for (word in words) {
            val score = scoreWord(word, doc)
            if (score > 0) {
                matched++
                total += score
            }
        }
        if (matched < minMatched) return@mapNotNull null
        Triple(doc.index, matched, total)
    }.sortedWith(
        compareByDescending<Triple<Int, Int, Int>> { it.second }
            .thenByDescending { it.third }
            .thenBy { it.first }
    ).map { it.first }
}

/** True when two entries clearly refer to the exact same setting. */
internal fun looksLikeSameSetting(a: String, b: String): Boolean {
    val ignored = setOf("the", "and", "for", "with", "when", "your", "app", "in", "on", "of", "to")
    fun words(text: String) = tokenize(normalizeForSearch(text))
        .filter { it.length >= 2 && it !in ignored }
        .map { stemWord(it) }
        .toSet()
    val first = words(a)
    val second = words(b)
    if (first.isEmpty() || second.isEmpty()) return false
    if (first == second) return true
    val shared = first.intersect(second).size
    val union = first.union(second).size
    return shared >= 3 && shared.toFloat() / union >= 0.8f
}
