package com.barslan.havadurumu

import kotlin.math.roundToInt

enum class OneriTur { SEMSIYE, MONT, CEKET, TISORT, BOT, ARABA, ARABA_YOK, CAMASIR, CAMASIR_YOK, GUNES, BUZ, RUZGAR, HAVA, YURUYUS, SU, SIS }

/** Kısa öneri: ne yapmalı ve neden. */
data class Oneri(val tur: OneriTur, val ad: String, val neden: String)

private val YAGMUR = setOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82, 95, 96, 99)
private val KAR = setOf(71, 73, 75, 77, 85, 86)

/** Saat 20'den sonra öneriler yarın içindir. */
fun oneriYarin(w: Weather) = saati(w) >= 20
private fun saati(w: Weather) = w.now.drop(11).take(2).toIntOrNull() ?: w.hours.firstOrNull()?.time?.take(2)?.toIntOrNull() ?: 12

/** Tahminden günlük öneriler çıkarır; ağ çağrısı yapmaz. En önemlisi başta. */
fun oneriler(w: Weather): List<Oneri> {
    val simdi = saati(w); val yarin = oneriYarin(w); val g = if (yarin) 1 else 0
    if (w.hours.isEmpty() || w.days.size <= g) return emptyList()
    fun sa(h: Hour) = h.time.take(2).toInt()
    // Saatler şu andan başlayıp 24 saat sürer; saat küçülünce ertesi güne geçilmiş demektir
    val gunlu = w.hours.mapIndexed { i, h -> (if (i > 0 && sa(h) <= sa(w.hours[0])) 1 else 0) to h }
    // Dışarıda olunan saatler
    val l = gunlu.filter { (d, h) -> d == g && (if (yarin) sa(h) in 7..19 else sa(h) in 6..23) }.map { it.second }.ifEmpty { w.hours.take(6) }
    val gun = w.days[g]; val out = mutableListOf<Oneri>()
    fun islak(h: Hour) = h.rain >= 60 || h.rain >= 40 && (h.code in YAGMUR || h.code in KAR || h.mm >= 0.2)
    fun ne(h: Hour) = if (!yarin && h === w.hours[0]) "Şu an" else "${h.time} gibi"

    val yagis = l.firstOrNull(::islak); val kar = l.firstOrNull { islak(it) && it.code in KAR }
    val ruzgar = maxOf(l.maxOf { it.wind }, if (yarin) gun.wind else 0.0)
    // Hissedilen fark yalnızca şu an için biliniyor; günün kalanına da uygulanır
    val fark = (w.feels - w.temp).coerceIn(-8.0, 6.0)
    val enAz = l.minOf { it.temp } + fark; val enCok = l.maxOf { it.temp } + fark

    if (l.any { islak(it) && it.temp <= 1 } || l.any { it.code in setOf(56, 57, 66, 67) }) out += Oneri(OneriTur.BUZ, "Yola erken çık", "Yollar buzlanabilir")
    if (kar != null) out += Oneri(OneriTur.BOT, "Bot giy", "${ne(kar)} kar yağıyor")
    else if (yagis != null) {
        val son = "${ne(yagis)} yağmur, olasılık %${yagis.rain}"
        out += if (ruzgar >= 45) Oneri(OneriTur.SEMSIYE, "Yağmurluk giy", "$son; rüzgâr şemsiyeyi çevirir") else Oneri(OneriTur.SEMSIYE, "Şemsiye al", son)
    }
    val his = if (enAz.roundToInt() == enCok.roundToInt()) "Hissedilen ${enAz.roundToInt()}°" else "Hissedilen ${enAz.roundToInt()}° ile ${enCok.roundToInt()}° arası"
    val orta = (enAz + enCok) / 2
    out += when {
        orta <= 0 -> Oneri(OneriTur.MONT, "Kalın mont, atkı ve eldiven", his)
        orta <= 9 -> Oneri(OneriTur.MONT, "Mont giy", his)
        orta <= 15 -> Oneri(OneriTur.CEKET, "Ceket giy", his)
        orta <= 20 -> Oneri(OneriTur.CEKET, "İnce bir ceket yeter", his)
        orta <= 28 -> Oneri(OneriTur.TISORT, "İnce giyin", his)
        else -> Oneri(OneriTur.SU, "Çok ince giyin, su iç", his)
    }
    if (orta > 15 && enAz < 15 && enCok - enAz >= 9) out += Oneri(OneriTur.CEKET, "Yanına bir üst al", "Akşam ${enAz.roundToInt()}° hissedilecek")
    l.firstOrNull { it.code == 45 || it.code == 48 }?.let { out += Oneri(OneriTur.SIS, "Yavaş sür", "${ne(it)} sis var") }
    if (ruzgar >= 45) out += Oneri(OneriTur.RUZGAR, "Balkonu topla", "Rüzgâr saatte ${ruzgar.roundToInt()} km'ye çıkıyor")
    if (!yarin && w.uv >= 6 && simdi < 16) out += Oneri(OneriTur.GUNES, "Güneş kremi sür", "UV indeksi ${w.uv.roundToInt()}")
    if (!yarin && (w.aqi ?: 0) > 100) out += Oneri(OneriTur.HAVA, "Dışarıda spor yapma", "Hava kirli, indeks ${w.aqi}")

    // Araba: bugün kalan saatler ve sonraki iki gün
    fun yagisli(d: Day) = d.rain >= 50 && d.mm >= 0.5
    val sonra = w.days.drop(g + 1).take(2); val gunAdi = if (yarin) listOf("öbür gün", "3 gün sonra") else listOf("yarın", "öbür gün")
    val k = sonra.indexOfFirst(::yagisli)
    if (yagis != null) out += Oneri(OneriTur.ARABA_YOK, "Araba yıkama", if (yarin) "Yarın yağış var" else "Bugün yağış var")
    else if (k >= 0) out += Oneri(OneriTur.ARABA_YOK, "Araba yıkama", "${gunAdi[k].replaceFirstChar { if (it == 'ö') 'Ö' else it.uppercaseChar() }} yağış var")
    else if (sonra.size == 2 && enCok >= 4) out += Oneri(OneriTur.ARABA, "Araba yıkanır", "3 gün yağış beklenmiyor")

    // Çamaşır ve yürüyüş gündüz işi
    val gunduz = l.filter { sa(it) in 9..18 }
    if (gunduz.size >= 4) {
        if (yagis != null && sa(yagis) <= 19) out += Oneri(OneriTur.CAMASIR_YOK, "Çamaşırı içeride kurut", "Dışarısı ıslanacak")
        else if (yagis == null && gunduz.maxOf { it.temp } >= 14) out += Oneri(OneriTur.CAMASIR, "Çamaşırı dışarı as", "Akşama kadar kuru")
    }
    if ((w.aqi ?: 0) <= 100) l.filter { sa(it) in 8..20 && it.rain < 30 && it.wind < 30 && it.temp + fark in 6.0..30.0 }
        .minByOrNull { kotlin.math.abs(it.temp + fark - 20) }?.let { out += Oneri(OneriTur.YURUYUS, "Yürüyüşe çık", "En uygun saat ${it.time}, ${it.temp.roundToInt()}°") }
    return out
}
