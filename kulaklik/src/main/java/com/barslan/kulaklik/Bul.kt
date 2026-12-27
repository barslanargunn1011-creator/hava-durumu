package com.barslan.kulaklik

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

/**
 * Kaybolan kulaklığı ses çaldırarak bulur. Ses yalnızca Bluetooth kulaklığa gider: bağlantı koparsa
 * telefonun hoparlörüne geçmeden durur. Ses kısık başlar, 6 saniyede yükselir; bir dakika sonra kendiliğinden susar.
 */
class Cal(private val c: Context, private val s: Saved, private val bitti: (String?) -> Unit) {
    /** 0 ikisi, 1 yalnız sol, 2 yalnız sağ. */
    @Volatile var taraf = 0
    @Volatile private var surer = true
    private val ana = Handler(Looper.getMainLooper())

    private fun bluetooth(d: AudioDeviceInfo?) = d != null && (d.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
        (Build.VERSION.SDK_INT >= 31 && d.type == AudioDeviceInfo.TYPE_BLE_HEADSET))

    private fun cikis(am: AudioManager): AudioDeviceInfo? {
        val l = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { bluetooth(it) }
        return l.firstOrNull { Build.VERSION.SDK_INT >= 28 && it.address.equals(s.address, true) } ?: l.firstOrNull { it.productName?.toString().equals(s.name, true) } ?: l.singleOrNull()
    }

    fun basla() { thread(name = "kulaklik-bul") {
        val am = c.getSystemService(AudioManager::class.java)
        val hedef = cikis(am)
        if (hedef == null) { bildir("Kulaklık bağlı değil. Kutunun dışında, şarjlı ve yakında olmalı."); return@thread }
        val hiz = 44100
        val eskiSes = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        var hata: String? = null
        var t: AudioTrack? = null
        try {
            val en = AudioTrack.getMinBufferSize(hiz, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            t = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(hiz).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(maxOf(en, hiz / 5 * 4)).setTransferMode(AudioTrack.MODE_STREAM).build()
            if (!t.setPreferredDevice(hedef)) throw IllegalStateException()
            t.setVolume(0f); t.play()
            val parca = ShortArray(hiz / 20 * 2); var n = 0L; var faz = 0.0; var acik = false
            while (surer && n < hiz * 60L) {
                // Yönlendirme ilk parçalardan sonra belli olur; kulaklığa gittiği görülmeden ses açılmaz
                val yol = t.routedDevice
                if (acik && !bluetooth(yol)) { hata = "Kulaklığın bağlantısı koptu."; break }
                if (!acik && bluetooth(yol)) { acik = true; n = 0; t.setVolume(1f); am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0) }
                if (!acik && n > hiz * 4L) { hata = "Ses kulaklığa yönlendirilemedi. Kulaklığı kutudan çıkarıp yeniden dene."; break }
                val guc = 0.06 + 0.88 * minOf(1.0, n / (hiz * 6.0))
                for (i in 0 until parca.size / 2) {
                    // Küçük hoparlörün en gür çıktığı aralıkta, yeri kolay seçilen kesik ve kayan ses
                    val z = (n + i) % (hiz * 9 / 10) / hiz.toDouble()
                    val calar = z < 0.16 || (z in 0.22..0.38) || (z in 0.44..0.60)
                    faz += 2 * PI * (2300 + 1100 * ((z % 0.22) / 0.16)) / hiz
                    val v = if (calar && acik) (sin(faz) * guc * 32000).toInt().toShort() else 0
                    parca[i * 2] = if (taraf == 2) 0 else v; parca[i * 2 + 1] = if (taraf == 1) 0 else v
                }
                if (t.write(parca, 0, parca.size) < 0) { hata = "Ses çalınamadı."; break }
                n += parca.size / 2
            }
        } catch (e: Exception) { hata = "Ses çalınamadı." } finally {
            runCatching { t?.setVolume(0f); t?.pause(); t?.flush(); t?.release() }
            runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, eskiSes, 0) }
        }
        bildir(hata)
    } }

    fun dur() { surer = false }
    private fun bildir(h: String?) = ana.post { bitti(h) }
}

@Composable
fun BulPenceresi(s: Saved, kapat: () -> Unit) {
    val c = LocalContext.current
    var cal by remember { mutableStateOf<Cal?>(null) }
    var taraf by remember { mutableIntStateOf(0) }
    var hata by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { cal?.dur() } }
    AlertDialog(
        onDismissRequest = kapat,
        title = { Text(if (cal != null) "Çalıyor…" else "Kulaklığı bul") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Kulaklık kulağındaysa çıkar: ses en yüksek seviyeye kadar çıkar.", color = Color(0xFFFFB454), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(hata ?: if (cal != null) "Sessiz bir yerde dinle, yavaşça dolaş. Ses bir dakika sonra kendiliğinden durur." else "Kulaklık kutunun dışında, şarjlı ve telefona bağlı olmalı. Kutudayken ses çıkmaz.", fontSize = 14.sp)
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("İkisi", "Sol", "Sağ").forEachIndexed { i, ad -> Chip(ad, taraf == i) { taraf = i; cal?.taraf = i } }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val simdi = cal
                if (simdi != null) simdi.dur() else { hata = null; cal = Cal(c.applicationContext, s) { h -> cal = null; hata = h }.also { it.taraf = taraf; it.basla() } }
            }) { Text(if (cal != null) "Durdur" else "Ses çal", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = kapat) { Text("Kapat") } },
    )
}
