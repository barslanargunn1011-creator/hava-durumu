package com.barslan.dosyalar

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var resumes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.safeDrawingPadding()) { Explorer(resumes) }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumes++
    }
}

@Composable
private fun Explorer(resumes: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val root = remember { Environment.getExternalStorageDirectory() }
    var allowed by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    var folder by remember { mutableStateOf<File?>(null) }
    var category by remember { mutableStateOf<String?>(null) }
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var clipboard by remember { mutableStateOf<Pair<File, Boolean>?>(null) }
    var renaming by remember { mutableStateOf<File?>(null) }
    var deleting by remember { mutableStateOf<File?>(null) }
    var creating by remember { mutableStateOf(false) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    LaunchedEffect(resumes) { allowed = Environment.isExternalStorageManager() }

    if (!allowed) {
        Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text("Dosyalarını yönetebilmem için \"Tüm dosyalara erişim\" izni gerekiyor.")
            Spacer(Modifier.height(16.dp))
            Button(onClick = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }) { Text("İzin ver") }
        }
        return
    }

    LaunchedEffect(folder, category, query, reload, resumes) {
        if (query.isNotEmpty()) delay(300)
        val dir = folder
        val type = category
        files = withContext(Dispatchers.IO) {
            when {
                query.isNotBlank() -> search(dir ?: root, query.trim())
                type != null -> findByType(root, CATEGORIES.getValue(type))
                dir != null -> dir.listFiles().orEmpty()
                    .filter { !it.name.startsWith(".") }
                    .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                else -> emptyList()
            }
        }
    }

    fun go(dir: File?, type: String? = null) {
        files = emptyList()
        query = ""
        folder = dir
        category = type
    }

    val home = folder == null && category == null
    BackHandler(enabled = !home || query.isNotEmpty()) {
        when {
            query.isNotEmpty() -> query = ""
            category != null -> go(null)
            folder == root -> go(null)
            else -> go(folder?.parentFile)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Text(
            category ?: folder?.let { if (it == root) "Dahili depolama" else it.name } ?: "Dosyalar",
            Modifier.padding(16.dp), fontSize = 24.sp, fontWeight = FontWeight.Bold
        )
        OutlinedTextField(
            value = query, onValueChange = { query = it }, label = { Text("Ara") },
            singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))

        if (home && query.isBlank()) {
            val stat = remember(resumes, reload) { StatFs(root.path) }
            val total = stat.totalBytes
            val used = total - stat.availableBytes
            LazyColumn(Modifier.weight(1f)) {
                item {
                    Column(Modifier.fillMaxWidth().clickable { go(root) }.padding(16.dp)) {
                        Text("📱 Dahili depolama", fontSize = 18.sp)
                        LinearProgressIndicator(
                            progress = { used.toFloat() / total },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                        )
                        Text(
                            "${Formatter.formatFileSize(context, used)} / " +
                                "${Formatter.formatFileSize(context, total)} dolu"
                        )
                    }
                    HorizontalDivider()
                    Entry("📥 İndirilenler") {
                        go(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS))
                    }
                }
                items(CATEGORIES.keys.toList()) { name -> Entry(name) { go(null, name) } }
            }
        } else {
            LazyColumn(Modifier.weight(1f)) {
                if (files.isEmpty()) item { Text("Burada bir şey yok.", Modifier.padding(16.dp)) }
                items(files, key = { it.path }) { f ->
                    FileRow(
                        f,
                        onOpen = { if (f.isDirectory) go(f) else openFile(context, f) },
                        onShare = { shareFile(context, f) },
                        onCopy = { clipboard = f to false },
                        onMove = { clipboard = f to true },
                        onRename = { renaming = f },
                        onDelete = { deleting = f }
                    )
                }
            }
        }

        val dir = folder
        if (dir != null && query.isBlank()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.SpaceEvenly) {
                TextButton(onClick = { creating = true }) { Text("+ Yeni klasör") }
                clipboard?.let { (source, move) ->
                    Button(enabled = !busy, onClick = {
                        busy = true
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { paste(source, dir, move) }
                            busy = false
                            if (ok) clipboard = null else toast("İşlem yapılamadı.")
                            reload++
                        }
                    }) { Text(if (move) "Buraya taşı" else "Yapıştır") }
                    TextButton(onClick = { clipboard = null }) { Text("Vazgeç") }
                }
            }
        }
    }

    if (creating) NameDialog("Yeni klasör", "", { creating = false }) { name ->
        creating = false
        if (folder?.let { File(it, name).mkdir() } != true) toast("Klasör oluşturulamadı.")
        reload++
    }

    renaming?.let { f ->
        NameDialog("Yeniden adlandır", f.name, { renaming = null }) { name ->
            renaming = null
            val target = File(f.parentFile, name)
            if (target.exists() || !f.renameTo(target)) toast("Adlandırılamadı.")
            reload++
        }
    }

    deleting?.let { f ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Kalıcı olarak silinsin mi?") },
            text = { Text("${f.name} geri getirilemeyecek.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    busy = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { f.deleteRecursively() }
                        busy = false
                        if (!ok) toast("Silinemedi.")
                        reload++
                    }
                }) { Text("Sil") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Vazgeç") } }
        )
    }
}

@Composable
private fun Entry(title: String, onClick: () -> Unit) {
    Text(title, Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), fontSize = 18.sp)
}

@Composable
private fun FileRow(
    f: File, onOpen: () -> Unit, onShare: () -> Unit, onCopy: () -> Unit,
    onMove: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(fileIcon(f), fontSize = 30.sp)
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp)
            val date = SimpleDateFormat("d MMM yyyy", Locale("tr", "TR")).format(Date(f.lastModified()))
            val size = if (f.isDirectory) "" else " · " + Formatter.formatFileSize(context, f.length())
            Text(date + size, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            TextButton(onClick = { menu = true }) { Text("⋮", fontSize = 22.sp) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                val actions = buildList {
                    if (f.isFile) add("Paylaş" to onShare)
                    add("Kopyala" to onCopy)
                    add("Taşı" to onMove)
                    add("Yeniden adlandır" to onRename)
                    add("Sil" to onDelete)
                }
                actions.forEach { (title, action) ->
                    DropdownMenuItem(text = { Text(title) }, onClick = { menu = false; action() })
                }
            }
        }
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && '/' !in name && name != "." && name != "..",
                onClick = { onDone(name.trim()) }
            ) { Text("Tamam") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}
