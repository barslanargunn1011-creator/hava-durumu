package com.barslan.tv

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.util.Locale

data class TvApp(
    val pkg: String,
    val label: String,
    val component: ComponentName,
    val leanback: Boolean,
)

/** [tint]: uygulamanın baskın rengi; odakta cam ve ortam ışığı bu renge döner. */
class Art(
    val banner: ImageBitmap?, val icon: ImageBitmap?, val tint: androidx.compose.ui.graphics.Color?,
    /** Banner'ın kenarları açık renk mi: beyaz odak çerçevesi görünmez, siyah çizilir. */
    val lightEdge: Boolean = false,
)

object Apps {
    private val trLocale = Locale("tr")

    /** Yüklü uygulamalar: önce TV (leanback) uygulamaları, sonra telefon uygulamaları; paket başına bir tane. */
    fun load(ctx: Context): List<TvApp> {
        val pm = ctx.packageManager
        val result = LinkedHashMap<String, TvApp>()
        fun add(category: String, leanback: Boolean) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
            val list: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= 33) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
            for (ri in list) {
                val ai = ri.activityInfo ?: continue
                if (ai.packageName == ctx.packageName || result.containsKey(ai.packageName)) continue
                result[ai.packageName] = TvApp(
                    pkg = ai.packageName,
                    label = ri.loadLabel(pm).toString(),
                    component = ComponentName(ai.packageName, ai.name),
                    leanback = leanback,
                )
            }
        }
        add(Intent.CATEGORY_LEANBACK_LAUNCHER, true)
        add(Intent.CATEGORY_LAUNCHER, false)
        return result.values.sortedBy { it.label.lowercase(trLocale) }
    }

    fun loadArt(ctx: Context, app: TvApp): Art {
        val pm = ctx.packageManager
        val banner = runCatching { pm.getActivityBanner(app.component) ?: pm.getApplicationBanner(app.pkg) }.getOrNull()
        val icon = runCatching { pm.getActivityIcon(app.component) }.getOrNull()
        val b = banner?.let { bitmap(it, 320, 180) }
        val i = icon?.let { bitmap(it, 144, 144) }
        return Art(b, i, null, b?.let { lightEdge(it) } ?: false)
    }

    /** Görselin kenar pikselleri çoğunlukla açık renkli mi? */
    private fun lightEdge(img: ImageBitmap): Boolean = runCatching {
        val src = img.asAndroidBitmap().let {
            if (it.config == android.graphics.Bitmap.Config.HARDWARE) it.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else it
        }
        val small = android.graphics.Bitmap.createScaledBitmap(src, 16, 9, true)
        var light = 0; var n = 0
        for (x in 0 until 16) for (y in 0 until 9) {
            if (x != 0 && x != 15 && y != 0 && y != 8) continue
            n++
            val c = small.getPixel(x, y)
            val lum = 0.299f * android.graphics.Color.red(c) + 0.587f * android.graphics.Color.green(c) + 0.114f * android.graphics.Color.blue(c)
            if (android.graphics.Color.alpha(c) > 128 && lum > 170f) light++
        }
        light * 2 >= n
    }.getOrDefault(false)

    private fun bitmap(d: Drawable, fallbackW: Int, fallbackH: Int): ImageBitmap? = runCatching {
        val w = d.intrinsicWidth.takeIf { it > 0 } ?: fallbackW
        val h = d.intrinsicHeight.takeIf { it > 0 } ?: fallbackH
        d.toBitmap(w, h).asImageBitmap()
    }.getOrNull()

    /** Görselin ortalama rengi, cam için biraz canlandırılmış. */
    private fun dominant(img: ImageBitmap): androidx.compose.ui.graphics.Color? = runCatching {
        val small = android.graphics.Bitmap.createScaledBitmap(img.asAndroidBitmap(), 8, 8, true)
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (x in 0 until 8) for (y in 0 until 8) {
            val c = small.getPixel(x, y)
            if (android.graphics.Color.alpha(c) < 128) continue
            r += android.graphics.Color.red(c); g += android.graphics.Color.green(c); b += android.graphics.Color.blue(c); n++
        }
        if (n == 0) return null
        val hsv = FloatArray(3)
        android.graphics.Color.RGBToHSV((r / n).toInt(), (g / n).toInt(), (b / n).toInt(), hsv)
        hsv[1] = (hsv[1] * 1.3f).coerceIn(0.25f, 0.85f)
        hsv[2] = hsv[2].coerceIn(0.45f, 0.9f)
        androidx.compose.ui.graphics.Color(android.graphics.Color.HSVToColor(hsv))
    }.getOrNull()

    fun launch(ctx: Context, app: TvApp): Boolean {
        val pm = ctx.packageManager
        val intent = (if (app.leanback) pm.getLeanbackLaunchIntentForPackage(app.pkg) else null)
            ?: pm.getLaunchIntentForPackage(app.pkg)
            ?: pm.getLeanbackLaunchIntentForPackage(app.pkg)
            ?: Intent(Intent.ACTION_MAIN).setComponent(app.component)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return start(ctx, intent)
    }

    fun openInfo(ctx: Context, pkg: String) =
        start(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun uninstall(ctx: Context, pkg: String) =
        start(ctx, Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun openSettings(ctx: Context) =
        start(ctx, Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    private fun start(ctx: Context, intent: Intent): Boolean =
        runCatching { ctx.startActivity(intent) }.isSuccess

    /** İlk açılışta varsa bunlar favori olur. */
    private val defaultFavorites = listOf(
        "com.google.android.youtube.tv",
        "com.netflix.ninja",
        "com.amazon.amazonvideo.livingroom",
        "com.disney.disneyplus",
        "com.spotify.tv.android",
        "com.google.android.youtube.tvmusic",
    )

    fun defaultFavorites(apps: List<TvApp>): List<String> {
        val installed = apps.map { it.pkg }.toSet()
        val known = defaultFavorites.filter { it in installed }
        return known.ifEmpty { apps.filter { it.leanback && !isLiveTvApp(it) }.take(5).map { it.pkg } }
    }

    fun isLiveTvApp(app: TvApp): Boolean {
        val t = app.label.trim()
        return t.contains("canlı tv", true) || t.contains("live tv", true) || t.equals("TV", true) ||
            app.pkg == "com.android.tv" || app.pkg == "com.google.android.tv"
    }
}
