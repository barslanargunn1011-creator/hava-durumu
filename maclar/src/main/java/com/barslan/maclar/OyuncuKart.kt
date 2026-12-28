package com.barslan.maclar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.URLEncoder

/** Oyuncunun boyu, kilosu, doğum yeri: Wikidata'dan (açık veri), ücretsiz. */
object Kunye {
    class Bilgi(val yer: String, val boy: Int, val kilo: Int)
    private const val WD = "https://www.wikidata.org/w/api.php?format=json&"
    private const val OMUR = 40L * 86_400_000
    private fun al(q: String) = JSONObject(Depo.metin(WD + q, OMUR))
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
fun OyuncuKunyesi(o: OyuncuBilgi, slug: String) { val r = R_; val is_ = rememberCoroutineScope()
    val w by produceState<Kunye.Bilgi?>(null, slug) { value = try { Depo.io { Kunye.bul(o.ad, o.dogum) } } catch (e: CancellationException) { throw e } catch (e: Exception) { null } }
    var ek by remember(slug) { mutableStateOf(EkVeri.saklanan(slug)) }; var mesgul by remember(slug) { mutableStateOf(false) }; var hata by remember(slug) { mutableStateOf("") }
    val x = ek; val v = w
    val boy = x?.boy?.takeIf { it > 0 } ?: v?.boy ?: 0; val kilo = x?.kilo?.takeIf { it > 0 } ?: v?.kilo ?: 0
    val l = listOf(
        Kutucuk("Uyruk", o.ulke, Ik.KURE, o.bayrak), Kutucuk("Doğum yeri", v?.yer.orEmpty(), Ik.KONUM),
        Kutucuk("Doğum tarihi", if (o.dogum.length >= 10) dogumYazi(o.dogum) + if (o.yas > 0) " (${o.yas})" else "" else if (o.yas > 0) "${o.yas} yaş" else "", Ik.TAKVIM),
        Kutucuk("Boy, kilo", listOf(if (boy > 0) "$boy cm" else "", if (kilo > 0) "$kilo kg" else "").filter { it.isNotEmpty() }.joinToString(", "), Ik.BOY),
        Kutucuk("Pozisyon", o.mevki, Ik.SAHA), Kutucuk("Ayak", x?.ayak.orEmpty(), Ik.KRAMPON),
        Kutucuk("Kulüp", o.takim?.ad.orEmpty(), Ik.KALKAN, o.takim?.logo.orEmpty()), Kutucuk("Piyasa değeri", x?.deger.orEmpty(), Ik.EURO)).filter { it.deger.isNotEmpty() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        l.chunked(2).forEach { s -> Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            s.forEach { k -> Column(Modifier.weight(1f).fillMaxHeight().kart(r, 18.dp).then(if (k.ad == "Kulüp" && o.takim != null) Modifier.clickable { Yol.takim(o.takim) } else Modifier).padding(14.dp, 11.dp)) {
                Yazi(k.ad, renk = r.soluk, boy = 12.sp, kalin = FontWeight.SemiBold)
                Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) { if (k.resim.isNotEmpty()) Resim(k.resim, 24.dp) else Ikon(k.ikon, r.vurgu, 24.dp); Yazi(k.deger, Modifier.padding(start = 10.dp), boy = 14.sp, kalin = FontWeight.SemiBold, satir = 2) }
            } }
            if (s.size == 1) Spacer(Modifier.weight(1f)) } }
        if (x == null && Depo.ekAnahtar.isNotEmpty()) Row(Modifier.fillMaxWidth().kart(r, 18.dp).clickable(!mesgul) { mesgul = true; hata = ""; is_.launch { try { ek = Depo.io { EkVeri.oyuncu(slug, o) } } catch (e: CancellationException) { throw e } catch (e: Exception) { hata = (e as? EkVeri.Hata)?.message ?: "Football API'ye ulaşılamadı." } finally { mesgul = false } } }.padding(14.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Ikon(Ik.EURO, r.vurgu, 22.dp); Column(Modifier.weight(1f).padding(horizontal = 10.dp)) { Yazi(if (mesgul) "Getiriliyor…" else "Piyasa değeri ve ayak bilgisini getir", boy = 14.sp, kalin = FontWeight.SemiBold, satir = 2); Yazi(hata.ifEmpty { "2 kredi harcar" + if (Depo.ekKredi >= 0) ", kalan ${Depo.ekKredi}" else "" }, renk = if (hata.isEmpty()) r.soluk else r.kirmizi, boy = 12.sp, satir = 3) }
        }
    }
}
private data class Kutucuk(val ad: String, val deger: String, val ikon: Ik, val resim: String = "")
private fun dogumYazi(s: String) = runCatching { java.time.LocalDate.parse(s.take(10)).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", TR)) }.getOrDefault("")
