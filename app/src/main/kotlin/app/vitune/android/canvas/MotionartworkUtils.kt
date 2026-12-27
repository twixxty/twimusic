package app.vitune.android.canvas

import app.vitune.android.lyrics.LyricsUtils
import java.text.Normalizer
import java.util.Locale

private val COMBINING_DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
private val NON_ALNUM_SPACE_REGEX = Regex("[^a-z0-9\\s]")
private val MULTI_SPACE_REGEX = Regex("\\s+")
private val ARTIST_SPLIT_REGEX = Regex(
    "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
    RegexOption.IGNORE_CASE,
)

fun String.normalizeForComparison(): String {
    val decomposed = Normalizer.normalize(this, Normalizer.Form.NFD)
    val withoutDiacritics = COMBINING_DIACRITICS_REGEX.replace(decomposed, "")
    return withoutDiacritics.lowercase(Locale.ROOT)
        .replace(NON_ALNUM_SPACE_REGEX, " ")
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()
}

fun splitAndNormalizeArtists(raw: String): List<String> {
    return raw.split(ARTIST_SPLIT_REGEX)
        .map { it.normalizeForComparison() }
        .filter { it.isNotBlank() }
}

fun validateMotionartworkMatch(
    artwork: Motionartwork,
    requestedTitle: String,
    requestedArtist: String,
    requestedAlbum: String
): Boolean {
    val artist = artwork.artist
    val name = artwork.name
    val albumName = artwork.albumName

    val artistMatches = if (artist != null && requestedArtist.isNotBlank()) {
        val requestedList = splitAndNormalizeArtists(requestedArtist)
        val resultList = splitAndNormalizeArtists(artist)
        requestedList.isNotEmpty() && resultList.isNotEmpty() &&
            requestedList.any { req -> resultList.any { res -> res == req || res.contains(req) || req.contains(res) } }
    } else true

    val cleanReqTitle = LyricsUtils.cleanTitleForSearch(requestedTitle).normalizeForComparison()
    val cleanResName = name?.let { LyricsUtils.cleanTitleForSearch(it).normalizeForComparison() }

    val songMatches = if (cleanResName != null && cleanReqTitle.isNotBlank()) {
        cleanResName == cleanReqTitle ||
        cleanResName.contains(cleanReqTitle) ||
        cleanReqTitle.contains(cleanResName)
    } else true

    val albumMatches = if (albumName != null && requestedAlbum.isNotBlank()) {
        val normResAlbum = albumName.normalizeForComparison()
        val normReqAlbum = requestedAlbum.normalizeForComparison()
        normResAlbum == normReqAlbum || normResAlbum.contains(normReqAlbum) || normReqAlbum.contains(normResAlbum)
    } else false

    return (songMatches || albumMatches) && artistMatches
}
