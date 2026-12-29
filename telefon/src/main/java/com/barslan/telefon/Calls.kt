@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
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
import androidx.compose.ui.draw.shadow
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
            service?.surenBildirim()
        }
    }

    fun number(call: Call?) = call?.details?.handle?.schemeSpecificPart.orEmpty()
}

/**
 * Gelen aramanın açılmadan bitmesini izler. Yalnız cevapsız (MISSED) aramalar bildirilir;
 * kullanıcının reddettiği aramalar bildirilmez.
 */
private fun missedWatcher(service: CallService) = object : Call.Callback() {
    private var done = false
    private fun watch(c: Call, state: Int) {
        if (done || state != Call.STATE_DISCONNECTED) return
        if (c.details.disconnectCause.code == android.telecom.DisconnectCause.MISSED) {
            done = true
            missedSoon(service.applicationContext, Calls.number(c))
        }
    }
    override fun onStateChanged(c: Call, newState: Int) = watch(c, newState)
    override fun onDetailsChanged(c: Call, details: Call.Details) = watch(c, c.state)
}

/** Cevapsız aramalar. Sayı bellekte tutulmaz, arama kaydından okunur; böylece kayıtla her zaman aynıdır. */
object MissedCalls {
    const val TAG = "missed"
    fun prefs(c: Context): android.content.SharedPreferences = c.getSharedPreferences("cevapsiz", Context.MODE_PRIVATE)
}

/** Arama kaydı biraz geç yazılır; bildirimi kısa süre sonra göster, kayıt geciktiyse bir kez daha dene. */
private fun missedSoon(app: Context, number: String) {
    val h = android.os.Handler(app.mainLooper)
    listOf(1500L, 4000L).forEach { ms ->
        h.postDelayed({ Thread { runCatching { notifyMissed(app, number) }; cancelSystemMissed(app) }.start() }, ms)
    }
}

/** Sistemin kendi cevapsız arama bildirimini kaldırır; aynı arama iki kez bildirilmesin. */
private fun cancelSystemMissed(context: Context) {
    runCatching { context.getSystemService(android.telecom.TelecomManager::class.java).cancelMissedCallsNotification() }
}

/**
 * Sistem, varsayılan arama uygulamasında bu alıcı varsa kendi cevapsız arama bildirimini göstermez, işi uygulamaya bırakır.
 * Alıcı kaldırılırsa her cevapsız arama iki bildirim olarak görünür.
 */
class MissedReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == DISMISS) { i.getStringExtra("key")?.let { MissedCalls.prefs(c).edit().putLong("t:$it", System.currentTimeMillis()).apply() }; return }
        if (i.action != android.telecom.TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION) return
        if (i.getIntExtra(android.telecom.TelecomManager.EXTRA_NOTIFICATION_COUNT, 0) <= 0) return
        val number = i.getStringExtra(android.telecom.TelecomManager.EXTRA_NOTIFICATION_PHONE_NUMBER) ?: return
        val app = c.applicationContext
        val pending = goAsync()
        Thread { try { runCatching { notifyMissed(app, number) } } finally { pending.finish() } }.start()
    }
    companion object { const val DISMISS = "com.barslan.telefon.CEVAPSIZ_KAPAT" }
}

/** Cevapsız arama bildirimi: adı/numarası, Geri ara ve Mesaj düğmeleri. Aynı kişiden gelenler tek bildirimde birikir. */
@Synchronized
fun notifyMissed(context: Context, number: String) {
    if (context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
    val key = canonNumber(number).ifBlank { "gizli" }
    val prefs = MissedCalls.prefs(context)
    // Uygulama son açıldığından ya da bu bildirim kaydırıldığından beri gelen cevapsızlar
    val since = maxOf(prefs.getLong("t", 0L), prefs.getLong("t:$key", 0L), System.currentTimeMillis() - 86_400_000L)
    val missed = loadCalls(context).filter { it.type == android.provider.CallLog.Calls.MISSED_TYPE && it.date > since && canonNumber(it.number).ifBlank { "gizli" } == key }
    val newest = missed.maxOfOrNull { it.id } ?: return
    if (prefs.getLong("id:$key", -1L) == newest) return   // bu arama zaten bildirildi
    prefs.edit().putLong("id:$key", newest).apply()
    val count = missed.size
    val nm = context.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel("missed", "Cevapsız aramalar", NotificationManager.IMPORTANCE_HIGH))
    val name = nameFor(context, number) ?: companyName(number) ?: number.takeIf { it.isNotBlank() }?.let { prettyNumber(it) } ?: "Gizli numara"
    val rc = key.hashCode()
    fun act(id: Int, intent: Intent) = PendingIntent.getActivity(context, rc + id,
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val icon = android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_call)
    val n = Notification.Builder(context, "missed")
        .setSmallIcon(R.drawable.ic_call)
        .setContentTitle(name)
        .setContentText(if (count > 1) "$count cevapsız arama" else "Cevapsız arama")
        .setCategory(Notification.CATEGORY_MISSED_CALL)
        .setAutoCancel(true)
        .setContentIntent(act(0, Intent(context, MainActivity::class.java)))
        .setDeleteIntent(PendingIntent.getBroadcast(context, rc, Intent(context, MissedReceiver::class.java).setAction(MissedReceiver.DISMISS).putExtra("key", key),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .addAction(Notification.Action.Builder(icon, "Geri ara",
            act(1, Intent(Intent.ACTION_CALL, android.net.Uri.fromParts("tel", number, null)))).build())
        .addAction(Notification.Action.Builder(icon, "Mesaj",
            act(2, Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:$number")))).build())
        .build()
    nm.notify(MissedCalls.TAG + ":" + key, 2, n)
}

/** Uygulama açılınca (ya da bildirim dokununca) cevapsız sayaçları ve bildirimleri temizler. */
fun clearMissed(context: Context) {
    MissedCalls.prefs(context).edit().putLong("t", System.currentTimeMillis()).apply()
    cancelSystemMissed(context)
    val nm = context.getSystemService(NotificationManager::class.java)
    nm.activeNotifications.filter { it.tag?.startsWith(MissedCalls.TAG + ":") == true }.forEach { nm.cancel(it.tag, it.id) }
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
        if (call.state == Call.STATE_RINGING) call.registerCallback(missedWatcher(this))
        Calls.list.add(call)
        Calls.state = call.state
        val open = Intent(this, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (call.state == Call.STATE_RINGING) showIncoming(call, open) else startActivity(open)
        surenBildirim()
    }

    override fun onCallRemoved(call: Call) {
        if (call == Calls.current) Calls.lastNumber = Calls.number(call)
        call.unregisterCallback(Calls.callback)
        Calls.list.remove(call)
        Calls.state = Calls.current?.state ?: Call.STATE_DISCONNECTED
        if (Calls.list.none { it.state == Call.STATE_RINGING }) getSystemService(NotificationManager::class.java).cancel(1)
        surenBildirim()
        // Arama kaydı biraz geç yazılır; widget'ı kısa bir süre sonra yenile
        android.os.Handler(mainLooper).postDelayed({ Thread { runCatching { refreshPhoneWidgets(applicationContext) } }.start() }, 2500)
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        Calls.muted = audioState.isMuted
        Calls.speaker = audioState.route == CallAudioState.ROUTE_SPEAKER
        surenBildirim()
    }

    /** Süren görüşme: kişi, süre ve Kapat, Hoparlör, Sessiz düğmeleri. Dokununca arama ekranına döner; görüşme bitince kalkar. */
    fun surenBildirim() {
        val nm = getSystemService(NotificationManager::class.java)
        val call = Calls.list.lastOrNull { it.state !in setOf(Call.STATE_RINGING, Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED) } ?: run { nm.cancel(SUREN); return }
        nm.createNotificationChannel(NotificationChannel("suren", "Süren görüşme", NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null); enableVibration(false); setShowBadge(false) })
        val number = Calls.number(call); val suruyor = call.state == Call.STATE_ACTIVE; val basla = call.details?.connectTimeMillis?.takeIf { it > 0 }
        fun dugme(ad: String, is_: String) = Notification.Action.Builder(null, ad, PendingIntent.getBroadcast(this, 0, Intent(this, GorusmeDugmesi::class.java).setAction(is_), PendingIntent.FLAG_IMMUTABLE)).build()
        val open = Intent(this, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val n = Notification.Builder(this, "suren")
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(nameFor(this, number) ?: companyName(number) ?: number.takeIf { it.isNotBlank() }?.let { prettyNumber(it) } ?: "Gizli numara")
            .setContentText(when { call.state == Call.STATE_HOLDING -> "Beklemede"; suruyor -> "Görüşme sürüyor"; else -> "Aranıyor…" })
            .setCategory(Notification.CATEGORY_CALL).setColor(0xFF1F9D57.toInt())
            .setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setShowWhen(suruyor && basla != null).setUsesChronometer(suruyor && basla != null).setWhen(basla ?: System.currentTimeMillis())
            .setContentIntent(PendingIntent.getActivity(this, 3, open, PendingIntent.FLAG_IMMUTABLE))
            .addAction(dugme("Kapat", "kapat")).addAction(dugme(if (Calls.speaker) "Hoparlörü kapat" else "Hoparlör", "hoparlor")).addAction(dugme(if (Calls.muted) "Sesi aç" else "Sessiz", "sessiz"))
            .build()
        runCatching { nm.notify(SUREN, n) }
    }

    /** Gelen arama: ekran kilitliyse tam ekran bildirim, değilse doğrudan arama ekranı. */
    private fun showIncoming(call: Call, open: Intent) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("incoming", "Gelen aramalar", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
        val pending = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE)
        val number = Calls.number(call)
        val n = Notification.Builder(this, "incoming")
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(nameFor(this, number) ?: companyName(number) ?: number.takeIf { it.isNotBlank() }?.let { prettyNumber(it) } ?: "Gizli numara")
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

private const val SUREN = 3

/** Süren görüşme bildirimindeki düğmeler. */
class GorusmeDugmesi : android.content.BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val s = Calls.service ?: return
        when (i.action) {
            "kapat" -> Calls.list.lastOrNull { it.state != Call.STATE_RINGING }?.disconnect()
            "hoparlor" -> s.setAudioRoute(if (Calls.speaker) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER)
            "sessiz" -> s.setMuted(!Calls.muted)
        }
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
    val name = remember(number) { nameFor(context, number) ?: companyName(number) }
    val photo by produceState<android.graphics.Bitmap?>(null, number) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { photoFor(context, number) }
    }
    // Kişiye özel seçim > herkes için seçilen ekran (rehber fotoğrafı yalnızca seçilirse tam ekran olur)
    val secim = remember(number) { AramaTemasi.oku(context, number) }
    val ozel by produceState<android.graphics.Bitmap?>(null, secim) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AramaTemasi.resim(context, secim) }
    }
    // "Herkes için" seçilen fotoğraf
    val herkes by produceState<android.graphics.Bitmap?>(null, Unit) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AramaTemasi.resim(context, AramaTemasi.genel(context)) }
    }
    val zemin = ozel ?: when (secim) { null -> herkes; AramaTemasi.REHBER -> photo ?: herkes; else -> null }
    val tema = remember(secim) { AramaTemasi.tema(secim) ?: AramaTemasi.tema(AramaTemasi.genel(context)) ?: TEMALAR[4] }
    val kaydir = remember { AramaTemasi.kaydir(context) }
    val state = Calls.state
    var keypad by remember { mutableStateOf(false) }
    var replies by remember { mutableStateOf(false) }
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
    Box(Modifier.fillMaxSize().background(tema.brush)) {
        zemin?.let {
            // Fotoğraf bulanıksız, tam ekran
            androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            // Yazılar okunsun diye yalnızca üst ve alt kenarlar hafifçe karartılır; fotoğraf ortada açık kalır
            Box(Modifier.fillMaxSize().background(PERDE))
        }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val ringing = state == Call.STATE_RINGING
        Spacer(Modifier.height(if (ringing) 40.dp else 12.dp))
        if (ringing) {
            Text("Gelen arama", Modifier.fillMaxWidth(), color = Color.White, fontSize = 18.sp, textAlign = TextAlign.Center, maxLines = 1)
            Text(name ?: fallbackTitle, Modifier.fillMaxWidth().padding(top = 6.dp), color = Color.White, fontSize = 42.sp, lineHeight = 47.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (number.isNotBlank()) PhoneNumber(number, Color(0xFFE6E9EE), 17.sp, Color(0x33FFFFFF), Modifier.fillMaxWidth().padding(top = 6.dp), center = true)
            if (zemin == null) {
                Spacer(Modifier.height(36.dp))
                Box(Modifier.size(148.dp).clip(CircleShape).background(avatarColor(name ?: number)), contentAlignment = Alignment.Center) {
                    if (photo != null) photo?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    else if (initials(name ?: "").isNotEmpty()) Text(initials(name ?: ""), color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Medium)
                    else PersonGlyph(Color.White, 66.dp)
                }
            }
        } else {
            // Görüşme: ortada kişi, altında numara ve süre; tuşlar açıkken yer kalsın diye küçülür
            val b = if (keypad) 64.dp else 104.dp
            Box(Modifier.padding(top = if (keypad) 0.dp else 24.dp).size(b).clip(CircleShape).background(avatarColor(name ?: number)), contentAlignment = Alignment.Center) {
                photo?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                if (photo == null) {
                    if (initials(name ?: "").isNotEmpty()) Text(initials(name ?: ""), color = Color.White, fontSize = if (keypad) 24.sp else 38.sp, fontWeight = FontWeight.SemiBold)
                    else DolguIkon(Dolgu.KISI, Color.White, if (keypad) 30.dp else 48.dp)
                }
            }
            Text(name ?: fallbackTitle, Modifier.fillMaxWidth().padding(top = 12.dp), color = Color.White, fontSize = if (keypad) 24.sp else 34.sp, lineHeight = if (keypad) 28.sp else 39.sp,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = if (keypad) 1 else 2, overflow = TextOverflow.Ellipsis)
            if (number.isNotBlank()) PhoneNumber(number, Color(0xFFD0D5DC), 16.sp, Color(0x33FFFFFF), Modifier.fillMaxWidth().padding(top = 4.dp), center = true)
            Text(status, Modifier.padding(top = 4.dp), color = Color(0xFFC3C9D2), fontSize = 17.sp, maxLines = 1)
        }
        if (keypad) Text(typed.takeLast(16), Modifier.padding(top = 12.dp), color = Color.White, fontSize = 28.sp, maxLines = 1)
        Spacer(Modifier.weight(1f))
        if (state == Call.STATE_RINGING) {
            val done = { context.getSystemService(NotificationManager::class.java).cancel(1) }
            Row(Modifier.fillMaxWidth().padding(bottom = 32.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Hap("Mesajla yanıtla", Modifier.weight(1f)) { replies = true }
                Hap("Sonra hatırlat", Modifier.weight(1f)) { remindLater(context, number, name); call?.reject(false, null); done() }
            }
            if (kaydir) {
                SlideToAnswer { call?.answer(VideoProfile.STATE_AUDIO_ONLY); done() }
                Hap("Reddet", Modifier.padding(top = 14.dp).fillMaxWidth(), Color(0xFFD9363C)) { call?.reject(false, null); done() }
            } else Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                RoundButton("Reddet", Color(0xFFE0383E), "✆") { call?.reject(false, null); done() }
                RoundButton("Aç", Color(0xFF1F9D57), "✆") { call?.answer(VideoProfile.STATE_AUDIO_ONLY); done() }
            }
            if (replies) QuickReplies(number, onPick = { text ->
                replies = false
                call?.reject(false, null); done()
                // Mesaj uygulamasını hazır metinle açar; gönder tuşu kullanıcıda kalır (SMS izni istenmez)
                runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:$number")).putExtra("sms_body", text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }, onDismiss = { replies = false })
        } else {
            if (keypad) {
                Keys(small = true) { d ->
                    typed += d
                    call?.playDtmfTone(d[0]); call?.stopDtmfTone()
                }
            } else {
                val holding = state == Call.STATE_HOLDING
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Toggle("Sessiz", Dolgu.SESSIZ, Calls.muted) { Calls.service?.setMuted(!Calls.muted) }
                    Toggle("Tuşlar", Dolgu.TUSLAR, false) { keypad = true }
                    Toggle("Hoparlör", Dolgu.HOPARLOR, Calls.speaker) {
                        Calls.service?.setAudioRoute(if (Calls.speaker) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER)
                    }
                }
                Spacer(Modifier.height(22.dp))
                val other = Calls.list.firstOrNull { it != call && it.state != Call.STATE_DISCONNECTED }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    if (other != null && call != null) {
                        // İki görüşme varken: konferans (birleştir) ve aralarında geçiş
                        Toggle("Birleştir", Dolgu.BIRLESTIR, false) {
                            call.conference(other)
                            if (call.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE)) call.mergeConference()
                        }
                        Toggle("Değiştir", Dolgu.DEGISTIR, false) { call.hold(); other.unhold() }
                    } else Toggle("Beklet", Dolgu.BEKLET, holding) { if (holding) call?.unhold() else call?.hold() }
                    Toggle("Kişiler", Dolgu.KISI, false) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.provider.ContactsContract.Contacts.CONTENT_URI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                    if (other == null) Toggle("Arama ekle", Dolgu.KISI_EKLE, false) {
                        // Telefon'un tuş takımı açılır; yeni arama başlayınca ilki beklemeye alınır, sonra Birleştir çıkar
                        runCatching { context.startActivity(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_DIAL)
                            .setData(android.net.Uri.parse("tel:")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }
                if (other != null) {
                    val oname = remember(other) { Calls.number(other) }
                    Text("Diğer görüşme: ${oname.ifBlank { "Gizli numara" }} · " + if (other.state == Call.STATE_HOLDING) "beklemede" else "açık",
                        Modifier.padding(top = 14.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(Color(0x30FFFFFF))
                            .padding(horizontal = 14.dp, vertical = 8.dp), color = Color.White, fontSize = 14.sp)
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
private fun Toggle(label: String, icon: Dolgu, on: Boolean, onClick: () -> Unit) {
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
        ) { DolguIkon(icon, if (on) Color(0xFF11151D) else Color.White, 32.dp) }
        Text(label, Modifier.padding(top = 6.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}

@Composable
fun RoundButton(label: String, color: Color, icon: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val kirmizi = color.red > 0.8f && color.green < 0.5f
        val ton = if (kirmizi) listOf(Color(0xFFFF6259), Color(0xFFE8352C)) else if (color.green > color.red) listOf(Color(0xFF46DB7C), Color(0xFF1FA855)) else listOf(color, color)
        Box(Modifier.size(78.dp).shadow(14.dp, CircleShape, ambientColor = ton[1], spotColor = ton[1]).clip(CircleShape).background(Brush.verticalGradient(ton)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            when (icon) {
                // Ahize: dolu, ortalanmış; kapatma düğmesinde yatık
                "✆" -> DolguIkon(if (kirmizi) Dolgu.KAPAT else Dolgu.ARA, Color.White, 36.dp)
                else -> Text(icon, fontSize = 30.sp, color = Color.White)
            }
        }
        if (label.isNotEmpty()) Text(label, Modifier.padding(top = 6.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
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
                        Text(d, fontSize = if (small) 30.sp else 38.sp, lineHeight = if (small) 32.sp else 40.sp, fontWeight = FontWeight.Normal, color = if (dark) Color.White else Color.Black)
                        if (letters.isNotEmpty()) Text(letters, fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold, color = if (dark) Color(0xFFCCD2DA) else Color(0xFF55595F))
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit, onLong: () -> Unit) =
    this.combinedClickable(onClick = onClick, onLongClick = onLong)

/** "+90 530 030 36 99" biçiminde tek satır; ayrıştırılamazsa numara olduğu gibi yazılır. */
@Composable
fun PhoneNumber(raw: String, color: Color, size: androidx.compose.ui.unit.TextUnit, codeBg: Color, modifier: Modifier = Modifier, center: Boolean = false) {
    val parts = remember(raw) { splitNumber(raw) }
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(modifier.combinedClickable(onClick = {}, onLongClick = { copyNumber(context, raw) }), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (center) Arrangement.Center else Arrangement.Start) {
        if (parts == null) {
            Text(shortCode(raw) ?: raw, color = color, fontSize = size, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            // Ülke kodu da diğer rakamlar gibi, kutusuz
            Text(parts.first + " " + parts.second, color = color, fontSize = size, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** +90 numaraları "+90 543 485 70 69" biçiminde düz metin. */
@Composable
fun PhoneChips(raw: String, color: Color, box: Color, modifier: Modifier = Modifier) {
    val parts = remember(raw) { trParts(raw) }
    if (parts == null) {
        Text(shortCode(raw) ?: raw, color = color, fontSize = 17.sp, modifier = modifier)
    } else Text(parts.joinToString(" "), color = color, fontSize = 17.sp, maxLines = 1, modifier = modifier)
}

@Composable
private fun Hap(text: String, modifier: Modifier, color: Color = Color(0x80140C23), onClick: () -> Unit) {
    val sekil = androidx.compose.foundation.shape.RoundedCornerShape(27.dp)
    Box(modifier.height(54.dp).clip(sekil).background(color).border(1.dp, Color(0x40FFFFFF), sekil).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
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


/** Gelen aramayı hazır bir mesajla yanıtla (Google Telefon'daki gibi). */
@Composable
private fun QuickReplies(number: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val presets = listOf(
        "Şu an konuşamıyorum, sonra arayacağım.",
        "Toplantıdayım, müsait olunca dönerim.",
        "Yoldayım, birazdan ararım.",
        "Sonra arayabilir misin?"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hazır mesajla yanıtla") },
        text = {
            Column {
                presets.forEach { p ->
                    Text(p, Modifier.fillMaxWidth().clickable { onPick(p) }.padding(vertical = 12.dp), fontSize = 16.sp)
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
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


