package com.barslan.galeri

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// =====================================================================
// Yumuşak ışıklı cam görünümü: yarı saydam katman, üstten vuran ışık,
// ince parlak kenar ve yumuşak gölge. Alttaki fotoğraflar arkadan görünür.
// =====================================================================

fun Modifier.glass(shape: Shape = RoundedCornerShape(28.dp), strong: Boolean = false, elevation: Dp = 14.dp): Modifier = this
    .shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.6f))
    .clip(shape)
    .background(Color(if (strong) 0xD91B1B21 else 0xB31B1B21))
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.02f))))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.08f))), shape)

/** Cam düğme: yuvarlak, içinde ikon. */
@Composable
fun GlassCircle(size: Dp = 44.dp, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.size(size).glass(CircleShape, elevation = 6.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) { content() }
}

/** Cam hap düğme (seçenek çipi). */
@Composable
fun GlassChip(text: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Text(
        text,
        (if (on) Modifier.shadow(6.dp, shape).clip(shape).background(Color.White) else Modifier.glass(shape, elevation = 4.dp))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        color = if (on) Color.Black else Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
    )
}

// =====================================================================
// Ana görünüm tercihleri: ızgara sütun sayısı, sıralama, gün başlıkları
// =====================================================================

object ViewPrefs {
    var columns by mutableIntStateOf(4)
    var sort by mutableIntStateOf(0) // 0 en yeni, 1 en eski, 2 ada göre, 3 boyuta göre
    var days by mutableStateOf(true)
    var rounded by mutableStateOf(true)
    private var loaded = false

    fun load(c: Context) {
        if (loaded) return
        val p = c.getSharedPreferences("gorunum", Context.MODE_PRIVATE)
        columns = p.getInt("columns", 4); sort = p.getInt("sort", 0); days = p.getBoolean("days", true); rounded = p.getBoolean("rounded", true)
        loaded = true
    }

    fun save(c: Context) = c.getSharedPreferences("gorunum", Context.MODE_PRIVATE).edit()
        .putInt("columns", columns).putInt("sort", sort).putBoolean("days", days).putBoolean("rounded", rounded).apply()

    fun sorted(list: List<Media>): List<Media> = when (sort) {
        1 -> list.sortedBy { it.date }
        2 -> list.sortedBy { it.name.lowercase() }
        3 -> list.sortedByDescending { it.size }
        else -> list.sortedByDescending { it.date }
    }
}

val SORT_NAMES = listOf("En yeni", "En eski", "Ada göre", "Boyuta göre")
