package com.barslan.tarayici

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Icon
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.Environment
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONArray

/** Linklerin sonundaki takip kodları. Bilinenler dışında hiçbir parametreye dokunulmaz. */
object Temiz {
    private val AD = setOf("fbclid", "gclid", "gbraid", "wbraid", "dclid", "msclkid", "yclid", "igshid", "igsh", "mc_eid", "mc_cid", "_hsenc", "_hsmi", "oly_enc_id", "oly_anon_id", "vero_id", "wickedid", "twclid", "ttclid", "li_fat_id", "mkt_tok", "srsltid", "adjust_tracker", "__twitter_impression")
    fun link(u: String): String {
        val q = u.indexOf('?'); if (q < 0 || !u.startsWith("http")) return u
        val d = u.indexOf('#', q).let { if (it < 0) u.length else it }
        val hepsi = u.substring(q + 1, d).split('&'); val kalan = hepsi.filterNot { p -> p.substringBefore('=').lowercase().let { it in AD || it.startsWith("utm_") } }
        return if (kalan.size == hepsi.size) u else u.substring(0, q) + (if (kalan.isEmpty()) "" else "?" + kalan.joinToString("&")) + u.substring(d)
    }
}

/** Yazarken arama motorundan gelen öneriler. Ağ işi: arka planda çağrılır. */
object Oneriler {
    fun al(q: String, motor: Int): List<String> = runCatching {
        val k = URLEncoder.encode(q, "UTF-8"); val google = motor == 0
        val c = URL(if (google) "https://suggestqueries.google.com/complete/search?client=firefox&ie=utf-8&oe=utf-8&hl=tr&q=$k" else "https://duckduckgo.com/ac/?type=list&q=$k").openConnection() as HttpURLConnection
        c.connectTimeout = 3000; c.readTimeout = 3000
        try { coz(c.inputStream.bufferedReader().readText()) } finally { c.disconnect() }
    }.getOrDefault(emptyList())
    fun coz(s: String): List<String> = JSONArray(s).getJSONArray(1).let { a -> (0 until minOf(a.length(), 6)).map { a.getString(it) } }
}

/** Chrome, Brave ve Firefox'un kullandığı yer imi dosyası. */
object ImDosya {
    private fun kac(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun ac(t: String) = t.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
    fun yaz(l: List<Yer>) = "<!DOCTYPE NETSCAPE-Bookmark-file-1>\n<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n<TITLE>Bookmarks</TITLE>\n<DL><p>\n" + l.joinToString("") { "<DT><A HREF=\"${kac(it.url)}\">${kac(it.ad)}</A>\n" } + "</DL><p>\n"
    fun oku(s: String): List<Yer> = Regex("<A[^>]*?HREF=\"(https?://[^\"]+)\"[^>]*>(.*?)</A>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(s).map { Yer(ac(it.groupValues[2].replace(Regex("<[^>]+>"), "")).trim().ifEmpty { ac(it.groupValues[1]) }, ac(it.groupValues[1])) }.distinctBy { it.url }.toList()
}

/** Telefonun Download klasörüne yazar; dosya izni gerekmez. */
fun indirilenlereYaz(c: Context, ad: String, mime: String, b: ByteArray): Boolean = runCatching {
    val r = c.contentResolver; val v = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, ad); put(MediaStore.Downloads.MIME_TYPE, mime); put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS); put(MediaStore.Downloads.IS_PENDING, 1) }
    val u = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
    try { r.openOutputStream(u)!!.use { it.write(b) }; r.update(u, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null) } catch (e: Exception) { r.delete(u, null, null); throw e }
}.isSuccess

/** Siteyi telefonun ana ekranına simge olarak koyar. */
fun anaEkrana(c: Context, ad: String, url: String): Boolean {
    val m = c.getSystemService(ShortcutManager::class.java) ?: return false; if (!m.isRequestPinShortcutSupported) return false
    val b = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888); val k = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val renk = intArrayOf(0xFF1F6FEB.toInt(), 0xFFD9423B.toInt(), 0xFF1E8E5A.toInt(), 0xFFB36B00.toInt(), 0xFF7A45C9.toInt(), 0xFF0E7F92.toInt())
    k.drawColor(renk[Math.floorMod((Uri.parse(url).host ?: url).hashCode(), renk.size)]); p.color = -1; p.textSize = 104f; p.textAlign = Paint.Align.CENTER; p.typeface = android.graphics.Typeface.DEFAULT_BOLD
    k.drawText((ad.firstOrNull { it.isLetterOrDigit() } ?: '•').uppercase(), 108f, 145f, p)
    val i = Intent(Intent.ACTION_VIEW, Uri.parse(url), c, MainActivity::class.java)
    return runCatching { m.requestPinShortcut(ShortcutInfo.Builder(c, "site" + url.hashCode()).setShortLabel(ad.ifBlank { "Site" }.take(24)).setIcon(Icon.createWithAdaptiveBitmap(b)).setIntent(i).build(), null) }.getOrDefault(false)
}

/** Parmak izi, yüz ya da ekran kilidi sorar. Telefonda kilit yoksa null döner. */
fun kilitSor(a: MainActivity, son: (Boolean?) -> Unit) {
    val km = a.getSystemService(android.app.KeyguardManager::class.java)
    if (!km.isDeviceSecure) { son(null); return }
    val b = BiometricPrompt.Builder(a).setTitle("Gizli sekmeler").setDescription("Açmak için kendini doğrula")
    if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL) else @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
    runCatching { b.build().authenticate(CancellationSignal(), a.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult?) { son(true) }
        override fun onAuthenticationError(k: Int, t: CharSequence?) { son(false) }
    }) }.onFailure { son(false) }
}

/** Okuma modundaki yazıyı telefonun kendi sesiyle okur. */
class Okuyucu(c: Context, private val durum: (Boolean) -> Unit, private val hata: (String) -> Unit) {
    private var hazir = false; private var bekle: List<String>? = null; private var bitti = false
    private val ana = android.os.Handler(android.os.Looper.getMainLooper())
    private val t: TextToSpeech = TextToSpeech(c) { s -> ana.post { if (s == TextToSpeech.SUCCESS) { hazir = true; bekle?.let { oku(it) } } else hata("Telefonda sesli okuma yok") } }
    fun oku(l: List<String>) {
        if (bitti) return
        if (!hazir) { bekle = l; return }
        bekle = null; val turkce = l.take(8).joinToString(" ").count { it in "çğışöüÇĞİŞÖÜ" } >= 3
        t.language = if (turkce) java.util.Locale("tr", "TR") else java.util.Locale.ENGLISH
        t.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() { override fun onStart(i: String?) {}; override fun onDone(i: String?) { if (i == "son") ana.post { durum(false) } }; @Deprecated("Eski") override fun onError(i: String?) {} })
        val p = l.flatMap { x -> x.chunked(3500) }; p.forEachIndexed { i, x -> t.speak(x, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, if (i == p.lastIndex) "son" else "p$i") }; durum(true)
    }
    fun dur() { bekle = null; t.stop(); durum(false) }
    fun kapat() { bitti = true; t.stop(); t.shutdown() }
}
