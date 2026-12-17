@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.barslan.notlar

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BG = Color(0xFFF5F4F0)
private val CARD = Color.White
private val INK = Color(0xFF1C1B1A)
private val MUTED = Color(0xFF8C8A85)
private val ACCENT = Color(0xFFF2A516)
private val turkish = Locale("tr", "TR")

class MainActivity : ComponentActivity() {
    private var request by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        request = intent?.getStringExtra("open")
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = ACCENT, background = BG, surface = CARD)) {
                Box(Modifier.fillMaxSize().background(BG).safeDrawingPadding()) {
                    NotesApp(request) { request = null }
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
    val now = Calendar()
    val same = SimpleDateFormat("yyyyMMdd", turkish)
    return when {
        same.format(Date(millis)) == same.format(Date(now)) -> SimpleDateFormat("HH:mm", turkish).format(Date(millis))
        SimpleDateFormat("yyyy", turkish).format(Date(millis)) == SimpleDateFormat("yyyy", turkish).format(Date(now)) ->
            SimpleDateFormat("d MMMM HH:mm", turkish).format(Date(millis))
        else -> SimpleDateFormat("d MMMM yyyy", turkish).format(Date(millis))
    }
}

private fun Calendar() = System.currentTimeMillis()

@Composable
private fun NotesApp(request: String?, onHandled: () -> Unit) {
    val context = LocalContext.current
    var notes by remember { mutableStateOf(Store.notes(context)) }
    var todos by remember { mutableStateOf(Store.todos(context)) }
    var tab by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Note?>(null) }
    var trash by remember { mutableStateOf(false) }
    var addingTodo by remember { mutableStateOf<Todo?>(null) }

    fun saveNotes(list: List<Note>) { notes = list; Store.saveNotes(context, list) }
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

    val current = editing
    if (current != null) {
        Editor(current, onDone = { saved ->
            editing = null
            if (saved == null) return@Editor
            val blank = saved.title.isBlank() && saved.body.isBlank()
            val rest = notes.filter { it.id != saved.id }
            saveNotes(if (blank) rest else listOf(saved) + rest)
        }, onDelete = {
            editing = null
            saveNotes(notes.map { if (it.id == current.id) it.copy(trashed = true) else it })
        })
        return
    }
    if (trash) {
        Trash(notes.filter { it.trashed }, onBack = { trash = false },
            onRestore = { n -> saveNotes(notes.map { if (it.id == n.id) it.copy(trashed = false) else it }) },
            onDelete = { ids -> saveNotes(notes.filter { it.id !in ids }) })
        return
    }

    var selected by remember { mutableStateOf(setOf<Long>()) }
    var query by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 16.dp), verticalAlignment = Alignment.Bottom) {
                if (selected.isNotEmpty()) {
                    Text("${selected.size} not seçildi", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = INK, modifier = Modifier.weight(1f))
                    TextButton(onClick = { selected = emptySet() }) { Text("Bitti", color = ACCENT, fontSize = 17.sp) }
                } else {
                    listOf("Notlar", "Yapılacaklar").forEachIndexed { i, t ->
                        Text(
                            t, Modifier.padding(end = 18.dp).clickable { tab = i },
                            fontSize = if (tab == i) 32.sp else 22.sp, fontWeight = FontWeight.Bold,
                            color = if (tab == i) INK else MUTED
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Box {
                        TextButton(onClick = { menu = true }) { Text("⋮", fontSize = 26.sp, color = INK) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Çöp kutusu") }, onClick = { menu = false; trash = true })
                            if (tab == 1) DropdownMenuItem(text = { Text("Tamamlananları sil") }, onClick = {
                                menu = false; saveTodos(todos.filter { !it.done })
                            })
                        }
                    }
                }
            }
            if (tab == 0) {
                BasicTextField(
                    query, { query = it }, singleLine = true,
                    textStyle = TextStyle(fontSize = 16.sp, color = INK), cursorBrush = SolidColor(ACCENT),
                    modifier = Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFFEAE8E2)).padding(horizontal = 20.dp, vertical = 12.dp),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text("🔍  Notlarda ara", color = MUTED, fontSize = 16.sp)
                        inner()
                    }
                )
                val live = notes.filter { !it.trashed }
                    .filter { query.isBlank() || it.title.contains(query, true) || it.body.contains(query, true) }
                    .sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.modified })
                NotesGrid(live, notes.count { !it.trashed }, selected, onOpen = {
                    if (selected.isEmpty()) editing = it
                    else selected = if (it.id in selected) selected - it.id else selected + it.id
                }, onSelect = { selected = selected + it.id })
            } else {
                Todos(todos, onToggle = { t -> saveTodos(todos.map { if (it.id == t.id) it.copy(done = !it.done) else it }) },
                    onEdit = { addingTodo = it }, onDelete = { t -> saveTodos(todos.filter { it.id != t.id }) })
            }
        }
        if (selected.isNotEmpty()) {
            val chosen = notes.filter { it.id in selected }
            val allPinned = chosen.all { it.pinned }
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(CARD).padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TextButton(onClick = {
                    saveNotes(notes.map { if (it.id in selected) it.copy(pinned = !allPinned) else it }); selected = emptySet()
                }) { Text(if (allPinned) "📌 Sabitlemeyi kaldır" else "📌 Sabitle", color = INK, fontSize = 16.sp) }
                TextButton(onClick = {
                    saveNotes(notes.map { if (it.id in selected) it.copy(trashed = true, pinned = false) else it }); selected = emptySet()
                }) { Text("🗑 Sil", color = Color(0xFFE0453A), fontSize = 16.sp) }
            }
        } else {
            Box(
                Modifier.align(Alignment.BottomEnd).padding(24.dp).size(62.dp).shadow(8.dp, CircleShape)
                    .clip(CircleShape).background(ACCENT).clickable {
                        if (tab == 0) editing = Note(0, "", "", System.currentTimeMillis()) else addingTodo = Todo(0, "", false, 0)
                    },
                contentAlignment = Alignment.Center
            ) { Text("+", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Light) }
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
private fun NotesGrid(list: List<Note>, total: Int, selected: Set<Long>, onOpen: (Note) -> Unit, onSelect: (Note) -> Unit) {
    if (list.isEmpty()) {
        Text(if (total == 0) "Henüz not yok. + ile ilk notunu yaz." else "Sonuç yok.", Modifier.padding(24.dp), color = MUTED)
        return
    }
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 110.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalItemSpacing = 10.dp
    ) {
        item(span = StaggeredGridItemSpan.FullLine) {
            Text("$total not", Modifier.padding(start = 8.dp, bottom = 4.dp), color = MUTED, fontSize = 13.sp)
        }
        items(list, key = { it.id }) { n ->
            val on = n.id in selected
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CARD)
                    .then(if (on) Modifier.border(2.dp, ACCENT, RoundedCornerShape(20.dp)) else Modifier)
                    .combinedClickable(onClick = { onOpen(n) }, onLongClick = { onSelect(n) })
                    .padding(16.dp)
            ) {
                if (n.title.isNotBlank()) Text(
                    n.title, color = INK, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (n.body.isNotBlank()) Text(
                    n.body, Modifier.padding(top = 6.dp), color = Color(0xFF55534E), fontSize = 14.sp,
                    lineHeight = 20.sp, maxLines = 8, overflow = TextOverflow.Ellipsis
                )
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(dateText(n.modified), color = MUTED, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    if (n.pinned) Text("📌", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun Editor(note: Note, onDone: (Note?) -> Unit, onDelete: () -> Unit) {
    var title by remember { mutableStateOf(note.title) }
    var body by remember { mutableStateOf(note.body) }
    val focus = remember { FocusRequester() }
    fun finish() {
        if (title == note.title && body == note.body && note.id != 0L) onDone(null)
        else onDone(note.copy(id = if (note.id == 0L) System.currentTimeMillis() else note.id,
            title = title.trim(), body = body.trimEnd(), modified = System.currentTimeMillis()))
    }
    BackHandler { finish() }
    LaunchedEffect(Unit) { if (note.id == 0L) focus.requestFocus() }
    Column(Modifier.fillMaxSize().background(CARD)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { finish() }) { Text("‹", fontSize = 34.sp, color = INK) }
            Spacer(Modifier.weight(1f))
            if (note.id != 0L) TextButton(onClick = onDelete) { Text("🗑", fontSize = 20.sp) }
            TextButton(onClick = { finish() }) { Text("✓", fontSize = 26.sp, color = ACCENT, fontWeight = FontWeight.Bold) }
        }
        Column(Modifier.padding(horizontal = 24.dp)) {
            BasicTextField(
                title, { title = it },
                textStyle = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, color = INK),
                cursorBrush = SolidColor(ACCENT), modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner -> if (title.isEmpty()) Text("Başlık", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC9C6BF)); inner() }
            )
            Text(
                "${dateText(note.modified)}  |  ${body.length} karakter",
                Modifier.padding(vertical = 10.dp), color = MUTED, fontSize = 13.sp
            )
            BasicTextField(
                body, { body = it },
                textStyle = TextStyle(fontSize = 17.sp, lineHeight = 26.sp, color = INK),
                cursorBrush = SolidColor(ACCENT), modifier = Modifier.fillMaxSize().focusRequester(focus),
                decorationBox = { inner -> if (body.isEmpty()) Text("Yazmaya başla", fontSize = 17.sp, color = Color(0xFFC9C6BF)); inner() }
            )
        }
    }
}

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
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp)).background(CARD)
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
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text("Sil") }, onClick = { menu = false; onDelete(t) })
            }
        }
    }
}

@Composable
private fun TodoDialog(t: Todo, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(t.text) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = CARD,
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
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹", fontSize = 34.sp, color = INK) }
            Text("Çöp kutusu", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = INK, modifier = Modifier.weight(1f))
            if (list.isNotEmpty()) TextButton(onClick = { empty = true }) { Text("Boşalt", color = Color(0xFFE0453A)) }
        }
        if (list.isEmpty()) Text("Çöp kutusu boş.", Modifier.padding(24.dp), color = MUTED)
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            items(list, key = { it.id }) { n ->
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(18.dp)).background(CARD)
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
            onDismissRequest = { chosen = null }, containerColor = CARD,
            title = { Text("Bu not ne olsun?") },
            confirmButton = { TextButton(onClick = { chosen = null; onRestore(n) }) { Text("Geri yükle") } },
            dismissButton = { TextButton(onClick = { chosen = null; onDelete(setOf(n.id)) }) { Text("Kalıcı sil", color = Color(0xFFE0453A)) } }
        )
    }
    if (empty) AlertDialog(
        onDismissRequest = { empty = false }, containerColor = CARD,
        title = { Text("Çöp kutusu boşaltılsın mı?") }, text = { Text("${list.size} not kalıcı olarak silinecek.") },
        confirmButton = { TextButton(onClick = { empty = false; onDelete(list.map { it.id }.toSet()) }) { Text("Boşalt", color = Color(0xFFE0453A)) } },
        dismissButton = { TextButton(onClick = { empty = false }) { Text("Vazgeç") } }
    )
}
