package com.barslan.saat

import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Çalan alarm/zamanlayıcının bilgisi; ekran bunu izler. */
data class Ringing(val id: Int, val title: String, val sub: String, val timer: Boolean, val snooze: Boolean, val snoozeMin: Int)

class RingService : Service() {
    companion object {
        val now = MutableStateFlow<Ringing?>(null)
        private const val NOTIF = 9100
        private const val AUTO_STOP_MS = 10 * 60_000L
    }

    private var player: MediaPlayer? = null
    private var vib: Vibrator? = null
    private val h = Handler(Looper.getMainLooper())
    private var vol = 0.2f

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        when (i?.action) {
            "dismiss" -> { stopAll(); return START_NOT_STICKY }
            "snooze" -> { now.value?.let { if (!it.timer) Scheduler.snooze(this, it.id) }; stopAll(); return START_NOT_STICKY }
            "again" -> { val t = Store.lastTimer(this); stopAll(); Scheduler.startTimer(this, t); return START_NOT_STICKY }
        }
        if (i == null) { stopSelf(); return START_NOT_STICKY }
        stopSound()
        val timer = i.getBooleanExtra("timer", false)
        val r = if (timer) Ringing(TIMER_ID, "Zamanlayıcı", "Süre doldu", true, false, 0)
        else Ringing(i.getIntExtra("id", 0), i.getStringExtra("time") ?: "", i.getStringExtra("label")?.ifBlank { null } ?: "Alarm",
            false, i.getBooleanExtra("snooze", true), i.getIntExtra("snoozeMin", 9))
        now.value = r

        Scheduler.channels(this)
        val full = PendingIntent.getActivity(this, 7, Intent(this, RingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun act(a: String) = PendingIntent.getService(this, a.hashCode(), Intent(this, RingService::class.java).setAction(a),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = Notification.Builder(this, CH_RING)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(if (timer) "Zamanlayıcı bitti" else "${r.title} · ${r.sub}")
            .setContentText(if (timer) "Süre doldu" else "Alarm çalıyor")
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
        if (timer) b.addAction(Notification.Action.Builder(null, "Tekrarla", act("again")).build())
        else if (r.snooze) b.addAction(Notification.Action.Builder(null, "Ertele", act("snooze")).build())
        b.addAction(Notification.Action.Builder(null, if (timer) "Durdur" else "Kapat", act("dismiss")).build())
        val n: Notification = b.build()
        ServiceCompat.startForeground(this, NOTIF, n,
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0)

        // Ekran açıksa ve kilit yoksa doğrudan aç (izin verilirse)
        runCatching { startActivity(Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

        play(i.getStringExtra("sound") ?: "", if (timer) true else i.getBooleanExtra("vibrate", true))
        h.postDelayed({ stopAll() }, AUTO_STOP_MS)
        return START_NOT_STICKY
    }

    private fun play(sound: String, vibrate: Boolean) {
        val uri: Uri? = sound.takeIf { it.isNotBlank() }?.let(Uri::parse)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val crescendo = Store.crescendo(this)
        vol = if (crescendo) 0.15f else 1f
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@RingService, uri ?: Uri.EMPTY)
                isLooping = true
                setVolume(vol, vol)
                prepare(); start()
            }
        }.getOrElse {
            // Seçilen ses açılamazsa varsayılan alarm sesine dön
            runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                    setDataSource(this@RingService, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                    isLooping = true; setVolume(vol, vol); prepare(); start()
                }
            }.getOrNull()
        }
        if (crescendo) rampUp()
        if (vibrate) {
            vib = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java)?.defaultVibrator
            else getSystemService(Vibrator::class.java)
            runCatching {
                vib?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400, 600, 900), 0),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            }
        }
    }

    /** iOS gibi sesi yavaşça yükselt (~30 sn). */
    private fun rampUp() {
        h.postDelayed(object : Runnable {
            override fun run() {
                val p = player ?: return
                vol = (vol + 0.06f).coerceAtMost(1f)
                runCatching { p.setVolume(vol, vol) }
                if (vol < 1f) h.postDelayed(this, 2000)
            }
        }, 2000)
    }

    private fun stopSound() {
        h.removeCallbacksAndMessages(null)
        runCatching { player?.stop() }; runCatching { player?.release() }; player = null
        runCatching { vib?.cancel() }; vib = null
    }

    private fun stopAll() {
        stopSound()
        now.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() { stopSound(); now.value = null; super.onDestroy() }
}

/** Kilit ekranının üstünde açılan tam ekran çalma ekranı. */
class RingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val r by RingService.now.collectAsState()
            LaunchedEffect(r) { if (r == null) { delay(300); if (RingService.now.value == null) finish() } }
            r?.let { RingScreen(it) }
        }
    }

    private fun send(a: String) {
        startService(Intent(this, RingService::class.java).setAction(a))
        finish()
    }

    @Composable
    private fun RingScreen(r: Ringing) {
        var clock by remember { mutableStateOf(LocalTime.now()) }
        LaunchedEffect(Unit) { while (true) { clock = LocalTime.now(); delay(1000) } }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1B1F3B), Color(0xFF0B0B12), Color.Black)))) {
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(40.dp))
                Text(if (r.timer) "Zamanlayıcı" else r.sub, color = Color.White.copy(alpha = 0.75f), fontSize = 22.sp)
                Text(clock.format(DateTimeFormatter.ofPattern("HH:mm")), color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.Light)
                if (r.timer) Text("Süre doldu", color = Color(0xFFFF9F0A), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                if (!r.timer && r.snooze) {
                    Box(Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(38.dp)).background(Color(0xFFFF9F0A))
                        .clickable { send("snooze") }, contentAlignment = Alignment.Center) {
                        Text("Ertele (${r.snoozeMin} dk)", color = Color.Black, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(16.dp))
                }
                if (r.timer) {
                    Box(Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(38.dp)).background(Color(0xFFFF9F0A))
                        .clickable { send("again") }, contentAlignment = Alignment.Center) {
                        Text("Tekrarla", color = Color.Black, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(16.dp))
                }
                Box(Modifier.size(88.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).clickable { send("dismiss") },
                    contentAlignment = Alignment.Center) {
                    Text(if (r.timer) "Durdur" else "Kapat", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(36.dp))
            }
        }
    }

    @Suppress("unused")
    private fun locked() = (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked
}
