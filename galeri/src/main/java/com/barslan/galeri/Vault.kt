package com.barslan.galeri

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Gizli öğeler: dosyalara dokunulmaz, yalnızca bu uygulamanın listelerinden gizlenir.
 * Gizli albüm açılırken yalnızca parmak izi istenir.
 * Not: sistemin kendi galerisi ve widget'lar bu gizlemeyi görmez.
 */
object Vault {
    private const val PREFS = "gizli"

    /** Gizli albüm bu oturumda açıldı mı. Uygulama durdurulunca yeniden kilitlenir. */
    var unlocked by mutableStateOf(false)

    /** Parmak izi onaylanınca true olur; galeri gizli albümü açıp bunu sıfırlar. */
    var openNow by mutableStateOf(false)

    /** Cihaz kilidi istemini başlatır. Galeri ekranı bunu kurar. */
    var request: (() -> Unit)? = null

    /** Gizlenmiş öğelerin uri metinleri. Her değişimde yeni küme atanır, böylece ekran yenilenir. */
    var ids by mutableStateOf<Set<String>>(emptySet())
        private set

    fun load(c: Context) {
        ids = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet("ids", null)?.toSet().orEmpty()
    }

    fun hides(m: Media) = m.uri.toString() in ids

    fun hide(c: Context, uris: List<Uri>) {
        ids = ids + uris.map { it.toString() }
        save(c)
    }

    fun show(c: Context, uris: List<Uri>) {
        ids = ids - uris.map { it.toString() }.toSet()
        save(c)
    }

    private fun save(c: Context) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet("ids", ids.toHashSet()).apply()
    }
}
