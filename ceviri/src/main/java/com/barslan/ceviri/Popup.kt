package com.barslan.ceviri

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import java.util.Locale

/** Başka bir uygulamada seçilen metni açılır pencerede çevirir (metin seçme menüsündeki "Çevir"). */
class CevirPopup : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setFinishOnTouchOutside(true)
        val secilen = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
        val hedef = getSharedPreferences("ceviri", 0).getString("hedef", TranslateLanguage.TURKISH) ?: TranslateLanguage.TURKISH
        setContent {
            MaterialTheme(lightColorScheme(primary = Color(0xFF5E5CE6), surface = Color.White, background = Color.White)) {
                CevirKarti(secilen, hedef, { finish() }) { yeniHedef -> getSharedPreferences("ceviri", 0).edit().putString("hedef", yeniHedef).apply() }
            }
        }
    }
}

@Composable
private fun CevirKarti(metin: String, baslangicHedef: String, kapat: () -> Unit, hedefKaydet: (String) -> Unit) {
    val c = LocalContext.current
    val pano = LocalClipboardManager.current
    var hedef by remember { mutableStateOf(baslangicHedef) }
    var kaynak by remember { mutableStateOf<String?>(null) }
    var sonuc by remember { mutableStateOf("") }
    var durum by remember { mutableStateOf("Dil algılanıyor…") }
    var secim by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(metin, hedef) {
        if (metin.isBlank()) { durum = "Metin yok"; return@LaunchedEffect }
        durum = "Dil algılanıyor…"
        LanguageIdentification.getClient().identifyLanguage(metin)
            .addOnSuccessListener { kod ->
                val k = if (kod == "und") TranslateLanguage.ENGLISH else kod
                kaynak = k
                if (k == hedef) { sonuc = metin; durum = ""; return@addOnSuccessListener }
                val t = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(k).setTargetLanguage(hedef).build())
                durum = "Çevriliyor…"
                t.downloadModelIfNeeded(DownloadConditions.Builder().build())
                    .addOnSuccessListener {
                        t.translate(metin)
                            .addOnSuccessListener { sonuc = it; durum = ""; t.close() }
                            .addOnFailureListener { durum = "Çevrilemedi"; t.close() }
                    }
                    .addOnFailureListener { durum = "Dil paketi indirilemedi. İlk seferde internet gerekir."; t.close() }
            }
            .addOnFailureListener { durum = "Dil algılanamadı" }
    }

    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = Color.White, shadowElevation = 8.dp) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(kaynak?.let { dilAdi(it) } ?: "Dil", fontSize = 13.sp, color = Color.Gray)
                    Text("  →  ", fontSize = 13.sp, color = Color.Gray)
                    TextButton({ secim = 1 }) { Text(dilAdi(hedef), fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                }
                Text(metin, fontSize = 14.sp, color = Color.Gray, maxLines = 3)
                Spacer(Modifier.height(10.dp))
                Text(if (sonuc.isBlank()) durum else sonuc, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (sonuc.isNotBlank()) {
                        IconButton({ pano.setText(AnnotatedString(sonuc)) }) { Text("⧉", fontSize = 20.sp) }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(kapat) { Text("Kapat") }
                    Button({ c.startActivity(Intent(c, MainActivity::class.java).putExtra(Intent.EXTRA_TEXT, metin).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); kapat() }) { Text("Uygulamada aç") }
                }
            }
        }
    }

    secim?.let {
        DilSec("Hedef dil", { secim = null }) { kod ->
            hedef = kod; hedefKaydet(kod); secim = null
        }
    }
}
