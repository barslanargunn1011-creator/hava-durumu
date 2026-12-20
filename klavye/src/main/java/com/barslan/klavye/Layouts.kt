package com.barslan.klavye

/** Tuş türleri */
enum class K { CHAR, SHIFT, DEL, SPACE, ENTER, SYM, SYM2, ABC, EMOJI, NUM }

/** Bir tuş. w: genişlik birimi (harf tuşu = 1). out: basınca yazılacak metin. */
data class Key(
    val label: String,
    val type: K = K.CHAR,
    val w: Float = 1f,
    val hint: String? = null,
    val popup: List<String> = emptyList(),
    val out: String = label
)

/** Bir satır: başına boşluk (birim) eklenebilir. */
data class Row(val keys: List<Key>, val pad: Float = 0f)

object Layouts {
    private val popups = mapOf(
        "q" to listOf("1"), "w" to listOf("2"), "e" to listOf("3", "é", "è", "ê", "ë", "€"), "r" to listOf("4"), "t" to listOf("5"),
        "y" to listOf("6", "ý"), "u" to listOf("7", "û", "ù", "ú"), "ı" to listOf("8"), "o" to listOf("9", "ô", "ò", "ó", "õ", "ø", "œ"),
        "p" to listOf("0"), "a" to listOf("â", "à", "á", "ä", "ã", "å", "æ"), "s" to listOf("ß", "ś", "š"), "i" to listOf("î", "ï", "ì", "í"),
        "c" to listOf("ć", "č"), "n" to listOf("ñ", "ń"), "z" to listOf("ž", "ź", "ż"), "l" to listOf("ł"), "d" to listOf("đ"),
        "ö" to listOf("ő"), "ü" to listOf("ű"), "g" to listOf("ǵ")
    )
    private val hints = mapOf("q" to "1", "w" to "2", "e" to "3", "r" to "4", "t" to "5", "y" to "6", "u" to "7", "ı" to "8", "o" to "9", "p" to "0")

    private fun letters(s: String) = s.split(" ").map { Key(it, hint = hints[it], popup = popups[it] ?: emptyList()) }

    val PERIOD_POPUP = listOf("?", "!", ",", ";", ":", "'", "\"", "-", "(", ")", "/", "@", "#", "&", "%", "…")

    fun bottom(sym: Boolean, enterLabel: String) = Row(listOf(
        if (sym) Key("ABC", K.ABC, 1.5f) else Key("?123", K.SYM, 1.5f),
        Key(",", popup = listOf("!", "?", ";", ":")),
        Key("☺", K.EMOJI),
        Key("Türkçe", K.SPACE, 5f, out = " "),
        Key(".", popup = PERIOD_POPUP),
        Key(enterLabel, K.ENTER, 1.5f, out = "\n")
    ))

    val NUMBER_ROW = Row("1 2 3 4 5 6 7 8 9 0".split(" ").map { Key(it) })

    fun letters(numberRow: Boolean, enter: String): List<Row> = listOfNotNull(
        if (numberRow) NUMBER_ROW else null,
        Row(letters("q w e r t y u ı o p ğ ü")),
        Row(letters("a s d f g h j k l ş i"), pad = 0.5f),
        Row(listOf(Key("⇧", K.SHIFT, 1.5f)) + letters("z x c v b n m ö ç") + Key("⌫", K.DEL, 1.5f)),
        bottom(false, enter)
    )

    fun symbols(enter: String) = listOf(
        Row("1 2 3 4 5 6 7 8 9 0".split(" ").map { Key(it, popup = when (it) {
            "1" -> listOf("¹", "½", "⅓", "¼"); "2" -> listOf("²", "⅔"); "3" -> listOf("³", "¾"); "0" -> listOf("ⁿ", "∅"); else -> emptyList() }) }),
        Row(listOf("@", "#", "₺", "_", "&", "-", "+", "(", ")", "/").map { Key(it, popup = when (it) {
            "₺" -> listOf("$", "€", "£", "¥", "¢"); "-" -> listOf("–", "—", "·"); "+" -> listOf("±"); "(" -> listOf("<", "{", "["); ")" -> listOf(">", "}", "]"); else -> emptyList() }) }),
        Row(listOf(Key("=\\<", K.SYM2, 1.5f)) + listOf("*", "\"", "'", ":", ";", "!", "?").map { Key(it, popup = when (it) {
            "\"" -> listOf("“", "”", "„", "«", "»"); "'" -> listOf("‘", "’", "‚", "‹", "›"); "!" -> listOf("¡"); "?" -> listOf("¿"); "*" -> listOf("★", "†", "‡"); else -> emptyList() }) } +
            Key("⌫", K.DEL, 1.5f), pad = 0f),
        bottom(true, enter)
    )

    fun symbols2(enter: String) = listOf(
        Row("~ ` | • √ π ÷ × ¶ ∆".split(" ").map { Key(it) }),
        Row("£ € $ ¢ ^ ° = { } \\".split(" ").map { Key(it) }),
        Row(listOf(Key("?123", K.SYM, 1.5f)) + "% © ® ™ ✓ [ ]".split(" ").map { Key(it) } + Key("⌫", K.DEL, 1.5f)),
        bottom(true, enter)
    )

    fun numpad(phone: Boolean, enter: String) = listOf(
        Row(listOf(Key("1"), Key("2"), Key("3"), Key(if (phone) "+" else "-", popup = listOf("+", "-", "*", "/")))),
        Row(listOf(Key("4"), Key("5"), Key("6"), Key("␣", K.SPACE, out = " "))),
        Row(listOf(Key("7"), Key("8"), Key("9"), Key("⌫", K.DEL))),
        Row(listOf(Key(if (phone) "*" else ",", popup = listOf("#", "(", ")")), Key("0", popup = listOf("+")), Key(if (phone) "#" else "."), Key(enter, K.ENTER, out = "\n")))
    )
}
