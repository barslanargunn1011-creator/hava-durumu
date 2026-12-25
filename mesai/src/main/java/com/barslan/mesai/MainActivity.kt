package com.barslan.mesai

import android.Manifest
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
    private var tick by mutableIntStateOf(0)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bar = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bar, bar)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        Reminders.schedule(this)
        setContent { MaterialTheme(lightColorScheme(primary = Accent, secondaryContainer = Color(0xFFD3F0EB), surface = Color(0xFFF6FAFB), background = Color(0xFFF6FAFB))) { App(tick) } }
    }
    /** Bildirimden ya da araçtan eklenen saatler geri dönünce görünsün. */
    override fun onResume() { super.onResume(); tick++; Widget.refresh(this) }
}

/** Ekranların ortak durumu: kayıtlar, ayarlar ve gezinme. */
class Ui(val days: Days, val st: Settings, val save: (Days) -> Unit, val saveSt: (Settings) -> Unit, val open: (String) -> Unit, val tab: (Int) -> Unit, val day: (Long) -> Unit) {
    fun put(day: Long, d: Day) = save(if (d.empty) days - day else days + (day to d))
}

@Composable
fun App(tick: Int) {
    val c = LocalContext.current
    var days by remember(tick) { mutableStateOf(Store.days(c)) }
    var st by remember(tick) { mutableStateOf(Store.settings(c)) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableStateOf("") }
    var sheet by rememberSaveable { mutableLongStateOf(-1L) }
    val ui = Ui(days, st, { days = it; Store.saveDays(c, it) }, { st = it; Store.saveSettings(c, it); Reminders.schedule(c) }, { page = it }, { tab = it; page = "" }, { sheet = it })
    val back = { page = "" }

    Box(Modifier.fillMaxSize().background(PageBrush)) {
        key(tab, page) {
            when {
                page == "vardiya" -> ShiftScreen(ui, back)
                page == "gider" -> ExpenseScreen(ui, back)
                page == "kayit" -> RecordsScreen(ui, back)
                page == "sayac" -> TimerScreen(ui, back, tick)
                page.isNotEmpty() -> CalcPage(page, ui, back)
                tab == 0 -> CalendarScreen(ui)
                tab == 1 -> LeaveScreen(ui)
                tab == 2 -> ReportScreen(ui)
                tab == 3 -> CalcMenu(ui)
                else -> SettingsScreen(ui)
            }
        }
        // Kayan içerik durum çubuğunun saatine karışmasın
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Color(0xFFDDF5F0)))
        if (page.isEmpty()) PillNav(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
        if (sheet >= 0) DaySheet(sheet, ui) { sheet = -1L }
        BackHandler(page.isNotEmpty() || tab != 0) { if (page.isNotEmpty()) page = "" else tab = 0 }
    }
}
