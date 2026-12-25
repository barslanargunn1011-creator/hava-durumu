package com.barslan.abonelik

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Hizmetlerin kendi logoları: ilk seferde sitesinin simgesi indirilir, sonra telefonda saklanır. */
object Brand {
    private const val BASKENTGAZ = "baskentdogalgaz.com.tr"
    /** Sitesinden simge alınamayan kurumların uygulamayla gelen logoları. */
    private val BUNDLED = mapOf(BASKENTGAZ to R.drawable.logo_baskentgaz, "denizbank.com" to R.drawable.logo_denizbank,
        "hdifibaemeklilik.com.tr" to R.drawable.logo_hdifiba,
        "paycell.com.tr" to R.drawable.logo_paycell,
        "ziraatdinamik" to R.drawable.logo_ziraatdinamik,
        "turkticaret" to R.drawable.logo_turkticaret,
        "misyon" to R.drawable.logo_misyon,
        "citi" to R.drawable.logo_citi,
        "atbank" to R.drawable.logo_atbank,
        "ondijital" to R.drawable.logo_ondijital,
        "ziraatpay" to R.drawable.logo_ziraatpay,
        "maximummobil" to R.drawable.logo_maximummobil,
        "parafmobil" to R.drawable.logo_parafmobil,
        "bankkartmobil" to R.drawable.logo_bankkartmobil,
        "iyzico" to R.drawable.logo_iyzico,
        "trendyol" to R.drawable.logo_trendyol,
        "pep" to R.drawable.logo_pep,
        "parolapara" to R.drawable.logo_parolapara,
        "vepara" to R.drawable.logo_vepara,
        "kuikpara" to R.drawable.logo_kuikpara,
        "midas" to R.drawable.logo_midas,
        "trumore" to R.drawable.logo_trumore,
        "hopi" to R.drawable.logo_hopi,
        "samsungwallet" to R.drawable.logo_samsungwallet,
        "istanbulkart" to R.drawable.logo_istanbulkart,
        "baskentkart" to R.drawable.logo_baskentkart,
        "izmirimkart" to R.drawable.logo_izmirimkart,
        "bursakart" to R.drawable.logo_bursakart,
        "passo" to R.drawable.logo_passo,
        "opet" to R.drawable.logo_opet,
        "shell" to R.drawable.logo_shell,
        "hadi.com.tr" to R.drawable.logo_hadi,
        "juzdan.com" to R.drawable.logo_juzdan,
        "bonus.com.tr" to R.drawable.logo_bonusflas,
        "denizpay" to R.drawable.logo_denizpay,
        "dunyakatilim.com.tr" to R.drawable.logo_dunyakatilim,
        "emlakkatilim.com.tr" to R.drawable.logo_emlakkatilim,
        "hayatfinans.com.tr" to R.drawable.logo_hayatfinans,
        "hepsiburada.com" to R.drawable.logo_hepsipay,
        "icbc.com.tr" to R.drawable.logo_icbc,
        "metropolcard.com" to R.drawable.logo_metropolcard,
        "odeabank.com.tr" to R.drawable.logo_odeabank,
        "ozan.com" to R.drawable.logo_ozan,
        "qnb.com.tr" to R.drawable.logo_qnb,
        "sekerbank.com.tr" to R.drawable.logo_sekerbank,
        "teb.com.tr" to R.drawable.logo_teb,
        "tosla.com" to R.drawable.logo_tosla,
        "turkiyefinans.com.tr" to R.drawable.logo_turkiyefinans,
        "vakifbank.com.tr" to R.drawable.logo_vakifbank)

    private val DOMAINS = mapOf(
        "netflix" to "netflix.com", "youtube premium" to "youtube.com", "youtube music" to "music.youtube.com", "youtube" to "youtube.com",
        "disney" to "disneyplus.com", "amazon prime" to "primevideo.com", "prime video" to "primevideo.com", "hbo" to "max.com", "max" to "max.com",
        "tod" to "tod.tv", "exxen" to "exxen.com", "gain" to "gain.tv", "tv+" to "tvplus.com.tr", "tabii" to "tabii.com",
        "spotify" to "spotify.com", "apple music" to "music.apple.com", "fizy" to "fizy.com", "deezer" to "deezer.com",
        "google one" to "one.google.com", "icloud" to "icloud.com", "microsoft 365" to "microsoft365.com", "office" to "microsoft365.com",
        "chatgpt" to "chatgpt.com", "claude" to "claude.ai", "xbox" to "xbox.com", "playstation" to "playstation.com",
        "storytel" to "storytel.com", "duolingo" to "duolingo.com", "trendyol" to "trendyol.com", "hepsiburada" to "hepsiburada.com",
        "getir" to "getir.com", "yemeksepeti" to "yemeksepeti.com", "blutv" to "blutv.com", "mubi" to "mubi.com", "apple tv" to "tv.apple.com",
        "turkcell" to "turkcell.com.tr", "vodafone" to "vodafone.com.tr", "türk telekom" to "turktelekom.com.tr", "superonline" to "superonline.net",
        "turknet" to "turk.net", "türk telekom" to "turktelekom.com.tr", "superonline" to "superonline.net", "vodafone" to "vodafone.com.tr",
        "turkcell" to "turkcell.com.tr", "kablonet" to "turksatkablo.com.tr", "türksat" to "turksatkablo.com.tr", "millenicom" to "millenicom.com.tr",
        "d-smart" to "dsmart.com.tr", "pttcell" to "pttcell.com.tr", "bimcell" to "bimcell.com.tr", "teknosacell" to "teknosacell.com",
        "enerjisa" to "enerjisa.com.tr", "ck boğaziçi" to "ckbogazici.com.tr", "ck akdeniz" to "ckakdeniz.com.tr", "ck çamlıbel" to "ckcamlibel.com.tr",
        "uludağ" to "uludagelektrik.com.tr", "limak uludağ" to "uludagelektrik.com.tr", "aydem" to "aydemenerji.com.tr", "gediz" to "gdzelektrik.com.tr",
        "meram" to "meramedas.com.tr", "dicle" to "dicleedas.com.tr", "vangölü" to "vedas.com.tr", "fırat" to "firatedas.com.tr",
        "sakarya elektrik" to "sedas.com", "osmangazi" to "oedas.com.tr", "trakya elektrik" to "tredas.com.tr", "yeşilırmak" to "yedas.com",
        "çoruh" to "coruhedas.com.tr", "kayseri elektrik" to "kcetas.com.tr", "akedaş" to "akedas.com.tr", "aras" to "arasedas.com", "göksu" to "goksuelektrik.com.tr",
        "iski" to "iski.istanbul", "aski adana" to "aski.gov.tr", "aski" to "aski.gov.tr", "izsu" to "izsu.gov.tr",
        "buski" to "buski.gov.tr", "asat" to "asat.gov.tr", "eski" to "eski.gov.tr", "koski" to "koski.gov.tr", "maski" to "maski.gov.tr",
        "meski" to "meski.gov.tr", "saski" to "saski.gov.tr", "kaski" to "kaski.gov.tr", "gaski" to "gaski.gov.tr", "diski" to "diski.gov.tr",
        "tiski" to "tiski.gov.tr", "isu" to "isu.gov.tr", "deski" to "deski.gov.tr", "hatsu" to "hatsu.gov.tr", "muski" to "muski.gov.tr",
        "teski" to "teski.gov.tr", "suski" to "suski.gov.tr",
        "igdaş" to "igdas.istanbul", "başkentgaz" to BASKENTGAZ, "baskentgaz" to BASKENTGAZ, "başkent gaz" to BASKENTGAZ, "baskent gaz" to BASKENTGAZ,
        "başkent doğalgaz" to BASKENTGAZ, "başkent doğal gaz" to BASKENTGAZ, "baskent dogalgaz" to BASKENTGAZ, "izmirgaz" to "izmirgaz.com.tr", "bursagaz" to "bursagaz.com",
        "enerya" to "enerya.com.tr", "aksa doğalgaz" to "aksadogalgaz.com.tr", "kayserigaz" to "kayserigaz.com.tr", "esgaz" to "esgaz.com.tr",
        "gazdaş" to "gazdas.com.tr", "palen" to "palen.com.tr", "agdaş" to "agdas.com.tr", "sürmeli" to "surmeli.com.tr", "kargaz" to "kargaz.com.tr",
        "trakya gaz" to "trakyagaz.com", "torosgaz" to "torosgaz.com.tr", "akmercan" to "akmercan.com.tr", "naturelgaz" to "naturelgaz.com",
        "ziraat" to "ziraatbank.com.tr", "iş bankası" to "isbank.com.tr", "garanti" to "garantibbva.com.tr", "akbank" to "akbank.com",
        "yapı kredi" to "yapikredi.com.tr", "halkbank" to "halkbank.com.tr", "vakıfbank" to "vakifbank.com.tr", "qnb" to "qnb.com.tr",
        "denizbank" to "denizbank.com", "denizkart" to "denizbank.com", "denizbonus" to "denizbank.com", "enpara" to "enpara.com", "teb" to "teb.com.tr", "ing" to "ing.com.tr", "kuveyt türk" to "kuveytturk.com.tr",
        "albaraka" to "albaraka.com.tr", "şekerbank" to "sekerbank.com.tr", "fibabanka" to "fibabanka.com.tr", "papara" to "papara.com",
        "allianz" to "allianz.com.tr", "axa" to "axasigorta.com.tr", "anadolu sigorta" to "anadolusigorta.com.tr", "sompo" to "somposigorta.com.tr",
        "hdi" to "hdisigorta.com.tr", "hdi fiba" to "hdifibaemeklilik.com.tr", "hdifiba" to "hdifibaemeklilik.com.tr", "fiba emeklilik" to "hdifibaemeklilik.com.tr", "fibaemeklilik" to "hdifibaemeklilik.com.tr", "mapfre" to "mapfre.com.tr", "türkiye sigorta" to "turkiyesigorta.com.tr", "aksigorta" to "aksigorta.com.tr",
        "ray sigorta" to "raysigorta.com.tr", "quick sigorta" to "quicksigorta.com", "neova" to "neova.com.tr", "groupama" to "groupama.com.tr",
        "zurich" to "zurichsigorta.com.tr", "doğa sigorta" to "dogasigorta.com", "bupa" to "bupaacibadem.com.tr",
        "dropbox" to "dropbox.com", "canva" to "canva.com", "adobe" to "adobe.com", "github" to "github.com", "twitch" to "twitch.tv"
    )

    fun domain(name: String): String? {
        issuerOf(name)?.let { return it.site }
        // Kart faturaları "Kurum Kart ••1234" biçimindedir
        if ("••" in name) (BANKS + DIGITALS).filter { name.startsWith(it.name) }.maxByOrNull { it.name.length }?.let { return it.site }
        val n = name.lowercase(Locale("tr"))
        val words = n.split(' ', '·', '(', ')', '-', '/').filter { it.isNotBlank() }
        // Önce baştan eşleşen, sonra herhangi bir yerde geçen en uzun ad (kısa adlar yalnızca tam kelime olarak)
        DOMAINS.entries.filter { n.startsWith(it.key) }.maxByOrNull { it.key.length }?.let { return it.value }
        return DOMAINS.entries.filter { e -> if (e.key.length <= 4) e.key in words else n.contains(e.key) }.maxByOrNull { it.key.length }?.value
    }

    private val mem = HashMap<String, Bitmap?>()

    suspend fun logo(c: Context, domain: String): Bitmap? = withContext(Dispatchers.IO) {
        mem[domain]?.let { return@withContext it }
        BUNDLED[domain]?.let { id ->
            return@withContext BitmapFactory.decodeResource(c.resources, id).also { mem[domain] = it }
        }
        val dir = File(c.filesDir, "logos").apply { mkdirs() }
        val f = File(dir, "$domain.png")
        fun read(min: Int = 32) = runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull()?.takeIf { it.width >= min }
        var b = read()
        // Birinde simge yoksa ya da çok küçükse diğer kaynak denenir
        for (u in listOf("https://www.google.com/s2/favicons?domain=$domain&sz=128", "https://icons.duckduckgo.com/ip3/$domain.ico")) {
            if (b != null) break
            runCatching {
                val con = URL(u).openConnection() as HttpURLConnection
                con.connectTimeout = 8000; con.readTimeout = 8000
                try { if (con.responseCode == 200) con.inputStream.use { inp -> f.outputStream().use { inp.copyTo(it) } } } finally { con.disconnect() }
            }
            b = read()
        }
        if (b == null) b = read(16) // küçük de olsa kendi simgesi, harften iyidir
        mem[domain] = b
        b
    }
}

/** Hizmetin logosu (yoksa [fallback] gösterilir). */
@Composable
fun BrandLogo(name: String, size: Dp, fallback: @Composable () -> Unit) {
    val context = LocalContext.current
    val domain = remember(name) { Brand.domain(name) }
    val bmp by produceState<Bitmap?>(null, domain) { value = domain?.let { Brand.logo(context, it) } }
    val b = bmp
    if (b == null) fallback()
    else Box(Modifier.size(size).clip(RoundedCornerShape(size / 3.2f)).background(Color.White), contentAlignment = Alignment.Center) {
        Image(b.asImageBitmap(), name, Modifier.size(size * 0.72f).clip(RoundedCornerShape(size / 6)), contentScale = ContentScale.Fit)
    }
}
