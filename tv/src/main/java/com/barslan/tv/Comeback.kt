package com.barslan.tv

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.widget.Toast

/**
 * Prizma Home kendini güncelleyince Android uygulamayı kapatır ve TV kendi ekranına döner.
 * Güncelleme Prizma Home açıkken başladıysa kurulumdan sonra ana ekran yeniden öne getirilir.
 * Android arka plandan ekran açmaya yalnızca "diğer uygulamaların üzerinde göster" izniyle (ya da Prizma Home varsayılan ana ekransa) izin verir.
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

    /** Kurulumdan hemen önce TV Tarayıcı'daki "Prizma Home güncelleniyor" ekranını öne getirir (arka plan iş parçacığında çağrılır). */
    fun cover(c: Context) {
        val before = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        val i = Intent().setClassName("com.barslan.tvtarayici", "com.barslan.tvtarayici.UpdateCover")
            .putExtra("before", before).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (c.packageManager.resolveActivity(i, 0) == null) return
        // Ekran çizilmeden kurulum başlarsa altta kalan uygulama yine görünür
        if (runCatching { c.startActivity(i) }.isSuccess) Thread.sleep(1500)
    }

    /** Kurulum olmadı: örtü ekranında kalınmasın. */
    fun failed(c: Context) {
        Prefs(c).setComeback(0)
        if (!MainActivity.visible) open(c.applicationContext)
    }

    /** Kurulumdan sonra bu anlarda bakılır (ms); örtü ekranı açılamazsa yedek yol budur. */
    private val CHECKS = listOf(0L, 700L, 1500L, 2500L, 4000L, 6000L, 8500L, 12_000L)
    private var running = false

    /**
     * Kurulum bitti. Prizma Home'un kapanması sürerken TV altta kalan uygulamayı (YouTube gibi) sonradan öne getirebiliyor;
     * bu yüzden ilk görünmede bırakılmaz, 12 saniye boyunca arkada kaldıkça yeniden öne alınır.
     */
    fun afterUpdate(c: Context, force: Boolean = false) {
        val ctx = c.applicationContext
        if (running) return
        if (force && !waiting(ctx)) mark(ctx)
        if (!waiting(ctx)) {
            return
        }
        running = true
        var tries = 0
        for (delay in CHECKS) main.postDelayed({
            if (running && !MainActivity.visible) {
                tries++
                open(ctx)
            }
            if (running && delay == CHECKS.last()) main.postDelayed({
                log(ctx, "$tries deneme, " + (if (MainActivity.visible) "ana ekran açıldı" else "ana ekran öne gelmedi") + if (allowed(ctx)) "" else ", izin kapalı")
                stop(ctx)
            }, 1000)
        }, delay)
    }

    private fun open(ctx: Context) {
        val i = Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        runCatching { ctx.startActivity(i) }.onFailure { Log.w("Comeback", "Ana ekran açılamadı", it) }
    }

    /** Kullanıcı kendisi başka yere geçti (uygulama açtı): artık önüne çıkılmaz. */
    fun userLeft(c: Context) {
        if (running) {
            log(c, "ana ekran açıldı, sonra uygulama değiştirildi")
            stop(c)
        }
    }

    private fun stop(c: Context) {
        running = false
        Prefs(c).setComeback(0)
    }

    /** Ayarlar › Güncelleme'de görünür: TV'de ne olduğunu anlamak için. */
    private fun log(c: Context, text: String) {
        val time = java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale("tr", "TR")).format(java.util.Date())
        Prefs(c).comebackLog = "$time · $text"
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
        Toast.makeText(c, "Güncelleme bitince ana ekrana dönmek için Prizma Home'a izin ver, sonra Güncelleme'ye yeniden bas", Toast.LENGTH_LONG).show()
        openPermission(s, c)
        return true
    }
}
