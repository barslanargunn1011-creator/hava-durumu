package com.barslan.tv

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private lateinit var state: LauncherState
    private var appsTick by mutableIntStateOf(0)

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            appsTick++
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        state = LauncherState(this)
        state.installs.start()
        Inbox.get(this).start()
        // Ana ekran önce çizilsin; dinleme ve güncelleme işleri biraz sonra başlar.
        window.decorView.postDelayed({ ListeningService.start(this); Updater.get(this).schedule() }, 4000)
        ContextCompat.registerReceiver(
            this, packageReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addDataScheme("package")
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        setContent {
            val s = state
            val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                s.watchNext.onAccessChanged()
                appsTick++
            }
            LaunchedEffect(Unit) {
                val wanted = (LOCATION_PERMISSIONS + WatchNext.PERMISSION + listOfNotNull(if (android.os.Build.VERSION.SDK_INT >= 33) "android.permission.POST_NOTIFICATIONS" else null)).filter {
                    checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED &&
                        (it != WatchNext.PERMISSION || s.watchNext.isOffered())
                }
                if (wanted.isNotEmpty()) runCatching { permissions.launch(wanted.toTypedArray()) }
            }
            LaunchedEffect(appsTick) { s.reloadApps() }
            LaunchedEffect(Unit) { s.loadWallPhoto() }
            LaunchedEffect(Unit) {
                while (true) {
                    s.tick()
                    delay(60_000 - System.currentTimeMillis() % 60_000)
                }
            }
            LaunchedEffect(Unit) {
                // İlk ekran çizildikten sonra; okunamazsa 30 dakikada bir yeniden denenir.
                delay(5000)
                while (true) {
                    s.refreshMatches()
                    delay(30 * 60_000L)
                }
            }
            LaunchedEffect(Unit) {
                // Arka plan uygulamaları: dakikada bir bakılır; 10 dakika arka planda kalanlar kapanır (medya hariç).
                while (true) {
                    delay(60_000L)
                    s.autoCloseTick()
                }
            }
            LaunchedEffect(appsTick) {
                // Konum izni gelince yeniden bul; sonra 30 dakikada bir yenile
                s.refreshWeather(locate = true)
                while (true) {
                    delay(30 * 60_000L)
                    s.refreshWeather()
                }
            }
            BackHandler(enabled = s.screen != Screen.Settings) {
                if (s.screen != Screen.Home) s.screen = Screen.Home else s.homeTick++
            }
            TvTheme {
                Box(Modifier.fillMaxSize()) {
                    Wallpaper(Look.WALLS.getOrElse(s.wall) { Look.WALLS[0] }, s.wallPhoto)
                    Crossfade(s.screen, label = "screen") { screen ->
                        when (screen) {
                            Screen.Home -> HomeScreen(s)
                            Screen.Settings -> SettingsScreen(s)
                            Screen.AllApps -> AllAppsScreen(s)
                            Screen.Files -> FilesScreen(s)
                        }
                    }
                    val night = s.nightOn && s.now > 0 && Look.isNight(s.nightStart, s.nightEnd)
                    NightShade(if (night) Look.DIM[s.nightDim].first else 0f)
                }
                if (s.showProfile) ProfilePanel(s)
                if (s.showNotifications) NotificationsPanel(s)
                if (s.showPicker) AppPicker(s)
                s.menuFor?.let { AppMenu(s, it) }
                s.shortcutMenu?.let { ShortcutMenu(s, it) }
                s.pinRequest?.let { action ->
                    PinDialog("PIN gir", onDismiss = { s.pinRequest = null }) { code ->
                        if (code == s.pin) {
                            s.pinRequest = null
                            action()
                        } else {
                            s.toast("PIN yanlış")
                        }
                    }
                }
            }
        }
    }


    /** Yalnızca kullanıcı başka uygulama açınca çağrılır; TV kendisi değiştirirse çağrılmaz. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        Comeback.userLeft(this)
    }

    override fun onStop() {
        visible = false
        // Ekran kapandığı için durduysa ana ekran hâlâ en öndedir.
        if (getSystemService(android.os.PowerManager::class.java)?.isInteractive != false) front = false
        super.onStop()
    }

    override fun onStart() {
        super.onStart()
        visible = true
        front = true
    }

    companion object {
        /** Ana ekran şu an görünüyor mu (görünmüyorsa Android ekran açmayı kısıtlar). */
        @Volatile var visible = false
        /** En son açık olan uygulama Prizma Home mü; ekran kapanınca değişmez. */
        @Volatile var front = false
    }

    override fun onResume() {
        super.onResume()
        if (::state.isInitialized) {
            state.watchNext.onAccessChanged()
            state.refreshNet()
            state.launcherShown()
            state.tick()
        }
    }

    /** Ana ekrandayken Home tuşuna basılınca başa dön. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (::state.isInitialized) {
            state.showProfile = false
            state.showNotifications = false
            state.showPicker = false
            state.menuFor = null
            state.shortcutMenu = null
            state.pinRequest = null
            state.screen = Screen.Home
            state.homeTick++
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(packageReceiver) }
        if (::state.isInitialized) state.dispose()
        super.onDestroy()
    }
}
