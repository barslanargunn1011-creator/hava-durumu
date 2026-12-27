package com.barslan.qr

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@Composable
fun QrEkrani() {
    val c = LocalContext.current
    var sekme by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (sekme) {
                0 -> TaraSekmesi()
                1 -> OlusturSekmesi()
                else -> GecmisSekmesi()
            }
        }
        NavigationBar(modifier = Modifier.navigationBarsPadding()) {
            listOf("Tara", "Oluştur", "Geçmiş").forEachIndexed { i, ad ->
                NavigationBarItem(selected = sekme == i, onClick = { sekme = i }, icon = {}, label = { Text(ad) })
            }
        }
    }
}

@Composable
private fun TaraSekmesi() {
    val c = LocalContext.current
    val yasam = LocalLifecycleOwner.current
    var izinVar by remember { mutableStateOf(ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { izinVar = it }
    val sonuc = sonucDurum.value
    val galeri = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let {
            val tarayici = BarcodeScanning.getClient()
            runCatching { tarayici.process(InputImage.fromFilePath(c, it)) }.getOrNull()?.addOnSuccessListener { liste ->
                liste.firstOrNull()?.rawValue?.let { ham -> Qr.gecmiseEkle(c, ham); sonucGuncelle(Qr.coz(ham)) }
            }
        }
    }

    LaunchedEffect(Unit) { if (!izinVar) izin.launch(Manifest.permission.CAMERA) }

    Box(Modifier.fillMaxSize()) {
        if (izinVar) {
            AndroidView(factory = { ctx ->
                val onizleme = PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
                val saglayici = ProcessCameraProvider.getInstance(ctx)
                saglayici.addListener({
                    val cihaz = saglayici.get()
                    val goruntu = Preview.Builder().build().also { it.setSurfaceProvider(onizleme.surfaceProvider) }
                    val analiz = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                    val tarayici = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS).build())
                    val is_ = Executors.newSingleThreadExecutor()
                    analiz.setAnalyzer(is_) { proxy ->
                        val med = proxy.image
                        if (med == null || sonucAcik) { proxy.close(); return@setAnalyzer }
                        tarayici.process(InputImage.fromMediaImage(med, proxy.imageInfo.rotationDegrees))
                            .addOnSuccessListener { liste ->
                                liste.firstOrNull()?.rawValue?.let { ham ->
                                    if (!sonucAcik) { sonucAcik = true; Qr.gecmiseEkle(ctx, ham); sonucGuncelle(Qr.coz(ham)) }
                                }
                            }
                            .addOnCompleteListener { proxy.close() }
                    }
                    cihaz.unbindAll()
                    cihaz.bindToLifecycle(yasam, CameraSelector.DEFAULT_BACK_CAMERA, goruntu, analiz)
                }, ContextCompat.getMainExecutor(ctx))
                onizleme
            }, modifier = Modifier.fillMaxSize())
        } else {
            Text("Tarama için kamera izni gerekli", Modifier.align(Alignment.Center))
        }

        Row(Modifier.align(Alignment.BottomCenter).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ galeri.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Galeriden seç") }
        }

        sonuc?.let { s -> Box(Modifier.align(Alignment.BottomCenter)) { SonucKarti(s) { sonucDurum.value = null; sonucAcik = false } } }
    }
}

/** Sonuç kartı açıkken tarama duraklar. */
private var sonucAcik = false
private val sonucDurum = mutableStateOf<Sonuc?>(null)
private fun sonucGuncelle(s: Sonuc) { sonucDurum.value = s }

@Composable
private fun SonucKarti(s: Sonuc, kapat: () -> Unit) {
    val c = LocalContext.current
    val pano = LocalClipboardManager.current
    Card(Modifier.fillMaxWidth().padding(12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(s.tur, fontSize = 13.sp, color = Color.Gray)
            Text(s.baslik, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2)
            s.ayrinti.forEach { (ad, deger) -> if (deger.isNotBlank()) Text("$ad: $deger", fontSize = 14.sp, maxLines = 3) }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (s.tur == "Bağlantı") Button({ c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.ham))) }) { Text("Aç") }
                if (s.tur == "E-posta") Button({ c.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse(s.ham))) }) { Text("E-posta") }
                if (s.tur == "Telefon") Button({ c.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse(s.ham))) }) { Text("Ara") }
                OutlinedButton({ pano.setText(AnnotatedString(s.ham)) }) { Text("Kopyala") }
                TextButton(kapat) { Text("Kapat") }
            }
        }
    }
}

@Composable
private fun OlusturSekmesi() {
    var metin by remember { mutableStateOf("") }
    var resim by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    val c = LocalContext.current
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedTextField(metin, { metin = it }, Modifier.fillMaxWidth(), minLines = 2, label = { Text("Bağlantı veya metin") })
        Spacer(Modifier.height(10.dp))
        Button({ if (metin.isNotBlank()) resim = Qr.uret(metin).asImageBitmap() }, enabled = metin.isNotBlank()) { Text("QR oluştur") }
        resim?.let { b ->
            Spacer(Modifier.height(16.dp))
            Image(b, null, Modifier.size(260.dp).background(Color.White).padding(8.dp))
            Spacer(Modifier.height(10.dp))
            OutlinedButton({
                val kayit = android.content.ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "qr-${System.currentTimeMillis()}.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/QR")
                }
                c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, kayit)?.let { u ->
                    c.contentResolver.openOutputStream(u)?.use { o -> Qr.uret(metin).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o) }
                }
            }) { Text("Galeriye kaydet") }
        }
    }
}

@Composable
private fun GecmisSekmesi() {
    val c = LocalContext.current
    val pano = LocalClipboardManager.current
    var liste by remember { mutableStateOf(Qr.gecmis(c)) }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Son okunanlar", fontWeight = FontWeight.Bold)
            TextButton({ Qr.gecmisiSil(c); liste = emptyList() }) { Text("Temizle") }
        }
        if (liste.isEmpty()) Text("Henüz okunan kod yok.", color = Color.Gray)
        LazyColumn {
            items(liste) { ham ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { pano.setText(AnnotatedString(ham)) }) {
                    Column(Modifier.padding(12.dp)) {
                        Text(Qr.coz(ham).tur, fontSize = 12.sp, color = Color.Gray)
                        Text(ham, maxLines = 2, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}
