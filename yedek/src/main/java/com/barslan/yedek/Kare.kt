package com.barslan.yedek

import android.content.Context
import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import java.util.concurrent.Executors

/** Karekod okuma ve çizme; telefonda, Google hizmeti olmadan. (Okuyucu Şifreler'dekiyle aynı.) */
object Kare {
    private val ipucu = mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.CHARACTER_SET to "UTF-8")
    fun coz(s: LuminanceSource): String? = listOf(s, s.invert()).firstNotNullOfOrNull { x -> runCatching { QRCodeReader().decode(BinaryBitmap(HybridBinarizer(x)), ipucu).text }.getOrNull() }
    fun ciz(t: String) = QRCodeWriter().encode(t, BarcodeFormat.QR_CODE, 600, 600).let { m -> android.graphics.Bitmap.createBitmap(IntArray(m.width * m.height) { if (m.get(it % m.width, it / m.width)) -0x1000000 else -1 }, m.width, m.height, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap() }
}

@Suppress("DEPRECATION")
@Composable
fun Tara(kapat: () -> Unit, bulundu: (String) -> Unit) {
    val son = rememberUpdatedState(bulundu); var h by remember { mutableStateOf<String?>(null) }
    BackHandler(onBack = kapat)
    Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Karekodu çerçeveye getir", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.weight(1f, false).aspectRatio(3f / 4f).clip(RoundedCornerShape(28.dp)).background(Color(0xFF1B1D22))) {
            AndroidView({ c -> TextureView(c).apply { surfaceTextureListener = Kamera(c, { h = it }) { son.value(it) } } }, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center).fillMaxWidth(0.72f).aspectRatio(1f).border(3.dp, Color.White, RoundedCornerShape(24.dp)))
        }
        h?.let { Text(it, color = Color.White) }
        TextButton(kapat) { Text("Vazgeç", color = Color.White, fontSize = 17.sp) }
    }
}

/** Arka kamera önizlemesi; kareler tek iş parçacığında çözülür. */
@Suppress("DEPRECATION")
private class Kamera(val c: Context, val hata: (String) -> Unit, val bulundu: (String) -> Unit) : TextureView.SurfaceTextureListener {
    private var k: android.hardware.Camera? = null
    private val is_ = Executors.newSingleThreadExecutor()
    @Volatile private var bitti = false
    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) {
        runCatching {
            val bilgi = android.hardware.Camera.CameraInfo()
            val no = (0 until android.hardware.Camera.getNumberOfCameras()).firstOrNull { android.hardware.Camera.getCameraInfo(it, bilgi); bilgi.facing == android.hardware.Camera.CameraInfo.CAMERA_FACING_BACK } ?: 0
            android.hardware.Camera.getCameraInfo(no, bilgi)
            val x = android.hardware.Camera.open(no); k = x
            val a = x.parameters
            val b = a.supportedPreviewSizes.filter { it.width * 3 == it.height * 4 }.ifEmpty { a.supportedPreviewSizes }.minBy { Math.abs(it.width - 1280) }
            a.setPreviewSize(b.width, b.height)
            if (android.hardware.Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE in a.supportedFocusModes) a.focusMode = android.hardware.Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
            x.parameters = a
            val don = when (c.getSystemService(android.view.WindowManager::class.java).defaultDisplay.rotation) { 1 -> 90; 2 -> 180; 3 -> 270; else -> 0 }
            x.setDisplayOrientation((bilgi.orientation - don + 360) % 360)
            x.setPreviewTexture(s)
            var son = 0L
            x.setPreviewCallback { v, _ ->
                val t = android.os.SystemClock.elapsedRealtime()
                if (bitti || v == null || t - son < 180) return@setPreviewCallback
                son = t; val d = v.copyOf()
                runCatching { is_.execute { val r = if (bitti) null else Kare.coz(PlanarYUVLuminanceSource(d, b.width, b.height, 0, 0, b.width, b.height, false)); if (r != null && !bitti) { bitti = true; android.os.Handler(android.os.Looper.getMainLooper()).post { bulundu(r) } } } }
            }
            x.startPreview()
        }.onFailure { kapat(); hata("Kamera açılamadı") }
    }
    private fun kapat() { bitti = true; k?.runCatching { setPreviewCallback(null); stopPreview() }; k?.runCatching { release() }; k = null; is_.shutdown() }
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { kapat(); return true }
    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {}
    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
}
