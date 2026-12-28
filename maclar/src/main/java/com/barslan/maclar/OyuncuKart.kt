package com.barslan.maclar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.net.URLEncoder

/** Oyuncunun kaynakta olmayan bilgileri: Wikidata ve uygulamanın içindeki açık veri dosyası (dcaribou/transfermarkt-datasets, CC0, Haziran 2026). */
object Kunye {
    class Bilgi(val yer: String, val boy: Int, val kilo: Int)
    private const val WD = "https://www.wikidata.org/w/api.php?format=json&"
    private const val OMUR = 40L * 86_400_000
    private fun al(q: String) = JSONObject(Depo.metin(WD + q, OMUR))
    class Dosya(val ayak: String, val boy: Int, val yer: String, val sozlesme: String, val deger: Int, val kulup: String)
    fun dosya(ad: String, dogum: String): Dosya? {
        if (dogum.length < 10) return null
        val g = dogum.replace("-", ""); val adlar = EkVeri.sade(ad)
        return Depo.varlik("oyuncular.tsv").bufferedReader().useLines { l -> l.filter { it.startsWith(g) }.map { it.split("\t") }.filter { it.size >= 8 }.toList() }
            .map { it to it[1].split(" ").count { x -> x in adlar } }.filter { it.second > 0 }.maxByOrNull { it.second }?.first
            ?.let { Dosya(when (it[2]) { "L" -> "Sol"; "R" -> "Sağ"; "B" -> "İki ayak"; else -> "" }, it[3].toIntOrNull() ?: 0, it[4], if (it[5].length == 8) "${it[5].take(4)}-${it[5].substring(4, 6)}-${it[5].takeLast(2)}" else "", it[6].toIntOrNull() ?: 0, it[7]) }
    }
    /** Aynı adlı başkasıyla karışmasın diye doğum tarihi birebir tutmalı. */
    fun bul(ad: String, dogum: String): Bilgi? {
        if (dogum.length < 10) return null
        val l = al("action=wbsearchentities&language=tr&uselang=tr&type=item&limit=5&search=" + URLEncoder.encode(ad, "UTF-8")).liste("search").map { it.y("id") }.filter { it.isNotEmpty() }
        if (l.isEmpty()) return null
        val e = al("action=wbgetentities&props=claims&ids=" + URLEncoder.encode(l.joinToString("|"), "UTF-8")).o("entities")
        val c = l.map { e.o(it).o("claims") }.firstOrNull { deger(it, "P569")?.y("time")?.drop(1)?.take(10) == dogum.take(10) } ?: return null
        val yer = deger(c, "P19")?.y("id")?.takeIf { it.isNotEmpty() }?.let { id -> al("action=wbgetentities&props=labels&languages=tr%7Cen&ids=$id").o("entities").o(id).o("labels").let { x -> x.o("tr").y("value").ifEmpty { x.o("en").y("value") } } }.orEmpty()
        return Bilgi(yer, sayi(c, "P2048").let { if (it in 1.2..2.5) (it * 100).toInt() else it.toInt() }.takeIf { it in 120..250 } ?: 0, sayi(c, "P2067").toInt().takeIf { it in 40..150 } ?: 0)
    }
    private fun deger(c: JSONObject, p: String): JSONObject? = c.optJSONArray(p)?.optJSONObject(0)?.optJSONObject("mainsnak")?.optJSONObject("datavalue")?.optJSONObject("value")
    private fun sayi(c: JSONObject, p: String): Double = Math.round((deger(c, p)?.y("amount")?.toDoubleOrNull() ?: 0.0) * 100) / 100.0
}

@Composable
fun OyuncuKunyesi(o: OyuncuBilgi, slug: String) { val r = R_; val tff = slug.startsWith("tff:")
    val w by produceState<Kunye.Bilgi?>(null, slug) { value = try { Depo.io { Kunye.bul(o.ad, o.dogum) } } catch (e: CancellationException) { throw e } catch (e: Exception) { null } }
    val x by produceState<Kunye.Dosya?>(null, slug) { value = try { Depo.io { Kunye.dosya(o.ad, o.dogum) } } catch (e: CancellationException) { throw e } catch (e: Exception) { null } }
    val sozTff by produceState(o.sozlesme, slug) { if (!tff && o.takim != null) try { value = Depo.io { Tff.sozlesme(o.takim.ad, o.ad, o.dogum) } } catch (e: CancellationException) { throw e } catch (e: Exception) { } }
    val v = w; val d = x
    val boy = d?.boy?.takeIf { it > 0 } ?: v?.boy ?: 0; val kilo = v?.kilo ?: 0
    // Dosya haziranda kaldı: o günden beri kulüp değiştirdiyse eski sözleşme gösterilmez
    val soz = sozTff.ifEmpty { d?.takeIf { o.takim != null && EkVeri.benzer(it.kulup, o.takim.ad) > 0 }?.sozlesme.orEmpty() }
    val l = listOf(
        Kutucuk("Uyruk", o.ulke, Ik.KURE, o.bayrak), Kutucuk("Doğum yeri", o.yer.ifEmpty { v?.yer.orEmpty().ifEmpty { d?.yer.orEmpty() } }, Ik.KONUM),
        Kutucuk("Doğum tarihi", if (o.dogum.length >= 10) tarihYazi(o.dogum) + if (o.yas > 0) " (${o.yas})" else "" else if (o.yas > 0) "${o.yas} yaş" else "", Ik.TAKVIM),
        Kutucuk("Boy, kilo", listOf(if (boy > 0) "$boy cm" else "", if (kilo > 0) "$kilo kg" else "").filter { it.isNotEmpty() }.joinToString(", "), Ik.BOY),
        Kutucuk("Pozisyon", o.mevki, Ik.SAHA), Kutucuk("Ayak", d?.ayak.orEmpty(), Ik.KRAMPON),
        Kutucuk("Kulüp", o.takim?.ad.orEmpty(), Ik.KALKAN, o.takim?.logo.orEmpty()), Kutucuk("Piyasa değeri (Haz 2026)", d?.deger?.takeIf { it > 0 }?.let { "%,d €".format(TR, it * 1000L) }.orEmpty(), Ik.EURO),
        Kutucuk("Sözleşme bitişi", tarihYazi(soz), Ik.TAKVIM)).filter { it.deger.isNotEmpty() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        l.chunked(2).forEach { s -> Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            s.forEach { k -> Column(Modifier.weight(1f).fillMaxHeight().kart(r, 18.dp).then(if (k.ad == "Kulüp" && o.takim?.slug?.isNotEmpty() == true) Modifier.clickable { Yol.takim(o.takim!!) } else Modifier).padding(14.dp, 11.dp)) {
                Yazi(k.ad, renk = r.soluk, boy = 12.sp, kalin = FontWeight.SemiBold)
                Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) { if (k.resim.isNotEmpty()) Resim(k.resim, 24.dp) else Ikon(k.ikon, r.vurgu, 24.dp); Yazi(k.deger, Modifier.padding(start = 10.dp), boy = 14.sp, kalin = FontWeight.SemiBold, satir = 2) }
            } }
            if (s.size == 1) Spacer(Modifier.weight(1f)) } }
        if (o.kariyer.isNotEmpty()) Column(Modifier.kart(r).padding(16.dp, 8.dp)) { Yazi("Kariyeri", Modifier.padding(vertical = 6.dp), r.soluk, 13.sp, FontWeight.Bold)
            o.kariyer.forEach { (t, tur, g) -> Cizgi(); Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Yazi(t, boy = 14.sp, kalin = FontWeight.SemiBold); Yazi(tur, renk = r.soluk, boy = 12.sp) }; Yazi(tarihYazi(g), renk = r.soluk, boy = 12.sp) } } }
    }
}
private data class Kutucuk(val ad: String, val deger: String, val ikon: Ik, val resim: String = "")
private fun tarihYazi(s: String) = runCatching { java.time.LocalDate.parse(s.take(10)).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", TR)) }.getOrDefault("")
