package com.barslan.galeri

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Widget eklenirken ya da uzun basıp yeniden ayarlanırken açılan kaynak seçimi. */
class WidgetSetup : ComponentActivity() {
    private var id = AppWidgetManager.INVALID_APPWIDGET_ID

    private val picker = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        if (uris.isEmpty()) return@registerForActivityResult
        uris.forEach { runCatching { contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        widgetPrefs(this).edit().putString("w$id", uris.take(10).joinToString("\n")).apply()
        Toast.makeText(this, "${uris.size} fotoğraf eklendi", Toast.LENGTH_SHORT).show()
        done("picked")
    }

    private fun done(source: String) {
        widgetPrefs(this).edit().putString("src_$id", source).apply()
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider
        if (provider != null) sendBroadcast(
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setComponent(provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id))
        )
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val current = widgetPrefs(this).getString("src_$id", null)
        val slideshow = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider?.className?.contains("Picked") == true
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Setup(current, slideshow,
                    onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onSource = ::done,
                    onCancel = { finish() })
            }
        }
    }
}

private val permissions = if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

@Composable
private fun Setup(current: String?, slideshow: Boolean, onPick: () -> Unit, onSource: (String) -> Unit, onCancel: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var granted by remember { mutableStateOf(canReadPhotos(context)) }
    var albums by remember { mutableStateOf<List<Triple<Long, String, Int>>?>(null) }
    var showAlbums by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = canReadPhotos(context) }
    LaunchedEffect(showAlbums, granted) {
        if (showAlbums && granted && albums == null) albums = withContext(Dispatchers.IO) {
            loadMedia(context).filter { !it.video && !it.trashed }.groupBy { it.albumId }
                .map { (k, v) -> Triple(k, v.first().album, v.size) }.sortedByDescending { it.third }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onCancel), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Color(0xFF17171C)).clickable(enabled = false) {}
                .navigationBarsPadding().padding(20.dp)
        ) {
            Text("Widget'ta ne görünsün?", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Sonradan değiştirmek için widget'a uzun bas → ayarla", fontSize = 13.sp, color = Color(0xFF9C9CA6))
            Spacer(Modifier.height(14.dp))
            if (showAlbums) {
                if (!granted) {
                    Button(onClick = { ask.launch(permissions) }) { Text("Albümleri görmek için izin ver") }
                } else if (albums == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(albums!!) { (key, name, count) ->
                        Option(Line.FOLDER, name, "$count fotoğraf", false) { onSource("album:$key") }
                    }
                }
                TextButton(onClick = { showAlbums = false }) { Text("‹ Geri") }
                return@Column
            }
            Option(Line.SPARKLE, "Öne çıkanlar", "Otomatik; favorilerinden ya da galeriden seçer", current == null || current == "featured" || current == "random") { onSource("featured") }
            Option(Line.PHOTO, "Kendi fotoğraflarımı seç", "En fazla 10 fotoğraf; widget sırayla bunları gösterir", current == "picked", onPick)
            Option(Line.FOLDER, "Bir albümden", "Seçtiğin albümden fotoğraflar", current?.startsWith("album:") == true) { showAlbums = true }
            Option(Line.HEART, "Favorilerden", "Favori fotoğrafların", current == "fav") { onSource("fav") }
            Option(Line.CALENDAR, "Geçmişte bugün", "Önceki yıllarda bu gün çektiklerin", current == "memory") { onSource("memory") }
            TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) { Text("Vazgeç") }
        }
    }
}

@Composable
private fun Option(icon: Line, title: String, subtitle: String, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp))
            .background(if (active) Color(0xFF2A3350) else Color(0xFF222229)).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LineIcon(icon, Color.White, 26.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFF9C9CA6), fontSize = 13.sp)
        }
        if (active) Text("✓", color = Color(0xFF7FA2FF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
