package com.barslan.kestirme

import android.app.*
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.*
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Kestirmedeki işleri sırayla yapar; yapılamayan işi atlar ve söyler. */
object Calistirici {
    private val kapsam = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun calistir(ctx: Context, k: Kestirme, sessiz: Boolean = false, bitti: () -> Unit = {}) {
        val c = ctx.applicationContext
        kapsam.launch {
            val olmayan = ArrayList<String>()
            for (e in k.isler) {
                if (e.tur == Is.BEKLE) { delay((e.deger.toLongOrNull() ?: 1).coerceIn(1, 60) * 1000); continue }
                if (!runCatching { yap(c, e) }.getOrDefault(false)) olmayan += yazi(e)
            }
            if (olmayan.isNotEmpty()) Toast.makeText(c, "Yapılamadı: " + olmayan.joinToString(", "), Toast.LENGTH_LONG).show()
            else if (!sessiz) Toast.makeText(c, "${k.ad} çalıştı", Toast.LENGTH_SHORT).show()
            bitti()
        }
    }

    private fun ses(am: AudioManager, akis: Int, d: String): Boolean {
        val ust = am.getStreamMaxVolume(akis)
        am.setStreamVolume(akis, (ust * (d.toIntOrNull() ?: 50) / 100f + 0.5f).toInt().coerceIn(0, ust), 0); return true
    }
    private fun tus(am: AudioManager, kod: Int): Boolean {
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, kod)); am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, kod)); return true
    }

    private fun yap(c: Context, e: Eylem): Boolean {
        val am = c.getSystemService(AudioManager::class.java)
        val nm = c.getSystemService(NotificationManager::class.java)
        return when (e.tur) {
            Is.MEDYA -> ses(am, AudioManager.STREAM_MUSIC, e.deger)
            Is.ZIL -> ses(am, AudioManager.STREAM_RING, e.deger)
            Is.MOD -> { am.ringerMode = when (e.deger) { "sesli" -> AudioManager.RINGER_MODE_NORMAL; "sessiz" -> AudioManager.RINGER_MODE_SILENT; else -> AudioManager.RINGER_MODE_VIBRATE }; true }
            Is.RAHAT -> { if (!nm.isNotificationPolicyAccessGranted) return false
                nm.setInterruptionFilter(if (e.deger == "ac") NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL); true }
            Is.PARLAK -> { if (!Settings.System.canWrite(c)) return false
                Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                // Göz parlaklığı doğrusal algılamaz; %50 gerçekten yarı parlak görünsün
                val y = (e.deger.toIntOrNull() ?: 50) / 100.0
                Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (Math.pow(y, 2.2) * 255).toInt().coerceIn(1, 255)) }
            Is.CAL -> tus(am, KeyEvent.KEYCODE_MEDIA_PLAY)
            Is.DUR -> tus(am, KeyEvent.KEYCODE_MEDIA_PAUSE)
            Is.UYGULAMA -> { val i = c.packageManager.getLaunchIntentForPackage(e.deger.substringBefore("|")) ?: return false; ac(c, i) }
            Is.YOL -> e.deger.isNotBlank() && (ac(c, Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(e.deger)))) || ac(c, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(e.deger)))))
            Is.FENER -> { val cm = c.getSystemService(CameraManager::class.java)
                val id = cm.cameraIdList.first { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }; cm.setTorchMode(id, e.deger == "ac"); true }
            Is.ALARM -> { val t = LocalTime.parse(e.deger); ac(c, Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, t.hour).putExtra(AlarmClock.EXTRA_MINUTES, t.minute).putExtra(AlarmClock.EXTRA_SKIP_UI, true)) }
            Is.HABER -> { if (!nm.areNotificationsEnabled()) return false
                nm.createNotificationChannel(NotificationChannel("haber", "Kestirme bildirimleri", NotificationManager.IMPORTANCE_HIGH))
                nm.notify((System.currentTimeMillis() % 100000).toInt() + 10, Notification.Builder(c, "haber").setSmallIcon(R.drawable.ic_bildirim).setContentTitle(e.deger).setAutoCancel(true)
                    .setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build()); true }
            Is.BEKLE -> true
        }
    }
    private fun ac(c: Context, i: Intent) = runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
}

/** Saatleri kurar, gerekiyorsa bekçiyi açar. */
object Kurucu {
    private fun pi(c: Context, id: Long) = PendingIntent.getBroadcast(c, (id % Int.MAX_VALUE).toInt(), Intent(c, SaatAlici::class.java).setData(Uri.parse("kestirme:$id")), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun iptal(c: Context, id: Long) = c.getSystemService(AlarmManager::class.java).cancel(pi(c, id))

    fun kur(ctx: Context) {
        val c = ctx.applicationContext
        val am = c.getSystemService(AlarmManager::class.java)
        val l = Depo.yukle(c)
        l.forEach { k ->
            iptal(c, k.id)
            if (k.acik && k.tetik == Tetik.SAAT) siradaki(k)?.let { t ->
                runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi(c, k.id)) }.onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi(c, k.id)) }
            }
        }
        val bekci = l.any { it.acik && it.tetik in listOf(Tetik.SARJ, Tetik.SARJ_CIK, Tetik.PIL, Tetik.KULAKLIK) }
        val i = Intent(c, Bekci::class.java)
        runCatching { if (bekci) c.startForegroundService(i) else c.stopService(i) }
    }
    private fun siradaki(k: Kestirme): Long? {
        val t = runCatching { LocalTime.parse(k.deger) }.getOrNull() ?: return null
        val simdi = LocalDateTime.now()
        for (g in 0L..7L) { val d = LocalDate.now().plusDays(g)
            if (k.gunler and (1 shl (d.dayOfWeek.value - 1)) != 0 && d.atTime(t).isAfter(simdi)) return d.atTime(t).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
        return null
    }
    fun tetikle(c: Context, tur: Tetik, bitti: () -> Unit = {}, uygun: (Kestirme) -> Boolean = { true }) {
        val l = Depo.yukle(c).filter { it.acik && it.tetik == tur && uygun(it) }
        if (l.isEmpty()) return bitti()
        var kalan = l.size
        l.forEach { Calistirici.calistir(c, it) { if (--kalan == 0) bitti() } }
    }
}

class SaatAlici : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.data?.schemeSpecificPart?.toLongOrNull() ?: return
        val p = goAsync()
        Kurucu.tetikle(c, Tetik.SAAT, { p.finish() }) { it.id == id }
        Kurucu.kur(c)
    }
}

class Tetikleyici : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                val adres = (@Suppress("DEPRECATION") i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE))?.address ?: return
                val p = goAsync(); var bitti = false
                fun bit() { if (!bitti) { bitti = true; p.finish() } }
                val bag = i.action == BluetoothDevice.ACTION_ACL_CONNECTED
                // Ses bağlantısı birkaç saniye sonra hazır olur
                Handler(Looper.getMainLooper()).postDelayed({ Kurucu.tetikle(c, if (bag) Tetik.BT_BAG else Tetik.BT_KOP, ::bit) { it.deger.substringBefore("|") == adres } }, if (bag) 4000 else 0)
                Handler(Looper.getMainLooper()).postDelayed(::bit, 9000)
            }
            else -> Kurucu.kur(c)
        }
    }
}

/** Şarj, pil ve kulaklık olayları yalnızca açık bir servise gelir. */
class Bekci : Service() {
    private var sonPil = -1
    private var takili: Boolean? = null
    private var ses: Boolean? = null
    private val alici = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_HEADSET_PLUG -> { val v = i.getIntExtra("state", 0) == 1; if (v && ses == false) Kurucu.tetikle(c, Tetik.KULAKLIK); ses = v }
                Intent.ACTION_BATTERY_CHANGED -> {
                    val fis = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                    if (takili != null && fis != takili) Kurucu.tetikle(c, if (fis) Tetik.SARJ else Tetik.SARJ_CIK)
                    takili = fis
                    val y = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    val once = sonPil
                    if (once >= 0 && !fis && y < once) Kurucu.tetikle(c, Tetik.PIL) { val s = it.deger.toIntOrNull() ?: 20; y <= s && once > s }
                    sonPil = y
                }
            }
        }
    }
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("bekci", "Kestirmeleri bekliyor", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        val n = Notification.Builder(this, "bekci").setSmallIcon(R.drawable.ic_bildirim).setContentTitle("Kestirmeler hazır").setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
        ses = getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in listOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET) }
        registerReceiver(alici, IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply { addAction(Intent.ACTION_HEADSET_PLUG) })
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onDestroy() { runCatching { unregisterReceiver(alici) }; super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
}

class CalistirActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra("id", -1)
        val k = Depo.yukle(this).firstOrNull { it.id == id }
        if (k != null) Calistirici.calistir(this, k) else Toast.makeText(this, "Bu kestirme silinmiş", Toast.LENGTH_SHORT).show()
        finish()
    }
}
