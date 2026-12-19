package com.barslan.kulaklik

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat

object Bt {
    const val ACTION_BATTERY = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
    const val EXTRA_BATTERY = "android.bluetooth.device.extra.BATTERY_LEVEL"

    data class Dev(val address: String, val name: String, val audio: Boolean, val connected: Boolean, val style: Int)

    fun adapter(c: Context): BluetoothAdapter? = c.getSystemService(BluetoothManager::class.java)?.adapter

    private fun granted(c: Context, p: String) = ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED

    fun hasConnect(c: Context) = Build.VERSION.SDK_INT < 31 || granted(c, Manifest.permission.BLUETOOTH_CONNECT)

    fun hasScan(c: Context) =
        if (Build.VERSION.SDK_INT >= 31) granted(c, Manifest.permission.BLUETOOTH_SCAN)
        else granted(c, Manifest.permission.ACCESS_FINE_LOCATION)

    @SuppressLint("MissingPermission")
    fun name(d: BluetoothDevice): String? = try { d.name } catch (_: SecurityException) { null }

    @SuppressLint("MissingPermission")
    fun isAudio(d: BluetoothDevice) = try {
        d.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
    } catch (_: SecurityException) { false }

    /** Android'in bildiği pil yüzdesi (0..100), bilinmiyorsa -1. Gizli API, yansıma ile. */
    fun battery(d: BluetoothDevice): Int = try {
        (d.javaClass.getMethod("getBatteryLevel").invoke(d) as? Int) ?: -1
    } catch (_: Throwable) { -1 }

    fun connected(d: BluetoothDevice): Boolean = try {
        (d.javaClass.getMethod("isConnected").invoke(d) as? Boolean) ?: false
    } catch (_: Throwable) { false }

    fun guessStyle(name: String?): Int {
        val n = (name ?: "").lowercase()
        return when {
            "airpods" in n || "beats" in n -> 2
            "freebuds" in n || "huawei" in n || "honor" in n -> 3
            "headphone" in n || "wh-" in n || "kulak üstü" in n -> 1
            else -> 0
        }
    }

    fun device(c: Context, address: String): BluetoothDevice? =
        if (!hasConnect(c)) null else try { adapter(c)?.getRemoteDevice(address) } catch (_: Exception) { null }

    @SuppressLint("MissingPermission")
    fun bonded(c: Context): List<Dev> {
        if (!hasConnect(c)) return emptyList()
        return try {
            adapter(c)?.bondedDevices.orEmpty().map {
                val n = name(it)
                Dev(it.address, n ?: it.address, isAudio(it), connected(it), guessStyle(n))
            }.sortedWith(compareByDescending<Dev> { it.audio }.thenByDescending { it.connected }.thenBy { it.name.lowercase() })
        } catch (_: SecurityException) { emptyList() }
    }
}

/** AirPods / Beats'in BLE yayınından sol, sağ ve kutu pilini okur (Apple üretici kodu 76, tür 0x07). */
class ApplePods(private val c: Context, private val onPods: (Pods) -> Unit) {
    /** Yüzdeler 0..100; -1 = o parça yok / bağlı değil. */
    data class Pods(val left: Int, val right: Int, val case: Int, val chL: Boolean, val chR: Boolean, val chCase: Boolean)

    private var cb: ScanCallback? = null
    private var bestRssi = -200
    private var bestAt = 0L

    @SuppressLint("MissingPermission")
    fun start() {
        if (!Bt.hasScan(c)) return
        val sc = Bt.adapter(c)?.takeIf { it.isEnabled }?.bluetoothLeScanner ?: return
        val data = ByteArray(27); data[0] = 0x07; data[1] = 25
        val mask = ByteArray(27); mask[0] = -1; mask[1] = -1
        val filters = listOf(ScanFilter.Builder().setManufacturerData(76, data, mask).build())
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) = handle(result)
            override fun onBatchScanResults(results: MutableList<ScanResult>) { results.forEach { handle(it) } }
        }
        cb = callback
        try { sc.startScan(filters, settings, callback) } catch (_: Exception) { cb = null }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        val callback = cb ?: return
        cb = null
        try { Bt.adapter(c)?.bluetoothLeScanner?.stopScan(callback) } catch (_: Exception) {}
    }

    private fun handle(r: ScanResult) {
        val bytes = r.scanRecord?.getManufacturerSpecificData(76) ?: return
        if (r.rssi < -75) return
        val now = SystemClock.elapsedRealtime()
        // Etraftaki başka AirPods'lar karışmasın: en yakın (en güçlü sinyal) olanı tut.
        if (r.rssi < bestRssi - 3 && now - bestAt < 4000) return
        bestRssi = r.rssi; bestAt = now
        parse(bytes)?.let(onPods)
    }

    companion object {
        fun parse(b: ByteArray): Pods? {
            if (b.size != 27 || b[0].toInt() != 0x07) return null
            val hex = b.joinToString("") { "%02X".format(it) }
            fun n(i: Int) = hex[i].digitToInt(16)
            val flip = (n(10) and 0x02) == 0
            fun pct(v: Int) = when (v) { 10 -> 100; in 0..9 -> v * 10; else -> -1 }
            val ch = n(14)
            return Pods(
                left = pct(n(if (flip) 12 else 13)),
                right = pct(n(if (flip) 13 else 12)),
                case = pct(n(15)),
                chL = ch and (if (flip) 0x02 else 0x01) != 0,
                chR = ch and (if (flip) 0x01 else 0x02) != 0,
                chCase = ch and 0x04 != 0,
            )
        }
    }
}
