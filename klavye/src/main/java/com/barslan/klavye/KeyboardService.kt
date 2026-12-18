package com.barslan.klavye

import android.Manifest
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

enum class Panel { EMOJI, CLIPBOARD, EDITOR, TRANSLATE, AI, VOICE, MENU, THEME }

/** Klavyenin ekrana yansıyan durumu. */
class KbState {
    var mode by mutableStateOf(Mode.LETTERS)
    var shift by mutableIntStateOf(0)                 // 0 kapalı, 1 bir harf, 2 kilitli
    var panel by mutableStateOf<Panel?>(null)
    var settings by mutableStateOf(Settings())
    var dark by mutableStateOf(false)
    var typed by mutableStateOf("")                   // imleçten önceki yarım kelime
    var strip by mutableStateOf<List<String>>(emptyList())
    var stripBest by mutableIntStateOf(-1)
    var enterLabel by mutableStateOf("↵")
    var buffer by mutableStateOf("")                  // çeviri/yapay zekâ kutusuna yazılan
    var translated by mutableStateOf("")
    var status by mutableStateOf("")
    var from by mutableStateOf("tr")
    var to by mutableStateOf("en")
    var voiceText by mutableStateOf("")
    var selecting by mutableStateOf(false)
    var clips by mutableStateOf<List<String>>(emptyList())
    var freshClip by mutableStateOf<String?>(null)
    var recentEmoji by mutableStateOf<List<String>>(emptyList())
    var tools by mutableStateOf(listOf("ai", "translate", "voice", "editor", "numpad", "clip", "emoji"))
    var calc by mutableStateOf("")
    var glideTrailAlpha by mutableFloatStateOf(0f)
    var noSuggest by mutableStateOf(false)
}

class KeyboardService : InputMethodService(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    val ui = KbState()
    private var info: EditorInfo? = null
    private var undo: Pair<String, String>? = null     // (yazılan, düzeltilmiş + boşluk)
    private var autoSpace = false                       // öneri/kaydırma sonrası eklenen boşluk
    private var glideWord: String? = null
    private var lastShiftTap = 0L
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { onClip() }

    override fun onCreate() {
        super.onCreate()
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
        Dict.load(this)
        ui.clips = Prefs.strings(this, "pano")
        ui.recentEmoji = Prefs.strings(this, "emoji")
        Prefs.strings(this, "araclar").takeIf { it.isNotEmpty() }?.let { saved -> ui.tools = (saved + ui.tools).distinct() }
        runCatching { getSystemService(ClipboardManager::class.java).addPrimaryClipChangedListener(clipListener) }
    }

    override fun onDestroy() {
        runCatching { getSystemService(ClipboardManager::class.java).removePrimaryClipChangedListener(clipListener) }
        stopVoice()
        registry.currentState = Lifecycle.State.DESTROYED
        store.clear()
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode() = false

    override fun onCreateInputView(): View {
        window.window?.let { w ->
            runCatching {
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(w, false)
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT < 35) w.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= 29) w.isNavigationBarContrastEnforced = false
            }
        }
        window.window?.decorView?.let {
            it.setViewTreeLifecycleOwner(this)
            it.setViewTreeViewModelStoreOwner(this)
            it.setViewTreeSavedStateRegistryOwner(this)
        }
        return ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@KeyboardService)
            setViewTreeViewModelStoreOwner(this@KeyboardService)
            setViewTreeSavedStateRegistryOwner(this@KeyboardService)
            setContent { KeyboardUi(this@KeyboardService) }
        }
    }

    override fun onStartInputView(editorInfo: EditorInfo, restarting: Boolean) {
        super.onStartInputView(editorInfo, restarting)
        info = editorInfo
        ui.settings = Prefs.load(this)
        ui.dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val cls = editorInfo.inputType and InputType.TYPE_MASK_CLASS
        val variation = editorInfo.inputType and InputType.TYPE_MASK_VARIATION
        ui.mode = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME) Mode.NUMPAD else Mode.LETTERS
        ui.noSuggest = cls != InputType.TYPE_CLASS_TEXT || variation in setOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_URI, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
        ) || (editorInfo.inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0
        ui.enterLabel = when (editorInfo.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEARCH -> "Ara"; EditorInfo.IME_ACTION_GO -> "→"; EditorInfo.IME_ACTION_SEND -> "➤"
            EditorInfo.IME_ACTION_NEXT -> "→|"; EditorInfo.IME_ACTION_DONE -> "✓"; else -> "↵"
        }.let { if ((editorInfo.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) "↵" else it }
        if (!restarting) { ui.panel = null; ui.shift = 0 }
        undo = null; autoSpace = false; glideWord = null
        autoShift()
        refresh()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        stopVoice()
        ui.selecting = false
    }

    override fun onUpdateSelection(oss: Int, ose: Int, nss: Int, nse: Int, cs: Int, ce: Int) {
        super.onUpdateSelection(oss, ose, nss, nse, cs, ce)
        if (ui.panel == Panel.TRANSLATE || ui.panel == Panel.AI) return
        refresh()
    }

    // ——— yardımcılar ———

    private val internal get() = ui.panel == Panel.TRANSLATE || ui.panel == Panel.AI
    private fun before(n: Int): String = currentInputConnection?.getTextBeforeCursor(n, 0)?.toString() ?: ""

    fun haptic(v: View) {
        if (ui.settings.vibrate) v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }

    private fun autoShift() {
        if (ui.shift == 2 || internal) return
        val ic = currentInputConnection ?: return
        val e = info ?: return
        val caps = ui.settings.autocap && ui.mode == Mode.LETTERS && !ui.noSuggest && ic.getCursorCapsMode(e.inputType) != 0
        ui.shift = if (caps) 1 else 0
    }

    /** Öneri şeridini yeniler: [yazılan] [en iyi] [diğer]. */
    fun refresh() {
        if (internal) return
        val word = before(40).takeLastWhile { it.isLetter() || it == '\'' }
        ui.typed = word
        val calcExpr = if (ui.mode == Mode.NUMPAD) Calc.trailingExpression(before(60)) else ""
        ui.calc = Calc.eval(calcExpr)?.let { "$calcExpr = ${Calc.format(it)}" } ?: ""
        if (ui.noSuggest || word.isEmpty()) {
            if (glideWord == null) { ui.strip = emptyList(); ui.stripBest = -1 }
            return
        }
        glideWord = null
        val upper = word.first().isUpperCase()
        fun cap(s: String) = if (upper) s.replaceFirstChar { it.titlecase(Dict.tr) } else s
        val fix = if (ui.settings.autocorrect) Dict.correction(word) else null
        val list = Dict.complete(word, 4).map(::cap).filter { it != word }
        val out = ArrayList<String>()
        out.add(word)
        if (fix != null) out.add(cap(fix))
        list.forEach { if (it !in out && out.size < 3) out.add(it) }
        ui.strip = out
        ui.stripBest = if (fix != null) 1 else if (Dict.isWord(word)) 0 else if (out.size > 1) -1 else 0
    }

    // ——— yazma ———

    fun typeChar(raw: String) {
        val text = if (ui.shift > 0 && raw.length == 1 && raw[0].isLetter()) raw.uppercase(Dict.tr) else raw
        if (internal) { ui.buffer += text; afterInternal(); if (ui.shift == 1) ui.shift = 0; return }
        val ic = currentInputConnection ?: return
        // Öneri/kaydırmadan sonra noktalama: araya giren boşluğu kaldır
        if (autoSpace && text.length == 1 && text[0] in ".,!?:;)") { if (before(1) == " ") ic.deleteSurroundingText(1, 0) }
        // Noktalamada otomatik düzeltme
        if (text.length == 1 && text[0] in ".,!?:;" && ui.settings.autocorrect && !ui.noSuggest) applyCorrection(false)
        ic.commitText(text, 1)
        autoSpace = false
        undo = null
        if (ui.shift == 1) ui.shift = 0
        if (text.length == 1 && text[0] in ".!?") autoShift()
        refresh()
    }

    private fun applyCorrection(withSpace: Boolean): Boolean {
        val ic = currentInputConnection ?: return false
        val word = before(40).takeLastWhile { it.isLetter() }
        if (word.isEmpty()) return false
        val fix = Dict.correction(word)?.let { f -> if (word.first().isUpperCase()) f.replaceFirstChar { it.titlecase(Dict.tr) } else f }
        if (fix == null || fix == word) { Dict.learn(word); return false }
        ic.beginBatchEdit()
        ic.deleteSurroundingText(word.length, 0)
        ic.commitText(fix + if (withSpace) " " else "", 1)
        ic.endBatchEdit()
        undo = word to (fix + if (withSpace) " " else "")
        return true
    }

    fun space() {
        if (internal) { ui.buffer += " "; afterInternal(); return }
        val ic = currentInputConnection ?: return
        val b = before(3)
        if (ui.settings.doubleSpace && b.length >= 2 && b.last() == ' ' && b[b.length - 2].isLetterOrDigit() && !autoSpace) {
            ic.deleteSurroundingText(1, 0); ic.commitText(". ", 1)
            undo = null; autoSpace = false; ui.shift = 0; autoShift(); refresh(); return
        }
        if (ui.settings.autocorrect && !ui.noSuggest && applyCorrection(true)) { autoSpace = false; autoShift(); refresh(); return }
        ic.commitText(" ", 1)
        undo = null; autoSpace = false
        autoShift(); refresh()
    }

    fun delete() {
        if (internal) { ui.buffer = ui.buffer.dropLast(1); afterInternal(); return }
        val ic = currentInputConnection ?: return
        // Otomatik düzeltmeyi geri al
        undo?.let { (orig, fixed) ->
            if (before(fixed.length) == fixed) {
                ic.beginBatchEdit(); ic.deleteSurroundingText(fixed.length, 0); ic.commitText(orig, 1); ic.endBatchEdit()
                Dict.learn(orig); undo = null; refresh(); return
            }
        }
        undo = null; autoSpace = false
        val sel = ic.getSelectedText(0)
        if (!sel.isNullOrEmpty()) ic.commitText("", 1)
        else if (before(1).isEmpty()) sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        else ic.deleteSurroundingTextInCodePoints(1, 0)
        autoShift(); refresh()
    }

    fun deleteWords(count: Int) {
        if (internal) { repeat(count) { ui.buffer = ui.buffer.trimEnd().dropLastWhile { !it.isWhitespace() } }; afterInternal(); return }
        val ic = currentInputConnection ?: return
        val b = before(400)
        var cut = b.length
        repeat(count) {
            while (cut > 0 && b[cut - 1].isWhitespace()) cut--
            while (cut > 0 && !b[cut - 1].isWhitespace()) cut--
        }
        ic.deleteSurroundingText(b.length - cut, 0)
        autoShift(); refresh()
    }

    fun enter() {
        if (ui.panel == Panel.TRANSLATE) { insertTranslation(); return }
        if (internal) return
        val ic = currentInputConnection ?: return
        val e = info
        val action = (e?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noAction = e == null || (e.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0 ||
            action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED
        if (noAction) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER) else ic.performEditorAction(action)
        undo = null; autoSpace = false
        autoShift(); refresh()
    }

    fun shiftTap() {
        val now = SystemClock.uptimeMillis()
        ui.shift = when {
            ui.shift == 2 -> 0
            now - lastShiftTap < 320 -> 2
            ui.shift == 1 -> 0
            else -> 1
        }
        lastShiftTap = now
    }

    /** Öneri şeridinden seçim: yarım kelimeyi seçilenle değiştirir ve boşluk ekler. */
    fun pick(word: String) {
        if (internal) return
        val ic = currentInputConnection ?: return
        ic.beginBatchEdit()
        val gw = glideWord
        if (gw != null && before(gw.length) == gw) ic.deleteSurroundingText(gw.length, 0)
        else ic.deleteSurroundingText(ui.typed.length, 0)
        ic.commitText("$word ", 1)
        ic.endBatchEdit()
        Dict.learn(word)
        glideWord = null; undo = null; autoSpace = true
        if (ui.shift == 1) ui.shift = 0
        refresh()
    }

    /** Kaydırarak yazılan kelimeyi ekler; alternatifler öneri şeridinde kalır. */
    fun commitGlide(options: List<String>) {
        if (options.isEmpty()) return
        val caps = ui.shift > 0
        val shown = options.map { if (caps) (if (ui.shift == 2) it.uppercase(Dict.tr) else it.replaceFirstChar { c -> c.titlecase(Dict.tr) }) else it }
        val word = shown.first()
        if (internal) {
            if (ui.buffer.isNotEmpty() && !ui.buffer.endsWith(" ")) ui.buffer += " "
            ui.buffer += word; afterInternal(); if (ui.shift == 1) ui.shift = 0; return
        }
        val ic = currentInputConnection ?: return
        val b = before(1)
        ic.beginBatchEdit()
        if (b.isNotEmpty() && !b[0].isWhitespace() && b[0] !in "([{\"'") ic.commitText(" ", 1)
        ic.commitText(word, 1)
        ic.endBatchEdit()
        if (ui.shift == 1) ui.shift = 0
        glideWord = word; undo = null; autoSpace = false
        ui.typed = ""
        ui.strip = shown.take(4)
        ui.stripBest = 0
    }

    fun replaceGlide(word: String) {
        val ic = currentInputConnection ?: return
        val gw = glideWord ?: return pick(word)
        if (before(gw.length) == gw) { ic.beginBatchEdit(); ic.deleteSurroundingText(gw.length, 0); ic.commitText(word, 1); ic.endBatchEdit() }
        glideWord = word
        ui.strip = listOf(word) + ui.strip.filter { it != word }
        ui.stripBest = 0
    }

    val isGlideStrip get() = glideWord != null

    fun moveCursor(steps: Int) {
        if (steps == 0 || internal) return
        val code = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(kotlin.math.abs(steps)) { arrow(code) }
    }

    /** Düzenleyici: ok tuşları (seçim modunda seçimi genişletir). */
    fun arrow(code: Int) {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        val meta = if (ui.selecting) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, meta))
    }

    /** Kelime kelime ilerle (Ctrl + ok). */
    fun arrowWord(forward: Boolean) {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        val code = if (forward) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        var meta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        if (ui.selecting) meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, meta))
    }

    fun menuAction(id: Int) { currentInputConnection?.performContextMenuAction(id); refresh() }

    fun calcEquals() {
        val ic = currentInputConnection ?: return
        val expr = Calc.trailingExpression(before(60))
        val v = Calc.eval(expr) ?: return
        ic.beginBatchEdit(); ic.deleteSurroundingText(expr.length, 0); ic.commitText(Calc.format(v), 1); ic.endBatchEdit()
        refresh()
    }

    fun commitText(t: String) {
        if (internal) { ui.buffer += t; afterInternal(); return }
        currentInputConnection?.commitText(t, 1)
        autoSpace = false; undo = null
        refresh()
    }

    fun emoji(e: String) {
        commitText(e)
        ui.recentEmoji = (listOf(e) + ui.recentEmoji).distinct().take(32)
        Prefs.putStrings(this, "emoji", ui.recentEmoji)
    }

    fun useTool(id: String) {
        ui.tools = (listOf(id) + ui.tools).distinct()
        Prefs.putStrings(this, "araclar", ui.tools)
    }

    private fun saveSettings(n: Settings) { ui.settings = n; Prefs.save(this, n) }
    fun chooseTheme(id: Int) = saveSettings(ui.settings.copy(theme = id))
    fun setBorders(on: Boolean) = saveSettings(ui.settings.copy(keyBorders = on))
    fun setOneHand(side: Int) = saveSettings(ui.settings.copy(oneHand = side))

    fun openSettings(photo: Boolean = false) {
        runCatching { startActivity(Intent(this, SettingsActivity::class.java).putExtra("foto", photo).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun switchKeyboard() {
        runCatching { getSystemService(InputMethodManager::class.java).showInputMethodPicker() }
    }

    // ——— pano ———

    private fun onClip() {
        val text = runCatching { getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() }.getOrNull()
        if (text.isNullOrBlank() || text.length > 5000) return
        ui.clips = (listOf(text) + ui.clips.filter { it != text }).take(20)
        ui.freshClip = text
        Prefs.putStrings(this, "pano", ui.clips)
    }

    fun removeClip(t: String) { ui.clips = ui.clips - t; Prefs.putStrings(this, "pano", ui.clips) }
    fun clearClips() { ui.clips = emptyList(); Prefs.putStrings(this, "pano", ui.clips) }

    // ——— çeviri ve yapay zekâ ———

    private var translateSeq = 0
    private fun afterInternal() {
        if (ui.panel != Panel.TRANSLATE) return
        val seq = ++translateSeq
        val text = ui.buffer
        android.os.Handler(mainLooper).postDelayed({
            if (seq != translateSeq) return@postDelayed
            Translator.translate(text, ui.from, ui.to, { ui.status = it }) { out -> if (seq == translateSeq && out != null) ui.translated = out }
        }, 450)
    }

    fun retranslate() = afterInternal()

    fun insertTranslation() {
        val t = ui.translated
        if (t.isBlank()) return
        currentInputConnection?.commitText(t, 1)
        ui.buffer = ""; ui.translated = ""
    }

    /** Alandaki tüm metni seçili dile çevirip yerine koyar. */
    fun translateField() {
        val text = fieldText()
        if (text.isBlank()) { ui.status = "Alanda çevrilecek metin yok."; return }
        Translator.translate(text, ui.from, ui.to, { ui.status = it }) { out -> if (out != null) replaceField(out) }
    }

    fun fieldText(): String {
        val ic = currentInputConnection ?: return ""
        val sel = ic.getSelectedText(0)
        if (!sel.isNullOrEmpty()) return sel.toString()
        return ic.getExtractedText(ExtractedTextRequest(), 0)?.text?.toString() ?: (before(2000) + (ic.getTextAfterCursor(2000, 0) ?: ""))
    }

    fun replaceField(text: String) {
        val ic = currentInputConnection ?: return
        val sel = ic.getSelectedText(0)
        ic.beginBatchEdit()
        if (sel.isNullOrEmpty()) {
            val len = ic.getExtractedText(ExtractedTextRequest(), 0)?.text?.length ?: (before(2000).length + (ic.getTextAfterCursor(2000, 0)?.length ?: 0))
            ic.setSelection(0, len)
        }
        ic.commitText(text, 1)
        ic.endBatchEdit()
        refresh()
    }

    /** Telefonda çalışan yazım araçları. */
    fun tidy(kind: String) {
        val text = fieldText()
        if (text.isBlank()) return
        val out = when (kind) {
            "upper" -> text.uppercase(Dict.tr)
            "lower" -> text.lowercase(Dict.tr)
            "title" -> text.split(" ").joinToString(" ") { w -> w.lowercase(Dict.tr).replaceFirstChar { it.titlecase(Dict.tr) } }
            else -> fixText(text)
        }
        replaceField(out)
    }

    /** Düzelt: Türkçe karakterleri ve yazım hatalarını düzeltir, boşlukları ve cümle başlarını toparlar. */
    private fun fixText(text: String): String {
        val fixed = Regex("\\p{L}+").replace(text) { m ->
            val w = m.value
            val c = Dict.correction(w) ?: return@replace w
            if (w.first().isUpperCase()) c.replaceFirstChar { it.titlecase(Dict.tr) } else c
        }
        var s = fixed.replace(Regex("[ \\t]+"), " ").replace(Regex(" ([.,!?;:])"), "$1").replace(Regex("([.,!?;:])(\\p{L})"), "$1 $2")
        s = Regex("(^|[.!?]\\s+)(\\p{Ll})").replace(s) { it.groupValues[1] + it.groupValues[2].uppercase(Dict.tr) }
        return s.trim()
    }

    private val ASSISTANTS = listOf("Gemini" to "com.google.android.apps.bard", "ChatGPT" to "com.openai.chatgpt", "Claude" to "com.anthropic.claude")
    fun assistants(): List<Pair<String, String>> = ASSISTANTS.filter { packageManager.getLaunchIntentForPackage(it.second) != null }

    fun askAssistant(pkg: String?) {
        val prompt = ui.buffer.ifBlank { "Bu metni daha akıcı hâle getir" }
        val field = fieldText()
        val text = if (field.isBlank()) prompt else "$prompt\n\n---\n$field"
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching {
            if (pkg != null) startActivity(send.setPackage(pkg))
            else startActivity(Intent.createChooser(send, "Asistana gönder").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        ui.buffer = ""
    }

    // ——— sesle yazma ———

    fun startVoice() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            startActivity(Intent(this, SettingsActivity::class.java).putExtra("mikrofon", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { ui.status = "Bu telefonda ses tanıma hizmeti yok."; return }
        ui.panel = Panel.VOICE; ui.voiceText = ""; listening = true
        listen()
    }

    private fun listen() {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onPartialResults(partialResults: Bundle?) {
                    partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { ui.voiceText = it }
                }
                override fun onResults(results: Bundle?) {
                    results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { t ->
                        val b = before(1)
                        val text = (if (b.isNotEmpty() && !b[0].isWhitespace()) " " else "") + t
                        currentInputConnection?.commitText(text, 1)
                    }
                    ui.voiceText = ""
                    if (listening) listen()
                }
                override fun onError(error: Int) {
                    if (listening && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) listen()
                    else { if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) ui.status = "Ses tanıma için internet gerekiyor."; stopVoice() }
                }
            })
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
        }
    }

    fun stopVoice() {
        listening = false
        runCatching { recognizer?.stopListening(); recognizer?.destroy() }
        recognizer = null
        if (ui.panel == Panel.VOICE) ui.panel = null
    }

    /** Kaydırarak yazma için harf → tuş merkezi. */
    @Volatile var centers: Map<Char, Offset> = emptyMap()
}
