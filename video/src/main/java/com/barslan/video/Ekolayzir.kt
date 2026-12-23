package com.barslan.video

import android.media.audiofx.Equalizer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val EQ_SOFT = Color(0xFFB9BCC8)

/** Ekolayzır paneli: oynatıcının ses oturumuna bağlı; hazır ayarlar ve bant kaydırıcıları. */
@Composable
fun EqPanel(fx: Equalizer?, modifier: Modifier) {
    if (fx == null) {
        Text("Bu cihazda ekolayzır kullanılamıyor.", modifier.glass(RoundedCornerShape(24.dp)).padding(16.dp), color = Color.White, fontSize = 14.sp)
        return
    }
    val bandCount = fx.numberOfBands.toInt()
    val bands = remember(fx) {
        mutableStateListOf<Int>().apply { for (b in 0 until bandCount) add(fx.getBandLevel(b.toShort()).toInt()) }
    }
    val range = remember(fx) { fx.bandLevelRange }
    val lo = range[0].toInt()
    val hi = range[1].toInt()
    val labels = remember(fx) {
        (0 until bandCount).map { b ->
            val hz = fx.getCenterFreq(b.toShort()) / 1000
            if (hz >= 1000) "${hz / 1000}k" else "$hz"
        }
    }

    Column(modifier.glass(RoundedCornerShape(24.dp)).padding(12.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (p in 0 until fx.numberOfPresets.toInt()) {
                Text(
                    fx.getPresetName(p.toShort()),
                    Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x22FFFFFF)).clickable {
                        fx.usePreset(p.toShort())
                        for (b in 0 until bandCount) bands[b] = fx.getBandLevel(b.toShort()).toInt()
                    }.padding(horizontal = 10.dp, vertical = 5.dp),
                    color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                )
            }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            for (b in 0 until bandCount) {
                val level = bands[b]
                fun setLevel(f: Float) {
                    val v = (lo + f.coerceIn(0f, 1f) * (hi - lo)).roundToInt()
                    bands[b] = v
                    fx.setBandLevel(b.toShort(), v.toShort())
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${level / 100}", color = EQ_SOFT, fontSize = 10.sp)
                    Box(
                        Modifier.padding(vertical = 6.dp).width(30.dp).height(150.dp).clip(RoundedCornerShape(15.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .pointerInput(b) { detectTapGestures { o -> setLevel(1f - o.y / size.height) } }
                            .pointerInput(b) {
                                detectVerticalDragGestures { change, _ ->
                                    change.consume()
                                    setLevel(1f - change.position.y / size.height)
                                }
                            }
                    ) {
                        val frac = if (hi > lo) (level - lo).toFloat() / (hi - lo) else 0f
                        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(frac.coerceIn(0f, 1f)).background(Color.White.copy(alpha = 0.88f)))
                    }
                    Text(labels[b], color = EQ_SOFT, fontSize = 10.sp)
                }
            }
        }
    }
}
