package com.barslan.sistem

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.display.DisplayManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaCodecList
import android.net.TrafficStats
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.os.Vibrator
import android.telephony.TelephonyManager
import android.util.DisplayMetrics
import android.view.Display
import java.io.File
import java.util.Locale
import java.util.TimeZone
import kotlin.math.atan
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

typealias Rows = List<Pair<String, String>>

private val TR = Locale("tr")
private const val CPU_ROOT = "/sys/devices/system/cpu"
const val YOK = "Telefon paylaşmıyor"

private fun evet(v: Boolean) = if (v) "Var" else "Yok"

// ---- İşlemci: çekirdek frekansları ----

/** Tek çekirdek; değerler kHz. cur 0 ise çekirdek uykuda ya da okunamıyor. */
data class Core(val id: Int, val min: Int, val max: Int, val cur: Int) {
    val frac get() = if (max > 0) (cur.toFloat() / max).coerceIn(0f, 1f) else 0f
}

private fun khz(core: Int, name: String): Int =
    runCatching { File("$CPU_ROOT/cpu$core/cpufreq/$name").readText().trim().toInt() }.getOrDefault(0)

/** Çekirdek sayısı ile en düşük ve en yüksek frekanslar değişmez; bir kez okunur. */
private val coreLimits: List<Pair<Int, Int>> by lazy {
    List(Runtime.getRuntime().availableProcessors()) { khz(it, "cpuinfo_min_freq") to khz(it, "cpuinfo_max_freq") }
}

fun readCores(): List<Core> = coreLimits.mapIndexed { i, (lo, hi) -> Core(i, lo, hi, khz(i, "scaling_cur_freq")) }

fun ghz(khz: Int): String = String.format(TR, "%.2f GHz", khz / 1_000_000.0)

fun clusterRows(cores: List<Core>): Rows =
    cores.filter { it.max > 0 }.groupBy { it.max }.toSortedMap(compareByDescending { it }).entries.mapIndexed { i, (max, list) ->
        "Küme ${i + 1} · ${list.size} çekirdek" to "${ghz(list.first().min)} – ${ghz(max)}"
    }

// ---- Anlık örnek ----

data class Net(val down: Long, val up: Long)

/** Ağ hızını iki okuma arasındaki farktan hesaplar (bayt/sn). */
class NetMeter {
    private var rx = TrafficStats.getTotalRxBytes()
    private var tx = TrafficStats.getTotalTxBytes()
    private var at = SystemClock.elapsedRealtime()
    fun next(): Net {
        val r = TrafficStats.getTotalRxBytes(); val t = TrafficStats.getTotalTxBytes(); val n = SystemClock.elapsedRealtime()
        val ms = (n - at).coerceAtLeast(1)
        val out = Net(((r - rx) * 1000 / ms).coerceAtLeast(0), ((t - tx) * 1000 / ms).coerceAtLeast(0))
        rx = r; tx = t; at = n
        return out
    }
}

fun speed(b: Long): String = when {
    b >= 1_000_000 -> String.format(TR, "%.1f MB/sn", b / 1e6)
    b >= 1000 -> "${b / 1000} KB/sn"
    else -> "$b B/sn"
}

fun sure(ms: Long): String {
    val s = ms / 1000
    val d = s / 86400
    return (if (d > 0) "$d gün " else "") + "${(s % 86400) / 3600} sa ${(s % 3600) / 60} dk"
}

/** Açılıştan beri derin uykuda geçen süre (ms). */
fun deepSleepMs(): Long = (SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()).coerceAtLeast(0)

/** 0 (serin) – 6 (kapanıyor); Android 10 öncesinde -1. */
fun thermalLevel(c: Context): Int =
    if (Build.VERSION.SDK_INT >= 29) c.getSystemService(PowerManager::class.java)?.currentThermalStatus ?: -1 else -1

fun thermalText(l: Int) = when (l) {
    0 -> "Normal"; 1 -> "Hafif ılık"; 2 -> "Ilık"; 3 -> "Sıcak"; 4 -> "Çok sıcak"; 5 -> "Kritik"; 6 -> "Kapanmak üzere"; else -> YOK
}

// ---- Ekran ----

data class Ekran(val wPx: Int, val hPx: Int, val wCm: Float, val hCm: Float, val inch: Float, val ppi: Int, val hz: Int)

fun display(c: Context): Display? = c.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)

@Suppress("DEPRECATION")
fun readScreen(c: Context): Ekran? {
    val d = display(c) ?: return null
    val m = DisplayMetrics().also { d.getRealMetrics(it) }
    if (m.xdpi <= 0f || m.ydpi <= 0f) return null
    val w = m.widthPixels / m.xdpi; val h = m.heightPixels / m.ydpi
    val inch = hypot(w, h)
    return Ekran(m.widthPixels, m.heightPixels, w * 2.54f, h * 2.54f, inch,
        (hypot(m.widthPixels.toFloat(), m.heightPixels.toFloat()) / inch).roundToInt(), d.refreshRate.roundToInt())
}

@Suppress("DEPRECATION")
fun screenRows(c: Context): Rows {
    val d = display(c) ?: return emptyList()
    val hdr = d.hdrCapabilities?.supportedHdrTypes?.map {
        when (it) {
            Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "Dolby Vision"; Display.HdrCapabilities.HDR_TYPE_HDR10 -> "HDR10"
            Display.HdrCapabilities.HDR_TYPE_HLG -> "HLG"; 4 -> "HDR10+"; else -> "Diğer"
        }
    }.orEmpty()
    val rates = d.supportedModes.map { it.refreshRate.roundToInt() }.distinct().sorted()
    return listOf(
        "Yenileme hızı" to "${d.refreshRate.roundToInt()} Hz",
        "Desteklenen hızlar" to rates.joinToString(" · ") { "$it Hz" },
        "Yoğunluk" to "${c.resources.displayMetrics.densityDpi} dpi",
        "HDR" to if (hdr.isEmpty()) "Yok" else hdr.joinToString(", "),
        "Geniş renk" to evet(d.isWideColorGamut),
    )
}

// ---- Grafik işlemci ----

/** Ekrana çizmeden küçük bir OpenGL bağlamı açıp sürücü bilgisini okur. */
private fun glInfo(): Triple<String, String, String>? = runCatching {
    val dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    val ver = IntArray(2)
    check(EGL14.eglInitialize(dpy, ver, 0, ver, 1))
    val cfg = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
    EGL14.eglChooseConfig(dpy, intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
        EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE), 0, cfg, 0, 1, n, 0)
    val ctx = EGL14.eglCreateContext(dpy, cfg[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
    val surf = EGL14.eglCreatePbufferSurface(dpy, cfg[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
    try {
        check(EGL14.eglMakeCurrent(dpy, surf, surf, ctx))
        Triple(GLES20.glGetString(GLES20.GL_RENDERER), GLES20.glGetString(GLES20.GL_VENDOR), GLES20.glGetString(GLES20.GL_VERSION))
    } finally {
        // eglTerminate çağrılmaz: aynı ekran bağlantısını arayüz çizimi de kullanıyor
        EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(dpy, surf); EGL14.eglDestroyContext(dpy, ctx)
    }
}.getOrNull()

fun gpuRows(c: Context): Rows {
    val gl = glInfo()
    val vk = c.packageManager.systemAvailableFeatures.firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }?.version
    return listOf(
        "Grafik işlemci" to (gl?.first ?: YOK),
        "Üretici" to (gl?.second ?: YOK),
        "OpenGL ES" to (gl?.third ?: YOK),
        "Vulkan" to (vk?.let { "${it shr 22}.${(it shr 12) and 0x3ff}" } ?: "Yok"),
    )
}

// ---- Kamera, ses, titreşim ----

fun cameraRows(c: Context): Rows = runCatching {
    val cm = c.getSystemService(CameraManager::class.java)
    cm.cameraIdList.map { id ->
        val ch = cm.getCameraCharacteristics(id)
        val yon = when (ch.get(CameraCharacteristics.LENS_FACING)) {
            CameraMetadata.LENS_FACING_FRONT -> "Ön kamera"; CameraMetadata.LENS_FACING_BACK -> "Arka kamera"; else -> "Harici kamera"
        }
        val px = ch.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val f = ch.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
        val a = ch.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull()
        val s = ch.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val aci = if (f != null && f > 0 && s != null)
            Math.toDegrees(2.0 * atan(sqrt(s.width * s.width + s.height * s.height) / (2.0 * f))).roundToInt() else null
        val ois = ch.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)?.contains(1) == true
        "$yon ($id)" to listOfNotNull(
            px?.let { String.format(TR, "%.1f MP", it.width.toLong() * it.height / 1e6) },
            a?.let { String.format(TR, "f/%.1f", it) }, f?.let { String.format(TR, "%.1f mm", it) },
            aci?.let { "$it° açı" }, if (ois) "OIS" else null,
            if (ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true) "flaş" else null,
        ).joinToString(" · ")
    }
}.getOrDefault(emptyList())

@Suppress("DEPRECATION")
fun audioRows(c: Context): Rows {
    val am = c.getSystemService(AudioManager::class.java)
    val out = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map {
        when (it.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Hoparlör"; AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Ahize"
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Kablolu kulaklık"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, 26 -> "Bluetooth"
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> "USB"
            AudioDeviceInfo.TYPE_HDMI -> "HDMI"; else -> null
        }
    }.filterNotNull().distinct()
    val v = c.getSystemService(Vibrator::class.java)
    val pm = c.packageManager
    return listOf(
        "Ses çıkışları" to out.joinToString(", ").ifEmpty { YOK },
        "Mikrofon sayısı" to "${am.getDevices(AudioManager.GET_DEVICES_INPUTS).count { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }}",
        "Örnekleme hızı" to (am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.let { "$it Hz" } ?: YOK),
        "Düşük gecikmeli ses" to evet(pm.hasSystemFeature(PackageManager.FEATURE_AUDIO_LOW_LATENCY)),
        "Titreşim motoru" to evet(v?.hasVibrator() == true),
        "Titreşim gücü ayarı" to evet(v?.hasAmplitudeControl() == true),
    )
}

// ---- Medya kodekleri ----

fun codecRows(): Rows {
    val adlar = linkedMapOf(
        "video/avc" to "H.264", "video/hevc" to "H.265 (HEVC)", "video/x-vnd.on2.vp9" to "VP9", "video/av01" to "AV1",
        "video/dolby-vision" to "Dolby Vision", "video/x-vnd.on2.vp8" to "VP8", "video/mp4v-es" to "MPEG-4",
        "audio/mp4a-latm" to "AAC", "audio/opus" to "Opus", "audio/flac" to "FLAC", "audio/mpeg" to "MP3",
        "audio/eac3" to "Dolby Digital Plus", "audio/ac4" to "Dolby AC-4",
    )
    val all = runCatching { MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.toList() }.getOrDefault(emptyList())
    fun hw(i: android.media.MediaCodecInfo) = if (Build.VERSION.SDK_INT >= 29) i.isHardwareAccelerated
        else !i.name.startsWith("OMX.google.") && !i.name.startsWith("c2.android.")
    return adlar.map { (mime, ad) ->
        val m = all.filter { i -> i.supportedTypes.any { it.equals(mime, true) } }
        fun tur(enc: Boolean): String? = m.filter { it.isEncoder == enc }.takeIf { it.isNotEmpty() }
            ?.let { l -> if (mime.startsWith("audio")) "var" else if (l.any(::hw)) "donanım" else "yazılım" }
        ad to (listOfNotNull(tur(false)?.let { "Çözme: $it" }, tur(true)?.let { "Kodlama: $it" }).joinToString(" · ").ifEmpty { "Yok" })
    }
}

// ---- Güvenlik ve sistem ----

private fun prop(name: String): String = runCatching {
    ProcessBuilder("getprop", name).start().inputStream.bufferedReader().use { it.readText().trim() }
}.getOrDefault("")

fun securityRows(c: Context): Rows {
    val pm = c.packageManager
    val enc = when (c.getSystemService(DevicePolicyManager::class.java)?.storageEncryptionStatus) {
        DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER -> "Açık (dosya tabanlı)"
        DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE, DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_DEFAULT_KEY -> "Açık"
        DevicePolicyManager.ENCRYPTION_STATUS_INACTIVE -> "Kapalı"
        else -> YOK
    }
    val boot = when (prop("ro.boot.verifiedbootstate")) {
        "green" -> "Doğrulandı"; "yellow" -> "Özel anahtarla doğrulandı"; "orange" -> "Önyükleyici kilidi açık"; "red" -> "Doğrulanamadı"; else -> YOK
    }
    val hwKey = if (Build.VERSION.SDK_INT >= 31) evet(pm.hasSystemFeature(PackageManager.FEATURE_HARDWARE_KEYSTORE)) else YOK
    return listOf(
        "Ekran kilidi" to if (c.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true) "Açık" else "Kapalı",
        "Depolama şifrelemesi" to enc,
        "Önyükleme durumu" to boot,
        "Donanım anahtar deposu" to hwKey,
        "StrongBox" to evet(Build.VERSION.SDK_INT >= 28 && pm.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)),
        "Parmak izi okuyucu" to evet(pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)),
        "Güvenlik yaması" to Build.VERSION.SECURITY_PATCH,
    )
}

fun localeRows(c: Context): Rows {
    val l = c.resources.configuration.locales[0]
    val tz = TimeZone.getDefault()
    val off = tz.getOffset(System.currentTimeMillis()) / 60000
    val koyu = c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    return listOf(
        "Dil" to l.getDisplayLanguage(TR), "Bölge" to l.getDisplayCountry(TR).ifEmpty { "—" },
        "Saat dilimi" to "${tz.id} (UTC${if (off < 0) "-" else "+"}${String.format(Locale.US, "%02d:%02d", Math.abs(off) / 60, Math.abs(off) % 60)})",
        "Saat biçimi" to if (android.text.format.DateFormat.is24HourFormat(c)) "24 saat" else "12 saat",
        "Görünüm" to if (koyu) "Koyu" else "Açık",
    )
}

@Suppress("DEPRECATION")
fun simRows(c: Context): Rows = runCatching {
    val tm = c.getSystemService(TelephonyManager::class.java)
    val sim = when (tm.simState) {
        TelephonyManager.SIM_STATE_READY -> "Hazır"; TelephonyManager.SIM_STATE_ABSENT -> "Takılı değil"
        TelephonyManager.SIM_STATE_PIN_REQUIRED -> "PIN bekliyor"; TelephonyManager.SIM_STATE_PUK_REQUIRED -> "PUK bekliyor"; else -> "Bilinmiyor"
    }
    listOf(
        "SIM durumu" to sim, "SIM operatörü" to tm.simOperatorName.ifEmpty { "—" },
        "Bağlı şebeke" to tm.networkOperatorName.ifEmpty { "—" }, "Ülke" to tm.networkCountryIso.uppercase(Locale.US).ifEmpty { "—" },
        "Dolaşım" to if (tm.isNetworkRoaming) "Açık" else "Kapalı", "SIM yuvası" to "${tm.phoneCount}",
    )
}.getOrDefault(emptyList())
