package com.barslan.tv

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.session.MediaSessionManager
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class NetInfo(
    val connected: Boolean,
    val wifi: Boolean,
    val ethernet: Boolean,
    val ssid: String?,
    /** 0..4 */
    val level: Int,
    val linkMbps: Int?,
    val ip: String?,
)

object Device {

    @Suppress("DEPRECATION")
    fun net(ctx: Context): NetInfo {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val eth = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val ip = network?.let { cm.getLinkProperties(it) }?.linkAddresses
            ?.firstOrNull { it.address is Inet4Address }?.address?.hostAddress
        var ssid: String? = null
        var level = if (eth) 4 else 0
        var link: Int? = null
        if (wifi) {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val info = runCatching { wm.connectionInfo }.getOrNull()
            if (info != null) {
                ssid = info.ssid?.removeSurrounding("\"")?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
                level = WifiManager.calculateSignalLevel(info.rssi, 5)
                link = info.linkSpeed.takeIf { it > 0 }
            }
        }
        return NetInfo(caps != null, wifi, eth, ssid, level, link, ip)
    }

    /** İnternet indirme hızı (Mbps), en çok ~6 saniyelik bir indirmeyle ölçülür. */
    suspend fun speedTest(): Double? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL("https://speed.cloudflare.com/__down?bytes=60000000").openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            try {
                val buf = ByteArray(64 * 1024)
                var total = 0L
                val start = System.nanoTime()
                c.inputStream.use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (System.nanoTime() - start > 6_000_000_000L) break
                    }
                }
                val secs = (System.nanoTime() - start) / 1e9
                if (secs <= 0 || total == 0L) null else total * 8 / 1e6 / secs
            } finally {
                c.disconnect()
            }
        }.getOrNull()
    }

    /** Kullanılan RAM yüzdesi ve toplam (bayt). */
    fun ram(ctx: Context): Pair<Int, Long> {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val used = mi.totalMem - mi.availMem
        return ((used * 100 / mi.totalMem.coerceAtLeast(1)).toInt()) to mi.totalMem
    }

    /** Medya oturumu olan (oynayan ya da duraklatılmış) uygulamalar; bildirim erişimi yoksa null. */
    fun mediaPackages(ctx: Context): Set<String>? = runCatching {
        val msm = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        msm.getActiveSessions(ComponentName(ctx, TvListener::class.java)).map { it.packageName }.toSet()
    }.getOrNull()

    /**
     * Arka plandaki uygulamaları kapatır (ana ekran açık kalır). Medyası açık olan uygulamalara dokunmaz,
     * böylece izleme yarıda kesilmez. Bildirim erişimi yoksa medya kontrol edilemez; o zaman hiçbir şey kapatılmaz.
     */
    fun freeRam(ctx: Context, packages: List<String>): FreeResult {
        val media = mediaPackages(ctx) ?: return FreeResult(kept = emptyList(), unknown = true)
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val (keep, close) = packages.filter { it != ctx.packageName }.partition { it in media }
        close.forEach { runCatching { am.killBackgroundProcesses(it) } }
        return FreeResult(kept = keep, unknown = false, closed = close)
    }

    /** freeRam sonucu: [closed] kapatılmaya çalışılanlar, [kept] medya nedeniyle açık bırakılanlar. */
    class FreeResult(val kept: List<String>, val unknown: Boolean, val closed: List<String> = emptyList())

    /** Dahili depolama: kullanılan yüzde, toplam bayt. */
    fun storage(): Pair<Int, Long> {
        val s = StatFs(Environment.getDataDirectory().path)
        val total = s.totalBytes
        val used = total - s.availableBytes
        return (used * 100 / total.coerceAtLeast(1)).toInt() to total
    }

    fun gb(bytes: Long) = "%.1f GB".format(bytes / 1_073_741_824.0)

    fun installed(ctx: Context, pkg: String) =
        runCatching { ctx.packageManager.getPackageInfo(pkg, 0) }.isSuccess

    fun chromecastReady(ctx: Context) = installed(ctx, "com.google.android.apps.mediashell")

    const val AIRSCREEN = "com.ionitech.airscreen"

    data class Input(val id: String, val label: String)

    private fun inputs(ctx: Context, type: Int): List<Input> {
        val m = ctx.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager ?: return emptyList()
        return runCatching {
            m.tvInputList.filter { it.type == type && it.parentId == null }
                .map { Input(it.id, it.loadLabel(ctx)?.toString().orEmpty().ifEmpty { "Giriş" }) }
        }.getOrDefault(emptyList())
    }

    fun hdmiInputs(ctx: Context) = inputs(ctx, TvInputInfo.TYPE_HDMI)

    /** TV'nin yerleşik anten/kablo/uydu girişi. */
    fun tuner(ctx: Context): Input? =
        inputs(ctx, TvInputInfo.TYPE_TUNER).firstOrNull { Regex("/HW\\d+$").containsMatchIn(it.id) }

    fun inputIntent(id: String): Intent =
        Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    val model: String get() = "${Build.MANUFACTURER} ${Build.MODEL}"
    val android: String get() = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
}
