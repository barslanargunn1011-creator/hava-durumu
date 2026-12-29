package com.barslan.maclar

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** 2. Lig, 3. Lig ve Profesyonelliğe Geçiş Ligi (eski BAL): federasyonun tff.org sayfalarından. Bu liglerin tablosu gruplara ayrılır. */
data class TffLig(val sayfa: Int, val ad: String) { val logo: String get() = Logolar.lig(sayfa).orEmpty(); val lig: Lig get() = Lig(-sayfa, ad, "", logo, "Türkiye") }
val TFF_LIGLER = listOf(TffLig(976, "Nesine 2. Lig"), TffLig(971, "Nesine 3. Lig"), TffLig(1596, "Profesyonelliğe Geçiş Ligi"))
data class TffSayfa(val gruplar: List<Pair<Int, String>>, val grup: Int, val haftalar: Int, val hafta: Int, val maclar: List<Mac>, val puan: List<Sira>, val cezalar: List<Pair<String, String>>, val goller: Krallik)

object Tff {
    private const val KOK = "https://www.tff.org/default.aspx?pageID="
    private val OZEL = mapOf("&amp;" to "&", "&nbsp;" to " ", "&#39;" to "'", "&quot;" to "\"", "&#252;" to "ü", "&#231;" to "ç", "&#246;" to "ö", "&#220;" to "Ü", "&#199;" to "Ç", "&#214;" to "Ö")
    private fun duz(s: String): String { var t = s.replace(Regex("<[^>]+>"), " "); for ((a, b) in OZEL) t = t.replace(a, b); return t.replace(Regex("\\s+"), " ").trim() }
    fun baslik(s: String) = Regex("[\\p{L}\\p{N}']+").replace(s.lowercase(TR)) { it.value.replaceFirstChar { c -> c.titlecase(TR) } }
    fun takimAd(s: String) = baslik(s.replace(Regex(" (FUTBOL SPOR KULÜBÜ|FUTBOL SK|FUTBOL KULÜBÜ|SPOR KULÜBÜ|FUTBOL A\\.Ş\\.|KULÜBÜ|A\\.Ş\\.|FUTBOL)\\s*$")) { if ("SPOR" in it.value) " SPOR" else "" }.replace(Regex("\\.SPOR\\b"), " SPOR").replace("  ", " ").trim()).replace("Bld.", "Bld. ").replace("  ", " ")
    private fun kisa(s: String) = takimAd(s).split(" ").filter { it.isNotEmpty() && it.lowercase(TR) !in setOf("spor", "fk", "bld.", "beld.", "belediye") }.let { p -> if (p.size >= 2) p.take(3).joinToString("") { it.take(1) } else p.firstOrNull()?.take(3) ?: s.take(3) }.uppercase(TR)
    /** Logolar yalnızca maç sayfasında var; bir kez görülen logo saklanır. */
    fun takim(id: Int, ad: String, slug: String = "") = Takim(-id, takimAd(ad), kisa(ad), Logolar.tff(id).ifEmpty { Depo.tffLogo(id) }, slug)
    private fun tarih(g: String, s: String) = runCatching { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("GMT+3") }.parse("$g ${s.ifEmpty { "00:00" }}")!!.time }.getOrDefault(0L)

    private val TARIH = Regex("lblTarih\">([\\d.]+)</span>(?:&nbsp;|\\s)*(?:<span[^>]*lbSaat\">([\\d:]*)</span>)?"); private val T1 = Regex("lblTakim1\" href=\"[^\"]*kulupI[dD]=(\\d+)\">([^<]*)"); private val T2 = Regex("lblTakim2\" href=\"[^\"]*kulupI[dD]=(\\d+)\">([^<]*)"); private val SKOR = Regex("lblSkor\"[^>]*macId=(\\d+)[^>]*>(?:\\s*<b>)?([^<]*)")
    private val GRUP = Regex("grupID=(\\d+)#grp\"[^>]*>(?:\\s*<[^>]+>)*([^<]+)"); private val PUAN = Regex("lnkTakim\" href=\"[^\"]*kulupI[dD]=(\\d+)\">(\\d+)\\.([^<]*)</a>(.*?)</tr>", RegexOption.DOT_MATCHES_ALL); private val HUCRE = Regex("<span[^>]*>(-?\\d+)</span>")

    private val GOL = Regex("rptGolKralligi_ctl\\d+_lblOyuncu\"[^>]*>([^<]*)</a>.{0,400}?_lblKulup\"[^>]*>([^<]*)</a>.{0,400}?_lblGolSayisi\">(\\d+)<", RegexOption.DOT_MATCHES_ALL)

    private fun cevir(h: String): String {
        val m = JSONArray()
        for (p in h.split("lblTarih\">").drop(1)) { val x = "lblTarih\">" + p.take(2500); val t = TARIH.find(x) ?: continue; val a = T1.find(x) ?: continue; val b = T2.find(x) ?: continue; val s = SKOR.find(x) ?: continue
            m.put(JSONObject().put("i", s.groupValues[1].toInt()).put("t", tarih(t.groupValues[1], t.groupValues[2])).put("a", a.groupValues[1].toInt()).put("an", duz(a.groupValues[2])).put("b", b.groupValues[1].toInt()).put("bn", duz(b.groupValues[2])).put("s", duz(s.groupValues[2]))) }
        val g = JSONArray(); GRUP.findAll(h).distinctBy { it.groupValues[1] }.forEach { g.put(JSONObject().put("i", it.groupValues[1].toInt()).put("a", duz(it.groupValues[2]))) }
        val pu = JSONArray(); PUAN.findAll(h.substring(h.indexOf("grvACetvel").coerceAtLeast(0))).forEach { x -> val v = HUCRE.findAll(x.groupValues[4]).map { it.groupValues[1].toInt() }.toList(); if (v.size >= 8) pu.put(JSONObject().put("i", x.groupValues[1].toInt()).put("s", x.groupValues[2].toInt()).put("a", duz(x.groupValues[3])).put("v", JSONArray(v.take(8)))) }
        val metin = duz(h.substring(h.indexOf("Ceza Puanı Alan").let { if (it < 0) h.length else it }).take(6000)); val c = metin.substringAfter("Ceza Puanı ", "").substringAfter("Ceza Puanı ", "").substringBefore(" Not:")
        if (pu.length() == 0 && m.length() == 0) error("Sayfa değişmiş")
        val k = JSONArray(); GOL.findAll(h).forEach { x -> k.put(JSONObject().put("o", duz(x.groupValues[1])).put("t", duz(x.groupValues[2])).put("s", x.groupValues[3])) }
        return JSONObject().put("k", k).put("m", m).put("g", g).put("p", pu).put("h", Regex("\\((\\d+)\\.hafta\\)").find(h)?.groupValues?.get(1)?.toInt() ?: 1).put("n", Regex("hafta=(\\d+)").findAll(h).maxOfOrNull { it.groupValues[1].toInt() } ?: 1).put("c", c).toString()
    }
    fun sayfa(l: TffLig, grup: Int, hafta: Int, omur: Long): TffSayfa {
        val j = JSONObject(Depo.metin(KOK + l.sayfa + (if (grup > 0) "&grupID=$grup" else "") + if (hafta > 0) "&hafta=$hafta" else "", omur, ::cevir)); val h = j.n("h"); val gr = j.liste("g").map { it.n("i") to it.y("a").let { a -> if (a.length <= 2 && a.toIntOrNull() != null) "${a.toInt()}. Grup" else baslik(a) } }; val no = if (grup > 0) grup else gr.firstOrNull()?.first ?: 0
        val lig = l.lig.copy(slug = "tff:${l.sayfa}:$no")
        val ml = j.liste("m").map { m -> val s = Regex("(\\d+)\\s*-\\s*(\\d+)").find(m.y("s")); val ts = m.optLong("t")
            Mac(m.n("i"), takim(m.n("a"), m.y("an"), lig.slug), takim(m.n("b"), m.y("bn"), lig.slug), durum(s != null, ts), ts, s?.groupValues?.get(1)?.toInt(), s?.groupValues?.get(2)?.toInt(), null, null, lig, h, 0, 0, true) }
        val pu = j.liste("p").map { p -> val v = p.getJSONArray("v"); Sira(takim(p.n("i"), p.y("a"), lig.slug), p.n("s"), 0, v.getInt(0), v.getInt(1), v.getInt(2), v.getInt(3), v.getInt(4), v.getInt(5), v.getInt(6), v.getInt(7), emptyList(), "", "") }
        val ceza = Regex("(\\D.*?) (\\d+)(?= |$)").findAll(j.y("c")).map { takimAd(it.groupValues[1].trim()) to it.groupValues[2] }.toList()
        val gol = Krallik("Gol Krallığı", "Gol", j.liste("k").map { KralSatir(baslik(it.y("o")), it.y("s"), "#/players/", "", takimAd(it.y("t"))) })
        return TffSayfa(gr, no, j.n("n"), h, ml, pu, ceza, gol)
    }

    /** Site canlı maçı ayrıca işaretlemez; skoru girilmiş ama süresi dolmamış maç oynanıyor sayılır. */
    private fun durum(skor: Boolean, ts: Long) = if (!skor) "preMatch" else if (System.currentTimeMillis() < ts + 112 * 60_000L) "live" else "matchEnded"
    private fun parca(slug: String): Pair<TffLig, Int>? { val p = slug.split(":"); return TFF_LIGLER.firstOrNull { p.size == 3 && it.sayfa == p[1].toIntOrNull() }?.let { it to p[2].toInt() } }
    fun bos(id: Int, slug: String): Mac? = parca(slug)?.let { (l, _) -> val t = Takim(0, "", "", "", ""); Mac(id, t, t, "preMatch", 0, null, null, null, null, l.lig.copy(slug = slug), 0, 0, 0, true) }
    /** Grubun oynanmış haftalarındaki bütün maçlar. */
    fun grupMaclari(l: TffLig, grup: Int): List<Mac> { val s = sayfa(l, grup, 0, 300_000); val havuz = java.util.concurrent.Executors.newFixedThreadPool(3) { r -> Thread(r).apply { priority = Thread.MIN_PRIORITY } }
        try { return s.maclar + (1 until s.hafta).map { h -> havuz.submit(java.util.concurrent.Callable { runCatching { sayfa(l, s.grup, h, if (h < s.hafta - 1) 20L * 86_400_000 else 3_600_000L).maclar }.getOrDefault(emptyList()) }) }.flatMap { it.get() } } finally { havuz.shutdown() }
    }
    /** Bu haftayla bir öncesi ve sonrası; bütün sezon inene kadar günün listesi bununla dolar. */
    fun yakinMaclar(id: Int, slug: String, omur: Long): List<Mac> {
        val (l, g) = parca(slug) ?: return emptyList(); val s = sayfa(l, g, 0, omur)
        return (s.maclar + listOf(s.hafta - 1, s.hafta + 1).filter { it in 1..s.haftalar }.flatMap { h -> runCatching { sayfa(l, g, h, 3_600_000L).maclar }.getOrDefault(emptyList()) }).filter { it.ev.id == id || it.dep.id == id }
    }
    /** Takımın sezondaki bütün maçları: grubun haftaları tek tek okunur, geçmiş haftalar telefonda kalır. */
    fun takimMaclari(id: Int, slug: String, omur: Long): List<Mac> {
        val (l, g) = parca(slug) ?: return emptyList(); val s = sayfa(l, g, 0, omur); val havuz = java.util.concurrent.Executors.newFixedThreadPool(3) { r -> Thread(r).apply { priority = Thread.MIN_PRIORITY } }
        try { return (1..s.haftalar).map { h -> havuz.submit(java.util.concurrent.Callable { if (h == s.hafta) s.maclar else runCatching { sayfa(l, g, h, if (h < s.hafta - 1) 20L * 86_400_000 else if (h <= s.hafta + 1) 3_600_000L else 24 * 3_600_000L).maclar }.getOrDefault(emptyList()) }) }.flatMap { it.get() }.filter { it.ev.id == id || it.dep.id == id }.distinctBy { it.id }.sortedBy { it.ts } } finally { havuz.shutdown() }
    }

    private val BILGI = Regex("OyuncuDisplay1_oyuncuBilgileri_([\\w]+)\"[^>]*>([^<]*)<")
    private val AYLAR = listOf("ocak", "şubat", "mart", "nisan", "mayıs", "haziran", "temmuz", "ağustos", "eylül", "ekim", "kasım", "aralık")
    /** "28 Ocak 2000" ya da "28.01.2000" -> "2000-01-28" */
    private fun isoTarih(s: String): String { val p = s.trim().split(" ", "."); if (p.size != 3) return ""; val ay = p[1].toIntOrNull() ?: (AYLAR.indexOf(p[1].lowercase(TR)) + 1); return if (ay in 1..12) "%04d-%02d-%02d".format(Locale.US, p[2].toIntOrNull() ?: return "", ay, p[0].toIntOrNull() ?: return "") else "" }
    /** Federasyonun futbolcu sayfası: doğum yeri, sözleşme ve bugüne kadarki lisans hareketleri. */
    fun oyuncu(id: String): OyuncuBilgi? {
        val j = JSONObject(Depo.metin("${KOK}30&kisiId=$id", 3L * 86_400_000) { h ->
            val b = BILGI.findAll(h).associate { it.groupValues[1].substringAfterLast("_") to duz(it.groupValues[2]) }; if (b["lblAdi"].isNullOrEmpty()) error("Sayfa değişmiş")
            val i = h.indexOf("Yurt Dışına Çıkış Tarihi"); val t = if (i < 0) "" else h.substring(i); val l = JSONArray()
            for (r in Regex("<tr[^>]*>(.*?)</tr>", RegexOption.DOT_MATCHES_ALL).findAll(t)) { val c = Regex("<td[^>]*>(.*?)</td>", RegexOption.DOT_MATCHES_ALL).findAll(r.groupValues[1]).map { duz(it.groupValues[1]) }.toList(); if (c.size >= 5 && Regex("\\d\\d\\.\\d\\d\\.\\d{4}").matches(c[4])) l.put(JSONArray(c.take(5))) }
            JSONObject().put("ad", b["lblAdi"]).put("yer", b["Label1"].orEmpty()).put("dogum", b["Label2"].orEmpty()).put("ulke", b["Label3"].orEmpty()).put("kulup", b["Label5"].orEmpty()).put("bitis", b["Label9"].orEmpty()).put("k", l).toString() })
        val k = j.getJSONArray("k").let { a -> (0 until a.length()).map { a.getJSONArray(it) } }.map { Triple(takimAd(it.getString(0)), baslik(it.getString(3)), isoTarih(it.getString(4))) }.filter { !it.second.startsWith("Vize") && !it.second.endsWith("Vize") }.sortedByDescending { it.third }
        val dogum = isoTarih(j.y("dogum")); val yas = runCatching { java.time.Period.between(java.time.LocalDate.parse(dogum), java.time.LocalDate.now()).years }.getOrDefault(0)
        return OyuncuBilgi(baslik(j.y("ad")), "", 0, yas, if (j.y("ulke") == "TC") "Türkiye" else j.y("ulke"), "", "", j.y("kulup").takeIf { it.isNotEmpty() }?.let { Takim(0, takimAd(it), kisa(it), "", "") }, emptyList(), dogum, baslik(j.y("yer")), isoTarih(j.y("bitis")), k)
    }

    /**
     * Süper Lig ve 1. Lig oyuncusunun federasyondaki sözleşme bitişi. Federasyonun arama sayfası olmadığından oyuncu,
     * takımının son maçlarının kadrosunda adıyla bulunur; doğum tarihi tutmuyorsa kabul edilmez.
     */
    fun sozlesme(takim: String, ad: String, dogum: String): String {
        val adlar = EkVeri.sade(ad); if (adlar.isEmpty() || dogum.isEmpty()) return ""
        for (l in listOf(TffLig(198, "Süper Lig"), TffLig(142, "1. Lig"))) {
            val ilk = runCatching { sayfa(l, 0, 0, 6 * 3_600_000L) }.getOrNull() ?: continue
            if (ilk.puan.none { EkVeri.benzer(it.takim.ad, takim) > 0 }) continue
            for (h in ilk.hafta downTo maxOf(1, ilk.hafta - 3)) {
                val m = (if (h == ilk.hafta) ilk.maclar else runCatching { sayfa(l, 0, h, 6 * 3_600_000L).maclar }.getOrDefault(emptyList())).firstOrNull { it.skorlu && (EkVeri.benzer(it.ev.ad, takim) > 0 || EkVeri.benzer(it.dep.ad, takim) > 0) } ?: continue
                val d = runCatching { detay(m.id, m) }.getOrNull() ?: continue
                val aday = (d.ev.oyuncular + d.dep.oyuncular).map { it.kisi }.distinctBy { it.id }.map { it to EkVeri.sade(it.ad).count { x -> x in adlar } }.filter { it.second > 0 }.sortedByDescending { it.second }.take(3)
                for ((k, _) in aday) { val o = runCatching { oyuncu("${k.id}") }.getOrNull() ?: continue; if (o.dogum == dogum) return o.sozlesme }
            }
        }
        return ""
    }

    private val ALAN = Regex("<(?:span|a|img)\\s+id=\"[^\"]*?(MacBilgiDisplay1|grdTakim1|grdTakim2)_([^\"]+)\"([^>]*)>([^<]*)")
    private val LOGO = Regex("imgTakim([12])Logo\" href=\"[^\"]*kulupI[dD]=(\\d+)\"><img src=\"([^\"]+)\"")
    fun detay(id: Int, onceki: Mac?): Detay? {
        val j = JSONObject(Depo.metin("${KOK}29&macId=$id", if (onceki?.bitti == true) 30 * 60_000L else 60_000L) { h -> val o = JSONObject(); val l = JSONArray()
            ALAN.findAll(h).forEach { val t = duz(it.groupValues[4]); val kart = Regex("icon\\.(\\w+)\\.gif").find(it.groupValues[3])?.groupValues?.get(1).orEmpty(); if (t.isNotEmpty() || kart.isNotEmpty()) l.put(JSONArray(listOf(it.groupValues[1].takeLast(1), it.groupValues[2], t.ifEmpty { kart }, Regex("kisiId=(\\d+)").find(it.groupValues[3])?.groupValues?.get(1).orEmpty()))) }
            LOGO.findAll(h).forEach { o.put("l" + it.groupValues[1], it.groupValues[2] + " " + it.groupValues[3].replace("\\", "/")) }; if (l.length() == 0) error("Sayfa değişmiş"); o.put("a", l).toString() })
        class A(val yan: String, val ad: String, val t: String, val k: Int); val a = j.getJSONArray("a").let { l -> (0 until l.length()).map { val x = l.getJSONArray(it); A(x.getString(0), x.getString(1), x.getString(2), x.getString(3).toIntOrNull() ?: 0) } }
        val g = a.filter { it.ad.startsWith("dtMacBilgisi") }; fun ilk(s: String) = g.firstOrNull { it.ad.endsWith(s) }?.t.orEmpty()
        val l1 = j.y("l1").split(" ", limit = 2); val l2 = j.y("l2").split(" ", limit = 2); for (l in listOf(l1, l2)) if (l.size == 2 && l[0].toIntOrNull() != null) Depo.tffLogoYaz(l[0].toInt(), l[1])
        val t = Regex("([\\d.]{10})(?: - ([\\d:]+))?").find(ilk("lblTarih")); val s1 = ilk("lblTakim1Skor").toIntOrNull(); val s2 = ilk("Label12").toIntOrNull(); val ts = t?.let { tarih(it.groupValues[1], it.groupValues[2]) } ?: onceki?.ts ?: 0
        val mac = Mac(id, takim(l1[0].toIntOrNull() ?: 0, ilk("lnkTakim1"), onceki?.lig?.slug.orEmpty()), takim(l2[0].toIntOrNull() ?: 0, ilk("lnkTakim2"), onceki?.lig?.slug.orEmpty()), durum(s1 != null && s2 != null, ts), ts, s1, s2, null, null, onceki?.lig, onceki?.hafta ?: 0, 0, 0, true)
        fun k(x: A) = Kisi(x.k, baslik(x.t), "tff:${x.k}")
            fun dk(s: String) = Regex("(\\d+)(?:\\+(\\d+))?\\.dk").find(s)?.let { (it.groupValues[1].toInt()) to (it.groupValues[2].toIntOrNull() ?: 0) } ?: (0 to 0)
        val olay = ArrayList<Olay>(); val diz = ArrayList<Dizilis>()
        for ((n, ev) in listOf("1" to true, "2" to false)) { val x = a.filter { it.yan == n && it.ad.startsWith("rpt") }
            fun sat(b: String) = x.filter { it.ad.startsWith(b) }.groupBy { it.ad.substringAfter("ctl").substringBefore("_") }.toSortedMap().values.filter { s -> s.any { it.k > 0 } }
            fun ek(tur: Tur, kisi: Kisi, d: Pair<Int, Int>, diger: Kisi? = null) { olay += Olay(tur, ev, d.first + d.second, d.first * 100 + d.second, if (d.first > 45) 1 else 0, kisi, diger, "") }
            for (s in sat("rptGoller")) { val z = s.first { it.k > 0 }; ek(when { "(K)" in z.t -> Tur.KENDI; "(P)" in z.t -> Tur.PENALTI; "(S)" in z.t -> Tur.SERI; else -> Tur.GOL }, Kisi(z.k, baslik(z.t.substringBefore(",")), "tff:${z.k}"), dk(z.t)) }
            for (s in sat("rptKartlar")) { val z = s.first { it.k > 0 }; val tip = s.firstOrNull { it.ad.endsWith("_k") }?.t.orEmpty(); ek(if (tip.startsWith("sarikirmizi")) Tur.IKINCI_SARI else if (tip.startsWith("kirmizi")) Tur.KIRMIZI else Tur.SARI, k(z), dk(s.firstOrNull { it.ad.endsWith("_d") }?.t.orEmpty())) }
            // Giren ve çıkan ayrı listelerde; aynı dakikadakiler sırayla eşlenir
            val cikan = sat("rptCikanlar").map { s -> k(s.first { it.k > 0 }) to dk(s.firstOrNull { it.ad.endsWith("_oc") }?.t.orEmpty()) }.toMutableList()
            for (s in sat("rptGirenler")) { val d = dk(s.firstOrNull { it.ad.endsWith("_og") }?.t.orEmpty()); val c = cikan.firstOrNull { it.second == d }; if (c != null) cikan.remove(c); ek(Tur.DEGISIM, k(s.first { it.k > 0 }), d, c?.first) }
            fun oy(b: String, i: Boolean) = sat(b).map { s -> Oyuncu(k(s.first { it.k > 0 }), s.firstOrNull { it.ad.endsWith("formaNo") }?.t?.trimEnd('.')?.toIntOrNull() ?: 0, "", 0, "", i) }
            diz += Dizilis("", x.firstOrNull { it.ad.endsWith("lnkTeknikSorumlu") }?.t?.let(::baslik).orEmpty(), oy("rptKadrolar", true) + oy("rptYedekler", false)) }
        // Kendi kalesine goller skora uymuyorsa öbür takıma yazılır
        fun say(l: List<Olay>, ev: Boolean) = l.count { it.ev == ev && (it.tur == Tur.GOL || it.tur == Tur.PENALTI || it.tur == Tur.KENDI) }
        val son = if (say(olay, true) != s1 && olay.any { it.tur == Tur.KENDI }) olay.map { if (it.tur == Tur.KENDI) it.copy(ev = !it.ev) else it } else olay
        val hakem = g.filter { it.ad.endsWith("lnkHakem") }.map { val ad = it.t.substringBefore("("); it.t.substringAfter("(", "Hakem)").trimEnd(')').replace(" Hakem", "").replace("Yardımcı", "yardımcı").replace("Dördüncü", "4. hakem") to baslik(ad) }
        return Detay(mac, baslik(ilk("lnkStad").substringBefore(" - ")), hakem, son.sortedWith(compareBy({ it.devre }, { it.sira })), diz[0], diz[1], emptyList(), emptyList(), "", null, null)
    }
}
