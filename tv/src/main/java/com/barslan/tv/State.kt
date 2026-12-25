package com.barslan.tv

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { Home, Settings, AllApps, Files }

enum class Row { Main, Other }

/** Ana ekran kısayolları: anahtar → ad. Sıra kullanıcı tarafından değiştirilebilir. */
val SHORTCUT_LABELS = linkedMapOf(
    "pick" to "Uygulama seç",
    "all" to "Tüm uygulamalar",
    "files" to "Dosya aktarımı",
    "cast" to "Ekran yansıtma",
    "update" to "Güncelleme",
    "closeall" to "Hepsini kapat",
    "settings" to "Ayarlar",
)

/** Ana ekranın tüm durumu; MainActivity'de bir kez oluşturulur. */
class LauncherState(private val ctx: Context) {
    val prefs = Prefs(ctx)
    val history = MediaHistory.get(ctx)
    val watchNext = WatchNext(ctx)
    val tmdb = TmdbArtwork(ctx)

    var apps by mutableStateOf<List<TvApp>>(emptyList())
        private set
    var main by mutableStateOf(prefs.mainApps ?: emptyList())
        private set
    var other by mutableStateOf(prefs.otherApps)
        private set
    var locked by mutableStateOf(prefs.locked)
        private set
    var hidden by mutableStateOf(prefs.hidden)
        private set
    /** Tüm uygulamalar ekranında gizlenmiş uygulamalar da görünsün mü. */
    var showHidden by mutableStateOf(false)
    var pin by mutableStateOf(prefs.pin)
        private set
    var name by mutableStateOf(prefs.name)
        private set
    val art = mutableStateMapOf<String, Art>()

    var screen by mutableStateOf(Screen.Home)
    var showProfile by mutableStateOf(false)
    var showNotifications by mutableStateOf(false)
    var showPicker by mutableStateOf(false)
    var menuFor by mutableStateOf<TvApp?>(null)
    /** Uzun basılan kısayolun anahtarı (SHORTCUT_LABELS); menü açıkken dolu. */
    var shortcutMenu by mutableStateOf<String?>(null)
    var shortcutOrder by mutableStateOf(normalizeOrder(prefs.shortcutOrder))
        private set
    /** PIN sorulurken doğru girilince çalışacak iş. */
    var pinRequest by mutableStateOf<(() -> Unit)?>(null)
    /** Ana ekrana dönüldüğünde (Home tuşu / Geri) artar; odak başa gelir. */
    var homeTick by mutableStateOf(0)

    var place by mutableStateOf<Place?>(prefs.manualPlace)
        private set
    var weather by mutableStateOf<Weather?>(null)
        private set
    var weatherError by mutableStateOf(false)
        private set
    var net by mutableStateOf(Device.net(ctx))
        private set
    var speedMbps by mutableStateOf<Double?>(null)
        private set
    var speedRunning by mutableStateOf(false)
        private set
    private var speedAt = 0L

    /** Launcher'dan açılan uygulamalar: arka plana geçtiği an (öndeyse 0). Otomatik kapatma bunu kullanır. */
    private val backgroundSince = HashMap<String, Long>()
    private val AUTO_CLOSE_MS = 10 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val installs = Installs(ctx) { onInstalled(it) }

    fun dispose() {
        installs.stop()
        scope.cancel()
    }

    /**
     * Kurulum bitti: kutu parlar, ortam ışığı kısa süre uygulamanın rengini alır, sonra kutu ana ekrandan çıkar.
     * Uygulama Tüm uygulamalar'da kalır; ana ekrana ancak kullanıcı eklerse gelir.
     */
    private fun onInstalled(item: Installing) {
        if (item.finishing) return
        item.finishing = true
        scope.launch {
            // Paket listesi kurulumdan hemen sonra birkaç yüz milisaniye geriden gelebilir.
            for (i in 0 until 5) {
                reloadApps()
                if (item.pkg in byPkg) break
                delay(400)
            }
            val app = byPkg[item.pkg]
            if (app == null) {
                installs.remove(item)
                return@launch
            }
            art.remove(app.pkg)
            loadArt(app)
            item.done = true
            val tint = item.art?.tint
            if (tint != null) Light.tint = tint
            delay(5000)
            if (tint != null && Light.tint == tint) Light.tint = Light.BASE
            // Odak kaldırılan kutudaysa boşta kalmasın, ilk karoya dönsün.
            val hadFocus = item.focused
            // Silinip yeniden yüklenen uygulama eski sırasında kayıtlı kalmış olabilir; yeni kurulan ana ekranda durmaz.
            removeFromRows(item.pkg)
            installs.remove(item)
            if (hadFocus && screen == Screen.Home) homeTick++
        }
    }

    // --- Arka plan, gece modu ---

    var wall by mutableStateOf(prefs.wall)
        private set
    var wallName by mutableStateOf(prefs.wallName)
        private set
    var wallPhoto by mutableStateOf<ImageBitmap?>(null)
        private set
    /** Arka plan fotoğrafı çok açık renkliyse true. Hazır arka planların hepsi koyu. */
    val wallBright: Boolean get() = wallLuma > 0.72f && wall == Look.PHOTO
    private var wallLuma by mutableStateOf(0f)

    var nightOn by mutableStateOf(prefs.nightOn)
        private set
    var nightStart by mutableStateOf(prefs.nightStart)
        private set
    var nightEnd by mutableStateOf(prefs.nightEnd)
        private set
    var nightDim by mutableStateOf(prefs.nightDim)
        private set
    /** Dakikada bir yenilenir: gece modu ve maç saati buna bakar. */
    var now by mutableStateOf(System.currentTimeMillis())
        private set

    fun tick() {
        now = System.currentTimeMillis()
    }

    fun chooseWall(i: Int) {
        wall = i
        prefs.wall = i
        wallPhoto = null
    }

    suspend fun loadWallPhoto() {
        if (wall != Look.PHOTO || wallPhoto != null) return
        wallPhoto = withContext(Dispatchers.IO) { Look.decode(Look.photoFile(ctx), 1920) }
        wallLuma = withContext(Dispatchers.IO) { Look.luma(wallPhoto) }
        if (wallPhoto == null) chooseWall(0)
    }

    /** Fotoğrafın kopyası saklanır: gelen dosyalardan silinse de arka plan kalır. */
    suspend fun choosePhoto(f: java.io.File) {
        val img = withContext(Dispatchers.IO) {
            runCatching {
                f.copyTo(Look.photoFile(ctx), overwrite = true)
                Look.decode(Look.photoFile(ctx), 1920)
            }.getOrNull()
        }
        if (img == null) {
            toast("Bu fotoğraf açılamadı")
            chooseWall(if (wall == Look.PHOTO) 0 else wall)
            return
        }
        wallPhoto = img
        wallLuma = withContext(Dispatchers.IO) { Look.luma(img) }
        wall = Look.PHOTO
        wallName = f.name
        prefs.wall = Look.PHOTO
        prefs.wallName = f.name
    }

    fun setNight(on: Boolean = nightOn, start: Int = nightStart, end: Int = nightEnd, dim: Int = nightDim) {
        nightOn = on; nightStart = start; nightEnd = end; nightDim = dim
        prefs.nightOn = on; prefs.nightStart = start; prefs.nightEnd = end; prefs.nightDim = dim
        tick()
    }

    // --- Maçlar ---

    var matches by mutableStateOf(Matches.fromJson(prefs.matches))
        private set
    var matchesOn by mutableStateOf(prefs.matchesOn)
        private set
    private var matchesAt = 0L

    /** 6 saatte bir yeniler; okunamazsa sonraki denemeye kadar eski liste kalır. */
    suspend fun refreshMatches() {
        if (!matchesOn || System.currentTimeMillis() - matchesAt < 6 * 3_600_000L) return
        val list = Matches.load(matches) ?: return
        matches = list
        matchesAt = System.currentTimeMillis()
        prefs.matches = Matches.toJson(list)
    }

    fun toggleMatches() {
        matchesOn = !matchesOn
        prefs.matchesOn = matchesOn
        if (matchesOn) scope.launch { refreshMatches() }
    }

    val byPkg: Map<String, TvApp> get() = apps.associateBy { it.pkg }

    suspend fun reloadApps() {
        val list = withContext(Dispatchers.IO) { Apps.load(ctx) }
        apps = list
        if (prefs.mainApps == null && list.isNotEmpty()) saveMain(Apps.defaultFavorites(list))
        // Mağaza "bitti" haberi göndermese de paket kurulduysa yükleme kutusu kapansın.
        installs.items.filter { !it.finishing && it.pkg in byPkg }.forEach { onInstalled(it) }
    }

    suspend fun loadArt(app: TvApp) {
        if (art.containsKey(app.pkg)) return
        art[app.pkg] = withContext(Dispatchers.IO) { Apps.loadArt(ctx, app) }
    }

    fun refreshNet() {
        net = Device.net(ctx)
    }

    /** Wi-Fi'ye odaklanınca çalışır; bir dakika içinde tekrar ölçmez. */
    suspend fun speedTest(force: Boolean = false) {
        if (speedRunning || (!force && System.currentTimeMillis() - speedAt < 60_000 && speedMbps != null)) return
        speedRunning = true
        speedMbps = Device.speedTest()
        speedAt = System.currentTimeMillis()
        speedRunning = false
    }

    suspend fun refreshWeather(locate: Boolean = false) {
        val manual = prefs.manualPlace
        val p = when {
            manual != null -> manual
            locate || place == null -> currentPlace(ctx) ?: place
            else -> place
        }
        if (p == null) {
            weatherError = true
            return
        }
        place = p
        weather = runCatching { loadWeather(p) }.getOrNull() ?: weather
        weatherError = weather == null
    }

    suspend fun setManualPlace(p: Place?) {
        prefs.manualPlace = p
        place = p
        refreshWeather(locate = p == null)
    }

    fun updateName(v: String) {
        name = v
        prefs.name = v
    }

    // --- Sıralar ---

    fun rowOf(pkg: String): Row? = when (pkg) {
        in main -> Row.Main
        in other -> Row.Other
        else -> null
    }

    private fun saveMain(v: List<String>) {
        main = v.distinct().take(Prefs.MAX - 1)
        prefs.mainApps = main
    }

    private fun saveOther(v: List<String>) {
        other = v.distinct().take(Prefs.MAX)
        prefs.otherApps = other
    }

    fun addTo(row: Row, pkg: String): Boolean {
        val target = if (row == Row.Main) main else other
        if (pkg in target) return true
        val cap = if (row == Row.Main) Prefs.MAX - 1 else Prefs.MAX
        if (target.size >= cap) {
            toast("En çok $cap uygulama seçebilirsin")
            return false
        }
        removeFromRows(pkg)
        if (row == Row.Main) saveMain(main + pkg) else saveOther(other + pkg)
        return true
    }

    fun removeFromRows(pkg: String) {
        if (pkg in main) saveMain(main - pkg)
        if (pkg in other) saveOther(other - pkg)
    }

    fun move(pkg: String, delta: Int) {
        fun shift(list: List<String>): List<String> {
            val i = list.indexOf(pkg)
            val j = i + delta
            if (i < 0 || j !in list.indices) return list
            return list.toMutableList().apply { add(j, removeAt(i)) }
        }
        if (pkg in main) saveMain(shift(main)) else if (pkg in other) saveOther(shift(other))
    }

    // --- Kısayol sırası (uzun basınca Sola / Sağa taşı) ---

    fun moveShortcut(key: String, delta: Int) {
        val list = shortcutOrder.toMutableList()
        val i = list.indexOf(key)
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        list.add(j, list.removeAt(i))
        shortcutOrder = list
        prefs.shortcutOrder = list
    }

    fun resetShortcutOrder() {
        shortcutOrder = SHORTCUT_LABELS.keys.toList()
        prefs.shortcutOrder = emptyList()
    }

    private fun normalizeOrder(saved: List<String>): List<String> {
        val kept = saved.filter { it in SHORTCUT_LABELS }.distinct()
        return kept + SHORTCUT_LABELS.keys.filter { it !in kept }
    }

    // --- Kilit ---

    fun changePin(v: String) {
        pin = v
        prefs.pin = v
        if (v.isEmpty()) {
            locked = emptySet()
            prefs.locked = locked
        }
    }

    fun toggleLock(pkg: String) {
        locked = if (pkg in locked) locked - pkg else locked + pkg
        prefs.locked = locked
    }

    // --- Gizleme ---

    /** Gizlenen uygulama ana ekran sıralarından da çıkar; tüm uygulamalar ekranında görünmez olur. */
    fun hide(pkg: String) {
        hidden = hidden + pkg
        prefs.hidden = hidden
        removeFromRows(pkg)
    }

    fun unhide(pkg: String) {
        hidden = hidden - pkg
        prefs.hidden = hidden
    }

    /** PIN kapalıysa hemen, açıksa PIN doğrulanınca çalıştırır. */
    fun withPin(action: () -> Unit) {
        if (pin.isEmpty()) action() else pinRequest = action
    }

    // --- Arka plan kapatma ---

    /** Launcher öne gelince, daha önce açılmış uygulamalar artık arka planda: sayaç bu andan başlar. */
    fun launcherShown() {
        val now = System.currentTimeMillis()
        backgroundSince.keys.toList().forEach { pkg -> if (backgroundSince[pkg] == 0L) backgroundSince[pkg] = now }
    }

    /** "Hepsini kapat" ve "Boşalt": arka plandaki uygulamaları kapatır, medya oynatanları bırakır. */
    fun closeBackgroundApps() {
        val r = Device.freeRam(ctx, apps.map { it.pkg })
        r.closed.forEach { backgroundSince.remove(it) }
        toast(
            when {
                r.unknown -> "Medyayı korumak için bildirim erişimi verilmeli; hiçbir uygulama kapatılmadı"
                r.kept.isEmpty() -> "Arka plandaki uygulamalar kapatıldı"
                else -> "Arka plandaki uygulamalar kapatıldı; medya oynatan ${r.kept.size} uygulama açık kaldı"
            }
        )
    }

    /** Otomatik kapatma: arka planda [AUTO_CLOSE_MS] kalan uygulamaları kapatır; medya oynatanlar açık kalır. */
    fun autoCloseTick() {
        if (!prefs.autoClose || backgroundSince.isEmpty()) return
        val now = System.currentTimeMillis()
        val due = backgroundSince.filter { (_, t) -> t > 0 && now - t >= AUTO_CLOSE_MS }.keys.toList()
        if (due.isEmpty()) return
        val r = Device.freeRam(ctx, due)
        r.closed.forEach { backgroundSince.remove(it) }
    }

    // --- Açma ---

    fun launch(app: TvApp) {
        val go: () -> Unit = { if (Apps.launch(ctx, app)) backgroundSince.put(app.pkg, 0L) else toast("${app.label} açılamadı") }
        if (app.pkg in locked && pin.isNotEmpty()) pinRequest = go else go()
    }

    fun launchPkg(pkg: String) {
        byPkg[pkg]?.let { launch(it) } ?: toast("Uygulama bulunamadı")
    }

    fun start(intent: Intent, fallback: Intent? = null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val ok = runCatching { ctx.startActivity(intent) }.isSuccess ||
            (fallback != null && runCatching { ctx.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess)
        if (!ok) toast("Bu TV'de bu ekran yok")
    }

    fun openLiveTv() {
        // Önce TV'nin kendi Canlı TV uygulaması (kanallar direkt açılır); yoksa giriş kaynağı.
        // Adı tam "Canlı TV" olan öncelikli; birden fazla eşleşme olursa sıra sabit kalsın.
        val app = apps.filter { Apps.isLiveTvApp(it) }
            .minByOrNull { if (it.label.trim().equals("Canlı TV", true)) 0 else 1 }
        if (app != null) { toast("${app.label} açılıyor"); launch(app); return }
        val tuner = Device.tuner(ctx)
        if (tuner != null && runCatching { ctx.startActivity(Device.inputIntent(tuner.id)) }.isSuccess) return
        toast("Canlı TV bulunamadı")
    }

    fun openContinue(entry: LastPlayed) {
        val intent = watchNext.intentFor(entry)
        val go = {
            if (intent == null || runCatching { ctx.startActivity(intent) }.isFailure) launchPkgDirect(entry.packageName)
        }
        if (entry.packageName in locked && pin.isNotEmpty()) pinRequest = go else go()
    }

    private fun launchPkgDirect(pkg: String) {
        val app = byPkg[pkg]
        if (app == null || !Apps.launch(ctx, app)) toast("Uygulama açılamadı")
    }

    fun toast(text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()
}
