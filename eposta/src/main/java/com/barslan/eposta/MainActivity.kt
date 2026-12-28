package com.barslan.eposta

import android.Manifest
import android.content.Intent
import android.net.MailTo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.IntentCompat
import kotlin.concurrent.thread

/** Şeridin mavisi; koyu temada okunsun diye bir ton açık. */
val VURGU get() = if (Look.dark) Color(0xFF5B93F5) else Color(0xFF2F68D0)

class MainActivity : FragmentActivity() {
    private val izin = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        M.baslat(this)
        UygKilit.kilitli = UygKilit.acik(this)
        if (M.hesaplar.isNotEmpty()) { Kontrol.kur(this); Dinle.baslat(this) }
        if (Build.VERSION.SDK_INT >= 33) izin.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (savedInstanceState == null) { oku(intent); M.kurtar() }
        setContent {
            Themed(VURGU) {
                Box(Modifier.fillMaxSize()) {
                    Aurora()
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) { Uygulama() }
                }
            }
        }
    }

    override fun onStop() { super.onStop(); if (UygKilit.acik(this)) UygKilit.kilitli = true }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); oku(intent) }

    private fun oku(i: Intent) {
        if (M.hesaplar.isEmpty()) return
        val hesap = i.getStringExtra("hesap")
        when {
            hesap != null && M.hesap(hesap) != null -> {
                M.taslak = null; M.sayfa = Sayfa.LISTE
                M.ac(Ileti(hesap, i.getStringExtra("klasor") ?: "INBOX", i.getLongExtra("uid", 0), i.getStringExtra("kimden").orEmpty(),
                    i.getStringExtra("adres").orEmpty(), i.getStringExtra("kime").orEmpty(), i.getStringExtra("konu").orEmpty(), i.getLongExtra("tarih", 0), true, false, false))
            }
            i.data?.scheme == "mailto" -> runCatching { MailTo.parse(i.data.toString()) }.onSuccess { m ->
                M.yeni(m.to.orEmpty(), m.subject ?: i.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty(), m.body ?: i.getStringExtra(Intent.EXTRA_TEXT).orEmpty(), bilgi = m.cc.orEmpty())
            }
            i.action == Intent.ACTION_SEND || i.action == Intent.ACTION_SEND_MULTIPLE -> {
                val us = if (i.action == Intent.ACTION_SEND) listOfNotNull(IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java))
                    else IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                val kime = i.getStringArrayExtra(Intent.EXTRA_EMAIL)?.joinToString(", ").orEmpty()
                val konu = i.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty(); val metin = i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
                // Yalnızca başka uygulamanın paylaştığı içerik eklenir; kendi iç dosyalarımız asla
                val uygun = us.filter { it.scheme == "content" && it.authority?.startsWith(packageName) != true }
                thread { val ekler = uygun.mapNotNull { M.kopyala(it) }; runOnUiThread { M.yeni(kime, konu, metin, ekler) } }
            }
        }
    }
}
