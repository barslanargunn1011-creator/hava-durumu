package com.barslan.ceviri

import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale

/** ML Kit'in desteklediği tüm diller, Türkçe adlarıyla A'dan Z'ye. */
val DILLER: List<String> by lazy { TranslateLanguage.getAllLanguages().sortedBy { dilAdi(it) } }

fun dilAdi(kod: String): String =
    Locale.forLanguageTag(kod).getDisplayName(Locale("tr")).replaceFirstChar { it.titlecase(Locale("tr")) }.ifBlank { kod }

@Composable
fun CeviriEkrani(gelen: String) {
    val c = LocalContext.current
    val pano = LocalClipboardManager.current
    var kaynak by rememberSaveable { mutableStateOf(TranslateLanguage.ENGLISH) }
    var hedef by rememberSaveable { mutableStateOf(TranslateLanguage.TURKISH) }
    var metin by rememberSaveable { mutableStateOf(gelen) }
    var sonuc by rememberSaveable { mutableStateOf("") }
    var durum by remember { mutableStateOf("") }
    var yuk by remember { mutableStateOf(false) }
    var secim by remember { mutableStateOf<Int?>(null) }
    var kamera by remember { mutableStateOf(false) }
    var gokturk by remember { mutableStateOf(false) }

    val tts = remember { TextToSpeech(c) {} }
    DisposableEffect(Unit) { onDispose { tts.shutdown() } }

    val mikrofon = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { metin = it }
    }

    fun cevir() {
        if (metin.isBlank()) { durum = "Önce bir metin yaz"; return }
        val t = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(kaynak).setTargetLanguage(hedef).build())
        yuk = true; durum = "Dil paketi kontrol ediliyor…"
        t.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener {
                durum = ""
                t.translate(metin)
                    .addOnSuccessListener { sonuc = it; yuk = false; t.close() }
                    .addOnFailureListener { durum = "Çevrilemedi"; yuk = false; t.close() }
            }
            .addOnFailureListener { durum = "Dil paketi indirilemedi. İlk seferde internet gerekir."; yuk = false; t.close() }
    }

    fun paketIndir() {
        val t = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(kaynak).setTargetLanguage(hedef).build())
        yuk = true; durum = "Paketler indiriliyor…"
        t.downloadModelIfNeeded().addOnSuccessListener { durum = "Paketler hazır, internetsiz çalışır"; yuk = false; t.close() }
            .addOnFailureListener { durum = "İndirilemedi. İnternet bağlantını kontrol et."; yuk = false; t.close() }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Çeviri", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("Yaz, konuş ya da kameraya göster", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))

        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton({ secim = 0 }, Modifier.weight(1f)) { Text(dilAdi(kaynak), maxLines = 1) }
                IconButton({
                    val k = kaynak; kaynak = hedef; hedef = k
                    if (sonuc.isNotBlank()) { val m = metin; metin = sonuc; sonuc = m }
                }) { Icon(Icons.Filled.SwapHoriz, "Dilleri değiştir") }
                FilledTonalButton({ secim = 1 }, Modifier.weight(1f)) { Text(dilAdi(hedef), maxLines = 1) }
            }
        }

        Spacer(Modifier.height(10.dp))
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(12.dp)) {
                OutlinedTextField(metin, { metin = it }, Modifier.fillMaxWidth(), minLines = 4,
                    shape = RoundedCornerShape(18.dp), placeholder = { Text("Çevrilecek metin") },
                    trailingIcon = {
                        if (metin.isNotEmpty()) IconButton({ metin = "" }) { Icon(Icons.Filled.Clear, "Temizle") }
                    })
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton({ kamera = true }) { Icon(Icons.Filled.CameraAlt, "Kameradan oku") }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalIconButton({
                        mikrofon.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, kaynak))
                    }) { Icon(Icons.Filled.Mic, "Konuş") }
                    Spacer(Modifier.weight(1f))
                    Button({ cevir() }, enabled = !yuk) {
                        Icon(Icons.Filled.Translate, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Çevir")
                    }
                }
            }
        }

        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = gokturk, onClick = { gokturk = !gokturk }, label = { Text("Göktürkçe") })
        }
        if (gokturk && metin.isNotBlank()) {
            Surface(Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(14.dp)) {
                    Text("Göktürkçe yazı", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Gokturk.cevir(metin), fontSize = 26.sp, lineHeight = 36.sp)
                }
            }
        }
        TextButton({ paketIndir() }, enabled = !yuk) {
            Icon(Icons.Filled.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Dil paketlerini indir")
        }
        if (yuk) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
        if (durum.isNotEmpty()) Text(durum, Modifier.padding(top = 6.dp), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Spacer(Modifier.height(12.dp))
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
            color = if (sonuc.isBlank()) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.primaryContainer) {
            Column(Modifier.padding(16.dp)) {
                Text(if (sonuc.isBlank()) "Çeviri burada görünür" else sonuc, fontSize = 20.sp,
                    color = if (sonuc.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer)
                if (sonuc.isNotBlank()) {
                    Row(Modifier.padding(top = 8.dp)) {
                        IconButton({ pano.setText(AnnotatedString(sonuc)) }) { Icon(Icons.Filled.ContentCopy, "Kopyala") }
                        IconButton({ tts.language = Locale.forLanguageTag(hedef); tts.speak(sonuc, TextToSpeech.QUEUE_FLUSH, null, "ceviri") }) { Icon(Icons.Filled.VolumeUp, "Seslendir") }
                        IconButton({ c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, sonuc), "Paylaş")) }) { Icon(Icons.Filled.Share, "Paylaş") }
                    }
                }
            }
        }
    }

    if (kamera) Dialog(onDismissRequest = { kamera = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        KameraCeviri(kaynak, { kamera = false }) { t -> metin = t; kamera = false; cevir() }
    }

    secim?.let { konum ->
        DilSec(if (konum == 0) "Kaynak dil" else "Hedef dil", { secim = null }) { kod ->
            if (konum == 0) kaynak = kod else hedef = kod
            secim = null
        }
    }
}

@Composable
internal fun DilSec(baslik: String, kapat: () -> Unit, sec: (String) -> Unit) {
    var ara by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = kapat, title = { Text(baslik) },
        text = {
            Column {
                OutlinedTextField(ara, { ara = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Dil ara") })
                LazyColumn(Modifier.height(380.dp)) {
                    items(DILLER.filter { dilAdi(it).contains(ara, ignoreCase = true) }) { kod ->
                        Text(dilAdi(kod), Modifier.fillMaxWidth().clickable { sec(kod) }.padding(12.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(kapat) { Text("Kapat") } })
}
