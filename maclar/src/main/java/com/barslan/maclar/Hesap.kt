package com.barslan.maclar

import java.util.Calendar

/** Kaynağın puan tablosu vermediği ligler. Maçları .github/puan.py her gün toplar; tablo burada, telefonda hesaplanır ve dünle bugünün sonuçları günün listesinden eklenir. */
object Hesap {
    const val ON = "hesap:"
    private const val UZAK = "https://raw.githubusercontent.com/barslanargunn1011-creator/hava-durumu/tabela-veri/lig/"
    const val BAYRAK = "bayrak:"
    private val KOD = mapOf("Suudi Arabistan" to "SA", "Katar" to "QA", "Birleşik Arap Emirlikleri" to "AE", "Mısır" to "EG", "Fas" to "MA", "Tunus" to "TN", "Cezayir" to "DZ", "Fransa" to "FR", "İtalya" to "IT", "İngiltere" to "gbeng", "İskoçya" to "gbsct", "Portekiz" to "PT", "Yunanistan" to "GR", "Avusturya" to "AT", "İsviçre" to "CH", "Ukrayna" to "UA", "Romanya" to "RO", "Hırvatistan" to "HR", "İsveç" to "SE", "Norveç" to "NO",
        "İrlanda" to "IE", "ABD" to "US", "Meksika" to "MX", "Arjantin" to "AR", "Uruguay" to "UY", "Şili" to "CL", "Japonya" to "JP", "Çin" to "CN", "Avustralya" to "AU", "Danimarka" to "DK", "Almanya" to "DE", "İspanya" to "ES", "Brezilya" to "BR")
    /** Yarı sezonu ayrı numarayla gelenler. */
    private val ES = mapOf(115 to 9, 52 to 408, 77 to 89)
    /** Vikipedi'den gelen kupaların ilk numarası; maçları eksi numaralı, sayfası olmayan takımları TAKIMSIZ'dan büyüktür. */
    const val VIKI = 9001
    const val TAKIMSIZ = 900_000
    val LIGLER = listOf(
        l(24, "League One", "İngiltere"), l(101, "League Two", "İngiltere"), l(103, "Portekiz 2. Ligi", "Portekiz"), l(79, "İskoçya Premiership", "İskoçya"), l(65, "Yunanistan Süper Ligi", "Yunanistan"),
        l(85, "Avusturya Bundesliga", "Avusturya"), l(100, "İsviçre Süper Ligi", "İsviçre"), l(95, "Ukrayna Premier Ligi", "Ukrayna"), l(54, "Romanya 1. Ligi", "Romanya"), l(96, "Hırvatistan HNL", "Hırvatistan"),
        l(84, "İsveç Allsvenskan", "İsveç"), l(87, "Norveç Eliteserien", "Norveç"), l(83, "İrlanda Premier Ligi", "İrlanda"),
        l(14, "MLS", "ABD"), l(9, "Liga MX", "Meksika"), l(408, "Arjantin Ligi", "Arjantin"), l(89, "Uruguay Ligi", "Uruguay"), l(91, "Şili Ligi", "Şili"), l(92, "J1 League", "Japonya"), l(74, "Çin Süper Ligi", "Çin"), l(55, "A-League", "Avustralya"),
        l(102, "İskoçya Championship", "İskoçya"), l(82, "Superettan", "İsveç"), l(76, "Brezilya Série B", "Brezilya"),
        l(9011, "Suudi Arabistan Ligi", "Suudi Arabistan"), l(9012, "Katar Ligi", "Katar"), l(9013, "BAE Ligi", "Birleşik Arap Emirlikleri"), l(9014, "Mısır Ligi", "Mısır"), l(9015, "Fas Ligi", "Fas"), l(9016, "Tunus Ligi", "Tunus"), l(61, "Cezayir Ligi", "Cezayir"),
        l(34, "FA Cup", "İngiltere"), l(23, "Carabao Cup", "İngiltere"), l(62, "EFL Trophy", "İngiltere"), l(93, "DFB-Pokal", "Almanya"), l(6, "Kral Kupası", "İspanya"), l(VIKI, "İtalya Kupası", "İtalya"), l(411, "Fransa Kupası", "Fransa"), l(57, "Portekiz Lig Kupası", "Portekiz"), l(53, "Avusturya Kupası", "Avusturya"), l(63, "Danimarka Kupası", "Danimarka"),
        l(3, "Copa Libertadores", "Güney Amerika"), l(72, "AFC Şampiyonlar Ligi Elite", "Asya"), l(117, "Afrika Uluslar Kupası", "Afrika"))
    /** Puan tablosu olmayan kupalar: yalnız maçları gösterilir. */
    val KUPA = setOf(34, 23, 62, 93, 6, VIKI, 411, 57, 53, 63, 3, 72, 117)
    /** Vikipedi'den gelen Arap ligleri: resmî sıralama, tarihsiz sonuçlar ve gol krallığı. */
    val ARAP = 9011..9016
    val ARAP_ULKE = setOf("Suudi Arabistan", "Katar", "Birleşik Arap Emirlikleri", "Mısır", "Fas", "Tunus", "Cezayir")
    val DUNYA = setOf("Brezilya", "ABD", "Meksika", "Arjantin", "Uruguay", "Şili", "Japonya", "Çin", "Avustralya")
    /** Kaynaktaki lig logoları eksik ya da yanlış olduğu için ülke bayrağı durur. */
    private fun l(id: Int, ad: String, ulke: String) = Lig(id, ad, "$ON$id", BAYRAK + (KOD[ulke]?.let { k -> if (k.length == 2) k.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("") else "\uD83C\uDFF4" + k.map { String(Character.toChars(0xE0000 + it.code)) }.joinToString("") + String(Character.toChars(0xE007F)) } ?: ""), ulke)
    fun asil(id: Int) = ES[id] ?: id
    fun logo(id: Int): String? = LIGLER.firstOrNull { it.id == (ES[id] ?: id) }?.logo
    private val NUMARA = LIGLER.map { it.id }.toSet()
    /** Kaynakta sayfası olup tablosu olmayanlar. */
    private val EKSIK = mapOf("ispanya-2-ligi" to 8, "italya-serie-b-ligi" to 40)
    fun eksik(slug: String): Int? = EKSIK[slug]
    /** Lig maçından sonra şampiyonluk ya da düşme eleme turu oynananlar: tabloya her takımın ilk bu kadar maçı girer. */
    private val SINIR = mapOf(14 to 34, 9 to 17, 408 to 16, 89 to 15, 85 to 22, 54 to 30, 55 to 26, 65 to 26)
    val TABLO = NUMARA + EKSIK.values
    fun adres(id: Int): String? = (ES[id] ?: id).let { if (it in NUMARA) "$ON$it" else null }

    private class Dosya(val ad: String, val maclar: List<Mac>, val takimlar: List<Takim>)
    private fun oku(id: Int): Dosya {
        val t = HashMap<Int, Takim>(); val m = ArrayList<Mac>(); var ad = ""; val lig = LIGLER.firstOrNull { it.id == id }
        for (s in Depo.hesapDosya("$UZAK$id.tsv").lineSequence()) { val p = s.split('\t')
            when (p[0]) {
                "L" -> ad = p[2]
                "T" -> t[p[1].toInt()] = Takim(p[1].toInt(), Coz.takimAd(p[2]), p[3], Logolar.sec(p[1].toInt(), p[4]), p[5])
                "M" -> { val e = t[p[5].toInt()] ?: continue; val d = t[p[6].toInt()] ?: continue
                    m += Mac(p[2].toInt(), e, d, p[4], zaman(p[3]), p[7].toIntOrNull(), p[8].toIntOrNull(), null, null, lig, 0, 0, 0, false, 0, p.getOrElse(9) { "" }) }
            } }
        // Toplayıcı günde iki kez çalışır; aradaki sonuçlar günün listesinden
        val simdi = System.currentTimeMillis(); val taze = HashMap<Int, Mac>()
        for (g in listOf(gunEkle(gunBasi(simdi), -1), gunBasi(simdi))) runCatching { Depo.gunAl(g).filter { (ES[it.lig.id] ?: it.lig.id) == id }.forEach { x -> x.maclar.forEach { taze[it.id] = it } } }
        val eski = m.map { it.id }.toSet()
        return Dosya(ad, (m.map { taze[it.id] ?: it } + taze.values.filter { it.id !in eski }).sortedBy { it.ts }, t.values.toList())
    }

    fun tablo(maclar: List<Mac>, yer: Int = 0): List<Sira> {
        class H(val t: Takim) { var o = 0; var g = 0; var b = 0; var at = 0; var ye = 0; val f = ArrayList<Form>() }
        val h = LinkedHashMap<Int, H>()
        for (m in maclar) { val a = m.skorEv ?: continue; val b = m.skorDep ?: continue
            for (ev in listOf(true, false)) { val x = h.getOrPut((if (ev) m.ev else m.dep).id) { H(if (ev) m.ev else m.dep) }; if (yer == 1 && !ev || yer == 2 && ev) continue
                val p = if (ev) a else b; val q = if (ev) b else a; x.o++; if (p > q) x.g++; if (p == q) x.b++; x.at += p; x.ye += q
                x.f += Form(if (p > q) "W" else if (p == q) "D" else "L", "${m.ev.ad} $a-$b ${m.dep.ad}") } }
        return h.values.sortedWith(compareByDescending<H> { it.g * 3 + it.b }.thenByDescending { it.at - it.ye }.thenByDescending { it.at }.thenBy { it.t.ad })
            .mapIndexed { i, x -> Sira(x.t, i + 1, 0, x.o, x.g, x.b, x.o - x.g - x.b, x.at, x.ye, x.at - x.ye, x.g * 3 + x.b, x.f.takeLast(5), "", "") }
    }
    private fun lige(id: Int, l: List<Mac>): List<Mac> { val n = HashMap<Int, Int>(); val s = SINIR[id] ?: 999
        return l.filter { it.bitti && it.skorlu }.filter { m -> val a = (n[m.ev.id] ?: 0) + 1; val b = (n[m.dep.id] ?: 0) + 1; n[m.ev.id] = a; n[m.dep.id] = b; a <= s && b <= s } }

    private val haftalar = java.util.concurrent.ConcurrentHashMap<Int, List<List<Mac>>>()
    /** tabela-canli/gun.tsv satırı: M lig id tarih durum evId evAd evKisa evLogo evSlug depId depAd depKisa depLogo depSlug skorEv skorDep not */
    fun arapMac(x: String): Mac? {
        val p = x.split("\t"); if (p.size < 17 || p[0] != "M") return null
        val lig = LIGLER.firstOrNull { it.id == p[1].toIntOrNull() } ?: return null
        fun takim(n: Int) = Takim(p[n].toInt(), Coz.takimAd(p[n + 1]), p[n + 2], Logolar.sec(p[n].toInt(), ""), p[n + 4])
        return Mac(p[2].toInt(), takim(5), takim(10), p[4], zaman(p[3]), p[15].toIntOrNull(), p[16].toIntOrNull(), null, null,
            lig.copy(ad = LIG_AD[lig.id] ?: lig.ad), 0, 0, 0, false, 0, p.getOrElse(17) { "" })
    }
    class Arap(val bilgi: LigBilgi, val sonuc: List<Mac>, val gol: List<Krallik>, val gun: String)
    fun arap(id: Int): Arap {
        val t = LinkedHashMap<Int, Takim>(); val s = ArrayList<Sira>(); val m = ArrayList<Mac>(); val k = ArrayList<KralSatir>(); var ad = ""; var gun = ""
        for (x in Depo.hesapDosya("$UZAK$id.tsv").lineSequence()) { val p = x.split('\t')
            when (p[0]) {
                "L" -> { ad = p[2]; gun = p.getOrElse(4) { "" } }
                "T" -> t[p[1].toInt()] = Takim(p[1].toInt(), Coz.takimAd(p[2]), p[3], Logolar.sec(p[1].toInt(), p[4]), p[5])
                "S" -> { val a = t[p[1].toInt()] ?: continue; val (g, b, l, at, ye) = p.subList(2, 7).map { it.toInt() }
                    s += Sira(a, s.size + 1, 0, g + b + l, g, b, l, at, ye, at - ye, g * 3 + b + p[7].toInt(), emptyList(), p[8], p[9]) }
                "R" -> { val e = t[p[1].toInt()] ?: continue; val d = t[p[2].toInt()] ?: continue; m += Mac(0, e, d, "matchEnded", 0L, p[3].toInt(), p[4].toInt(), null, null, null, 0, 0, 0, false, 0) }
                "K" -> k += KralSatir(p[1], p[4], t[p[2].toInt()]?.logo.orEmpty(), "", t[p[2].toInt()]?.ad ?: p[3])
            } }
        fun temiz(l: List<Sira>) = l.map { it.copy(form = emptyList()) }
        return Arap(LigBilgi(id, 0, ad, s, temiz(tablo(m, 1)), temiz(tablo(m, 2)), emptyList(), s.map { it.takim }.sortedBy { it.ad }), m, if (k.isEmpty()) emptyList() else listOf(Krallik("Gol Krallığı", "gol", k)), gun)
    }
    fun lig(slug: String): LigBilgi { val id = slug.removePrefix(ON).toInt(); if (id in ARAP) return arap(id).bilgi; val d = oku(id); val m = if (id in KUPA) emptyList() else lige(id, d.maclar)
        // Kaynak hafta numarası vermiyor; maçlar takvim haftasına göre bölünür (salı-pazartesi)
        val g = d.maclar.groupBy { x -> val c = Calendar.getInstance().apply { timeInMillis = gunBasi(x.ts) }; gunEkle(c.timeInMillis, -((c.get(Calendar.DAY_OF_WEEK) + 4) % 7)) }.toSortedMap()
        haftalar[id] = g.values.toList(); val simdi = System.currentTimeMillis(); val n = g.values.indexOfFirst { x -> x.any { !it.bitti && it.ts > simdi - 4 * 3_600_000L } }.let { if (it < 0) g.size - 1 else it }
        return LigBilgi(id, 0, d.ad, tablo(m), tablo(m, 1), tablo(m, 2), g.values.mapIndexed { i, x -> val a = x.first().ts; val b = x.last().ts
            Hafta(i, HESAP_ASAMA, if (gunBasi(a) == gunBasi(b)) bic(a, "d MMMM") else if (bic(a, "MM") == bic(b, "MM")) bic(a, "d") + " - " + bic(b, "d MMMM") else bic(a, "d MMM") + " - " + bic(b, "d MMM"), i == n) },
            (if (id in KUPA) d.maclar else m).flatMap { listOf(it.ev, it.dep) }.distinctBy { it.id }.sortedBy { it.ad })
    }
    const val HESAP_ASAMA = -7
    fun hafta(id: Int, no: Int): List<Mac> = haftalar[id]?.getOrNull(no).orEmpty()
}
