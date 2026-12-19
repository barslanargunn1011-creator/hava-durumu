package com.barslan.notlar

import android.content.Context
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

data class Note(
    val id: Long, val title: String, val body: String, val modified: Long,
    val pinned: Boolean = false, val trashed: Boolean = false, val images: List<String> = emptyList(),
    /** Hatırlatıcı zamanı (epoch ms). 0 ise hatırlatıcı yok. */
    val reminder: Long = 0L
)

data class Todo(val id: Long, val text: String, val done: Boolean, val created: Long)

/** Notlar ve görevler uygulamanın kendi klasöründe JSON olarak saklanır. */
object Store {
    private fun file(context: Context, name: String) = File(context.filesDir, name)

    @Synchronized
    fun notes(context: Context): List<Note> = read(context, "notes.json").map {
        Note(
            it.getLong("id"), it.optString("title"), it.optString("body"), it.getLong("modified"),
            it.optBoolean("pinned"), it.optBoolean("trashed"),
            it.optJSONArray("images")?.let { a -> (0 until a.length()).map { i -> a.getString(i) } } ?: emptyList(),
            it.optLong("reminder", 0L)
        )
    }

    @Synchronized
    fun saveNotes(context: Context, list: List<Note>) = write(context, "notes.json", list.map {
        JSONObject().put("id", it.id).put("title", it.title).put("body", it.body)
            .put("modified", it.modified).put("pinned", it.pinned).put("trashed", it.trashed).put("images", JSONArray(it.images))
            .put("reminder", it.reminder)
    })

    @Synchronized
    fun todos(context: Context): List<Todo> = read(context, "todos.json").map {
        Todo(it.getLong("id"), it.optString("text"), it.optBoolean("done"), it.getLong("created"))
    }

    @Synchronized
    fun saveTodos(context: Context, list: List<Todo>) = write(context, "todos.json", list.map {
        JSONObject().put("id", it.id).put("text", it.text).put("done", it.done).put("created", it.created)
    })

    // Gizli notlar ayrı dosyada tutulur; ana listeye, widget'lara ve hatırlatıcılara hiç girmez.
    @Synchronized
    fun secretNotes(context: Context): List<Note> = read(context, "secret_notes.json").map {
        Note(
            it.getLong("id"), it.optString("title"), it.optString("body"), it.getLong("modified"),
            it.optBoolean("pinned"), false, it.optJSONArray("images")?.let { a -> (0 until a.length()).map { i -> a.getString(i) } } ?: emptyList(),
            0L
        )
    }

    @Synchronized
    fun saveSecretNotes(context: Context, list: List<Note>) = write(context, "secret_notes.json", list.map {
        JSONObject().put("id", it.id).put("title", it.title).put("body", it.body)
            .put("modified", it.modified).put("pinned", it.pinned).put("trashed", false).put("images", JSONArray(it.images))
    })

    private fun read(context: Context, name: String): List<JSONObject> = runCatching {
        val a = JSONArray(file(context, name).readText())
        (0 until a.length()).map { a.getJSONObject(it) }
    }.getOrDefault(emptyList())

    private fun write(context: Context, name: String, list: List<JSONObject>) {
        // Önce geçici dosyaya yazılır, sonra yerine konur; yarıda kesilirse eski kayıt bozulmaz
        val tmp = file(context, "$name.tmp")
        tmp.writeText(JSONArray(list).toString())
        tmp.renameTo(file(context, name))
        refreshWidgets(context)
    }
}
