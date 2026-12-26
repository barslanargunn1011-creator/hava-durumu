package com.barslan.tv

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/** TV uygulamalarını GitHub sürümlerinden günceller: BuGök'ün kendisi, MüzikTube TV ve müzik eki. */
class Updater private constructor(context: Context) {

    data class Item(
        val pkg: String, val apk: String, val name: String,
        val version: Long = 0, val size: Long = 0, val change: String = "", val installed: Boolean = false, val newer: Boolean = false,
        /** Görünen sürüm adları: kurulu olan ve yayındaki. */
        val current: String = "", val latest: String = "",
    )

    private val ctx = context.applicationContext
    private val prefs = Prefs(ctx)
    private val main = Handler(Looper.getMainLooper())
    private val pool = Executors.newSingleThreadExecutor()
    val items = MutableStateFlow<List<Item>>(emptyList())
    val status = MutableStateFlow("")
    private val dir get() = File(ctx.cacheDir, "guncel").apply { mkdirs() }

    init {
        // Yeni sürüm hazırsa TV ekranı kapanınca kurulur: izlerken ekran bölünmez.
        runCatching {
            ContextCompat.registerReceiver(ctx, object : BroadcastReceiver() {
                override fun onReceive(c: Context?, i: Intent?) { pool.execute { quiet() } }
            }, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }

    fun schedule() {
        val js = ctx.getSystemService(JobScheduler::class.java) ?: return
        if (js.getPendingJob(JOB) != null) return
        js.schedule(
            JobInfo.Builder(JOB, ComponentName(ctx, UpdateJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(6 * 3_600_000L).build(),
        )
    }

    fun check() = pool.execute {
        status.value = ""
        if (!fetch()) status.value = "Denetlenemedi. İnternet bağlantısını kontrol et."
    }

    private fun installedCode(pkg: String): Long = runCatching {
        val i = ctx.packageManager.getPackageInfo(pkg, 0)
        if (Build.VERSION.SDK_INT >= 28) i.longVersionCode else @Suppress("DEPRECATION") i.versionCode.toLong()
    }.getOrDefault(-1)

    private fun installedName(pkg: String): String = runCatching { ctx.packageManager.getPackageInfo(pkg, 0).versionName }.getOrNull().orEmpty()

    private fun fetch(): Boolean = runCatching {
        val o = JSONObject(open(BASE + "apps.json").run { try { inputStream.bufferedReader().readText() } finally { disconnect() } })
        items.value = CATALOG.mapNotNull { a ->
            val j = o.optJSONObject(a.apk) ?: return@mapNotNull null
            val code = installedCode(a.pkg)
            val version = j.getLong("version")
            // Sürüm kodu CI'da 1000 + commit sayısı olarak yazılır; kurulu sürümü doğrudan okuruz (kayıtlı sürüm yanlış kalabiliyordu).
            val have = code
            a.copy(version = version, size = j.optLong("size"), change = j.optString("change"), installed = code >= 0, newer = code >= 0 && version > have,
                current = installedName(a.pkg), latest = j.optString("versionName"))
        }
        true
    }.onFailure { Log.w(TAG, "Denetim başarısız", it) }.getOrDefault(false)

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = 30_000; useCaches = false
        if (responseCode != 200) { disconnect(); throw IOException("HTTP $responseCode") }
    }

    private fun download(a: Item): File {
        val f = File(dir, "${a.version}-${a.apk}")
        if (f.exists() && f.length() == a.size) return f
        dir.listFiles()?.filter { it.name.endsWith("-${a.apk}") || it.name.endsWith(".part") }?.forEach { it.delete() }
        val part = File(dir, f.name + ".part")
        val c = open(BASE + a.apk)
        try {
            c.inputStream.use { i -> part.outputStream().use { o ->
                val buf = ByteArray(64 * 1024); var got = 0L; var shown = -1
                while (true) {
                    val n = i.read(buf); if (n < 0) break
                    o.write(buf, 0, n); got += n
                    val pct = if (a.size > 0) (got * 100 / a.size).toInt() else 0
                    if (pct != shown) { shown = pct; status.value = "${a.name} indiriliyor… %$pct" }
                }
            } }
        } finally { c.disconnect() }
        if (a.size > 0 && part.length() != a.size) { part.delete(); throw IOException("eksik indi") }
        part.renameTo(f)
        return f
    }

    /** Kullanıcı istedi: indir ve kur. Kendimiz en sona kalır, çünkü kurulunca uygulama yeniden başlar. */
    fun install(list: List<Item>) = pool.execute { installAll(list) }

    /** Ana ekrandaki "Güncelle" kısayolu: ayarları açmadan denetler, bekleyenleri hemen kurar. [done] sonucu ekrana yazar. */
    fun updateNow(done: (String) -> Unit) = pool.execute {
        status.value = "Güncellemeler denetleniyor…"
        if (!fetch()) {
            status.value = "Denetlenemedi. İnternet bağlantısını kontrol et."
            main.post { done("Güncellemeler denetlenemedi") }
            return@execute
        }
        val list = items.value.filter { it.installed && it.newer }
        if (list.isEmpty()) {
            status.value = ""
            main.post { done("Her şey güncel") }
            return@execute
        }
        main.post { done("${list.size} güncelleme iniyor…") }
        installAll(list)
    }

    private fun installAll(list: List<Item>) {
        for (a in list.sortedBy { it.pkg == ctx.packageName }) {
            runCatching {
                val f = download(a)
                status.value = "${a.name} kuruluyor…"
                if (a.pkg == ctx.packageName) awaitOthers(list)
                commit(a, f, silent = false)
            }.onFailure { Log.w(TAG, "Kurulamadı", it); status.value = "${a.name}: kurulamadı (${it.message})" }
        }
    }

    /** Örtü ekranı TV Tarayıcı'da olduğu için önce onun güncellemesi bitsin (en çok 25 sn). */
    private fun awaitOthers(list: List<Item>) {
        val others = list.filter { it.pkg != ctx.packageName }
        val end = System.currentTimeMillis() + 25_000
        while (System.currentTimeMillis() < end && others.any { installedCode(it.pkg) < it.version }) Thread.sleep(500)
    }

    /** Günlük iş: yeni sürümü indirir; ekran kapalıysa sessizce kurar, açıksa bir kez haber verir. */
    fun background() {
        if (!fetch() || !prefs.autoUpdate) return
        val list = items.value.filter { it.installed && it.newer }
        if (list.isEmpty()) return
        list.forEach { a -> runCatching { download(a) }.onFailure { Log.w(TAG, "İndirilemedi", it) } }
        status.value = ""
        val top = list.maxOf { it.version }
        if (interactive() && MainActivity.visible && prefs.toldVersion != top) {
            prefs.toldVersion = top
            main.post { Toast.makeText(ctx, "Güncelleme hazır: Ayarlar › Güncelleme", Toast.LENGTH_LONG).show() }
        }
        quiet()
    }

    private fun interactive() = ctx.getSystemService(PowerManager::class.java)?.isInteractive != false

    private fun quiet() {
        if (!prefs.autoUpdate || interactive() || Build.VERSION.SDK_INT < 31 || !ctx.packageManager.canRequestPackageInstalls()) return
        // Ekran kapalıyken müzik dinleniyorsa bölünmesin; sonraki kapanışta kurulur.
        if (ctx.getSystemService(android.media.AudioManager::class.java)?.isMusicActive == true) return
        for (a in items.value.filter { it.installed && it.newer }.sortedBy { it.pkg == ctx.packageName }) {
            val f = File(dir, "${a.version}-${a.apk}")
            if (f.exists() && f.length() == a.size) runCatching { commit(a, f, silent = true) }.onFailure { Log.w(TAG, "Sessiz kurulum olmadı", it) }
        }
    }

    private fun commit(a: Item, f: File, silent: Boolean) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(a.pkg)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val self = a.pkg == ctx.packageName
        if (self) Comeback.mark(ctx)
        val id = installer.createSession(params)
        installer.openSession(id).use { s ->
            s.openWrite("apk", 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o) }; s.fsync(o) }
            // Dosya hazır; BuGök kapanmadan hemen önce örtü ekranı öne gelsin.
            if (self) Comeback.cover(ctx)
            val i = Intent(ctx, InstallReceiver::class.java).putExtra("apk", a.apk).putExtra("version", a.version).putExtra("silent", silent)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            s.commit(PendingIntent.getBroadcast(ctx, id, i, flags).intentSender)
        }
    }

    fun result(i: Intent) {
        val apk = i.getStringExtra("apk") ?: return
        val version = i.getLongExtra("version", 0)
        val silent = i.getBooleanExtra("silent", false)
        val a = CATALOG.firstOrNull { it.apk == apk } ?: return
        when (val code = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                if (silent) {
                    runCatching { ctx.packageManager.packageInstaller.abandonSession(i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)) }
                    return
                }
                @Suppress("DEPRECATION") val confirm = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                status.value = "${a.name}: TV'nin sorduğu onayı ver"
                runCatching { ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { system(apk, version) }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                if (a.pkg == ctx.packageName) Comeback.afterUpdate(ctx, force = true)
                prefs.setInstalledVersion(apk, version)
                dir.listFiles()?.filter { it.name.endsWith("-$apk") }?.forEach { it.delete() }
                status.value = "${a.name} güncellendi"
                pool.execute { fetch() }
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                if (a.pkg == ctx.packageName) Comeback.failed(ctx)
                if (!silent) status.value = "${a.name}: kurulum iptal edildi"
            }
            else -> {
                if (a.pkg == ctx.packageName) Comeback.failed(ctx)
                Log.w(TAG, "Kurulum sonucu $code: ${i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                if (!silent && !system(apk, version)) status.value = "${a.name}: kurulamadı (${i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)})"
            }
        }
    }

    /** Oturumla kurulum olmazsa TV'nin kendi kurulum ekranı. */
    private fun system(apk: String, version: Long): Boolean {
        val f = File(dir, "$version-$apk").takeIf { it.exists() } ?: return false
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        return runCatching {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
    }

    companion object {
        private const val TAG = "Updater"
        private const val JOB = 8788
        private const val BASE = "https://github.com/barslanargunn1011-creator/hava-durumu/releases/latest/download/"
        val CATALOG = listOf(
            Item("com.barslan.anaekran", "ana-ekran-tv.apk", "BuGök"),
            Item("com.barslan.tvtarayici", "tv-tarayici.apk", "TV Tarayıcı"),
            Item("com.barslan.tvbakim", "tv-bakimi.apk", "TV Bakımı"),
            Item("com.barslan.izlesem", "ne-izlesem.apk", "Ne İzlesem"),
        )
        @Volatile private var instance: Updater? = null
        fun get(c: Context) = instance ?: synchronized(this) { instance ?: Updater(c).also { instance = it } }
    }
}

class UpdateJob : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        Thread { runCatching { Updater.get(this).background() }; jobFinished(p, false) }.start()
        return true
    }
    override fun onStopJob(p: JobParameters) = false
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = Updater.get(c).result(i)
}
