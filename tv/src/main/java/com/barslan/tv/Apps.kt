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
class Art(val banner: ImageBitmap?, val icon: ImageBitmap?, val tint: androidx.compose.ui.graphics.Color?)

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
        return Art(b, i, (b ?: i)?.let { dominant(it, deepGlow(app)) })
    }

    private fun bitmap(d: Drawable, fallbackW: Int, fallbackH: Int): ImageBitmap? = runCatching {
        val w = d.intrinsicWidth.takeIf { it > 0 } ?: fallbackW
        val h = d.intrinsicHeight.takeIf { it > 0 } ?: fallbackH
        d.toBitmap(w, h).asImageBitmap()
    }.getOrNull()

    /** Arkasındaki ışığı koyu ve dolgun istenen uygulamalar: S Sport ve TV+. */
    private fun deepGlow(app: TvApp): Boolean {
        val label = app.label.lowercase(Locale.ROOT).replace(" ", "")
        return label.startsWith("ssport") || label.startsWith("tv+") || label.startsWith("tvplus") ||
            app.pkg.contains("ssport") || app.pkg.startsWith("com.turkcell.ott")
    }

    /** Görselin öne çıkan rengi: canlı pikseller ağır basar, beyaz/siyah zemin logonun rengini soldurmaz. */
    fun dominant(img: ImageBitmap, deep: Boolean = false): androidx.compose.ui.graphics.Color? = runCatching {
        val n = 24
        val small = android.graphics.Bitmap.createScaledBitmap(img.asAndroidBitmap(), n, n, true)
        val hsv = FloatArray(3)
        var r = 0f; var g = 0f; var b = 0f; var sum = 0f
        for (x in 0 until n) for (y in 0 until n) {
            val c = small.getPixel(x, y)
            if (android.graphics.Color.alpha(c) < 128) continue
            android.graphics.Color.colorToHSV(c, hsv)
            val w = 0.01f + hsv[1] * hsv[1] * hsv[2]
            r += w * android.graphics.Color.red(c); g += w * android.graphics.Color.green(c); b += w * android.graphics.Color.blue(c)
            sum += w
        }
        if (sum == 0f) return null
        android.graphics.Color.RGBToHSV((r / sum).toInt(), (g / sum).toInt(), (b / sum).toInt(), hsv)
        if (deep) {
            if (hsv[1] > 0.12f) hsv[1] = (hsv[1] * 1.3f).coerceIn(0.75f, 1f)
            hsv[2] = 0.66f
            return androidx.compose.ui.graphics.Color(android.graphics.Color.HSVToColor(hsv))
        }
        if (hsv[1] > 0.12f) {
            hsv[1] = (hsv[1] * 1.15f).coerceIn(0.45f, 0.9f)
            hsv[2] = hsv[2].coerceIn(0.86f, 0.92f)
        } else {
            // Renksiz (siyah-beyaz) görsel renklendirilmez, beyaz ışık verir.
            hsv[2] = 0.95f
        }
        val color = androidx.compose.ui.graphics.Color(android.graphics.Color.HSVToColor(hsv))
        // Kırmızı, mavi, mor göze koyu gelir: parlaklığı düşükse beyazla biraz açılır ki ışık öbürleri kadar görünsün.
        val luma = 0.3f * color.red + 0.59f * color.green + 0.11f * color.blue
        val lift = ((0.45f - luma) * 0.8f).coerceIn(0f, 0.22f)
        androidx.compose.ui.graphics.lerp(color, androidx.compose.ui.graphics.Color.White, lift)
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
