package com.barslan.maclar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Aranan şeyler: beIN kadroları ve tff.org maç kadrolarından derlenen liste. İçindeki hâli assets/arama.tsv; yenisi .github/arama.py ile toplanıp depodan iner. */
object Dizin {
    class Kayit(val ad: String, val alt: String, val takim: Takim? = null, val lig: Lig? = null, val tff: TffLig? = null, val bLig: BLig? = null, val bTakim: BTakim? = null, val slug: String = "") { val duz = sade(ad); val basket get() = bLig != null || bTakim != null
        val anahtar get() = if (slug.isNotEmpty()) "O:$slug" else if (tff != null) "L:tff${tff.sayfa}" else if (bLig != null) "L:b${bLig.name}" else "L:${lig?.slug}" }
    fun sade(s: String): String = java.text.Normalizer.normalize(s.lowercase(TR).replace('ı', 'i').replace('ø', 'o').replace('ł', 'l').replace("ß", "ss"), java.text.Normalizer.Form.NFD).replace(ISARET, "").trim()
    private val ISARET = Regex("[\\p{Mn}'’.]+")

    class Transfer(val gun: String, val slug: String, val ad: String, val eski: Takim?, val eskiAd: String, val yeni: Takim?, val yeniAd: String, val lig: String)
    class Veri(val ekLig: List<Lig>, val takim: List<Kayit>, val oyuncu: List<Kayit>, val transfer: List<Transfer>, val gun: String)
    /** Uygulama açılınca okunur; haftalık yeni liste inince yenilenir. */
    var veri by mutableStateOf<Veri?>(null); private set
    val ekLig get() = veri?.ekLig.orEmpty().filter { e -> LIGLER.none { it.id == e.id } }.map { it.copy(ad = LIG_AD[it.id] ?: it.ad, logo = Logolar.lig(it.id) ?: it.logo) }
    private val sabitLig: List<Kayit> by lazy { LIGLER.map { Kayit(it.ad, it.ulke, lig = it) } + TFF_LIGLER.map { Kayit(it.ad, "Türkiye", tff = it) } + BLig.entries.map { Kayit(it.ad, "Basketbol", bLig = it) } }

    private const val UZAK = "https://raw.githubusercontent.com/barslanargunn1011-creator/hava-durumu/tabela-veri/"
    suspend fun baslat() {
        runCatching { Depo.io { oku() } }.onSuccess { veri = it }
        if (Depo.dizinBak()) runCatching { Depo.io { val a = Depo.uzakMetin(UZAK + "arama.tsv"); val t = Depo.uzakMetin(UZAK + "transfer.tsv"); if (!a.startsWith("V\t") || a.length < 200_000) error("Eksik liste"); Depo.dizinYaz("arama.tsv", a); Depo.dizinYaz("transfer.tsv", t); Depo.dizinBakildi(); oku() } }.onSuccess { veri = it }
    }
    private fun oku(): Veri {
        val ic = Depo.varlik("arama.tsv").bufferedReader().use { it.readText() }; val inen = Depo.dizinOku("arama.tsv")
        fun gun(s: String) = s.substringBefore('\n').substringAfter('\t', "")
        val m = if (inen != null && gun(inen) >= gun(ic)) inen else ic
        val e = ArrayList<Lig>(); val t = ArrayList<Kayit>(); val o = ArrayList<Kayit>(); val adla = HashMap<String, Kayit>()
        for (s in m.lineSequence()) { val p = s.split('\t')
            when (p[0]) {
                "L" -> e += Lig(p[1].toInt(), p[2], p[5], p[4], p[3])
                "T" -> { val x = Takim(p[1].toInt(), Coz.takimAd(p[2]), p[3], Logolar.sec(p[1].toInt(), p[4]), p[5]); Kayit(x.ad, p[6], takim = x).let { t += it; adla[p[2]] = it } }
                "F" -> { val x = Tff.takim(p[1].toInt(), p[2], p[5]); Kayit(x.ad, TFF_LIGLER.firstOrNull { "${it.sayfa}" == p[5].split(":")[1] }?.ad.orEmpty(), takim = x).let { t += it; adla[p[2]] = it } }
                "O" -> o += Kayit(p[2], Coz.takimAd(p[3]), slug = p[1])
                "P" -> o += Kayit(Tff.baslik(p[2]), Tff.takimAd(p[3]), slug = "tff:" + p[1])
            } }
        val tr = Depo.dizinOku("transfer.tsv").orEmpty().lineSequence().map { it.split('\t') }.filter { it.size == 5 }.map { (g, k, a, x, y) -> val f = k.startsWith("tff:"); fun ad(s: String) = if (f) Tff.takimAd(s) else Coz.takimAd(s)
            Transfer(g, k, if (f) Tff.baslik(a) else a, adla[x]?.takim, ad(x), adla[y]?.takim, ad(y), adla[y]?.alt.orEmpty()) }.toList()
        return Veri(e.sortedWith(compareBy(java.text.Collator.getInstance(TR)) { it.ulke + " " + it.ad }), t, o, tr, gun(m))
    }
    private val MILLI = setOf("UEFA Uluslar Ligi", "2026 Dünya Kupası")
    /** Kaynak bazen oyuncunun takımı olarak milli takımını verir; o zaman kulübü kadro listesinden, yoksa son sezonundan bulunur. */
    fun kulupluHali(o: OyuncuBilgi, slug: String): OyuncuBilgi {
        val v = veri; val milliler = v?.takim.orEmpty().filter { it.alt in MILLI }.map { it.ad }.toSet() + o.ulke
        if (o.takim != null && o.takim.ad !in milliler) return o
        if (slug.startsWith("tff:")) return o
        fun bul(ad: String) = v?.takim.orEmpty().firstOrNull { it.ad == ad && it.alt !in MILLI }?.takim
        val t = v?.oyuncu.orEmpty().firstOrNull { it.slug == slug }?.alt?.let(::bul)
            ?: o.sezonlar.firstOrNull { it.takim.isNotEmpty() && it.takim !in milliler }?.let { bul(it.takim) ?: Takim(0, it.takim, "", it.logo, "") }
        return o.copy(takim = t)
    }
    /** Basketbol takımları puan durumlarından; gelene kadar aramada yoktur. */
    var basket by mutableStateOf<Map<BLig, List<Kayit>>>(emptyMap()); private set
    suspend fun basketAl() { for (l in BLig.entries) if (l !in basket) runCatching { Depo.io { Basket.puan(l) } }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()?.let { p -> basket = basket + (l to p.flatMap { it.second }.map { it.takim }.distinctBy { it.kod }.map { Kayit(it.ad, l.ad, bTakim = it) }) } }

    /** Arama kutusu boşken görünenler: dünyada ve Türkiye'de en çok bakılan takımlar, oyuncular ve ligler. */
    private val ONE_TAKIM = listOf(1650 to "Türkiye", 2223 to "Türkiye", 439 to "Türkiye", 429 to "Türkiye", 425 to "Türkiye", 2311 to "Türkiye", 4633 to "Türkiye", 2221 to "İspanya", 1850 to "İspanya", 458 to "İtalya", 1638 to "İngiltere", 2224 to "İngiltere", 2338 to "İngiltere", 263 to "Almanya", 464 to "Fransa")
    private val ONE_OYUNCU = listOf("arda-guler", "hakan-calhanoglu", "ferdi-kadioglu", "victor-osimhen", "mason-greenwood", "leandro-trossard", "mohamed-salah-hamed-mahrous-ghaly", "cristiano-ronaldo-dos-santos-aveiro", "erling-haaland", "kylian-mbappe", "jamal-musiala")
    fun one(): Sonuc { val v = veri; val t = v?.takim.orEmpty().filter { it.takim != null }.associateBy { it.takim!!.id }; val o = v?.oyuncu.orEmpty().associateBy { it.slug }
        return Sonuc(sabitLig, sirala(ONE_TAKIM.mapNotNull { (id, u) -> t[id]?.let { Kayit(it.ad, u, takim = it.takim) } }), ONE_OYUNCU.mapNotNull { o[it] }) }
    /** Önce Türkiye, sonra ülkeler alfabeyle; ülkenin içinde takımlar da alfabeyle. Milli takım ülkesinin başında durur. */
    private fun sirala(l: List<Kayit>): List<Kayit> { val c = java.text.Collator.getInstance(TR); return l.sortedWith(compareBy<Kayit> { it.alt != "Türkiye" }.thenBy(c) { it.alt }.thenBy { it.ad != it.alt }.thenBy(c) { it.ad }) }
    private val ulkeler by lazy { runCatching { Depo.varlik("takim_ulke.tsv").bufferedReader().useLines { l -> l.map { it.split('\t') }.associate { it[0].toInt() to it[1] } } }.getOrDefault(emptyMap()) }
    private val UST = mapOf("Trendyol Süper Lig" to "Türkiye", "Trendyol 1. Lig" to "Türkiye", "Premier League" to "İngiltere", "Championship" to "İngiltere", "LaLiga" to "İspanya", "Serie A" to "İtalya", "Bundesliga" to "Almanya", "2. Bundesliga" to "Almanya", "Ligue 1" to "Fransa", "Ligue 2" to "Fransa", "Portekiz Ligi" to "Portekiz", "Eredivisie" to "Hollanda", "Belçika 1. Ligi" to "Belçika", "Rusya Premier Ligi" to "Rusya", "Brezilya Série A" to "Brezilya")
    /** Takımlar sekmesinin arama yapılmadan görünen tam listesi. */
    /** Takımın sayfasında adının altına yazılan lig, bilinmiyorsa ülke. */
    fun altAd(id: Int): String = veri?.takim?.firstOrNull { it.takim?.id == id }?.alt.orEmpty().let { a -> if (a.isEmpty() || listOf("UEFA", "Kupa", "Cup", "Pokal", "Trophy", "Libertadores", "AFC").any { it in a }) ulkeler[id] ?: a else a }
    fun tumTakimlar(): List<Kayit> = sirala(veri?.takim.orEmpty().mapNotNull { k -> val id = k.takim?.id ?: return@mapNotNull null; (if (id == 1650) "Türkiye" else ulkeler[id] ?: UST[k.alt])?.let { Kayit(k.ad, it, takim = k.takim) } })
    /** Yıldızlanan ligin adresinden sayfası. */
    fun lig(k: String): Kayit? = (sabitLig + ekLig.map { Kayit(it.ad, it.ulke, lig = it) }).firstOrNull { it.anahtar == k }

    private fun sec(l: List<Kayit>, q: String, n: Int): List<Kayit> { val k = q.split(' ').filter { it.isNotEmpty() }
        return l.mapNotNull { x -> val p = x.duz.split(' '); val s = when { x.duz == q -> 0; x.duz.startsWith(q) -> 1; k.all { a -> p.any { it.startsWith(a) } } -> 2; q.length > 2 && q in x.duz -> 3; else -> return@mapNotNull null }; x to s }.sortedBy { it.second }.take(n).map { it.first } }
    class Sonuc(val lig: List<Kayit>, val takim: List<Kayit>, val oyuncu: List<Kayit>) { val bos get() = lig.isEmpty() && takim.isEmpty() && oyuncu.isEmpty() }
    suspend fun ara(s: String, bt: List<Kayit>): Sonuc = withContext(Dispatchers.Default) { val q = sade(s); val v = veri; Sonuc(sec(sabitLig + v?.ekLig.orEmpty().map { Kayit(it.ad, it.ulke, lig = it) }, q, 12), sec(v?.takim.orEmpty() + bt, q, 40), sec(v?.oyuncu.orEmpty(), q, 80)) }
}

/** Oyuncu fotoğrafları; satır görününce bir kez aranır, telefonda saklanan sayfadan gelir. */
object Fotolar { private val m = mutableStateMapOf<String, String>(); private val kapi = kotlinx.coroutines.sync.Semaphore(3)
    operator fun get(s: String) = kulup[s]?.first ?: commons(s)?.let(::adres) ?: m[s]
    /** Kaynakta fotoğrafı olmayan oyuncuların Wikimedia Commons'taki dosyaları (assets/foto.tsv). */
    private val ek by lazy { runCatching { Depo.varlik("foto.tsv").bufferedReader().useLines { l -> l.map { it.split('\t') }.filter { it.size == 2 }.associate { it[0] to it[1] } } }.getOrDefault(emptyMap()) }
    fun commons(s: String): String? = ek[s]
    /** Kulüplerin kendi sitesindeki kadro fotoğrafları (assets/yuz.tsv: oyuncu, adres, kulüp). */
    private val kulup by lazy { runCatching { Depo.varlik("yuz.tsv").bufferedReader().useLines { l -> l.map { it.split('\t') }.filter { it.size >= 3 }.associate { it[0] to (it[1] to it[2]) } } }.getOrDefault(emptyMap()) }
    fun kulupten(s: String): Pair<String, String>? = kulup[s]
    private fun adres(d: String) = "https://commons.wikimedia.org/wiki/Special:FilePath/" + android.net.Uri.encode(d) + "?width=240"
    fun sec(slug: String, url: String) = kulup[slug]?.first ?: commons(slug)?.let(::adres) ?: url
    suspend fun al(s: String) { if (s in m || commons(s) != null || s in kulup || s.startsWith("tff:")) return; kotlinx.coroutines.delay(200); kapi.acquire(); try { m[s] = Depo.oyuncu(s)?.foto.orEmpty() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { } finally { kapi.release() } } }
@Composable
fun OyuncuFoto(slug: String, boy: androidx.compose.ui.unit.Dp) { LaunchedEffect(slug) { Fotolar.al(slug) }; Foto(Fotolar[slug].orEmpty(), boy) }

fun kayitAc(k: Dizin.Kayit) = when { k.lig != null -> Yol.lig(k.lig); k.tff != null -> Yol.git(Sayfa.TffS(k.tff)); k.bLig != null -> Yol.git(Sayfa.BLigS(k.bLig)); k.takim != null -> Yol.takim(k.takim); k.bTakim != null -> Yol.git(Sayfa.BTakimS(k.bTakim)); else -> Yol.oyuncu(Kisi(0, k.ad, k.slug)) }

@Composable
fun AraEkrani(geri: () -> Unit) {
    val r = R_; var q by rememberSaveable { mutableStateOf("") }; var spor by rememberSaveable { mutableIntStateOf(0) }; var tur by rememberSaveable { mutableIntStateOf(0) }; val odak = remember { FocusRequester() }; val klavye = LocalFocusManager.current; val c = LocalContext.current
    val bt = Dizin.basket.values.flatten(); var s by remember { mutableStateOf<Dizin.Sonuc?>(null) }; val one = remember(Dizin.veri) { Dizin.one() }; val tum = remember(Dizin.veri) { Dizin.tumTakimlar() }
    LaunchedEffect(Unit) { Dizin.basketAl() }
    LaunchedEffect(q, bt.size, Dizin.veri) { s = if (Dizin.sade(q).length < 2) null else Dizin.ara(q, bt) }
    val ses = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { it.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { t -> q = t } }
    fun dinle() { runCatching { ses.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "tr-TR").putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Takım, lig ya da oyuncu söyle")) }.onFailure { android.widget.Toast.makeText(c, "Bu telefonda sesle yazma yok", android.widget.Toast.LENGTH_SHORT).show() } }
    fun ac(k: Dizin.Kayit) { klavye.clearFocus(); Depo.aramaYaz(k.ad); kayitAc(k) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).imePadding()) {
        Row(Modifier.padding(top = 8.dp).fillMaxWidth().height(72.dp).clip(RoundedCornerShape(24.dp)).background(if (r.koyu) Color(0xFF161D25) else Color.White).padding(start = 13.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            SeritDugme(Ik.GERI, if (r.koyu) Color.White else Color(0xFF11151D), if (r.koyu) Color(0x33FFFFFF) else Color(0xFFEDF0F5), geri); Spacer(Modifier.width(10.dp))
            val y = Color(0xFF11151D)
            Row(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(17.dp)).background(if (r.koyu) Color.White else Color(0xFFEDF0F5)).padding(start = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                Ikon(Ik.ARA, y, 20.dp); Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) { if (q.isEmpty()) Yazi("Takım, lig, oyuncu", renk = Color(0xFF4B5563), boy = 16.sp, kalin = FontWeight.SemiBold); BasicTextField(q, { q = it }, Modifier.fillMaxWidth().focusRequester(odak), singleLine = true, textStyle = TextStyle(y, 16.sp, FontWeight.SemiBold), cursorBrush = SolidColor(Color(0xFFE30B2C)), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { klavye.clearFocus() })) }
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(23.dp)).clickable { if (q.isEmpty()) dinle() else { q = ""; runCatching { odak.requestFocus() } } }, contentAlignment = Alignment.Center) { Ikon(if (q.isEmpty()) Ik.MIK else Ik.KAPAT, y, if (q.isEmpty()) 22.dp else 17.dp) }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Tümü", "Futbol", "Basketbol").forEachIndexed { i, t -> Hap(spor == i, { spor = i }) { if (i > 0) { SporIkon(i - 1, 21.dp); Spacer(Modifier.width(7.dp)) }; Yazi(t, renk = it, kalin = FontWeight.Bold) } } }
        if (q.isEmpty() && Depo.aramalar.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            Yazi("Son", renk = r.soluk, boy = 13.sp, kalin = FontWeight.SemiBold); Depo.aramalar.forEach { a -> Cip(a, false) { q = a } }; Yazi("Temizle", Modifier.clip(RoundedCornerShape(12.dp)).clickable { Depo.aramaSil() }.padding(8.dp, 7.dp), r.vurgu, 13.sp, FontWeight.SemiBold) }
        val x = s ?: one; fun uy(k: Dizin.Kayit) = spor == 0 || (spor == 2) == k.basket
        val lig = x.lig.filter(::uy).takeIf { tur == 0 || tur == 2 }.orEmpty(); val hepT = (if (s == null && spor == 2) bt else if (s == null && tur == 1) tum else x.takim).filter(::uy); val hepO = x.oyuncu.filter(::uy); val ac0 = s != null && tur == 0
        val tk = hepT.takeIf { tur == 0 || tur == 1 }.orEmpty().let { if (ac0) it.take(6) else it }; val oy = hepO.takeIf { tur == 0 || tur == 3 }.orEmpty().let { if (ac0) it.take(12) else it }
        LazyColumn(Modifier.weight(1f, false).padding(bottom = 12.dp).navigationBarsPadding().clip(RoundedCornerShape(26.dp)).background(r.kart), contentPadding = PaddingValues(14.dp)) {
            item("tur") { Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Hap(tur == 0, { tur = 0 }) { Yazi("Tümü", renk = it, kalin = FontWeight.Bold) }; listOf(Ik.KALKAN to "Takımlar", Ik.KUPA to "Ligler", Ik.KISI to "Oyuncular").forEachIndexed { i, (ik, ad) -> Hap(tur == i + 1, { tur = i + 1 }) { Ikon(ik, it, 19.dp); if (tur == i + 1) Yazi(ad, Modifier.padding(start = 7.dp), it, kalin = FontWeight.Bold) } } } }
            if (Dizin.veri == null) { item { Bekle() }; return@LazyColumn }
            if (lig.isEmpty() && tk.isEmpty() && oy.isEmpty()) item { Yazi(if (s != null) "\"${q.trim()}\" bulunamadı." else "Burada gösterilecek bir şey yok.", Modifier.padding(6.dp, 22.dp), r.soluk) }
            bolum("Takımlar", tk, if (ac0 && hepT.size > 6 || s == null && tur == 0 && spor != 2) ({ tur = 1 }) else null, ::ac); bolum("Oyuncular", oy, if (ac0 && hepO.size > 12) ({ tur = 3 }) else null, ::ac); bolum("Ligler", lig, null, ::ac)
        }
    }
}

@Composable
private fun Hap(secili: Boolean, bas: () -> Unit, ic: @Composable RowScope.(Color) -> Unit) { val r = R_
    Row(Modifier.height(42.dp).clip(RoundedCornerShape(21.dp)).background(if (secili) r.vurgu else Color.Transparent).border(1.dp, if (secili) Color.Transparent else r.soluk.copy(alpha = .45f), RoundedCornerShape(21.dp)).clickable(onClick = bas).padding(horizontal = 17.dp), verticalAlignment = Alignment.CenterVertically) { ic(if (secili) r.vurguUstu else r.yazi) } }

private fun LazyListScope.bolum(ad: String, l: List<Dizin.Kayit>, hepsi: (() -> Unit)?, ac: (Dizin.Kayit) -> Unit) {
    if (l.isEmpty()) return
    item { val r = R_; Row(Modifier.padding(top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(ad, Modifier.weight(1f), boy = 21.sp, kalin = FontWeight.ExtraBold); hepsi?.let { Yazi("Hepsini gör", Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = it).padding(8.dp, 4.dp), r.vurgu, 13.sp, FontWeight.SemiBold) } } }
    itemsIndexed(l) { i, k -> if (i > 0) Cizgi(); KayitSatiri(k) { ac(k) } }
}

/** Logo ya da fotoğraf, ad, altında ülkesi ya da kulübü, sağda yıldız. */
@Composable
fun KayitSatiri(k: Dizin.Kayit, bas: () -> Unit) { val r = R_; val c = LocalContext.current; val t = k.takim ?: k.bTakim?.t
    Row(Modifier.fillMaxWidth().clickable(onClick = bas).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        when { t != null -> Logo(t, 42.dp); k.slug.isNotEmpty() -> OyuncuFoto(k.slug, 42.dp); else -> Box(Modifier.size(42.dp).clip(RoundedCornerShape(21.dp)).background(Color.Transparent), contentAlignment = Alignment.Center) { val u = k.lig?.logo ?: k.tff?.logo ?: k.bLig?.logo.orEmpty(); if (u.isEmpty()) Ikon(Ik.KUPA, Color(0xFF5B6675), 21.dp) else Resim(u, 42.dp, hale = true) } }
        Spacer(Modifier.width(13.dp)); Column(Modifier.weight(1f)) { Yazi(k.ad, boy = 16.sp, kalin = FontWeight.SemiBold); if (k.alt.isNotEmpty()) Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) { if (!k.basket) Ikon(Ik.TOP, r.soluk, 14.dp); Yazi(k.alt, Modifier.padding(start = if (k.basket) 0.dp else 5.dp), r.soluk, 13.sp) } }
        val f = if (k.takim != null) Depo.favori(k.takim.id) else if (k.bTakim != null) "${k.bTakim.lig}:${k.bTakim.kod}" in Depo.bFav else Depo.yildizli(k.anahtar)
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(21.dp)).clickable { if (k.takim != null) Depo.favoriDegis(c, k.takim) else if (k.bTakim != null) Depo.bFavDegis(c, k.bTakim) else Depo.yildizDegis(k.anahtar, k.ad, k.alt) }, contentAlignment = Alignment.Center) { Ikon(if (f) Ik.YILDIZ_DOLU else Ik.YILDIZ, if (f) Color(0xFFFFB800) else r.soluk, 23.dp) }
    } }

/** Favoriler sayfasında yıldızlanan oyuncular ve ligler. */
@Composable
fun YildizListesi() { val r = R_; val hepsi = Depo.yildizlar.mapNotNull { x -> val p = x.split('\t'); if (p[0].startsWith("O:")) Dizin.Kayit(p[1], p.getOrElse(2) { "" }, slug = p[0].drop(2)) else Dizin.lig(p[0]) }; if (hepsi.isEmpty()) return
    Column(Modifier.kart(r).padding(horizontal = 14.dp, vertical = 8.dp)) { for ((ad, l) in listOf("Oyuncular" to hepsi.filter { it.slug.isNotEmpty() }, "Ligler" to hepsi.filter { it.slug.isEmpty() })) if (l.isNotEmpty()) { Yazi(ad, Modifier.padding(vertical = 6.dp), r.soluk, 13.sp, FontWeight.Bold); l.forEachIndexed { i, k -> if (i > 0) Cizgi(); KayitSatiri(k) { kayitAc(k) } } } } }
