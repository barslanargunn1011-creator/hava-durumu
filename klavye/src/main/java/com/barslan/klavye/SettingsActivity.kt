package com.barslan.klavye

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val askMic = intent?.getBooleanExtra("mikrofon", false) == true
        val askPhoto = intent?.getBooleanExtra("foto", false) == true
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Color(0xFF5B8CFF)) else lightColorScheme(primary = Color(0xFF2F6BFF))) {
                Setup(dark, askMic, askPhoto)
            }
        }
    }
}

@Composable
private fun Setup(dark: Boolean, askMic: Boolean, askPhoto: Boolean) {
    val context = LocalContext.current
    val imm = remember { context.getSystemService(InputMethodManager::class.java) }
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    // Pencere odağı değişince (klavye seçici kapanınca) durumu yenile
    val enabled = remember(tick) { imm.enabledInputMethodList.any { it.packageName == context.packageName } }
    val chosen = remember(tick) {
        android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)?.startsWith(context.packageName) == true
    }
    var mic by remember(tick) { mutableStateOf(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { mic = it }
    var s by remember { mutableStateOf(Prefs.load(context)) }
    fun update(n: Settings) { s = n; Prefs.save(context, n) }
    var photoStamp by remember { mutableLongStateOf(themePhoto(context).lastModified()) }
    val photo = remember(photoStamp) { loadThemePhoto(context, 8) }
    val scope = rememberCoroutineScope()
    // Kendi fotoğrafını tema yap: küçültüp uygulamanın içine kaydeder
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                    var sample = 1
                    while (bounds.outWidth / (sample * 2) >= 1440) sample *= 2
                    val bmp = context.contentResolver.openInputStream(uri)?.use {
                        android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
                    } ?: return@runCatching false
                    themePhoto(context).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
                    true
                }.getOrDefault(false)
            }
            if (ok) { photoStamp = themePhoto(context).lastModified(); update(s.copy(theme = THEME_PHOTO)) }
        }
    }
    LaunchedEffect(Unit) {
        if (askMic && !mic) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        if (askPhoto) pickPhoto.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    val ink = if (dark) Color.White else Color(0xFF14161B)
    val muted = if (dark) Color(0xFFA9ADB8) else Color(0xFF6A7080)
    val card = if (dark) Color(0x22FFFFFF) else Color(0xCCFFFFFF)
    val accent = if (dark) Color(0xFF5B8CFF) else Color(0xFF2F6BFF)

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(if (dark) listOf(Color(0xFF101426), Color(0xFF07070A)) else listOf(Color(0xFFDDE5FF), Color(0xFFF4F6FB))))) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Klavye", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = ink)
            Text("Kaydırarak yazma, öneriler, çeviri, sesle yazma, metin düzenleme ve hesap makinesi; Gboard tarzı, Material You renkli düzen.", color = muted, fontSize = 14.sp)

            Card(card, dark) {
                Text("Kurulum", color = ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Step(accent, ink, 1, "Ayarlardan \"Klavye\"yi etkinleştir", enabled, "Aç") {
                    context.startActivity(Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS))
                }
                Step(accent, ink, 2, "Varsayılan klavye olarak seç", chosen, "Seç") { imm.showInputMethodPicker(); tick++ }
                Step(accent, ink, 3, "Sesle yazma için mikrofon izni", mic, "İzin ver") { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                if (enabled && !chosen) Text("Seçici kapanınca bu ekran kendini yeniler.", color = muted, fontSize = 12.sp)
            }

            Card(card, dark) {
                Text("Yazma", color = ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Toggle("Kaydırarak yazma", "Parmağını harflerin üzerinde gezdir", s.glide, ink, muted) { update(s.copy(glide = it)) }
                Toggle("Otomatik düzeltme", "Türkçe karakter ve yazım hatalarını boşlukta düzeltir; ⌫ geri alır", s.autocorrect, ink, muted) { update(s.copy(autocorrect = it)) }
                Toggle("Otomatik büyük harf", "Cümle başında büyük harf", s.autocap, ink, muted) { update(s.copy(autocap = it)) }
                Toggle("Çift boşlukta nokta", "İki kez boşluk: \". \"", s.doubleSpace, ink, muted) { update(s.copy(doubleSpace = it)) }
                Toggle("Rakam satırı", "Harflerin üstünde 1–0 satırı", s.numberRow, ink, muted) { update(s.copy(numberRow = it)) }
                Toggle("Tuş önizlemesi", "Basılan harfi büyüterek göster", s.popup, ink, muted) { update(s.copy(popup = it)) }
                Toggle("Titreşim", "Tuşa basınca hafif titreşim", s.vibrate, ink, muted) { update(s.copy(vibrate = it)) }
            }

            Card(card, dark) {
                Text("Tema", color = ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                THEME_GROUPS.forEach { (group, list) ->
                    Text(group, Modifier.padding(top = 10.dp, bottom = 2.dp), color = muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    list.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { (id, name) ->
                                ThemeSwatch(palette(context, id, dark, s.keyBorders), name, s.theme == id, ink, accent, photo, Modifier.weight(1f)) {
                                    if (id == THEME_PHOTO) pickPhoto.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    else update(s.copy(theme = id))
                                }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                if (s.theme == THEME_PHOTO) TextButton(onClick = { pickPhoto.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Text("Başka fotoğraf seç")
                }
                Toggle("Tuş kenarlıkları", "Kapalıyken harfler doğrudan zeminde görünür", s.keyBorders, ink, muted) { update(s.copy(keyBorders = it)) }
                Toggle("Tek elle mod", "Klavyeyi bir yana daralt (üst şeritten de açılır)", s.oneHand != 0, ink, muted) { update(s.copy(oneHand = if (it) 2 else 0)) }
                Text("Klavye yüksekliği: %${(s.height * 100).toInt()}", color = ink, modifier = Modifier.padding(top = 8.dp))
                Slider(s.height, { update(s.copy(height = (Math.round(it * 20) / 20f))) }, valueRange = 0.8f..1.25f)
            }

            Card(card, dark) {
                Text("Dene", color = ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                var text by remember { mutableStateOf("") }
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().padding(top = 8.dp), placeholder = { Text("Buraya yazarak klavyeyi dene") }, minLines = 3)
            }

            Card(card, dark) {
                Text("İpuçları", color = ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                listOf(
                    "Boşluk tuşunda sağa-sola kaydır: imleç hareket eder.",
                    "⌫ tuşunda sola kaydır: birden çok kelimeyi siler.",
                    "Harfe uzun bas: rakam ve aksanlı harfler (ü, ş, â…).",
                    "Boşluğa uzun bas: başka klavyeye geç.",
                    "Üst şeritte ⊞ ile tüm araçlar: AI Sohbet, Çeviri, Sesle yaz, Metin düzenleme, Hesap, Pano, Emoji, Tema.",
                    "Hesap düzeninde \"12×3+4\" yaz, = ile sonucu yaz.",
                    "Çeviri ilk kullanımda dil paketini bir kez indirir, sonra internetsiz çalışır."
                ).forEach { Text("• $it", color = muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp)) }
                Text("Kelime listesi: Hermit Dave, FrequencyWords (OpenSubtitles), CC BY-SA 4.0.", color = muted, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Toggle(title: String, sub: String, value: Boolean, ink: Color, muted: Color, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = ink, fontSize = 16.sp)
            Text(sub, color = muted, fontSize = 12.sp)
        }
        Switch(value, onChange)
    }
}

@Composable
private fun Card(card: Color, dark: Boolean, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(card)
        .border(1.dp, Color.White.copy(alpha = if (dark) 0.15f else 0.9f), RoundedCornerShape(24.dp)).padding(16.dp), content = content
)

@Composable
private fun Step(accent: Color, ink: Color, n: Int, title: String, done: Boolean, button: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(if (done) Color(0xFF34C759) else accent), contentAlignment = Alignment.Center) {
            Text(if (done) "✓" else "$n", color = Color.White, fontWeight = FontWeight.Bold)
        }
        Text(title, Modifier.weight(1f).padding(start = 12.dp), color = ink, fontSize = 16.sp)
        if (!done) Button(onClick = onClick, shape = RoundedCornerShape(18.dp)) { Text(button) }
    }
}
