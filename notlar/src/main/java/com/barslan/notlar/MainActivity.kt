@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.barslan.notlar

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val INK = INK_N
private val MUTED = MUTED_N
private val ACCENT = ACCENT_N
private val RED = Color(0xFFE0453A)
private val turkish = Locale("tr", "TR")

class MainActivity : FragmentActivity() {
    private var request by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        request = intent?.getStringExtra("open")
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = ACCENT, background = Color(0xFFF6F3EC), surface = Color.White)) {
                Box(Modifier.fillMaxSize()) {
                    Aurora()
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) { NotesApp(request) { request = null } }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        request = intent.getStringExtra("open")
    }
}

private fun dateText(millis: Long): String {
    val now = System.currentTimeMillis()
    val same = SimpleDateFormat("yyyyMMdd", turkish)
    return when {
        same.format(Date(millis)) == same.format(Date(now)) -> SimpleDateFormat("HH:mm", turkish).format(Date(millis))
        SimpleDateFormat("yyyy", turkish).format(Date(millis)) == SimpleDateFormat("yyyy", turkish).format(Date(now)) ->
            SimpleDateFormat("d MMMM HH:mm", turkish).format(Date(millis))
        else -> SimpleDateFormat("d MMMM yyyy", turkish).format(Date(millis))
    }
}

/** Liste başlığı: sabitlenenler, sonra tarihe göre gruplar (Bugün, Dün, ...). */
private fun groupOf(n: Note): String {
    if (n.pinned) return "Sabitlenenler"
    val start = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val day = 24 * 3600_000L
    return when {
        n.modified >= start -> "Bugün"
        n.modified >= start - day -> "Dün"
        n.modified >= start - 7 * day -> "Bu hafta"
        n.modified >= start - 30 * day -> "Bu ay"
        else -> "Daha eski"
    }
}

private fun toast(c: Context, t: String) = Toast.makeText(c, t, Toast.LENGTH_SHORT).show()

/** Ekranlar arası yumuşak, yaylı geçiş için hedef. */
private data class Scr(val kind: Int, val note: Note? = null)

@Composable
private fun NotesApp(request: String?, onHandled: () -> Unit) {
    val context = LocalContext.current
    var notes by remember { mutableStateOf(Store.notes(context)) }
    var todos by remember { mutableStateOf(Store.todos(context)) }
    var tab by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Note?>(null) }
    var trash by remember { mutableStateOf(false) }
    var addingTodo by remember { mutableStateOf<Todo?>(null) }
    var secretNotes by remember { mutableStateOf(Store.secretNotes(context)) }
    var secretOpen by remember { mutableStateOf(false) }
    var editingSecret by remember { mutableStateOf(false) }
    fun saveSecret(list: List<Note>) { secretNotes = list; Store.saveSecretNotes(context, list) }
    val activity = context as? FragmentActivity
    // Gizli notlar yalnızca parmak izi ile açılır
    fun requestSecret() { if (!secretOpen) activity?.let { askFingerprint(it) { secretOpen = true } } }
    // Uygulama arka plana gidince gizli notlar ve açık gizli düzenleyici kapanır
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                secretOpen = false
                if (editingSecret) { editing = null; editingSecret = false }
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    fun saveNotes(list: List<Note>) { notes = list; Store.saveNotes(context, list); Reminders.sync(context, list) }
    fun saveTodos(list: List<Todo>) { todos = list; Store.saveTodos(context, list) }

    LaunchedEffect(request) {
        when {
            request == null -> return@LaunchedEffect
            request == "new_note" -> { tab = 0; editing = Note(0, "", "", System.currentTimeMillis()) }
            request == "new_todo" -> { tab = 1; addingTodo = Todo(0, "", false, 0) }
            request == "todos" -> tab = 1
            request.startsWith("note:") -> {
                val id = request.removePrefix("note:").toLongOrNull()
                notes = Store.notes(context)
                notes.firstOrNull { it.id == id }?.let { tab = 0; editing = it }
            }
        }
        todos = Store.todos(context)
        onHandled()
    }

    val target = when { editing != null -> Scr(1, editing); trash -> Scr(2); secretOpen -> Scr(3); else -> Scr(0) }
    AnimatedContent(
        targetState = target,
        transitionSpec = {
            (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                scaleIn(spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow), initialScale = 0.94f)) togetherWith
                (fadeOut(spring(stiffness = Spring.StiffnessMedium)) + scaleOut(spring(stiffness = Spring.StiffnessMedium), targetScale = 1.03f))
        },
        contentKey = { it.kind }, label = "ekran"
    ) { s ->
        when (s.kind) {
            1 -> s.note?.let { current ->
                key(current.id) {
                    Editor(current, secret = editingSecret, onDone = { saved ->
                        editing = null
                        if (editingSecret) {
                            editingSecret = false
                            if (saved == null) return@Editor
                            val blankSecret = saved.title.isBlank() && saved.body.isBlank() && saved.images.isEmpty()
                            val restSecret = secretNotes.filter { it.id != saved.id }
                            saveSecret(if (blankSecret) restSecret else listOf(saved) + restSecret)
                            return@Editor
                        }
                        if (saved == null) return@Editor
                        val blank = saved.title.isBlank() && saved.body.isBlank() && saved.images.isEmpty()
                        val rest = notes.filter { it.id != saved.id }
                        saveNotes(if (blank) rest else listOf(saved) + rest)
                    }, onDelete = {
                        editing = null
                        if (editingSecret) {
                            editingSecret = false
                            saveSecret(secretNotes.filter { it.id != current.id })
                        } else {
                            saveNotes(notes.map { if (it.id == current.id) it.copy(trashed = true) else it })
                        }
                    }, onAddTodos = { list ->
                        val now = System.currentTimeMillis()
                        saveTodos(list.mapIndexed { i, t -> Todo(now + i, t, false, now) } + todos)
                        toast(context, "${list.size} görev Yapılacaklar'a eklendi")
                    }, onOpenLink = { n -> editing = n })
                }
            }
            3 -> SecretNotes(secretNotes, { secretOpen = false }, onOpen = { editing = it; editingSecret = true },
                onNew = { editing = Note(0, "", "", System.currentTimeMillis()); editingSecret = true })
            2 -> Trash(notes.filter { it.trashed }, onBack = { trash = false },
                onRestore = { n -> saveNotes(notes.map { if (it.id == n.id) it.copy(trashed = false) else it }) },
                onDelete = { ids -> saveNotes(notes.filter { it.id !in ids }) })
            else -> Home(notes, todos, tab, { tab = it }, { editing = it }, { trash = true }, { addingTodo = it }, ::saveNotes, ::saveTodos, { requestSecret() })
        }
    }

    addingTodo?.let { t ->
        TodoDialog(t, onDismiss = { addingTodo = null }) { text ->
            addingTodo = null
            saveTodos(
                if (t.id == 0L) listOf(Todo(System.currentTimeMillis(), text, false, System.currentTimeMillis())) + todos
                else todos.map { if (it.id == t.id) it.copy(text = text) else it }
            )
        }
    }
}

@Composable
private fun Home(
    notes: List<Note>, todos: List<Todo>, tab: Int, setTab: (Int) -> Unit, open: (Note) -> Unit, openTrash: () -> Unit,
    addTodo: (Todo) -> Unit, saveNotes: (List<Note>) -> Unit, saveTodos: (List<Todo>) -> Unit, onPull: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gorunum", Context.MODE_PRIVATE) }
    var grid by remember { mutableStateOf(prefs.getBoolean("izgara", true)) }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var query by remember { mutableStateOf("") }
    var templateOpen by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val listState = rememberLazyStaggeredGridState()
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (selected.isEmpty()) { val yap = todos.count { !it.done }
                IsimSeridi("Notlar", "${notes.count { !it.trashed }} not" + if (yap > 0) ", $yap yapılacak" else "", 0xFFC47F00, 0xFFEFAF1F, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                    if (tab == 0) SeritDugme({ grid = !grid; prefs.edit().putBoolean("izgara", grid).apply() }) { if (grid) ListIcon(Color.White, 20.dp) else GridIcon(Color.White, 20.dp) }
                    Box {
                        SeritDugme({ menu = true }) { LineIcon(Line.DOTS, Color.White, 20.dp) }
                        DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(22.dp), containerColor = Color.White.copy(alpha = 0.96f),
                            tonalElevation = 0.dp, shadowElevation = 16.dp, border = BorderStroke(0.8.dp, Color(0x14000000))) {
                            DropdownMenuItem(text = { Text("Çöp kutusu") }, leadingIcon = { LineIcon(Line.TRASH, INK, 20.dp) }, onClick = { menu = false; openTrash() })
                            if (tab == 1) DropdownMenuItem(text = { Text("Tamamlananları sil") }, leadingIcon = { LineIcon(Line.CHECK, INK, 20.dp) }, onClick = { menu = false; saveTodos(todos.filter { !it.done }) })
                        }
                    }
                } }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selected.isNotEmpty()) {
                    Text("${selected.size} not seçildi", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = INK, modifier = Modifier.weight(1f).padding(start = 8.dp))
                    Text("Bitti", Modifier.glass(RoundedCornerShape(20.dp), elevation = 3.dp).clickable { selected = emptySet() }
                        .padding(horizontal = 16.dp, vertical = 8.dp), color = ACCENT, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                } else {
                    // Notlar / Yapılacaklar: cam hap sekmeler
                    Row(Modifier.weight(1f).glass(RoundedCornerShape(26.dp), elevation = 4.dp).padding(4.dp)) {
                        listOf("Notlar", "Yapılacaklar").forEachIndexed { i, t ->
                            Text(t, Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(if (tab == i) INK else Color.Transparent).clickable { setTab(i) }
                                .padding(horizontal = 18.dp, vertical = 9.dp), color = if (tab == i) Color.White else INK, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
            }
            if (tab == 0) {
                BasicTextField(
                    query, { query = it }, singleLine = true,
                    textStyle = TextStyle(fontSize = 16.sp, color = INK), cursorBrush = SolidColor(ACCENT),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).glass(RoundedCornerShape(24.dp), elevation = 3.dp)
                        .padding(horizontal = 20.dp, vertical = 13.dp),
                    decorationBox = { inner -> Row(verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.SEARCH, MUTED, 18.dp); Box(Modifier.padding(start = 8.dp)) { if (query.isEmpty()) Text("Notlarda ara", color = MUTED, fontSize = 16.sp); inner() } } }
                )
                // Etiketler: notta #iş, #alışveriş gibi yazılan kelimeler; dokununca o etiketli notlar süzülür
                val tagRe = remember { Regex("""#([\p{L}\p{N}_]+)""") }
                fun tagsOf(n: Note) = tagRe.findAll(n.title + " " + n.body).map { it.groupValues[1].lowercase(java.util.Locale("tr")) }.toSet()
                val allTags = remember(notes) { notes.filter { !it.trashed }.flatMap { tagsOf(it) }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
                var tag by remember { mutableStateOf<String?>(null) }
                if (allTags.isNotEmpty()) androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp)) {
                    item {
                        Text("Tümü", Modifier.clip(RoundedCornerShape(18.dp)).background(if (tag == null) INK else Color.Transparent).glass(RoundedCornerShape(18.dp), elevation = 2.dp)
                            .clickable { tag = null }.padding(horizontal = 14.dp, vertical = 7.dp), color = if (tag == null) Color.White else INK, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    items(allTags.size) { i ->
                        val t = allTags[i]
                        Text("#$t", Modifier.clip(RoundedCornerShape(18.dp)).background(if (tag == t) ACCENT else Color.Transparent).glass(RoundedCornerShape(18.dp), elevation = 2.dp)
                            .clickable { tag = if (tag == t) null else t }.padding(horizontal = 14.dp, vertical = 7.dp),
                            color = if (tag == t) Color.White else INK, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                val live = notes.filter { !it.trashed }
                    .filter { query.isBlank() || it.title.contains(query, true) || it.body.contains(query, true) }
                    .filter { tag == null || tag in tagsOf(it) }
                    .sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.modified })
                // Liste en üstteyken yukarıdan aşağı çekilince gizli notlar parmak izi ile açılır
                Box(Modifier.pullDown(atTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 }) { if (selected.isEmpty()) onPull() }) {
                    NotesGrid(live, notes.count { !it.trashed }, grid, selected, onOpen = {
                        if (selected.isEmpty()) open(it) else selected = if (it.id in selected) selected - it.id else selected + it.id
                    }, onSelect = { selected = selected + it.id }, state = listState)
                }
            } else {
                Todos(todos, onToggle = { t -> saveTodos(todos.map { if (it.id == t.id) it.copy(done = !it.done) else it }) },
                    onEdit = addTodo, onDelete = { t -> saveTodos(todos.filter { it.id != t.id }) })
            }
        }
        if (selected.isNotEmpty()) {
            val chosen = notes.filter { it.id in selected }
            val allPinned = chosen.all { it.pinned }
            Row(Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth().glass(RoundedCornerShape(30.dp), elevation = 14.dp, strong = true)
                .padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = { saveNotes(notes.map { if (it.id in selected) it.copy(pinned = !allPinned) else it }); selected = emptySet() }) {
                    LineIcon(Line.PIN, INK, 18.dp); Text(if (allPinned) "  Sabitlemeyi kaldır" else "  Sabitle", color = INK, fontSize = 16.sp)
                }
                TextButton(onClick = { saveNotes(notes.map { if (it.id in selected) it.copy(trashed = true, pinned = false) else it }); selected = emptySet() }) {
                    LineIcon(Line.TRASH, RED, 18.dp); Text("  Sil", color = RED, fontSize = 16.sp)
                }
            }
        } else {
            Box(
                Modifier.align(Alignment.BottomEnd).padding(24.dp).size(62.dp).shadow(14.dp, CircleShape, spotColor = ACCENT)
                    .clip(CircleShape).background(ACCENT).clickable {
                        if (tab == 0) templateOpen = true else addTodo(Todo(0, "", false, 0))
                    },
                contentAlignment = Alignment.Center
            ) { Text("+", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Light) }
            if (templateOpen) AlertDialog(
                onDismissRequest = { templateOpen = false },
                title = { Text("Yeni not") },
                text = {
                    Column {
                        val now = System.currentTimeMillis()
                        TextButton(onClick = { templateOpen = false; open(Note(0, "", "", now)) }) { Text("Boş not", color = INK) }
                        NOTE_TEMPLATES.forEach { t ->
                            TextButton(onClick = { templateOpen = false; open(Note(0, t.title, t.body, now)) }) { Text(t.name, color = INK) }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { templateOpen = false }) { Text("Vazgeç") } }
            )
        }
    }
}

@Composable
private fun GlassIcon(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.size(42.dp).glass(CircleShape, elevation = 4.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun NotesGrid(list: List<Note>, total: Int, grid: Boolean, selected: Set<Long>, onOpen: (Note) -> Unit, onSelect: (Note) -> Unit, state: LazyStaggeredGridState) {
    if (list.isEmpty()) {
        Text(if (total == 0) "Henüz not yok. + ile ilk notunu yaz." else "Sonuç yok.", Modifier.padding(24.dp), color = MUTED)
        return
    }
    LazyVerticalStaggeredGrid(
        state = state,
        columns = StaggeredGridCells.Fixed(if (grid) 2 else 1),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 110.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalItemSpacing = 10.dp
    ) {
        item(span = StaggeredGridItemSpan.FullLine) {
            Text("$total not", Modifier.padding(start = 8.dp, bottom = 2.dp), color = MUTED, fontSize = 13.sp)
        }
        var lastGroup = ""
        list.forEach { n ->
            val g = groupOf(n)
            if (g != lastGroup) {
                lastGroup = g
                item(key = "h-$g", span = StaggeredGridItemSpan.FullLine) {
                    Text(g, Modifier.padding(start = 8.dp, top = 6.dp, bottom = 2.dp), color = MUTED, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            item(key = n.id) {
            val on = n.id in selected
            Column(
                Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp), elevation = 4.dp)
                    .then(if (on) Modifier.border(2.dp, ACCENT, RoundedCornerShape(24.dp)) else Modifier)
                    .combinedClickable(onClick = { onOpen(n) }, onLongClick = { onSelect(n) })
                    .padding(16.dp)
            ) {
                n.images.firstOrNull()?.let { Thumb(it, Modifier.fillMaxWidth().height(if (grid) 110.dp else 150.dp).padding(bottom = 10.dp)) }
                if (n.title.isNotBlank()) Text(n.title, color = INK, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (n.body.isNotBlank()) Text(
                    n.body, Modifier.padding(top = 6.dp), color = Color(0xFF4A4843), fontSize = 14.sp,
                    lineHeight = 20.sp, maxLines = if (grid) 8 else 3, overflow = TextOverflow.Ellipsis
                )
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(dateText(n.modified), color = MUTED, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    if (n.images.size > 1) { LineIcon(Line.PHOTO, MUTED, 14.dp); Text(" ${n.images.size}  ", color = MUTED, fontSize = 12.sp) }
                    if (n.pinned) LineIcon(Line.PIN, ACCENT, 14.dp)
                }
            }
            }
        }
    }
}

@Composable
private fun Thumb(name: String, modifier: Modifier) {
    val context = LocalContext.current
    val bmp by produceState<Bitmap?>(null, name) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val f = File(imageDir(context), name)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= 480) sample *= 2
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
    }
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x14000000))) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

// ——— Düzenleyici ———

private val PREFIXES = listOf("• ", "☐ ", "☑ ")
private val NUMBERED = Regex("^(\\d+)\\. ")

/** İmlecin bulunduğu satıra madde, onay kutusu ya da numara ekler/kaldırır. */
private fun toggleLine(v: TextFieldValue, kind: String): TextFieldValue {
    val text = v.text
    val cur = v.selection.start.coerceIn(0, text.length)
    val start = if (cur == 0) 0 else text.lastIndexOf('\n', cur - 1) + 1
    val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
    val line = text.substring(start, end)
    val existing = PREFIXES.firstOrNull { line.startsWith(it) } ?: NUMBERED.find(line)?.value
    val next = when (kind) {
        "bullet" -> if (existing == "• ") "" else "• "
        "check" -> when (existing) { "☐ " -> "☑ "; "☑ " -> ""; else -> "☐ " }
        else -> if (existing != null && existing.first().isDigit()) "" else {
            val prevStart = if (start == 0) -1 else text.lastIndexOf('\n', start - 2) + 1
            val prev = if (prevStart < 0) "" else text.substring(prevStart, start - 1)
            "${(NUMBERED.find(prev)?.groupValues?.get(1)?.toIntOrNull() ?: 0) + 1}. "
        }
    }
    val removed = existing?.length ?: 0
    val out = text.substring(0, start) + next + text.substring(start + removed)
    return TextFieldValue(out, TextRange((cur + next.length - removed).coerceIn(start + next.length, out.length)))
}

/** Liste satırında Enter'a basınca bir sonraki satır da aynı işaretle başlar; boş maddede Enter işareti kaldırır. */
private fun continueList(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val pos = new.selection.start
    if (new.text.length != old.text.length + 1 || pos == 0 || new.text[pos - 1] != '\n') return new
    val lineStart = if (pos - 1 == 0) 0 else new.text.lastIndexOf('\n', pos - 2) + 1
    val prev = new.text.substring(lineStart, pos - 1)
    val prefix = PREFIXES.firstOrNull { prev.startsWith(it) } ?: NUMBERED.find(prev)?.value ?: return new
    if (prev.trim() == prefix.trim()) {
        val out = new.text.substring(0, lineStart) + new.text.substring(pos)
        return TextFieldValue(out, TextRange(lineStart))
    }
    val next = when {
        prefix == "☑ " -> "☐ "
        prefix.first().isDigit() -> "${(NUMBERED.find(prev)?.groupValues?.get(1)?.toIntOrNull() ?: 0) + 1}. "
        else -> prefix
    }
    val out = new.text.substring(0, pos) + next + new.text.substring(pos)
    return TextFieldValue(out, TextRange(pos + next.length))
}

private fun appendText(v: TextFieldValue, t: String): TextFieldValue {
    val sep = if (v.text.isEmpty() || v.text.endsWith("\n") || v.text.endsWith(" ")) "" else " "
    val out = v.text + sep + t
    return TextFieldValue(out, TextRange(out.length))
}

private val ASSISTANTS = listOf("Gemini" to "com.google.android.apps.bard", "ChatGPT" to "com.openai.chatgpt", "Claude" to "com.anthropic.claude")

@Composable
private fun Editor(note: Note, onDone: (Note?) -> Unit, onDelete: () -> Unit, onAddTodos: (List<String>) -> Unit, secret: Boolean = false, onOpenLink: (Note) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(note.title) }
    var body by remember { mutableStateOf(TextFieldValue(note.body)) }
    var images by remember { mutableStateOf(note.images) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var map by remember { mutableStateOf<MindNode?>(null) }
    var listening by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf("") }
    var afterVoice by remember { mutableStateOf(false) }
    var reminder by remember { mutableStateOf(note.reminder) }
    // Bu notta ara
    var finding by remember { mutableStateOf(false) }
    var findQ by remember { mutableStateOf("") }
    var findIdx by remember { mutableStateOf(0) }
    // Biçim araçları, not bağlantıları ve çizim
    var fmtOpen by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var drawing by remember { mutableStateOf(false) }
    val styler = remember { noteStyler(ACCENT) }
    val allNotes = remember { Store.notes(context).filter { !it.trashed && it.id != note.id && it.title.isNotBlank() } }
    val outgoing = remember(body.text, allNotes) {
        linkTitles(body.text).distinct().mapNotNull { t -> allNotes.firstOrNull { it.title.trim().equals(t, ignoreCase = true) } }
    }
    val incoming = remember(title, allNotes) {
        if (title.isBlank()) emptyList() else allNotes.filter { n -> linkTitles(n.body).any { it.equals(title.trim(), ignoreCase = true) } }
    }
    val matches = remember(findQ, body.text) {
        if (findQ.isBlank()) emptyList() else Regex(Regex.escape(findQ), RegexOption.IGNORE_CASE).findAll(body.text).map { it.range.first }.toList()
    }
    fun gotoMatch(i: Int) {
        if (matches.isEmpty()) return
        val idx = ((i % matches.size) + matches.size) % matches.size
        findIdx = idx
        val s = matches[idx]
        body = body.copy(selection = TextRange(s, s + findQ.length))
    }
    if (finding) LaunchedEffect(findQ) { if (findQ.isNotBlank()) gotoMatch(0) }
    val focus = remember { FocusRequester() }
    val newId = remember { if (note.id == 0L) System.currentTimeMillis() else note.id }

    val dictation = remember {
        Dictation(context,
            onPartial = { partial = it },
            onFinal = { t -> body = appendText(body, t); partial = "" },
            onStop = { msg -> listening = false; partial = ""; afterVoice = true; msg?.let { toast(context, it) } })
    }
    DisposableEffect(Unit) { onDispose { dictation.stop() } }
    fun startVoice() {
        if (dictation.start()) { listening = true; afterVoice = false } else toast(context, "Bu telefonda ses tanıma hizmeti bulunamadı.")
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startVoice() else toast(context, "Sesli not için mikrofon izni gerekiyor.")
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val name = "${System.currentTimeMillis()}.jpg"
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { i -> File(imageDir(context), name).outputStream().use { i.copyTo(it) } } != null }.getOrDefault(false)
            }
            if (ok) images = images + name else toast(context, "Fotoğraf eklenemedi.")
        }
    }

    // Görselden metin yakalama: seçilen fotoğraftaki yazı imlece eklenir
    val pickOcr = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val text = recognizeText(context, uri).trim()
            if (text.isEmpty()) toast(context, "Görselde okunabilir yazı bulunamadı.")
            else body = insertAtCursor(body, if (body.text.isEmpty() || body.text.endsWith("\n")) text else "\n$text")
        }
    }

    // Hatırlatıcı: yerel tarih/saat seçici, geçmiş zaman kabul edilmez
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) toast(context, "Bildirim izni verilmezse hatırlatıcı görünmez.")
    }
    fun pickReminder() {
        val start = Calendar.getInstance().apply {
            timeInMillis = if (reminder > System.currentTimeMillis()) reminder else System.currentTimeMillis() + 60 * 60_000L
        }
        android.app.DatePickerDialog(context, { _, y, m, d ->
            android.app.TimePickerDialog(context, { _, h, min ->
                val picked = Calendar.getInstance().apply { set(y, m, d, h, min, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                if (picked <= System.currentTimeMillis()) toast(context, "Geçmiş bir zaman seçilemez.")
                else {
                    reminder = picked
                    if (android.os.Build.VERSION.SDK_INT >= 33 &&
                        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }, start.get(Calendar.HOUR_OF_DAY), start.get(Calendar.MINUTE), true).show()
        }, start.get(Calendar.YEAR), start.get(Calendar.MONTH), start.get(Calendar.DAY_OF_MONTH)).show()
    }

    fun current() = note.copy(id = newId, title = title.trim(), body = body.text.trimEnd(), images = images, modified = System.currentTimeMillis(), reminder = reminder)
    fun finish() {
        dictation.stop()
        if (title == note.title && body.text == note.body && images == note.images && reminder == note.reminder && note.id != 0L) onDone(null) else onDone(current())
    }
    BackHandler(enabled = map == null) {
        when {
            drawing -> drawing = false
            picker -> picker = false
            fmtOpen -> fmtOpen = false
            sheet != null -> sheet = null
            else -> finish()
        }
    }
    LaunchedEffect(Unit) { if (note.id == 0L) runCatching { focus.requestFocus() } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Üst cam çubuk
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassIcon({ finish() }) { LineIcon(Line.BACK, INK, 22.dp) }
                Spacer(Modifier.weight(1f))
                if (!secret) GlassIcon({ pickReminder() }) { LineIcon(Line.ALARM, INK, 20.dp) }
                Spacer(Modifier.width(8.dp))
                GlassIcon({ sheet = "ai" }) { SparkleIcon(ACCENT, 20.dp) }
                Spacer(Modifier.width(8.dp))
                GlassIcon({ if (!exportPdf(context, current())) toast(context, "PDF oluşturulamadı.") }) { Text("PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = INK) }
                if (note.id != 0L) { Spacer(Modifier.width(8.dp)); GlassIcon(onDelete) { LineIcon(Line.TRASH, INK, 20.dp) } }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(42.dp).shadow(8.dp, CircleShape, spotColor = ACCENT).clip(CircleShape).background(ACCENT).clickable { finish() },
                    contentAlignment = Alignment.Center) { LineIcon(Line.CHECK, Color.White, 22.dp) }
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp).glass(RoundedCornerShape(28.dp), elevation = 4.dp).verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp)) {
                BasicTextField(
                    title, { title = it },
                    textStyle = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, color = INK),
                    cursorBrush = SolidColor(ACCENT), modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner -> if (title.isEmpty()) Text("Başlık", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC9C6BF)); inner() }
                )
                Text("${dateText(note.modified)}  |  ${body.text.length} karakter", Modifier.padding(vertical = 10.dp), color = MUTED, fontSize = 13.sp)
                if (reminder > 0L) Text(
                    "Hatırlatıcı: ${dateText(reminder)}  ·  kaldırmak için dokun",
                    Modifier.padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(ACCENT.copy(alpha = 0.12f))
                        .clickable { reminder = 0L }.padding(horizontal = 12.dp, vertical = 6.dp),
                    color = INK, fontSize = 13.sp
                )
                if (images.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    images.forEach { name ->
                        Box {
                            Thumb(name, Modifier.size(120.dp))
                            Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(CircleShape).background(Color(0x99000000))
                                .clickable { images = images - name; runCatching { File(imageDir(context), name).delete() } }, contentAlignment = Alignment.Center) {
                                LineIcon(Line.CLOSE, Color.White, 12.dp)
                            }
                        }
                    }
                }
                BasicTextField(
                    body, { body = continueList(body, it) },
                    textStyle = TextStyle(fontSize = 17.sp, lineHeight = 26.sp, color = INK),
                    cursorBrush = SolidColor(ACCENT), modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 320.dp).focusRequester(focus),
                    visualTransformation = styler,
                    decorationBox = { inner -> if (body.text.isEmpty()) Text("Yazmaya başla", fontSize = 17.sp, color = Color(0xFFC9C6BF)); inner() }
                )
                if (!secret && (outgoing.isNotEmpty() || incoming.isNotEmpty())) Column(Modifier.padding(top = 18.dp)) {
                    if (outgoing.isNotEmpty()) LinkRow("Bağlantılı notlar", outgoing) { n -> finish(); onOpenLink(n) }
                    if (incoming.isNotEmpty()) LinkRow("Bu nota bağlanan notlar", incoming) { n -> finish(); onOpenLink(n) }
                }
                Spacer(Modifier.height(90.dp))
            }
        }

        // Sesli not paneli: canlı yazıya dökme
        if (listening || partial.isNotEmpty()) Column(Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 84.dp).fillMaxWidth()
            .glass(RoundedCornerShape(26.dp), elevation = 16.dp, strong = true).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(RED))
                Text("  Dinliyorum… konuştukça nota yazılıyor", color = INK, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("Durdur", Modifier.clip(RoundedCornerShape(16.dp)).background(RED).clickable { dictation.stop() }.padding(horizontal = 14.dp, vertical = 7.dp),
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            if (partial.isNotEmpty()) Text(partial, Modifier.padding(top = 10.dp), color = MUTED, fontSize = 15.sp)
        } else if (afterVoice && body.text.isNotBlank()) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp)
            .glass(RoundedCornerShape(24.dp), elevation = 12.dp, strong = true).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Özetle", Modifier.clip(RoundedCornerShape(18.dp)).clickable { afterVoice = false; sheet = "summary" }.padding(horizontal = 14.dp, vertical = 8.dp), color = INK, fontSize = 14.sp)
            Text("Yapılacaklar", Modifier.clip(RoundedCornerShape(18.dp)).clickable { afterVoice = false; sheet = "todos" }.padding(horizontal = 14.dp, vertical = 8.dp), color = INK, fontSize = 14.sp)
            Box(Modifier.clip(RoundedCornerShape(18.dp)).clickable { afterVoice = false }.padding(horizontal = 12.dp, vertical = 8.dp)) { LineIcon(Line.CLOSE, MUTED, 16.dp) }
        }

        // Bu notta ara çubuğu: eşleşmeleri seçer, ‹ › ile gezinir
        if (finding) Row(
            Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 84.dp).fillMaxWidth()
                .glass(RoundedCornerShape(26.dp), elevation = 14.dp, strong = true).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                findQ, { findQ = it; findIdx = 0 },
                textStyle = TextStyle(fontSize = 15.sp, color = INK), singleLine = true,
                cursorBrush = SolidColor(ACCENT), modifier = Modifier.weight(1f),
                decorationBox = { inner -> if (findQ.isEmpty()) Text("Bu notta ara", fontSize = 15.sp, color = MUTED); inner() }
            )
            Text(if (matches.isEmpty()) "0/0" else "${findIdx + 1}/${matches.size}", color = MUTED, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 8.dp))
            Text("‹", Modifier.clip(CircleShape).clickable { gotoMatch(findIdx - 1) }.padding(horizontal = 10.dp, vertical = 2.dp), color = INK, fontSize = 22.sp)
            Text("›", Modifier.clip(CircleShape).clickable { gotoMatch(findIdx + 1) }.padding(horizontal = 10.dp, vertical = 2.dp), color = INK, fontSize = 22.sp)
            Box(Modifier.clip(CircleShape).clickable { finding = false; findQ = "" }.padding(6.dp)) { LineIcon(Line.CLOSE, MUTED, 16.dp) }
        }

        // Biçim satırı: başlık, kalın, italik, ayırıcı, bağlantı, çizim, metin yakalama
        if (fmtOpen) Row(
            Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 84.dp)
                .glass(RoundedCornerShape(26.dp), elevation = 14.dp, strong = true)
                .horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Pill("Başlık", false) { body = headingLine(body, "# ") }
            Pill("Alt başlık", false) { body = headingLine(body, "## ") }
            Pill("Kalın", false) { body = wrapSelection(body, "**") }
            Pill("İtalik", false) { body = wrapSelection(body, "*") }
            Pill("Ayırıcı", false) { body = insertAtCursor(body, "\n---\n") }
            if (!secret) Pill("Bağlantı", false) { picker = true }
            Pill("Çizim", false) { fmtOpen = false; drawing = true }
            Pill("Metin yakala", false) { pickOcr.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        }

        // Yüzen araç kapsülü: biçim, fotoğraf, ses, yapay zekâ
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp).glass(RoundedCornerShape(30.dp), elevation = 16.dp, strong = true).padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            ToolButton({ finding = !finding; if (!finding) findQ = "" }, active = finding) {
                LineIcon(Line.SEARCH, if (finding) Color.White else INK, 22.dp)
            }
            ToolButton({ fmtOpen = !fmtOpen }, active = fmtOpen) {
                Text("Aa", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (fmtOpen) Color.White else INK)
            }
            ToolButton({ body = toggleLine(body, "bullet") }) { BulletIcon(INK, 22.dp) }
            ToolButton({ body = toggleLine(body, "number") }) { Text("1.", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = INK) }
            ToolButton({ body = toggleLine(body, "check") }) { CheckIcon(INK, 22.dp) }
            Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(22.dp).background(Color(0x22000000)))
            ToolButton({ pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { CameraIcon(INK, 22.dp) }
            ToolButton({
                if (listening) dictation.stop()
                else if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startVoice()
                else askMic.launch(Manifest.permission.RECORD_AUDIO)
            }, active = listening) { MicIcon(if (listening) Color.White else INK, 22.dp) }
            if (!secret) ToolButton({ sheet = "ai" }) { SparkleIcon(ACCENT, 22.dp) }
        }

        sheet?.let { which ->
            Box(Modifier.fillMaxSize().background(Color(0x33000000)).clickable { sheet = null })
            AiSheet(which, title, body.text, Modifier.align(Alignment.BottomCenter), { sheet = it }, onClose = { sheet = null },
                onPrepend = { text -> body = TextFieldValue(text + body.text, TextRange(0)) },
                onTodos = { onAddTodos(it); sheet = null },
                onMap = { sheet = null; map = mindMap(title, body.text) },
                onPdf = { sheet = null; if (!exportPdf(context, current())) toast(context, "PDF oluşturulamadı.") },
                onTxt = { sheet = null; if (!exportText(context, current())) toast(context, "Metin dışa aktarılamadı.") })
        }
        map?.let { MindMapScreen(it) { map = null } }

        // Çizim alanı: kaydedilen çizim notun fotoğraflarına eklenir
        if (drawing) DrawScreen(
            onCancel = { drawing = false },
            onSave = { name -> images = images + name; drawing = false }
        )

        // Bağlantı seçici: mevcut notlardan birinin başlığını imlece ekler
        if (picker) AlertDialog(
            onDismissRequest = { picker = false },
            title = { Text("Nota bağlantı ekle") },
            text = {
                if (allNotes.isEmpty()) Text("Bağlanacak başka not yok.", color = MUTED)
                else Column(Modifier.verticalScroll(rememberScrollState())) {
                    allNotes.forEach { n ->
                        TextButton(onClick = { body = insertAtCursor(body, "[[${n.title.trim()}]]"); picker = false }) {
                            Text(n.title, color = INK)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { picker = false }) { Text("Vazgeç") } }
        )
    }
}

@Composable
private fun ToolButton(onClick: () -> Unit, active: Boolean = false, icon: @Composable () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(if (active) RED else Color.Transparent).clickable(onClick = onClick), contentAlignment = Alignment.Center) { icon() }
}

/** Akıllı araçlar paneli: özet, yapılacaklar, nota soru, zihin haritası, PDF. */
@Composable
private fun AiSheet(
    which: String, title: String, text: String, modifier: Modifier, go: (String) -> Unit, onClose: () -> Unit,
    onPrepend: (String) -> Unit, onTodos: (List<String>) -> Unit, onMap: () -> Unit, onPdf: () -> Unit, onTxt: () -> Unit
) {
    val context = LocalContext.current
    Column(modifier.fillMaxWidth().padding(12.dp).glass(RoundedCornerShape(30.dp), elevation = 24.dp, strong = true)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}.padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (which != "ai") Box(Modifier.clickable { go("ai") }.padding(end = 6.dp)) { LineIcon(Line.BACK, INK, 20.dp) }
            SparkleIcon(ACCENT, 20.dp)
            Text(when (which) { "summary" -> "  Özet"; "todos" -> "  Yapılacaklar"; "ask" -> "  Nota soru sor"; else -> "  Akıllı araçlar" },
                Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = INK)
            Box(Modifier.clip(CircleShape).clickable(onClick = onClose).padding(8.dp)) { LineIcon(Line.CLOSE, MUTED, 18.dp) }
        }
        Spacer(Modifier.height(12.dp))
        when (which) {
            "summary" -> {
                val lines = remember(text) { summarize(text) }
                if (lines.isEmpty()) Text("Özetlenecek kadar metin yok.", color = MUTED)
                lines.forEach { Text("• $it", Modifier.padding(vertical = 3.dp), color = INK, fontSize = 15.sp, lineHeight = 21.sp) }
                if (lines.isNotEmpty()) Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Notun başına ekle", true) { onPrepend("Özet:\n" + lines.joinToString("\n") { "• $it" } + "\n\n"); onClose() }
                    Pill("Kopyala", false) {
                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Özet", lines.joinToString("\n") { "• $it" }))
                        toast(context, "Özet kopyalandı")
                    }
                }
            }
            "todos" -> {
                val found = remember(text) { extractTodos(text) }
                var keep by remember(found) { mutableStateOf(found.toSet()) }
                if (found.isEmpty()) Text("Notta görev bulunamadı. Madde (•, -, ☐) ya da \"…yapılacak\", \"…ara\", \"…gönder\" gibi ifadeler kullan.", color = MUTED, fontSize = 14.sp)
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    found.forEach { t ->
                        val on = t in keep
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { keep = if (on) keep - t else keep + t }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(22.dp).clip(CircleShape).then(if (on) Modifier.background(ACCENT) else Modifier.border(2.dp, Color(0xFFC9C6BF), CircleShape)),
                                contentAlignment = Alignment.Center) { if (on) Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            Text(t, Modifier.padding(start = 12.dp), color = INK, fontSize = 15.sp)
                        }
                    }
                }
                if (found.isNotEmpty()) Pill("${keep.size} görevi Yapılacaklar'a ekle", true, Modifier.padding(top = 12.dp)) { if (keep.isNotEmpty()) onTodos(found.filter { it in keep }) }
            }
            "ask" -> {
                var q by remember { mutableStateOf("") }
                var asked by remember { mutableStateOf("") }
                val hits = remember(asked, text) { answer(text, asked) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(fontSize = 16.sp, color = INK), cursorBrush = SolidColor(ACCENT),
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Color(0x0F000000)).padding(horizontal = 16.dp, vertical = 12.dp),
                        decorationBox = { inner -> if (q.isEmpty()) Text("Notuna bir soru yaz…", color = MUTED); inner() })
                    Spacer(Modifier.width(8.dp))
                    Pill("Sor", true) { asked = q }
                }
                if (asked.isNotBlank()) {
                    Text(if (hits.isEmpty()) "Notta bununla ilgili bir kısım bulamadım." else "Nottaki ilgili kısımlar:", Modifier.padding(top = 14.dp, bottom = 4.dp), color = MUTED, fontSize = 13.sp)
                    hits.forEach { Text("“$it”", Modifier.padding(vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ACCENT.copy(alpha = 0.12f))
                        .padding(10.dp), color = INK, fontSize = 15.sp) }
                    val installed = remember { ASSISTANTS.filter { context.packageManager.getLaunchIntentForPackage(it.second) != null } }
                    Text("Daha ayrıntılı yanıt için notu bir asistana gönder:", Modifier.padding(top = 12.dp, bottom = 6.dp), color = MUTED, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val prompt = "Aşağıdaki notuma göre şu soruyu yanıtla: $asked\n\n---\n$title\n$text"
                        (installed.ifEmpty { listOf("Paylaş" to "") }).forEach { (label, pkg) ->
                            Pill(label, false) {
                                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, prompt)
                                runCatching { context.startActivity(if (pkg.isEmpty()) Intent.createChooser(send, "Gönder") else send.setPackage(pkg)) }
                            }
                        }
                    }
                }
            }
            else -> {
                val tools = listOf(
                    Triple("Özetle", "Notun ana fikirleri", "summary"), Triple("Yapılacaklar", "Görevleri listeye çıkar", "todos"),
                    Triple("Nota soru sor", "Notun içinden yanıt bul", "ask"), Triple("Zihin haritası", "Notu görsel şemaya çevir", "map")
                )
                tools.chunked(2).forEach { pair ->
                    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { (t, sub, key) ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.7f))
                                .border(1.dp, Color(0x10000000), RoundedCornerShape(20.dp)).clickable { if (key == "map") onMap() else go(key) }.padding(14.dp)) {
                                Text(t, color = INK, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(sub, color = MUTED, fontSize = 12.sp)
                            }
                        }
                    }
                }
                Pill("PDF olarak dışa aktar", false, Modifier.padding(top = 8.dp)) { onPdf() }
                Pill("Metin dosyası (.txt) olarak dışa aktar", false, Modifier.padding(top = 8.dp)) { onTxt() }
                Text("Bu araçlar telefonda, internete çıkmadan çalışır.", Modifier.padding(top = 10.dp), color = MUTED, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun Pill(text: String, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(text, modifier.clip(RoundedCornerShape(18.dp)).background(if (primary) ACCENT else Color(0x12000000)).clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 9.dp), color = if (primary) Color.White else INK, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun LinkRow(label: String, list: List<Note>, onOpen: (Note) -> Unit) {
    Text(label, color = MUTED, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { n -> Pill(n.title.ifBlank { "Başlıksız" }, false) { onOpen(n) } }
    }
}

// ——— Yapılacaklar ve çöp kutusu ———

@Composable
private fun Todos(list: List<Todo>, onToggle: (Todo) -> Unit, onEdit: (Todo) -> Unit, onDelete: (Todo) -> Unit) {
    var showDone by remember { mutableStateOf(true) }
    val open = list.filter { !it.done }
    val done = list.filter { it.done }
    if (list.isEmpty()) {
        Text("Yapılacak bir şey yok. + ile görev ekle.", Modifier.padding(24.dp), color = MUTED)
        return
    }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 110.dp)) {
        item { Text("${open.size} görev kaldı", Modifier.padding(start = 8.dp, bottom = 8.dp), color = MUTED, fontSize = 13.sp) }
        items(open, key = { it.id }) { TodoRow(it, onToggle, onEdit, onDelete) }
        if (done.isNotEmpty()) {
            item {
                Text(
                    "Tamamlananlar (${done.size}) ${if (showDone) "▾" else "▸"}",
                    Modifier.padding(start = 8.dp, top = 18.dp, bottom = 8.dp).clickable { showDone = !showDone },
                    color = MUTED, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
            }
            if (showDone) items(done, key = { it.id }) { TodoRow(it, onToggle, onEdit, onDelete) }
        }
    }
}

@Composable
private fun TodoRow(t: Todo, onToggle: (Todo) -> Unit, onEdit: (Todo) -> Unit, onDelete: (Todo) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).glass(RoundedCornerShape(20.dp), elevation = 3.dp)
            .combinedClickable(onClick = { onEdit(t) }, onLongClick = { menu = true })
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(26.dp).clip(CircleShape)
                .then(if (t.done) Modifier.background(ACCENT) else Modifier.border(2.dp, Color(0xFFC9C6BF), CircleShape))
                .clickable { onToggle(t) },
            contentAlignment = Alignment.Center
        ) { if (t.done) Text("✓", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        Text(
            t.text, Modifier.weight(1f).padding(start = 14.dp), fontSize = 17.sp,
            color = if (t.done) MUTED else INK,
            textDecoration = if (t.done) TextDecoration.LineThrough else null
        )
        Box {
            DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(20.dp), containerColor = Color.White.copy(alpha = 0.96f)) {
                DropdownMenuItem(text = { Text("Sil") }, onClick = { menu = false; onDelete(t) })
            }
        }
    }
}

@Composable
private fun TodoDialog(t: Todo, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(t.text) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Color.White, shape = RoundedCornerShape(28.dp),
        title = { Text(if (t.id == 0L) "Yeni görev" else "Görevi düzenle") },
        text = { OutlinedTextField(text, { text = it }, Modifier.focusRequester(focus), placeholder = { Text("Ne yapılacak?") }) },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onSave(text.trim()) }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}

@Composable
private fun Trash(list: List<Note>, onBack: () -> Unit, onRestore: (Note) -> Unit, onDelete: (Set<Long>) -> Unit) {
    var chosen by remember { mutableStateOf<Note?>(null) }
    var empty by remember { mutableStateOf(false) }
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIcon(onBack) { Text("‹", fontSize = 28.sp, color = INK) }
            Text("Çöp kutusu", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = INK, modifier = Modifier.weight(1f).padding(start = 12.dp))
            if (list.isNotEmpty()) Text("Boşalt", Modifier.glass(RoundedCornerShape(20.dp), elevation = 3.dp).clickable { empty = true }
                .padding(horizontal = 16.dp, vertical = 8.dp), color = RED, fontWeight = FontWeight.SemiBold)
        }
        if (list.isEmpty()) Text("Çöp kutusu boş.", Modifier.padding(24.dp), color = MUTED)
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            items(list, key = { it.id }) { n ->
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 5.dp).glass(RoundedCornerShape(20.dp), elevation = 3.dp)
                        .clickable { chosen = n }.padding(16.dp)
                ) {
                    Text(n.title.ifBlank { n.body.lineSequence().firstOrNull().orEmpty() }, fontWeight = FontWeight.Bold, color = INK, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(dateText(n.modified), color = MUTED, fontSize = 12.sp)
                }
            }
        }
    }
    chosen?.let { n ->
        AlertDialog(
            onDismissRequest = { chosen = null }, containerColor = Color.White, shape = RoundedCornerShape(28.dp),
            title = { Text("Bu not ne olsun?") },
            confirmButton = { TextButton(onClick = { chosen = null; onRestore(n) }) { Text("Geri yükle") } },
            dismissButton = { TextButton(onClick = { chosen = null; onDelete(setOf(n.id)) }) { Text("Kalıcı sil", color = RED) } }
        )
    }
    if (empty) AlertDialog(
        onDismissRequest = { empty = false }, containerColor = Color.White, shape = RoundedCornerShape(28.dp),
        title = { Text("Çöp kutusu boşaltılsın mı?") }, text = { Text("${list.size} not kalıcı olarak silinecek.") },
        confirmButton = { TextButton(onClick = { empty = false; onDelete(list.map { it.id }.toSet()) }) { Text("Boşalt", color = RED) } },
        dismissButton = { TextButton(onClick = { empty = false }) { Text("Vazgeç") } }
    )
}

// ——— Simgeler ———

@Composable
private fun Ico(size: Dp, draw: androidx.compose.ui.graphics.drawscope.DrawScope.(Float) -> Unit) = Canvas(Modifier.size(size)) { draw(this.size.width) }

@Composable
private fun SparkleIcon(c: Color, size: Dp) = Ico(size) { w ->
    fun star(cx: Float, cy: Float, r: Float) = Path().apply {
        moveTo(cx, cy - r); quadraticTo(cx, cy, cx + r, cy); quadraticTo(cx, cy, cx, cy + r); quadraticTo(cx, cy, cx - r, cy); quadraticTo(cx, cy, cx, cy - r); close()
    }
    drawPath(star(w * 0.42f, w * 0.56f, w * 0.36f), c)
    drawPath(star(w * 0.8f, w * 0.2f, w * 0.16f), c)
}

@Composable
private fun MicIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawRoundRect(c, Offset(w * 0.36f, w * 0.1f), Size(w * 0.28f, w * 0.48f), CornerRadius(w * 0.14f))
    drawArc(c, 0f, 180f, false, Offset(w * 0.24f, w * 0.28f), Size(w * 0.52f, w * 0.44f), style = Stroke(w * 0.08f, cap = StrokeCap.Round))
    drawLine(c, Offset(w * 0.5f, w * 0.72f), Offset(w * 0.5f, w * 0.88f), w * 0.08f, StrokeCap.Round)
}

@Composable
private fun CameraIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawRoundRect(c, Offset(w * 0.1f, w * 0.28f), Size(w * 0.8f, w * 0.56f), CornerRadius(w * 0.12f), style = Stroke(w * 0.08f))
    drawRoundRect(c, Offset(w * 0.34f, w * 0.16f), Size(w * 0.32f, w * 0.14f), CornerRadius(w * 0.05f))
    drawCircle(c, w * 0.15f, Offset(w * 0.5f, w * 0.56f), style = Stroke(w * 0.08f))
}

@Composable
private fun BulletIcon(c: Color, size: Dp) = Ico(size) { w ->
    listOf(0.24f, 0.5f, 0.76f).forEach { y ->
        drawCircle(c, w * 0.06f, Offset(w * 0.18f, w * y))
        drawLine(c, Offset(w * 0.34f, w * y), Offset(w * 0.86f, w * y), w * 0.08f, StrokeCap.Round)
    }
}

@Composable
private fun CheckIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawRoundRect(c, Offset(w * 0.14f, w * 0.14f), Size(w * 0.72f, w * 0.72f), CornerRadius(w * 0.18f), style = Stroke(w * 0.08f))
    drawLine(c, Offset(w * 0.32f, w * 0.52f), Offset(w * 0.46f, w * 0.66f), w * 0.08f, StrokeCap.Round)
    drawLine(c, Offset(w * 0.46f, w * 0.66f), Offset(w * 0.7f, w * 0.36f), w * 0.08f, StrokeCap.Round)
}

@Composable
private fun GridIcon(c: Color, size: Dp) = Ico(size) { w ->
    for (x in listOf(0.14f, 0.54f)) for (y in listOf(0.14f, 0.54f))
        drawRoundRect(c, Offset(w * x, w * y), Size(w * 0.32f, w * 0.32f), CornerRadius(w * 0.08f), style = Stroke(w * 0.08f))
}

@Composable
private fun ListIcon(c: Color, size: Dp) = Ico(size) { w ->
    listOf(0.24f, 0.5f, 0.76f).forEach { y -> drawLine(c, Offset(w * 0.16f, w * y), Offset(w * 0.84f, w * y), w * 0.09f, StrokeCap.Round) }
}

/** Gizli notların ekranı: yalnızca parmak izi onaylanınca açılır, geri gelince kapanır. */
@Composable
private fun SecretNotes(list: List<Note>, onBack: () -> Unit, onOpen: (Note) -> Unit, onNew: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gorunum", Context.MODE_PRIVATE) }
    val grid = prefs.getBoolean("izgara", true)
    val live = list.filter { !it.trashed }.sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.modified })
    val listState = rememberLazyStaggeredGridState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassIcon(onBack) { Text("‹", fontSize = 26.sp, color = INK) }
                Text("Gizli notlar", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = INK, modifier = Modifier.padding(start = 12.dp))
            }
            NotesGrid(live, live.size, grid, emptySet(), onOpen = onOpen, onSelect = {}, state = listState)
        }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(24.dp).size(62.dp).shadow(14.dp, CircleShape, spotColor = ACCENT)
                .clip(CircleShape).background(ACCENT).clickable { onNew() },
            contentAlignment = Alignment.Center
        ) { Text("+", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Light) }
    }
}
