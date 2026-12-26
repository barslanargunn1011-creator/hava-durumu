package com.barslan.arac

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

class MainActivity : ComponentActivity() {
    /** Bildirimden istenen ekran; açılınca boşalır. */
    private var wanted by mutableStateOf<String?>(null)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bar = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bar, bar)
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        Reminders.schedule(this)
        if (savedInstanceState == null) take(intent)
        setContent { MaterialTheme(lightColorScheme(primary = Accent, secondaryContainer = Color(0xFFD3EFDF), surface = Color(0xFFF6FAF8), background = Color(0xFFF6FAF8))) { App(wanted) { wanted = null } } }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); take(intent) }
    private fun take(i: Intent?) {
        val p = i?.getStringExtra("page") ?: return; val id = i.getLongExtra("car", 0)
        val d = Store.load(this); if (d.cars.any { it.id == id }) Store.save(this, d.copy(sel = id))
        wanted = p
    }
    override fun onResume() { super.onResume(); MiniWidget.refresh(this) }
}

/** Ekranların ortak durumu. */
class Ui(val data: Data, val car: Car, val save: (Data) -> Unit, val open: (String) -> Unit) {
    fun put(c: Car) = save(data.put(c))
}

fun newId() = System.currentTimeMillis()

@Composable
fun App(wanted: String?, taken: () -> Unit) {
    val c = LocalContext.current
    var data by remember { mutableStateOf(Store.load(c)) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(wanted) { if (wanted != null) { data = Store.load(c); tab = 0; page = wanted; taken() } }
    val save: (Data) -> Unit = { data = it; Store.save(c, it); runCatching { Reminders.check(c) } }
    val back = { page = "" }
    val car = data.car

    Box(Modifier.fillMaxSize().background(PageBrush)) {
        if (car == null) CarForm(data, null, save, null)
        else {
            val ui = Ui(data, car, save) { page = it }
            val id = page.substringAfter(':', "0").toLongOrNull() ?: 0L
            key(tab, page, car.id) {
                when (page.substringBefore(':')) {
                    "" -> when (tab) { 0 -> HomeScreen(ui); 1 -> FuelScreen(ui); 2 -> MaintScreen(ui); 3 -> ExpenseScreen(ui); else -> MoreScreen(ui) }
                    "yakit" -> FillForm(ui, id, back)
                    "gecis" -> SwitchForm(ui, back)
                    "km" -> KmForm(ui, back)
                    "bakim" -> MaintForm(ui, id, back)
                    "yapildi" -> DoneForm(ui, id, back)
                    "tarih" -> DateForm(ui, id, back)
                    "masraf" -> ExpenseForm(ui, id, back)
                    "mtv" -> MtvScreen(ui, back)
                    "yol" -> TripScreen(ui, back)
                    "park" -> ParkScreen(ui, back)
                    "belge" -> DocsScreen(ui, back)
                    "araclar" -> CarsScreen(ui, back)
                    "arac" -> CarForm(data, data.cars.firstOrNull { it.id == id }, save, back)
                    "gecmis" -> HistoryScreen(ui, back)
                    else -> LaunchedEffect(Unit) { page = "" }
                }
            }
        }
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Color(0xFFDDF3E6)))
        if (page.isEmpty() && car != null) PillNav(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
        BackHandler(page.isNotEmpty() || tab != 0) { if (page.isNotEmpty()) page = "" else tab = 0 }
    }
}
