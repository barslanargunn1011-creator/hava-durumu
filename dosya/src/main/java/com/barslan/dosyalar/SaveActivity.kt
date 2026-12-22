package com.barslan.dosyalar

import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File

private val SAVE_BG = Color(0xFF0D0D10)
private val SAVE_CARD = Color(0xFF1D1D22)
private val SAVE_MUTED = Color(0xFF9C9CA6)
private val SAVE_ACCENT = Color(0xFF8FA8FF)

/**
 * "Kaydet / Dışa aktar" isteklerini karşılar (ACTION_CREATE_DOCUMENT). Brave ve Google şifre
 * dışa aktarımı böyle bir dosya ister; telefonda sistem dosya kaydedicisi yoksa bu ekran açılır.
 * Kullanıcı klasör seçer, dosya oluşturulur ve uygulamaya yazma izniyle geri verilir.
 */
class SaveActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val title = intent?.getStringExtra(Intent.EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "dosya"
        val mime = intent?.type ?: "application/octet-stream"
        if (!Environment.isExternalStorageManager()) {
            Toast.makeText(this, "Önce Dosya Yöneticisi'ni açıp tüm dosyalara erişim izni ver.", Toast.LENGTH_LONG).show()
            setResult(RESULT_CANCELED)
            finish()
            return
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = SAVE_ACCENT, surface = SAVE_CARD)) {
                Box(Modifier.fillMaxSize().background(SAVE_BG).safeDrawingPadding()) {
                    SavePicker(
                        title = title,
                        onCancel = { setResult(RESULT_CANCELED); finish() },
                    ) { dir, name ->
                        val target = freeName(dir, name)
                        runCatching { target.parentFile?.mkdirs(); target.createNewFile() }
                        val uri = FileProvider.getUriForFile(this@SaveActivity, "com.barslan.dosyalar.files", target)
                        setResult(
                            RESULT_OK,
                            Intent().setDataAndType(uri, mime)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                        )
                        finish()
                    }
                }
            }
        }
    }
}

@Composable
private fun SavePicker(title: String, onCancel: () -> Unit, onSave: (File, String) -> Unit) {
    val root = remember { Environment.getExternalStorageDirectory() }
    var dir by remember { mutableStateOf(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)) }
    var name by remember { mutableStateOf(title) }
    BackHandler(onBack = onCancel)
    val folders = remember(dir) {
        dir.listFiles().orEmpty()
            .filter { it.isDirectory && !it.name.startsWith(".") && it.name != "Android" }
            .sortedBy { it.name.lowercase() }
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Nereye kaydedilsin?", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(
            dir.path.removePrefix(root.path).ifEmpty { "/" },
            fontSize = 13.sp, color = SAVE_MUTED, modifier = Modifier.padding(vertical = 4.dp)
        )
        if (dir != root) {
            TextButton(onClick = { dir = dir.parentFile ?: root }) { Text("‹ Üst klasör", color = SAVE_ACCENT) }
        }
        LazyColumn(Modifier.weight(1f)) {
            items(folders) { f ->
                Text(
                    f.name,
                    Modifier.fillMaxWidth().clickable { dir = f }.padding(horizontal = 12.dp, vertical = 14.dp),
                    color = Color.White, fontSize = 16.sp
                )
            }
            if (folders.isEmpty()) {
                item { Text("Bu klasörde alt klasör yok.", color = SAVE_MUTED, modifier = Modifier.padding(12.dp)) }
            }
        }
        OutlinedTextField(
            value = name, onValueChange = { name = it }, singleLine = true,
            label = { Text("Dosya adı") }, modifier = Modifier.fillMaxWidth()
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) { Text("Vazgeç", color = SAVE_MUTED) }
            Button(
                enabled = name.isNotBlank() && '/' !in name,
                onClick = { onSave(dir, name.trim()) }
            ) { Text("Buraya kaydet") }
        }
    }
}
