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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** ML Kit'in desteklediği tüm diller, Türkçe adlarıyla A'dan Z'ye. */
val DILLER: List<String> by lazy { TranslateLanguage.getAllLanguages().sortedBy { dilAdi(it) } }

fun dilAdi(kod: String): String =
    Locale.forLanguageTag(kod).getDisplayName(Locale("tr")).replaceFirstChar { it.titlecase(Locale("tr")) }.ifBlank { kod }

private suspend fun dilAlgila(metin: String): String = suspendCancellableCoroutine { cont ->
    LanguageIdentification.getClient().identifyLanguage(metin)
        .addOnSuccessListener { if (cont.isActive) cont.resume(if (it == "und") TranslateLanguage.ENGLISH else it) }
        .addOnFailureListener { if (cont.isActive) cont.resume(TranslateLanguage.ENGLISH) }
}

private suspend fun cevirEt(kaynak: String, hedef: String, metin: String): String = suspendCancellableCoroutine { cont ->
    val t = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(kaynak).setTargetLanguage(hedef).build())
    cont.invokeOnCancellation { t.close() }
    t.downloadModelIfNeeded(DownloadConditions.Builder().build())
        .addOnSuccessListener {
            t.translate(metin)
                .addOnSuccessListener { r -> if (cont.isActive) cont.resume(r); t.close() }
                .addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e); t.close() }
        }
        .addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e); t.close() }
}

@Composable
fun CeviriEkrani(gelen: String) {
    val c = LocalContext.current
    val pano = LocalClipboardManager.current
    var sekme by rememberSaveable { mutableStateOf(0) }
    var kaynak by rememberSaveable { mutableStateOf<String?>(null) }
    var hedef by rememberSaveable { mutableStateOf(TranslateLanguage.TURKISH) }
    var metin by rememberSaveable { mutableStateOf(gelen) }
    var sonuc by rememberSaveable { mutableStateOf("") }
    var durum by remember { mutableStateOf("") }
    var yuk by remember { mutableStateOf(false) }
    var secim by remember { mutableStateOf<Int?>(null) }
    var kamera by remember { mutableStateOf(false) }
    var gokturk by remember { mutableStateOf(false) }
    var yildizTick by remember { mutableStateOf(0) }

    val tts = remember { TextToSpeech(c) {} }
    DisposableEffect(Unit) { onDispose { tts.shutdown() } }

    val mikrofon = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { metin = it }
    }

    // Yazdıkça canlı çeviri: kısa bekleyip çevirir
    LaunchedEffect(metin, kaynak, hedef) {
        if (metin.isBlank()) { sonuc = ""; durum = ""; return@LaunchedEffect }
        delay(700)
        yuk = true; durum = "Çevriliyor…"
        try {
            val k = kaynak ?: dilAlgila(metin)
            sonuc = if (k == hedef) metin else cevirEt(k, hedef, metin)
            durum = ""
            Gecmis.ekle(c, k, hedef, metin, sonuc)
        } catch (e: Exception) {
            durum = "Çevrilemedi. Dil paketi için ilk seferde internet gerekir."
        }
        yuk = false
    }

    val yildizli = remember(sonuc, metin, hedef, yildizTick) { metin.isNotBlank() && Gecmis.yildizli(c, metin, hedef) }

    Column(Modifier.fillMaxSize()) {
        // Üst sekmeler
        TabRow(selectedTabIndex = sekme) {
            Tab(selected = sekme == 0, onClick = { sekme = 0 }, text = { Text("Çevir") })
            Tab(selected = sekme == 1, onClick = { sekme = 1 }, text = { Text("Geçmiş") })
        }

        if (sekme == 0) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
                // Dil çubuğu
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ secim = 0 }, Modifier.weight(1f)) {
                        Text(kaynak?.let { dilAdi(it) } ?: "Algıla", maxLines = 1, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton({
                        if (kaynak != null) {
                            val k = kaynak!!; kaynak = hedef; hedef = k
                            if (sonuc.isNotBlank()) { val m = metin; metin = sonuc; sonuc = m }
                        }
                    }) { Icon(Icons.Filled.SwapHoriz, "Dilleri değiştir") }
                    TextButton({ secim = 1 }, Modifier.weight(1f)) {
                        Text(dilAdi(hedef), maxLines = 1, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                HorizontalDivider()

                // Giriş
                OutlinedTextField(metin, { metin = it }, Modifier.fillMaxWidth().padding(top = 8.dp), minLines = 5,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 22.sp),
                    placeholder = { Text("Metin yaz", fontSize = 20.sp) },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent),
                    trailingIcon = {
                        if (metin.isNotEmpty()) IconButton({ metin = "" }) { Icon(Icons.Filled.Clear, "Temizle") }
                    })
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton({ kamera = true }) { Icon(Icons.Filled.CameraAlt, "Kameradan oku") }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalIconButton({
                        mikrofon.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, kaynak ?: Locale.getDefault().language))
                    }) { Icon(Icons.Filled.Mic, "Konuş") }
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = gokturk, onClick = { gokturk = !gokturk }, label = { Text("Göktürkçe") })
                }

                if (yuk) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                if (durum.isNotEmpty()) Text(durum, Modifier.padding(top = 6.dp), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                // Sonuç
                Spacer(Modifier.height(12.dp))
                Surface(Modifier.fillMaxWidth().weight(1f, fill = false), shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(18.dp)) {
                        if (sonuc.isBlank()) {
                            Text("Çeviri burada görünür", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text(sonuc, fontSize = 26.sp, lineHeight = 34.sp, color = MaterialTheme.colorScheme.primary)
                            if (gokturk) {
                                Spacer(Modifier.height(10.dp))
                                Text(Gokturk.cevir(sonuc), fontSize = 24.sp, lineHeight = 32.sp)
                            }
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider()
                            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton({ Gecmis.yildizla(c, metin, hedef); yildizTick++ }) {
                                    Icon(if (yildizli) Icons.Filled.Star else Icons.Filled.StarBorder, "Yıldızla")
                                }
                                IconButton({ pano.setText(AnnotatedString(sonuc)) }) { Icon(Icons.Filled.ContentCopy, "Kopyala") }
                                IconButton({ tts.language = Locale.forLanguageTag(hedef); tts.speak(sonuc, TextToSpeech.QUEUE_FLUSH, null, "ceviri") }) { Icon(Icons.Filled.VolumeUp, "Seslendir") }
                                IconButton({ c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, sonuc), "Paylaş")) }) { Icon(Icons.Filled.Share, "Paylaş") }
                            }
                        }
                    }
                }
                TextButton({ paketIndir(tts, c, kaynak, hedef) { durum = it } }, enabled = !yuk) {
                    Icon(Icons.Filled.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Dil paketlerini indir")
                }
            }
        } else {
            GecmisListesi(onSec = { k -> kaynak = k.kaynak; hedef = k.hedef; metin = k.metin; sonuc = k.sonuc; sekme = 0 })
        }
    }

    if (kamera) Dialog(onDismissRequest = { kamera = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        KameraCeviri(kaynak ?: TranslateLanguage.ENGLISH, { kamera = false }) { t -> metin = t; kamera = false }
    }

    secim?.let { konum ->
        DilSec(if (konum == 0) "Kaynak dil" else "Hedef dil", { secim = null }) { kod ->
            if (konum == 0) kaynak = kod else hedef = kod
            secim = null
        }
    }
}

@Composable
private fun GecmisListesi(onSec: (Kayit) -> Unit) {
    val c = LocalContext.current
    var liste by remember { mutableStateOf(Gecmis.oku(c)) }
    var yalnizYildizli by remember { mutableStateOf(false) }
    val gosterilen = if (yalnizYildizli) liste.filter { it.yildiz } else liste
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = !yalnizYildizli, onClick = { yalnizYildizli = false }, label = { Text("Tümü") })
            Spacer(Modifier.width(8.dp))
            FilterChip(selected = yalnizYildizli, onClick = { yalnizYildizli = true }, label = { Text("Yıldızlılar") })
        }
        Spacer(Modifier.height(12.dp))
        if (gosterilen.isEmpty()) Text(if (yalnizYildizli) "Yıldızlı çeviri yok." else "Henüz çeviri yok.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(gosterilen, key = { it.metin + it.hedef }) { k ->
                Surface(Modifier.fillMaxWidth().clickable { onSec(k) }, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(14.dp)) {
                        Text("${dilAdi(k.kaynak)} → ${dilAdi(k.hedef)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(k.metin, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(k.sonuc, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            IconButton({ Gecmis.yildizla(c, k.metin, k.hedef); liste = Gecmis.oku(c) }) {
                                Icon(if (k.yildiz) Icons.Filled.Star else Icons.Filled.StarBorder, "Yıldızla")
                            }
                            IconButton({ Gecmis.sil(c, k); liste = Gecmis.oku(c) }) { Icon(Icons.Filled.Delete, "Sil") }
                        }
                    }
                }
            }
        }
    }
}

private fun paketIndir(tts: TextToSpeech, c: android.content.Context, kaynak: String?, hedef: String, durum: (String) -> Unit) {
    val k = kaynak ?: TranslateLanguage.ENGLISH
    val t = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(k).setTargetLanguage(hedef).build())
    durum("Paketler indiriliyor…")
    t.downloadModelIfNeeded().addOnSuccessListener { durum("Paketler hazır, internetsiz çalışır"); t.close() }
        .addOnFailureListener { durum("İndirilemedi. İnternet bağlantını kontrol et."); t.close() }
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
