package com.barslan.okey

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val KURAL_SURUMU = 2

enum class Ekran { ANA, MASA, LOBI, AYAR, KURAL }
enum class Mod { YEREL, EV, KONUK }

/** Uygulamanın tek durumu: ekran, oyun, ıstaka ve ayarlar. Hepsi ana iş parçacığında değişir. */
object Kontrol {
    lateinit var ayar: SharedPreferences
    private lateinit var ses: SoundPool
    private lateinit var titresim: Vibrator
    private val sesler = IntArray(4)
    val kapsam: CoroutineScope = MainScope()

    var ekran by mutableStateOf(Ekran.ANA)
    var oyun by mutableStateOf<Oyun?>(null)
    var mod by mutableStateOf(Mod.YEREL)
    var ben by mutableIntStateOf(0)
    var mesaj by mutableStateOf<String?>(null)
    var secili by mutableIntStateOf(-1)
    /** Istaka: iki sıra; -1 boş göz. */
    var raf by mutableStateOf(IntArray(32) { -1 })
    var tema by mutableIntStateOf(1)
    var sesli by mutableStateOf(true)
    var titrek by mutableStateOf(true)
    var hiz by mutableIntStateOf(1)
    /** 101: işlek taş sıran gelince kendisi işlensin */
    var oto by mutableStateOf(true)
    var ad by mutableStateOf("Ben")
    /** Yarım kalan yerel oyunun kısa tarifi */
    var yarim by mutableStateOf<String?>(null)
    var istatistik by mutableIntStateOf(0)

    private var botIsi: Job? = null
    private var dilek = -1

    fun hazirla(c: Context) {
        if (::ayar.isInitialized) return
        ayar = c.getSharedPreferences("okey", Context.MODE_PRIVATE)
        tema = ayar.getInt("tema", 1).coerceIn(0, 2); sesli = ayar.getBoolean("ses", true); titrek = ayar.getBoolean("titre", true); oto = ayar.getBoolean("oto", true); hiz = ayar.getInt("hiz", 1); ad = ayar.getString("ad", "Ben") ?: "Ben"
        if (ayar.getString("cihaz", null) == null) ayar.edit().putString("cihaz", java.util.UUID.randomUUID().toString().take(12)).apply()
        ses = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
        intArrayOf(R.raw.tas, R.raw.cek, R.raw.sira, R.raw.kazan).forEachIndexed { i, r -> sesler[i] = ses.load(c.applicationContext, r, 1) }
        @Suppress("DEPRECATION")
        titresim = c.applicationContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        // Kurallar değişince yarım kalan oyun silinir, yeni kurallarla baştan başlanır (istatistik kalır)
        if (ayar.getInt("kural", 1) != KURAL_SURUMU) ayar.edit().remove("oyun").remove("raf").putInt("kural", KURAL_SURUMU).apply()
        yarimOku()
    }

    private fun yarimOku() {
        val o = ayar.getString("oyun", null)?.let { Oyun.oku(it) }
        yarim = if (o == null || o.durum == 2) null else "${if (o.yuzbir) "101" else "Okey"}, ${o.elNo}. el"
    }

    fun cal(n: Int) { if (sesli) ses.play(sesler[n], .7f, .7f, 1, 0, 1f) }
    /** Zafer sesi ve titreşimi. */
    fun kutla(buyuk: Boolean) { cal(if (buyuk) 3 else 2); if (titrek) runCatching { titresim.vibrate(if (buyuk) VibrationEffect.createWaveform(longArrayOf(0, 60, 90, 60, 90, 220), -1) else VibrationEffect.createOneShot(60, 140)) } }
    fun titre(ms: Long = 18) { if (titrek) runCatching { titresim.vibrate(VibrationEffect.createOneShot(ms, 90)) } }

    fun yeniYerel(yuzbir: Boolean, esli: Boolean, el: Int, katla: Boolean, zorluk: Int) {
        Ag.kapat(); mod = Mod.YEREL; ben = 0
        baslat(Oyun(yuzbir, esli, el, katla, zorluk, arrayOf(ad, "Ayla", "Defne", "Kerem"), booleanArrayOf(false, true, true, true)))
    }

    fun baslat(o: Oyun) { o.dagit(); rafSifirla(o); yerlestir(o); ekran = Ekran.MASA }

    fun devam() {
        val o = ayar.getString("oyun", null)?.let { Oyun.oku(it) } ?: return
        Ag.kapat(); mod = Mod.YEREL; ben = 0
        rafSifirla(o)
        ayar.getString("raf", "")!!.split(",").mapNotNull { it.toIntOrNull() }.let { if (it.size == raf.size) raf = it.toIntArray() }
        yerlestir(o); ekran = Ekran.MASA
    }

    fun rafSifirla(o: Oyun) { raf = IntArray(if (o.yuzbir) 32 else 30) { -1 }; secili = -1; botIsi?.cancel() }

    /** Yeni durumu göster, kaydet, karşıya gönder, sıra bilgisayardaysa oynat. */
    fun yerlestir(o: Oyun) {
        val eski = oyun
        val yeniEl = eski == null || eski.elNo != o.elNo || eski.yuzbir != o.yuzbir
        if (yeniEl) rafSifirla(o)
        oyun = o
        rafEsitle(o, raf.all { it < 0 })
        if (eski != null && !yeniEl && eski.no != o.no) {
            cal(if (o.asama == AT) 1 else 0)
            if (o.durum == 0 && o.sira == ben && eski.sira != ben) { cal(2); titre(30) }
        }
        if (mod == Mod.YEREL) {
            ayar.edit().putString("oyun", o.yaz()).putString("raf", raf.joinToString(",")).apply()
            yarimOku()
        }
        if (o.durum == 2 && eski?.durum != 2 && eski != null) {
            val k = if (o.yuzbir) "101" else "okey"
            ayar.edit().putInt("oynanan_$k", ayar.getInt("oynanan_$k", 0) + 1).putInt("kazanilan_$k", ayar.getInt("kazanilan_$k", 0) + if (ben in o.kazananlar()) 1 else 0).apply()
            istatistik++
        }
        if (mod == Mod.EV) Ag.yayinla(o)
        if (mod != Mod.KONUK) bot(o)
    }

    private fun bot(o: Oyun) {
        botIsi?.cancel()
        if (o.durum != 0 || !o.bot[o.sira]) return
        botIsi = kapsam.launch {
            delay(longArrayOf(1500, 850, 350)[hiz.coerceIn(0, 2)])
            val y = withContext(Dispatchers.Default) { Oyun.oku(o.yaz())?.also { Bot(it, it.sira).oyna() } } ?: return@launch
            if (oyun === o && y.no != o.no) yerlestir(y)
        }
    }

    /** Ekranda değilken bilgisayar beklesin; Wi-Fi oyununda masa sürer. */
    fun durdur() { if (mod == Mod.YEREL) botIsi?.cancel(); if (oyun != null && mod == Mod.YEREL) ayar.edit().putString("raf", raf.joinToString(",")).apply() }
    fun surdur() { val o = oyun; if (o != null && mod == Mod.YEREL && ekran == Ekran.MASA) bot(o) }

    fun hamle(k: String, goz: Int = -1) {
        val o = oyun ?: return
        dilek = goz
        if (mod == Mod.KONUK) { Ag.gonder(k); return }
        uygula(ben, k)?.let { soyle(it) }
    }

    fun soyle(s: String) { mesaj = s; titre(40) }

    fun uygula(p: Int, k: String): String? {
        val o = oyun ?: return "Oyun yok"
        val y = Oyun.oku(o.yaz()) ?: return "Oyun okunamadı"
        val a = k.split(" ")
        fun s(i: Int) = a.getOrNull(i)?.toIntOrNull() ?: -9
        val h = when (a[0]) {
            "cek" -> y.cek(p); "al" -> y.al(p); "geri" -> y.geri(p); "at" -> y.at(p, s(1)); "isle" -> y.isle(p, s(1), s(2))
            "goster" -> y.goster(p); "bitir" -> y.bitir(p, s(1))
            "ac" -> y.ac(p, a.getOrElse(1) { "" }.split(";").map { g -> g.split(",").mapNotNull { it.toIntOrNull() } })
            "yeni" -> if (p != ben || y.durum != 1) "El sürüyor" else { y.dagit(); null }
            else -> "Bilinmeyen hamle"
        }
        if (h == null) yerlestir(y)
        return h
    }

    // ---- ıstaka ----
    val sutun get() = raf.size / 2

    private fun rafEsitle(o: Oyun, ilk: Boolean) {
        val el = o.eller[ben].filter { it >= 0 }
        val r = raf.clone()
        for (i in r.indices) if (r[i] >= 0 && r[i] !in el) r[i] = -1
        val yeni = el.filter { it !in r }
        if (ilk) { raf = r; diz(false); return }
        for (t in yeni) {
            if (dilek in r.indices) { raf = r; koy(t, dilek); raf.copyInto(r); dilek = -1; if (t in r) continue }
            val son = r.indexOfLast { it >= 0 }
            val g = (son + 1 until r.size).firstOrNull { r[it] < 0 } ?: r.indexOfLast { it < 0 }
            if (g >= 0) r[g] = t
        }
        dilek = -1
        raf = r
        if (secili !in el) secili = -1
    }

    /** Taşı göze koyar; doluysa komşuları en yakın boşluğa doğru kaydırır. */
    fun koy(t: Int, goz: Int) {
        if (goz !in raf.indices) return
        val r = raf.clone()
        val eski = r.indexOf(t)
        if (eski == goz) return
        if (eski >= 0) r[eski] = -1
        if (r[goz] >= 0) {
            val bas = goz / sutun * sutun
            val sag = (goz until bas + sutun).firstOrNull { r[it] < 0 }
            val sol = (goz downTo bas).firstOrNull { r[it] < 0 }
            when {
                sag != null && (sol == null || sag - goz <= goz - sol) -> for (i in sag downTo goz + 1) r[i] = r[i - 1]
                sol != null -> for (i in sol until goz) r[i] = r[i + 1]
                eski >= 0 -> r[eski] = r[goz]
                else -> return
            }
        }
        r[goz] = t
        raf = r
    }

    fun diz(cift: Boolean) {
        val o = oyun ?: return
        val k = o.kural
        val el = o.eller[ben].filter { it >= 0 }
        val gr = if (cift) k.ciftler(el) else k.enIyi(el, o.yuzbir).map { it.taslar }
        val kul = gr.flatten().toSet()
        val kalan = el.filter { it !in kul }.sortedWith(compareBy({ k.okey(it) }, { if (cift) k.sayi(it) else k.renk(it) }, { if (cift) k.renk(it) else k.sayi(it) }))
        for (bosluk in 1 downTo 0) {
            val r = IntArray(raf.size) { -1 }
            val dolu = intArrayOf(0, 0)
            var oldu = true
            for (g in gr.sortedByDescending { it.size }) {
                val s = (0..1).firstOrNull { dolu[it] + g.size <= sutun }
                if (s == null) { oldu = false; break }
                g.forEachIndexed { i, t -> r[s * sutun + dolu[s] + i] = t }
                dolu[s] += g.size + bosluk
            }
            if (!oldu) continue
            val yer = (dolu[0] until sutun).toList().let { if (dolu[1] == 0 && kalan.size > it.size) it else emptyList() } + (dolu[1] until sutun).map { it + sutun } + (dolu[0] until sutun)
            val bos = yer.distinct()
            if (bos.size < kalan.size) continue
            kalan.forEachIndexed { i, t -> r[bos[i]] = t }
            raf = r; return
        }
        // Sığmazsa aralıksız diz
        val r = IntArray(raf.size) { -1 }
        (gr.flatten() + kalan).forEachIndexed { i, t -> r[i] = t }
        raf = r
    }

    /** Istakada yan yana duran geçerli perler ve çiftler. */
    fun perler(): Pair<List<Per>, List<List<Int>>> {
        val o = oyun ?: return emptyList<Per>() to emptyList()
        val el = o.eller[ben]
        val per = ArrayList<Per>()
        val cift = ArrayList<List<Int>>()
        for (s in 0..1) {
            var g = ArrayList<Int>()
            for (i in 0..sutun) {
                val t = if (i < sutun) raf[s * sutun + i] else -1
                if (t >= 0 && t in el) { g.add(t); continue }
                if (g.size >= 3) {
                    val p = o.kural.coz(g)
                    if (p != null) per.add(p) else per.addAll(o.kural.enIyi(g, true))
                }
                if (g.size >= 2 && g.size % 2 == 0 && g.chunked(2).all { o.kural.cift(it[0], it[1]) }) cift.addAll(g.chunked(2))
                g = ArrayList()
            }
        }
        return per to cift
    }

    fun cik() {
        durdur(); botIsi?.cancel(); Ag.kapat(); oyun = null; mod = Mod.YEREL; ben = 0; ekran = Ekran.ANA; yarimOku()
    }
}
