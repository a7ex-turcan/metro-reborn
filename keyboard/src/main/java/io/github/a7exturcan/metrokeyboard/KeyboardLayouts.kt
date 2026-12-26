package io.github.a7exturcan.metrokeyboard

enum class KeyboardLang(val spaceLabel: String, val displayName: String) {
    ENGLISH("english", "English"),
    ROMANIAN("română ‹ ›", "Română"),
    RUSSIAN("русский ‹ ›", "Русский"),
}

enum class KeyboardPage {
    LETTERS,
    SYMBOLS,
    EMOJI,
}

sealed class KeyAction {
    data class CharKey(val lower: String, val upper: String = lower.uppercase(), val alts: List<String> = emptyList()) : KeyAction()
    data object Shift : KeyAction()
    data object Backspace : KeyAction()
    data object ToggleSymbols : KeyAction()
    data object ToggleEmoji : KeyAction()
    data object Space : KeyAction()
    data object Enter : KeyAction()
}

object KeyboardLayouts {
    private val enAlts = mapOf(
        "a" to listOf("a", "á", "à", "â", "ä", "ă"),
        "e" to listOf("e", "é", "è", "ê", "ë"),
        "i" to listOf("i", "î", "í", "ï"),
        "o" to listOf("o", "ó", "ò", "ô", "ö"),
        "u" to listOf("u", "ú", "ù", "û", "ü"),
        "s" to listOf("s", "ș", "ś", "š"),
        "t" to listOf("t", "ț", "ť"),
        "c" to listOf("c", "ç", "ć", "č"),
        "n" to listOf("n", "ñ", "ń"),
    )

    private val roAlts = mapOf(
        "s" to listOf("s", "ș", "ś", "š"),
        "t" to listOf("t", "ț", "ť"),
        "a" to listOf("a", "ă", "â", "á"),
        "i" to listOf("i", "î", "í"),
        "e" to listOf("e", "é", "è", "ë"),
        "o" to listOf("o", "ó", "ö"),
        "u" to listOf("u", "ú", "ü"),
    )

    private val ruAlts = mapOf(
        "е" to listOf("е", "ё"),
        "ь" to listOf("ь", "ъ"),
        "и" to listOf("и", "й"),
        "ш" to listOf("ш", "щ"),
    )

    private fun chars(row: String, alts: Map<String, List<String>>): List<KeyAction> =
        row.map { ch ->
            val s = ch.toString()
            KeyAction.CharKey(s, s.uppercase(), alts[s].orEmpty())
        }

    fun rows(lang: KeyboardLang, page: KeyboardPage): List<List<KeyAction>> = when (page) {
        KeyboardPage.LETTERS -> when (lang) {
            KeyboardLang.ENGLISH -> listOf(
                chars("qwertyuiop", enAlts),
                chars("asdfghjkl", enAlts),
                listOf(KeyAction.Shift) + chars("zxcvbnm", enAlts) + listOf(KeyAction.Backspace),
                bottomRow(),
            )
            KeyboardLang.ROMANIAN -> listOf(
                chars("qwertyuiop", roAlts),
                chars("asdfghjkl", roAlts),
                listOf(KeyAction.Shift) + chars("zxcvbnm", roAlts) + listOf(KeyAction.Backspace),
                bottomRow(),
            )
            KeyboardLang.RUSSIAN -> listOf(
                chars("йцукенгшщзх", ruAlts),
                chars("фывапролджэ", ruAlts),
                listOf(KeyAction.Shift) + chars("ячсмитьбю", ruAlts) + listOf(KeyAction.Backspace),
                bottomRow(),
            )
        }
        KeyboardPage.SYMBOLS -> listOf(
            chars("1234567890", emptyMap()),
            listOf("@", "#", "€", "_", "&", "-", "+", "(", ")").map { KeyAction.CharKey(it, it) },
            listOf(KeyAction.Shift) +
                listOf("*", "\"", "'", ":", ";", "!", "?").map { KeyAction.CharKey(it, it) } +
                listOf(KeyAction.Backspace),
            bottomRow(),
        )
        KeyboardPage.EMOJI -> listOf(
            listOf("😀", "😂", "❤️", "👍", "🔥", "🎉", "☕", "❄️", "📷", "✨").map { KeyAction.CharKey(it, it) },
            listOf("😎", "🙌", "🤝", "💡", "⚡", "🚀", "🎵", "🌙", "☀️", "🌧️").map { KeyAction.CharKey(it, it) },
            listOf(KeyAction.Shift) +
                listOf("😊", "😍", "🤔", "🙏", "👏", "💬", "📍").map { KeyAction.CharKey(it, it) } +
                listOf(KeyAction.Backspace),
            bottomRow(),
        )
    }

    private fun bottomRow(): List<KeyAction> = listOf(
        KeyAction.ToggleSymbols,
        KeyAction.ToggleEmoji,
        KeyAction.Space,
        KeyAction.CharKey(".", ".", listOf(".", ",", "?", "!", ":", ";", "-")),
        KeyAction.Enter,
    )

    private val enWords = listOf(
        "the", "there", "there!", "they", "this", "that", "thanks", "time", "today", "tomorrow",
        "coffee", "camera", "calendar", "call", "coming", "cool", "clock",
        "hello", "hey", "here", "home", "how",
        "lumia", "lineage", "metro", "morning", "message", "music",
        "on", "okay", "open", "out",
        "see", "soon", "settings", "search", "snow", "standup", "sure",
        "way", "weather", "what", "when", "where", "work", "yes", "you", "your",
    )

    private val roWords = listOf(
        "bună", "bine", "cafea", "cameră", "ceas", "chișinău", "cu",
        "da", "duminică", "dimineață", "după",
        "fetițele", "foarte", "frumos",
        "la", "lumia", "luni",
        "mama", "mersi", "moldova", "mâine",
        "noi", "nu", "ne",
        "salut", "sâmbătă", "și", "știm", "țară",
        "venim", "vin", "vinul", "vișine", "vii", "vreme",
        "zi", "zăpadă", "în", "înapoi", "acasa", "aducem", "ajung",
    )

    private val ruWords = listOf(
        "привет", "пока", "погода", "потом", "пожалуйста", "прекрасно",
        "да", "давай", "девять", "дима", "дома", "доброе", "дорога",
        "завтра", "здесь", "звони",
        "кафе", "кафе!", "кафешке", "камера", "как", "когда", "кофе",
        "люмия", "метро", "москва", "можно", "мы",
        "нет", "на", "нормально",
        "сегодня", "сейчас", "силе", "скоро", "снег", "спасибо", "хорошо", "утро", "уже",
    )

    fun suggestions(lang: KeyboardLang, currentWord: String): List<String> {
        val dict = when (lang) {
            KeyboardLang.ENGLISH -> enWords
            KeyboardLang.ROMANIAN -> roWords
            KeyboardLang.RUSSIAN -> ruWords
        }
        val q = currentWord.trim().lowercase()
        if (q.isEmpty()) {
            return when (lang) {
                KeyboardLang.ENGLISH -> listOf("the", "on", "see")
                KeyboardLang.ROMANIAN -> listOf("salut", "da", "bine")
                KeyboardLang.RUSSIAN -> listOf("привет", "да", "хорошо")
            }
        }
        val matches = dict.filter { it.startsWith(q) }.distinct().take(3)
        return when (matches.size) {
            3 -> listOf(matches[1], matches[0], matches[2])
            2 -> listOf(q, matches[0], matches[1])
            1 -> listOf(q, matches[0], "$q!")
            else -> listOf(q, "$q!", "$q?")
        }
    }
}
