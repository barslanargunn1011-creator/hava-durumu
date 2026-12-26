package com.barslan.tv

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.widget.Toast

/**
 * BuGök kendini güncelleyince Android uygulamayı kapatır ve TV kendi ekranına döner.
 * Güncelleme BuGök açıkken başladıysa kurulumdan sonra ana ekran yeniden öne getirilir.
 * Android arka plandan ekran açmaya yalnızca "diğer uygulamaların üzerinde göster" izniyle (ya da BuGök varsayılan ana ekransa) izin verir.
 */
object Comeback {
    private const val WINDOW = 15 * 60_000L
    private val main = Handler(Looper.getMainLooper())

    /** Kurulum başlamadan hemen önce. */
    fun mark(c: Context) {
        // commit: süreç az sonra kapatılacağı için diske hemen yazılmalı
        Prefs(c).setComeback(System.currentTimeMillis())
    }

    private fun waiting(c: Context): Boolean {
        val at = Prefs(c).comeback
        return at > 0 && System.currentTimeMillis() - at in 0..WINDOW
    }

    /** Kurulum bitti. TV'nin "yüklendi" ekranı üstte kalabildiği için birkaç kez denenir; BuGök görünür olunca durur. */
    fun afterUpdate(c: Context, force: Boolean = false) {
        val ctx = c.applicationContext
        if (force && !waiting(ctx)) mark(ctx)
        if (!waiting(ctx)) return
        for (delay in listOf(0L, 1500L, 4000L)) main.postDelayed({
            if (waiting(ctx) && !MainActivity.visible) runCatching {
                ctx.startActivity(
                    Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                )
            }.onFailure { Log.w("Comeback", "Ana ekran açılamadı", it) }
        }, delay)
    }

    /** Ana ekran göründü: güncelleme gerçekten bittiyse iş tamam; izin yoksa bir kez nereden açılacağını söyler. */
    fun shown(c: Context) {
        val at = Prefs(c).comeback
        if (at == 0L) return
        val updated = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        if (updated < at && System.currentTimeMillis() - at < WINDOW) return
        Prefs(c).setComeback(0)
        if (updated >= at && !allowed(c)) {
            Toast.makeText(c, "Güncellemeden sonra burada kalmak için: Ayarlar › Güncelleme › Ana ekrana dön iznini aç", Toast.LENGTH_LONG).show()
        }
    }

    fun allowed(c: Context) = Settings.canDrawOverlays(c)

    fun openPermission(s: LauncherState, c: Context) {
        val uri = android.net.Uri.parse("package:${c.packageName}")
        s.start(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, uri), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
    }

    /**
     * Güncelleme başlamadan önce: izin yoksa izin ekranını açar ve true döner; güncelleme bir sonraki basışta başlar.
     * İzin ekranı olmayan ya da izin verilmeyen TV'de güncelleme engellenmesin diye günde en çok bir kez sorar.
     */
    fun askFirst(s: LauncherState, c: Context): Boolean {
        val prefs = Prefs(c)
        if (allowed(c) || System.currentTimeMillis() - prefs.comebackAsked < 86_400_000L) return false
        prefs.comebackAsked = System.currentTimeMillis()
        Toast.makeText(c, "Güncelleme bitince ana ekrana dönmek için BuGök'e izin ver, sonra Güncelleme'ye yeniden bas", Toast.LENGTH_LONG).show()
        openPermission(s, c)
        return true
    }
}
