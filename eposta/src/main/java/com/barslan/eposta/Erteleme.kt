package com.barslan.eposta

import android.content.Context
import java.util.Calendar

/** E-postayı belli bir zamana kadar listeden gizler. */
object Erteleme {
    private const val DOSYA = "ertele"

    /** 1: bir saat sonra, 2: yarın sabah 09:00, 3: bir hafta sonra. */
    fun zaman(tur: Int): Long {
        val simdi = System.currentTimeMillis()
        return when (tur) {
            1 -> simdi + 60 * 60 * 1000L
            2 -> Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1); set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            else -> simdi + 7 * 24 * 60 * 60 * 1000L
        }
    }

    fun ertele(c: Context, anahtar: String, zaman: Long) = c.getSharedPreferences(DOSYA, 0).edit().putLong(anahtar, zaman).apply()

    /** Süresi dolmamış erteleme varsa true; biten erteleme kendiliğinden silinir. */
    fun gizli(c: Context, anahtar: String): Boolean {
        val p = c.getSharedPreferences(DOSYA, 0)
        val z = p.getLong(anahtar, 0L)
        if (z == 0L) return false
        if (z <= System.currentTimeMillis()) { p.edit().remove(anahtar).apply(); return false }
        return true
    }
}
