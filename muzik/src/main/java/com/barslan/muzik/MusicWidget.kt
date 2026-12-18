package com.barslan.muzik

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Ana ekranda çalan şarkı: kapak, ad, ilerleme ve kontroller. */
open class MusicWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = drawMusicWidgets(context)
}
class MusicWideWidget : MusicWidget()
class MusicSquareWidget : MusicWidget()

private fun action(c: Context, what: String) = PendingIntent.getForegroundService(c, what.hashCode() + 100,
    Intent(c, MusicService::class.java).setAction(what), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

fun drawMusicWidgets(context: Context) {
    val c = context.applicationContext
    Thread {
        val manager = AppWidgetManager.getInstance(c)
        val song = Player.current
        val art = song?.let { runCatching { cover(c, it, 300) }.getOrNull() }
        val open = PendingIntent.getActivity(c, 0, Intent(c, MusicActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        for ((type, layout) in listOf(MusicWideWidget::class.java to R.layout.widget_music_wide, MusicSquareWidget::class.java to R.layout.widget_music_square)) {
            val ids = manager.getAppWidgetIds(ComponentName(c, type))
            if (ids.isEmpty()) continue
            val v = RemoteViews(c.packageName, layout)
            v.setTextViewText(R.id.title, song?.title ?: "Müzik")
            v.setTextViewText(R.id.artist, song?.let { it.artist.ifBlank { "Bilinmeyen sanatçı" } } ?: "Çalmak için dokun")
            if (art != null) v.setImageViewBitmap(R.id.cover, art) else v.setImageViewResource(R.id.cover, R.drawable.ic_note)
            v.setImageViewResource(R.id.play, if (Player.playing) R.drawable.ic_pause else R.drawable.ic_play)
            v.setProgressBar(R.id.bar, 1000, if (Player.duration > 0) (Player.position * 1000L / Player.duration).toInt() else 0, false)
            v.setOnClickPendingIntent(R.id.root, open)
            v.setOnClickPendingIntent(R.id.cover, open)
            if (song != null) {
                v.setOnClickPendingIntent(R.id.play, action(c, MusicService.TOGGLE))
                v.setOnClickPendingIntent(R.id.prev, action(c, MusicService.PREV))
                v.setOnClickPendingIntent(R.id.next, action(c, MusicService.NEXT))
            } else listOf(R.id.play, R.id.prev, R.id.next).forEach { v.setOnClickPendingIntent(it, open) }
            manager.updateAppWidget(ids, v)
        }
    }.start()
}
