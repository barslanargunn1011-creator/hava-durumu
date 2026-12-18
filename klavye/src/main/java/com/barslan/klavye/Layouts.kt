package com.barslan.klavye

/** Tuş türleri. */
enum class Code { CHAR, SHIFT, DELETE, ENTER, SPACE, TO_SYMBOLS, TO_LETTERS, TO_MORE, TO_NUMPAD, EMOJI, EQUALS }

/** Bir tuş: etiket, genişlik (birim), köşe ipucu ve uzun basınca çıkan seçenekler. */
data class Key(val label: String, val code: Code = Code.CHAR, val w: Float = 1f, val hint: String? = null, val alts: List<String> = emptyList()) {
    val special get() = code != Code.CHAR && code != Code.SPACE
}

enum class Mode { LETTERS, SYMBOLS, MORE, NUMPAD }

private val ALTS = mapOf(
    "a" to "â à á ä ã å æ", "e" to "é è ê ë ę", "i" to "î ï í ì", "ı" to "", "o" to "ô ó ò õ ø œ", "u" to "û ú ù",
    "c" to "ć č", "s" to "ś š ß", "n" to "ñ ń", "y" to "ý ÿ", "z" to "ž ź ż", "l" to "ł", "g" to "ǵ", "ö" to "ó ő", "ü" to "ú ű",
    "1" to "¹ ½ ⅓ ¼", "2" to "² ⅔", "3" to "³ ¾", "0" to "ⁿ ∅",
    "₺" to "$ € £ ¥ ¢", "-" to "– — ·", "(" to "[ { <", ")" to "] } >", "/" to "\\ |", "%" to "‰", "*" to "★ †", "?" to "¿", "!" to "¡",
    "\"" to "“ ” « »", "'" to "‘ ’ ‚"
).mapValues { e -> e.value.split(" ").filter { it.isNotBlank() } }

private fun ch(c: String, hint: String? = null, w: Float = 1f) = Key(c, w = w, hint = hint, alts = listOfNotNull(hint) + (ALTS[c] ?: emptyList()))

val NUMBER_ROW: List<Key> = "1234567890".map { Key(it.toString(), w = 1.2f, alts = ALTS[it.toString()] ?: emptyList()) }

private val SPACE_ROW_LETTERS = listOf(
    Key("?123", Code.TO_SYMBOLS, 1.4f),
    Key(",", alts = listOf("?", "!", "'", "\"", ";", ":", "-")),
    Key("☺", Code.EMOJI),
    Key("Türkçe", Code.SPACE, 6.2f),
    Key(".", alts = listOf("…", "?", "!", ",", "@", "#", "/")),
    Key("↵", Code.ENTER, 1.4f)
)

/** Türkçe Q düzeni (üst sırada uzun basınca rakamlar). */
val LETTERS: List<List<Key>> = listOf(
    "qwertyuıopğü".mapIndexed { i, c -> ch(c.toString(), if (i < 10) "1234567890"[i].toString() else null) },
    "asdfghjklşi".map { ch(it.toString()) },
    listOf(Key("⇧", Code.SHIFT, 1.5f)) + "zxcvbnmöç".map { ch(it.toString()) } + Key("⌫", Code.DELETE, 1.5f),
    SPACE_ROW_LETTERS
)

private val SPACE_ROW_SYMBOLS = listOf(
    Key("ABC", Code.TO_LETTERS, 1.5f), Key(","), Key("1234", Code.TO_NUMPAD), Key(" ", Code.SPACE, 4f), Key("."), Key("↵", Code.ENTER, 1.5f)
)

val SYMBOLS: List<List<Key>> = listOf(
    "1234567890".map { ch(it.toString()) },
    listOf("@", "#", "₺", "_", "&", "-", "+", "(", ")", "/").map { ch(it) },
    listOf(Key("=\\<", Code.TO_MORE, 1.5f)) + listOf("*", "\"", "'", ":", ";", "!", "?").map { ch(it) } + Key("⌫", Code.DELETE, 1.5f),
    SPACE_ROW_SYMBOLS
)

val MORE: List<List<Key>> = listOf(
    listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "∆").map { ch(it) },
    listOf("£", "€", "$", "¢", "^", "°", "=", "{", "}", "\\").map { ch(it) },
    listOf(Key("?123", Code.TO_SYMBOLS, 1.5f)) + listOf("%", "©", "®", "™", "✓", "[", "]").map { ch(it) } + Key("⌫", Code.DELETE, 1.5f),
    SPACE_ROW_SYMBOLS
)

/** Hesap makinesi düzeninde sayısal tuş takımı. */
val NUMPAD: List<List<Key>> = listOf(
    listOf(Key("÷"), Key("7"), Key("8"), Key("9"), Key("⌫", Code.DELETE)),
    listOf(Key("×"), Key("4"), Key("5"), Key("6"), Key("%", alts = listOf("(", ")"))),
    listOf(Key("−"), Key("1"), Key("2"), Key("3"), Key("=", Code.EQUALS)),
    listOf(Key("+"), Key("ABC", Code.TO_LETTERS), Key("0"), Key(",", alts = listOf(".", "(", ")")), Key("↵", Code.ENTER))
)

fun layoutFor(mode: Mode, numberRow: Boolean): List<List<Key>> = when (mode) {
    Mode.LETTERS -> if (numberRow) listOf(NUMBER_ROW) + LETTERS else LETTERS
    Mode.SYMBOLS -> SYMBOLS
    Mode.MORE -> MORE
    Mode.NUMPAD -> NUMPAD
}

/** Basit hesap makinesi: + − × ÷ % ve parantez; virgül ya da nokta ondalık ayırıcı. */
object Calc {
    fun trailingExpression(before: String): String {
        val tail = before.takeLastWhile { it.isDigit() || it in "+-*/×÷−.,()% " }.trimStart()
        return tail.trimStart('+', '*', '/', '×', '÷', ')', ' ')
    }

    fun eval(raw: String): Double? = runCatching {
        val s = raw.replace('×', '*').replace('÷', '/').replace('−', '-').replace(',', '.').replace(" ", "")
        if (s.isEmpty() || s.drop(1).none { it in "+-*/%" } || s.none { it.isDigit() }) return null
        val p = Parser(s)
        val v = p.expr()
        if (p.i != s.length || v.isNaN() || v.isInfinite()) null else v
    }.getOrNull()

    fun format(v: Double): String {
        if (v == Math.rint(v) && kotlin.math.abs(v) < 1e15) return v.toLong().toString()
        return "%.8f".format(java.util.Locale.ROOT, v).trimEnd('0').trimEnd('.').replace('.', ',')
    }

    private class Parser(val s: String) {
        var i = 0
        fun expr(): Double {
            var v = term()
            while (i < s.length && (s[i] == '+' || s[i] == '-')) { val op = s[i++]; val r = term(); v = if (op == '+') v + r else v - r }
            return v
        }
        fun term(): Double {
            var v = factor()
            while (i < s.length && (s[i] == '*' || s[i] == '/')) { val op = s[i++]; val r = factor(); v = if (op == '*') v * r else v / r }
            return v
        }
        fun factor(): Double {
            if (i < s.length && s[i] == '-') { i++; return -factor() }
            var v: Double
            if (i < s.length && s[i] == '(') { i++; v = expr(); if (i < s.length && s[i] == ')') i++ }
            else {
                val start = i
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                v = s.substring(start, i).toDouble()
            }
            while (i < s.length && s[i] == '%') { i++; v /= 100.0 }
            return v
        }
    }
}
