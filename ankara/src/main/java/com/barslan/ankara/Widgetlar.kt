package com.barslan.ankara

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

enum class WTur(val ad: String, val aciklama: String) {
    DURAK("Favori durak", "Durağından geçen hatlar ve dakikaları"), HAT("Favori hat", "Hattın kaç durak uzakta"), RAYLI("Raylı sefer", "İstasyonundan sıradaki seferler"),
    ROTA("Hızlı rota", "Ev, iş ve favori hattına tek dokunuş"), DURUM("Hat durumu", "Hatların için EGO duyurusu var mı"), YAKIN("Yakındaki duraklar", "En yakın duraklar ve sıradaki araçları")
}

/** [an]: gelişin saati (epoch ms), 0: yok. [ek]: saat yerine yazılacak söz. */
data class WSatir(val kod: String, val ad: String, val an: Long = 0, val ek: String = "", val canli: Boolean = false)
data class WVeri(val baslik: String, val alt: String = "", val satirlar: List<WSatir> = emptyList(), val hedef: String = "", val kalan: Int = -1, val bos: Boolean = false)

private fun WVeri.json() = JSONObject().put("b", baslik).put("a", alt).put("h", hedef).put("k", kalan).put("bos", bos)
    .put("s", JSONArray().apply { satirlar.forEach { put(JSONObject().put("k", it.kod).put("a", it.ad).put("t", it.an).put("e", it.ek).put("c", it.canli)) } }).toString()
private fun wOku(t: String) = JSONObject(t).run { val a = getJSONArray("s")
    WVeri(getString("b"), getString("a"), (0 until a.length()).map { i -> a.getJSONObject(i).let { WSatir(it.getString("k"), it.getString("a"), it.getLong("t"), it.getString("e"), it.getBoolean("c")) } }, getString("h"), getInt("k"), getBoolean("bos")) }

object WDepo {
    private fun p(c: Context) = c.getSharedPreferences("widget", Context.MODE_PRIVATE)
    fun secim(c: Context, id: Int): String? = p(c).getString("s$id", null)
    fun sec(c: Context, id: Int, k: String) = p(c).edit().putString("s$id", k).remove("v$id").apply()
    fun veri(c: Context, id: Int): WVeri? = p(c).getString("v$id", null)?.let { runCatching { wOku(it) }.getOrNull() }
    fun yaz(c: Context, id: Int, v: WVeri) = p(c).edit().putString("v$id", v.json()).apply()
    fun sil(c: Context, ids: IntArray) = p(c).edit().apply { ids.forEach { remove("s$it"); remove("v$it") } }.apply()
    fun cekildi(c: Context) = p(c).getLong("an", 0)
    fun cek(c: Context) = p(c).edit().putLong("an", System.currentTimeMillis()).apply()
}

/** Widget içeriğini hazırlar. */
object WCek {
    private const val AC = "Ankara Ulaşım'ı aç"
    private fun an(dk: Int) = System.currentTimeMillis() / 60_000 * 60_000 + (dk - Saat.simdi()) * 60_000L

    suspend fun veri(c: Context, t: WTur, secim: String?): WVeri? = when (t) {
        WTur.DURAK -> (Depo.duraklar.firstOrNull { it.no == secim } ?: Depo.duraklar.firstOrNull())?.let { if (it.istasyon) istasyon(it) else durak(it) } ?: WVeri("Favori durak ekle", AC, hedef = "ankara://yakin/x", bos = true)
        WTur.RAYLI -> (Depo.duraklar.firstOrNull { it.no == secim } ?: Depo.duraklar.firstOrNull { it.istasyon })?.let { istasyon(it) } ?: if (Depo.duraklar.any { it.istasyon }) null else WVeri("Favori istasyon ekle", AC, hedef = "ankara://yakin/x", bos = true)
        WTur.HAT -> (Depo.hatlar.firstOrNull { it.first == secim } ?: Depo.hatlar.firstOrNull())?.let { hat(c, it.first) } ?: if (Depo.hatlar.isNotEmpty()) null else WVeri("Favori hat ekle", AC, hedef = "ankara://hatlar/x", bos = true)
        WTur.ROTA -> WVeri(if (Depo.ev != null) "Ev" else "Ev ekle", if (Depo.ev != null) "Rotayı aç" else AC, hedef = "ankara://yer/ev")
        WTur.DURUM -> durum()
        WTur.YAKIN -> yakin(c)
    }

    private suspend fun durak(d: Durak): WVeri? {
        val g = denet { Ego.gelisler(d.no) } ?: return null; val t = System.currentTimeMillis()
        val l = g.flatMap { x -> x.otobusler.take(2).map { WSatir(x.hat, x.ad, t + it.saniye * 1000L, canli = true) } }.sortedBy { it.an }
        return WVeri(d.ad, if (l.isEmpty()) "Yaklaşan otobüs yok" else "Durak ${d.no}", l.take(12), "ankara://durak/${d.no}")
    }

    private suspend fun istasyonSatir(d: Durak): List<WSatir>? {
        val h = d.hatlar.filter(::rayli).ifEmpty { (denet { Ego.durakHatlari(d.no) } ?: return null).map { it.kod } }; val s = Saat.simdi()
        return denet { Ego.rotalar(h) }.orEmpty().filter { it.value.last().no != d.no }.flatMap { (k, r) -> Saat.kalan(r.firstOrNull { it.no == d.no }?.saatler.orEmpty(), s).filter { it >= s }.take(4).map { WSatir(k, r.last().ad, an(it)) } }.sortedBy { it.an }
    }
    private suspend fun istasyon(d: Durak): WVeri? { val l = istasyonSatir(d) ?: return null; return WVeri(d.ad, if (l.isEmpty()) "Bugün başka sefer yok" else "Sıradaki seferler", l.take(14), "ankara://durak/${d.no}") }

    private suspend fun hat(c: Context, kod: String): WVeri? {
        val r = denet { Ego.rota(kod) }?.takeIf { it.isNotEmpty() } ?: return null; val hedef = "ankara://hat/$kod"
        Ego.konumlariTamamla(r) {}
        // Önce hattın üstündeki favori durak, yoksa son bilinen konuma en yakın durak
        val yer = Depo.sonKonum; val fav = Depo.duraklar.map { it.no }.toSet()
        val d = r.dropLast(1).firstOrNull { it.no in fav } ?: yer?.let { y -> r.dropLast(1).filter { Ego.bilinenKonum(it.no) != null }.minByOrNull { Ego.bilinenKonum(it.no)!!.metre(y) } } ?: r.first()
        if (rayli(kod)) { val s = Saat.simdi(); val l = Saat.kalan(d.saatler, s).filter { it >= s }; return WVeri(d.ad, r.last().ad + " yönü", l.take(6).map { WSatir(kod, r.last().ad, an(it)) }, hedef) }
        val o = (denet { Ego.hattakiler(kod, d.no) } ?: return null).filter { !it.gecti }.minByOrNull { it.saniye }
            ?: return WVeri(d.ad, "Yaklaşan otobüs yok", listOf(WSatir(kod, "", ek = "yok")), hedef)
        return WVeri(d.ad, "", listOf(WSatir(kod, d.ad, System.currentTimeMillis() + o.saniye * 1000L, canli = true)), hedef, kalan = o.kalan ?: -1)
    }

    private suspend fun durum(): WVeri? {
        Duyurular.yenile(); if (Duyurular.liste == null) return null
        val h = Depo.hatlar.map { it.first }.distinctBy(::hatAdi).ifEmpty { listOf("M1-D", "A1-D", "B1-D") }
        return WVeri("Hat durumu", "", h.map { WSatir(it, "", ek = if (Duyurular.hattin(it).isEmpty()) "duyuru yok" else "duyuru var") }.sortedBy { if (it.ek == "duyuru var") 0 else 1 }, "ankara://duyuru/x")
    }

    private suspend fun yakin(c: Context): WVeri? {
        val k = withTimeoutOrNull(2500) { Konum.al(c) }?.takeIf { it.metre(KIZILAY) < 90_000 } ?: Depo.sonKonum ?: return WVeri("Yakındaki duraklar", AC, hedef = "ankara://harita/x", bos = true)
        val l = denet { Ego.yakin(k, 700) }?.take(4) ?: return null
        val s = coroutineScope { l.map { d -> async { val x = if (d.istasyon) istasyonSatir(d)?.firstOrNull() else denet { Ego.gelisler(d.no) }?.firstOrNull { it.otobusler.isNotEmpty() }?.let { WSatir(it.hat, "", System.currentTimeMillis() + it.otobusler[0].saniye * 1000L, canli = true) }
            WSatir(x?.kod.orEmpty(), d.ad + "\n" + (d.mesafe?.let(::uzaklik) ?: ""), x?.an ?: 0, canli = x?.canli == true) } }.awaitAll() }
        return WVeri("Yakındaki duraklar", if (s.isEmpty()) "700 metre içinde durak yok" else "", s, "ankara://harita/x")
    }
}

/** Widget'ların ortak sağlayıcısı; türü ve başlangıç boyu alt sınıf söyler. */
abstract class Ulasim(val tur: WTur) : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = W.tazele(c, goAsync(), zorla = true)
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle?) { Ego.hazirla(c); Depo.hazirla(c); W.ciz(c, id, tur) }
    override fun onDeleted(c: Context, ids: IntArray) = WDepo.sil(c, ids)
}
class DurakK : Ulasim(WTur.DURAK)
class DurakO : Ulasim(WTur.DURAK)
class DurakB : Ulasim(WTur.DURAK)
class DurakSerit : Ulasim(WTur.DURAK)
class HatK : Ulasim(WTur.HAT)
class HatO : Ulasim(WTur.HAT)
class RayliK : Ulasim(WTur.RAYLI)
class RayliO : Ulasim(WTur.RAYLI)
class RotaK : Ulasim(WTur.ROTA)
class RotaO : Ulasim(WTur.ROTA)
class DurumK : Ulasim(WTur.DURUM)
class DurumO : Ulasim(WTur.DURUM)
class YakinO : Ulasim(WTur.YAKIN)

/** Telefon uyanıkken dakikada bir: dakikalar geri sayar, iki dakikada bir EGO'ya sorulur. */
class WSaat : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        // Galeriden eklenen widget'ın numarası ve seçilen favori
        val id = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0); val k = i.getStringExtra("secim")
        if (id != 0 && k != null) WDepo.sec(c, id, k)
        W.tazele(c, goAsync(), zorla = id != 0)
    }
}

object W {
    data class Cesit(val sinif: Class<out Ulasim>, val tur: WTur, val boy: String, val en: Int, val yuk: Int)
    val HEPSI = listOf(
        Cesit(DurakK::class.java, WTur.DURAK, "2×2", 165, 165), Cesit(DurakO::class.java, WTur.DURAK, "4×2", 350, 165), Cesit(DurakB::class.java, WTur.DURAK, "4×4", 350, 350), Cesit(DurakSerit::class.java, WTur.DURAK, "2×1", 165, 72),
        Cesit(HatK::class.java, WTur.HAT, "2×2", 165, 165), Cesit(HatO::class.java, WTur.HAT, "4×2", 350, 165), Cesit(RayliK::class.java, WTur.RAYLI, "2×2", 165, 165), Cesit(RayliO::class.java, WTur.RAYLI, "4×2", 350, 165),
        Cesit(RotaK::class.java, WTur.ROTA, "2×2", 165, 165), Cesit(RotaO::class.java, WTur.ROTA, "4×2", 350, 165), Cesit(DurumK::class.java, WTur.DURUM, "2×2", 165, 165), Cesit(DurumO::class.java, WTur.DURUM, "4×2", 350, 165), Cesit(YakinO::class.java, WTur.YAKIN, "4×2", 350, 165))
    private fun hepsi(c: Context) = AppWidgetManager.getInstance(c).let { m -> HEPSI.flatMap { x -> m.getAppWidgetIds(ComponentName(c, x.sinif)).map { it to x.tur } } }

    fun tazele(c0: Context, bekleyen: BroadcastReceiver.PendingResult?, zorla: Boolean) {
        val c = c0.applicationContext; Ego.hazirla(c); Depo.hazirla(c); val l = hepsi(c)
        if (l.isEmpty()) { bekleyen?.finish(); return }
        CoroutineScope(Dispatchers.Default).launch {
            try {
                l.forEach { (id, t) -> ciz(c, id, t) }
                if (zorla || System.currentTimeMillis() - WDepo.cekildi(c) > 110_000) {
                    WDepo.cek(c)
                    withTimeoutOrNull(8_500) { coroutineScope { l.forEach { (id, t) -> launch { denet { WCek.veri(c, t, WDepo.secim(c, id)) }?.let { WDepo.yaz(c, id, it); ciz(c, id, t) } } } } }
                }
            } finally { runCatching { kur(c) }; bekleyen?.finish() }
        }
    }

    /** RTC: telefonu uyandırmaz, uyanınca çalışır. */
    private fun kur(c: Context) {
        val pi = PendingIntent.getBroadcast(c, 7, Intent(c, WSaat::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val a = c.getSystemService(AlarmManager::class.java); val t = (System.currentTimeMillis() / 60_000 + 1) * 60_000
        if (android.os.Build.VERSION.SDK_INT < 31 || a.canScheduleExactAlarms()) a.setExact(AlarmManager.RTC, t, pi) else a.set(AlarmManager.RTC, t, pi)
    }

    private fun git(c: Context, no: Int, u: String) = PendingIntent.getActivity(c, no, Intent(Intent.ACTION_VIEW, Uri.parse(u), c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun ciz(c: Context, id: Int, t: WTur) {
        val m = AppWidgetManager.getInstance(c); val o = m.getAppWidgetOptions(id)
        val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 160).coerceIn(100, 460); val h = (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 190) - 35).coerceIn(52, 480)
        val x = WDepo.veri(c, id); val v = RemoteViews(c.packageName, R.layout.w_ulasim)
        v.setTextViewText(R.id.widget_ad, t.ad); v.setImageViewBitmap(R.id.img, WCiz.ciz(c, t, x, w, h)); v.setContentDescription(R.id.img, x?.let { "${it.baslik} ${it.alt}" } ?: t.ad)
        v.setOnClickPendingIntent(R.id.root, git(c, id * 8, x?.hedef?.takeIf { it.isNotEmpty() } ?: "ankara://ana/x"))
        val dortlu = t == WTur.ROTA && w >= 250; v.setViewVisibility(R.id.dortlu, if (dortlu) View.VISIBLE else View.GONE)
        if (dortlu) listOf(R.id.k1 to "ankara://ana/x", R.id.k2 to "ankara://yer/ev", R.id.k3 to "ankara://yer/is", R.id.k4 to (Depo.hatlar.firstOrNull()?.let { "ankara://hat/${it.first}" } ?: "ankara://hatlar/x")).forEachIndexed { i, (k, u) -> v.setOnClickPendingIntent(k, git(c, id * 8 + 1 + i, u)) }
        runCatching { m.updateAppWidget(id, v) }
    }
}

/** Birden çok favori varken widget'ın hangisini göstereceği sorulur. */
class WidgetSec : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); Ego.hazirla(this); Depo.hazirla(this)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0); val sonuc = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(Activity.RESULT_CANCELED, sonuc)
        val sinif = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider?.className; val t = W.HEPSI.firstOrNull { it.sinif.name == sinif }?.tur
        fun bitir(k: String?) { if (k != null) WDepo.sec(this, id, k); setResult(Activity.RESULT_OK, sonuc); W.tazele(this, null, true); finish() }
        val l = when (t) { WTur.DURAK -> Depo.duraklar.map { Triple(it.no, it.ad, if (it.istasyon) "İstasyon" else "Durak ${it.no}") }; WTur.RAYLI -> Depo.duraklar.filter { it.istasyon }.map { Triple(it.no, it.ad, "İstasyon") }; WTur.HAT -> Depo.hatlar.map { Triple(it.first, hatAdi(it.first), it.second) }; else -> emptyList() }
        if (l.size < 2) { bitir(l.firstOrNull()?.first); return }
        setContent { AppTheme(RENK, isSystemInDarkTheme()) {
            LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { Title("Hangisi görünsün?") }
                items(l) { (k, ad, alt) -> YerKarti(if (t == WTur.HAT) Line.BUS else Line.PIN, ad, alt) { bitir(k) } }
            }
        } }
    }
}

/** Uygulama içindeki widget galerisi. */
@Composable
fun WidgetEkrani(geri: () -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current; val veri = remember { mutableStateMapOf<WTur, WVeri>() }; val secim = remember { mutableStateMapOf<WTur, String>() }
    WTur.entries.forEach { t -> LaunchedEffect(t, secim[t]) { denet { WCek.veri(c, t, secim[t]) }?.let { veri[t] = it } } }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Row(verticalAlignment = Alignment.CenterVertically) { RoundIcon(Line.BACK, onClick = geri); Spacer(Modifier.width(12.dp)); Title("Widget'lar") } }
        items(WTur.entries) { t ->
            Column(Modifier.fillMaxWidth().glass(p).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column { Text(t.ad, color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold); Hint(t.aciklama) }
                val favoriler = when (t) { WTur.DURAK -> Depo.duraklar.map { it.no to it.ad }; WTur.RAYLI -> Depo.duraklar.filter { it.istasyon }.map { it.no to it.ad }; WTur.HAT -> Depo.hatlar.map { it.first to hatAdi(it.first) }; else -> emptyList() }
                if (favoriler.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { favoriler.forEachIndexed { i, (k, ad) -> Hap(ad, if (secim[t] == null) i == 0 else secim[t] == k) { secim[t] = k } } }
                W.HEPSI.filter { it.tur == t }.sortedByDescending { it.en * 10 + it.yuk }.chunkedBoy().forEach { satir ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { satir.forEach { x ->
                        val g = remember(veri[t]) { WCiz.ciz(c, t, veri[t], x.en, x.yuk).asImageBitmap() }
                        Column(Modifier.weight(1f, x.en > 200), horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(g, "${t.ad} ${x.boy}", Modifier.then(if (x.en > 200) Modifier.fillMaxWidth() else Modifier.width(142.dp)).aspectRatio(x.en / x.yuk.toFloat()))
                            Row(Modifier.padding(top = 6.dp).glass(p, RoundedCornerShape(16.dp)).clickable {
                                val m = AppWidgetManager.getInstance(c)
                                val sonra = PendingIntent.getBroadcast(c, 900 + W.HEPSI.indexOf(x), Intent(c, WSaat::class.java).putExtra("secim", secim[t] ?: favoriler.firstOrNull()?.first), (if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0) or PendingIntent.FLAG_UPDATE_CURRENT)
                                if (!m.isRequestPinAppWidgetSupported || !m.requestPinAppWidget(ComponentName(c, x.sinif), null, sonra)) Toast.makeText(c, "Ana ekranda boş yere basılı tutup Widget'lar bölümünden ekleyebilirsin", Toast.LENGTH_LONG).show()
                            }.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.PLUS, p.accent, 14.dp); Text("${x.boy} ekle", Modifier.padding(start = 6.dp), color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    } }
                }
            }
        }
        item { Hint("Yakındaki duraklar, uygulamanın bildiği son konumuna göredir.", Modifier.padding(horizontal = 6.dp)) }
    }
}
private fun List<W.Cesit>.chunkedBoy() = filter { it.en > 200 }.map { listOf(it) } + filter { it.en <= 200 }.chunked(2)
