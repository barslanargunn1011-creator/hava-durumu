package com.barslan.belge

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.core.content.FileProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val BELGE_BG = Color(0xFF202124)
private val BELGE_CARD = Color(0xFF303134)
private val BELGE_ACCENT = Color(0xFF8AB4F8)
private val BELGE_MUTED = Color(0xFF9AA0A6)

/**
 * Belge Görüntüleyici: diğer uygulamalar PDF, Word, Excel, PowerPoint ya da metin dosyasını
 * "şununla aç" dediğinde bu uygulama listelenir. Uygulama simgesinden de dosya seçilebilir.
 */
class ViewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // PDF metni çıkarmak (arama, özet) için PDFBox'ın yazı tiplerini bir kez yükler.
        PDFBoxResourceLoader.init(applicationContext)
        val start = intent?.data
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = BELGE_ACCENT, surface = BELGE_CARD)) {
                Box(Modifier.fillMaxSize().background(BELGE_BG).safeDrawingPadding()) {
                    Viewer(start) { finish() }
                }
            }
        }
    }
}

/** Açılacak dosya yoksa seçme ekranı, varsa görüntüleyici. [start] diğer uygulamadan gelen adres. */
@Composable
private fun Viewer(start: Uri?, onExit: () -> Unit) {
    var uri by remember { mutableStateOf(start) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked != null) uri = picked
    }
    BackHandler {
        if (uri != null && start == null) uri = null else onExit()
    }
    val current = uri
    if (current == null) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Belge Görüntüleyici", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                "PDF, Word, Excel, PowerPoint ve metin dosyalarını açar.",
                fontSize = 14.sp, color = BELGE_MUTED,
                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
            )
            Button(onClick = { pick.launch(arrayOf("*/*")) }) { Text("Dosya seç") }
        }
    } else {
        DocumentScreen(current) { if (start != null) onExit() else uri = null }
    }
}

@Composable
private fun DocumentScreen(uri: Uri, onBack: () -> Unit) {
    val c = LocalContext.current
    var file by remember(uri) { mutableStateOf<File?>(null) }
    var failed by remember(uri) { mutableStateOf(false) }
    LaunchedEffect(uri) {
        val f = withContext(Dispatchers.IO) { resolve(c, uri) }
        if (f == null) failed = true else file = f
    }
    val f = file
    when {
        f != null -> FileViewer(f, onBack)
        failed -> Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text("Dosya açılamadı. Uygulama bu dosyaya erişemiyor.", color = BELGE_MUTED, fontSize = 15.sp)
            Button(onClick = onBack, modifier = Modifier.padding(top = 16.dp)) { Text("Geri") }
        }
        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    }
}

/** Dosyayı görüntüleyicinin okuyabileceği bir dosyaya çevirir: file adresiyse yerinde, içerik adresiyse önbelleğe kopyalar. */
private fun resolve(c: Context, uri: Uri): File? = runCatching {
    if (uri.scheme == "file") return@runCatching uri.path?.let { File(it) }?.takeIf { it.canRead() }
    val dir = File(c.cacheDir, "acilan").apply { mkdirs() }
    val name = withExt(displayName(c, uri) ?: "belge", c.contentResolver.getType(uri))
    val out = File(dir, name.replace(Regex("[\\\\/:*?\"<>|]"), "_"))
    c.contentResolver.openInputStream(uri)?.use { i -> out.outputStream().use { i.copyTo(it) } }
        ?: return@runCatching null
    out
}.getOrNull()

private fun displayName(c: Context, uri: Uri): String? = runCatching {
    c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cur ->
        if (cur.moveToFirst()) cur.getString(0) else null
    }
}.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

/** Adın uzantısı yoksa, dosyanın türüne (mime) göre uzantı ekler; görüntüleyici türü uzantıdan anlar. */
private fun withExt(name: String, mime: String?): String {
    if (name.contains('.')) return name
    val ext = mime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) } ?: return name
    return "$name.$ext"
}

/** Uzantıya göre tür; uzantı yoksa ya da yanlışsa PDF başlığına bakar. */
internal fun mimeOf(f: File): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase())
        ?: if (sniffKind(f) == "pdf") "application/pdf" else "*/*"

/** "Dışarıda aç": bu dosyayı açabilen başka bir uygulamaya verir. */
/** Dosyayı başka uygulamalara göndermek için sistem paylaşım sayfasını açar. */
fun shareFile(context: Context, f: File) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, "com.barslan.belge.files", f)
        val mime = mimeOf(f)
        val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Paylaş"))
    }.onFailure { Toast.makeText(context, "Dosya paylaşılamadı.", Toast.LENGTH_SHORT).show() }
}

fun openFile(context: Context, f: File) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, "com.barslan.belge.files", f)
        val mime = mimeOf(f)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }.onFailure { Toast.makeText(context, "Bu dosyayı açacak uygulama yok.", Toast.LENGTH_SHORT).show() }
}
