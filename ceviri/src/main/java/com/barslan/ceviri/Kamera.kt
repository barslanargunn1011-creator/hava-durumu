package com.barslan.ceviri

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** Kaynak dile uygun yazı tanıyıcı: Latin, Çince, Japonca, Korece ya da Devanagari (Hintçe, Marathi). */
fun tanıyici(dil: String): TextRecognizer = when (dil) {
    TranslateLanguage.CHINESE -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    TranslateLanguage.JAPANESE -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
    TranslateLanguage.KOREAN -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
    TranslateLanguage.HINDI, TranslateLanguage.MARATHI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    else -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
}

/** Kameradan yazı çeker, satırları listeler; seçilenler çeviri için [sec] ile geri gönderilir. */
@Composable
fun KameraCeviri(dil: String, kapat: () -> Unit, sec: (String) -> Unit) {
    val c = LocalContext.current
    val yasam = LocalLifecycleOwner.current
    var izinVar by remember { mutableStateOf(ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { izinVar = it }
    val yakalayici = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    val tanir = remember(dil) { tanıyici(dil) }
    DisposableEffect(tanir) { onDispose { tanir.close() } }
    var satirlar by remember { mutableStateOf<List<String>>(emptyList()) }
    var tarandi by remember { mutableStateOf(false) }
    var secili by remember { mutableStateOf(setOf<Int>()) }
    var mesgul by remember { mutableStateOf(false) }
    var hata by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { if (!izinVar) izin.launch(Manifest.permission.CAMERA) }

    fun cek() {
        if (mesgul) return
        mesgul = true; hata = ""
        yakalayici.takePicture(ContextCompat.getMainExecutor(c), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(foto: ImageProxy) {
                val med = foto.image
                if (med == null) { foto.close(); mesgul = false; hata = "Fotoğraf alınamadı"; return }
                tanir.process(InputImage.fromMediaImage(med, foto.imageInfo.rotationDegrees))
                    .addOnSuccessListener { metin ->
                        satirlar = metin.textBlocks.flatMap { b -> b.lines.map { it.text } }.filter { it.isNotBlank() }
                        secili = emptySet(); tarandi = true
                    }
                    .addOnFailureListener { hata = "Yazı okunamadı" }
                    .addOnCompleteListener { foto.close(); mesgul = false }
            }
            override fun onError(e: ImageCaptureException) { mesgul = false; hata = "Fotoğraf çekilemedi" }
        })
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (!tarandi) {
            if (izinVar) AndroidView(factory = { ctx ->
                val onizleme = PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
                val saglayici = ProcessCameraProvider.getInstance(ctx)
                saglayici.addListener({
                    val cihaz = saglayici.get()
                    val goruntu = Preview.Builder().build().also { it.setSurfaceProvider(onizleme.surfaceProvider) }
                    cihaz.unbindAll()
                    cihaz.bindToLifecycle(yasam, CameraSelector.DEFAULT_BACK_CAMERA, goruntu, yakalayici)
                }, ContextCompat.getMainExecutor(ctx))
                onizleme
            }, Modifier.fillMaxSize())
            else Text("Kamera izni gerekli", Modifier.align(Alignment.Center), color = Color.White)
        } else if (satirlar.isEmpty()) {
            Text("Yazı bulunamadı. Yeniden çekmeyi dene.", Modifier.align(Alignment.Center), color = Color.White)
        } else {
            LazyColumn(Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp, bottom = 88.dp, start = 12.dp, end = 12.dp)) {
                itemsIndexed(satirlar) { i, s ->
                    Row(Modifier.fillMaxWidth().clickable { secili = if (i in secili) secili - i else secili + i }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = i in secili, onCheckedChange = null)
                        Text(s, fontSize = 17.sp, color = Color.White)
                    }
                }
            }
        }

        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(kapat) { Text("Kapat", color = Color.White) }
            Spacer(Modifier.weight(1f))
            if (tarandi) TextButton({ tarandi = false; satirlar = emptyList(); secili = emptySet() }) { Text("Yeniden çek", color = Color.White) }
        }
        if (hata.isNotEmpty()) Text(hata, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 56.dp), color = Color.White)

        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp), contentAlignment = Alignment.Center) {
            if (!tarandi) Button({ cek() }, enabled = izinVar && !mesgul) { Text("Çek ve oku") }
            else Button({ sec(secili.sorted().joinToString("\n") { satirlar[it] }) }, enabled = secili.isNotEmpty()) {
                Text(if (secili.isEmpty()) "Satır seç" else "Seçilenleri çevir (${secili.size})")
            }
        }
    }
}
