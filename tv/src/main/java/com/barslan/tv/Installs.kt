package com.barslan.tv

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap

/** Şu an yüklenen (henüz kurulu olmayan) uygulama. */
class Installing(val sessionId: Int, val pkg: String) {
    var label by mutableStateOf("")
    var art by mutableStateOf<Art?>(null)
    /** 0..1 */
    var progress by mutableStateOf(0f)
    /** İndirme başladı mı; başlamadıysa sırada bekliyor. */
    var active by mutableStateOf(false)

    /** Kuruldu; kutu ışığı geçene kadar kısa süre daha görünür. */
    var done by mutableStateOf(false)
    /** Bitiş işlemi başladı; iki kez çalışmasın. */
    var finishing = false
    /** Kumanda odağı bu kutuda mı. */
    var focused = false

    val app: TvApp get() = TvApp(pkg, label.ifBlank { "Uygulama" }, ComponentName(pkg, pkg), true)
}

/**
 * Play Store'un (ve diğer mağazaların) kurulum oturumlarını izler. Yalnızca yeni kurulumlar listelenir;
 * kurulu uygulamaların güncellemeleri ana ekranda görünmez.
 */
class Installs(private val ctx: Context, private val onInstalled: (Installing) -> Unit) {
    val items = mutableStateListOf<Installing>()

    private val handler = Handler(Looper.getMainLooper())
    private val installer = ctx.packageManager.packageInstaller
    private val launcherApps = ctx.getSystemService(LauncherApps::class.java)

    private val callback = object : PackageInstaller.SessionCallback() {
        override fun onCreated(sessionId: Int) = refresh(sessionId)
        // Mağaza ad ve simgeyi oturum açıldıktan sonra ekler.
        override fun onBadgingChanged(sessionId: Int) = refresh(sessionId)
        override fun onActiveChanged(sessionId: Int, active: Boolean) = refresh(sessionId)
        override fun onProgressChanged(sessionId: Int, progress: Float) {
            val item = items.firstOrNull { it.sessionId == sessionId }
            if (item == null) refresh(sessionId)
            else {
                item.progress = progress.coerceIn(0f, 1f)
                item.active = true
            }
        }
        override fun onFinished(sessionId: Int, success: Boolean) {
            val item = items.firstOrNull { it.sessionId == sessionId } ?: return
            if (success) {
                item.progress = 1f
                onInstalled(item)
            } else items.remove(item)
        }
    }

    fun start() {
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) launcherApps.registerPackageInstallerSessionCallback({ handler.post(it) }, callback)
            else installer.registerSessionCallback(callback, handler)
        }.onFailure { Log.w("Installs", "Kurulumlar izlenemiyor", it) }
        // Launcher açılmadan önce başlamış indirmeler. Bekleyen eski oturumlar alınmaz.
        runCatching {
            val all = if (Build.VERSION.SDK_INT >= 29) launcherApps.allPackageInstallerSessions else installer.allSessions
            all.filter { it.isActive }.forEach { put(it) }
        }.onFailure { Log.w("Installs", "Kurulum listesi okunamadı", it) }
    }

    fun stop() {
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) launcherApps.unregisterPackageInstallerSessionCallback(callback)
            else installer.unregisterSessionCallback(callback)
        }
    }

    fun remove(item: Installing) {
        items.remove(item)
    }

    private fun refresh(sessionId: Int) {
        runCatching { installer.getSessionInfo(sessionId) }.getOrNull()?.let { put(it) }
    }

    private fun put(info: PackageInstaller.SessionInfo) {
        val pkg = info.appPackageName ?: return
        if (pkg == ctx.packageName || Device.installed(ctx, pkg)) return
        val item = items.firstOrNull { it.sessionId == info.sessionId } ?: Installing(info.sessionId, pkg).also {
            // Yeniden denenen kurulum eskisinin yerini alır; aynı paket iki kez görünmez.
            items.removeAll { old -> old.pkg == pkg }
            items.add(it)
        }
        info.appLabel?.toString()?.takeIf { it.isNotBlank() }?.let { item.label = it }
        item.progress = info.progress.coerceIn(0f, 1f)
        item.active = info.isActive || info.progress > 0f
        if (item.art == null) {
            runCatching { info.appIcon }.getOrNull()?.asImageBitmap()?.let { item.art = Art(null, it, Apps.dominant(it)) }
        }
    }

    companion object {
        /** Uygulamanın mağaza sayfası; indirme oradan iptal edilebilir. */
        fun storeIntent(pkg: String) = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
    }
}
