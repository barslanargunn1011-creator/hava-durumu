package com.barslan.mesajlar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Kurumların site adresleri: mesaj gönderen adı ya da arayan firmanın adı buradan eşleşir, logo bu siteden çekilir. */
private val BRANDS = mapOf(
    "vodafone" to "vodafone.com.tr", "vodafonepay" to "vodafone.com.tr", "turkcell" to "turkcell.com.tr", "turktelekom" to "turktelekom.com.tr",
    "ttmobil" to "turktelekom.com.tr", "turknet" to "turk.net", "superonline" to "superonline.net", "millenicom" to "millenicom.com.tr",
    "paycell" to "paycell.com.tr", "bip" to "bip.com", "fizy" to "fizy.com", "tvplus" to "tvplus.com.tr",
    "tivibu" to "tivibu.com.tr", "dsmart" to "dsmart.com.tr", "digiturk" to "digiturk.com.tr", "beinsports" to "beinsports.com.tr",
    "tod" to "tod.tv", "exxen" to "exxen.com", "blutv" to "blutv.com", "netflix" to "netflix.com",
    "spotify" to "spotify.com", "youtube" to "youtube.com", "disney" to "disneyplus.com", "primevideo" to "primevideo.com",
    "gain" to "gain.tv", "tabii" to "tabii.com", "garanti" to "garantibbva.com.tr", "garantibbva" to "garantibbva.com.tr",
    "bonus" to "garantibbva.com.tr", "garantiemeklilik" to "garantibbvaemeklilik.com.tr", "enpara" to "enpara.com", "akbank" to "akbank.com",
    "axess" to "akbank.com", "wings" to "akbank.com", "yapikredi" to "yapikredi.com.tr", "world" to "yapikredi.com.tr",
    "ziraat" to "ziraatbank.com.tr", "ziraatbank" to "ziraatbank.com.tr", "bankkart" to "ziraatbank.com.tr", "isbank" to "isbank.com.tr",
    "isbankasi" to "isbank.com.tr", "maximum" to "isbank.com.tr", "qnb" to "qnb.com.tr", "finansbank" to "qnb.com.tr",
    "cardfinans" to "qnb.com.tr", "denizbank" to "denizbank.com", "denizkart" to "denizbank.com", "denizbonus" to "denizbank.com", "mobildeniz" to "denizbank.com", "hadi" to "hadi.com.tr", "hadibank" to "hadi.com.tr", "tombank" to "hadi.com.tr", "fastpay" to "denizbank.com", "halkbank" to "halkbank.com.tr",
    "paraf" to "halkbank.com.tr", "vakifbank" to "vakifbank.com.tr", "teb" to "teb.com.tr", "cepteteb" to "teb.com.tr",
    "ing" to "ing.com.tr", "ingbank" to "ing.com.tr", "kuveytturk" to "kuveytturk.com.tr", "albaraka" to "albaraka.com.tr",
    "turkiyefinans" to "turkiyefinans.com.tr", "vakifkatilim" to "vakifkatilim.com.tr", "ziraatkatilim" to "ziraatkatilim.com.tr", "emlakkatilim" to "emlakkatilim.com.tr",
    "fibabanka" to "fibabanka.com.tr", "odeabank" to "odeabank.com.tr", "sekerbank" to "sekerbank.com.tr", "anadolubank" to "anadolubank.com.tr",
    "burganbank" to "burgan.com.tr", "alternatifbank" to "alternatifbank.com.tr", "icbc" to "icbc.com.tr", "hsbc" to "hsbc.com.tr",
    "citibank" to "citibank.com.tr", "papara" to "papara.com", "ininal" to "ininal.com", "tosla" to "tosla.com",
    "param" to "param.com.tr", "hepsipay" to "hepsipay.com", "colendi" to "colendi.com", "midas" to "getmidas.com",
    "hangikredi" to "hangikredi.com", "hesapkurdu" to "hesapkurdu.com", "binance" to "binance.com", "btcturk" to "btcturk.com",
    "paribu" to "paribu.com", "bitlo" to "bitlo.com", "iyzico" to "iyzico.com", "moka" to "moka.com",
    "allianz" to "allianz.com.tr", "axa" to "axasigorta.com.tr", "anadolusigorta" to "anadolusigorta.com.tr", "aksigorta" to "aksigorta.com.tr",
    "mapfre" to "mapfre.com.tr", "sompo" to "somposigorta.com.tr", "turkiyesigorta" to "turkiyesigorta.com.tr", "agesa" to "agesa.com.tr",
    "anadoluhayat" to "anadoluhayat.com.tr", "allianzyasam" to "allianz.com.tr", "neova" to "neova.com.tr", "hdi" to "hdisigorta.com.tr", "hdifiba" to "hdifibaemeklilik.com.tr", "fibaem" to "hdifibaemeklilik.com.tr",
    "ebebek" to "e-bebek.com",
    "quick" to "quicksigorta.com", "unico" to "unicosigorta.com.tr", "ray" to "raysigorta.com.tr", "bereket" to "bereket.com.tr",
    "hepsiburada" to "hepsiburada.com", "trendyol" to "trendyol.com", "trendyolgo" to "trendyol.com", "trendyolyemek" to "trendyol.com",
    "n11" to "n11.com", "amazon" to "amazon.com.tr", "ciceksepeti" to "ciceksepeti.com", "pttavm" to "pttavm.com",
    "morhipo" to "morhipo.com", "getir" to "getir.com", "yemeksepeti" to "yemeksepeti.com", "banabi" to "yemeksepeti.com",
    "migros" to "migros.com.tr", "macrocenter" to "macrocenter.com.tr", "a101" to "a101.com.tr", "bim" to "bim.com.tr",
    "sok" to "sokmarket.com.tr", "carrefoursa" to "carrefoursa.com", "file" to "file.com.tr", "teknosa" to "teknosa.com",
    "mediamarkt" to "mediamarkt.com.tr", "vatan" to "vatanbilgisayar.com", "vatanbilgisayar" to "vatanbilgisayar.com", "itopya" to "itopya.com",
    "lcwaikiki" to "lcw.com", "lcw" to "lcw.com", "defacto" to "defacto.com.tr", "koton" to "koton.com",
    "boyner" to "boyner.com.tr", "gratis" to "gratis.com", "watsons" to "watsons.com.tr", "rossmann" to "rossmann.com.tr",
    "flo" to "flo.com.tr", "instreet" to "instreet.com.tr", "mavi" to "mavi.com", "colins" to "colins.com.tr",
    "lcwaikikicom" to "lcw.com", "ikea" to "ikea.com.tr", "koctas" to "koctas.com.tr", "bauhaus" to "bauhaus.com.tr",
    "englishhome" to "englishhome.com", "madamecoco" to "madamecoco.com", "karaca" to "karaca.com", "tefal" to "tefal.com.tr",
    "arcelik" to "arcelik.com.tr", "beko" to "beko.com.tr", "vestel" to "vestel.com.tr", "samsung" to "samsung.com",
    "xiaomi" to "mi.com", "apple" to "apple.com", "huawei" to "huawei.com", "sahibinden" to "sahibinden.com",
    "letgo" to "letgo.com", "dolap" to "dolap.com", "modanisa" to "modanisa.com", "beymen" to "beymen.com",
    "zara" to "zara.com", "hm" to "hm.com", "nike" to "nike.com", "adidas" to "adidas.com.tr",
    "decathlon" to "decathlon.com.tr", "dr" to "dr.com.tr", "idefix" to "idefix.com", "kitapyurdu" to "kitapyurdu.com",
    "dominos" to "dominos.com.tr", "burgerking" to "burgerking.com.tr", "mcdonalds" to "mcdonalds.com.tr", "starbucks" to "starbucks.com.tr",
    "kfc" to "kfc.com.tr", "popeyes" to "popeyes.com.tr", "littlecaesars" to "littlecaesars.com.tr", "simit" to "simitsarayi.com",
    "mado" to "mado.com.tr", "marti" to "marti.tech", "bitaksi" to "bitaksi.com", "uber" to "uber.com",
    "bolt" to "bolt.eu", "scotty" to "scotty.app", "ptt" to "ptt.gov.tr", "edevlet" to "turkiye.gov.tr",
    "turkiyegov" to "turkiye.gov.tr", "mhrs" to "mhrs.gov.tr", "enabiz" to "enabiz.gov.tr", "iskur" to "iskur.gov.tr",
    "sgk" to "sgk.gov.tr", "gib" to "gib.gov.tr", "hazine" to "hmb.gov.tr", "nvi" to "nvi.gov.tr",
    "egm" to "egm.gov.tr", "meb" to "meb.gov.tr", "osym" to "osym.gov.tr", "yok" to "yok.gov.tr",
    "saglik" to "saglik.gov.tr", "tcdd" to "tcdd.gov.tr", "hgs" to "hgs.com.tr", "ogs" to "kgm.gov.tr",
    "kgm" to "kgm.gov.tr", "toki" to "toki.gov.tr", "emlakkonut" to "emlakkonut.com.tr", "ibb" to "ibb.istanbul",
    "abb" to "ankara.bel.tr", "enerjisa" to "enerjisa.com.tr", "ck" to "ckenerji.com.tr", "ckbogazici" to "ckbogazicienerji.com.tr",
    "igdas" to "igdas.istanbul", "iski" to "iski.istanbul", "baskentgaz" to "baskentdogalgaz.com.tr", "baskentdogalgaz" to "baskentdogalgaz.com.tr", "baskentdogal" to "baskentdogalgaz.com.tr", "aski" to "aski.gov.tr",
    "izsu" to "izsu.gov.tr", "izmirgaz" to "izmirgaz.com.tr", "aksa" to "aksadogalgaz.com.tr", "bedas" to "bedas.com.tr",
    "ayedas" to "ayedas.com.tr", "toroslar" to "toroslaredas.com.tr", "iett" to "iett.istanbul", "istanbulkart" to "istanbulkart.istanbul",
    "havaist" to "hava.ist", "egoankara" to "ego.gov.tr", "ego" to "ego.gov.tr", "metro" to "metro.istanbul",
    "araskargo" to "araskargo.com.tr", "aras" to "araskargo.com.tr", "yurtici" to "yurticikargo.com", "yurticikargo" to "yurticikargo.com",
    "mngkargo" to "mngkargo.com.tr", "mng" to "mngkargo.com.tr", "suratkargo" to "suratkargo.com.tr", "surat" to "suratkargo.com.tr",
    "pttkargo" to "ptt.gov.tr", "ups" to "ups.com", "dhl" to "dhl.com", "fedex" to "fedex.com",
    "hepsijet" to "hepsijet.com", "trendyolexpress" to "trendyol.com", "kolaygelsin" to "kolaygelsin.com", "sendeo" to "sendeo.com.tr",
    "thy" to "turkishairlines.com", "turkishairlines" to "turkishairlines.com", "pegasus" to "flypgs.com", "ajet" to "ajet.com",
    "sunexpress" to "sunexpress.com", "obilet" to "obilet.com", "enuygun" to "enuygun.com", "biletall" to "biletall.com",
    "metroturizm" to "metroturizm.com.tr", "pamukkale" to "pamukkale.com.tr", "kamilkoc" to "kamilkoc.com.tr", "acibadem" to "acibadem.com.tr",
    "medicalpark" to "medicalpark.com.tr", "memorial" to "memorial.com.tr", "florence" to "florence.com.tr", "liv" to "livhospital.com",
    "medipol" to "medipol.com.tr", "dunyagoz" to "dunyagoz.com", "eczane" to "e-eczane.com.tr", "google" to "google.com",
    "whatsapp" to "whatsapp.com", "instagram" to "instagram.com", "facebook" to "facebook.com", "meta" to "meta.com",
    "microsoft" to "microsoft.com", "outlook" to "outlook.com", "twitter" to "x.com", "x" to "x.com",
    "tiktok" to "tiktok.com", "telegram" to "telegram.org", "linkedin" to "linkedin.com", "steam" to "steampowered.com",
    "playstation" to "playstation.com", "epic" to "epicgames.com", "yandex" to "yandex.com.tr", "booking" to "booking.com",
    "airbnb" to "airbnb.com", "trivago" to "trivago.com.tr", "tatilbudur" to "tatilbudur.com", "etstur" to "etstur.com",
    "jolly" to "jollytur.com", "setur" to "setur.com.tr", "opet" to "opet.com.tr", "shell" to "shell.com.tr",
    "bp" to "bp.com", "po" to "po.com.tr", "petrolofisi" to "po.com.tr", "totalenergies" to "totalenergies.com.tr",
    "aytemiz" to "aytemiz.com.tr", "moil" to "moil.com.tr", "bonusflas" to "garantibbva.com.tr", "garantiemek" to "garantibbvaemeklilik.com.tr",
    "vodafonetr" to "vodafone.com.tr"
)

private fun normalize(s: String) = s.lowercase(Locale("tr", "TR"))
    .replace('ı', 'i').replace('ğ', 'g').replace('ü', 'u').replace('ş', 's').replace('ö', 'o').replace('ç', 'c')

private fun squash(s: String) = normalize(s).filter { it.isLetterOrDigit() }

/** Gönderen adının sonundaki SMS kodu ("EBEBEK B016" gibi): aynı firmanın iki mesajı ayrı ad taşıyabilir. */
private val SENDER_CODE = Regex("(?i)\\s+[a-z]{1,2}\\d{2,4}$")
private val TAILS = listOf("sigorta", "sgrt", "emeklilik", "emekl", "bank", "kargo", "market", "mobil", "bilgi", "info", "destek", "musteri", "online")

/** Ada bakarak kurumun sitesini bulur (VODAFONE, *Enpara*, "Garanti Emeklilik Batı…" gibi). */
fun domainFor(raw: String): String? {
    val name = raw.trim().replace(SENDER_CODE, "")
    if (name.none { it.isLetter() }) return null
    val whole = squash(name)
    BRANDS[whole]?.let { return it }
    val words = normalize(name).split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
    // İki kelimelik eşleşme önce (ör. garanti + emeklilik), sonra tek kelime, sonra baştan eşleşme
    // Yalnızca adın başına bakılır: "Aras Kargo" eşleşir, "Muhammed Emin Aras" eşleşmez
    if (words.size >= 2) BRANDS[words[0] + words[1]]?.let { return it }
    words.firstOrNull()?.let { w -> BRANDS[w]?.takeIf { w.length >= 2 } }?.let { return it }
    BRANDS.entries.filter { it.key.length >= 5 && whole.startsWith(it.key) }.maxByOrNull { it.key.length }?.let { return it.value }
    // Kısa adlar yalnızca bilinen bir ekle bitişik yazılmışsa eşleşir: HDISIGORTA, INGBANK…
    return BRANDS.entries.filter { e -> e.key.length in 3..4 && whole.startsWith(e.key) && TAILS.any { whole.startsWith(it, e.key.length) } }
        .maxByOrNull { it.key.length }?.value
}

private val BILLERS = setOf("vodafone", "turkcell", "superonline", "turknet", "millenicom", "enerjisa", "baskentgaz", "igdas", "izmirgaz", "aski", "iski", "izsu")

/**
 * "FATURA BILGI" gibi firma adı taşımayan fatura gönderenleri: firma, mesaj metninde ilk geçen fatura kurumudur.
 * Metinde yoksa "Fatura Bilgi" adını kullanan Vodafone sayılır.
 */
private fun billerFor(name: String, text: String?): String? {
    val whole = squash(name)
    if (!whole.startsWith("fatura")) return null
    val words = normalize(text.orEmpty()).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
    words.firstNotNullOfOrNull { w -> BILLERS.firstOrNull { w == it || (it.length >= 6 && w.startsWith(it)) } }?.let { return BRANDS[it] }
    if (words.zipWithNext().any { (a, b) -> a == "turk" && b.startsWith("telekom") }) return BRANDS["turktelekom"]
    return if (whole.startsWith("faturabilgi")) BRANDS["vodafone"] else null
}

/** Sitesinden simge alınamayan kurumların uygulamayla gelen logoları. */
private val BUNDLED = mapOf(
    "baskentdogalgaz.com.tr" to R.drawable.logo_baskentgaz,
    "hdifibaemeklilik.com.tr" to R.drawable.logo_hdifiba,
    "denizbank.com" to R.drawable.logo_denizbank,
    "hadi.com.tr" to R.drawable.logo_hadi
)

private val cache = HashMap<String, Bitmap?>()
/** Logosu bulunamayan alan adları: bir dakika sonra otomatik yeniden denenir (kalıcı "yok" kaydı tutulmaz). */
private val misses = HashMap<String, Long>()
private const val RETRY_MS = 60_000L

private fun download(url: String, file: File): Boolean = runCatching {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 8000; c.readTimeout = 8000
    c.setRequestProperty("User-Agent", "Mozilla/5.0")
    c.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
    c.disconnect()
    true
}.getOrDefault(false)

/** Kurumun güncel logosu; birkaç kaynak sırayla denenir, diskte 7 gün saklanır. */
suspend fun brandLogo(context: Context, name: String, text: String? = null): Bitmap? = withContext(Dispatchers.IO) {
    // Sıra: genel fatura göndereni > bilinen kurum listesi > adın sonundaki "TR" gibi ekler atılarak > adından site tahmini > mesajdaki site adresi
    val trimmed = squash(name.trim().replace(SENDER_CODE, "")).removeSuffix("tr").removeSuffix("bilgi").removeSuffix("info")
    val clean = name.trim().replace(SENDER_CODE, "")
    val domain = billerFor(name, text) ?: domainFor(name) ?: domainFor(trimmed) ?: guessDomain(context, clean)
        ?: text?.let { domainFromText(it) } ?: return@withContext null
    if (cache.containsKey(domain)) return@withContext cache[domain]
    BUNDLED[domain]?.let { id ->
        return@withContext BitmapFactory.decodeResource(context.resources, id).also { cache[domain] = it }
    }
    if (System.currentTimeMillis() - (misses[domain] ?: 0L) < RETRY_MS) return@withContext null
    val dir = File(context.cacheDir, "logos").apply { mkdirs() }
    val file = File(dir, "$domain.img")
    val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < 3 * 86_400_000L
    var bmp = if (fresh) BitmapFactory.decodeFile(file.path) else null
    if (bmp == null) {
        val sources = listOf(
            "https://www.google.com/s2/favicons?domain=$domain&sz=256",
            "https://icons.duckduckgo.com/ip3/$domain.ico",
            "https://www.google.com/s2/favicons?domain=$domain&sz=64"
        )
        for (url in sources) {
            if (download(url, file)) {
                bmp = BitmapFactory.decodeFile(file.path)?.takeIf { it.width >= 16 }
                if (bmp != null) break
            }
        }
    }
    if (bmp != null) { cache[domain] = bmp; misses.remove(domain) } else misses[domain] = System.currentTimeMillis()
    bmp
}

/**
 * Listede olmayan herhangi bir kurum için adından site tahmini (dünyadaki her firma için).
 * Yalnızca gerçekten ikonu olan site kabul edilir; sonuç kaydedilir.
 */
private fun guessDomain(context: Context, name: String): String? {
    val key = squash(name)
    if (key.length !in 3..24 || key.none { it.isLetter() }) return null
    if (normalize(name).trim().split(Regex("\\s+")).size > 3) return null // kişi adına benzeyen uzun adlar tahmin edilmez
    val prefs = context.getSharedPreferences("logo_guess", Context.MODE_PRIVATE)
    val known = prefs.getString(key, null)
    if (!known.isNullOrEmpty()) return known
    // Daha önce bulunamadıysa bir dakika beklenir, sonra otomatik yeniden denenir
    if (known != null && System.currentTimeMillis() - prefs.getLong("$key#miss", 0L) < RETRY_MS) return null
    val found = listOf("$key.com.tr", "$key.com", "$key.gov.tr", "$key.net", "$key.org", "$key.co", "$key.io").firstOrNull { domain ->
        runCatching {
            val c = URL("https://icons.duckduckgo.com/ip3/$domain.ico").openConnection() as HttpURLConnection
            c.connectTimeout = 6000; c.readTimeout = 6000
            val ok = c.responseCode == 200
            c.disconnect(); ok
        }.getOrDefault(false)
    }
    val now = System.currentTimeMillis()
    if (found != null) prefs.edit().putString(key, found).remove("$key#miss").apply()
    else prefs.edit().putString(key, "").putLong("$key#miss", now).apply()
    return found
}

private val SHORT = setOf("bit.ly", "t.co", "tinyurl.com", "goo.gl", "rb.gy", "cutt.ly", "is.gd", "ow.ly", "shorturl.at", "s.id", "t.ly", "tr.link")
private val URL_RE = Regex("""(?i)\b(?:https?://)?(?:www\.)?((?:[a-z0-9-]+\.)+(?:com\.tr|gov\.tr|org\.tr|net\.tr|edu\.tr|bel\.tr|com|net|org|tr|io|app|co|me|info|eu|istanbul))(?:[/?#][^\s]*)?""")

/** Mesaj metnindeki site adresinden ana alan adını çıkarır (ör. "m.hepsiburada.com/x" -> "hepsiburada.com"). */
fun domainFromText(text: String): String? {
    val host = URL_RE.findAll(text).map { it.groupValues[1].lowercase() }.firstOrNull { it !in SHORT } ?: return null
    val parts = host.split('.')
    val twoLevel = parts.size >= 3 && parts.last() == "tr" && parts[parts.size - 2] in setOf("com", "gov", "org", "net", "edu", "bel", "k12", "av", "gen", "web")
    return parts.takeLast(if (twoLevel) 3 else 2).joinToString(".")
}
