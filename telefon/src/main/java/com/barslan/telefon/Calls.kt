package com.barslan.telefon

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.gestures.draggable
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Telefon görüşmelerinin ortak durumu. */
object Calls {
    val list = mutableStateListOf<Call>()
    var state by mutableIntStateOf(Call.STATE_DISCONNECTED)
    var muted by mutableStateOf(false)
    var speaker by mutableStateOf(false)
    var service: CallService? = null
    val current: Call? get() = list.lastOrNull()
    // Görüşme bitince ekranda kısa süre kalan son numara (boşken "Gizli numara" yazılmasın diye)
    var lastNumber = ""

    val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, newState: Int) {
            if (call == current) state = newState
        }
    }

    fun number(call: Call?) = call?.details?.handle?.schemeSpecificPart.orEmpty()
}

class CallService : InCallService() {
    override fun onCreate() {
        super.onCreate()
        Calls.service = this
    }

    override fun onDestroy() {
        if (Calls.service == this) Calls.service = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        call.registerCallback(Calls.callback)
        Calls.list.add(call)
        Calls.state = call.state
        val open = Intent(this, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (call.state == Call.STATE_RINGING) showIncoming(call, open) else startActivity(open)
    }

    override fun onCallRemoved(call: Call) {
        if (call == Calls.current) Calls.lastNumber = Calls.number(call)
        call.unregisterCallback(Calls.callback)
        Calls.list.remove(call)
        Calls.state = Calls.current?.state ?: Call.STATE_DISCONNECTED
        if (Calls.list.isEmpty()) getSystemService(NotificationManager::class.java).cancel(1)
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        Calls.muted = audioState.isMuted
        Calls.speaker = audioState.route == CallAudioState.ROUTE_SPEAKER
    }

    /** Gelen arama: ekran kilitliyse tam ekran bildirim, değilse doğrudan arama ekranı. */
    private fun showIncoming(call: Call, open: Intent) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("incoming", "Gelen aramalar", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
        val pending = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE)
        val number = Calls.number(call)
        val n = Notification.Builder(this, "incoming")
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(nameFor(this, number) ?: number.takeIf { it.isNotBlank() }?.let { prettyNumber(it) } ?: "Gizli numara")
            .setContentText("Gelen arama")
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setContentIntent(pending)
            .setFullScreenIntent(pending, true)
            .build()
        manager.notify(1, n)
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        if (!locked) runCatching { startActivity(open) }
    }
}

class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(applicationContext)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val call = Calls.current
                LaunchedEffect(call) { if (call == null) { delay(800); finish() } }
                CallScreen(call)
            }
        }
    }
}

@Composable
private fun CallScreen(call: Call?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val live = call != null
    val number = if (live) Calls.number(call) else Calls.lastNumber
    // Görüşme bittikten sonra kısa süre ekranda kalırken "Gizli numara" değil, boş yazı gösterilir
    val fallbackTitle = if (!live) "" else if (number.isBlank()) "Gizli numara" else "Bilinmeyen numara"
    val name = remember(number) { nameFor(context, number) }
    val photo by produceState<android.graphics.Bitmap?>(null, number) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { photoFor(context, number) }
    }
    val state = Calls.state
    var keypad by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(state) {
        if (state == Call.STATE_ACTIVE) {
            val start = call?.details?.connectTimeMillis?.takeIf { it > 0 } ?: System.currentTimeMillis()
            while (true) { seconds = ((System.currentTimeMillis() - start) / 1000).toInt(); delay(1000) }
        }
    }
    BackHandler { }
    val status = when (state) {
        Call.STATE_RINGING -> "Gelen arama"
        Call.STATE_DIALING, Call.STATE_CONNECTING -> "Aranıyor…"
        Call.STATE_ACTIVE -> "%d:%02d".format(seconds / 60, seconds % 60)
        Call.STATE_HOLDING -> "Beklemede"
        Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> "Arama bitti"
        else -> ""
    }
    // Kişinin fotoğrafı varsa tam ekran arka plan olur
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1F2A3A), Color(0xFF0B0F16))))) {
        photo?.let {
            // Fotoğraf bulanıksız, tam ekran
            androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            // Yazılar okunsun diye yalnızca üst ve alt kenarlar hafifçe karartılır; fotoğraf ortada açık kalır
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x66000000), Color(0x00000000), Color(0x99000000)))))
        }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val ringing = state == Call.STATE_RINGING
        Spacer(Modifier.height(if (ringing) (if (photo != null) 24.dp else 48.dp) else 12.dp))
        if (ringing) {
            // Gelen arama (iOS gibi): üstte ince yazıyla isim, altında numara ve durum
            Text(name ?: fallbackTitle, Modifier.fillMaxWidth().padding(top = 8.dp), color = Color.White,
                fontSize = 34.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (number.isNotBlank()) PhoneNumber(number, Color(0xFFD0D5DC), 17.sp, Color(0x33FFFFFF), Modifier.fillMaxWidth().padding(top = 4.dp), center = true)
            Text(status, Modifier.fillMaxWidth().padding(top = 6.dp), color = Color(0xFFD0D5DC), fontSize = 17.sp, textAlign = TextAlign.Center, maxLines = 1)
        } else {
            // Görüşme: sol üstte kişi kartı, altında süre ve durum
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(68.dp).clip(CircleShape).background(avatarColor(name ?: number)), contentAlignment = Alignment.Center) {
                    photo?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    if (photo == null) {
                        if (initials(name ?: "").isNotEmpty()) Text(initials(name ?: ""), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                        else PersonGlyph(Color.White, 30.dp)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(name ?: fallbackTitle, color = Color.White, fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (number.isNotBlank()) PhoneNumber(number, Color(0xFFD0D5DC), 15.sp, Color(0x33FFFFFF))
                    Text(status, Modifier.padding(top = 2.dp), color = Color(0xFFB0B6BF), fontSize = 15.sp, maxLines = 1)
                }
            }
        }
        if (keypad) Text(typed.takeLast(16), Modifier.padding(top = 12.dp), color = Color.White, fontSize = 28.sp, maxLines = 1)
        Spacer(Modifier.weight(1f))
        if (state == Call.STATE_RINGING) {
            val done = { context.getSystemService(NotificationManager::class.java).cancel(1) }
            Row(Modifier.fillMaxWidth().padding(bottom = 28.dp), horizontalArrangement = Arrangement.SpaceAround) {
                SmallAction("⏰", "Hatırlat") {
                    remindLater(context, number, name); call?.reject(false, null); done()
                }
                SmallAction("💬", "Mesaj") {
                    call?.reject(false, null); done()
                    runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                SmallAction("✕", "Reddet", Color(0xFFEB4D4B)) { call?.reject(false, null); done() }
            }
            SlideToAnswer { call?.answer(VideoProfile.STATE_AUDIO_ONLY); done() }
        } else {
            if (keypad) {
                Keys(small = true) { d ->
                    typed += d
                    call?.playDtmfTone(d[0]); call?.stopDtmfTone()
                }
            } else {
                val holding = state == Call.STATE_HOLDING
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Toggle("Sessiz", CallIcon.MUTE, Calls.muted) { Calls.service?.setMuted(!Calls.muted) }
                    Toggle("Tuşlar", CallIcon.KEYPAD, false) { keypad = true }
                    Toggle("Hoparlör", CallIcon.SPEAKER, Calls.speaker) {
                        Calls.service?.setAudioRoute(if (Calls.speaker) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER)
                    }
                }
                Spacer(Modifier.height(22.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Toggle("Beklet", CallIcon.HOLD, holding) { if (holding) call?.unhold() else call?.hold() }
                    Toggle("Kişiler", CallIcon.CONTACTS, false) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.provider.ContactsContract.Contacts.CONTENT_URI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                    Toggle("Ekle", CallIcon.ADD, false) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_INSERT, android.provider.ContactsContract.Contacts.CONTENT_URI).putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, number).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (keypad) TextButton(onClick = { keypad = false }) { Text("Gizle", color = Color.White) }
                RoundButton("", Color(0xFFEB4D4B), "✆") { call?.disconnect() }
            }
        }
        Spacer(Modifier.height(32.dp))
    }
    }
}

@Composable
private fun Toggle(label: String, icon: CallIcon, on: Boolean, onClick: () -> Unit) {
    // Açılıp kapanırken renk ve boyut yumuşakça değişir
    val bg by androidx.compose.animation.animateColorAsState(if (on) Color.White else Color(0x30FFFFFF), label = "bg")
    val scale by androidx.compose.animation.core.animateFloatAsState(if (on) 1.06f else 1f,
        androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 400f), label = "sc")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(76.dp).graphicsLayer(scaleX = scale, scaleY = scale).clip(CircleShape).background(bg)
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Transparent)))
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.05f))), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) { CallIconView(icon, if (on) Color.Black else Color.White, 30.dp) }
        Text(label, Modifier.padding(top = 6.dp), color = Color.White, fontSize = 13.sp, maxLines = 1, softWrap = false)
    }
}

@Composable
fun RoundButton(label: String, color: Color, icon: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(76.dp).clip(CircleShape).background(color).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            when (icon) {
                // Ahize: dolu, ortalanmış; kapatma düğmesinde yatık
                "✆" -> Box(Modifier.graphicsLayer(rotationZ = if (color.red > 0.8f && color.green < 0.5f) 135f else 0f)) { PhoneGlyph(Color.White, 34.dp, filled = true) }
                else -> Text(icon, fontSize = 30.sp, color = Color.White)
            }
        }
        if (label.isNotEmpty()) Text(label, Modifier.padding(top = 6.dp), color = Color.White, fontSize = 13.sp, maxLines = 1, softWrap = false)
    }
}

private val KEYS = listOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO",
    "7" to "PQRS", "8" to "TUV", "9" to "WXYZ", "*" to "", "0" to "+", "#" to "")

/** Tuş takımı; hem çevirmede hem görüşme sırasında kullanılır. */
@Composable
fun Keys(small: Boolean = false, dark: Boolean = true, onLong0: (() -> Unit)? = null, onKey: (String) -> Unit) {
    val size = if (small) 68.dp else 84.dp
    Column(verticalArrangement = Arrangement.spacedBy(if (small) 10.dp else 14.dp)) {
        KEYS.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(if (small) 22.dp else 26.dp)) {
                row.forEach { (d, letters) ->
                    Column(
                        Modifier.size(size).then(if (small) Modifier.clip(CircleShape).background(Color(0x33FFFFFF)) else Modifier.glass(CircleShape, elevation = 3.dp))
                            .then(
                                if (d == "0" && onLong0 != null)
                                    Modifier.combinedClickableCompat(onClick = { onKey(d) }, onLong = onLong0)
                                else Modifier.clickable { onKey(d) }
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                    ) {
                        Text(d, fontSize = if (small) 28.sp else 34.sp, color = if (dark) Color.White else Color.Black)
                        if (letters.isNotEmpty()) Text(letters, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (dark) Color(0xFFCCD2DA) else Color(0xFF55595F))
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit, onLong: () -> Unit) =
    this.combinedClickable(onClick = onClick, onLongClick = onLong)

/** Ülke kodu küçük bir kutuda, numara yanında; ayrıştırılamazsa numara olduğu gibi yazılır. */
@Composable
fun PhoneNumber(raw: String, color: Color, size: androidx.compose.ui.unit.TextUnit, codeBg: Color, modifier: Modifier = Modifier, center: Boolean = false) {
    val parts = remember(raw) { splitNumber(raw) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (center) Arrangement.Center else Arrangement.Start) {
        if (parts == null) {
            Text(raw, color = color, fontSize = size, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            Text(parts.first, Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).background(codeBg)
                .padding(horizontal = 5.dp), color = color, fontSize = size * 0.78f, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(parts.second, Modifier.padding(start = 6.dp), color = color, fontSize = size, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** +90 numaraları ülke kodu, alan kodu ve numara kutucukları olarak; diğerleri düz metin. */
@Composable
fun PhoneChips(raw: String, color: Color, box: Color, modifier: Modifier = Modifier) {
    val parts = remember(raw) { trParts(raw) }
    if (parts == null) {
        Text(raw, color = color, fontSize = 17.sp, modifier = modifier)
    } else Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        parts.forEachIndexed { i, part ->
            Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(box)
                .padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(part, color = if (i == 0) Color(0xFF3D7BFF) else color, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SmallAction(icon: String, label: String, color: Color = Color(0x33FFFFFF), onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(color).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Text(icon, fontSize = 22.sp, color = Color.White)
        }
        Text(label, Modifier.padding(top = 6.dp), color = Color.White, fontSize = 13.sp)
    }
}

/** iOS'taki "cevaplamak için kaydır" çubuğu. */
@Composable
private fun SlideToAnswer(onAnswer: () -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    var width by remember { mutableIntStateOf(0) }
    val knob = with(density) { 68.dp.toPx() }
    val pad = with(density) { 5.dp.toPx() }
    val max = (width - knob - pad * 2).coerceAtLeast(1f)
    var x by remember { mutableFloatStateOf(0f) }
    val anim = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    var answered by remember { mutableStateOf(false) }
    val shimmer = androidx.compose.animation.core.rememberInfiniteTransition(label = "s")
    val glow by shimmer.animateFloat(0.35f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween<Float>(1100),
        androidx.compose.animation.core.RepeatMode.Reverse), label = "g")
    Box(Modifier.fillMaxWidth().height(78.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(39.dp)).background(Color(0x44FFFFFF))
        .onSizeChanged { width = it.width }, contentAlignment = Alignment.CenterStart) {
        Text("Cevaplamak için kaydır", Modifier.fillMaxWidth().padding(start = 60.dp), color = Color.White.copy(alpha = glow * (1f - (x / max).coerceIn(0f, 1f))),
            fontSize = 19.sp, textAlign = TextAlign.Center)
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((pad + x + anim.value).toInt(), 0) }.size(68.dp).clip(CircleShape).background(Color(0xFF34C77B))
            .draggable(androidx.compose.foundation.gestures.rememberDraggableState { d -> if (!answered) x = (x + d).coerceIn(0f, max) },
                androidx.compose.foundation.gestures.Orientation.Horizontal,
                onDragStopped = {
                    if (x > max * 0.8f) { x = max; answered = true; onAnswer() }
                    else { val from = x; x = 0f; scope.launch { anim.snapTo(from); anim.animateTo(0f) } }
                }), contentAlignment = Alignment.Center) {
            PhoneGlyph(Color.White, 32.dp, filled = true)
        }
    }
}


/** "Hatırlat": 1 saat sonra "geri ara" bildirimi. */
fun remindLater(context: Context, number: String, name: String?) {
    val i = Intent(context, RemindReceiver::class.java).putExtra("number", number).putExtra("name", name ?: number)
    val pi = PendingIntent.getBroadcast(context, number.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    context.getSystemService(android.app.AlarmManager::class.java).set(android.app.AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 60 * 60_000L, pi)
    android.widget.Toast.makeText(context, "1 saat sonra hatırlatılacak", android.widget.Toast.LENGTH_SHORT).show()
}

class RemindReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val number = intent.getStringExtra("number").orEmpty()
        val name = intent.getStringExtra("name") ?: number
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("hatirlat", "Hatırlatmalar", NotificationManager.IMPORTANCE_HIGH))
        val dial = PendingIntent.getActivity(context, number.hashCode(), Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:$number")).setPackage(context.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(number.hashCode(), Notification.Builder(context, "hatirlat").setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle("$name kişisini geri ara").setContentText("Gelen aramayı sonra hatırlatmamı istedin").setContentIntent(dial).setAutoCancel(true).build())
    }
}


enum class CallIcon { MUTE, KEYPAD, SPEAKER, HOLD, CONTACTS, ADD }

/** Arama ekranı düğmeleri: HyperOS 4 tarzı tek tip, yuvarlak uçlu çizgi simgeler. */
@Composable
private fun CallIconView(icon: CallIcon, color: Color, size: androidx.compose.ui.unit.Dp) {
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val k = this.size.width / 24f
        val w = 2.1f * k // HyperOS 4: biraz kalın, yuvarlak uçlu çizgiler
        val st = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        fun o(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x * k, y * k)
        fun ln(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, o(x1, y1), o(x2, y2), w, androidx.compose.ui.graphics.StrokeCap.Round)
        fun path(b: androidx.compose.ui.graphics.Path.() -> Unit) = drawPath(androidx.compose.ui.graphics.Path().apply(b), color, style = st)
        when (icon) {
            CallIcon.MUTE -> { // üstü çizili mikrofon
                drawRoundRect(color, o(9f, 3f), androidx.compose.ui.geometry.Size(6f * k, 11f * k), androidx.compose.ui.geometry.CornerRadius(3f * k), style = st)
                path { moveTo(5.5f * k, 11f * k); cubicTo(5.5f * k, 14.8f * k, 8.4f * k, 17.5f * k, 12f * k, 17.5f * k); cubicTo(15.6f * k, 17.5f * k, 18.5f * k, 14.8f * k, 18.5f * k, 11f * k) }
                ln(12f, 17.5f, 12f, 21f); ln(9f, 21f, 15f, 21f)
                ln(4f, 3.5f, 20f, 20.5f)
            }
            CallIcon.KEYPAD -> for (r in 0..3) for (c in 0..2) if (r < 3 || c == 1)
                drawCircle(color, 1.55f * k, o(6f + c * 6f, 3.5f + r * 5.7f))
            CallIcon.SPEAKER -> {
                path { moveTo(3.5f * k, 9f * k); lineTo(7f * k, 9f * k); lineTo(11.5f * k, 5f * k); lineTo(11.5f * k, 19f * k); lineTo(7f * k, 15f * k); lineTo(3.5f * k, 15f * k); close() }
                path { moveTo(15f * k, 9f * k); cubicTo(16.4f * k, 10.4f * k, 16.4f * k, 13.6f * k, 15f * k, 15f * k) }
                path { moveTo(17.8f * k, 6.2f * k); cubicTo(21f * k, 9.4f * k, 21f * k, 14.6f * k, 17.8f * k, 17.8f * k) }
            }
            CallIcon.HOLD -> {
                drawRoundRect(color, o(6.5f, 5f), androidx.compose.ui.geometry.Size(3.5f * k, 14f * k), androidx.compose.ui.geometry.CornerRadius(1.2f * k), style = st)
                drawRoundRect(color, o(14f, 5f), androidx.compose.ui.geometry.Size(3.5f * k, 14f * k), androidx.compose.ui.geometry.CornerRadius(1.2f * k), style = st)
            }
            CallIcon.CONTACTS -> {
                drawCircle(color, 4f * k, o(12f, 8f), style = st)
                path { moveTo(4.5f * k, 20.5f * k); cubicTo(5f * k, 16.5f * k, 8f * k, 14.5f * k, 12f * k, 14.5f * k); cubicTo(16f * k, 14.5f * k, 19f * k, 16.5f * k, 19.5f * k, 20.5f * k) }
            }
            CallIcon.ADD -> {
                drawCircle(color, 3.6f * k, o(9.5f, 8f), style = st)
                path { moveTo(3f * k, 20f * k); cubicTo(3.5f * k, 16.2f * k, 6.2f * k, 14.3f * k, 9.5f * k, 14.3f * k); cubicTo(11.2f * k, 14.3f * k, 12.7f * k, 14.8f * k, 13.8f * k, 15.7f * k) }
                ln(18.5f, 12.5f, 18.5f, 20.5f); ln(14.5f, 16.5f, 22.5f, 16.5f)
            }
        }
    }
}
