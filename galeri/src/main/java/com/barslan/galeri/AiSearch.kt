package com.barslan.galeri

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

// =====================================================================
// Yapay zekâ ile arama: fotoğraflar telefonun içinde (internetsiz) taranır,
// içindeki nesne ve ortamlar etiketlenir. "kedi", "deniz 2024", "aralık kar",
// "geçen hafta yemek" gibi doğal yazılarla bulunur.
// =====================================================================

object AiIndex {
    private val labels = HashMap<Long, String>()
    var indexed by mutableIntStateOf(0)
    var total by mutableIntStateOf(0)
    private var loaded = false

    private fun file(c: Context) = File(c.filesDir, "ai_etiketler.tsv")

    fun load(c: Context) {
        if (loaded) return
        runCatching { file(c).forEachLine { l -> val i = l.indexOf('\t'); if (i > 0) l.substring(0, i).toLongOrNull()?.let { labels[it] = l.substring(i + 1) } } }
        indexed = labels.size; loaded = true
    }

    private fun save(c: Context) = runCatching {
        file(c).writeText(synchronized(labels) { labels.entries.joinToString("\n") { "${it.key}\t${it.value}" } })
    }

    fun labelsOf(id: Long): String = synchronized(labels) { labels[id].orEmpty() }

    /** Henüz taranmamış fotoğrafları (en yeniden başlayarak) etiketler. */
    suspend fun run(c: Context, media: List<Media>) = withContext(Dispatchers.Default) {
        load(c)
        val photos = media.filter { !it.video && !it.trashed }
        total = photos.size
        val todo = photos.filter { synchronized(labels) { it.id !in labels } }
        val done0 = photos.size - todo.size
        indexed = done0
        if (todo.isEmpty()) return@withContext
        val labeler = ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.55f).build())
        var n = 0
        for (m in todo) {
            if (!isActive) break
            val bmp = thumbnail(c, m.uri) ?: continue
            val found = runCatching { Tasks.await(labeler.process(InputImage.fromBitmap(bmp, 0))) }.getOrNull() ?: continue
            synchronized(labels) { labels[m.id] = found.joinToString(",") { it.text.lowercase() } }
            n++
            if (n % 10 == 0) indexed = done0 + n
            if (n % 40 == 0) save(c)
        }
        indexed = done0 + n
        save(c)
        runCatching { labeler.close() }
    }
}

/** Türkçe aramayı yapay zekâ etiketlerine (İngilizce) çevirir. */
private val DICT = mapOf(
    "kedi" to "cat", "köpek" to "dog", "kuş" to "bird", "at" to "horse", "inek" to "cattle", "balık" to "fish", "hayvan" to "animal|pet|dog|cat|bird",
    "bebek" to "baby|child|toddler", "çocuk" to "child|baby|toddler", "insan" to "person|people", "kişi" to "person", "selfie" to "selfie|smile|person",
    "gülümseme" to "smile", "yüz" to "face|smile", "aile" to "family|people|child", "düğün" to "wedding|bride", "parti" to "party|event",
    "deniz" to "sea|ocean|beach|water|sand", "plaj" to "beach|sand|sea", "göl" to "lake|water", "nehir" to "river|water", "su" to "water|pool|sea|lake",
    "havuz" to "pool|swimming", "dağ" to "mountain|hill|cliff", "orman" to "forest|tree|jungle", "ağaç" to "tree|forest|plant", "çiçek" to "flower|petal|plant",
    "bitki" to "plant|flower|leaf", "bahçe" to "garden|plant|flower|lawn", "çim" to "grass|lawn", "kar" to "snow|winter|ice", "kış" to "snow|winter",
    "gökyüzü" to "sky|cloud", "bulut" to "cloud|sky", "güneş" to "sun|sunset|sky", "gün batımı" to "sunset|dusk", "gece" to "night|dark", "ay" to "moon",
    "araba" to "car|vehicle|wheel", "araç" to "car|vehicle", "otobüs" to "bus|vehicle", "bisiklet" to "bicycle", "motosiklet" to "motorcycle", "uçak" to "airplane|aircraft",
    "gemi" to "boat|ship", "tekne" to "boat", "tren" to "train", "yol" to "road|street", "sokak" to "street|road|city", "şehir" to "city|building|skyscraper|street",
    "bina" to "building|skyscraper|house", "ev" to "house|room|home", "oda" to "room|bedroom|couch|bed", "mutfak" to "kitchen", "yatak" to "bed|bedroom",
    "masa" to "table|desk", "koltuk" to "couch|chair", "cami" to "mosque|temple|building", "kilise" to "church|building", "köprü" to "bridge",
    "yemek" to "food|dish|meal|cuisine|lunch|dinner", "tatlı" to "dessert|cake|cookie|sweet", "pasta" to "cake|dessert", "kahve" to "coffee|cup|drink",
    "çay" to "tea|cup|drink", "içecek" to "drink|cup|bottle", "meyve" to "fruit", "ekmek" to "bread", "pizza" to "pizza", "kahvaltı" to "breakfast|food",
    "spor" to "sports|stadium|ball|team", "futbol" to "soccer|football|stadium|ball", "stadyum" to "stadium|crowd", "top" to "ball", "konser" to "concert|stage|musical",
    "müzik" to "musical|instrument|guitar", "gitar" to "guitar", "telefon" to "mobile phone|phone", "bilgisayar" to "computer|laptop|keyboard|monitor",
    "ekran" to "screenshot|monitor|television|computer", "televizyon" to "television", "kitap" to "book|paper", "yazı" to "text|paper|document|poster",
    "belge" to "paper|text|document", "fatura" to "paper|text|receipt", "kıyafet" to "clothing|dress|jacket|shirt", "elbise" to "dress", "ayakkabı" to "shoe|footwear",
    "gözlük" to "glasses|sunglasses", "şapka" to "hat|cap", "oyuncak" to "toy|doll", "tatil" to "beach|vacation|sea|pool|resort", "yolculuk" to "vacation|road|car|airplane",
    "doğa" to "nature|tree|mountain|forest|lake|sky", "manzara" to "landscape|sky|mountain|sea", "hediye" to "gift|present", "doğum günü" to "birthday|cake|party",
    "mum" to "candle", "bayrak" to "flag", "saat" to "clock|watch", "ışık" to "light|lamp", "karanlık" to "night|dark", "sanat" to "art|painting|sculpture"
)

private val MONTHS = listOf("ocak", "şubat", "mart", "nisan", "mayıs", "haziran", "temmuz", "ağustos", "eylül", "ekim", "kasım", "aralık")

/** Doğal dildeki aramayı fotoğrafla eşleştirir (bütün kelimeler uymalı). */
fun aiMatch(m: Media, query: String): Boolean {
    val tr = Locale("tr", "TR")
    var q = query.lowercase(tr).trim()
    if (q.isBlank()) return true
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(m.date).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    // Tarih ifadeleri
    val datePhrases = mapOf("bugün" to (day == today), "dün" to (day == today.minusDays(1)), "geçen hafta" to (day.isAfter(today.minusDays(8))),
        "bu hafta" to (day.isAfter(today.minusDays(7))), "bu ay" to (day.year == today.year && day.monthValue == today.monthValue),
        "geçen ay" to (day.withDayOfMonth(1) == today.minusMonths(1).withDayOfMonth(1)), "bu yıl" to (day.year == today.year),
        "geçen yıl" to (day.year == today.year - 1))
    for ((p, ok) in datePhrases) if (q.contains(p)) { if (!ok) return false; q = q.replace(p, " ") }
    // İki kelimelik sözlük ifadeleri önce
    val labels = AiIndex.labelsOf(m.id)
    val hay = (labels + " " + m.name + " " + m.album + " " + m.folder).lowercase(tr)
    for (phrase in DICT.keys.filter { ' ' in it }) if (q.contains(phrase)) {
        if (DICT[phrase]!!.split('|').none { labels.contains(it) }) return false
        q = q.replace(phrase, " ")
    }
    for (w in q.split(' ', ',').map { it.trim() }.filter { it.isNotBlank() && it !in setOf("ve", "ile", "fotoğraf", "fotoğrafları", "resim", "resimleri", "olan", "de", "da") }) {
        val ok = when {
            w.length == 4 && w.all(Char::isDigit) -> day.year == w.toInt()
            w in MONTHS -> day.monthValue == MONTHS.indexOf(w) + 1
            w == "video" || w == "videolar" -> m.video
            w == "ekran" || w == "ss" -> m.folder.contains("screenshot", true) || labels.contains("screenshot")
            w == "favori" || w == "favoriler" -> m.favorite
            w == "whatsapp" -> m.folder.contains("whatsapp", true)
            else -> {
                val root = DICT.keys.firstOrNull { k -> ' ' !in k && (w == k || (w.startsWith(k) && k.length >= 3)) }
                if (root != null) DICT[root]!!.split('|').any { labels.contains(it) } || hay.contains(w)
                else hay.contains(w)
            }
        }
        if (!ok) return false
    }
    return true
}

/** Arama kutusunun altında gösterilen öneriler. */
val AI_SUGGESTIONS = listOf("kedi", "deniz", "yemek", "kar", "bebek", "araba", "gün batımı", "çiçek", "bu yıl", "geçen ay")
