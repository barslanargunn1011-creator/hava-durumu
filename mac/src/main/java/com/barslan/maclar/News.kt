package com.barslan.maclar

import android.util.Xml
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.xmlpull.v1.XmlPullParser

data class Source(val name: String, val url: String, val world: Boolean, val lang: String = "")
data class Article(val title: String, val summary: String, val link: String, val image: String, val time: Long, val source: String)

/** Kamuya açık RSS akışları: başlık ve özet gösterilir, haberin tamamı kendi sitesinde açılır. */
val SOURCES = listOf(
    Source("TRT Haber", "https://www.trthaber.com/spor_articles.rss", false),
    Source("Anadolu Ajansı", "https://www.aa.com.tr/tr/rss/default?cat=spor", false),
    Source("NTV", "https://www.ntv.com.tr/spor.rss", false),
    Source("Hürriyet", "https://www.hurriyet.com.tr/rss/spor", false),
    Source("Sabah", "https://www.sabah.com.tr/rss/spor.xml", false),
    Source("Milliyet", "https://www.milliyet.com.tr/rss/rssnew/sporrss.xml", false),
    Source("Habertürk", "https://www.haberturk.com/rss/spor.xml", false),
    Source("Sözcü", "https://www.sozcu.com.tr/feeds-rss-category-spor", false),
    Source("Fotomaç", "https://www.fotomac.com.tr/rss/anasayfa.xml", false),
    Source("BBC Sport", "https://feeds.bbci.co.uk/sport/football/rss.xml", true, "EN"),
    Source("The Guardian", "https://www.theguardian.com/football/rss", true, "EN"),
    Source("Sky Sports", "https://www.skysports.com/rss/12040", true, "EN"),
    Source("ESPN", "https://www.espn.com/espn/rss/soccer/news", true, "EN"),
    Source("Marca", "https://e00-marca.uecdn.es/rss/futbol/primera-division.xml", true, "ES"),
    Source("AS", "https://feeds.as.com/mrss-s/pages/as/site/as.com/section/futbol/portada/", true, "ES"),
    Source("Gazzetta", "https://www.gazzetta.it/rss/calcio.xml", true, "IT"),
    Source("Kicker", "https://newsfeed.kicker.de/news/fussball", true, "DE"),
    Source("L'Équipe", "https://dwh.lequipe.fr/api/edito/rss?path=/Football/", true, "FR")
)

private val IMG = Regex("""<img[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
private val TAG = Regex("<[^>]+>")

private fun clean(s: String) = android.text.Html.fromHtml(TAG.replace(s, " "), android.text.Html.FROM_HTML_MODE_LEGACY).toString()
    .replace(Regex("\\s+"), " ").trim()

private fun parseDate(s: String): Long = runCatching { ZonedDateTime.parse(s.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
    .recoverCatching { ZonedDateTime.parse(s.trim()).toInstant().toEpochMilli() }
    .recoverCatching { java.time.OffsetDateTime.parse(s.trim()).toInstant().toEpochMilli() }
    .getOrDefault(0L)

/** RSS 2.0 ve Atom akışlarını okur. */
fun parseFeed(xml: String, source: String): List<Article> {
    val out = mutableListOf<Article>()
    val p = Xml.newPullParser()
    p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    p.setInput(xml.trimStart('\uFEFF', ' ', '\n', '\r', '\t').reader())
    var inItem = false
    var title = ""; var link = ""; var desc = ""; var img = ""; var date = ""
    var ev = p.eventType
    while (ev != XmlPullParser.END_DOCUMENT) {
        val name = p.name?.lowercase()
        when (ev) {
            XmlPullParser.START_TAG -> when {
                name == "item" || name == "entry" -> { inItem = true; title = ""; link = ""; desc = ""; img = ""; date = "" }
                !inItem -> {}
                name == "title" -> title = runCatching { p.nextText() }.getOrDefault("")
                name == "link" -> { val href = p.getAttributeValue(null, "href"); link = href ?: runCatching { p.nextText() }.getOrDefault("") }
                name == "description" || name == "summary" || name == "content:encoded" || name == "content" ->
                    runCatching { p.nextText() }.getOrNull()?.let { t -> if (img.isBlank()) IMG.find(t)?.let { img = it.groupValues[1] }; if (desc.isBlank() || name == "description") desc = t }
                name == "pubdate" || name == "published" || name == "updated" || name == "dc:date" -> date = runCatching { p.nextText() }.getOrDefault(date)
                name == "enclosure" || name == "media:content" || name == "media:thumbnail" -> {
                    val u = p.getAttributeValue(null, "url").orEmpty(); val type = p.getAttributeValue(null, "type").orEmpty()
                    if (u.isNotBlank() && (type.isBlank() || type.startsWith("image")) && img.isBlank()) img = u
                }
                name == "image" -> runCatching { p.nextText() }.getOrNull()?.trim()?.takeIf { it.startsWith("http") }?.let { if (img.isBlank()) img = it }
            }
            XmlPullParser.END_TAG -> if ((name == "item" || name == "entry") && inItem) {
                inItem = false
                if (title.isNotBlank() && link.isNotBlank()) out.add(Article(clean(title), clean(desc).take(240), link.trim(), img.replace("&amp;", "&"), parseDate(date), source))
            }
        }
        ev = runCatching { p.next() }.getOrElse { XmlPullParser.END_DOCUMENT }
    }
    return out
}

/** Seçilen kaynaklardaki haberler, en yeniler önce. */
suspend fun news(world: Boolean, only: String? = null): List<Article> = coroutineScope {
    SOURCES.filter { it.world == world && (only == null || it.name == only) }.map { s ->
        async(Dispatchers.IO) { withTimeoutOrNull(15_000) { runCatching { parseFeed(getText(s.url), s.name).take(25) }.getOrNull() }.orEmpty() }
    }.awaitAll().flatten().distinctBy { it.title.lowercase() }.sortedByDescending { it.time }
}
