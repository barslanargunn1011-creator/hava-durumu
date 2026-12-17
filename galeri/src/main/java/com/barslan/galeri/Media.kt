package com.barslan.galeri

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size

data class Media(
    val id: Long, val uri: Uri, val video: Boolean, val date: Long,
    val albumId: Long, val album: String, val name: String, val size: Long
)

fun loadMedia(context: Context): List<Media> {
    val columns = arrayOf(
        "_id", "media_type", "date_added", "datetaken",
        "bucket_id", "bucket_display_name", "_display_name", "_size"
    )
    val list = mutableListOf<Media>()
    context.contentResolver.query(
        MediaStore.Files.getContentUri("external"), columns, "media_type IN (1,3)", null, null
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
                    c.getLong(4), c.getString(5) ?: "Diğer", c.getString(6) ?: "", c.getLong(7)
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
