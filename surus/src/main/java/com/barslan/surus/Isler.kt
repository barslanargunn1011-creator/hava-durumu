package com.barslan.surus

import android.Manifest
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.provider.ContactsContract
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.ImageView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

val TR: Locale = Locale("tr", "TR")

object Ayar {
    fun p(c: Context): SharedPreferences = c.getSharedPreferences("surus", Context.MODE_PRIVATE)
    fun ev(c: Context) = p(c).getString("ev", "").orEmpty()
    fun isYeri(c: Context) = p(c).getString("is", "").orEmpty()
    /** 0 kapalı, 1 kablo ve şarj birlikte, 2 yalnız kablo. */
    fun oto(c: Context) = p(c).getInt("oto", 0)
}

fun izin(c: Context, i: String) = c.checkSelfPermission(i) == PackageManager.PERMISSION_GRANTED

// ---------- Müzik ----------

class MuzikErisimi : NotificationListenerService()

class Muzik(private val c: Context) {
    var ad by mutableStateOf(""); private set
    var kisi by mutableStateOf(""); private set
    var caliyor by mutableStateOf(false); private set
    private var d: MediaController? = null
    private val msm = c.getSystemService(MediaSessionManager::class.java)
    private val am = c.getSystemService(AudioManager::class.java)
    private val bilesen = ComponentName(c, MuzikErisimi::class.java)
    private var bagli = false
    private val dinle = MediaSessionManager.OnActiveSessionsChangedListener { sec(it.orEmpty()) }
    private val geri = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(s: PlaybackState?) = yenile()
        override fun onMetadataChanged(m: MediaMetadata?) = yenile()
        override fun onSessionDestroyed() { d = null; yenile() }
    }
    fun basla() { if (!bagli) runCatching { msm.addOnActiveSessionsChangedListener(dinle, bilesen); bagli = true; sec(msm.getActiveSessions(bilesen)) } }
    fun bitir() { if (bagli) runCatching { msm.removeOnActiveSessionsChangedListener(dinle) }; bagli = false; d?.unregisterCallback(geri); d = null }
    private fun sec(l: List<MediaController>) {
        d?.unregisterCallback(geri)
        d = l.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: l.firstOrNull(); d?.registerCallback(geri); yenile()
    }
    private fun yenile() {
        val m = d?.metadata
        ad = m?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(); kisi = m?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        caliyor = d?.playbackState?.state == PlaybackState.STATE_PLAYING
    }
    private fun tus(k: Int) { am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, k)); am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, k)) }
    fun calDur() { val x = d?.transportControls; if (x == null) tus(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) else if (caliyor) x.pause() else x.play() }
    fun cal() { d?.transportControls?.play() ?: tus(KeyEvent.KEYCODE_MEDIA_PLAY) }
    fun dur() { d?.transportControls?.pause() ?: tus(KeyEvent.KEYCODE_MEDIA_PAUSE) }
    fun sonraki() { d?.transportControls?.skipToNext() ?: tus(KeyEvent.KEYCODE_MEDIA_NEXT) }
    fun onceki() { d?.transportControls?.skipToPrevious() ?: tus(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
}

// ---------- Kişiler, yol, ses ----------

class Kisi(val ad: String, val numara: String)

fun kisiler(c: Context, sadeceFavori: Boolean): List<Kisi> = if (!izin(c, Manifest.permission.READ_CONTACTS)) emptyList() else runCatching {
    val f = ContactsContract.CommonDataKinds.Phone.STARRED
    c.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
        if (sadeceFavori) "$f=1" else null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED")!!.use { q ->
        buildList { while (q.moveToNext()) add(Kisi(q.getString(0).orEmpty(), q.getString(1).orEmpty())) } }.filter { it.ad.isNotBlank() && it.numara.isNotBlank() }.distinctBy { it.ad to it.numara.filter(Char::isDigit).takeLast(10) }
}.getOrDefault(emptyList())

@SuppressLint("MissingPermission")
fun ara(c: Context, n: String): Boolean = runCatching {
    c.startActivity(Intent(if (izin(c, Manifest.permission.CALL_PHONE)) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.fromParts("tel", n, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.isSuccess

/** Haritada yol tarifini başlatır; geri dönüş düğmesi haritanın üstünde kalır. */
fun git(c: Context, adres: String): Boolean {
    val u = Uri.encode(adres)
    val ok = listOf("google.navigation:q=$u&mode=d", "geo:0,0?q=$u").any { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
    if (ok) DonDugmesi.goster(c)
    return ok
}
fun haritaAc(c: Context): Boolean {
    val i = c.packageManager.getLaunchIntentForPackage("com.google.android.apps.maps") ?: Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0"))
    return runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess.also { if (it) DonDugmesi.goster(c) }
}

sealed interface Komut {
    data class Git(val adres: String) : Komut
    data class Ara(val adaylar: List<Kisi>, val soz: String) : Komut
    object Cal : Komut; object Dur : Komut; object Sonraki : Komut; object Onceki : Komut; object EvYok : Komut; object IsYok : Komut
    data class Anlamadim(val soz: String) : Komut
}

/** "Eve git", "Kızılay'a git", "Ahmet'i ara", "müziği aç", "sonraki şarkı". */
fun coz(c: Context, soz: String): Komut {
    val s = soz.lowercase(TR).trim().trimEnd('.', '!', '?')
    val k = s.split(" ").filter { it.isNotBlank() }
    fun var1(vararg x: String) = k.any { w -> x.any { w.startsWith(it) } }
    fun ek(x: String) = x.substringBefore("'").substringBefore("’")
    if (k.any { it in listOf("ara", "arar", "arasana", "telefon") } || k.lastOrNull() == "et" && "telefon" in s) {
        val aranan = k.filter { it !in listOf("ara", "arar", "arasana", "mısın", "telefon", "et", "lütfen", "bana") }.map { ek(it) }
        if (aranan.isNotEmpty()) {
            // "annemi", "ahmeti" gibi eklerde: söylenen kelime rehberdeki adla başlasın
            fun uyar(soyle: String, ad: String) = ad.startsWith(soyle) || soyle.startsWith(ad) && soyle.length - ad.length <= 3 && ad.length >= 3
            val l = kisiler(c, false).filter { p -> val ad = p.ad.lowercase(TR).split(" ").filter { it.isNotBlank() }; aranan.all { a -> ad.any { uyar(a, it) } } }
            return Komut.Ara(l.sortedBy { it.ad.length }.take(8), aranan.joinToString(" "))
        }
    }
    val yol = k.lastOrNull()?.let { it.startsWith("git") || it.startsWith("gid") || it.startsWith("götür") } == true || "yol tarifi" in s || "navigasyon" in s
    if (yol) {
        if (k.any { it in listOf("eve", "evime", "evimize") }) return Ayar.ev(c).let { if (it.isBlank()) Komut.EvYok else Komut.Git(it) }
        if (k.any { it in listOf("işe", "işime", "işyerine") }) return Ayar.isYeri(c).let { if (it.isBlank()) Komut.IsYok else Komut.Git(it) }
        val a = k.filterNot { w -> listOf("git", "gid", "götür", "yol", "tarif", "navigasyon", "beni", "lütfen", "aç", "başlat").any { w.startsWith(it) } }.joinToString(" ") { ek(it) }
        if (a.isNotBlank()) return Komut.Git(a)
    }
    return when {
        var1("sonraki", "geç", "atla") -> Komut.Sonraki
        var1("önceki") -> Komut.Onceki
        var1("dur", "kapat", "sustur") -> Komut.Dur
        var1("çal", "müzi", "şarkı", "devam") -> Komut.Cal
        else -> Komut.Anlamadim(soz)
    }
}

// ---------- Haritanın üstünde duran geri dönüş düğmesi ----------

object DonDugmesi {
    private var v: ImageView? = null
    fun goster(ctx: Context) {
        val c = ctx.applicationContext
        if (v != null || !Settings.canDrawOverlays(c)) return
        val dp = c.resources.displayMetrics.density
        val b = ImageView(c).apply { setImageResource(R.drawable.don); contentDescription = "Sürüş Ekranı'na dön"
            setOnClickListener { runCatching { c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }; gizle() } }
        val lp = WindowManager.LayoutParams((68 * dp).toInt(), (68 * dp).toInt(), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
            .apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL; x = (10 * dp).toInt() }
        if (runCatching { c.getSystemService(WindowManager::class.java).addView(b, lp) }.isSuccess) v = b
    }
    fun gizle() { v?.let { b -> runCatching { b.context.getSystemService(WindowManager::class.java).removeViewImmediate(b) } }; v = null }
}

// ---------- Kablo takılınca açma ----------

private val KABLO = listOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE)

class Bekci : Service() {
    private var once = true
    private val alici = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { android.os.Handler(mainLooper).postDelayed({ bak() }, 1200) } }
    private fun uygun(): Boolean {
        val kablo = getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in KABLO }
        val sarj = (registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        return when (Ayar.oto(this)) { 1 -> kablo && sarj; 2 -> kablo; else -> false }
    }
    private fun bak() { val u = uygun(); if (u && !once) runCatching { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; once = u }
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("bekci", "Arabayı bekliyor", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        val n = Notification.Builder(this, "bekci").setSmallIcon(R.drawable.ic_bildirim).setContentTitle("Sürüş Ekranı hazır").setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
        once = uygun()
        registerReceiver(alici, IntentFilter(Intent.ACTION_HEADSET_PLUG).apply { addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED) })
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onDestroy() { runCatching { unregisterReceiver(alici) }; super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
    companion object { fun ayarla(c: Context) { val i = Intent(c, Bekci::class.java); runCatching { if (Ayar.oto(c) != 0) c.startForegroundService(i) else c.stopService(i) } } }
}
class Baslatici : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = Bekci.ayarla(c) }
