package com.barslan.baslatici

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first

class LiveService : Service() {
    companion object {
        private const val ID_SERVICE = 1
        private const val ID_SCORE = 2
        private const val ID_GOAL = 3
        private const val BT_BATTERY = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val BT_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"

        fun start(ctx: Context) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, LiveService::class.java)) }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var overlays: Overlays
    private var lastCharging: Boolean? = null
    private var audioReady = false
    private var lastHsName = ""
    private var lastHsTime = 0L
    private var started = false
    private val main = Handler(Looper.getMainLooper())

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> showLock()
                Intent.ACTION_BATTERY_CHANGED -> battery(i)
                BT_BATTERY -> {
                    val lvl = i.getIntExtra(BT_LEVEL, -1)
                    if (lvl >= 0 && lastHsName.isNotBlank()) {
                        overlays.updateBattery(lastHsName, lvl)
                        if (System.currentTimeMillis() - lastHsTime < 4000) {
                            Bus.headset.tryEmit(Headset(lastHsName, lvl, false))
                        }
                    }
                }
            }
        }
    }

    private val audioCb = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            if (!audioReady || !Prefs(this@LiveService).headsetCard) return
            val types = mutableSetOf(
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET
            )
            if (Build.VERSION.SDK_INT >= 31) types += AudioDeviceInfo.TYPE_BLE_HEADSET
            val d = addedDevices.firstOrNull { it.isSink && it.type in types } ?: return
            val wired = d.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || d.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                d.type == AudioDeviceInfo.TYPE_USB_HEADSET
            val name = d.productName?.toString().orEmpty().ifBlank { if (wired) "Kulaklık" else "Bluetooth kulaklık" }
            val now = System.currentTimeMillis()
            if (name == lastHsName && now - lastHsTime < 5000) return
            lastHsName = name
            lastHsTime = now
            val h = Headset(name, if (wired) -1 else btBattery(name), wired)
            Bus.headset.tryEmit(h)
            if (!Bus.lockVisible && screenOn()) overlays.headset(h)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        overlays = Overlays(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("service", "Arka plan", NotificationManager.IMPORTANCE_MIN).apply {
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
        })
        nm.createNotificationChannel(NotificationChannel("score", "Canlı skor", NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(null, null); enableVibration(false); setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel("goal", "Gol bildirimi", NotificationManager.IMPORTANCE_HIGH).apply {
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        startFg()
    }

    private fun startFg() {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, SettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(this, "service")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("")
            .setContentText("")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setSilent(true)
            .setShowWhen(false)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        runCatching { ServiceCompat.startForeground(this, ID_SERVICE, n, type) }
            .onFailure { runCatching { startForeground(ID_SERVICE, n) } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startFg()
        if (!started) {
            started = true
            val f = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(BT_BATTERY)
            }
            ContextCompat.registerReceiver(this, receiver, f, ContextCompat.RECEIVER_EXPORTED)
            runCatching { getSystemService(AudioManager::class.java).registerAudioDeviceCallback(audioCb, main) }
            main.postDelayed({ audioReady = true }, 2500)
            scope.launch {
                while (isActive) {
                    Weather.refresh(this@LiveService)
                    delay(30 * 60_000L)
                }
            }
            scope.launch { scoreLoop() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(receiver) }
        runCatching { getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(audioCb) }
        scope.cancel()
        super.onDestroy()
    }

    private fun screenOn() = getSystemService(PowerManager::class.java).isInteractive

    private fun showLock() {
        if (!Prefs(this).lockOn || Bus.lockVisible) return
        val am = getSystemService(AudioManager::class.java)
        if (am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION || am.mode == AudioManager.MODE_RINGTONE) return
        runCatching {
            startActivity(
                Intent(this, LockActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
            )
        }
    }

    private fun battery(i: Intent) {
        val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val level = if (lvl < 0) 0 else lvl * 100 / scale
        val charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        Bus.battery.value = Battery(level, charging)
        val prev = lastCharging
        lastCharging = charging
        if (prev == false && charging && Prefs(this).chargeAnim) {
            Bus.charge.tryEmit(level)
            if (!Bus.lockVisible && screenOn()) overlays.charge(level)
        }
    }

    @SuppressLint("MissingPermission")
    private fun btBattery(name: String): Int {
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) return -1
        return runCatching {
            val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: return -1
            val dev = adapter.bondedDevices.firstOrNull { it.name == name } ?: return -1
            dev.javaClass.getMethod("getBatteryLevel").invoke(dev) as Int
        }.getOrDefault(-1)
    }

    /* ---------------- Canlı skor ---------------- */

    private suspend fun scoreLoop() {
        while (scope.isActive) {
            val p = Prefs(this)
            if (p.teamId.isBlank()) {
                Bus.live.value = null
                cancelScore()
                withTimeoutOrNull(60_000L) { Bus.scoreKick.drop(1).first() }
                continue
            }
            val prev = Bus.live.value
            val live = runCatching { Score.today(this) }.getOrNull()
            Bus.live.value = live
            val cur = Bus.live.value
            if (cur != null && Score.showable(cur) && p.scoreNotif) postScore(cur) else cancelScore()
            if (cur != null && prev != null && prev.id == cur.id && cur.state == "in" && p.goalAlert &&
                (prev.homeScore != cur.homeScore || prev.awayScore != cur.awayScore) && prev.homeScore.isNotBlank()
            ) postGoal(cur)
            val now = System.currentTimeMillis()
            val wait = when {
                cur == null -> 20 * 60_000L
                cur.state == "in" -> 40_000L
                cur.state == "pre" && cur.time - now < 30 * 60_000L -> 60_000L
                cur.state == "pre" && cur.time - now < 3 * 3600_000L -> 5 * 60_000L
                else -> 15 * 60_000L
            }
            withTimeoutOrNull(wait) { Bus.scoreKick.drop(1).first() }
        }
    }

    private fun canNotify() = Build.VERSION.SDK_INT < 33 ||
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun scorePending(): PendingIntent? {
        val i = packageManager.getLaunchIntentForPackage("com.barslan.maclar")
            ?: packageManager.getLaunchIntentForPackage("com.mobilefootie.wc2010")
            ?: return null
        return PendingIntent.getActivity(this, 5, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private suspend fun postScore(l: Live) {
        if (!canNotify()) return
        val hl: Bitmap? = Img.load(this, l.homeLogo, 96)
        val al: Bitmap? = Img.load(this, l.awayLogo, 96)
        val rv = RemoteViews(packageName, R.layout.score_notif).apply {
            setTextViewText(R.id.league, l.league)
            setTextViewText(R.id.home, l.home)
            setTextViewText(R.id.away, l.away)
            setTextViewText(R.id.score, if (l.state == "pre") l.clock else "${l.homeScore} - ${l.awayScore}")
            setTextViewText(
                R.id.minute,
                when (l.state) {
                    "in" -> "● " + l.clock
                    "pre" -> if (isToday(l.time)) "Bugün" else dateShort(l.time)
                    else -> "Maç sonu"
                }
            )
            setTextColor(R.id.minute, if (l.state == "in") 0xFF2DBE60.toInt() else 0xFF8A8A8E.toInt())
            if (hl != null) setImageViewBitmap(R.id.home_logo, hl)
            if (al != null) setImageViewBitmap(R.id.away_logo, al)
        }
        val title = if (l.state == "pre") "${l.home} - ${l.away} · ${l.clock}" else "${l.home} ${l.homeScore} - ${l.awayScore} ${l.away}"
        val b = NotificationCompat.Builder(this, "score")
            .setSmallIcon(R.drawable.ic_ball)
            .setContentTitle(title)
            .setContentText(if (l.state == "in") l.clock else l.league)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(rv)
            .setCustomBigContentView(rv)
            .setOnlyAlertOnce(true)
            .setOngoing(l.state == "in")
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setShowWhen(false)
        scorePending()?.let { b.setContentIntent(it) }
        runCatching { getSystemService(NotificationManager::class.java).notify(ID_SCORE, b.build()) }
    }

    private fun cancelScore() {
        runCatching { getSystemService(NotificationManager::class.java).cancel(ID_SCORE) }
    }

    private fun postGoal(l: Live) {
        if (!canNotify()) return
        val b = NotificationCompat.Builder(this, "goal")
            .setSmallIcon(R.drawable.ic_ball)
            .setContentTitle("GOL!  ${l.home} ${l.homeScore} - ${l.awayScore} ${l.away}")
            .setContentText(l.clock + " · " + l.league)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        scorePending()?.let { b.setContentIntent(it) }
        runCatching { getSystemService(NotificationManager::class.java).notify(ID_GOAL, b.build()) }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        LiveService.start(context)
    }
}
