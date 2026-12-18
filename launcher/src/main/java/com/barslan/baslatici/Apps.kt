package com.barslan.baslatici

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.MediaStore
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.text.Collator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

data class App(
    val label: String,
    val comp: ComponentName,
    val key: String,
    val pkg: String,
    val category: Int,
    val system: Boolean,
    val icon: ImageBitmap
)

object Apps {
    val list = MutableStateFlow<List<App>>(emptyList())
    val version = MutableStateFlow(0)
    private val iconByPkg = HashMap<String, Bitmap>()

    suspend fun load(ctx: Context, themed: Boolean) = withContext(Dispatchers.Default) {
        val la = ctx.getSystemService(LauncherApps::class.java)
        val dm = ctx.resources.displayMetrics
        val px = (dm.density * 72).toInt()
        val collator = Collator.getInstance(TR)
        val items = runCatching { la.getActivityList(null, Process.myUserHandle()) }.getOrDefault(emptyList())
            .filter { it.componentName.packageName != ctx.packageName }
            .mapNotNull { info ->
                runCatching {
                    val bmp = render(info.getIcon(dm.densityDpi), px, themed)
                    synchronized(iconByPkg) { iconByPkg[info.componentName.packageName] = bmp }
                    val ai = info.applicationInfo
                    App(
                        label = info.label?.toString().orEmpty().ifBlank { info.componentName.packageName },
                        comp = info.componentName,
                        key = info.componentName.flattenToString(),
                        pkg = info.componentName.packageName,
                        category = ai.category,
                        system = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                        icon = bmp.asImageBitmap()
                    )
                }.getOrNull()
            }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
        list.value = items
    }

    fun iconFor(ctx: Context, pkg: String): Bitmap? {
        synchronized(iconByPkg) { iconByPkg[pkg]?.let { return it } }
        return runCatching {
            val d = ctx.packageManager.getApplicationIcon(pkg)
            render(d, (ctx.resources.displayMetrics.density * 48).toInt(), false).also {
                synchronized(iconByPkg) { iconByPkg[pkg] = it }
            }
        }.getOrNull()
    }

    fun labelFor(ctx: Context, pkg: String): String = list.value.firstOrNull { it.pkg == pkg }?.label
        ?: runCatching {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)

    /** Simgeyi HyperOS tarzı süper elips içine çizer. */
    fun render(d: Drawable, size: Int, themed: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val e = (size * 0.25f).toInt()
        if (d is AdaptiveIconDrawable) {
            val mono = if (themed && Build.VERSION.SDK_INT >= 33) d.monochrome else null
            if (mono != null) {
                c.drawColor(0xFFE6EDF7.toInt())
                mono.colorFilter = PorterDuffColorFilter(0xFF2E4A70.toInt(), PorterDuff.Mode.SRC_IN)
                mono.setBounds(-e, -e, size + e, size + e)
                mono.draw(c)
            } else {
                val bg = d.background
                if (bg != null) {
                    bg.setBounds(-e, -e, size + e, size + e)
                    bg.draw(c)
                } else {
                    c.drawColor(android.graphics.Color.WHITE)
                }
                d.foreground?.let {
                    it.setBounds(-e, -e, size + e, size + e)
                    it.draw(c)
                }
            }
        } else {
            c.drawColor(android.graphics.Color.WHITE)
            val pad = (size * 0.14f).toInt()
            val old = d.copyBounds()
            d.setBounds(pad, pad, size - pad, size - pad)
            d.draw(c)
            d.bounds = old
            if (themed) {
                val p = Paint().apply { color = 0x18000000 }
                c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
            }
        }
        // Süper elipsin dışını temizle (kenarlar yumuşak)
        val path = Path()
        squirclePoints(size.toFloat(), size.toFloat()).forEachIndexed { i, (x, y) ->
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        path.fillType = Path.FillType.INVERSE_WINDING
        val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        c.drawPath(path, clear)
        return bmp
    }

    fun launch(ctx: Context, app: App, view: View? = null, bounds: Rect? = null) {
        val opts = if (view != null && bounds != null && bounds.width() > 0) {
            ActivityOptions.makeScaleUpAnimation(view, bounds.left, bounds.top, bounds.width(), bounds.height()).toBundle()
        } else null
        runCatching {
            ctx.getSystemService(LauncherApps::class.java).startMainActivity(app.comp, Process.myUserHandle(), bounds, opts)
        }.recoverCatching {
            ctx.startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(app.comp)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED), opts
            )
        }.onFailure {
            Toast.makeText(ctx, "Uygulama açılamadı", Toast.LENGTH_SHORT).show()
        }
        Prefs(ctx).addRecent(app.key)
    }

    fun openPackage(ctx: Context, pkg: String): Boolean {
        val i = runCatching { ctx.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull() ?: return false
        return runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    fun info(ctx: Context, pkg: String) = runCatching {
        ctx.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun uninstall(ctx: Context, pkg: String) = runCatching {
        @Suppress("DEPRECATION")
        ctx.startActivity(
            Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Uzun basınca çıkan kısayollar (yalnızca varsayılan başlatıcıyken çalışır). */
    fun shortcuts(ctx: Context, pkg: String): List<ShortcutInfo> = runCatching {
        val la = ctx.getSystemService(LauncherApps::class.java)
        if (!la.hasShortcutHostPermission()) error("izin yok")
        val q = LauncherApps.ShortcutQuery().setPackage(pkg).setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
        )
        (la.getShortcuts(q, Process.myUserHandle()) ?: emptyList()).sortedBy { it.rank }.take(4)
    }.getOrDefault(emptyList())

    fun shortcutIcon(ctx: Context, s: ShortcutInfo): ImageBitmap? = runCatching {
        val la = ctx.getSystemService(LauncherApps::class.java)
        val d = la.getShortcutIconDrawable(s, ctx.resources.displayMetrics.densityDpi) ?: error("simge yok")
        val px = (ctx.resources.displayMetrics.density * 32).toInt()
        render(d, px, false).asImageBitmap()
    }.getOrNull()

    fun startShortcut(ctx: Context, s: ShortcutInfo) = runCatching {
        ctx.getSystemService(LauncherApps::class.java).startShortcut(s, null, null)
    }

    fun defaultDock(ctx: Context, apps: List<App>): List<String> {
        val pm = ctx.packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        )
        val out = mutableListOf<String>()
        for (i in intents) {
            val pkg = runCatching { pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName }.getOrNull()
            val app = apps.firstOrNull { it.pkg == pkg }
            if (app != null && app.key !in out) out += app.key
        }
        if (out.size < 4) out += apps.map { it.key }.filter { it !in out }.take(4 - out.size)
        return out
    }
}

@SuppressLint("WrongConstant")
fun expandShade(ctx: Context, settings: Boolean) {
    runCatching {
        val sb = ctx.getSystemService("statusbar") ?: return
        val cls = Class.forName("android.app.StatusBarManager")
        val m = cls.getMethod(if (settings) "expandSettingsPanel" else "expandNotificationsPanel")
        m.invoke(sb)
    }
}
