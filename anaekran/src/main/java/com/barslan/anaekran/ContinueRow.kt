// Bu dosya Matinee (github.com/Jarvis322/matinee, MIT, © 2026 Yiğit Can Polat) "Continue watching" satırından uyarlandı. Lisans: anaekran/LICENSE-Matinee.txt
package com.barslan.anaekran

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val ITEM_HEIGHT = 144.dp
private val EXPANDED_WIDTH = 440.dp
private val ORB_WIDTH = 96.dp
private val ORB_SIZE = 72.dp
private const val ALMOST_DONE_MINUTES = 5

/**
 * What each app last played. The selected item opens into a wide card with its TMDB backdrop, title, progress and
 * time left; the others wait beside it as round covers ringed by their progress. Focus moves the selection along.
 */
@Composable
internal fun ContinueRow(
    items: List<LastPlayed>,
    selectedKey: String?,
    labelOf: (LastPlayed) -> String,
    colorOf: (LastPlayed) -> Color,
    tmdb: TmdbArtwork,
    tmdbEnabled: Boolean,
    onFocus: (LastPlayed) -> Unit,
    onOpen: (LastPlayed) -> Unit,
) {
    val selectedIndex = items.indexOfFirst { it.packageName == selectedKey }.takeIf { it >= 0 } ?: 0
    LazyRow(
        modifier = Modifier.fillMaxWidth().height(ITEM_HEIGHT + 8.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(items, key = { _, entry -> entry.packageName }) { index, entry ->
            ContinueTile(
                entry = entry,
                label = labelOf(entry),
                expanded = index == selectedIndex,
                accent = colorOf(entry),
                tmdb = tmdb,
                tmdbEnabled = tmdbEnabled,
                onFocus = { onFocus(entry) },
                onOpen = { onOpen(entry) },
            )
        }
    }
}

@Composable
private fun ContinueTile(
    entry: LastPlayed,
    label: String,
    expanded: Boolean,
    accent: Color,
    tmdb: TmdbArtwork,
    tmdbEnabled: Boolean,
    onFocus: () -> Unit,
    onOpen: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val width by animateDpAsState(
        targetValue = if (expanded) EXPANDED_WIDTH else ORB_WIDTH,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "continueWidth",
    )
    Box(
        Modifier
            .width(width)
            .height(ITEM_HEIGHT)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOpen),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (expanded) {
            ExpandedCard(entry, label, accent, focused, tmdb, tmdbEnabled)
        } else {
            Orb(entry, accent)
        }
    }
}

@Composable
private fun ExpandedCard(
    entry: LastPlayed,
    label: String,
    accent: Color,
    focused: Boolean,
    tmdb: TmdbArtwork,
    tmdbEnabled: Boolean,
) {
    val shape = RoundedCornerShape(22.dp)
    val minutes = remainingMinutes(entry)
    Box(
        Modifier
            .requiredWidth(EXPANDED_WIDTH)
            .fillMaxSize()
            .clip(shape)
            .background(Brush.linearGradient(listOf(lerp(accent, Color.Black, 0.45f), lerp(accent, Color.Black, 0.8f))))
            .border(if (focused) 2.dp else 1.dp, Color.White.copy(alpha = if (focused) 0.92f else 0.16f), shape),
    ) {
        ContinuePicture(entry, tmdb, tmdbEnabled, Modifier.fillMaxSize())
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.82f), Color.Black.copy(alpha = 0.15f)))),
        )
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(horizontal = 20.dp)) {
            Text(
                entry.title,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(entry.subtitle, label).joinToString(" · "),
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(12.dp))
            entry.progress?.let { progress ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressLine(progress, Modifier.weight(1f))
                    minutes?.let {
                        Text(
                            if (it <= ALMOST_DONE_MINUTES) "Neredeyse bitti · $it dk" else "$it dk kaldı",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            Text(
                "Devam et",
                color = Color.Black,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    }
}

/** A waiting item: its cover in a circle ringed by how much has been watched, and its title. */
@Composable
private fun Orb(entry: LastPlayed, accent: Color) {
    Column(Modifier.requiredWidth(ORB_WIDTH), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(ORB_SIZE)) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 3.dp.toPx()
                val inset = stroke / 2
                val arc = Size(size.width - stroke, size.height - stroke)
                drawArc(Color.White.copy(alpha = 0.14f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                entry.progress?.let {
                    drawArc(lerp(accent, Color.White, 0.2f), -90f, 360f * it, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(ORB_SIZE - 10.dp)
                    .clip(CircleShape)
                    .background(lerp(accent, Color.Black, 0.5f)),
            ) {
                if (entry.artworkPath != null) {
                    ArtworkImage(entry.artworkPath, Modifier.fillMaxSize())
                } else {
                    AppIcon(entry.packageName, Modifier.fillMaxSize(), onColor = {})
                }
            }
        }
        Text(
            entry.title,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp).fillMaxWidth(),
        )
    }
}

/** TMDB's wide picture when there is one, otherwise the app's own cover. */
@Composable
private fun ContinuePicture(entry: LastPlayed, tmdb: TmdbArtwork, tmdbEnabled: Boolean, modifier: Modifier) {
    val backdrop by produceState<ImageBitmap?>(initialValue = null, entry.title, entry.subtitle, tmdbEnabled) {
        value = if (tmdbEnabled) {
            withContext(Dispatchers.IO) {
                tmdb.backdrop(entry)?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }
            }
        } else {
            null
        }
    }
    val image = backdrop
    if (image != null) {
        Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        ArtworkImage(entry.artworkPath, modifier)
    }
}

/** A slim track with the watched part in white. */
@Composable
private fun ProgressLine(progress: Float, modifier: Modifier) {
    Canvas(modifier.height(10.dp)) {
        val track = 4.dp.toPx()
        val y = size.height / 2
        drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(0f, y - track / 2), Size(size.width, track), CornerRadius(track / 2))
        drawRoundRect(Color.White, Offset(0f, y - track / 2), Size(size.width * progress, track), CornerRadius(track / 2))
    }
}

private fun remainingMinutes(entry: LastPlayed): Int? {
    if (entry.durationMs <= 0 || entry.positionMs < 0) return null
    return ((entry.durationMs - entry.positionMs) / 60_000).toInt().takeIf { it >= 1 }
}

/** TMDB okuma belirtecini kullanıcının kendisinin yapıştırdığı küçük pencere. */
@Composable
internal fun TmdbKeyPicker(onSave: (String) -> Unit, onClose: () -> Unit) {
    var key by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .width(680.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(Color(0xE6151A2E))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(32.dp),
        ) {
            Text("Arka plan görselleri", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(10.dp))
            Text(
                "themoviedb.org hesabında Ayarlar → API bölümündeki \"API Okuma Erişim Belirteci\" değerini yapıştırın. Değer yalnızca bu TV'de saklanır.",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 15.sp,
            )
            Spacer(Modifier.height(20.dp))
            BasicTextField(
                value = key,
                onValueChange = { key = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 18.sp),
                cursorBrush = SolidColor(Color(0xFFFFB86B)),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .glass(RoundedCornerShape(16.dp), alpha = 0.08f)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                decorationBox = { inner ->
                    if (key.isEmpty()) {
                        Text("Belirteci buraya yapıştırın", color = Color.White.copy(alpha = 0.4f), fontSize = 18.sp)
                    }
                    inner()
                },
            )
            Spacer(Modifier.height(20.dp))
            val shape = RoundedCornerShape(50)
            Text(
                "Kaydet",
                color = Color.Black,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(shape)
                    .background(Color.White)
                    .tvFocusable(shape, onClick = { onSave(key.trim()) })
                    .padding(horizontal = 26.dp, vertical = 12.dp),
            )
        }
    }
}
