package com.barslan.tarayici

import android.app.Activity
import android.app.SearchManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {
    lateinit var motor: Motor
    lateinit var kucuk: Kucuk
    private var dosyaCb: ValueCallback<Array<Uri>>? = null
    private var izinCb: (() -> Unit)? = null
    private val dosya = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        dosyaCb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data)); dosyaCb = null
    }
    private val izin = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { izinCb?.invoke(); izinCb = null }
    private val ses = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { motor.git(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bar = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT); enableEdgeToEdge(bar, bar)
        motor = Motor(this); kucuk = Kucuk(this, motor)
        if (savedInstanceState == null) al(intent)
        setContent {
            val g = when (motor.veri.ayar.tema) { 1 -> false; 2 -> true; else -> androidx.compose.foundation.isSystemInDarkTheme() }
            if (gece != g) gece = g
            MaterialTheme(if (g) darkColorScheme(primary = Color(0xFF7FB2FF), onPrimary = Color(0xFF0B2447), secondaryContainer = Color(0xFF1D3357), surface = Color(0xFF14171D), background = Color(0xFF14171D), surfaceContainerLow = Color(0xFF14171D), surfaceContainerHigh = Color(0xFF20242C))
                else lightColorScheme(primary = Color(0xFF1F6FEB), secondaryContainer = Color(0xFFDCE8FD), surface = Color(0xFFF7F9FC), background = Color(0xFFF7F9FC), surfaceContainerLow = Color(0xFFF7F9FC))) { Ekran(motor) }
        }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); al(intent) }
    /** Başka uygulamadan gelen bağlantı, arama ya da paylaşılan metin. */
    private fun al(i: Intent?) {
        if (i?.action != null && i.action != Intent.ACTION_MAIN) motor.acilacak = "-"   // açık pano kapansın
        when (i?.action) {
            "com.barslan.tarayici.YENI" -> { motor.yeni(); return }
            "com.barslan.tarayici.GIZLI" -> { motor.yeni(gizli = true); return }
            "com.barslan.tarayici.SES" -> { konus(); return }
            "com.barslan.tarayici.ARA", "com.barslan.tarayici.ZEKA" -> { if (!motor.sekme.ev || motor.sekme.gizli) motor.yeni(); motor.acilacak = if (i.action!!.endsWith("ARA")) "adres" else "zeka"; return }
            "com.barslan.tarayici.HABER" -> { motor.acilacak = "haber"; return }
        }
        val t = when (i?.action) {
            Intent.ACTION_VIEW -> i.dataString?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
            Intent.ACTION_WEB_SEARCH, Intent.ACTION_SEARCH -> i.getStringExtra(SearchManager.QUERY)
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { x -> Regex("https?://\\S+").find(x)?.value ?: x }
            else -> null
        }
        if (!t.isNullOrBlank()) { if (motor.sekme.ev && !motor.sekme.gizli) motor.git(t) else motor.yeni(t) }
    }
    override fun onPause() { super.onPause(); motor.cikis() }
    override fun onStop() { super.onStop(); motor.gizliAcik = false }
    val imAc = registerForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) motor.mesaj(runCatching { val l = ImDosya.oku(contentResolver.openInputStream(u)!!.use { it.readBytes() }.toString(Charsets.UTF_8)); val yeni = l.filter { y -> motor.veri.imler.none { it.url == y.url } }
            motor.degis { it.copy(imler = it.imler + yeni) }; if (l.isEmpty()) "Bu dosyada yer imi yok" else "${yeni.size} yer imi eklendi" }.getOrDefault("Dosya okunamadı"))
    }
    // Android 12 ve sonrası küçük pencereyi kendisi açar (Kucuk.ayar); öncekilerde ana ekrana dönerken biz açarız
    override fun onUserLeaveHint() { super.onUserLeaveHint(); if (android.os.Build.VERSION.SDK_INT < 31) kucuk.gir() }
    override fun onPictureInPictureModeChanged(acik: Boolean, yeni: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(acik, yeni)
        kucuk.degisti(acik, !acik && !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
    }
    override fun onDestroy() { kucuk.birak(); motor.yikil(); super.onDestroy() }

    fun dosyaSec(cb: ValueCallback<Array<Uri>>, p: WebChromeClient.FileChooserParams): Boolean {
        dosyaCb?.onReceiveValue(null); dosyaCb = cb
        return runCatching { dosya.launch(p.createIntent().apply { if (p.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true) }) }.onFailure { dosyaCb = null; cb.onReceiveValue(null) }.isSuccess
    }
    private fun var_(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    fun izinIste(l: List<String>, hepsi: Boolean = true, son: (Boolean) -> Unit) {
        val ok = { if (hepsi) l.all { var_(it) } else l.any { var_(it) } }
        if (ok()) son(true) else { izinCb = { son(ok()) }; izin.launch(l.toTypedArray()) }
    }
    fun konus() = runCatching { ses.launch(Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")) }
        .onFailure { motor.mesaj("Sesle arama bu telefonda yok") }.let { }
    /** Geniş videoda ekranı yan çevir. */
    fun yatay() { requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE }
    fun tamEkran(ac: Boolean) {
        val k = WindowCompat.getInsetsController(window, window.decorView)
        if (ac) { k.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; k.hide(WindowInsetsCompat.Type.systemBars()); requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR }
        else { k.show(WindowInsetsCompat.Type.systemBars()); requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
}
