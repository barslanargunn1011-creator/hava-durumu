package com.barslan.ankara

import java.util.Locale
import kotlin.math.ceil

/**
 * Kart türleri ve EGO'nun 23 Ağustos 2026 tarifesi (TL). Zam gelirse buradan güncellenir;
 * kullanıcı da Ayarlar'dan kendi ücretini yazabilir.
 * [aktarma] null: aktarma indirimi yok.
 */
enum class Kart(val ad: String, val binis: Double, val aktarma: Double?) {
    TAM("Tam", 40.0, 20.0),
    INDIRIMLI("Öğrenci / indirimli", 20.0, 12.0),
    OGRETMEN("Öğretmen", 30.0, 15.0),
    ABONMAN("Öğrenci abonmanı", 0.0, 0.0),
    NFC("Telefon (NFC)", 45.0, null),
    KREDI("Kredi / banka kartı", 46.0, null),
    UCRETSIZ("Ücretsiz", 0.0, 0.0)
}

object Ucret {
    const val TARIFE = "23 Ağustos 2026"
    const val ABONMAN_OGRENCI = 650.0
    const val ABONMAN_OGRETMEN = 1300.0
    const val ABONMAN_OGRETMEN_BINIS = 100
    private const val HAVALIMANI = 150.0
    private const val SABAH_TAM = 30.0
    const val AKTARMA_DK = 75
    const val AKTARMA_EN_COK = 2

    /** [binisler]: hat ve biniş dakikası, sırayla. İlk binişten sonraki 75 dakikada en çok iki indirimli aktarma. */
    fun yolculuk(kart: Kart, binisler: List<Pair<String, Int>>, ozelBinis: Double? = null, ozelAktarma: Double? = null): Double {
        val aktarma = if (kart.aktarma == null) null else ozelAktarma ?: kart.aktarma
        var toplam = 0.0; var ilk = Int.MIN_VALUE / 2; var n = 0
        for ((hat, dk) in binisler) {
            if (kart == Kart.UCRETSIZ) continue
            if (hat == "442") { toplam += HAVALIMANI; continue }
            if (aktarma != null && dk - ilk <= AKTARMA_DK && n < AKTARMA_EN_COK) { toplam += aktarma; n++ }
            else { toplam += binis(kart, dk, ozelBinis); ilk = dk; n = 0 }
        }
        return toplam
    }

    /** Tam kartla 06.00-07.00 arası şehir içi biniş indirimli. */
    fun binis(kart: Kart, dk: Int, ozel: Double? = null): Double =
        if (ozel != null) ozel else if (kart == Kart.TAM && dk % 1440 in 360 until 420) SABAH_TAM else kart.binis

    fun hesapla(s: Secenek) = yolculuk(Depo.kart, s.bacaklar.map { it.hat to it.kalkis }, Depo.ozelBinis, Depo.ozelAktarma)

    /** Aylık tutar: günde [yolculuk] yolculuk, her birinde [aktarma] aktarma, ayda [gun] gün; [sabah] ise günün ilki 07.00'den önce. */
    fun aylik(kart: Kart, yolculuk: Int, aktarma: Int, gun: Int, sabah: Boolean, ozelBinis: Double? = null, ozelAktarma: Double? = null): Double {
        if (kart == Kart.ABONMAN) return ABONMAN_OGRENCI
        fun tek(dk: Int) = yolculuk(kart, List(aktarma + 1) { "x" to dk + it * 20 }, ozelBinis, ozelAktarma)
        return gun * ((if (sabah) tek(380) else tek(720)) + (yolculuk - 1) * tek(1080))
    }

    fun yaz(t: Double): String = (if (t == Math.floor(t)) String.format(Locale("tr", "TR"), "%,d", t.toLong()) else String.format(Locale("tr", "TR"), "%,.2f", t)) + " TL"
    /** Abonmanın kâra geçtiği biniş sayısı. */
    fun basabas(binis: Double) = ceil(ABONMAN_OGRENCI / binis).toInt()
}
