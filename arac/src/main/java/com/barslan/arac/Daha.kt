package com.barslan.arac

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MoreScreen(ui: Ui) = Page("Daha") {
    Tiles(listOf(
        Tile(Icons.Outlined.Route, Blue, "Yol hesabı", "Yakıt masrafı ne tutar?", "yol"),
        Tile(Icons.Outlined.LocalParking, Violet, "Park yeri", if (ui.car.park != null) "Kayıtlı" else "Arabam nerede?", "park"),
        Tile(Icons.Outlined.Description, Orange, "Belgeler", "Ruhsat, sigorta, muayene", "belge"),
        Tile(Icons.Outlined.History, Accent, "Usta geçmişi", "Ne yapıldı, kaç para tuttu", "gecmis"),
        Tile(Icons.Outlined.Payments, Danger, "MTV", "Ocak ve temmuz taksitleri", "mtv"),
        Tile(Icons.Outlined.DirectionsCar, Blue, "Araçlarım", "${ui.data.cars.size} araç", "araclar")), ui.open)
    Hint("Kayıtların telefonunda durur. Yedek almak için Yedekle uygulamasını kullan.", Modifier.padding(24.dp))
}

@Composable
fun CarsScreen(ui: Ui, back: () -> Unit) = Page("Araçlarım", onBack = back, trailing = { Round(Icons.Outlined.Add, "Araç ekle") { ui.open("arac") } }) {
    Glass {
        ui.data.cars.forEach { x -> Line(Icons.Outlined.DirectionsCar, if (x.id == ui.car.id) Accent else Muted, x.name, listOf(x.plate, kmText(x.curKm)).filter { it.isNotBlank() }.joinToString(" · "), if (x.id == ui.car.id) "Seçili" else "") {
            ui.save(ui.data.copy(sel = x.id)); back() } }
    }
    Column(Modifier.padding(16.dp)) { SmallBtn("Seçili aracı düzenle") { ui.open("arac:${ui.car.id}") } }
}

private val FUEL_SETS = listOf(listOf(Fuel.BENZIN), listOf(Fuel.BENZIN, Fuel.LPG), listOf(Fuel.MAZOT))

@Composable
fun CarForm(data: Data, old: Car?, save: (Data) -> Unit, back: (() -> Unit)?) {
    val c = LocalContext.current
    var name by rememberSaveable { mutableStateOf(old?.name ?: "") }; var plate by rememberSaveable { mutableStateOf(old?.plate ?: "") }
    var fuel by rememberSaveable { mutableIntStateOf(old?.let { FUEL_SETS.indexOf(it.fuels) }?.coerceAtLeast(0) ?: 0) }
    var km by rememberSaveable { mutableStateOf(num((old?.km ?: 0).toDouble())) }; var guess by rememberSaveable { mutableStateOf(num(old?.petrolGuess ?: 0.0)) }
    var err by remember { mutableStateOf<String?>(null) }
    Page(if (old != null) "Aracı düzenle" else if (data.cars.isEmpty()) "Araç Takip" else "Araç ekle", if (data.cars.isEmpty()) "Önce aracını ekle" else null, back) {
        Glass {
            Field("Aracın adı (ör. Egea)", name, number = false) { name = it }; Field("Plaka (istersen)", plate, number = false) { plate = it.uppercase(TR) }
            Label("Yakıtı"); Chips(listOf("Benzin", "Benzin + LPG", "Mazot"), fuel) { fuel = it }
            Field("Kilometresi", km) { km = it }
            if (fuel == 1) { Field("Benzinle 100 km'de kaç litre yakar? (istersen)", guess) { guess = it }; Hint("LPG kazancını hesaplamak için. Benzinle yeterince gidince gerçek ortalaman kullanılır.") }
        }
        ErrorText(err)
        SaveRow(if (old == null) null else ({
            old.docs.forEach { File(Store.docDir(c), it.file).delete() }
            val rest = data.cars - old; save(Data(rest, rest.firstOrNull()?.id ?: 0)); back?.invoke() })) {
            if (name.isBlank()) err = "Aracın adını yaz."
            else {
                val x = (old ?: Car(newId(), "")).copy(name = name.trim(), plate = plate.trim(), fuels = FUEL_SETS[fuel], km = parseNum(km)?.toInt() ?: 0, petrolGuess = parseDec(guess) ?: 0.0)
                save(data.put(x).copy(sel = x.id)); back?.invoke()
            }
        }
    }
}

// ---- Park yeri ----

private fun locate(c: Context, done: (Location?) -> Unit) {
    val lm = c.getSystemService(LocationManager::class.java)
    val list = listOfNotNull(if (Build.VERSION.SDK_INT >= 31) "fused" else null, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
    fun next(i: Int) {
        if (i >= list.size) { done(null); return }
        try {
            if (Build.VERSION.SDK_INT >= 30) lm.getCurrentLocation(list[i], null, c.mainExecutor) { if (it != null) done(it) else next(i + 1) }
            else {
                val h = android.os.Handler(Looper.getMainLooper()); var over = false
                val l = object : LocationListener {
                    override fun onLocationChanged(x: Location) { if (!over) { over = true; h.removeCallbacksAndMessages(null); lm.removeUpdates(this); done(x) } }
                    override fun onProviderEnabled(p: String) {}
                    override fun onProviderDisabled(p: String) {}
                    @Deprecated("Eski Android") override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) {}
                }
                h.postDelayed({ if (!over) { over = true; lm.removeUpdates(l); next(i + 1) } }, 20_000)
                lm.requestLocationUpdates(list[i], 0L, 0f, l, Looper.getMainLooper())
            }
        } catch (e: SecurityException) { next(i + 1) }
    }
    next(0)
}

@Composable
fun ParkScreen(ui: Ui, back: () -> Unit) {
    val c = LocalContext.current; val now by rememberUpdatedState(ui)
    var busy by remember { mutableStateOf(false) }; var err by remember { mutableStateOf<String?>(null) }; val p = ui.car.park
    var note by rememberSaveable { mutableStateOf(p?.note ?: "") }
    fun go() { busy = true; err = null; locate(c) { l -> busy = false
        if (l == null) err = "Konum bulunamadı. Konum açık mı? Kapalı otoparkta not yaz." else { now.put(now.car.copy(park = Park(l.latitude, l.longitude, System.currentTimeMillis(), l.accuracy.toInt()))); note = "" } } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.any { it }) go() else err = "Park yerini kaydetmek için konum izni gerekiyor." }
    Page("Park yeri", onBack = back) {
        if (p != null) {
            Glass {
                Info("Park edildi", Instant.ofEpochMilli(p.time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMMM HH:mm", TR)))
                Info("Doğruluk", "yaklaşık ${p.acc} m")
                Field("Not (ör. -2. kat, B12)", note, number = false) { note = it; ui.put(ui.car.copy(park = p.copy(note = it))) }
                Spacer(Modifier.height(8.dp))
                BigBtn("Haritada göster", Blue, Modifier.fillMaxWidth(), Icons.Outlined.Map) {
                    val q = "${p.lat},${p.lng}"
                    runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$q?q=$q(Arabam)"))) }.onFailure { toast(c, "Harita uygulaması bulunamadı") }
                }
                Spacer(Modifier.height(10.dp)); SmallBtn("Park yerini sil", Danger) { ui.put(ui.car.copy(park = null)); note = "" }
            }
            Spacer(Modifier.height(12.dp))
        } else { Glass { Hint("Arabayı bırakınca aşağıdaki düğmeye bas. Sonra haritadan bulursun.") }; Spacer(Modifier.height(12.dp)) }
        ErrorText(err)
        BigBtn(if (busy) "Konum alınıyor…" else "Buraya park ettim", modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(), icon = Icons.Outlined.LocalParking) {
            if (!busy) { val perms = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                if (perms.any { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) go() else ask.launch(perms) }
        }
    }
}

// ---- Belgeler ----

private val DOC_NAMES = listOf("Ruhsat", "Trafik sigortası", "Kasko", "Muayene", "Ehliyet", "Diğer")

private fun decode(f: File, w: Int): ImageBitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ -> if (info.size.width > w) d.setTargetSize(w, maxOf(1, info.size.height * w / info.size.width)) }.asImageBitmap()
}.getOrNull()

@Composable
fun DocsScreen(ui: Ui, back: () -> Unit) {
    val c = LocalContext.current; var name by rememberSaveable { mutableStateOf("Ruhsat") }; var del by remember { mutableStateOf<Doc?>(null) }
    Page("Belgeler", onBack = back) {
        Glass {
            Chips(DOC_NAMES, DOC_NAMES.indexOf(name)) { name = DOC_NAMES[it] }
            PhotoButtons { u ->
                val id = newId(); val f = File(Store.docDir(c), "$id.jpg")
                val ok = runCatching { c.contentResolver.openInputStream(u)!!.use { i -> f.outputStream().use { i.copyTo(it) } } > 0 }.getOrDefault(false)
                if (ok) ui.put(ui.car.copy(docs = ui.car.docs + Doc(id, name, f.name, LocalDate.now().toEpochDay()))) else { f.delete(); toast(c, "Fotoğraf eklenemedi") }
            }
        }
        ui.car.docs.sortedByDescending { it.id }.forEach { x ->
            val f = File(Store.docDir(c), x.file)
            val img by produceState<ImageBitmap?>(null, x.file) { value = withContext(Dispatchers.IO) { decode(f, 1080) } }
            Section(x.name)
            Glass(pad = 12) {
                img?.let { Image(it, x.name, Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.FillWidth) } ?: Hint("Yükleniyor…")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { SmallBtn("Paylaş") { share(c, f, "image/jpeg") }; SmallBtn("Sil", Danger) { del = x } }
            }
        }
        del?.let { x -> Confirm("${x.name} fotoğrafı silinsin mi?", "Sil", { del = null }) { File(Store.docDir(c), x.file).delete(); ui.put(ui.car.copy(docs = ui.car.docs - x)); del = null } }
    }
}
