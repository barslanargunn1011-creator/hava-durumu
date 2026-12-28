package com.barslan.kurgu
import android.net.Uri
import java.io.File
class Dene : android.app.Activity() {
    override fun onCreate(b: android.os.Bundle?) { super.onCreate(b); val d = getExternalFilesDir(null)!!
        if (intent.getBooleanExtra("kaydet", false)) { Kayit.basla(this, Depo.hepsi(this).first(), intent.getIntExtra("kisa", 1080)); finish(); return }
        fun k(a: String) = Depo.klipYap(this, Uri.fromFile(File(d, a)))!!.also { android.util.Log.i("DENE", "$it") }
        val l = listOf(k("yatay.mp4").copy(bas = 1000, son = 7000, hiz = 2f, gecis = Gecis.ERI), k("foto1.jpg").copy(hareket = true, gecis = Gecis.SIYAH), k("dik.mp4").copy(son = 3000, filtre = 9, gecis = Gecis.SOLA, ses = .5f), k("foto2.jpg").copy(donus = 90, ters = true, filtre = 2, olcek = .7f, kayX = .1f, kayY = -.1f, son = 2500), k("yan.mp4").copy(hiz = .5f, son = 1500))
        val p = Proje(77, l, listOf(Yazi(1, "Merhaba\nİstanbul ğüşöç", 500, 6500, y = .75f, font = 1, renk = 0xFFFFD60A.toInt(), zemin = 2), Yazi(2, "🔥", 2000, 13000, x = .8f, y = .2f, boyut = .2f, aci = 20f, cikartma = true, canlan = Canlan.BUYU)), Depo.hazirMuzik(this, 4), degisti = System.currentTimeMillis())
        Depo.yaz(this, p); android.util.Log.i("DENE", "HAZIR ${p.toplam}"); finish() }
}
