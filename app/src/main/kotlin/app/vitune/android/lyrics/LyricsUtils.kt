/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package app.vitune.android.lyrics

import android.text.format.DateUtils
import android.util.LruCache
import app.vitune.providers.translate.Translate
import app.vitune.providers.translate.models.Language
import app.vitune.providers.translate.requests.translate
import com.atilika.kuromoji.ipadic.Tokenizer
import com.github.promeg.pinyinhelper.Pinyin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

val LINE_REGEX = "((\\[\\d\\d:\\d\\d\\.\\d{2,3}\\] ?)+)(.*)".toRegex()
val TIME_REGEX = "\\[(\\d\\d):(\\d\\d)\\.(\\d{2,3})\\]".toRegex()

// Regex for rich sync format: [MM:SS.mm]<MM:SS.mm> word <MM:SS.mm> word ...
private val RICH_SYNC_LINE_REGEX = "\\[(\\d{1,2}):(\\d{2})\\.(\\d{2,3})\\](.*)".toRegex()
private val RICH_SYNC_WORD_REGEX = "<(\\d{1,2}):(\\d{2})\\.(\\d{2,3})>([^<]+)".toRegex()

// Regex for Paxsenix v1/v2/bg format
// [00:00.000]v1: <00:00.000>I <00:00.154>promise...
// [bg: <02:18.078>Yeah<02:19.341>]
private val PAXSENIX_AGENT_LINE_REGEX = "\\[(\\d{1,2}):(\\d{2})\\.(\\d{2,3})\\](v\\d+):\\s*(.*)".toRegex()
private val PAXSENIX_BG_LINE_REGEX = "^\\[bg:\\s*(.*)\\]$".toRegex()

// Regex for agent and background markers (existing format)
private val AGENT_REGEX = "\\{agent:([^}]+)\\}".toRegex()
private val BACKGROUND_REGEX = "^\\{bg\\}".toRegex()
private val TRANSLATION_REGEX = "\\{tr:([^}]+)\\}".toRegex()
private val ROMAN_REGEX = "\\{roman:([^}]+)\\}".toRegex()
private val METADATA_PROVIDER_REGEX = "^\\[x-provider:([^\\]]+)\\]$".toRegex(RegexOption.MULTILINE)
private val METADATA_WRITERS_REGEX = "^\\[x-writers:([^\\]]+)\\]$".toRegex(RegexOption.MULTILINE)
private val INLINE_META_LINE_REGEX = "^\\[(?:x-provider|x-writers):[^\\]]*\\]$".toRegex()

data class LyricsCredits(
    val provider: String? = null,
    val writers: String? = null,
)

@Suppress("RegExpRedundantEscape")
object LyricsUtils {
    private val ROMANIZATION_LANGUAGES = listOf(
        "Japanese", "Korean", "Chinese", "Hindi",
        "Russian", "Ukrainian", "Serbian", "Bulgarian",
        "Belarusian", "Kyrgyz", "Macedonian"
    )
    private val PUNJABI_REGEX = Regex("[\\u0A00-\\u0A7F]")
    private val TITLE_BRACKETS_REGEX = Regex("\\s*[(\\[].*?[)\\]]")
    private val BG_TAG_REGEX = Regex("\\{bg\\}")
    private val LEADING_TIMESTAMP_REGEX = Regex("^\\[\\d\\d:\\d\\d\\.\\d{2,3}\\]")
    private val LEADING_AGENT_REGEX = Regex("^\\{agent:[^}]+\\}")
    private val LEADING_BG_REGEX = Regex("^\\{bg\\}")
    private val LEADING_ROMAN_REGEX = Regex("^\\{roman:[^}]+\\}")
    private val LEADING_TR_REGEX = Regex("^\\{tr:[^}]+\\}")
    private val LEADING_BG_BLOCK_REGEX = Regex("^\\[bg:.*\\]")
    private val LEADING_VOICE_REGEX = Regex("^v\\d+:")
    private val ASCII_PUNCT_SPACE_REGEX = Regex("\\s+([,.!?;:])")
    private val CJK_PUNCT_SPACE_REGEX = Regex("\\s+([，。！？；：、（）《》〈〉【】『』「」])")

    fun cleanTitleForSearch(title: String): String {
        return title.replace(TITLE_BRACKETS_REGEX, "").trim()
    }

    fun extractMetadata(lyrics: String): LyricsCredits {
        val provider = METADATA_PROVIDER_REGEX.find(lyrics)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
        val writers = METADATA_WRITERS_REGEX.find(lyrics)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
        return LyricsCredits(provider = provider, writers = writers)
    }

    fun stripMetadataTags(lyrics: String): String =
        lyrics.lines()
            .filterNot { INLINE_META_LINE_REGEX.matches(it.trim()) }
            .joinToString("\n")
            .replace(ROMAN_REGEX, "")
            .replace(TRANSLATION_REGEX, "")
            .replace(AGENT_REGEX, "")
            .replace(BG_TAG_REGEX, "")
            .trim()

    fun filterLyricsCreditLines(lyrics: String): String {
        return lyrics.lines().filter { line ->
            val trimmed = line.trim()
            if (INLINE_META_LINE_REGEX.matches(trimmed)) return@filter true

            // Strip leading bracketed/braced content, version tags, and timestamps
            // Handles [00:00.00], {agent:v1}, {bg}, [bg: ...], v1: etc.
            var textContent = trimmed

            // Repeatedly strip prefixes while they match common patterns
            var stripping = true
            while (stripping) {
                val prevLength = textContent.length
                textContent = textContent
                    .replaceFirst(LEADING_TIMESTAMP_REGEX, "")
                    .replaceFirst(LEADING_AGENT_REGEX, "")
                    .replaceFirst(LEADING_BG_REGEX, "")
                    .replaceFirst(LEADING_ROMAN_REGEX, "")
                    .replaceFirst(LEADING_TR_REGEX, "")
                    .replaceFirst(LEADING_BG_BLOCK_REGEX, "")
                    .replaceFirst(LEADING_VOICE_REGEX, "")
                    .trim()
                stripping = textContent.length < prevLength
            }

            val lowerText = textContent.lowercase(Locale.getDefault())
            
            val isCredit = lowerText.startsWith("synced by") ||
                    lowerText.startsWith("lyrics by") ||
                    lowerText.startsWith("music by") ||
                    lowerText.startsWith("arranged by") ||
                    (lowerText.startsWith("[") && lowerText.endsWith("]") && lowerText.length < 40 && lowerText.contains("synced by"))
            
            !isCredit
        }.joinToString("\n")
    }

    private val INSTRUMENTAL_PATTERNS: List<Regex> = listOf(
        Regex("^(?:此歌曲为没有填词的)?纯音乐[，,。.!！\\s]*(?:请欣赏|敬请欣赏)?[。.!！\\s]*$"),
        Regex("^纯伴奏[，,。.!！\\s]*(?:请欣赏)?[。.!！\\s]*$"),
        Regex("^(?:暂无|没有)歌词[。.!！\\s]*$"),
        Regex("^pure\\s+music[,\\s]*(?:please\\s+enjoy)?[.!\\s]*$", RegexOption.IGNORE_CASE),
        Regex("^\\[?\\s*(?:instrumental(?:\\s+(?:track|music|only|version))?|music\\s+only|no\\s+lyrics(?:\\s+available)?)\\s*\\]?[.!\\s]*$", RegexOption.IGNORE_CASE),
        Regex("^(?:chun\\s*yin\\s*(?:le|yue)[,\\s]*qing\\s*xin\\s*shang|mei\\s*you\\s*ge\\s*ci)[.!\\s]*$", RegexOption.IGNORE_CASE),
        Regex("^(?:インストゥルメンタル|歌詞なし|歌詞はありません)[。.!！\\s]*$"),
        Regex("^(?:연주곡|가사\\s*없음)[.!\\s]*$"),
        Regex("^[♪♫♩♬\\s\\-—–·•.]+$")
    )

    /**
     * Returns true when every meaningful lyric line is an instrumental/placeholder notice
     * (e.g. KuGou's "纯音乐，请欣赏" / "Pure music, please enjoy") rather than actual lyrics.
     */
    fun isInstrumentalPlaceholder(lyrics: String): Boolean {
        if (lyrics.isBlank()) return true
        var sawContentLine = false
        for (rawLine in lyrics.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || INLINE_META_LINE_REGEX.matches(trimmed)) continue
            var text = trimmed
            var stripping = true
            while (stripping) {
                val prev = text.length
                text = text
                    .replaceFirst(LEADING_TIMESTAMP_REGEX, "")
                    .replaceFirst(LEADING_AGENT_REGEX, "")
                    .replaceFirst(LEADING_BG_REGEX, "")
                    .replaceFirst(LEADING_ROMAN_REGEX, "")
                    .replaceFirst(LEADING_TR_REGEX, "")
                    .replaceFirst(LEADING_BG_BLOCK_REGEX, "")
                    .replaceFirst(LEADING_VOICE_REGEX, "")
                    .trim()
                stripping = text.length < prev
            }
            text = text
                .replace(Regex("<[^>]+>"), "")
                .replace(ROMAN_REGEX, "")
                .replace(TRANSLATION_REGEX, "")
                .replace(AGENT_REGEX, "")
                .replace(BG_TAG_REGEX, "")
                .trim()
            if (text.isEmpty()) continue
            sawContentLine = true
            val isPlaceholder = INSTRUMENTAL_PATTERNS.any { it.matches(text) }
            if (!isPlaceholder) return false
        }
        return true
    }

    private val KANA_ROMAJI_MAP: Map<String, String> = mapOf(
        // Digraphs (Yōon - combinations like kya, sho)
        "キャ" to "kya", "キュ" to "kyu", "キョ" to "kyo",
        "シャ" to "sha", "シュ" to "shu", "ショ" to "sho",
        "チャ" to "cha", "チュ" to "chu", "チョ" to "cho",
        "ニャ" to "nya", "ニュ" to "nyu", "ニョ" to "nyo",
        "ヒャ" to "hya", "ヒュ" to "hyu", "ヒョ" to "hyo",
        "ミャ" to "mya", "ミュ" to "myu", "ミョ" to "myo",
        "リャ" to "rya", "リュ" to "ryu", "リョ" to "ryo",
        "ギャ" to "gya", "ギュ" to "gyu", "ギョ" to "gyo",
        "ジャ" to "ja", "ジュ" to "ju", "ジョ" to "jo",
        "ヂャ" to "ja", "ヂュ" to "ju", "ヂョ" to "jo",
        "ビャ" to "bya", "ビュ" to "byu", "ビョ" to "byo",
        "ピャ" to "pya", "ピュ" to "pyu", "ピョ" to "pyo",
        // Basic Katakana Characters
        "ア" to "a", "イ" to "i", "ウ" to "u", "エ" to "e", "オ" to "o",
        "カ" to "ka", "キ" to "ki", "ク" to "ku", "ケ" to "ke", "コ" to "ko",
        "サ" to "sa", "シ" to "shi", "ス" to "su", "セ" to "se", "ソ" to "so",
        "タ" to "ta", "チ" to "chi", "ツ" to "tsu", "テ" to "te", "ト" to "to",
        "ナ" to "na", "ニ" to "ni", "ヌ" to "nu", "ネ" to "ne", "ノ" to "no",
        "ハ" to "ha", "ヒ" to "hi", "フ" to "fu", "ヘ" to "he", "ホ" to "ho",
        "マ" to "ma", "ミ" to "mi", "ム" to "mu", "メ" to "me", "モ" to "mo",
        "ヤ" to "ya", "ユ" to "yu", "ヨ" to "yo",
        "ラ" to "ra", "リ" to "ri", "ル" to "ru", "レ" to "re", "ロ" to "ro",
        "ワ" to "wa", "ヲ" to "o", "ン" to "n",
        // Dakuten (voiced consonants)
        "ガ" to "ga", "ギ" to "gi", "グ" to "gu", "ゲ" to "ge", "ゴ" to "go",
        "ザ" to "za", "ジ" to "ji", "ズ" to "zu", "ゼ" to "ze", "ゾ" to "zo",
        "ダ" to "da", "ヂ" to "ji", "ヅ" to "zu", "デ" to "de", "ド" to "do",
        // Handakuten (p-sounds for 'h' group)
        "バ" to "ba", "ビ" to "bi", "ブ" to "bu", "ベ" to "be", "ボ" to "bo",
        "パ" to "pa", "ピ" to "pi", "プ" to "pu", "ペ" to "pe", "ポ" to "po",
        // Chōonpu (long vowel mark)
        "ー" to ""
    )

    private val HANGUL_ROMAJA_MAP: Map<String, Map<String, String>> = mapOf(
        "cho" to mapOf(
            "ᄀ" to "g", "ᄁ" to "kk", "ᄂ" to "n", "ᄃ" to "d",
            "ᄄ" to "tt", "ᄅ" to "r", "ᄆ" to "m", "ᄇ" to "b",
            "ᄈ" to "pp", "ᄉ" to "s", "ᄊ" to "ss", "ᄋ" to "",
            "ᄌ" to "j", "ᄍ" to "jj", "ᄎ" to "ch", "ᄏ" to "k",
            "ᄐ" to "t", "ᄑ" to "p", "ᄒ" to "h"
        ),
        "jung" to mapOf(
            "ᅡ" to "a", "ᅢ" to "ae", "ᅣ" to "ya", "ᅤ" to "yae",
            "ᅥ" to "eo", "ᅦ" to "e", "ᅧ" to "yeo", "ᅨ" to "ye",
            "ᅩ" to "o", "ᅪ" to "wa", "ᅫ" to "wae", "ᅬ" to "oe",
            "ᅭ" to "yo", "ᅮ" to "u", "ᅯ" to "wo", "ᅰ" to "we",
            "ᅱ" to "wi", "ᅲ" to "yu", "ᅳ" to "eu", "ᅴ" to "eui",
            "ᅵ" to "i"
        ),
        "jong" to mapOf(
            "ᆨ" to "k", "ᆨᄋ" to "g", "ᆨᄂ" to "ngn", "ᆨᄅ" to "ngn", "ᆨᄆ" to "ngm", "ᆨᄒ" to "kh",
            "ᆩ" to "kk", "ᆩᄋ" to "kg", "ᆩᄂ" to "ngn", "ᆩᄅ" to "ngn", "ᆩᄆ" to "ngm", "ᆩᄒ" to "kh",
            "ᆪ" to "k", "ᆪᄋ" to "ks", "ᆪᄂ" to "ngn", "ᆪᄅ" to "ngn", "ᆪᄆ" to "ngm", "ᆪᄒ" to "kch",
            "ᆫ" to "n", "ᆫᄅ" to "ll", "ᆬ" to "n", "ᆬᄋ" to "nj", "ᆬᄂ" to "nn", "ᆬᄅ" to "nn",
            "ᆬᄆ" to "nm", "ᆬㅎ" to "nch", "ᆭ" to "n", "ᆭᄋ" to "nh", "ᆭᄅ" to "nn", "ᆮ" to "t",
            "ᆮᄋ" to "d", "ᆮᄂ" to "nn", "ᆮᄅ" to "nn", "ᆮᄆ" to "nm", "ᆮᄒ" to "th", "ᆯ" to "l",
            "ᆯᄋ" to "r", "ᆯᄂ" to "ll", "ᆯᄅ" to "ll", "ᆰ" to "k", "ᆰᄋ" to "lg", "ᆰᄂ" to "ngn",
            "ᆰᄅ" to "ngn", "ᆰᄆ" to "ngm", "ᆰᄒ" to "lkh", "ᆱ" to "m", "ᆱᄋ" to "lm", "ᆱᄂ" to "mn",
            "ᆱᄅ" to "mn", "ᆱᄆ" to "mm", "ᆱᄒ" to "lmh", "ᆲ" to "p", "ᆲᄋ" to "lb", "ᆲᄂ" to "mn",
            "ᆲᄅ" to "mn", "ᆲᄆ" to "mm", "ᆲᄒ" to "lph", "ᆳ" to "t", "ᆳᄋ" to "ls", "ᆳᄂ" to "nn",
            "ᆳᄅ" to "nn", "ᆳᄆ" to "nm", "ᆳᄒ" to "lsh", "ᆴ" to "t", "ᆴᄋ" to "lt", "ᆴᄂ" to "nn",
            "ᆴᄅ" to "nn", "ᆴᄆ" to "nm", "ᆴᄒ" to "lth", "ᆵ" to "p", "ᆵᄋ" to "lp", "ᆵᄂ" to "mn",
            "ᆵᄅ" to "mn", "ᆵᄆ" to "mm", "ᆵᄒ" to "lph", "ᆶ" to "l", "ᆶᄋ" to "lh", "ᆶᄂ" to "ll",
            "ᆶᄅ" to "ll", "ᆶᄆ" to "lm", "ᆶᄒ" to "lh", "ᆷ" to "m", "ᆷᄅ" to "mn", "ᆸ" to "p",
            "ᆸᄋ" to "b", "ᆸᄂ" to "mn", "ᆸᄅ" to "mn", "ᆸᄆ" to "mm", "ᆸᄒ" to "ph", "ᆹ" to "p",
            "ᆹᄋ" to "ps", "ᆹᄂ" to "mn", "ᆹᄅ" to "mn", "ᆹᄆ" to "mm", "ᆹᄒ" to "psh", "ᆺ" to "t",
            "ᆺᄋ" to "s", "ᆺᄂ" to "nn", "ᆺᄅ" to "nn", "ᆺᄆ" to "nm", "ᆺᄒ" to "sh", "ᆻ" to "t",
            "ᆻᄋ" to "ss", "ᆻᄂ" to "tn", "ᆻᄅ" to "tn", "ᆻᄆ" to "nm", "ᆻᄒ" to "th", "ᆼ" to "ng",
            "ᆽ" to "t", "ᆽᄋ" to "j", "ᆽᄂ" to "nn", "ᆽᄅ" to "nn", "ᆽᄆ" to "nm", "ᆽᄒ" to "ch",
            "ᆾ" to "t", "ᆾᄋ" to "ch", "ᆾᄂ" to "nn", "ᆾᄅ" to "nn", "ᆾᄆ" to "nm", "ᆾᄒ" to "ch",
            "ᆿ" to "k", "ᆿᄋ" to "k", "ᆿᄂ" to "ngn", "ᆿᄅ" to "ngn", "ᆿᄆ" to "ngm", "ᆿᄒ" to "kh",
            "ᇀ" to "t", "ᇀᄋ" to "t", "ᇀᄂ" to "nn", "ᇀᄅ" to "nn", "ᇀᄆ" to "nm", "ᇀᄒ" to "th",
            "ᇁ" to "p", "ᇁᄋ" to "p", "ᇁᄂ" to "mn", "ᇁᄅ" to "mn", "ᇁᄆ" to "mm", "ᇁᄒ" to "ph",
            "ᇂ" to "t", "ᇂᄋ" to "h", "ᇂᄂ" to "nn", "ᇂᄅ" to "nn", "ᇂᄆ" to "mm", "ᇂᄒ" to "t",
            "ᇂᄀ" to "k"
        )
    )

    private val DEVANAGARI_ROMAJI_MAP: Map<String, String> = mapOf(
        "अ" to "a", "आ" to "aa", "इ" to "i", "ई" to "ee", "उ" to "u", "ऊ" to "oo",
        "ऋ" to "ri", "ए" to "e", "ऐ" to "ai", "ओ" to "o", "औ" to "au",
        "क" to "k", "ख" to "kh", "ग" to "g", "घ" to "gh", "ङ" to "ng",
        "च" to "ch", "छ" to "chh", "ज" to "j", "झ" to "jh", "ञ" to "ny",
        "ट" to "t", "ठ" to "th", "ड" to "d", "ढ" to "dh", "ण" to "n",
        "त" to "t", "थ" to "th", "द" to "d", "ध" to "dh", "न" to "n",
        "प" to "p", "फ" to "ph", "ब" to "b", "भ" to "bh", "म" to "m",
        "य" to "y", "र" to "r", "ल" to "l", "व" to "v",
        "श" to "sh", "ष" to "sh", "स" to "s", "ह" to "h",
        "क्ष" to "ksh", "त्र" to "tr", "ज्ञ" to "gy", "श्र" to "shr",
        "ा" to "aa", "ि" to "i", "ी" to "ee", "ु" to "u", "ू" to "oo",
        "ृ" to "ri", "े" to "e", "ै" to "ai", "ो" to "o", "ौ" to "au",
        "ं" to "n", "ः" to "h", "ँ" to "n", "़" to "", "्" to "",
        "०" to "0", "१" to "1", "२" to "2", "३" to "3", "४" to "4",
        "५" to "5", "६" to "6", "७" to "7", "८" to "8", "९" to "9",
        "ॐ" to "Om", "ऽ" to "",
        "क़" to "q", "ख़" to "kh", "ग़" to "g", "ज़" to "z", "ड़" to "r", "ढ़" to "rh", "फ़" to "f", "य़" to "y",
        // Decomposed characters with Nukta
        "क\u093C" to "q", "ख\u093C" to "kh", "ग\u093C" to "g", "ज\u093C" to "z", "ड\u093C" to "r", "ढ\u093C" to "rh", "फ\u093C" to "f", "य\u093C" to "y"
    )

    private val GURMUKHI_ROMAJI_MAP: Map<String, String> = mapOf(
        "ੳ" to "o", "ਅ" to "a", "ੲ" to "e", "ਸ" to "s", "ਹ" to "h",
        "ਕ" to "k", "ਖ" to "kh", "ਗ" to "g", "ਘ" to "gh", "ਙ" to "ng",
        "ਚ" to "ch", "ਛ" to "chh", "ਜ" to "j", "ਝ" to "jh", "ਞ" to "ny",
        "ਟ" to "t", "ਠ" to "th", "ਡ" to "d", "ਢ" to "dh", "ਣ" to "n",
        "ਤ" to "t", "ਥ" to "th", "ਦ" to "d", "ਧ" to "dh", "ਨ" to "n",
        "ਪ" to "p", "ਫ" to "ph", "ਬ" to "b", "ਭ" to "bh", "ਮ" to "m",
        "ਯ" to "y", "ਰ" to "r", "ਲ" to "l", "ਵ" to "v", "ੜ" to "r",
        "ਸ਼" to "sh", "ਖ਼" to "kh", "ਗ਼" to "g", "ਜ਼" to "z", "ਫ਼" to "f", "ਲ਼" to "l",
        "ਾ" to "aa", "ਿ" to "i", "ੀ" to "ee", "ੁ" to "u", "ੂ" to "oo",
        "ੇ" to "e", "ੈ" to "ai", "ੋ" to "o", "ੌ" to "au",
        "ੰ" to "n", "ਂ" to "n", "ੱ" to "", "੍" to "", "਼" to "",
        "ੴ" to "Ek Onkar",
        "੦" to "0", "੧" to "1", "੨" to "2", "੩" to "3", "੪" to "4",
        "੫" to "5", "੬" to "6", "੭" to "7", "੮" to "8", "੯" to "9"
    )

    private val GENERAL_CYRILLIC_ROMAJI_MAP: Map<String, String> = mapOf(
        "А" to "A", "Б" to "B", "В" to "V", "Г" to "G", "Ґ" to "G", "Д" to "D",
        "Ѓ" to "Ǵ", "Ђ" to "Đ", "Е" to "E", "Ё" to "Yo", "Є" to "Ye", "Ж" to "Zh",
        "З" to "Z", "Ѕ" to "Dz", "И" to "I", "І" to "I", "Ї" to "Yi", "Й" to "Y",
        "Ј" to "Y", "К" to "K", "Л" to "L", "Љ" to "Ly", "М" to "M", "Н" to "N",
        "Њ" to "Ny", "О" to "O", "П" to "P", "Р" to "R", "С" to "S", "Т" to "T",
        "Ћ" to "Ć", "У" to "U", "Ў" to "Ŭ", "Ф" to "F", "Х" to "Kh", "Ц" to "Ts",
        "Ч" to "Ch", "Џ" to "Dž", "Ш" to "Sh", "Щ" to "Shch", "Ъ" to "ʺ", "Ы" to "Y",
        "Ь" to "ʹ", "Э" to "E", "Ю" to "Yu", "Я" to "Ya",
        "Ѡ" to "O", "Ѣ" to "Ya", "Ѥ" to "Ye", "Ѧ" to "Ya", "Ѩ" to "Ya",
        "Ѫ" to "U", "Ѭ" to "Yu", "Ѯ" to "Ks", "Ѱ" to "Ps", "Ѳ" to "F",
        "Ѵ" to "I", "Ѷ" to "I", "Ғ" to "Gh", "Ҕ" to "G", "Җ" to "Zh",
        "Ҙ" to "Dz", "Қ" to "Q", "Ҝ" to "K", "Ҟ" to "K", "Ҡ" to "K",
        "Ң" to "Ng", "Ҥ" to "Ng", "Ҧ" to "P", "Ҩ" to "O", "Ҫ" to "S",
        "Ҭ" to "T", "Ү" to "U", "Ұ" to "U", "Ҳ" to "Kh", "Ҵ" to "Ts",
        "Ҷ" to "Ch", "Ҹ" to "Ch", "Һ" to "H", "Ҽ" to "Ch", "Ҿ" to "Ch",
        "Ќ" to "Ḱ", "Ө" to "Ö",

        "а" to "a", "б" to "b", "в" to "v", "г" to "g", "ґ" to "g", "д" to "d",
        "ѓ" to "ǵ", "ђ" to "đ", "е" to "e", "ё" to "yo", "є" to "ye", "ж" to "zh",
        "з" to "z", "ѕ" to "dz", "и" to "i", "і" to "i", "ї" to "yi", "й" to "y",
        "ј" to "y", "к" to "k", "л" to "l", "љ" to "ly", "м" to "m", "н" to "n",
        "њ" to "ny", "о" to "o", "п" to "p", "р" to "r", "с" to "s", "т" to "t",
        "ћ" to "ć", "у" to "u", "ў" to "ŭ", "ф" to "f", "х" to "kh", "ц" to "ts",
        "ч" to "ch", "џ" to "dž", "ш" to "sh", "щ" to "shch", "ъ" to "ʺ", "ы" to "y",
        "ь" to "ʹ", "э" to "e", "ю" to "yu", "я" to "ya",
        "ѡ" to "o", "ѣ" to "ya", "ѥ" to "ye", "ѧ" to "ya", "ѩ" to "ya",
        "ѫ" to "u", "ѭ" to "yu", "ѯ" to "ks", "ѱ" to "ps", "ѳ" to "f",
        "ѵ" to "i", "ѷ" to "i", "ғ" to "gh", "ҕ" to "g", "җ" to "zh",
        "ҙ" to "dz", "қ" to "q", "ҝ" to "k", "ҟ" to "k", "ҡ" to "k",
        "ң" to "ng", "ҥ" to "ng", "ҧ" to "p", "ҩ" to "o", "ҫ" to "s",
        "ҭ" to "t", "ү" to "u", "ұ" to "u", "ҳ" to "kh", "ҵ" to "ts",
        "ҷ" to "ch", "ҹ" to "ch", "һ" to "h", "ҽ" to "ch", "ҿ" to "ch",
        "ќ" to "ḱ", "ө" to "ö"
    )

    private val RUSSIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "ого" to "ovo", "Ого" to "Ovo", "его" to "evo", "Его" to "Evo"
    )

    private val UKRAINIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Г" to "H", "г" to "h",
        "Ґ" to "G", "ґ" to "g",
        "Є" to "Ye", "є" to "ye",
        "І" to "I", "і" to "i",
        "Ї" to "Yi", "ї" to "yi"
    )

    private val SERBIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Ж" to "Ž", "Љ" to "Lj", "Њ" to "Nj", "Ц" to "C", "Ч" to "Č",
        "Џ" to "Dž", "Ш" to "Š", "Х" to "H",

        "ж" to "ž", "љ" to "lj", "њ" to "nj", "ц" to "c", "ч" to "č",
        "џ" to "dž", "ш" to "š", "х" to "h"
    )

    private val BULGARIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Ж" to "Zh", "Ц" to "Ts", "Ч" to "Ch", "Ш" to "Sh", "Щ" to "Sht",
        "Ъ" to "A", "Ь" to "Y", "Ю" to "Yu", "Я" to "Ya",

        "ж" to "zh", "ц" to "ts", "ч" to "ch", "ш" to "sh", "щ" to "sht",
        "ъ" to "a", "ь" to "y", "ю" to "yu", "я" to "ya"
    )

    private val BELARUSIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Г" to "H", "г" to "h", "Ў" to "W", "ў" to "w"
    )

    private val KYRGYZ_ROMAJI_MAP: Map<String, String> = mapOf(
        "Ү" to "Ü", "ү" to "ü", "Ы" to "Y", "ы" to "y"
    )

    private val MACEDONIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Ѓ" to "Gj", "Ѕ" to "Dz", "И" to "I", "Ј" to "J", "Љ" to "Lj",
        "Њ" to "Nj", "Ќ" to "Kj", "Џ" to "Dž", "Ч" to "Č", "Ш" to "Sh",
        "Ж" to "Zh", "Ц" to "C", "Х" to "H",

        "ѓ" to "gj", "ѕ" to "dz", "и" to "i", "ј" to "j", "љ" to "lj",
        "њ" to "nj", "ќ" to "kj", "џ" to "dž", "ч" to "č", "ш" to "sh",
        "ж" to "zh", "ц" to "c", "х" to "h",

        "Ѐ" to "E", "ѐ" to "e", "Ѝ" to "I", "ѝ" to "i"
    )

    private val RUSSIAN_CYRILLIC_LETTERS = setOf(
        "А", "Б", "В", "Г", "Д", "Е", "Ё", "Ж", "З", "И", "Й", "К", "Л", "М", "Н",
        "О", "П", "Р", "С", "Т", "У", "Ф", "Х", "Ц", "Ч", "Ш", "Щ", "Ъ", "Ы", "Ь",
        "Э", "Ю", "Я",

        "а", "б", "в", "г", "д", "е", "ё", "ж", "з", "и", "й", "к", "л", "м", "н",
        "о", "п", "р", "с", "т", "у", "ф", "х", "ц", "ч", "ш", "щ", "ъ", "ы", "ь",
        "э", "ю", "я"
    )

    private val UKRAINIAN_CYRILLIC_LETTERS = setOf(
       "А", "Б", "В", "Г", "Ґ", "Д", "Е", "Є", "Ж", "З", "И", "І", "Ї", "Й",
        "К", "Л", "М", "Н", "О", "П", "Р", "С", "Т", "У", "Ф", "Х", "Ц", "Ч",
        "Ш", "Щ", "Ь", "Ю", "Я",

        "а", "б", "в", "г", "ґ", "д", "е", "є", "ж", "з", "и", "і", "ї", "й",
        "к", "л", "м", "н", "о", "п", "р", "с", "т", "у", "ф", "х", "ц", "ч",
        "ш", "щ", "ь", "ю", "я"
    )

    private val SERBIAN_CYRILLIC_LETTERS = setOf(
        "А", "Б", "В", "Г", "Д", "Ђ", "Е", "Ж", "З", "И", "Ј", "К", "Л", "Љ", "М",
        "Н", "Њ", "О", "П", "Р", "С", "Т", "Ћ", "У", "Ф", "Х", "Ц", "Ч", "Џ", "Ш",

        "а", "б", "в", "г", "д", "ђ", "е", "ж", "з", "и", "ј", "к", "л", "љ", "м",
        "н", "њ", "о", "п", "р", "с", "т", "ћ", "у", "ф", "х", "ц", "ч", "џ", "ш"
    )

    private val BULGARIAN_CYRILLIC_LETTERS = setOf(
        "А", "Б", "В", "Г", "Д", "Е", "Ж", "З", "И", "Й", "К", "Л", "М",
        "Н", "О", "П", "Р", "С", "Т", "У", "Ф", "Х", "Ц", "Ч", "Ш", "Щ",
        "Ъ", "Ь", "Ю", "Я",

        "а", "б", "в", "г", "д", "е", "ж", "з", "и", "й", "к", "л", "м",
        "н", "о", "п", "р", "с", "т", "у", "ф", "х", "ц", "ч", "ш", "щ",
        "ъ", "ь", "ю", "я"
    )

    private val BELARUSIAN_CYRILLIC_LETTERS = setOf(
        "А", "Б", "В", "Г", "Д", "Е", "Ё", "Ж", "З", "І", "Й", "К", "Л", "М", "Н",
        "О", "П", "Р", "С", "Т", "У", "Ў", "Ф", "Х", "Ц", "Ч", "Ш", "Ь", "Ю", "Я",
        "Ы", "Э",

        "а", "б", "в", "г", "д", "е", "ё", "ж", "з", "і", "й", "к", "л", "м", "н",
        "о", "п", "р", "с", "т", "у", "ў", "ф", "х", "ц", "ч", "ш", "ь", "ю", "я",
        "ы", "э"
    )

    private val KYRGYZ_CYRILLIC_LETTERS = setOf(
        "А", "Б", "В", "Г", "Д", "Е", "Ё", "Ж", "З", "И", "Й", "К", "Л", "М", "Н",
        "Ң", "О", "Ө", "П", "Р", "С", "Т", "У", "Ү", "Ф", "Х", "Ц", "Ч", "Ш", "Щ",
        "Ъ", "Ы", "Ь", "Э", "Ю", "Я",

        "а", "б", "в", "г", "д", "е", "ё", "ж", "з", "и", "й", "к", "л", "м", "н",
        "ң", "о", "ө", "п", "р", "с", "т", "у", "ү", "ф", "х", "ц", "ч", "ш", "щ",
        "ъ", "ы", "ь", "э", "ю", "я"
    )

    private val MACEDONIAN_CYRILLIC_LETTERS = setOf(
        "А", "Б", "В", "Г", "Д", "Ѓ", "Е", "Ж", "З", "Ѕ", "И", "Ј", "К", "Л",
        "Љ", "М", "Н", "Њ", "О", "П", "Р", "С", "Т", "Ќ", "У", "Ф", "Х",
        "Ц", "Ч", "Џ", "Ш",

        "а", "б", "в", "г", "д", "ѓ", "е", "ж", "з", "ѕ", "и", "ј", "к", "л",
        "љ", "м", "н", "њ", "о", "п", "р", "с", "т", "ќ", "у", "ф", "х",
        "ц", "ч", "џ", "ш",

        "Ѐ", "ѐ", "Ѝ", "ѝ"
    )

    private val UKRAINIAN_SPECIFIC_CYRILLIC_LETTERS = setOf(
        "Ґ", "ґ", "Є", "є", "І", "і", "Ї", "ї"
    )

    private val SERBIAN_SPECIFIC_CYRILLIC_LETTERS = setOf(
        "Ђ", "ђ", "Ј", "ј", "Љ", "љ", "Њ", "њ", "Ћ", "ћ", "Џ", "џ"
    )

    private val BELARUSIAN_SPECIFIC_CYRILLIC_LETTERS = setOf(
        "Ў", "ў", "І", "і"
    )

    private val KYRGYZ_SPECIFIC_CYRILLIC_LETTERS = setOf(
        "Ң", "ң", "Ө", "ө", "Ү", "ү"
    )

    private val MACEDONIAN_SPECIFIC_CYRILLIC_LETTERS = setOf(
        "Ѓ", "ѓ", "Ѕ", "ѕ", "Ќ", "ќ"
    )

    // Lazy initialized Tokenizer
    private val kuromojiTokenizer: Tokenizer by lazy {
        Tokenizer()
    }

    private val HEX_ENTITY_REGEX = "&#x([0-9a-fA-F]+);".toRegex()
    private val DEC_ENTITY_REGEX = "&#(\\d+);".toRegex()

    private fun decodeHtmlEntities(text: String): String {
        if (!text.contains('&')) return text
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '&') {
                val end = text.indexOf(';', i + 1)
                if (end != -1 && end - i < 12) {
                    val entity = text.substring(i, end + 1)
                    val decoded = when {
                        entity == "&apos;" -> "'"
                        entity == "&quot;" -> "\""
                        entity == "&lt;" -> "<"
                        entity == "&gt;" -> ">"
                        entity == "&nbsp;" -> " "
                        entity == "&amp;" -> "&"
                        entity.startsWith("&#x") -> {
                            entity.substring(3, entity.length - 1).toIntOrNull(16)?.let { codePoint ->
                                if (Character.isValidCodePoint(codePoint)) String(Character.toChars(codePoint)) else "\uFFFD"
                            }
                        }
                        entity.startsWith("&#") -> {
                            entity.substring(2, entity.length - 1).toIntOrNull()?.let { codePoint ->
                                if (Character.isValidCodePoint(codePoint)) String(Character.toChars(codePoint)) else "\uFFFD"
                            }
                        }
                        else -> null
                    }
                    if (decoded != null) {
                        sb.append(decoded)
                        i = end + 1
                        continue
                    }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private val parsedLyricsCache = LruCache<String, List<LyricsEntry>>(16)

    fun parseLyrics(lyrics: String): List<LyricsEntry> {
        if (lyrics.isBlank()) return emptyList()
        synchronized(parsedLyricsCache) {
            parsedLyricsCache.get(lyrics)?.let { return it }
        }

        // Fast unescape for JSON-escaped or quoted LRC strings
        val unescapedLyrics = if (lyrics.contains('\\') || lyrics.startsWith("\"")) {
            val s = lyrics.trim().removePrefix("\"").removeSuffix("\"")
            val sb = StringBuilder(s.length)
            var j = 0
            while (j < s.length) {
                val c = s[j]
                if (c == '\\' && j + 1 < s.length) {
                    when (val next = s[j + 1]) {
                        '\\' -> sb.append('\\')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        else -> sb.append(c).append(next)
                    }
                    j += 2
                } else {
                    sb.append(c)
                    j++
                }
            }
            sb.toString()
        } else lyrics

        val decodedLyrics = if (unescapedLyrics.trimStart().startsWith('{')) {
            unescapedLyrics
        } else {
            decodeHtmlEntities(unescapedLyrics)
                .lines()
                .filterNot { INLINE_META_LINE_REGEX.matches(it.trim()) }
                .joinToString("\n")
        }

        val mlxLines = try {
            MlxParser.parse(decodedLyrics).lines
        } catch (_: Exception) {
            emptyList()
        }
        if (mlxLines.isEmpty()) return emptyList()

        val result = ArrayList<LyricsEntry>(mlxLines.size)
        for (entry in mlxLines) {
            val rawMainWords = entry.words
                ?.let { list ->
                    if (entry.isBackground) list else list.filter { !it.isBackground }
                }
                ?.map { WordTimestamp(it.text, it.startTime, it.endTime, it.hasTrailingSpace) }
                ?.takeIf { it.isNotEmpty() }

            val mainRomanWords = entry.romanizedWords
                ?.let { list ->
                    if (entry.isBackground) list else list.filter { !it.isBackground }
                }
                ?.map { WordTimestamp(it.text, it.startTime, it.endTime, it.hasTrailingSpace) }
                ?.takeIf { it.isNotEmpty() }

            var mainEntryTime = entry.time
            if (entry.text.isNotBlank() || rawMainWords != null || entry.isBackground) {
                val (cleanText, cleanWords) = if (entry.isBackground) {
                    stripOuterParentheses(entry.text, rawMainWords)
                } else {
                    entry.text to rawMainWords
                }
                val entryTime = cleanWords?.firstOrNull()?.let { (it.startTime * 1000).toLong() } ?: entry.time
                mainEntryTime = entryTime
                val mainEntry = LyricsEntry(
                    time = entryTime,
                    text = cleanText,
                    words = cleanWords,
                    agent = entry.agent,
                    isBackground = entry.isBackground,
                )
                entry.romanizedText?.takeIf { it.isNotBlank() }?.let {
                    mainEntry.romanizedTextFlow.value = it
                }
                mainRomanWords?.let {
                    mainEntry.wordRomanizationsFlow.value = it.map { w -> w.text }
                }
                entry.translatedText?.takeIf { it.isNotBlank() }?.let {
                    mainEntry.translatedTextFlow.value = it
                }
                result.add(mainEntry)
            }

            if (!entry.isBackground && !entry.backgroundText.isNullOrBlank()) {
                val rawBgWords = entry.words
                    ?.filter { it.isBackground }
                    ?.map { WordTimestamp(it.text, it.startTime, it.endTime, it.hasTrailingSpace) }
                    ?.takeIf { it.isNotEmpty() }
                val (cleanBgText, cleanBgWords) = stripOuterParentheses(entry.backgroundText, rawBgWords)
                val bgTime = cleanBgWords?.firstOrNull()?.let { (it.startTime * 1000).toLong() } ?: entry.time
                val bgEntry = LyricsEntry(
                    time = bgTime,
                    text = cleanBgText,
                    words = cleanBgWords,
                    agent = entry.agent,
                    isBackground = true,
                    attachToNext = bgTime < mainEntryTime,
                )
                entry.backgroundTranslatedText?.takeIf { it.isNotBlank() }?.let {
                    bgEntry.translatedTextFlow.value = it
                }
                result.add(bgEntry)
            }
        }
        val sorted = result.map { entry ->
            val sanitizedWords = entry.words
                ?.mapNotNull { w ->
                    if (!w.startTime.isFinite() || !w.endTime.isFinite()) return@mapNotNull null
                    val s = w.startTime.coerceAtLeast(0.0)
                    val e = w.endTime.coerceAtLeast(s)
                    if (s == w.startTime && e == w.endTime) w else w.copy(startTime = s, endTime = e)
                }
                ?.sortedBy { it.startTime }
                ?.takeIf { it.isNotEmpty() }
            if (sanitizedWords === entry.words) entry else entry.copy(words = sanitizedWords)
        }.sortedWith(
            compareBy<LyricsEntry> { it.time }
                .thenBy { it.words?.firstOrNull()?.startTime ?: Double.MAX_VALUE }
        )
        synchronized(parsedLyricsCache) {
            parsedLyricsCache.put(lyrics, sorted)
        }
        return sorted
    }

    private fun stripOuterParentheses(
        text: String,
        words: List<WordTimestamp>?,
    ): Pair<String, List<WordTimestamp>?> {
        val trimmed = text.trim()
        if (!trimmed.startsWith('(') || !trimmed.endsWith(')') || trimmed.length < 2) {
            return text to words
        }
        val cleanText = trimmed.substring(1, trimmed.length - 1).trim()
        if (words.isNullOrEmpty()) return cleanText to words

        val updated = words.toMutableList()
        if (updated.isNotEmpty()) {
            val first = updated[0]
            if (first.text.startsWith('(')) {
                val stripped = first.text.removePrefix("(")
                if (stripped.isEmpty()) updated.removeAt(0)
                else updated[0] = first.copy(text = stripped)
            }
        }
        if (updated.isNotEmpty()) {
            val lastIdx = updated.lastIndex
            val last = updated[lastIdx]
            if (last.text.endsWith(')')) {
                val stripped = last.text.removeSuffix(")")
                if (stripped.isEmpty()) updated.removeAt(lastIdx)
                else updated[lastIdx] = last.copy(text = stripped)
            }
        }
        return cleanText to updated.takeIf { it.isNotEmpty() }
    }

    fun parseMlxDocument(lyrics: String): MlxDocument? {
        if (lyrics.isBlank()) return null
        return try {
            MlxParser.parse(lyrics)
        } catch (_: Exception) {
            null
        }
    }

    fun findCurrentLineIndex(
        lines: List<LyricsEntry>,
        position: Long,
    ): Int {
        val threshold = 100L
        for (index in lines.indices) {
            if (lines[index].time >= position + threshold) {
                return index - 1
            }
        }
        return lines.lastIndex
    }

    /**
     * Returns the set of line indices that are currently active (being sung).
     * A line is active if playback position >= line.time AND position < line end time.
     * Line end time = the last word's endTime if word timings exist, otherwise the next line's start time.
     * This supports simultaneous singers whose lines overlap in time.
     */
    fun findActiveLineIndices(
        lines: List<LyricsEntry>,
        position: Long,
    ): Set<Int> {
        val active = mutableSetOf<Int>()
        val hasWordTimings = lines.any { !it.words.isNullOrEmpty() }

        for (index in lines.indices) {
            val line = lines[index]
            if (line.time > position) break // Past current position, stop early

            // Determine this line's end time
            val lineEndMs: Long = if (!line.words.isNullOrEmpty()) {
                // Use last word's endTime converted to ms
                (line.words.last().endTime * 1000).toLong()
            } else {
                // Fallback: next line's start time
                if (index + 1 < lines.size) lines[index + 1].time else Long.MAX_VALUE
            }

            if (position <= lineEndMs) {
                active.add(index)
            }
        }

        if (!hasWordTimings && active.size > 1) {
            val mainActive = active.filter { lines[it].isBackground == false }
            if (mainActive.size > 1) {
                val maxTime = mainActive.maxOf { lines[it].time }
                active.removeAll { it in mainActive && lines[it].time < maxTime }
            }
        }

        return active
    }

    // TODO: Will be useful if we let the user pick the language, useless for now
    /* enum class CyrillicLanguage {
        RUSSIAN,
        UKRAINIAN,
        SERBIAN,
        BULGARIAN,
        BELARUSIAN,
        KYRGYZ,
        MACEDONIAN
    } */

    private val MultipleSpaces = Regex(" {2,}")

    private fun String.hasJapanese() = any {
        it in '\u3040'..'\u30FF' || it in '\u3400'..'\u4DBF' || it in '\u4E00'..'\u9FFF' ||
            it in '\uFF66'..'\uFF9F'
    }

    private val HorizontalSpaces = Regex("[ \\t\\u3000]+")

    suspend fun romanizeJapanese(text: String): String = withContext(Dispatchers.Default) {
        try {
            if (text.contains('\n') || text.contains('\r')) {
                return@withContext text
                    .split(Regex("\\r\\n|\\r|\\n"))
                    .joinToString("\n") { subLine ->
                        if (subLine.isBlank()) "" else romanizeJapaneseSingleLine(subLine)
                    }
                    .trim('\n')
            }
            romanizeJapaneseSingleLine(text)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            ""
        }
    }

    private fun romanizeJapaneseSingleLine(text: String): String {
        val tokens = kuromojiTokenizer.tokenize(text)
        val out = StringBuilder()
        var previousEnd = -1
        var previousJapanese = false
        tokens.forEachIndexed { index, token ->
            val isJapanese = token.surface.hasJapanese()
            if (index > 0 && (isJapanese || previousJapanese || token.position != previousEnd)) {
                out.append(' ')
            }
            previousEnd = token.position + token.surface.length
            previousJapanese = isJapanese
            if (!isJapanese) {
                out.append(token.surface)
                return@forEachIndexed
            }
            val currentReading = if (token.reading.isNullOrEmpty() || token.reading == "*") {
                token.surface
            } else {
                token.reading
            }
            val nextTokenReading = if (index + 1 < tokens.size) {
                tokens[index + 1].reading?.takeIf { it.isNotEmpty() && it != "*" } ?: tokens[index + 1].surface
            } else {
                null
            }
            out.append(katakanaToRomaji(currentReading, nextTokenReading))
        }
        return out.toString().replace(HorizontalSpaces, " ").trim()
    }

    suspend fun romanizeJapaneseWords(words: List<WordTimestamp>): List<String?>? = withContext(Dispatchers.Default) {
        if (words.isEmpty()) return@withContext null
        try {
            // Tokenize newline-separated chunks independently so Kuromoji token positions
            // never drift or drop romanization on the second line of a wrapped/multi-line entry.
            val result = arrayOfNulls<String>(words.size)
            var chunkStart = 0
            while (chunkStart < words.size) {
                var chunkEnd = chunkStart
                while (chunkEnd < words.size && !words[chunkEnd].text.contains('\n') && !words[chunkEnd].text.contains('\r')) {
                    chunkEnd++
                }
                val inclusiveEnd = if (chunkEnd < words.size) chunkEnd else words.lastIndex
                tokenizeJapaneseWordChunk(words, chunkStart, inclusiveEnd, result)
                chunkStart = inclusiveEnd + 1
            }
            if (result.any { it != null }) result.toList() else null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    private fun String.hiraganaToKatakana(): String = buildString(length) {
        for (c in this@hiraganaToKatakana) {
            append(if (c in '\u3041'..'\u3096') (c.code + 0x60).toChar() else c)
        }
    }

    private fun String.isPureKana(): Boolean =
        isNotEmpty() && all { it in '\u3041'..'\u3096' || it in '\u30A1'..'\u30F6' || it == 'ー' }

    private fun tokenizeJapaneseWordChunk(
        words: List<WordTimestamp>,
        startIdx: Int,
        endIdx: Int,
        outResult: Array<String?>
    ) {
        val count = endIdx - startIdx + 1
        if (count <= 0) return
        val sb = StringBuilder()
        val spans = ArrayList<IntRange>(count)
        for (i in startIdx..endIdx) {
            val word = words[i]
            val start = sb.length
            sb.append(word.text)
            val end = sb.length
            spans.add(start until end)
            if (word.hasTrailingSpace && i < endIdx) {
                sb.append(' ')
            }
        }
        val joinedText = sb.toString()
        if (joinedText.isBlank()) return

        val tokens = kuromojiTokenizer.tokenize(joinedText)
        val perWordTokens = Array(count) { ArrayList<String>(2) }
        val coveredByToken = BooleanArray(count)
        var localWordIdx = 0
        for (index in tokens.indices) {
            val token = tokens[index]
            val pos = token.position
            while (localWordIdx < spans.size && pos > spans[localWordIdx].last) {
                localWordIdx++
            }
            if (localWordIdx >= spans.size) break
            val tokenEnd = pos + token.surface.length - 1
            if (tokenEnd < spans[localWordIdx].first) continue
            val startLocal = localWordIdx
            var endLocal = startLocal
            while (endLocal + 1 < spans.size && tokenEnd >= spans[endLocal + 1].first) {
                endLocal++
            }
            for (k in startLocal..endLocal) coveredByToken[k] = true

            val rawReading = if (token.reading.isNullOrEmpty() || token.reading == "*") {
                token.surface
            } else {
                token.reading
            }
            val nextTokenReading = if (index + 1 < tokens.size) {
                tokens[index + 1].reading?.takeIf { it.isNotEmpty() && it != "*" } ?: tokens[index + 1].surface
            } else {
                null
            }

            if (startLocal == endLocal) {
                val romaji = katakanaToRomaji(rawReading, nextTokenReading).trim()
                if (romaji.isNotEmpty()) {
                    perWordTokens[startLocal].add(romaji)
                }
            } else {
                // Single Kuromoji token spans multiple timed word pieces (e.g. ["選", "ぶ"], ["未", "来"], ["望", "む"]).
                // Peel exact matching pure-kana suffixes/prefixes; keep remaining covered kanji pieces empty
                // so they never fall back to duplicated or wrong standalone readings.
                var remainingReading = rawReading.hiraganaToKatakana()
                var tailIdx = endLocal
                var nextForTail = nextTokenReading
                val tailMatches = ArrayList<Pair<Int, String>>()
                while (tailIdx > startLocal) {
                    val piece = words[startIdx + tailIdx].text.trim()
                    val pieceKana = piece.hiraganaToKatakana()
                    if (piece.isPureKana() && remainingReading.length > pieceKana.length && remainingReading.endsWith(pieceKana)) {
                        val rom = katakanaToRomaji(pieceKana, nextForTail).trim()
                        if (rom.isNotEmpty()) tailMatches.add(tailIdx to rom)
                        nextForTail = pieceKana
                        remainingReading = remainingReading.dropLast(pieceKana.length)
                        tailIdx--
                    } else {
                        break
                    }
                }
                var headIdx = startLocal
                while (headIdx < tailIdx) {
                    val piece = words[startIdx + headIdx].text.trim()
                    val pieceKana = piece.hiraganaToKatakana()
                    if (piece.isPureKana() && remainingReading.length > pieceKana.length && remainingReading.startsWith(pieceKana)) {
                        val rest = remainingReading.substring(pieceKana.length)
                        val rom = katakanaToRomaji(pieceKana, rest).trim()
                        if (rom.isNotEmpty()) perWordTokens[headIdx].add(rom)
                        remainingReading = rest
                        headIdx++
                    } else {
                        break
                    }
                }
                val coreRom = katakanaToRomaji(remainingReading, nextForTail).trim()
                if (coreRom.isNotEmpty()) {
                    perWordTokens[headIdx].add(coreRom)
                }
                for (i in tailMatches.lastIndex downTo 0) {
                    val (idx, rom) = tailMatches[i]
                    perWordTokens[idx].add(rom)
                }
            }
        }

        for (localIdx in 0 until count) {
            val globalIdx = startIdx + localIdx
            val raw = words[globalIdx].text.trim()
            if (!raw.hasJapanese()) continue
            val joined = perWordTokens[localIdx].joinToString(" ").trim()
            val finalRomaji = when {
                joined.isNotEmpty() && !joined.equals(raw, ignoreCase = true) -> joined
                coveredByToken[localIdx] -> ""
                // Fallback: tokenize this single word directly only when no multi-word token covered it.
                else -> romanizeJapaneseSingleLine(raw).takeIf { it.isNotEmpty() && !it.equals(raw, ignoreCase = true) }
            }
            if (finalRomaji != null) {
                outResult[globalIdx] = finalRomaji
            }
        }
    }

    fun katakanaToRomaji(katakana: String?, nextKatakana: String? = null): String {
        if (katakana.isNullOrEmpty()) return ""

        val normalized = katakana.hiraganaToKatakana()
        val normalizedNext = nextKatakana?.hiraganaToKatakana()
        val romajiBuilder = StringBuilder(normalized.length)
        var i = 0
        val n = normalized.length
        while (i < n) {
            var consumed = false
            if (i + 1 < n) {
                val twoCharCandidate = normalized.substring(i, i + 2)
                val mappedTwoChar = KANA_ROMAJI_MAP[twoCharCandidate]
                if (mappedTwoChar != null) {
                    romajiBuilder.append(mappedTwoChar)
                    i += 2
                    consumed = true
                }
            }

            if (!consumed && normalized[i] == 'ッ') {
                val nextCharToDouble = normalizedNext?.getOrNull(0)
                if (nextCharToDouble != null) {
                    val nextCharRomaji = KANA_ROMAJI_MAP[nextCharToDouble.toString()]?.getOrNull(0)?.toString()
                        ?: nextCharToDouble.toString()
                    romajiBuilder.append(nextCharRomaji.lowercase().trim())
                }
                i += 1
                consumed = true
            }

            if (!consumed) {
                val oneCharCandidate = normalized[i].toString()
                val mappedOneChar = KANA_ROMAJI_MAP[oneCharCandidate]
                if (mappedOneChar != null) {
                    romajiBuilder.append(mappedOneChar)
                } else {
                    romajiBuilder.append(oneCharCandidate)
                }
                i += 1
            }
        }
        return romajiBuilder.toString().lowercase()
    }

    suspend fun romanizeKorean(text: String): String = withContext(Dispatchers.Default) {
        val romajaBuilder = StringBuilder()
        var prevFinal: String? = null

        for (i in text.indices) {
            val char = text[i]
            if (char in '\uAC00'..'\uD7A3') {
                val syllableIndex = char.code - 0xAC00
                val choIndex = syllableIndex / (21 * 28)
                val jungIndex = (syllableIndex % (21 * 28)) / 28
                val jongIndex = syllableIndex % 28

                val choChar = (0x1100 + choIndex).toChar().toString()
                val jungChar = (0x1161 + jungIndex).toChar().toString()
                val jongChar = if (jongIndex == 0) null else (0x11A7 + jongIndex).toChar().toString()

                if (prevFinal != null) {
                    val contextKey = prevFinal + choChar
                    val jong = HANGUL_ROMAJA_MAP["jong"]?.get(contextKey)
                        ?: HANGUL_ROMAJA_MAP["jong"]?.get(prevFinal)
                        ?: prevFinal
                    romajaBuilder.append(jong)
                }

                val cho = HANGUL_ROMAJA_MAP["cho"]?.get(choChar) ?: choChar
                val jung = HANGUL_ROMAJA_MAP["jung"]?.get(jungChar) ?: jungChar
                romajaBuilder.append(cho).append(jung)
                prevFinal = jongChar
            } else {
                if (prevFinal != null) {
                    val jong = HANGUL_ROMAJA_MAP["jong"]?.get(prevFinal) ?: prevFinal
                    romajaBuilder.append(jong)
                    prevFinal = null
                }
                romajaBuilder.append(char)
            }
        }

        if (prevFinal != null) {
            val jong = HANGUL_ROMAJA_MAP["jong"]?.get(prevFinal) ?: prevFinal
            romajaBuilder.append(jong)
        }

        romajaBuilder.toString()
    }

    suspend fun romanizeChinese(text: String): String = withContext(Dispatchers.Default) {
        if (text.isEmpty()) return@withContext ""
        val builder = StringBuilder(text.length * 2)
        for (ch in text) {
            if (ch in '\u4E00'..'\u9FFF') {
                val py = Pinyin.toPinyin(ch).lowercase(Locale.getDefault())
                builder.append(py).append(' ')
            } else {
                builder.append(ch)
            }
        }
        // Remove whitespaces before ASCII and CJK punctuations
        builder.toString()
            .replace(ASCII_PUNCT_SPACE_REGEX, "$1")
            .replace(CJK_PUNCT_SPACE_REGEX, "$1")
            .trim()
    }

    suspend fun romanizeCyrillic(text: String, language: String? = null): String? = withContext(Dispatchers.Default) {
        if (text.isEmpty()) return@withContext null

        val cyrillicChars = text.filter { it in '\u0400'..'\u04FF' }

        if (cyrillicChars.isEmpty() ||
            (cyrillicChars.length == 1 && (cyrillicChars[0] == 'е' || cyrillicChars[0] == 'Е'))) {
            return@withContext null
        }

        when (language) {
            "Russian" -> romanizeRussianInternal(text)
            "Ukrainian" -> romanizeUkrainianInternal(text)
            "Serbian" -> romanizeSerbianInternal(text)
            "Bulgarian" -> romanizeBulgarianInternal(text)
            "Belarusian" -> romanizeBelarusianInternal(text)
            "Kyrgyz" -> romanizeKyrgyzInternal(text)
            "Macedonian" -> romanizeMacedonianInternal(text)
            else -> when {
                isRussian(text) -> romanizeRussianInternal(text)
                isUkrainian(text) -> romanizeUkrainianInternal(text)
                isSerbian(text) -> romanizeSerbianInternal(text)
                isBulgarian(text) -> romanizeBulgarianInternal(text)
                isBelarusian(text) -> romanizeBelarusianInternal(text)
                isKyrgyz(text) -> romanizeKyrgyzInternal(text)
                isMacedonian(text) -> romanizeMacedonianInternal(text)
                else -> null
            }
        }
    }

    private fun romanizeRussianInternal(text: String): String {
        val romajiBuilder = StringBuilder(text.length)
        val words = text.split("((?<=\\s|[.,!?;])|(?=\\s|[.,!?;]))".toRegex())
            .filter { it.isNotEmpty() }

        words.forEachIndexed { _, word ->
            if (word.matches("[.,!?;]".toRegex()) || word.isBlank()) {
                romajiBuilder.append(word)
            } else {
                var charIndex = 0
                while (charIndex < word.length) {
                    var consumed = false
                    // Check for 3-character sequences
                    if (charIndex + 2 < word.length) {
                        val threeCharCandidate = word.substring(charIndex, charIndex + 3)
                        if (RUSSIAN_ROMAJI_MAP.containsKey(threeCharCandidate)) {
                            romajiBuilder.append(RUSSIAN_ROMAJI_MAP[threeCharCandidate])
                            charIndex += 3
                            consumed = true
                        }
                    }

                    if (!consumed) {
                        val charStr = word[charIndex].toString()
                        // Special case for 'е' or 'Е' at the start of a word
                        if ((charStr == "е" || charStr == "Е") && (charIndex == 0 || word[charIndex - 1].isWhitespace())) {
                            romajiBuilder.append(if (charStr == "е") "ye" else "Ye")
                        } else {
                            // Apply general Cyrillic mapping (Russian is no different so there's no need to apply a russian map)
                            val romanizedChar = GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr
                            romajiBuilder.append(romanizedChar)
                        }
                        charIndex += 1
                    }
                }
            }
        }
        return romajiBuilder.toString()
    }

    private fun romanizeUkrainianInternal(text: String): String {
        val romajiBuilder = StringBuilder(text.length)
        val words = text.split("((?<=\\s|[.,!?;])|(?=\\s|[.,!?;]))".toRegex())
            .filter { it.isNotEmpty() }

        words.forEachIndexed { _, word ->
            if (word.matches("[.,!?;]".toRegex()) || word.isBlank()) {
                romajiBuilder.append(word)
            } else {
                var charIndex = 0
                while (charIndex < word.length) {
                    val charStr = word[charIndex].toString()
                    var processed = false

                    if (charIndex > 0 && word[charIndex - 1].isLetter() && !isCyrillicVowel(word[charIndex - 1])) {
                        // Check if the current character is Ю or Я and is preceded by a consonant
                        if (charStr == "Ю") {
                            romajiBuilder.append("Iu")
                            processed = true
                        } else if (charStr == "ю") {
                            romajiBuilder.append("iu")
                            processed = true
                        } else if (charStr == "Я") {
                            romajiBuilder.append("Ia")
                            processed = true
                        } else if (charStr == "я") {
                            romajiBuilder.append("ia")
                            processed = true
                        }
                    }

                    if (!processed) {
                        romajiBuilder.append(UKRAINIAN_ROMAJI_MAP[charStr] ?: GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr)
                    }
                    charIndex++
                }
            }
        }
        return romajiBuilder.toString()
    }

    private fun romanizeSerbianInternal(text: String): String {
        val romajiBuilder = StringBuilder(text.length)
        val words = text.split("((?<=\\s|[.,!?;])|(?=\\s|[.,!?;]))".toRegex())
            .filter { it.isNotEmpty() }

        words.forEachIndexed { _, word ->
            if (word.matches("[.,!?;]".toRegex()) || word.isBlank()) {
                romajiBuilder.append(word)
            } else {
                var charIndex = 0
                while (charIndex < word.length) {
                    val charStr = word[charIndex].toString()
                    val romanizedChar = SERBIAN_ROMAJI_MAP[charStr] ?: GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr
                    romajiBuilder.append(romanizedChar)
                    charIndex++
                }
            }
        }
        return romajiBuilder.toString()
    }

    private fun romanizeBulgarianInternal(text: String): String {
        val romajiBuilder = StringBuilder(text.length)
        val words = text.split("((?<=\\s|[.,!?;])|(?=\\s|[.,!?;]))".toRegex())
            .filter { it.isNotEmpty() }

        words.forEachIndexed { _, word ->
            if (word.matches("[.,!?;]".toRegex()) || word.isBlank()) {
                romajiBuilder.append(word)
            } else {
                var charIndex = 0
                while (charIndex < word.length) {
                    val charStr = word[charIndex].toString()
                    val romanizedChar = BULGARIAN_ROMAJI_MAP[charStr] ?: GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr
                    romajiBuilder.append(romanizedChar)
                    charIndex++
                }
            }
        }
        return romajiBuilder.toString()
    }

    private fun romanizeBelarusianInternal(text: String): String {
        val romajiBuilder = StringBuilder(text.length)
        val words = text.split("((?<=\\s|[.,!?;])|(?=\\s|[.,!?;]))".toRegex())
            .filter { it.isNotEmpty() }

        words.forEach { word ->
            if (word.matches("[.,!?;]".toRegex()) || word.isBlank()) {
                romajiBuilder.append(word)
            } else {
                var charIndex = 0
                while (charIndex < word.length) {
                    val charStr = word[charIndex].toString()
                    // Special case for 'е' or 'Е' at the start of a word
                    if ((charStr == "е" || charStr == "Е") && (charIndex == 0 || word[charIndex - 1].isWhitespace())) {
                        romajiBuilder.append(if (charStr == "е") "ye" else "Ye")
                    } else {
                        // General mapping
                        val romanizedChar = BELARUSIAN_ROMAJI_MAP[charStr] ?: GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr
                        romajiBuilder.append(romanizedChar)
                    }
                    charIndex += 1
                }
            }
        }

        return romajiBuilder.toString()
    }

    private fun romanizeKyrgyzInternal(text: String): String {
        val romajiBuilder = StringBuilder(text.length)
        val words = text.split("((?<=\\s|[.,!?;])|(?=\\s|[.,!?;]))".toRegex())
            .filter { it.isNotEmpty() }

        words.forEachIndexed { _, word ->
            if (word.matches("[.,!?;]".toRegex()) || word.isBlank()) {
                romajiBuilder.append(word)
            } else {
                var charIndex = 0
                while (charIndex < word.length) {
                    val charStr = word[charIndex].toString()
                    val romanizedChar = KYRGYZ_ROMAJI_MAP[charStr] ?: GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr
                    romajiBuilder.append(romanizedChar)
                    charIndex++
                }
            }
        }
        return romajiBuilder.toString()
    }

    private fun romanizeMacedonianInternal(text: String): String {
        val romajiBuilder = StringBuilder(text.length)
        val words = text.split("((?<=\\s|[.,!?;])|(?=\\s|[.,!?;]))".toRegex())
            .filter { it.isNotEmpty() }

        words.forEachIndexed { _, word ->
            if (word.matches("[.,!?;]".toRegex()) || word.isBlank()) {
                romajiBuilder.append(word)
            } else {
                var charIndex = 0
                while (charIndex < word.length) {
                    val charStr = word[charIndex].toString()
                    val romanizedChar = MACEDONIAN_ROMAJI_MAP[charStr] ?: GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr
                    romajiBuilder.append(romanizedChar)
                    charIndex++
                }
            }
        }
        return romajiBuilder.toString()
    }

    fun isRussian(text: String): Boolean {
        return text.any { char ->
            RUSSIAN_CYRILLIC_LETTERS.contains(char.toString())
        } && text.all { char ->
            val charStr = char.toString()
            RUSSIAN_CYRILLIC_LETTERS.contains(charStr) || !charStr.matches("[\\u0400-\\u04FF]".toRegex())
        }
    }

    fun isUkrainian(text: String): Boolean {
        return text.any { char ->
            UKRAINIAN_CYRILLIC_LETTERS.contains(char.toString()) || UKRAINIAN_SPECIFIC_CYRILLIC_LETTERS.contains(char.toString())
        } && text.all { char ->
            UKRAINIAN_CYRILLIC_LETTERS.contains(char.toString()) || UKRAINIAN_SPECIFIC_CYRILLIC_LETTERS.contains(char.toString()) || !char.toString().matches("[\\u0400-\\u04FF]".toRegex())
        }
    }

    fun isSerbian(text: String): Boolean {
        return text.any { char ->
            SERBIAN_CYRILLIC_LETTERS.contains(char.toString()) || SERBIAN_SPECIFIC_CYRILLIC_LETTERS.contains(char.toString())
        } && text.all { char ->
            SERBIAN_CYRILLIC_LETTERS.contains(char.toString()) || SERBIAN_SPECIFIC_CYRILLIC_LETTERS.contains(char.toString()) || !char.toString().matches("[\\u0400-\\u04FF]".toRegex())
        }
    }

    fun isBulgarian(text: String): Boolean {
        return text.any { char ->
            BULGARIAN_CYRILLIC_LETTERS.contains(char.toString()) // Bulgarian doesn't have any language specific letters
        } && text.all { char ->
            BULGARIAN_CYRILLIC_LETTERS.contains(char.toString()) || !char.toString().matches("[\\u0400-\\u04FF]".toRegex())
        }
    }

    fun isBelarusian(text: String): Boolean {
        return text.any { char ->
            BELARUSIAN_CYRILLIC_LETTERS.contains(char.toString()) || BELARUSIAN_SPECIFIC_CYRILLIC_LETTERS.contains(char.toString())
        } && text.all { char ->
            BELARUSIAN_CYRILLIC_LETTERS.contains(char.toString()) || BELARUSIAN_SPECIFIC_CYRILLIC_LETTERS.contains(char.toString()) || !char.toString().matches("[\\u0400-\\u04FF]".toRegex())
        }
    }

    fun isKyrgyz(text: String): Boolean {
        return text.any { char ->
            KYRGYZ_CYRILLIC_LETTERS.contains(char.toString()) || KYRGYZ_SPECIFIC_CYRILLIC_LETTERS.contains(char.toString())
        } && text.all { char ->
            KYRGYZ_CYRILLIC_LETTERS.contains(char.toString()) || KYRGYZ_SPECIFIC_CYRILLIC_LETTERS.contains(char.toString()) || !char.toString().matches("[\\u0400-\\u04FF]".toRegex())
        }
    }

    fun isMacedonian(text: String): Boolean {
        return text.any { char ->
            MACEDONIAN_CYRILLIC_LETTERS.contains(char.toString()) || MACEDONIAN_SPECIFIC_CYRILLIC_LETTERS.contains(char.toString())
        } && text.all { char ->
            MACEDONIAN_CYRILLIC_LETTERS.contains(char.toString()) || MACEDONIAN_SPECIFIC_CYRILLIC_LETTERS.contains(char.toString()) || !char.toString().matches("[\\u0400-\\u04FF]".toRegex())
        }
    }

    private fun hasKana(text: String): Boolean {
        return text.any { char ->
            (char in '\u3040'..'\u309F') || // Hiragana
                    (char in '\u30A0'..'\u30FF') || // Katakana
                    (char in '\uFF66'..'\uFF9F') // Half-width Katakana
        }
    }

    private fun isJapaneseLine(line: String, contextIsJapanese: Boolean): Boolean {
        if (!isJapanese(line)) return false
        if (hasKana(line) && !isChinese(line)) return true
        return contextIsJapanese
    }

    fun isJapanese(text: String): Boolean {
        return text.any { char ->
            (char in '\u3040'..'\u309F') || // Hiragana
                    (char in '\u30A0'..'\u30FF') || // Katakana
                    (char in '\u4E00'..'\u9FFF') || // CJK Unified Ideographs
                    (char in '\uFF66'..'\uFF9F') // Half-width Katakana
        }
    }

    fun isKorean(text: String): Boolean {
        return text.any { char ->
            (char in '\uAC00'..'\uD7A3') // Hangul Syllables
        }
    }

    fun isChinese(text: String): Boolean {
        if (text.isEmpty()) return false
        val cjkCharCount = text.count { char -> char in '\u4E00'..'\u9FFF' }
        val hiraganaKatakanaCount = text.count { char ->
            (char in '\u3040'..'\u309F') ||
                    (char in '\u30A0'..'\u30FF') ||
                    (char in '\uFF66'..'\uFF9F')
        }
        val totalCjkAndKana = cjkCharCount + hiraganaKatakanaCount
        return cjkCharCount > 0 && (hiraganaKatakanaCount.toDouble() / totalCjkAndKana.toDouble()) < 0.1
    }

    fun isHindi(text: String): Boolean {
        return text.any { char ->
            char in '\u0900'..'\u097F'
        }
    }

    suspend fun romanizeHindi(text: String): String = withContext(Dispatchers.Default) {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            var consumed = false
            // Check for 2-character sequences (e.g. char + nukta)
            if (i + 1 < text.length) {
                val twoCharCandidate = text.substring(i, i + 2)
                val mappedTwoChar = DEVANAGARI_ROMAJI_MAP[twoCharCandidate]
                if (mappedTwoChar != null) {
                    sb.append(mappedTwoChar)
                    i += 2
                    consumed = true
                }
            }

            if (!consumed) {
                val charStr = text[i].toString()
                sb.append(DEVANAGARI_ROMAJI_MAP[charStr] ?: charStr)
                i += 1
            }
        }
        sb.toString()
    }

    fun isPunjabi(text: String): Boolean {
        return text.any { char ->
            char in '\u0A00'..'\u0A7F'
        }
    }

    suspend fun romanizePunjabi(text: String): String = withContext(Dispatchers.Default) {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val char = text[i]
            var consumed = false

            // Check for Adhak (Gemination)
            if (char == '\u0A71') {
                 // Double next consonant if possible
                 if (i + 1 < text.length) {
                     val nextCharStr = text[i+1].toString()
                     val nextMapped = GURMUKHI_ROMAJI_MAP[nextCharStr]
                     if (nextMapped != null && nextMapped.isNotEmpty()) {
                         sb.append(nextMapped[0])
                     }
                 }
                 i++
                 continue
            }

            // Check for 2-character sequences (e.g. char + nukta)
            if (i + 1 < text.length) {
                val twoCharCandidate = text.substring(i, i + 2)
                val mappedTwoChar = GURMUKHI_ROMAJI_MAP[twoCharCandidate]
                if (mappedTwoChar != null) {
                    sb.append(mappedTwoChar)
                    i += 2
                    consumed = true
                }
            }

            if (!consumed) {
                val str = char.toString()
                sb.append(GURMUKHI_ROMAJI_MAP[str] ?: str)
                i++
            }
        }
        sb.toString()
    }

    suspend fun romanize(
        text: String,
        line: String,
        enabledLanguages: List<String>,
        romanizeCyrillicByLine: Boolean
    ): String? {
        val detectionText = if (romanizeCyrillicByLine) line else text
        val contextIsChinese = isChinese(detectionText)
        val contextIsJapanese = isJapanese(detectionText) && !contextIsChinese
        return when {
            "Japanese" in enabledLanguages && isJapaneseLine(line, contextIsJapanese) -> romanizeJapanese(line)
            "Korean" in enabledLanguages && isKorean(detectionText) -> romanizeKorean(line)
            "Chinese" in enabledLanguages && isChinese(line) && (contextIsChinese || !isJapanese(detectionText)) -> romanizeChinese(line)
            "Hindi" in enabledLanguages && isHindi(detectionText) -> romanizeHindi(line)
            "Ukrainian" in enabledLanguages && isUkrainian(detectionText) -> romanizeCyrillic(line, "Ukrainian")
            "Russian" in enabledLanguages && isRussian(detectionText) -> romanizeCyrillic(line, "Russian")
            "Serbian" in enabledLanguages && isSerbian(detectionText) -> romanizeCyrillic(line, "Serbian")
            "Bulgarian" in enabledLanguages && isBulgarian(detectionText) -> romanizeCyrillic(line, "Bulgarian")
            "Belarusian" in enabledLanguages && isBelarusian(detectionText) -> romanizeCyrillic(line, "Belarusian")
            "Kyrgyz" in enabledLanguages && isKyrgyz(detectionText) -> romanizeCyrillic(line, "Kyrgyz")
            "Macedonian" in enabledLanguages && isMacedonian(detectionText) -> romanizeCyrillic(line, "Macedonian")
            else -> null
        }
    }

    private fun isCyrillicVowel(char: Char): Boolean {
        return "АаЕеЄєИиІіЇїОоУуЮюЯяЫыЭэ".contains(char)
    }

    enum class SyncType {
        WORD, LINE, NONE
    }

    fun getSyncType(lyrics: String): SyncType {
        if (lyrics.isBlank()) return SyncType.NONE
        if (isWordSynced(lyrics)) return SyncType.WORD
        if (isLineSynced(lyrics)) return SyncType.LINE
        return SyncType.NONE
    }

    fun isRawTtml(lyrics: String): Boolean {
        val trimmed = lyrics.trimStart()
        return trimmed.startsWith("<tt", ignoreCase = true) ||
            (trimmed.startsWith("<?xml", ignoreCase = true) && trimmed.contains("<tt", ignoreCase = true))
    }

    fun isWordSynced(lyrics: String): Boolean {
        if (isRawTtml(lyrics)) return false
        return (lyrics.contains("<") && lyrics.contains(">") && (lyrics.contains("|") || lyrics.contains(":"))) ||
                lyrics.contains(RICH_SYNC_WORD_REGEX)
    }

    fun isLineSynced(lyrics: String): Boolean {
        return lyrics.contains(TIME_REGEX) ||
                lyrics.contains(PAXSENIX_AGENT_LINE_REGEX) ||
                lyrics.contains(PAXSENIX_BG_LINE_REGEX)
    }

    suspend fun applyRomanization(entries: List<LyricsEntry>): Boolean = withContext(Dispatchers.Default) {
        if (entries.isEmpty()) return@withContext false
        val fullText = entries.joinToString("\n") { it.text }
        val isJapaneseLyrics = isJapanese(fullText) && !isChinese(fullText)
        var changed = false
        for (entry in entries) {
            if (entry.text.isBlank()) continue
            val needsLineRomanization = entry.romanizedTextFlow.value.isNullOrBlank()
            val words = entry.words
            val needsWordRomanization = isJapaneseLine(entry.text, isJapaneseLyrics) &&
                !words.isNullOrEmpty() &&
                entry.wordRomanizationsFlow.value == null
            if (!needsLineRomanization && !needsWordRomanization) continue

            if (needsLineRomanization) {
                val romanized = if (PUNJABI_REGEX.containsMatchIn(entry.text)) {
                    romanizePunjabi(entry.text)
                } else {
                    romanize(
                        text = fullText,
                        line = entry.text,
                        enabledLanguages = ROMANIZATION_LANGUAGES,
                        romanizeCyrillicByLine = false
                    )
                }
                val cleaned = romanized?.trim()
                if (!cleaned.isNullOrEmpty() && !cleaned.equals(entry.text.trim(), ignoreCase = true)) {
                    entry.romanizedTextFlow.value = cleaned
                    changed = true
                }
            }

            if (needsWordRomanization && words != null) {
                val wordRomajis = romanizeJapaneseWords(words)
                if (wordRomajis != null) {
                    entry.wordRomanizationsFlow.value = wordRomajis
                    changed = true
                }
            }
        }
        changed
    }

    suspend fun autoTranslateLyrics(entries: List<LyricsEntry>): Boolean = withContext(Dispatchers.IO) {
        if (entries.isEmpty()) return@withContext false
        // Preserve embedded provider translations if present
        if (entries.any { !it.translatedTextFlow.value.isNullOrBlank() }) return@withContext false

        val locale = Locale.getDefault()
        val fullTag = locale.toLanguageTag().lowercase(Locale.ROOT)
        val langCode = locale.language.lowercase(Locale.ROOT)
        val targetLanguage = Language.codeLut[fullTag]
            ?: Language.codeLut[langCode]
            ?: if (langCode == "zh") Language.ChineseSimplified else Language.English
        if (targetLanguage == Language.Auto) return@withContext false
        val targetBase = targetLanguage.code.substringBefore('-')

        val candidates = entries.filter { it.text.isNotBlank() }
        if (candidates.isEmpty()) return@withContext false
        if (targetBase == "en" && candidates.all { line -> line.text.all { it.code < 128 } }) {
            return@withContext false
        }

        var changed = false
        for (batch in candidates.chunked(30)) {
            val payload = batch.joinToString("\n") { it.text.replace('\n', ' ').trim() }
            val raw = runCatching {
                Translate.translate(text = payload, from = Language.Auto, to = targetLanguage)
            }.getOrNull() ?: continue

            val root = runCatching { Json.parseToJsonElement(raw).jsonArray }.getOrNull() ?: continue
            val detectedLang = root.getOrNull(2)?.jsonPrimitive?.contentOrNull
                ?.lowercase(Locale.ROOT)
                ?.substringBefore('-')
            if (detectedLang != null && detectedLang == targetBase) {
                return@withContext false
            }

            val sentences = root.getOrNull(0)?.jsonArray ?: continue
            val translatedFull = buildString {
                for (el in sentences) {
                    el.jsonArray.getOrNull(0)?.jsonPrimitive?.contentOrNull?.let(::append)
                }
            }
            val translatedLines = translatedFull.trimEnd('\n').split('\n')
            if (translatedLines.size == batch.size) {
                batch.forEachIndexed { idx, entry ->
                    val tr = translatedLines[idx].trim()
                    if (tr.isNotEmpty() && !tr.equals(entry.text.trim(), ignoreCase = true)) {
                        entry.translatedTextFlow.value = tr
                        changed = true
                    }
                }
            } else {
                // Fallback per-line if Google Translate altered line breaks inside a batch
                val pairCount = minOf(batch.size, translatedLines.size)
                for (idx in 0 until pairCount) {
                    val tr = translatedLines[idx].trim()
                    val entry = batch[idx]
                    if (tr.isNotEmpty() && !tr.equals(entry.text.trim(), ignoreCase = true)) {
                        entry.translatedTextFlow.value = tr
                        changed = true
                    }
                }
            }
        }
        changed
    }
}
