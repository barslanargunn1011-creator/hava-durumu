package com.barslan.harfiyen

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate

enum class Ekran { ANA, GUN, SERBEST, CEMBER, YARIS, KELIMELER, AYAR }

object Kontrol {
    lateinit var ayar: SharedPreferences
    lateinit var kelimeler: Kelimeler
    private lateinit var ses: SoundPool
    private lateinit var titresim: Vibrator
    private var tik = 0

    var ekran by mutableStateOf(Ekran.ANA)
    var tema by mutableIntStateOf(1)
    var sesli by mutableStateOf(true)
    var titrek by mutableStateOf(true)
    var ad by mutableStateOf("Ben")
    var mesaj by mutableStateOf<String?>(null)
    /** Geçersiz kelimede satırı sallamak için artar */
    var salla by mutableIntStateOf(0)

    var gun by mutableLongStateOf(0L)
    var gunun by mutableStateOf(Tahmin("....."))
    var serbest by mutableStateOf(Tahmin("....."))
    var yazilan by mutableStateOf("")

    // çember
    var bolum by mutableIntStateOf(0)
    var bulunan by mutableStateOf(setOf<String>())
    var acik by mutableStateOf(setOf<Pair<Int, Int>>())
    var fazla by mutableStateOf(setOf<String>())
    var ipucu by mutableIntStateOf(10)
    var sirala by mutableStateOf("")
    var surum by mutableIntStateOf(0)

    fun hazirla(c: Context) {
        if (::ayar.isInitialized) { gunBak(); return }
        ayar = c.getSharedPreferences("harfiyen", Context.MODE_PRIVATE)
        fun oku(a: String) = c.assets.open(a).bufferedReader().use { it.readText() }
        kelimeler = Kelimeler(oku("gizli.txt"), oku("sozluk.txt"), oku("cember.txt"))
        tema = ayar.getInt("tema", 1).coerceIn(0, 2); sesli = ayar.getBoolean("ses", true); titrek = ayar.getBoolean("titre", true); ad = ayar.getString("ad", "Ben") ?: "Ben"
        ses = SoundPool.Builder().setMaxStreams(3).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
        tik = ses.load(c.applicationContext, R.raw.tas, 1)
        @Suppress("DEPRECATION")
        titresim = c.applicationContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        gunBak()
        val s = ayar.getString("serbest", null)?.split(" ")
        if (s != null && s[0].length in 4..7) serbest = Tahmin(s[0], s.drop(1).filter { it.length == s[0].length }) else yeniSerbest(5)
        bolumAc(ayar.getInt("bolum", 0))
        ipucu = ayar.getInt("ipucu", 10)
    }

    fun cal() { if (sesli) ses.play(tik, .35f, .35f, 1, 0, 1.15f) }
    fun titre(ms: Long = 12) { if (titrek) runCatching { titresim.vibrate(VibrationEffect.createOneShot(ms, 80)) } }
    fun soyle(s: String) { mesaj = s; titre(40) }

    /** Gece yarısı geçince yeni kelimeye geçer. */
    fun gunBak() {
        val g = LocalDate.now().toEpochDay()
        if (g == gun) return
        gun = g
        val k = kelimeler.gunun(g)
        gunun = Tahmin(k, if (ayar.getLong("gun", 0) == g) ayar.getString("gun_t", "")!!.split(" ").filter { it.length == k.length } else emptyList())
        if (ekran == Ekran.GUN) yazilan = ""
    }

    /** Üst üste bulunan gün; dün oynanmadıysa sıfır. */
    val seri: Int get() { surum; val s = ayar.getLong("seri_gun", 0); return if (s == gun || s == gun - 1) ayar.getInt("seri", 0) else 0 }

    fun yeniSerbest(n: Int) {
        val l = kelimeler.liste(n)
        val son = ayar.getString("son_$n", "")!!.split(" ").filter { it.isNotEmpty() }
        val k = l.filter { it !in son && it != gunun.gizli }.ifEmpty { l }.random()
        ayar.edit().putString("son_$n", (son + k).takeLast(l.size * 2 / 3).joinToString(" ")).apply()
        serbest = Tahmin(k); yazilan = ""; serbestSakla()
    }
    private fun serbestSakla() = ayar.edit().putString("serbest", (listOf(serbest.gizli) + serbest.tahminler).joinToString(" ")).apply()

    fun simdiki(): Tahmin = when (ekran) { Ekran.GUN -> gunun; Ekran.YARIS -> Yaris.oyun; else -> serbest }

    fun harf(c: Char) { val t = simdiki(); if (!t.bitti && yazilan.length < t.gizli.length) { yazilan += c; cal(); titre(8) } }
    fun sil() { if (yazilan.isNotEmpty()) { yazilan = yazilan.dropLast(1); titre(8) } }

    fun gir() {
        val t = simdiki()
        if (t.bitti) return
        if (yazilan.length < t.gizli.length) { salla++; soyle("${t.gizli.length} harf yaz"); return }
        if (yazilan !in kelimeler.sozluk) { salla++; soyle("Sözlükte böyle bir kelime yok"); return }
        if (yazilan in t.tahminler) { salla++; soyle("Bunu zaten denedin"); return }
        val y = Tahmin(t.gizli, t.tahminler + yazilan)
        yazilan = ""
        when (ekran) {
            Ekran.GUN -> { gunun = y; ayar.edit().putLong("gun", gun).putString("gun_t", y.tahminler.joinToString(" ")).apply(); if (y.bitti) gunBitti(y) }
            Ekran.YARIS -> Yaris.tahmin(y)
            else -> { serbest = y; serbestSakla(); if (y.bitti) say("serbest", y) }
        }
        if (y.bulundu) kelimeEkle(y.gizli)
        titre(if (y.bulundu) 60 else 15)
    }

    private fun say(k: String, t: Tahmin) {
        ayar.edit().putInt("${k}_oyun", ayar.getInt("${k}_oyun", 0) + 1).putInt("${k}_bul", ayar.getInt("${k}_bul", 0) + if (t.bulundu) 1 else 0).apply(); surum++
    }

    private fun gunBitti(t: Tahmin) {
        val onceki = seri
        say("gun", t)
        val e = ayar.edit()
        if (t.bulundu) {
            val s = onceki + 1
            e.putInt("seri", s).putLong("seri_gun", gun).putInt("en_seri", maxOf(s, ayar.getInt("en_seri", 0))).putInt("dag_${t.tahminler.size}", ayar.getInt("dag_${t.tahminler.size}", 0) + 1)
        } else e.putInt("seri", 0)
        e.apply(); surum++
    }

    fun kelimeEkle(k: String) {
        val s = ayar.getString("buldum", "")!!.split(" ").filter { it.isNotEmpty() }
        if (k !in s) { ayar.edit().putString("buldum", (listOf(k) + s).take(3000).joinToString(" ")).apply(); surum++ }
    }
    fun buldum(): List<String> { surum; return ayar.getString("buldum", "")!!.split(" ").filter { it.isNotEmpty() } }

    // ---- çember ----
    val b: Bolum get() = kelimeler.bolumler[bolum % kelimeler.bolumler.size]
    val bolumBitti: Boolean get() = b.yerler.all { it.kelime in bulunan }

    fun bolumAc(n: Int) {
        val ayni = ayar.getInt("bolum", 0) == n
        bolum = n; sirala = b.harfler
        fun l(k: String) = if (ayni) ayar.getString(k, "")!!.split(" ").filter { it.isNotEmpty() } else emptyList()
        bulunan = l("c_bul").toSet(); fazla = l("c_fazla").toSet()
        acik = l("c_acik").mapNotNull { x -> x.split(",").mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toSet()
        cemberSakla()
    }
    private fun cemberSakla() = ayar.edit().putInt("bolum", bolum).putString("c_bul", bulunan.joinToString(" ")).putString("c_fazla", fazla.joinToString(" ")).putString("c_acik", acik.joinToString(" ") { "${it.first},${it.second}" }).putInt("ipucu", ipucu).apply()

    fun cemberDene(k: String) {
        if (k.length < 3 || bolumBitti) { if (k.length == 2) mesaj = "En az 3 harf"; return }
        val y = b.yerler.firstOrNull { it.kelime == k }
        when {
            y != null && k !in bulunan -> { bulunan = bulunan + k; kelimeEkle(k); cal(); titre(30); tamamla(); if (bolumBitti) { ipucu++; titre(80) } }
            y != null || k in fazla -> mesaj = "Bunu buldun"
            k in kelimeler.sozluk -> { fazla = fazla + k; val t = ayar.getInt("fazla_top", 0) + 1; ayar.edit().putInt("fazla_top", t).apply(); cal(); if (t % 5 == 0) { ipucu++; mesaj = "Ek kelime: ${k.buyuk()} · 1 ipucu kazandın" } else mesaj = "Ek kelime: ${k.buyuk()}" }
            else -> { salla++; titre(40) }
        }
        cemberSakla()
    }

    /** İpuçlarıyla ya da kesişen kelimelerle bütün harfleri açılan kelime bulunmuş sayılır. */
    private fun tamamla() {
        while (true) {
            val a = acikGozler()
            val y = b.yerler.firstOrNull { it.kelime !in bulunan && it.gozler().all { g -> g in a } } ?: return
            bulunan = bulunan + y.kelime
        }
    }
    fun acikGozler(): Set<Pair<Int, Int>> = b.yerler.filter { it.kelime in bulunan }.flatMap { it.gozler() }.toSet() + acik

    fun ipucuAc() {
        if (bolumBitti) return
        if (ipucu <= 0) { soyle("İpucun bitti. Bölüm bitirince ve her 5 ek kelimede 1 ipucu gelir."); return }
        val a = acikGozler()
        val g = b.yerler.flatMap { it.gozler() }.distinct().filter { it !in a }.randomOrNull() ?: return
        ipucu--; acik = acik + g; tamamla(); if (bolumBitti) ipucu++
        cal(); cemberSakla()
    }
    fun karistir() { sirala = sirala.toList().shuffled().joinToString(""); titre() }

    fun git(e: Ekran) { yazilan = ""; mesaj = null; gunBak(); ekran = e }
}
