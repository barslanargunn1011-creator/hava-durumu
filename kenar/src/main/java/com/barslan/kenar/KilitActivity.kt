package com.barslan.kenar

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ekran kapalıyken gelen bildirim: siyah ekran, saat, bildirim ve kenarda ışık. Süre dolunca kapanır. */
class KilitActivity : ComponentActivity() {
    private var gelen by mutableStateOf<Intent?>(null)
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); gelen = intent }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gelen = intent
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
        val tr = Locale("tr", "TR")
        setContent {
            val i = gelen ?: return@setContent
            LaunchedEffect(i) { delay(Ayar.sure(this@KilitActivity) * 1000L); finish() }
            val simge = remember(i) { runCatching { packageManager.getApplicationIcon(i.getStringExtra("pkg")!!).toBitmap(144, 144).asImageBitmap() }.getOrNull() }
            val d = remember(i) { Date() }
            Box(Modifier.fillMaxSize().background(Color.Black).clickable(remember { MutableInteractionSource() }, null) { finish() }) {
                key(i) { AndroidView({ IsikView(it, i.getIntExtra("renk", RENKLER[0])) }, Modifier.fillMaxSize()) }
                Column(Modifier.fillMaxSize().padding(horizontal = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.weight(0.5f))
                    Text(SimpleDateFormat("HH:mm", tr).format(d), color = Color.White, fontSize = 78.sp, lineHeight = 84.sp, fontWeight = FontWeight.Light, maxLines = 1)
                    Text(SimpleDateFormat("d MMMM EEEE", tr).format(d), color = Color(0xFFB9C3CF), fontSize = 18.sp)
                    Spacer(Modifier.weight(0.4f))
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(0x21FFFFFF)).border(1.dp, Color(0x38FFFFFF), RoundedCornerShape(28.dp)).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        simge?.let { Image(it, null, Modifier.size(50.dp).clip(RoundedCornerShape(15.dp))) }
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(i.getStringExtra("baslik").orEmpty(), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            i.getStringExtra("metin").orEmpty().let { if (it.isNotBlank()) Text(it, color = Color(0xFFC5CED9), fontSize = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
