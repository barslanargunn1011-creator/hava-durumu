package com.barslan.kurgu

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val Vurgu = androidx.compose.ui.graphics.Color(0xFFFF4D6D)

/** Açık taslağın durumu: seçim, geri alma ve kayıt. */
class Editor(val c: Context, ilk: Proje, private val s: CoroutineScope) {
    val oynat = Oynat(c)
    var p by mutableStateOf(ilk); private set
    var klipSec by mutableStateOf<Long?>(null); private set
    var yaziSec by mutableStateOf<Long?>(null); private set
    var pano by mutableStateOf(""); private set
    var gecisNo by mutableIntStateOf(0); private set
    var kirpiliyor by mutableStateOf(false); var kirpAn by mutableLongStateOf(0L)
    var mesgul by mutableStateOf(false); private set
    private val geri = ArrayDeque<Proje>(); private val ileri = ArrayDeque<Proje>(); var geriVar by mutableStateOf(false); private set; var ileriVar by mutableStateOf(false); private set
    private var yaz: Job? = null
    val klip get() = p.klipler.firstOrNull { it.id == klipSec }
    val yazi get() = p.yazilar.firstOrNull { it.id == yaziSec }
    /** Düzenleme panelleri seçili klibe, yoksa ekrandakine uygulanır. */
    val hedef get() = klip ?: p.klipler.getOrNull(p.sira(oynat.t))

    init { oynat.kur(ilk) }
    private fun say() { geriVar = geri.isNotEmpty(); ileriVar = ileri.isNotEmpty() }
    /** Şu anki hali geri alma listesine koyar. */
    fun anla() { geri.addLast(p); if (geri.size > 60) geri.removeFirst(); ileri.clear(); say() }
    fun degis(y: Proje) { if (y == p) return; anla(); uygula(y) }
    fun sessiz(y: Proje) { p = y; if (!kirpiliyor) oynat.kur(y); kaydet() }
    private fun uygula(y: Proje) { p = y; if (klip == null) klipSec = null; if (yazi == null) yaziSec = null; if (klipSec == null && yaziSec == null && pano in KLIP_PANO + YAZI_PANO) pano = ""; oynat.kur(y); kaydet() }
    fun bitir(t: Long) { p = p.topla(); oynat.kur(p); oynat.git(t, true); kaydet() }
    fun geriAl() { val x = geri.removeLastOrNull() ?: return; ileri.addLast(p); say(); uygula(x) }
    fun ileriAl() { val x = ileri.removeLastOrNull() ?: return; geri.addLast(p); say(); uygula(x) }
    private fun kaydet() { yaz?.cancel(); yaz = s.launch { delay(500); hemenYaz() } }
    suspend fun hemenYaz() { val y = p.copy(degisti = System.currentTimeMillis()); if (y.klipler.isNotEmpty()) withContext(Dispatchers.IO) { runCatching { Depo.yaz(c, y) } } }

    fun ac(x: String) { pano = if (pano == x) "" else x }
    fun birak() { klipSec = null; yaziSec = null; pano = "" }
    fun klipDokun(id: Long) { if (klipSec == id) klipSec = null else { klipSec = id; yaziSec = null }; pano = "" }
    fun yaziDokun(id: Long) { yaziSec = id; klipSec = null; if (pano !in YAZI_PANO) pano = ""; yazi?.let { if (oynat.t !in it.bas until it.son) oynat.git(it.bas + (it.son - it.bas) / 2, true) } }
    fun gecisSec(i: Int) { klipSec = null; yaziSec = null; gecisNo = i; pano = "gecis" }

    fun ekle(l: List<Uri>) { if (l.isEmpty() || mesgul) return; mesgul = true; s.launch {
        val y = withContext(Dispatchers.IO) { l.mapNotNull { Depo.klipYap(c, it) } }; mesgul = false
        if (y.size < l.size) mesaj("${l.size - y.size} dosya açılamadı"); if (y.isEmpty()) return@launch
        val i = if (p.klipler.isEmpty()) 0 else { val k = p.sira(oynat.t); if (oynat.t - p.baslangic(k) > p.klipler[k].sure / 2) k + 1 else k }
        val yeni = p.copy(klipler = p.klipler.toMutableList().apply { addAll(i, y) }); degis(yeni); oynat.git(yeni.baslangic(i), true) } }
    fun muzikSec(u: Uri) { mesgul = true; s.launch { val m = withContext(Dispatchers.IO) { Depo.muzikYap(c, u) }; mesgul = false; if (m == null) mesaj("Bu dosyada ses yok ya da açılamadı") else degis(p.copy(muzik = m)) } }
    fun hazirMuzik(i: Int) { mesgul = true; s.launch { val m = withContext(Dispatchers.Default) { Depo.hazirMuzik(c, i) }; mesgul = false; degis(p.copy(muzik = m.copy(ses = p.muzik?.ses ?: .7f))); if (!oynat.oynuyor) oynat.oyna() } }
    fun yaziEkle(metin: String, cikartma: Boolean) { val t = p.toplam; val b = oynat.t.coerceIn(0, maxOf(0, t - 1000)); val y = Yazi(Depo.yeniId(), metin, b, minOf(t, b + 3000), y = if (cikartma) .5f else .72f, boyut = if (cikartma) .22f else .085f, cikartma = cikartma)
        degis(p.copy(yazilar = p.yazilar + y)); yaziSec = y.id; klipSec = null; pano = if (cikartma) "" else "yazibicim"; if (oynat.oynuyor) oynat.dur() }
    fun bol() { val y = p.bol(oynat.t, Depo.yeniId()); if (y == null) mesaj("Bölmek için çizgiyi klibin ortalarına getir") else { degis(y); klipSec = null } }
    fun sil() { yazi?.let { y -> degis(p.copy(yazilar = p.yazilar.filter { it.id != y.id })); yaziSec = null; pano = ""; return }
        val k = klip ?: return; if (p.klipler.size == 1) { mesaj("Son klip silinemez"); return }; degis(p.sil(k.id)); pano = "" }
    fun mesaj(t: String) = android.widget.Toast.makeText(c, t, android.widget.Toast.LENGTH_SHORT).show()
    companion object { val KLIP_PANO = setOf("hiz", "ses", "sure"); val YAZI_PANO = setOf("yazibicim") }
}
