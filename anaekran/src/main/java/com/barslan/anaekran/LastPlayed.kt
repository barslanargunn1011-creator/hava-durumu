package com.barslan.anaekran

// Bu dosya Matinee (github.com/Jarvis322/matinee, MIT, © 2026 Yiğit Can Polat) içindeki LastPlayed'dan uyarlandı.

/** Bir uygulamanın yarım bıraktığı içerik. */
data class LastPlayed(
    val packageName: String,
    val title: String,
    val subtitle: String?,
    val artworkPath: String?,
    val artworkIsSquare: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
    /** Uygulamanın kendi içerik bağlantısı; TV'nin Watch Next listesinden gelir. */
    val intentUri: String? = null,
) {
    val progress: Float?
        get() = if (durationMs > 0 && positionMs >= 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else null
}
