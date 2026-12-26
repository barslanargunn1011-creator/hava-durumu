package com.expressive.keyboard

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Paint as AndroidPaint
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.BitSet
import java.util.concurrent.ConcurrentHashMap

// ============================================================================
// ЭМОДЗИ: КАТАЛОГ UNICODE 18, ПОИСК, ТОНА КОЖИ И ВСТРОЕННЫЕ СТИЛИ
// Каталог и листы стилей собираются скриптом tools/emoji/build_emoji.py.
// ============================================================================

@Immutable
class EmojiItem(
    val emoji: String,
    /** Номер в листах стилей; у вариантов тона номера идут сразу после основного. */
    val index: Int,
    val variants: List<String>,
    val nameEn: String,
    val nameRu: String,
    /** Имена и ключевые слова в нижнем регистре, слова через пробел — для поиска. */
    val haystack: String,
    /** Системный шрифт умеет рисовать этот эмодзи (новые эмодзи на старом Android — нет). */
    val system: Boolean
) {
    // Имена в нижнем регистре считаются один раз при загрузке каталога: поиск идёт на каждую введённую букву,
    // и раньше lowercase() вызывался для каждого из ~3800 эмодзи на каждый запрос.
    val nameEnLower: String = nameEn.lowercase()
    val nameRuLower: String = nameRu.lowercase()
}

@Immutable
data class EmojiCategory(val id: String, val icon: String, val items: List<EmojiItem>) {
    val title: String get() = tr(TITLES[id] ?: id)

    companion object {
        val TITLES = mapOf(
            "smileys" to "Смайлы и эмоции", "people" to "Люди", "nature" to "Животные и природа",
            "food" to "Еда и напитки", "travel" to "Путешествия и места", "activities" to "Занятия",
            "objects" to "Предметы", "symbols" to "Символы", "flags" to "Флаги"
        )
        val ICONS = mapOf(
            "smileys" to "😀", "people" to "👋", "nature" to "🐻", "food" to "🍔", "travel" to "✈️",
            "activities" to "⚽", "objects" to "💡", "symbols" to "💕", "flags" to "🏳️"
        )
    }
}

object EmojiCatalog {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + BackgroundErrors)
    var categories by mutableStateOf<List<EmojiCategory>>(emptyList())
        private set
    @Volatile private var started = false
    /** Эмодзи и его варианты (с FE0F и без) → номер в листах. */
    @Volatile private var indices: Map<String, Int> = emptyMap()
    @Volatile private var items: Map<String, EmojiItem> = emptyMap()
    /** Плоский список основных эмодзи: поиск не обходит категории и списки вариантов. */
    @Volatile private var allItems: List<EmojiItem> = emptyList()
    /** Слово → лучший эмодзи для подсказки в строке подсказок (как на iPhone). */
    @Volatile private var wordIndex: Map<String, String> = emptyMap()

    /** Панель эмодзи открыта — грузить сейчас же, без отсрочки. */
    @Volatile private var urgent = false

    /**
     * Каталог (≈3800 эмодзи с проверкой, какие умеет рисовать система) собирается в фоне. При запуске клавиатуры —
     * с отсрочкой, чтобы не мешать первым нажатиям; если панель эмодзи открыли раньше — сразу.
     */
    fun warmUp(context: Context, now: Boolean = false) {
        if (now) urgent = true
        if (started) return
        started = true
        val app = context.applicationContext
        scope.launch {
            var waited = 0
            while (!urgent && waited < 4000) {
                delay(100)
                waited += 100
            }
            val list = runCatching { load(app) }.getOrDefault(emptyList())
            withContext(Dispatchers.Main) { categories = list }
        }
    }

    private fun load(context: Context): List<EmojiCategory> {
        val paint = AndroidPaint()
        val out = ArrayList<EmojiCategory>()
        val idx = HashMap<String, Int>(8192)
        val byEmoji = HashMap<String, EmojiItem>(4096)
        val flat = ArrayList<EmojiItem>(4096)
        var group: String? = null
        var groupItems = ArrayList<EmojiItem>()
        var n = 0
        fun flush() {
            val g = group ?: return
            out += EmojiCategory(g, EmojiCategory.ICONS[g] ?: "😀", groupItems)
        }
        context.assets.open("emoji/emoji.txt").bufferedReader().useLines { lines ->
            for (line in lines) {
                if (line.isEmpty()) continue
                // заголовок — «#symbols»; строка эмодзи #️⃣ тоже начинается с «#», но после неё табуляция.
                // Раньше она открывала лишнюю вкладку «😀» перед флагами, и иконки вкладок в настройках съезжали на одну
                if (line[0] == '#' && line.length > 1 && line.indexOf('\t') < 0 && line[1].isLetter()) {
                    flush()
                    group = line.substring(1)
                    groupItems = ArrayList()
                    continue
                }
                val p = line.split('\t')
                if (p.size < 5) continue
                val emoji = p[0]
                val variants = if (p[1].isEmpty()) emptyList() else p[1].split(' ')
                val hay = " " + (p[2] + " " + p[3] + " " + p[4]).lowercase().replace(" | ", " ") + " "
                val ok = runCatching { paint.hasGlyph(emoji) }.getOrDefault(true)
                // Optional field: number of original sprite slots for tones, or -1
                // if the base was also added after the sprite sheets were built.
                val spriteVariants = p.getOrNull(5)?.toIntOrNull() ?: variants.size
                val item = EmojiItem(emoji, if (spriteVariants >= 0) n else -1, variants, p[2], p[3], hay, ok)
                groupItems += item
                flat += item
                byEmoji[emoji] = item
                if (spriteVariants >= 0) {
                    idx[emoji] = n
                    idx.putIfAbsent(emoji.replace("️", ""), n)
                    n++
                }
                for ((i, v) in variants.withIndex()) {
                    byEmoji[v] = item
                    if (i >= spriteVariants) continue
                    idx[v] = n
                    idx.putIfAbsent(v.replace("️", ""), n)
                    n++
                }
            }
        }
        flush()
        indices = idx
        items = byEmoji
        allItems = flat
        wordIndex = buildWordIndex(flat)
        return out
    }

    private val STOP_WORDS = setOf(
        "face", "person", "people", "sign", "button", "symbol", "mark", "with", "and", "the", "for", "from", "into",
        "over", "under", "hand", "hands", "man", "woman", "boy", "girl", "open", "closed", "light", "dark", "medium",
        "skin", "tone", "flag", "small", "large", "big", "little", "white", "black", "red", "blue", "green", "yellow",
        "orange", "purple", "brown", "right", "left", "down", "back", "next", "very", "just", "that", "this", "what",
        "yüz", "yüzü", "kişi", "insan", "insanlar", "işaret", "işareti", "simge", "sembol", "düğme", "düğmesi", "ile", "için", "ama", "bir", "bu", "ne", "nasıl", "kim", "her",
        "çok", "daha", "sadece", "var", "yok", "olan", "gibi", "ve", "veya", "göz", "gözler", "gözlü", "ağız", "açık", "kapalı", "beyaz", "siyah", "kırmızı", "mavi", "yeşil", "sarı",
        "sağ", "sol", "aşağı", "yukarı", "ten", "orta", "koyu", "erkek", "kadın", "kız", "oğlan", "bayrak", "bayrağı", "küçük", "büyük", "yan", "iki", "üç", "yeni", "eski", "geri", "ileri", "el", "eller"
    )

    /** Самые частые слова (EN + RU) → эталонный эмодзи; работают мгновенно, ещё до полной загрузки каталога. */
    private val CURATED_EMOJI_WORDS: Map<String, String> = mapOf(
        // эмоции и реакции (EN)
        "love" to "❤️", "heart" to "❤️", "hearts" to "💕", "brokenheart" to "💔",
        "fire" to "🔥", "lit" to "🔥", "hot" to "🥵", "cold" to "🥶", "freeze" to "🥶",
        "laugh" to "😂", "laughing" to "😂", "haha" to "😂", "hahaha" to "😂", "lol" to "😂", "lmao" to "🤣", "rofl" to "🤣",
        "smile" to "😊", "happy" to "😊", "glad" to "😊", "joy" to "😊", "blush" to "😊",
        "sad" to "😢", "cry" to "😭", "crying" to "😭", "tears" to "😭", "sob" to "😭",
        "angry" to "😠", "mad" to "😡", "rage" to "🤬", "annoyed" to "😒",
        "cool" to "😎", "awesome" to "🤩", "amazing" to "🤩", "wow" to "😮", "omg" to "😱", "shock" to "😱", "scared" to "😨",
        "kiss" to "😘", "hug" to "🤗", "hugs" to "🤗", "wink" to "😉", "angel" to "😇", "devil" to "😈",
        "sleep" to "😴", "sleepy" to "😴", "tired" to "🥱", "yawn" to "🥱", "goodnight" to "🌙", "night" to "🌙",
        "think" to "🤔", "thinking" to "🤔", "hmm" to "🤔", "shrug" to "🤷", "facepalm" to "🤦",
        "sick" to "🤒", "ill" to "🤒", "vomit" to "🤮", "nerd" to "🤓", "clown" to "🤡", "ghost" to "👻", "skull" to "💀", "dead" to "💀",
        "mindblown" to "🤯", "melt" to "🫠", "melting" to "🫠", "salute" to "🫡", "party" to "🥳", "celebrate" to "🎉",
        "ok" to "👌", "okay" to "👌", "yes" to "👍", "yeah" to "👍", "yep" to "👍", "no" to "👎", "nope" to "👎",
        "thanks" to "🙏", "thank" to "🙏", "please" to "🙏", "pray" to "🙏", "sorry" to "🙏",
        "hi" to "👋", "hello" to "👋", "hey" to "👋", "bye" to "👋", "goodbye" to "👋", "wave" to "👋",
        "clap" to "👏", "bravo" to "👏", "strong" to "💪", "gym" to "💪", "muscle" to "💪", "eyes" to "👀", "look" to "👀",
        "100" to "💯", "hundred" to "💯", "poop" to "💩", "check" to "✅", "done" to "✅", "warning" to "⚠️",
        // еда, природа, вещи (EN)
        "birthday" to "🎂", "cake" to "🍰", "gift" to "🎁", "present" to "🎁", "balloon" to "🎈",
        "pizza" to "🍕", "burger" to "🍔", "fries" to "🍟", "sushi" to "🍣", "taco" to "🌮", "pasta" to "🍝",
        "coffee" to "☕", "tea" to "🍵", "beer" to "🍺", "wine" to "🍷", "cocktail" to "🍸", "water" to "💧",
        "apple" to "🍎", "banana" to "🍌", "strawberry" to "🍓", "cherry" to "🍒", "peach" to "🍑", "watermelon" to "🍉",
        "chocolate" to "🍫", "cookie" to "🍪", "donut" to "🍩", "icecream" to "🍦", "candy" to "🍬", "food" to "🍽️",
        "cat" to "🐱", "kitty" to "🐱", "kitten" to "🐱", "dog" to "🐶", "puppy" to "🐶",
        "bear" to "🐻", "panda" to "🐼", "fox" to "🦊", "lion" to "🦁", "tiger" to "🐯", "monkey" to "🐵",
        "frog" to "🐸", "duck" to "🦆", "chicken" to "🐔", "penguin" to "🐧", "bird" to "🐦", "butterfly" to "🦋",
        "fish" to "🐟", "whale" to "🐳", "shark" to "🦈", "unicorn" to "🦄", "dragon" to "🐉", "bee" to "🐝", "snake" to "🐍",
        "sun" to "☀️", "sunny" to "☀️", "moon" to "🌙", "star" to "⭐", "stars" to "✨", "sparkle" to "✨",
        "rain" to "🌧️", "snow" to "❄️", "cloud" to "☁️", "rainbow" to "🌈", "lightning" to "⚡", "thunder" to "⚡",
        "flower" to "🌸", "flowers" to "💐", "rose" to "🌹", "tree" to "🌳", "earth" to "🌍", "world" to "🌍",
        "music" to "🎵", "song" to "🎶", "guitar" to "🎸", "piano" to "🎹", "headphones" to "🎧", "mic" to "🎤",
        "car" to "🚗", "bus" to "🚌", "train" to "🚆", "plane" to "✈️", "flight" to "✈️", "rocket" to "🚀", "bike" to "🚲",
        "home" to "🏠", "house" to "🏠", "work" to "💼", "office" to "🏢", "school" to "🏫", "hospital" to "🏥",
        "money" to "💸", "cash" to "💵", "dollar" to "💵", "rich" to "🤑", "diamond" to "💎", "crown" to "👑", "king" to "👑", "queen" to "👑",
        "phone" to "📱", "call" to "📞", "laptop" to "💻", "computer" to "💻", "camera" to "📷", "photo" to "📸",
        "movie" to "🎬", "film" to "🎬", "game" to "🎮", "gaming" to "🎮", "book" to "📖", "books" to "📚",
        "time" to "⏰", "clock" to "🕒", "alarm" to "⏰", "calendar" to "📅", "idea" to "💡", "lock" to "🔒", "key" to "🔑",
        "football" to "⚽", "soccer" to "⚽", "basketball" to "🏀", "tennis" to "🎾", "trophy" to "🏆", "medal" to "🏅",
        // Türkçe sık kelimeler
        "seviyorum" to "❤️", "aşk" to "❤️", "aşkım" to "❤️", "kalp" to "❤️", "canım" to "❤️", "sevgi" to "❤️", "sevgilim" to "😍", "özledim" to "🥺",
        "ateş" to "🔥", "yangın" to "🔥", "sıcak" to "🥵", "soğuk" to "🥶", "üşüdüm" to "🥶", "haha" to "😂", "hahaha" to "😂", "ahaha" to "😂",
        "komik" to "😂", "gülmek" to "😂", "güldüm" to "😂", "öldüm" to "🤣", "mutlu" to "😊", "mutluyum" to "😊", "gülümse" to "😊", "sevindim" to "😊",
        "üzgün" to "😢", "üzgünüm" to "😢", "üzüldüm" to "😢", "ağlıyorum" to "😭", "ağladım" to "😭", "kızgın" to "😠", "sinir" to "😡", "sinirli" to "😡",
        "süper" to "🤩", "harika" to "🤩", "mükemmel" to "🤩", "muhteşem" to "🤩", "havalı" to "😎", "vay" to "😮", "şok" to "😱", "korktum" to "😨",
        "öpüyorum" to "😘", "öptüm" to "😘", "öpücük" to "😘", "sarılmak" to "🤗", "sarılıyorum" to "🤗", "melek" to "😇", "şeytan" to "😈", "uyku" to "😴",
        "uyuyorum" to "😴", "uykum" to "😴", "yorgun" to "🥱", "yorgunum" to "🥱", "yoruldum" to "🥱", "düşünüyorum" to "🤔", "acaba" to "🤔", "hasta" to "🤒",
        "hastayım" to "🤒", "palyaço" to "🤡", "hayalet" to "👻", "kutlu" to "🎉", "kutlama" to "🎉", "tebrikler" to "🎉", "tebrik" to "🎉", "yaşasın" to "🥳",
        "doğumgünü" to "🎂", "doğum" to "🎂", "pasta" to "🎂", "hediye" to "🎁", "tamam" to "👌", "tamamdır" to "👌", "evet" to "👍", "olur" to "👍",
        "hayır" to "👎", "olmaz" to "👎", "teşekkürler" to "🙏", "teşekkür" to "🙏", "sağol" to "🙏", "sağolun" to "🙏", "lütfen" to "🙏", "amin" to "🤲",
        "inşallah" to "🤲", "dua" to "🤲", "merhaba" to "👋", "selam" to "👋", "selamlar" to "👋", "görüşürüz" to "👋", "hoşçakal" to "👋", "günaydın" to "☀️",
        "geceler" to "🌙", "gece" to "🌙", "bravo" to "👏", "alkış" to "👏", "helal" to "👏", "güç" to "💪", "spor" to "💪", "bak" to "👀",
        "gördüm" to "👀", "dikkat" to "⚠️", "bitti" to "✅", "hazır" to "✅", "hamburger" to "🍔", "kahve" to "☕", "çay" to "🍵", "bira" to "🍺",
        "rakı" to "🥂", "şarap" to "🍷", "su" to "💧", "elma" to "🍎", "muz" to "🍌", "çilek" to "🍓", "karpuz" to "🍉", "çikolata" to "🍫",
        "dondurma" to "🍦", "yemek" to "🍽️", "kahvaltı" to "🍳", "ekmek" to "🍞", "döner" to "🌯", "dürüm" to "🌯", "balık" to "🐟", "kedi" to "🐱",
        "köpek" to "🐶", "ayı" to "🐻", "tilki" to "🦊", "aslan" to "🦁", "kaplan" to "🐯", "maymun" to "🐵", "kurbağa" to "🐸", "tavuk" to "🐔",
        "kuş" to "🐦", "kartal" to "🦅", "kelebek" to "🦋", "arı" to "🐝", "yılan" to "🐍", "güneş" to "☀️", "ay" to "🌙", "yıldız" to "⭐",
        "yağmur" to "🌧️", "kar" to "❄️", "bulut" to "☁️", "gökkuşağı" to "🌈", "şimşek" to "⚡", "çiçek" to "🌸", "çiçekler" to "💐", "gül" to "🌹",
        "ağaç" to "🌳", "dünya" to "🌍", "deniz" to "🌊", "plaj" to "🏖️", "tatil" to "🏖️", "müzik" to "🎵", "şarkı" to "🎶", "gitar" to "🎸",
        "araba" to "🚗", "otobüs" to "🚌", "metro" to "🚇", "tren" to "🚆", "uçak" to "✈️", "roket" to "🚀", "bisiklet" to "🚲", "taksi" to "🚕",
        "ev" to "🏠", "evde" to "🏠", "evdeyim" to "🏠", "iş" to "💼", "işteyim" to "💼", "okul" to "🏫", "hastane" to "🏥", "cami" to "🕌",
        "para" to "💸", "zengin" to "🤑", "elmas" to "💎", "taç" to "👑", "kral" to "👑", "telefon" to "📱", "bilgisayar" to "💻", "fotoğraf" to "📸",
        "film" to "🎬", "oyun" to "🎮", "kitap" to "📖", "saat" to "⏰", "takvim" to "📅", "fikir" to "💡", "kilit" to "🔒", "anahtar" to "🔑",
        "futbol" to "⚽", "maç" to "⚽", "gol" to "⚽", "basketbol" to "🏀", "kupa" to "🏆", "türkiye" to "🇹🇷", "ankara" to "🇹🇷", "beşiktaş" to "🦅",
        "bayram" to "🍬", "kına" to "💃", "düğün" to "💍", "nişan" to "💍", "bebek" to "👶"
    )

    private fun buildWordIndex(flat: List<EmojiItem>): Map<String, String> {
        val map = HashMap<String, String>(4096)
        // сначала точные однословные названия (высший приоритет)
        for (it in flat) {
            if (!it.system) continue
            for (name in listOf(it.nameEnLower, it.nameRuLower)) {
                val w = name.trim().replace('ё', 'е')
                if (w.length >= 3 && ' ' !in w && w !in STOP_WORDS) map.putIfAbsent(w, it.emoji)
            }
        }
        // затем отдельные ключевые слова
        for (it in flat) {
            if (!it.system) continue
            for (tok in it.haystack.split(' ')) {
                val w = tok.replace('ё', 'е')
                if (w.length >= 3 && w !in STOP_WORDS && w.all { c -> c.isLetter() }) {
                    map.putIfAbsent(w, it.emoji)
                }
            }
        }
        return map
    }

    /** Подходящий эмодзи для набранного слова (как на клавиатуре Apple). */
    fun suggestForWord(rawWord: String): String? {
        val w = rawWord.trim().kucult()
        if (w.length < 2) return null
        CURATED_EMOJI_WORDS[w]?.let { return it }
        if (w.length < 3) return null
        return wordIndex[w]
    }

    fun indexOf(emoji: String): Int = indices[emoji] ?: indices[emoji.replace("️", "")] ?: -1

    /** Основной эмодзи (для варианта тона — его основа). */
    fun item(emoji: String): EmojiItem? = items[emoji]

    /**
     * Последние запросы: панель поиска пересчитывается на каждую введённую букву, а полный перебор каталога
     * с сортировкой — самая дорогая часть. Кэш маленький, поэтому память не растёт.
     */
    private val cache = object : LinkedHashMap<String, List<EmojiItem>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<EmojiItem>>?): Boolean = size > 24
    }

    /** Разбиение запроса по пробелам без Regex: он компилировался на каждый вызов поиска. */
    private fun words(query: String): List<String> {
        val out = ArrayList<String>(4)
        val sb = StringBuilder()
        for (ch in query) {
            if (ch.isWhitespace()) {
                if (sb.isNotEmpty()) { out += sb.toString(); sb.clear() }
            } else sb.append(ch)
        }
        if (sb.isNotEmpty()) out += sb.toString()
        return out
    }

    /** Поиск по названиям и ключевым словам на английском и русском: «кот», «heart», «смех». */
    fun search(query: String, limit: Int = 120): List<EmojiItem> {
        val tokens = words(query.trim().kucult())
        val list = allItems
        if (tokens.isEmpty() || list.isEmpty()) return emptyList()
        val key = "$limit|${tokens.joinToString(" ")}"
        synchronized(cache) { cache[key] }?.let { return it }
        val scored = ArrayList<Pair<Int, EmojiItem>>()
        for (it in list) {
            var score = 0
            for (t in tokens) {
                val s = when {
                    it.nameRuLower == t || it.nameEnLower == t -> 0
                    it.haystack.contains(" $t ") -> 1
                    it.haystack.contains(" $t") -> 2
                    it.haystack.contains(t) -> 4
                    else -> -1
                }
                if (s < 0) { score = -1; break }
                score += s
            }
            if (score >= 0) scored += score to it
        }
        val result = scored.sortedWith(compareBy({ it.first }, { it.second.index })).take(limit).map { it.second }
        synchronized(cache) { cache[key] = result }
        return result
    }
}

/** Встроенные стили эмодзи — картинки в листах 16×16, чтобы не скачивать шрифты. */
object EmojiStyles {
    const val SYSTEM = "SYSTEM"
    const val CUSTOM = "CUSTOM"
    private const val CELL = 64
    private const val GRID = 16

    /** id → (название, лицензия). */
    val builtIn: List<Triple<String, String, String>> = listOf(
        Triple("twemoji", "Twemoji (Discord, X)", "CC-BY 4.0"),
        Triple("noto", "Gboard (Google Noto)", "OFL")
    )

    const val NOTO = "noto"

    /** Yazı tipinin yayımından sonra eklenen emojiler: yalnızca telefonda varsa gösterilir. */
    private val NOTO_YOK = setOf(0x1FAEB, 0x1FAEA, 0x1FAEF, 0x1FAF9, 0x1FAFA, 0x1FAC8, 0x1FACD, 0x1FACC, 0x1FADD, 0x1F6D8, 0x1F6D9, 0x1FA8B, 0x1FA8A, 0x1FA8E, 0x1FA8C, 0x1FA8D)
    fun notoda(emoji: String) = emoji.codePointAt(0) !in NOTO_YOK

    fun isImageStyle(style: String) = style != NOTO && builtIn.any { it.first == style }

    private val have = ConcurrentHashMap<String, BitSet>()
    private val sheets = LruCache<String, ImageBitmap>(4)

    private fun index(context: Context, style: String): BitSet = have.getOrPut(style) {
        val bits = BitSet()
        runCatching {
            val s = context.assets.open("emoji/$style/index.txt").bufferedReader().use { it.readText() }
            for (i in s.indices) if (s[i] == '1') bits.set(i)
        }
        bits
    }

    fun has(context: Context, style: String, index: Int): Boolean = index >= 0 && index(context, style).get(index)

    fun cached(style: String, sheet: Int): ImageBitmap? = sheets.get("$style/$sheet")

    suspend fun sheet(context: Context, style: String, sheet: Int): ImageBitmap? {
        val key = "$style/$sheet"
        sheets.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            sheets.get(key) ?: runCatching {
                context.assets.open("emoji/$key.webp").use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
            }.getOrNull()?.also { sheets.put(key, it) }
        }
    }

    fun srcOffset(index: Int): IntOffset {
        val i = index % (GRID * GRID)
        return IntOffset((i % GRID) * CELL, (i / GRID) * CELL)
    }

    val srcSize = IntSize(CELL, CELL)
}

/** Стиль эмодзи из настроек: встроенный набор картинок, свой шрифт или системный шрифт. */
@Composable
fun EmojiGlyph(emoji: String, size: Dp, style: String, font: FontFamily?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val index = remember(emoji, EmojiCatalog.categories) { EmojiCatalog.indexOf(emoji) }
    val image = EmojiStyles.isImageStyle(style) && EmojiStyles.has(context, style, index)
    if (image) {
        val sheetNo = index / 256
        val sheet by produceState(EmojiStyles.cached(style, sheetNo), style, sheetNo) {
            if (value == null) value = EmojiStyles.sheet(context, style, sheetNo)
        }
        val s = sheet
        if (s != null) {
            val src = EmojiStyles.srcOffset(index)
            Canvas(modifier.size(size)) {
                drawImage(
                    s, srcOffset = src, srcSize = EmojiStyles.srcSize,
                    dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.Medium
                )
            }
            return
        }
    }
    val aile = when {
        style == EmojiStyles.CUSTOM -> font
        style == EmojiStyles.NOTO && EmojiStyles.notoda(emoji) -> remember(context) { FontRepository.noto(context) }
        else -> null
    }
    // boy yalnızca ayardan gelir: telefonun yazı ölçeği küçükse emoji de küçülüyordu
    val boy = with(LocalDensity.current) { (size * 0.78f).toSp() }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Text(emoji, fontSize = boy, fontFamily = aile, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
    }
}
