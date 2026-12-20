package com.barslan.klavye

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import org.json.JSONArray

class KeyboardService : InputMethodService(), BoardListener {
    private lateinit var prefs: Prefs
    private lateinit var dict: Dict
    private var board: BoardView? = null
    private var root: FrameLayout? = null
    private val main = Handler(Looper.getMainLooper())

    // Yazım durumu
    private val word = StringBuilder()          // oluşturulan (altı çizili) kelime
    private var mode = 0                        // 0 harf, 1 sembol, 2 sembol2, 3 sayı
    private var lastSpaceAt = 0L
    private var autoSpace = false               // kaydırma sonrası otomatik boşluk bekliyor
    private var lastShiftTap = 0L
    private var undo: Pair<String, String>? = null   // (düzeltilen, yazılan) — hemen silince geri al
    private var gestureAlts: List<String> = emptyList()
    private var gestureWord: String? = null
    private var near: Map<Char, Set<Char>> = emptyMap()
    private var clipListener: ClipboardManager.OnPrimaryClipChangedListener? = null
    private var lastClipAt = 0L

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        dict = Dict(this)
        Thread { dict.load() }.start()
        val cm = getSystemService(ClipboardManager::class.java)
        clipListener = ClipboardManager.OnPrimaryClipChangedListener {
            val t = runCatching { cm?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() }.getOrNull()
            if (!t.isNullOrBlank() && prefs.clipboard) { Clip.add(this, t); lastClipAt = SystemClock.uptimeMillis() }
        }
        cm?.addPrimaryClipChangedListener(clipListener)
    }

    override fun onDestroy() {
        getSystemService(ClipboardManager::class.java)?.removePrimaryClipChangedListener(clipListener)
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        val f = FrameLayout(this)
        val b = BoardView(this, prefs, this)
        board = b; root = f
        f.addView(b)
        return f
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        word.setLength(0); autoSpace = false; undo = null; gestureAlts = emptyList(); gestureWord = null
        val cls = info.inputType and InputType.TYPE_MASK_CLASS
        mode = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME) 3 else 0
        showBoard()
        updateShift()
        val recentClip = Clip.items(this).firstOrNull()
        board?.clipChip = if (recentClip != null && SystemClock.uptimeMillis() - lastClipAt < 90_000 && lastClipAt > 0) recentClip else null
        refreshSuggestions()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        word.setLength(0)
    }

    private fun enterInfo(): Pair<String, String> {
        val ei = currentInputEditorInfo ?: return "↵" to "enter"
        if (ei.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return "↵" to "enter"
        if (ei.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0) return "↵" to "enter"
        return when (ei.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEARCH -> "Ara" to "search"
            EditorInfo.IME_ACTION_SEND -> "Gönder" to "send"
            EditorInfo.IME_ACTION_GO -> "Git" to "go"
            EditorInfo.IME_ACTION_NEXT -> "İleri" to "next"
            EditorInfo.IME_ACTION_DONE -> "Bitti" to "done"
            else -> "↵" to "enter"
        }
    }

    private fun showBoard() {
        val r = root ?: return
        val b = board ?: return
        if (b.parent == null) { r.removeAllViews(); r.addView(b) }
        val (label, icon) = enterInfo()
        b.enterIcon = icon
        val cls = (currentInputEditorInfo?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
        val rows = when (mode) {
            1 -> Layouts.symbols(label); 2 -> Layouts.symbols2(label)
            3 -> Layouts.numpad(cls == InputType.TYPE_CLASS_PHONE, label)
            else -> Layouts.letters(prefs.numberRow, label)
        }
        b.reload(rows, mode == 0)
        if (mode == 0) near = b.neighbors()
        b.post { if (mode == 0) near = b.neighbors() }
    }

    // ---------- Geri bildirim ----------

    override fun feedback(kind: Int) {
        if (prefs.vibrate) {
            val v = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java)?.defaultVibrator else getSystemService(Vibrator::class.java)
            runCatching { v?.vibrate(VibrationEffect.createOneShot(prefs.vibMs.toLong().coerceAtLeast(1), if (kind == 4) 120 else 70)) }
        }
        if (prefs.sound) {
            val am = getSystemService(AudioManager::class.java)
            am?.playSoundEffect(when (kind) { 1 -> AudioManager.FX_KEYPRESS_DELETE; 2 -> AudioManager.FX_KEYPRESS_SPACEBAR; 3 -> AudioManager.FX_KEYPRESS_RETURN; else -> AudioManager.FX_KEYPRESS_STANDARD }, 0.5f)
        }
    }

    // ---------- Büyük harf ----------

    private fun updateShift() {
        val b = board ?: return
        if (b.shift == 2) return
        val ei = currentInputEditorInfo
        val cap = prefs.autocap && mode == 0 && ei != null && ei.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
            word.isEmpty() && (currentInputConnection?.getCursorCapsMode(ei.inputType) ?: 0) != 0
        val v = ei?.inputType?.let { it and InputType.TYPE_MASK_VARIATION } ?: 0
        val noCap = v == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS || v == InputType.TYPE_TEXT_VARIATION_URI || v == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            v == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS || v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        val want = if (cap && !noCap) 1 else 0
        if (b.shift != want) { b.shift = want; b.invalidate() }
    }

    private fun suggestAllowed(): Boolean {
        val ei = currentInputEditorInfo ?: return false
        if (!prefs.suggestions || mode != 0) return false
        if (ei.inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        val v = ei.inputType and InputType.TYPE_MASK_VARIATION
        if (v == InputType.TYPE_TEXT_VARIATION_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD) return false
        if (v == InputType.TYPE_TEXT_VARIATION_URI || v == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS || v == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS) return false
        return true
    }

    private fun autoCorrectAllowed(): Boolean {
        val ei = currentInputEditorInfo ?: return false
        return prefs.autocorrect && suggestAllowed() && ei.inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS == 0
    }

    // ---------- Öneriler ----------

    private var current: List<Dict.Sug> = emptyList()

    private fun refreshSuggestions() {
        val b = board ?: return
        if (gestureWord != null && word.isEmpty()) {
            b.suggestions = gestureAlts; b.boldIndex = 0; b.invalidate(); return
        }
        if (!suggestAllowed() || word.isEmpty() || !dict.ready) {
            current = emptyList(); b.suggestions = emptyList(); b.invalidate(); return
        }
        val typed = word.toString()
        current = dict.suggest(typed.lowercase(TR), near, 4)
        val list = ArrayList<String>()
        val best = current.firstOrNull()
        val willCorrect = autoCorrectAllowed() && best != null && best.correction && !dict.contains(typed) && typed.length > 1
        if (willCorrect) {
            list.add(matchCase(best!!.word, typed))
            list.add("\"$typed\"")
            current.drop(1).firstOrNull()?.let { list.add(matchCase(it.word, typed)) }
        } else {
            val others = current.filter { it.word != typed.lowercase(TR) }.map { matchCase(it.word, typed) }
            list.add(typed)
            others.take(2).forEach { list.add(it) }
            // ortada en iyi tamamlama dursun
            if (list.size >= 2 && !dict.contains(typed)) { val t = list[0]; list[0] = list[1]; list[1] = t }
        }
        b.suggestions = list; b.boldIndex = if (willCorrect) 0 else -1
        b.invalidate()
    }

    private fun matchCase(w: String, typed: String): String = when {
        typed.length > 1 && typed == typed.uppercase(TR) && typed != typed.lowercase(TR) -> w.uppercase(TR)
        typed.isNotEmpty() && typed[0].isUpperCase() -> w.replaceFirstChar { it.titlecase(TR) }
        else -> w
    }

    /** Boşluk/noktalamada: otomatik düzeltilecekse düzeltilmiş kelime */
    private fun corrected(): String {
        val typed = word.toString()
        if (!autoCorrectAllowed() || typed.length < 2 || dict.contains(typed)) return typed
        val best = current.firstOrNull() ?: return typed
        return if (best.correction) matchCase(best.word, typed) else typed
    }

    private fun commitWord(correct: Boolean): String {
        val ic = currentInputConnection ?: return ""
        if (word.isEmpty()) return ""
        val typed = word.toString()
        val out = if (correct) corrected() else typed
        ic.commitText(out, 1)
        undo = if (out != typed) out to typed else null
        if (prefs.learn && suggestAllowed()) dict.learn(typed)
        word.setLength(0)
        return out
    }

    // ---------- Tuşlar ----------

    override fun onKey(k: Key) {
        val ic = currentInputConnection ?: return
        val b = board ?: return
        when (k.type) {
            K.SHIFT -> {
                val now = SystemClock.uptimeMillis()
                b.shift = when { now - lastShiftTap < 350 -> 2; b.shift > 0 -> 0; else -> 1 }
                lastShiftTap = now; b.invalidate()
            }
            K.DEL -> {
                gestureWord = null; gestureAlts = emptyList()
                val u = undo
                when {
                    word.isNotEmpty() -> { word.setLength(word.length - 1); ic.setComposingText(word, 1); if (word.isEmpty()) ic.commitText("", 1) }
                    u != null && lastCommittedIs(u.first + " ") -> {
                        ic.deleteSurroundingText(u.first.length + 1, 0); ic.commitText(u.second, 1); undo = null
                    }
                    else -> {
                        val sel = ic.getSelectedText(0)
                        if (!sel.isNullOrEmpty()) ic.commitText("", 1)
                        else { ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL)); ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL)) }
                    }
                }
                autoSpace = false
                updateShift(); refreshSuggestions()
            }
            K.SPACE -> {
                val now = SystemClock.uptimeMillis()
                gestureWord = null; gestureAlts = emptyList()
                if (word.isNotEmpty()) { commitWord(true); ic.commitText(" ", 1) }
                else if (prefs.doubleSpace && mode == 0 && now - lastSpaceAt < 450 && lastCommittedIs(" ") && endsWithLetter(2)) {
                    ic.deleteSurroundingText(1, 0); ic.commitText(". ", 1); lastSpaceAt = 0; updateShift(); refreshSuggestions(); return
                } else ic.commitText(" ", 1)
                lastSpaceAt = now; autoSpace = false
                if (mode != 0 && mode != 3) { mode = 0; showBoard() }
                updateShift(); refreshSuggestions()
            }
            K.ENTER -> {
                gestureWord = null; gestureAlts = emptyList()
                if (word.isNotEmpty()) commitWord(false)
                val ei = currentInputEditorInfo
                val action = ei?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
                val multi = (ei?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0
                val noAction = (ei?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
                if (!multi && !noAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) ic.performEditorAction(action)
                else { ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)); ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)) }
                autoSpace = false; updateShift(); refreshSuggestions()
            }
            K.SYM -> { mode = 1; showBoard() }
            K.SYM2 -> { mode = 2; showBoard() }
            K.ABC -> { mode = 0; showBoard(); updateShift() }
            K.EMOJI -> showEmoji()
            K.NUM -> { mode = 3; showBoard() }
            K.CHAR -> typeChar(k.out)
        }
    }

    private fun lastCommittedIs(s: String): Boolean = currentInputConnection?.getTextBeforeCursor(s.length, 0)?.toString() == s
    private fun endsWithLetter(n: Int): Boolean {
        val t = currentInputConnection?.getTextBeforeCursor(n, 0)?.toString() ?: return false
        return t.length == n && (t[0].isLetterOrDigit() || t[0] in "\"')")
    }

    private fun typeChar(raw: String) {
        val ic = currentInputConnection ?: return
        val b = board ?: return
        val s = if (mode == 0 && b.shift > 0 && raw.length == 1 && raw[0].isLetter()) raw.uppercase(TR) else raw
        val isLetter = s.length == 1 && (s[0].isLetter() || s[0] == '\'' && word.isNotEmpty())
        gestureAlts = emptyList()
        if (isLetter && suggestAllowed()) {
            if (gestureWord != null || autoSpace) { if (autoSpace && !lastCommittedIs(" ")) ic.commitText(" ", 1); autoSpace = false; gestureWord = null }
            word.append(s)
            ic.setComposingText(word, 1)
        } else {
            val punct = s.length == 1 && s[0] in ".,!?;:"
            gestureWord = null
            if (word.isNotEmpty()) commitWord(punct && s[0] in ".,!?")
            // "kelime ." → "kelime. "
            if (punct && (autoSpace || lastSpaceAt > 0 && SystemClock.uptimeMillis() - lastSpaceAt < 5000) && lastCommittedIs(" ") && endsWithLetter(2)) {
                ic.deleteSurroundingText(1, 0); ic.commitText("$s ", 1)
            } else ic.commitText(s, 1)
            autoSpace = false; lastSpaceAt = 0
            if (mode == 1 && s == "'" ) { mode = 0; showBoard() }
        }
        if (b.shift == 1) { b.shift = 0; b.invalidate() }
        if (!isLetter) updateShift()
        refreshSuggestions()
    }

    override fun onText(s: String) {
        val ic = currentInputConnection ?: return
        if (s.length == 1) { typeChar(s); return }
        if (word.isNotEmpty()) commitWord(false)
        ic.commitText(s, 1)
        board?.clipChip = null
        updateShift(); refreshSuggestions()
    }

    override fun onDeleteWords(n: Int) {
        val ic = currentInputConnection ?: return
        if (word.isNotEmpty()) { word.setLength(0); ic.setComposingText("", 1); ic.commitText("", 1) }
        repeat(n) {
            val before = ic.getTextBeforeCursor(64, 0)?.toString() ?: return@repeat
            var i = before.length
            while (i > 0 && before[i - 1].isWhitespace()) i--
            while (i > 0 && !before[i - 1].isWhitespace()) i--
            val del = before.length - i
            if (del > 0) ic.deleteSurroundingText(del, 0)
        }
        undo = null; updateShift(); refreshSuggestions()
    }

    override fun onCursor(dx: Int) {
        val ic = currentInputConnection ?: return
        if (word.isNotEmpty()) { ic.finishComposingText(); word.setLength(0) }
        val code = if (dx > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(kotlin.math.abs(dx)) { ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code)) }
        refreshSuggestions()
    }

    override fun onGestureStart() {
        if (word.isNotEmpty()) { commitWord(true); autoSpace = true }
    }

    override fun onGesture(path: List<Pair<Float, Float>>) {
        val b = board ?: return
        val shift = b.shift
        Thread {
            val res = dict.gesture(path, { x, y -> b.charAt(x, y) }, { b.centerOf(it) }, b.keyWidth)
            main.post {
                val ic = currentInputConnection ?: return@post
                if (res.isEmpty()) return@post
                val needSpace = autoSpace || (ic.getTextBeforeCursor(1, 0)?.let { it.isNotEmpty() && !it[0].isWhitespace() && it[0] !in "([{\"'" } ?: false)
                val w0 = when (shift) { 2 -> res[0].uppercase(TR); 1 -> res[0].replaceFirstChar { it.titlecase(TR) }; else -> res[0] }
                ic.commitText((if (needSpace) " " else "") + w0, 1)
                gestureWord = w0
                gestureAlts = listOf(w0) + res.drop(1).take(2).map { if (shift > 0) it.replaceFirstChar { c -> c.titlecase(TR) } else it }
                autoSpace = true
                if (b.shift == 1) b.shift = 0
                if (prefs.learn) dict.learn(res[0])
                b.suggestions = gestureAlts; b.boldIndex = 0
                b.invalidate()
            }
        }.start()
    }

    override fun onSuggestion(i: Int) {
        val ic = currentInputConnection ?: return
        val b = board ?: return
        val s = b.suggestions.getOrNull(i)?.takeIf { it.isNotEmpty() } ?: return
        if (gestureWord != null && word.isEmpty()) {
            val g = gestureWord!!
            if (lastCommittedIs(g)) { ic.deleteSurroundingText(g.length, 0); ic.commitText(s, 1); gestureWord = s }
            b.invalidate(); return
        }
        val pick = s.removeSurrounding("\"")
        word.setLength(0)
        ic.commitText("$pick ", 1)
        if (prefs.learn) dict.learn(pick)
        undo = null; autoSpace = false
        updateShift(); refreshSuggestions()
    }

    override fun onSuggestionLong(i: Int) {
        val s = board?.suggestions?.getOrNull(i)?.removeSurrounding("\"") ?: return
        dict.forget(s)
        android.widget.Toast.makeText(this, "\"$s\" önerilerden kaldırıldı", android.widget.Toast.LENGTH_SHORT).show()
    }

    override fun onToolbar(id: String) {
        when (id) {
            "emoji" -> showEmoji()
            "clip" -> showClip()
            "theme" -> { prefs.theme = if (prefs.dark()) 1 else 2; showBoard() }
            "settings" -> startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "hide" -> requestHideSelf(0)
        }
    }

    override fun onSpaceLong() {
        getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
    }

    // ---------- Paneller ----------

    private fun showEmoji() {
        val r = root ?: return; val b = board ?: return
        if (word.isNotEmpty()) commitWord(false)
        val h = b.height.coerceAtLeast((260 * resources.displayMetrics.density).toInt())
        r.removeAllViews()
        r.addView(EmojiPanel(this, prefs.colors(), h, onEmoji = { e -> currentInputConnection?.commitText(e, 1) },
            onAbc = { mode = 0; showBoard(); updateShift() },
            onDel = { currentInputConnection?.let { ic -> ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL)); ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL)) } }),
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, h))
    }

    private fun showClip() {
        val r = root ?: return; val b = board ?: return
        val h = b.height.coerceAtLeast((260 * resources.displayMetrics.density).toInt())
        r.removeAllViews()
        r.addView(ClipPanel(this, prefs.colors(), h, Clip.items(this), Clip.pinned(this),
            onPick = { s -> onText(s); mode = 0; showBoard() },
            onPin = { s -> Clip.togglePin(this, s); showClip() },
            onDelete = { s -> Clip.remove(this, s); showClip() },
            onClear = { Clip.clear(this); showClip() },
            onAbc = { mode = 0; showBoard(); updateShift() }),
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, h))
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candStart: Int, candEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candStart, candEnd)
        // İmleç kelimenin dışına taşındıysa oluşturmayı bitir
        if (word.isNotEmpty() && (candStart == -1 || newSelStart != candEnd || newSelEnd != candEnd)) {
            currentInputConnection?.finishComposingText(); word.setLength(0); refreshSuggestions()
        }
        if (word.isEmpty()) main.post { updateShift() }
    }

    override fun onEvaluateFullscreenMode() = false
}

/** Pano geçmişi (en fazla 25, sabitlenenler kalır) */
object Clip {
    private fun p(c: Context) = c.getSharedPreferences("klavye", Context.MODE_PRIVATE)
    private fun read(c: Context, k: String) = runCatching { JSONArray(p(c).getString(k, "[]")).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList())
    private fun write(c: Context, k: String, l: List<String>) = p(c).edit().putString(k, JSONArray(l).toString()).apply()
    fun items(c: Context) = read(c, "clips")
    fun pinned(c: Context) = read(c, "pins").toSet()
    fun add(c: Context, s: String) {
        val pins = pinned(c)
        val l = (listOf(s.take(2000)) + items(c).filter { it != s })
        write(c, "clips", l.filterIndexed { i, x -> i < 25 || x in pins })
    }
    fun remove(c: Context, s: String) { write(c, "clips", items(c) - s); write(c, "pins", (pinned(c) - s).toList()) }
    fun togglePin(c: Context, s: String) { val p = pinned(c); write(c, "pins", (if (s in p) p - s else p + s).toList()) }
    fun clear(c: Context) { val p = pinned(c); write(c, "clips", items(c).filter { it in p }) }
}
