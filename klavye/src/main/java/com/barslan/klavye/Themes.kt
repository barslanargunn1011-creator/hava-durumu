package com.barslan.klavye

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/** Klavye renkleri. [bg] zemin (düz renk, gradyan); [image] kendi fotoğrafın zeminde. */
data class Pal(
    val card: Color, val key: Color, val keySpecial: Color, val keyPressed: Color, val ink: Color, val muted: Color,
    val accent: Color, val onAccent: Color, val popup: Color, val dark: Boolean,
    val bg: Brush = SolidColor(card), val image: Boolean = false
)

const val THEME_PHOTO = 16

/** Gboard'daki gibi tema grupları. */
val THEME_GROUPS: List<Pair<String, List<Pair<Int, String>>>> = listOf(
    "Varsayılan" to listOf(0 to "Sistem", 4 to "Renkli açık", 5 to "Renkli koyu", 1 to "Açık", 2 to "Koyu", 3 to "Siyah"),
    "Renkler" to listOf(6 to "Mavi", 7 to "Yeşil", 8 to "Mor", 9 to "Pembe", 10 to "Turuncu", 11 to "Kırmızı", 12 to "Lacivert", 13 to "Gri"),
    "Gradyanlar" to listOf(20 to "Gün batımı", 21 to "Okyanus", 22 to "Orman", 23 to "Gece", 24 to "Kuzey ışığı", 25 to "Şeftali"),
    "Fotoğraf" to listOf(THEME_PHOTO to "Kendi fotoğrafım")
)

fun themeName(id: Int) = THEME_GROUPS.flatMap { it.second }.firstOrNull { it.first == id }?.second ?: "Sistem"

private val COLORED = mapOf(
    6 to (Color(0xFF1A73E8) to Color(0xFF1A73E8)), 7 to (Color(0xFF188038) to Color(0xFF188038)), 8 to (Color(0xFF7B3FE4) to Color(0xFF7B3FE4)),
    9 to (Color(0xFFE8457A) to Color(0xFFE8457A)), 10 to (Color(0xFFE8710A) to Color(0xFFE8710A)), 11 to (Color(0xFFD93025) to Color(0xFFD93025)),
    12 to (Color(0xFF1F2A44) to Color(0xFF1F2A44)), 13 to (Color(0xFF5F6368) to Color(0xFF5F6368)),
    20 to (Color(0xFFFF7E5F) to Color(0xFFFEB47B)), 21 to (Color(0xFF2193B0) to Color(0xFF6DD5ED)), 22 to (Color(0xFF134E5E) to Color(0xFF71B280)),
    23 to (Color(0xFF0F2027) to Color(0xFF2C5364)), 24 to (Color(0xFF5B247A) to Color(0xFF1BCEDF)), 25 to (Color(0xFFED4264) to Color(0xFFFFB88C))
)

private fun colored(a: Color, b: Color) = Pal(
    card = a, key = Color(0x38FFFFFF), keySpecial = Color(0x1FFFFFFF), keyPressed = Color(0x70FFFFFF),
    ink = Color.White, muted = Color(0xE0FFFFFF), accent = Color.White, onAccent = lerp(a, Color.Black, 0.25f),
    popup = lerp(a, Color.Black, 0.35f), dark = true, bg = if (a == b) SolidColor(a) else Brush.verticalGradient(listOf(a, b))
)

private fun classic(dark: Boolean) = if (dark) Pal(
    card = Color(0xFF202124), key = Color(0xFF3C4043), keySpecial = Color(0xFF2D2F33), keyPressed = Color(0xFF5F6368),
    ink = Color(0xFFE8EAED), muted = Color(0xFF9AA0A6), accent = Color(0xFF8AB4F8), onAccent = Color(0xFF0F1B33), popup = Color(0xFF4A4D52), dark = true
) else Pal(
    card = Color(0xFFE8EAED), key = Color.White, keySpecial = Color(0xFFCCCFD4), keyPressed = Color(0xFFBDC1C6),
    ink = Color(0xFF202124), muted = Color(0xFF5F6368), accent = Color(0xFF1A73E8), onAccent = Color.White, popup = Color.White, dark = false
)

private val BLACK = Pal(
    card = Color.Black, key = Color(0xFF1C1C1E), keySpecial = Color(0xFF121214), keyPressed = Color(0xFF3A3A3C),
    ink = Color.White, muted = Color(0xFFA0A0A5), accent = Color(0xFF8AB4F8), onAccent = Color(0xFF0F1B33), popup = Color(0xFF2C2C2E), dark = true
)

private val PHOTO = Pal(
    card = Color(0xFF111111), key = Color(0x40FFFFFF), keySpecial = Color(0x29FFFFFF), keyPressed = Color(0x73FFFFFF),
    ink = Color.White, muted = Color(0xEBFFFFFF), accent = Color.White, onAccent = Color(0xFF111111), popup = Color(0xFF3A3A3A), dark = true,
    bg = SolidColor(Color(0xFF111111)), image = true
)

/** Android 12+ duvar kâğıdı renkleri (Material You). */
private fun dynamic(context: Context, dark: Boolean): Pal? {
    if (Build.VERSION.SDK_INT < 31) return null
    return runCatching {
        val r = android.R.color::class.java
        fun sys(name: String) = Color(context.getColor(r.getField(name).getInt(null)))
        if (dark) Pal(
            card = sys("system_neutral1_900"), key = sys("system_neutral1_800"), keySpecial = sys("system_neutral2_700"),
            keyPressed = sys("system_neutral1_600"), ink = sys("system_neutral1_50"), muted = sys("system_neutral2_300"),
            accent = sys("system_accent1_200"), onAccent = sys("system_accent1_800"), popup = sys("system_neutral1_700"), dark = true
        ) else Pal(
            card = sys("system_neutral2_100"), key = sys("system_neutral1_10"), keySpecial = sys("system_accent2_100"),
            keyPressed = sys("system_neutral2_300"), ink = sys("system_neutral1_900"), muted = sys("system_neutral2_600"),
            accent = sys("system_accent1_600"), onAccent = Color.White, popup = sys("system_neutral1_10"), dark = false
        )
    }.getOrNull()
}

fun palette(context: Context, theme: Int, systemDark: Boolean, borders: Boolean = true): Pal {
    val base = when (theme) {
        0 -> dynamic(context, systemDark) ?: classic(systemDark)
        4 -> dynamic(context, false) ?: classic(false)
        5 -> dynamic(context, true) ?: classic(true)
        1 -> classic(false)
        2 -> classic(true)
        3 -> BLACK
        THEME_PHOTO -> PHOTO
        else -> COLORED[theme]?.let { colored(it.first, it.second) } ?: classic(systemDark)
    }
    return if (borders) base else base.copy(key = Color.Transparent, keySpecial = Color.Transparent)
}

fun themePhoto(context: Context): File = File(context.filesDir, "tema.jpg")

fun loadThemePhoto(context: Context, sample: Int = 2): ImageBitmap? {
    val f = themePhoto(context)
    if (!f.exists()) return null
    return runCatching { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap() }.getOrNull()
}

/** Tema önizlemesi: zemin + üç küçük tuş + vurgulu Enter. */
@Composable
fun ThemeSwatch(p: Pal, name: String, selected: Boolean, label: Color, accent: Color, photo: ImageBitmap?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1.25f).clip(RoundedCornerShape(10.dp)).background(p.bg)
                .then(if (selected) Modifier.border(2.5.dp, accent, RoundedCornerShape(10.dp)) else Modifier.border(1.dp, Color(0x22000000), RoundedCornerShape(10.dp)))
        ) {
            if (p.image) {
                if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Text("🖼", Modifier.align(Alignment.Center), fontSize = 22.sp)
                Box(Modifier.fillMaxSize().background(Color(0x55000000)))
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(4) { Box(Modifier.size(9.dp, 8.dp).clip(RoundedCornerShape(2.dp)).background(p.key.takeIf { it.alpha > 0f } ?: p.ink.copy(alpha = 0.25f))) } }
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.size(25.dp, 8.dp).clip(RoundedCornerShape(2.dp)).background(p.key.takeIf { it.alpha > 0f } ?: p.ink.copy(alpha = 0.25f)))
                    Box(Modifier.size(9.dp, 8.dp).clip(RoundedCornerShape(2.dp)).background(p.accent))
                }
            }
        }
        Text(name, Modifier.padding(top = 3.dp), color = label, fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center)
    }
}
