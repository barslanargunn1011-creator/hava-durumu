package com.barslan.qr

import android.content.Context
import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import org.json.JSONArray

/** Okunan kodun türü ve gösterilecek alanları. */
data class Sonuc(val ham: String, val tur: String, val baslik: String, val ayrinti: List<Pair<String, String>>)

object Qr {
    /** Ham metinden türü anlar: bağlantı, Wi-Fi, e-posta, telefon, SMS, kişi ya da düz metin. */
    fun coz(ham: String): Sonuc = when {
        ham.startsWith("http://", true) || ham.startsWith("https://", true) ->
            Sonuc(ham, "Bağlantı", ham.substringAfter("://").substringBefore('/'), listOf("Adres" to ham))
        ham.startsWith("WIFI:", true) -> {
            val ssid = alan(ham, "S"); val sifre = alan(ham, "P"); val guvenlik = alan(ham, "T")
            Sonuc(ham, "Wi-Fi", ssid.ifBlank { "Wi-Fi ağı" }, listOf("Ağ adı" to ssid, "Şifre" to sifre, "Güvenlik" to guvenlik.ifBlank { "Yok" }))
        }
        ham.startsWith("mailto:", true) -> Sonuc(ham, "E-posta", ham.substringAfter(':').substringBefore('?'), listOf("Adres" to ham.substringAfter(':').substringBefore('?')))
        ham.startsWith("tel:", true) -> Sonuc(ham, "Telefon", ham.substringAfter(':'), listOf("Numara" to ham.substringAfter(':')))
        ham.startsWith("SMSTO:", true) || ham.startsWith("sms:", true) -> Sonuc(ham, "SMS", ham.substringAfter(':').substringBefore(':'), listOf("Numara" to ham.substringAfter(':').substringBefore(':')))
        ham.startsWith("BEGIN:VCARD", true) -> Sonuc(ham, "Kişi", alan(ham, "FN").ifBlank { "Kişi kartı" }, listOf("Ad" to alan(ham, "FN"), "Telefon" to alan(ham, "TEL")))
        else -> Sonuc(ham, "Metin", ham.take(40), listOf("İçerik" to ham))
    }

    /** Wi-Fi kodu alanları: S:ad;P:şifre;... */
    private fun alan(ham: String, anahtar: String): String {
        val govde = ham.substringAfter(':', ham)
        val parca = govde.split(';').firstOrNull { it.startsWith("$anahtar:") }
        return parca?.substringAfter(':').orEmpty()
    }

    /** Metinden QR bitmap üretir. */
    fun uret(metin: String, boyut: Int = 720): Bitmap {
        val matris = MultiFormatWriter().encode(metin, BarcodeFormat.QR_CODE, boyut, boyut)
        val piksel = IntArray(boyut * boyut) { i -> if (matris.get(i % boyut, i / boyut)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        return Bitmap.createBitmap(piksel, boyut, boyut, Bitmap.Config.ARGB_8888)
    }

    private const val DOSYA = "qr_gecmis"

    fun gecmis(c: Context): List<String> {
        val a = JSONArray(c.getSharedPreferences(DOSYA, 0).getString("liste", "[]") ?: "[]")
        return (0 until a.length()).map { a.getString(it) }
    }

    fun gecmiseEkle(c: Context, metin: String) {
        val liste = (listOf(metin) + gecmis(c).filter { it != metin }).take(50)
        val a = JSONArray(); liste.forEach { a.put(it) }
        c.getSharedPreferences(DOSYA, 0).edit().putString("liste", a.toString()).apply()
    }

    fun gecmisiSil(c: Context) = c.getSharedPreferences(DOSYA, 0).edit().remove("liste").apply()
}
