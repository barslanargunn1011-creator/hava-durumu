package com.barslan.muzik

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Ekolayzır bant ayarları, millibel cinsinden (-1500..1500). Servis oynatıcıya uygular. */
object Eq {
    const val BANDS = 5
    val LABELS = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")
    private const val PREFS = "ekolayzir"

    fun load(c: Context): IntArray {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return IntArray(BANDS) { p.getInt("b$it", 0) }
    }

    fun save(c: Context, levels: IntArray) {
        val e = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        levels.forEachIndexed { i, v -> e.putInt("b$i", v) }
        e.apply()
    }
}

/** Beş bantlı ekolayzır paneli. Her değişiklik kaydedilir ve çalan parçaya hemen uygulanır. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val levels = remember { Eq.load(context).map { it / 100f }.toMutableStateList() }

    fun push() {
        Eq.save(context, IntArray(Eq.BANDS) { (levels[it] * 100).roundToInt() })
        Player.send(context, MusicService.EQ)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF1B1B22), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Ekolayzır", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Bazı cihazlarda bant sayısı farklı olabilir; ilk beş bant kullanılır.", color = Color(0xFFAAAAAA), fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Eq.LABELS.forEachIndexed { i, label ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.width(72.dp), fontSize = 13.sp)
                    Slider(
                        value = levels[i],
                        onValueChange = { levels[i] = it; push() },
                        valueRange = -15f..15f,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${levels[i].roundToInt()} dB", Modifier.width(56.dp), fontSize = 12.sp)
                }
            }
            TextButton(onClick = { for (i in levels.indices) levels[i] = 0f; push() }) { Text("Sıfırla") }
            Spacer(Modifier.height(24.dp))
        }
    }
}
