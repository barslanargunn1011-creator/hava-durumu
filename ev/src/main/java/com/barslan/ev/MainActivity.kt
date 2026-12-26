package com.barslan.ev

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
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
import java.time.YearMonth
import java.util.UUID
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private var defter by mutableStateOf(Defter()); private var durum by mutableStateOf(""); private var ag: Ag? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bar = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT); enableEdgeToEdge(bar, bar)
        defter = Depo.oku(this)
        setContent { MaterialTheme(lightColorScheme(primary = Accent, secondaryContainer = Color(0xFFD9E6FB), surface = Color(0xFFF6F8FB), background = Color(0xFFF6F8FB))) {
            App(defter, durum, { y -> val m = Birlestir.iki(Depo.oku(this), y); defter = m; Depo.yaz(this, m); ag?.gonder() }) { agYenile() } } }
    }
    /** Ekran açıkken eşitleme çalışır, kapanınca durur. */
    override fun onStart() { super.onStart(); defter = Depo.oku(this); agYenile(); thread { if (Depo.faturalariAl(applicationContext)) runOnUiThread { defter = Depo.oku(this) } } }
    override fun onStop() { ag?.bitir(); ag = null; super.onStop() }
    private fun agYenile() { ag?.bitir(); durum = ""; ag = Ag(applicationContext, { durum = it }) { defter = Depo.oku(this) }.also { it.baslat() } }
}

/** Ekranların ortak durumu. */
class Ui(val d: Defter, val ben: String, val durum: String, val yaz: (Defter) -> Unit, val ac: (String) -> Unit, val agYenile: () -> Unit) {
    val kisiler: List<String> get() = (listOf(ben) + d.o.kisiler + d.h.values.filter { !it.sil }.map { it.kim }).filter { it.isNotBlank() }.distinct()
    fun harcama(h: Harcama) = yaz(d.copy(h = d.h + (h.id to h.copy(degisti = simdi()))))
    fun tekrar(t: Tekrar) = yaz(Birlestir.tekrarla(d.copy(t = d.t + (t.id to t.copy(degisti = simdi()))), java.time.LocalDate.now()))
    fun ortak(o: Ortak) = yaz(d.copy(o = o.copy(degisti = simdi())))
}
fun simdi() = System.currentTimeMillis()
fun yeniId(): String = UUID.randomUUID().toString().take(13)

@Composable
fun App(d: Defter, durum: String, yaz: (Defter) -> Unit, agYenile: () -> Unit) {
    val c = LocalContext.current
    var ben by remember { mutableStateOf(Depo.ben(c)) }; var tab by rememberSaveable { mutableIntStateOf(0) }; var page by rememberSaveable { mutableStateOf("") }
    val geri = { page = "" }; val ui = Ui(d, ben, durum, yaz, { page = it }, agYenile)
    Box(Modifier.fillMaxSize().background(PageBrush)) {
        if (ben.isEmpty()) Ilk { ad, kod -> Depo.benYaz(c, ad); ben = ad; if (kod.isNotEmpty()) Depo.kodYaz(c, kod); yaz(Depo.oku(c).let { it.copy(o = it.o.copy(kisiler = it.o.kisiler + ad)) }); agYenile() }
        else key(tab, page) {
            val id = page.substringAfter(':', "")
            when (page.substringBefore(':')) {
                "" -> when (tab) { 0 -> Ozet(ui); 1 -> Kayitlar(ui); 2 -> Aylar(ui); else -> Ayarlar(ui) { ben = it } }
                "masraf" -> MasrafForm(ui, id, geri); "tekrar" -> TekrarForm(ui, id, geri); "tekrarlar" -> Tekrarlar(ui, geri); "esle" -> Esle(ui, geri); "butce" -> Butce(ui, geri); "bebek" -> Bebek(ui, geri)
                else -> LaunchedEffect(Unit) { page = "" }
            }
        }
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Color(0xFFDDE9FB)))
        if (page.isEmpty() && ben.isNotEmpty()) PillNav(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
        BackHandler(page.isNotEmpty() || tab != 0) { if (page.isNotEmpty()) page = "" else tab = 0 }
    }
}

/** 2×1 widget: bütçeden kalan, altında harcanan / bütçe. */
class EvWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = refresh(c)
    companion object {
        fun refresh(c: Context) {
            val m = AppWidgetManager.getInstance(c) ?: return; val ids = m.getAppWidgetIds(ComponentName(c, EvWidget::class.java)); if (ids.isEmpty()) return
            val d = Depo.oku(c); val t = d.ay(YearMonth.now()).sumOf { it.tutar }; val b = d.o.butce; fun n(x: Double) = String.format(TR, "%,.0f", x)
            val v = RemoteViews(c.packageName, R.layout.w_mini)
            v.setTextViewText(R.id.m_main, if (b > 0) (if (t <= b) "${n(b - t)} ₺ kaldı" else "${n(t - b)} ₺ aşıldı") else "${n(t)} ₺")
            v.setTextViewText(R.id.m_label, if (b > 0) "${n(t)} / ${n(b)} ₺" else "Bu ay harcanan")
            v.setTextColor(R.id.m_main, if (b > 0 && t > b) 0xFFD93A40.toInt() else 0xFF16192B.toInt())
            v.setOnClickPendingIntent(R.id.m_root, PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            m.updateAppWidget(ids, v)
        }
    }
}
