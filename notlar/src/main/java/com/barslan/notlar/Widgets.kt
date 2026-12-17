package com.barslan.notlar

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.view.View
import android.widget.RemoteViews

class NoteWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = refreshWidgets(c)
}
class NotesWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = refreshWidgets(c)
}
class QuickWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = refreshWidgets(c)
}
open class TodoWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = refreshWidgets(c)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == TOGGLE) {
            val id = intent.getLongExtra("id", -1)
            Store.saveTodos(context, Store.todos(context).map { if (it.id == id) it.copy(done = !it.done) else it })
        } else super.onReceive(context, intent)
    }

    companion object { const val TOGGLE = "com.barslan.notlar.TOGGLE" }
}

class NoteTallWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = refreshWidgets(c)
}
class NotesMidWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = refreshWidgets(c)
}
class NotesTallWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = refreshWidgets(c)
}
class TodoMidWidget : TodoWidget()
class TodoTallWidget : TodoWidget()

private fun open(context: Context, what: String): PendingIntent = PendingIntent.getActivity(
    context, what.hashCode(),
    Intent(context, MainActivity::class.java).putExtra("open", what)
        .setData(Uri.parse("notlar://$what"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
)

private fun ids(context: Context, vararg types: Class<*>) = types.flatMap {
    AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, it)).toList()
}.toIntArray()

private val noteRows = listOf(
    intArrayOf(R.id.n0, R.id.nt0, R.id.nb0), intArrayOf(R.id.n1, R.id.nt1, R.id.nb1), intArrayOf(R.id.n2, R.id.nt2, R.id.nb2)
)
private val todoRows = listOf(
    intArrayOf(R.id.t0, R.id.tc0, R.id.tx0), intArrayOf(R.id.t1, R.id.tc1, R.id.tx1),
    intArrayOf(R.id.t2, R.id.tc2, R.id.tx2), intArrayOf(R.id.t3, R.id.tc3, R.id.tx3)
)

fun refreshWidgets(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    val notes = Store.notes(context).filter { !it.trashed }
        .sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.modified })
    fun titleOf(n: Note) = n.title.ifBlank { n.body.lineSequence().firstOrNull().orEmpty() }
    fun bodyOf(n: Note) = if (n.title.isBlank()) n.body.lineSequence().drop(1).joinToString(" ") else n.body

    ids(context, NoteWidget::class.java, NoteTallWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(context.packageName, R.layout.widget_note)
        val n = notes.firstOrNull()
        v.setTextViewText(R.id.title, n?.let(::titleOf) ?: "Not yok")
        v.setTextViewText(R.id.body, n?.let(::bodyOf) ?: "Yeni bir not yazmak için dokun.")
        v.setTextViewText(R.id.date, if (n?.pinned == true) "📌 Sabit not" else "Son not")
        v.setOnClickPendingIntent(R.id.root, open(context, n?.let { "note:${it.id}" } ?: "new_note"))
        manager.updateAppWidget(list, v)
    }
    ids(context, NotesWidget::class.java, NotesMidWidget::class.java, NotesTallWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(context.packageName, R.layout.widget_notes)
        v.setTextViewText(R.id.count, "${notes.size} not")
        noteRows.forEachIndexed { i, (row, t, b) ->
            val n = notes.getOrNull(i)
            v.setViewVisibility(row, if (n == null) View.GONE else View.VISIBLE)
            if (n != null) {
                v.setTextViewText(t, titleOf(n))
                v.setTextViewText(b, bodyOf(n).ifBlank { " " })
                v.setOnClickPendingIntent(row, open(context, "note:${n.id}"))
            }
        }
        v.setViewVisibility(R.id.empty, if (notes.isEmpty()) View.VISIBLE else View.GONE)
        v.setOnClickPendingIntent(R.id.add, open(context, "new_note"))
        v.setOnClickPendingIntent(R.id.root, open(context, "home"))
        manager.updateAppWidget(list, v)
    }
    ids(context, QuickWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(context.packageName, R.layout.widget_quick)
        v.setOnClickPendingIntent(R.id.note, open(context, "new_note"))
        v.setOnClickPendingIntent(R.id.todo, open(context, "new_todo"))
        manager.updateAppWidget(list, v)
    }
    ids(context, TodoWidget::class.java, TodoMidWidget::class.java, TodoTallWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val todos = Store.todos(context).sortedBy { it.done }
        val v = RemoteViews(context.packageName, R.layout.widget_todo)
        v.setTextViewText(R.id.count, "${todos.count { !it.done }} kaldı")
        todoRows.forEachIndexed { i, (row, check, text) ->
            val t = todos.getOrNull(i)
            v.setViewVisibility(row, if (t == null) View.GONE else View.VISIBLE)
            if (t != null) {
                v.setTextViewText(text, t.text)
                v.setInt(text, "setPaintFlags", if (t.done) Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG else Paint.ANTI_ALIAS_FLAG)
                v.setTextColor(text, if (t.done) 0xFF9A978F.toInt() else 0xFF1C1B1A.toInt())
                v.setImageViewResource(check, if (t.done) R.drawable.check_on else R.drawable.check_off)
                val toggle = PendingIntent.getBroadcast(
                    context, t.id.toInt(),
                    Intent(context, TodoWidget::class.java).setAction(TodoWidget.TOGGLE).putExtra("id", t.id)
                        .setData(Uri.parse("notlar://todo/${t.id}")),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                v.setOnClickPendingIntent(row, toggle)
            }
        }
        v.setViewVisibility(R.id.empty, if (todos.isEmpty()) View.VISIBLE else View.GONE)
        v.setOnClickPendingIntent(R.id.add, open(context, "new_todo"))
        v.setOnClickPendingIntent(R.id.header, open(context, "todos"))
        manager.updateAppWidget(list, v)
    }
}
