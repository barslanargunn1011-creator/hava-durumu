package com.barslan.kulaklik

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.os.HandlerCompat

private val main = Handler(Looper.getMainLooper())
private var current: Session? = null
private val lastShown = HashMap<String, Long>()

object Popup {
    fun allowed(c: Context) = Settings.canDrawOverlays(c)

    /** Kulaklık bağlanınca çağrılır. done(), pencere kapanınca çalışır. */
    fun show(c: Context, d: BluetoothDevice, saved: Saved?, done: () -> Unit): Boolean {
        val app = c.applicationContext
        if (!allowed(app)) return false
        val now = SystemClock.elapsedRealtime()
        if (now - (lastShown[d.address] ?: -100_000L) < 15_000L) return false
        lastShown[d.address] = now
        val v = PodsView(app)
        val btName = Bt.name(d)
        v.name = saved?.name?.takeIf { it.isNotBlank() } ?: btName ?: "Kulaklık"
        v.kind = saved?.style ?: Bt.guessStyle(btName)
        val s = open(app, v, done) ?: return false
        s.watch(d)
        when (v.kind) {
            2 -> s.applePods()
            3 -> s.huawei(d)
        }
        return true
    }

    /** Uygulamadan deneme: örnek pil değerleriyle aynı pencereyi açar. */
    fun preview(c: Context, name: String, style: Int): Boolean {
        val app = c.applicationContext
        if (!allowed(app)) return false
        val v = PodsView(app)
        v.name = name
        v.kind = style
        val s = open(app, v) {} ?: return false
        s.later(1600) {
            if (style == 2 || style == 3) v.setPods(ApplePods.Pods(85, 70, 60, false, false, true)) else v.single = 75
        }
        return true
    }

    private fun open(app: Context, v: PodsView, done: () -> Unit): Session? {
        current?.finish()
        val wm = app.getSystemService(WindowManager::class.java) ?: return null
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.BOTTOM }
        try { wm.addView(v, lp) } catch (_: Exception) { return null }
        val s = Session(app, wm, v, done)
        current = s
        v.onClose = { s.finish() }
        s.autoClose(Store.seconds(app) * 1000L)
        return s
    }
}

private class Session(val c: Context, val wm: WindowManager, val v: PodsView, val done: () -> Unit) {
    private val token = Any()
    private var closed = false
    private var receiver: BroadcastReceiver? = null
    private var apple: ApplePods? = null
    private var hw: HuaweiBuds? = null

    fun later(ms: Long, r: () -> Unit) {
        HandlerCompat.postDelayed(main, { if (!closed) r() }, token, ms)
    }

    fun autoClose(ms: Long) {
        later(ms) { if (v.touching) autoClose(1500) else close() }
    }

    fun close() {
        v.close()
        later(900) { finish() }
    }

    fun finish() {
        if (closed) return
        closed = true
        main.removeCallbacksAndMessages(token)
        receiver?.let { try { c.unregisterReceiver(it) } catch (_: Exception) {} }
        apple?.stop()
        hw?.stop()
        try { wm.removeView(v) } catch (_: Exception) {}
        if (current === this) current = null
        done()
    }

    /** Android'in bildirdiği tek pil değerini izler (çoğu kulaklık bunu bağlandıktan birkaç saniye sonra gönderir). */
    fun watch(d: BluetoothDevice) {
        val nm = Store.get(c, d.address)?.name ?: Bt.name(d) ?: "Kulaklık"
        Last.connected(c, nm); devName = nm
        Bt.battery(d).let { if (it >= 0) { v.single = it; Last.single(c, nm, it) } }
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                val dev = IntentCompat.getParcelableExtra(i, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                if (dev?.address != d.address) return
                val l = i.getIntExtra(Bt.EXTRA_BATTERY, -1)
                if (l >= 0) { v.single = l; Last.single(c, nm, l) }
            }
        }
        try {
            ContextCompat.registerReceiver(c, r, IntentFilter(Bt.ACTION_BATTERY), ContextCompat.RECEIVER_EXPORTED)
            receiver = r
        } catch (_: Exception) {}
        for (k in 1..12) later(k * 600L) { val l = Bt.battery(d); if (l >= 0) { v.single = l; Last.single(c, nm, l) } }
    }

    var devName = "Kulaklık"
    fun applePods() {
        apple = ApplePods(c) { p -> main.post { Last.pods(c, devName, p); if (!closed) v.setPods(p) } }.also { it.start() }
    }

    fun huawei(d: BluetoothDevice) {
        devName = Store.get(c, d.address)?.name ?: Bt.name(d) ?: devName
        hw = HuaweiBuds(d, onPods = { p -> main.post { Last.pods(c, devName, p); if (!closed) v.setPods(p) } }).also { it.start() }
    }
}
