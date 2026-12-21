package com.barslan.kulaklik

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.core.content.IntentCompat
import java.util.concurrent.atomic.AtomicBoolean

/** Bir Bluetooth cihazı bağlanınca sistem bunu çağırır; kayıtlı kulaklıksa pencereyi açar. */
class ConnectReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
        val d = IntentCompat.getParcelableExtra(i, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        val saved = Store.get(c, d.address)
        if (saved == null) {
            if (!Store.showAll(c) || !Bt.isAudio(d)) return
        } else if (!saved.enabled) return

        Last.connected(c, saved?.name?.takeIf { it.isNotBlank() } ?: Bt.name(d) ?: "Kulaklık")
        Bt.battery(d).let { if (it >= 0) Last.single(c, saved?.name ?: Bt.name(d) ?: "Kulaklık", it) }
        val pending = goAsync()
        val ended = AtomicBoolean(false)
        val end = { if (ended.compareAndSet(false, true)) pending.finish() }
        val h = Handler(Looper.getMainLooper())
        h.postDelayed({ end() }, 50_000)
        // Ses profilleri otursun diye kısa bir bekleme
        h.postDelayed({ if (!Popup.show(c.applicationContext, d, saved) { end() }) end() }, 700)
    }
}
