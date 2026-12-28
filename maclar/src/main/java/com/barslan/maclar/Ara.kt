package com.barslan.maclar

import androidx.compose.foundation.background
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
    class Kayit(val ad: String, val alt: String, val takim: Takim? = null, val lig: Lig? = null, val tff: TffLig? = null, val bLig: BLig? = null, val bTakim: BTakim? = null, val slug: String = "") { val duz = sade(ad) }
    fun sade(s: String): String = java.text.Normalizer.normalize(s.lowercase(TR).replace('ı', 'i').replace('ø', 'o').replace('ł', 'l').replace("ß", "ss"), java.text.Normalizer.Form.NFD).replace(ISARET, "").trim()
    private val ISARET = Regex("[\\p{Mn}'’.]+")

    class Transfer(val gun: String, val slug: String, val ad: String, val eski: Takim?, val eskiAd: String, val yeni: Takim?, val yeniAd: String, val lig: String)
    class Veri(val ekLig: List<Lig>, val takim: List<Kayit>, val oyuncu: List<Kayit>, val transfer: List<Transfer>, val gun: String)
    /** Uygulama açılınca okunur; haftalık yeni liste inince yenilenir. */
    var veri by mutableStateOf<Veri?>(null); private set
    val ekLig get() = veri?.ekLig.orEmpty()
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
                "T" -> { val x = Takim(p[1].toInt(), Coz.takimAd(p[2]), p[3], p[4], p[5]); Kayit(x.ad, p[6], takim = x).let { t += it; adla[p[2]] = it } }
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

    private fun sec(l: List<Kayit>, q: String, n: Int): List<Kayit> { val k = q.split(' ').filter { it.isNotEmpty() }
        return l.mapNotNull { x -> val p = x.duz.split(' '); val s = when { x.duz == q -> 0; x.duz.startsWith(q) -> 1; k.all { a -> p.any { it.startsWith(a) } } -> 2; q.length > 2 && q in x.duz -> 3; else -> return@mapNotNull null }; x to s }.sortedBy { it.second }.take(n).map { it.first } }
    class Sonuc(val lig: List<Kayit>, val takim: List<Kayit>, val oyuncu: List<Kayit>) { val bos get() = lig.isEmpty() && takim.isEmpty() && oyuncu.isEmpty() }
    suspend fun ara(s: String, bt: List<Kayit>): Sonuc = withContext(Dispatchers.Default) { val q = sade(s); val v = veri; Sonuc(sec(sabitLig + v?.ekLig.orEmpty().map { Kayit(it.ad, it.ulke, lig = it) }, q, 12), sec(v?.takim.orEmpty() + bt, q, 40), sec(v?.oyuncu.orEmpty(), q, 80)) }
}

@Composable
fun AraEkrani(geri: () -> Unit) {
    val r = R_; var q by rememberSaveable { mutableStateOf("") }; var tur by rememberSaveable { mutableIntStateOf(0) }; val odak = remember { FocusRequester() }; val klavye = LocalFocusManager.current
    val bt = Dizin.basket.values.flatten(); var s by remember { mutableStateOf<Dizin.Sonuc?>(null) }
    LaunchedEffect(Unit) { if (q.isEmpty()) runCatching { odak.requestFocus() }; Dizin.basketAl() }
    LaunchedEffect(q, bt.size, Dizin.veri) { s = if (Dizin.sade(q).length < 2) null else Dizin.ara(q, bt) }
    fun ac(k: Dizin.Kayit) { klavye.clearFocus(); Depo.aramaYaz(k.ad)
        when { k.lig != null -> Yol.lig(k.lig); k.tff != null -> Yol.git(Sayfa.TffS(k.tff)); k.bLig != null -> Yol.git(Sayfa.BLigS(k.bLig)); k.takim != null -> Yol.takim(k.takim); k.bTakim != null -> Yol.git(Sayfa.BTakimS(k.bTakim)); else -> Yol.oyuncu(Kisi(0, k.ad, k.slug)) } }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Dugme(Ik.GERI, bas = geri); Spacer(Modifier.width(10.dp))
            Row(Modifier.weight(1f).kart(r, 22.dp).padding(start = 14.dp, end = 4.dp).height(46.dp), verticalAlignment = Alignment.CenterVertically) {
                Ikon(Ik.ARA, r.soluk, 19.dp); Spacer(Modifier.width(9.dp))
                Box(Modifier.weight(1f)) { if (q.isEmpty()) Yazi("Takım, futbolcu ya da lig", renk = r.soluk); BasicTextField(q, { q = it }, Modifier.fillMaxWidth().focusRequester(odak), singleLine = true, textStyle = TextStyle(r.yazi, 16.sp), cursorBrush = SolidColor(r.vurgu), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { klavye.clearFocus() })) }
                if (q.isNotEmpty()) Box(Modifier.size(38.dp).clip(RoundedCornerShape(19.dp)).clickable { q = ""; runCatching { odak.requestFocus() } }, contentAlignment = Alignment.Center) { Ikon(Ik.KAPAT, r.soluk, 17.dp) }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) { listOf("Hepsi", "Takımlar", "Futbolcular", "Ligler").forEachIndexed { i, t -> Cip(t, tur == i) { tur = i } } }
        val x = s
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 40.dp)) {
            if (x == null) {
                if (Depo.aramalar.isEmpty()) item { Bos("Takımın, futbolcunun ya da ligin adını yaz. 2. Lig, 3. Lig ve PGL de var.") }
                else { item { Row(Modifier.padding(start = 6.dp, top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { Yazi("Son aramalar", Modifier.weight(1f), r.soluk, 13.sp, FontWeight.SemiBold); Yazi("Temizle", Modifier.clip(RoundedCornerShape(10.dp)).clickable { Depo.aramaSil() }.padding(8.dp, 4.dp), r.vurgu, 13.sp, FontWeight.SemiBold) } }
                    itemsIndexed(Depo.aramalar) { i, a -> Satir(r, i, Depo.aramalar.size, { q = a; klavye.clearFocus() }) { Ikon(Ik.ARA, r.soluk, 18.dp); Spacer(Modifier.width(12.dp)); Yazi(a, Modifier.weight(1f)) } } }
            } else {
                val lig = x.lig.takeIf { tur == 0 || tur == 3 }.orEmpty(); val tk = x.takim.takeIf { tur == 0 || tur == 1 }.orEmpty().let { if (tur == 0) it.take(6) else it }; val oy = x.oyuncu.takeIf { tur == 0 || tur == 2 }.orEmpty().let { if (tur == 0) it.take(12) else it }
                if (lig.isEmpty() && tk.isEmpty() && oy.isEmpty()) item { Bos("\"${q.trim()}\" bulunamadı.") }
                bolum("Ligler", lig, { null }, ::ac); bolum("Takımlar", tk, { if (tur == 0 && x.takim.size > 6) ({ tur = 1 }) else null }, ::ac); bolum("Futbolcular", oy, { if (tur == 0 && x.oyuncu.size > 12) ({ tur = 2 }) else null }, ::ac)
            }
        }
    }
}

@Composable
private fun Satir(r: Renk, i: Int, n: Int, bas: () -> Unit, ic: @Composable RowScope.() -> Unit) { val u = if (i == 0) 20.dp else 0.dp; val a = if (i == n - 1) 20.dp else 0.dp
    Column(Modifier.clip(RoundedCornerShape(u, u, a, a)).background(r.kart).clickable(onClick = bas)) { if (i > 0) Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }; Row(Modifier.fillMaxWidth().padding(14.dp, 11.dp), verticalAlignment = Alignment.CenterVertically, content = ic) } }

private fun LazyListScope.bolum(ad: String, l: List<Dizin.Kayit>, hepsi: () -> (() -> Unit)?, ac: (Dizin.Kayit) -> Unit) {
    if (l.isEmpty()) return
    item { val r = R_; Row(Modifier.padding(start = 6.dp, top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(ad, Modifier.weight(1f), r.soluk, 13.sp, FontWeight.SemiBold); hepsi()?.let { Yazi("Hepsini gör", Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = it).padding(8.dp, 4.dp), r.vurgu, 13.sp, FontWeight.SemiBold) } } }
    itemsIndexed(l) { i, k -> val r = R_; val c = LocalContext.current
        Satir(r, i, l.size, { ac(k) }) {
            val t = k.takim ?: k.bTakim?.t
            when { t != null -> Logo(t, 32.dp); k.slug.isNotEmpty() -> Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).background(r.kart2), contentAlignment = Alignment.Center) { Ikon(Ik.KISI, r.soluk, 18.dp) }; else -> Resim(k.lig?.logo ?: k.bLig?.logo.orEmpty(), 32.dp, yedek = k.ad) }
            Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Yazi(k.ad, kalin = FontWeight.SemiBold); if (k.alt.isNotEmpty()) Yazi(k.alt, renk = r.soluk, boy = 13.sp) }
            k.takim?.let { x -> val f = Depo.favori(x.id); Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).clickable { Depo.favoriDegis(c, x) }, contentAlignment = Alignment.Center) { Ikon(if (f) Ik.YILDIZ_DOLU else Ik.YILDIZ, if (f) r.vurgu else r.soluk) } } ?: Ikon(Ik.ILERI, r.soluk, 18.dp)
        }
    }
    item { Spacer(Modifier.height(8.dp)) }
}
