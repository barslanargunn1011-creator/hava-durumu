package com.barslan.galeri

import android.content.ContentResolver
import android.content.ContentValues
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size

data class Media(
    val id: Long, val uri: Uri, val video: Boolean, val date: Long,
    val albumId: Long, val album: String, val name: String, val size: Long,
    val favorite: Boolean, val trashed: Boolean, val folder: String = "", val duration: Long = 0
)

fun loadMedia(context: Context): List<Media> {
    val columns = arrayOf(
        "_id", "media_type", "date_added", "datetaken",
        "bucket_id", "bucket_display_name", "_display_name", "_size",
        "is_favorite", "is_trashed", "relative_path", "duration"
    )
    val list = mutableListOf<Media>()
    val args = Bundle().apply {
        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "media_type IN (1,3)")
        putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
    }
    context.contentResolver.query(
        MediaStore.Files.getContentUri("external"), columns, args, null
    )?.use { c ->
        while (c.moveToNext()) {
            val id = c.getLong(0)
            val video = c.getInt(1) == 3
            val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val taken = c.getLong(3)
            list.add(
                Media(
                    id, ContentUris.withAppendedId(base, id), video,
                    if (taken > 0) taken else c.getLong(2) * 1000,
                    c.getLong(4), c.getString(5) ?: "Diğer", c.getString(6) ?: "", c.getLong(7),
                    c.getInt(8) == 1, c.getInt(9) == 1, c.getString(10)?.trimEnd('/') ?: "", c.getLong(11)
                )
            )
        }
    }
    return list.sortedByDescending { it.date }
}

private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 6).toInt()) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

fun thumbnail(context: Context, uri: Uri): Bitmap? = cache.get(uri.toString())
    ?: runCatching { context.contentResolver.loadThumbnail(uri, Size(320, 320), null) }
        .getOrNull()?.also { cache.put(uri.toString(), it) }

fun fullImage(context: Context, uri: Uri): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        val longest = maxOf(info.size.width, info.size.height)
        if (longest > 3000) decoder.setTargetSampleSize((longest + 2999) / 3000)
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
}.getOrNull()

/** Başka bir uygulamadan açılan, listede bulunmayan dosya. */
fun externalMedia(context: Context, uri: Uri, type: String?): Media {
    val name = runCatching {
        context.contentResolver.query(uri, arrayOf("_display_name"), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment ?: ""
    val mime = type ?: context.contentResolver.getType(uri) ?: ""
    val video = mime.startsWith("video") ||
        name.substringAfterLast('.').lowercase() in setOf("mp4", "mkv", "mov", "3gp", "webm", "avi")
    return Media(-1, uri, video, 0, 0, "", name, 0, false, false)
}

/** Seçilenleri DCIM/ ya da Pictures/ altındaki bir albüm klasörüne kopyalar. */
fun copyToFolder(context: Context, items: List<Media>, folder: String): Int {
    val resolver = context.contentResolver
    var done = 0
    for (m in items) {
        val mime = resolver.getType(m.uri) ?: if (m.video) "video/mp4" else "image/jpeg"
        val base = if (m.video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, m.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val target = runCatching { resolver.insert(base, values) }.getOrNull() ?: continue
        val ok = runCatching {
            resolver.openInputStream(m.uri)!!.use { input ->
                resolver.openOutputStream(target)!!.use { input.copyTo(it) }
            }
            resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        }.isSuccess
        if (ok) done++ else runCatching { resolver.delete(target, null, null) }
    }
    return done
}
