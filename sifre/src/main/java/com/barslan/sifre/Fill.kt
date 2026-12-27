package com.barslan.sifre

import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.app.assist.AssistStructure.ViewNode
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import android.widget.Toast

/** Ekrandaki giriş formu. */
class Form(val pkg: String, val host: String, val https: Boolean, val user: AutofillId?, val pass: AutofillId?, val userText: String, val passText: String, val otp: List<AutofillId> = emptyList()) {
    /** Site adına yalnızca tarayıcılarda güvenilir; başka uygulama kendini istediği site gibi gösterebilir. */
    val browser get() = pkg in BROWSERS
    val site get() = if (browser) host else ""
    val ids get() = (listOfNotNull(user, pass) + otp).toTypedArray()
    /** Yalnızca iki adımlı kod sorulan ekran. */
    val onlyCode get() = user == null && pass == null
    val label get() = if (site.isNotEmpty()) site else Kasa.appName(pkg)

    fun matches(l: List<Entry>): List<Entry> {
        if (site.isNotEmpty()) return l.filter { Site.same(it.host, site) && (https || it.url.startsWith("http://")) }.sortedByDescending { it.host == site }
        if (browser) return emptyList()
        val id = Kasa.appId(pkg) ?: return emptyList()
        return l.filter { id in it.apps }
    }

    companion object {
        val BROWSERS = setOf("com.barslan.tarayici", "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary", "org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix", "org.mozilla.focus", "org.mozilla.klar",
            "com.sec.android.app.sbrowser", "com.sec.android.app.sbrowser.beta", "com.microsoft.emmx", "com.brave.browser", "com.opera.browser", "com.opera.mini.native", "com.opera.gx", "com.vivaldi.browser",
            "com.duckduckgo.mobile.android", "com.mi.globalbrowser", "com.android.browser", "com.yandex.browser", "com.kiwibrowser.browser", "com.ecosia.android", "app.vanadium.browser", "org.cromite.cromite")

        private class F(val n: ViewNode, val host: String, val https: Boolean, val kind: Int) // 0 metin, 1 kullanıcı adı, 2 şifre, 3 iki adımlı kod

        fun of(s: AssistStructure): Form? {
            val pkg = s.activityComponent.packageName; val l = ArrayList<F>()
            fun walk(n: ViewNode, h: String, sec: Boolean) {
                if (n.visibility != View.VISIBLE) return
                val d = n.webDomain?.lowercase(); val host = if (d.isNullOrEmpty()) h else Site.host(d); val https = if (d.isNullOrEmpty()) sec else n.webScheme != "http"
                if (n.autofillId != null && n.autofillType == View.AUTOFILL_TYPE_TEXT) kind(n)?.let { l += F(n, host, https, it) }
                for (i in 0 until n.childCount) walk(n.getChildAt(i), host, https)
            }
            for (i in 0 until s.windowNodeCount) walk(s.getWindowNodeAt(i).rootViewNode, "", true)
            val p = l.firstOrNull { it.kind == 2 && it.n.isFocused } ?: l.firstOrNull { it.kind == 2 }
            // Firefox alanları sayfadaki sırayla vermeyebilir: önce öncekilere, yoksa sonrakilere de bak
            val u = if (p != null) { val i = l.indexOf(p); val b = l.subList(0, i).filter { it.host == p.host }; val a = l.drop(i + 1).filter { it.host == p.host }
                b.lastOrNull { it.kind == 1 } ?: a.firstOrNull { it.kind == 1 } ?: b.lastOrNull { it.kind == 0 } ?: a.firstOrNull { it.kind == 0 } }
            else l.firstOrNull { it.kind == 1 && it.n.isFocused } ?: l.firstOrNull { it.kind == 1 }
            val k = l.filter { it.kind == 3 }.let { x -> val h = (x.firstOrNull { it.n.isFocused } ?: x.firstOrNull())?.host; x.filter { it.host == h } }
            // Her hane için ayrı kutu olan sayfalarda hepsi, ötekilerde tek alan
            val kutu = k.filter { it.n.maxTextLength == 1 }.takeIf { it.size in 6..8 } ?: listOfNotNull(k.firstOrNull { it.n.isFocused } ?: k.firstOrNull())
            if (kutu.any { it.n.isFocused } || p == null && u == null) kutu.firstOrNull()?.let { x -> return Form(pkg, x.host, x.https, null, null, "", "", kutu.mapNotNull { it.n.autofillId }) }
            val r = p ?: u ?: return null
            fun t(f: F?) = f?.n?.autofillValue?.takeIf { it.isText }?.textValue?.toString() ?: f?.n?.text?.toString().orEmpty()
            return Form(pkg, r.host, r.https, u?.n?.autofillId, p?.n?.autofillId, t(u), t(p))
        }

        private val CODE = Regex("one-time|(^|[^a-z])t?otp|2fa|mfa|two.?factor|authenticator|auth.?code|verification.?code|do[gğ]rulama.?kod|iki.?(adım|adim|a[sş]amal)")
        private val NO = Regex("otp|one-time|sms|captcha|cvv|cvc|card|kart|iban|search|arama|coupon|kupon")
        private val USER = Regex("user|e-?mail|e-?posta|login|kullan|kimlik|tckn|trid|phone|telefon|account|hesap|musteri|member|uye")
        private fun kind(n: ViewNode): Int? {
            val a = n.htmlInfo?.attributes?.associate { it.first.lowercase() to it.second.orEmpty().lowercase() }.orEmpty()
            val hints = n.autofillHints.orEmpty().joinToString(" ").lowercase(); val auto = a["autocomplete"].orEmpty(); val type = a["type"].orEmpty()
            val names = listOf(n.idEntry, n.hint, a["name"], a["id"], a["placeholder"], a["aria-label"]).joinToString(" ") { it.orEmpty().lowercase() }
            if (type in setOf("search", "hidden", "submit", "button", "checkbox", "radio", "date", "file")) return null
            if (CODE.containsMatchIn("$hints $auto $names") && "captcha" !in names) return 3
            if (NO.containsMatchIn("$hints $auto $names")) return null
            val v = n.inputType and InputType.TYPE_MASK_VARIATION; val c = n.inputType and InputType.TYPE_MASK_CLASS
            val pass = type == "password" || "password" in hints || (c == InputType.TYPE_CLASS_TEXT && v in setOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)) || (c == InputType.TYPE_CLASS_NUMBER && v == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
            if (pass) return 2
            if (type == "email" || Regex("username|email|phone").containsMatchIn("$hints $auto") || USER.containsMatchIn(names) || v == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS || v == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS) return 1
            return if (n.htmlInfo == null || type in setOf("", "text", "tel", "number")) 0 else null
        }
    }
}

object Builder {
    private fun view(c: Context, t: String, s: String) = RemoteViews(c.packageName, R.layout.fill_item).apply { setTextViewText(R.id.title, t); setTextViewText(R.id.sub, s) }
    private var req = 100
    private fun ask(c: Context, mode: String) = PendingIntent.getActivity(c, ++req, Intent(c, FillActivity::class.java).putExtra("mode", mode), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_CANCEL_CURRENT).intentSender

    /** Klavyedeki öneri çipi: alana odaklanınca klavyenin üstünde çıkar (Android 11+). */
    @androidx.annotation.RequiresApi(30)
    private fun chip(c: Context, spec: android.widget.inline.InlinePresentationSpec, t: String): android.service.autofill.InlinePresentation {
        val dokun = PendingIntent.getActivity(c, ++req, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val dilim = androidx.autofill.inline.v1.InlineSuggestionUi.newContentBuilder(dokun)
            .setTitle(t)
            .setStartIcon(android.graphics.drawable.Icon.createWithResource(c, R.mipmap.ic_launcher))
            .build().slice
        return android.service.autofill.InlinePresentation(dilim, spec, false)
    }

    @Suppress("DEPRECATION")
    fun data(c: Context, f: Form, e: Entry, inl: android.service.autofill.InlinePresentation? = null): Dataset = Dataset.Builder(view(c, e.user.ifEmpty { e.title }, e.title)).apply {
        f.user?.let { setValue(it, AutofillValue.forText(e.user)) }; f.pass?.let { setValue(it, AutofillValue.forText(e.pass)) }
        if (inl != null) setInlinePresentation(inl)
    }.build()

    @Suppress("DEPRECATION")
    fun locked(c: Context, f: Form): FillResponse = FillResponse.Builder().setAuthentication(f.ids, ask(c, "ac"), view(c, "Şifreler kilitli", "Doldurmak için aç")).apply { info(f)?.let { setSaveInfo(it) } }.build()

    /** Doldurulacak kod; değişmesine 3 saniyeden az kaldıysa sıradaki. */
    private fun kod(o: Otp) = System.currentTimeMillis().let { o.code(if (o.left(it) < 3000) it + 3000 else it) }
    @Suppress("DEPRECATION")
    private fun codeData(c: Context, f: Form, e: Entry, o: Otp, spec: android.widget.inline.InlinePresentationSpec?): Dataset {
        val k = kod(o); val ad = "Kod: ${k.chunked(3).joinToString(" ")}"
        return Dataset.Builder(view(c, ad, e.user.ifEmpty { e.title })).apply {
            if (f.otp.size == k.length) f.otp.forEachIndexed { i, id -> setValue(id, AutofillValue.forText(k[i].toString())) } else setValue(f.otp.first(), AutofillValue.forText(k))
            if (spec != null && Build.VERSION.SDK_INT >= 30) setInlinePresentation(chip(c, spec, ad))
        }.build()
    }

    /** Doldurulacak bir şey yoksa null. */
    @Suppress("DEPRECATION")
    fun response(c: Context, f: Form, l: List<Entry>, specs: List<android.widget.inline.InlinePresentationSpec> = emptyList()): FillResponse? = if (f.onlyCode) {
        val k = f.matches(l).mapNotNull { e -> Otp.of(e.otp)?.let { e to it } }.take(8)
        if (k.isEmpty()) null else FillResponse.Builder().apply { k.forEachIndexed { i, (e, o) -> addDataset(codeData(c, f, e, o, specs.getOrNull(i))) } }.build()
    } else FillResponse.Builder().apply {
        f.matches(l).filter { it.pass.isNotEmpty() }.take(8).forEachIndexed { i, e ->
            val spec = specs.getOrNull(i)
            addDataset(data(c, f, e, if (spec != null && Build.VERSION.SDK_INT >= 30) chip(c, spec, e.user.ifEmpty { e.title }) else null))
        }
        addDataset(Dataset.Builder(view(c, "Şifrelerde ara", f.label)).apply { f.ids.forEach { setValue(it, null) }; setAuthentication(ask(c, "sec")) }.build())
        info(f)?.let { setSaveInfo(it) }
    }.build()

    private fun info(f: Form): SaveInfo? {
        val p = f.pass ?: return null
        // Firefox kaydetmeyi kendisi de sorar; iki pencere çakışınca doldurma, Firefox yeniden açılana kadar duruyor
        if (f.pkg.startsWith("org.mozilla.")) return null
        return SaveInfo.Builder(SaveInfo.SAVE_DATA_TYPE_USERNAME or SaveInfo.SAVE_DATA_TYPE_PASSWORD, arrayOf(p)).apply { f.user?.let { setOptionalIds(arrayOf(it)) } }.setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE).build()
    }
}

class FillService : AutofillService() {
    override fun onFillRequest(r: FillRequest, cancel: CancellationSignal, cb: FillCallback) {
        Kasa.init(this)
        val f = runCatching { Form.of(r.fillContexts.last().structure) }.getOrNull()
        if (f == null || f.pkg == packageName || !Kasa.exists()) return cb.onSuccess(null)
        // Kasa kilitliyse "Şifreler kilitli" önerisi çıkar; parmak izi yalnızca sen dokununca sorulur
        cb.onSuccess(runCatching { if (Kasa.check()) Builder.response(this, f, Kasa.entries, inlineSpecs(r)) else Builder.locked(this, f) }.getOrNull())
    }

    /** Klavye öneri çipleri için alan ölçüleri; Android 11 öncesinde ya da klavye desteklemiyorsa boş. */
    private fun inlineSpecs(r: FillRequest): List<android.widget.inline.InlinePresentationSpec> =
        if (Build.VERSION.SDK_INT >= 30) r.inlineSuggestionsRequest?.inlinePresentationSpecs.orEmpty() else emptyList()

    override fun onSaveRequest(r: SaveRequest, cb: SaveCallback) {
        Kasa.init(this)
        // İki adımlı girişte kullanıcı adı önceki ekranda kalır
        val all = r.fillContexts.mapNotNull { runCatching { Form.of(it.structure) }.getOrNull() }
        val f = all.lastOrNull { it.passText.isNotEmpty() } ?: return cb.onSuccess()
        val user = f.userText.ifEmpty { all.lastOrNull { it.pkg == f.pkg && it.host == f.host && it.userText.isNotEmpty() }?.userText.orEmpty() }
        val n = Entry(Kasa.newId(), f.label.removePrefix("www."), user, f.passText, if (f.site.isNotEmpty()) (if (f.https) "https://" else "http://") + f.site else "", apps = if (f.browser) emptyList() else listOfNotNull(Kasa.appId(f.pkg)), time = System.currentTimeMillis())
        // Android onayı sordu. Giriş ekranı çoğu zaman hemen kapandığı için kendi ekranımıza güvenmeden burada kaydedilir.
        runCatching { if (Kasa.check()) Kasa.keep(n) else Kasa.wait(n) }
            .onSuccess { Toast.makeText(this, if (Kasa.open) "Şifreler'e kaydedildi" else "Şifreler'i ilk açışında eklenecek", Toast.LENGTH_LONG).show(); cb.onSuccess() }
            .onFailure { cb.onFailure("Şifre kaydedilemedi") }
    }
}
