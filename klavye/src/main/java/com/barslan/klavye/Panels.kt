package com.barslan.klavye

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray

/** Emoji listesi: Unicode aralıklarından üretilir, telefonda çizilemeyenler atlanır. */
object Emojis {
    private fun r(a: Int, b: Int) = (a..b).map { String(Character.toChars(it)) }
    private fun s(vararg cps: Int) = cps.map { String(Character.toChars(it)) }
    private fun flag(code: String) = code.uppercase().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")

    val cats: List<Pair<String, List<String>>> by lazy {
        val p = Paint()
        fun ok(l: List<String>) = l.filter { p.hasGlyph(it) }
        listOf(
            "😀" to ok(r(0x1F600, 0x1F64F) + r(0x1F910, 0x1F92F) + r(0x1F970, 0x1F97A) + r(0x1F9D0, 0x1F9D2) + s(0x1F971, 0x1F972, 0x1FAE0, 0x1FAE1, 0x1FAE2, 0x1FAE3, 0x1FAE4, 0x1FAE5, 0x1F978)),
            "👋" to ok(r(0x1F44A, 0x1F450) + s(0x1F44B, 0x1F44C, 0x1F90C, 0x1F90F, 0x270C, 0x1F91E, 0x1F91F, 0x1F918, 0x1F919, 0x1F448, 0x1F449, 0x1F446, 0x1F447, 0x261D, 0x1F44D, 0x1F44E, 0x270A, 0x1F91B, 0x1F91C, 0x1F64C, 0x1F450, 0x1F932, 0x1F91D, 0x1F64F, 0x270D, 0x1F485, 0x1F933, 0x1F4AA) +
                r(0x1F466, 0x1F469) + r(0x1F474, 0x1F478) + r(0x1F481, 0x1F483) + s(0x1F9D1, 0x1F9D4, 0x1F9D5, 0x1F64B, 0x1F646, 0x1F645, 0x1F937, 0x1F926) + r(0x2764, 0x2764) + r(0x1F493, 0x1F49F) + s(0x1F9E1, 0x1F90D, 0x1F90E, 0x1F5A4, 0x1F48B, 0x1F48C)),
            "🐶" to ok(r(0x1F400, 0x1F43F) + r(0x1F980, 0x1F9AE) + r(0x1F331, 0x1F344) + s(0x1F490, 0x1F338, 0x1F33A, 0x1F33B, 0x2600, 0x26C5, 0x2601, 0x1F327, 0x26C8, 0x2744, 0x1F308, 0x1F525, 0x1F4A7, 0x1F30A, 0x1F319, 0x2B50, 0x1F31F)),
            "🍔" to ok(r(0x1F345, 0x1F37F) + r(0x1F950, 0x1F96F) + r(0x1F9C0, 0x1F9CB) + s(0x2615)),
            "⚽" to ok(s(0x26BD, 0x1F3C0, 0x1F3C8, 0x26BE, 0x1F94E, 0x1F3BE, 0x1F3D0, 0x1F3C9, 0x1F94F, 0x1F3B1, 0x1F3D3, 0x1F3F8, 0x1F3D2, 0x1F3CF, 0x1F945, 0x26F3, 0x1F3A3, 0x1F94A, 0x1F94B, 0x1F3BF, 0x1F3C2, 0x1F3CB, 0x1F6B4, 0x1F3C6, 0x1F947, 0x1F948, 0x1F949, 0x1F3C5, 0x1F3AE, 0x1F3B2, 0x1F3AF, 0x1F3B3, 0x1F3A4, 0x1F3A7, 0x1F3B8, 0x1F3B9, 0x1F941, 0x1F3BA, 0x1F3BB, 0x1F3AC, 0x1F3A8, 0x1F9E9) + r(0x1F380, 0x1F393)),
            "🚗" to ok(r(0x1F680, 0x1F6C5) + r(0x1F3E0, 0x1F3F0) + s(0x2708, 0x26F5, 0x1F6F3, 0x26FD, 0x1F6A8, 0x1F5FA, 0x1F5FB, 0x1F5FC, 0x1F5FD, 0x1F30D, 0x1F30E, 0x1F30F, 0x1F3D6, 0x1F3D4, 0x1F3D5)),
            "💡" to ok(r(0x1F4A1, 0x1F4FF) + r(0x1F507, 0x1F53D) + s(0x231A, 0x23F0, 0x23F1, 0x23F2, 0x231B, 0x260E, 0x2702, 0x270F, 0x2712, 0x1F5D1, 0x1F511, 0x1F512, 0x1F513)),
            "❤" to ok(s(0x2705, 0x274C, 0x274E, 0x2714, 0x2716, 0x2795, 0x2796, 0x2797, 0x27B0, 0x27BF, 0x2753, 0x2754, 0x2755, 0x2757, 0x203C, 0x2049, 0x1F4AF, 0x1F51D, 0x1F195, 0x1F197, 0x1F192, 0x1F193, 0x1F199, 0x1F6AB, 0x26D4, 0x2622, 0x2623, 0x267B, 0x269C, 0x1F531, 0x2B55, 0x1F534, 0x1F7E0, 0x1F7E1, 0x1F7E2, 0x1F535, 0x1F7E3, 0x26AB, 0x26AA, 0x1F7E4, 0x1F536, 0x1F537, 0x1F538, 0x1F539, 0x1F53A, 0x1F53B, 0x1F4A0, 0x1F518, 0x262E, 0x262F, 0x2648, 0x2649, 0x264A, 0x264B, 0x264C, 0x264D, 0x264E, 0x264F, 0x2650, 0x2651, 0x2652, 0x2653, 0x1F4F4, 0x1F4F3)),
            "🏳" to ok(listOf("TR", "AZ", "CY", "DE", "GB", "US", "FR", "IT", "ES", "NL", "BE", "AT", "CH", "SE", "NO", "DK", "FI", "PL", "GR", "RU", "UA", "GE", "IR", "IQ", "SY", "SA", "AE", "QA", "EG", "JP", "CN", "KR", "IN", "PK", "BR", "AR", "CA", "AU", "MX", "PT", "IE", "BA", "AL", "XK", "MK", "BG", "RO", "RS", "HR", "KZ", "UZ", "TM", "KG", "PS", "LY", "MA", "TN", "DZ").map { flag(it) } + s(0x1F3C1, 0x1F6A9, 0x1F3F4, 0x1F3F3))
        )
    }

    private fun prefs(c: Context) = c.getSharedPreferences("klavye", Context.MODE_PRIVATE)
    fun recent(c: Context): List<String> = runCatching { JSONArray(prefs(c).getString("recentEmoji", "[]")).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList())
    fun use(c: Context, e: String) { prefs(c).edit().putString("recentEmoji", JSONArray((listOf(e) + recent(c).filter { it != e }).take(32)).toString()).apply() }
}

private fun pill(color: Int, r: Float) = GradientDrawable().apply { setColor(color); cornerRadius = r }

/** Emoji paneli: üstte ızgara, altta kategori ve ABC / sil. */
@SuppressLint("ViewConstructor")
class EmojiPanel(c: Context, private val col: Colors, height: Int, onEmoji: (String) -> Unit, onAbc: () -> Unit, onDel: () -> Unit) : LinearLayout(c) {
    private val dp = resources.displayMetrics.density
    private var current: List<String> = emptyList()
    private val grid = GridView(c)
    private val adapter = object : BaseAdapter() {
        override fun getCount() = current.size
        override fun getItem(p: Int) = current[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, v: View?, parent: ViewGroup?): View {
            val t = (v as? TextView) ?: TextView(context).apply {
                gravity = Gravity.CENTER; textSize = 26f; layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (46 * dp).toInt())
            }
            t.text = current[p]; return t
        }
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(col.bg)
        grid.numColumns = GridView.AUTO_FIT; grid.columnWidth = (44 * dp).toInt(); grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.adapter = adapter; grid.isVerticalScrollBarEnabled = false; grid.selector = pill(0x00000000, 0f)
        grid.setOnItemClickListener { _, _, pos, _ -> val e = current[pos]; Emojis.use(c, e); onEmoji(e) }
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, height - (48 * dp).toInt()))

        val bar = LinearLayout(c).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding((4 * dp).toInt(), 0, (4 * dp).toInt(), 0) }
        bar.addView(button("ABC", onAbc), LayoutParams((56 * dp).toInt(), (38 * dp).toInt()))
        val scroll = HorizontalScrollView(c).apply { isHorizontalScrollBarEnabled = false }
        val cats = LinearLayout(c).apply { orientation = HORIZONTAL }
        val tabs = ArrayList<TextView>()
        val all = listOf("🕘" to Emojis.recent(c)) + Emojis.cats
        all.forEachIndexed { i, (icon, list) ->
            val t = TextView(c).apply {
                text = icon; textSize = 19f; gravity = Gravity.CENTER
                setOnClickListener { show(list); tabs.forEachIndexed { j, x -> x.background = if (j == i) pill(col.func, 18 * dp) else null } }
            }
            tabs.add(t); cats.addView(t, LayoutParams((42 * dp).toInt(), (36 * dp).toInt()))
        }
        scroll.addView(cats)
        bar.addView(scroll, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(button("⌫", onDel), LayoutParams((56 * dp).toInt(), (38 * dp).toInt()))
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, (48 * dp).toInt()))
        val start = if (Emojis.recent(c).isNotEmpty()) 0 else 1
        show(all[start].second); tabs[start].background = pill(col.func, 18 * dp)
    }

    private fun show(l: List<String>) { current = l; adapter.notifyDataSetChanged(); grid.setSelection(0) }

    private fun button(t: String, on: () -> Unit) = TextView(context).apply {
        text = t; gravity = Gravity.CENTER; textSize = 15f; setTextColor(col.text); typeface = Typeface.DEFAULT_BOLD
        background = pill(col.func, 19 * dp); setOnClickListener { on() }
    }
}

/** Pano geçmişi paneli */
@SuppressLint("ViewConstructor")
class ClipPanel(c: Context, col: Colors, height: Int, items: List<String>, pinned: Set<String>,
                onPick: (String) -> Unit, onPin: (String) -> Unit, onDelete: (String) -> Unit, onClear: () -> Unit, onAbc: () -> Unit) : LinearLayout(c) {
    init {
        val dp = resources.displayMetrics.density
        orientation = VERTICAL; setBackgroundColor(col.bg)
        val top = LinearLayout(c).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding((12 * dp).toInt(), 0, (8 * dp).toInt(), 0) }
        top.addView(TextView(c).apply { text = "Pano"; textSize = 17f; setTextColor(col.text); typeface = Typeface.DEFAULT_BOLD }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        if (items.isNotEmpty()) top.addView(TextView(c).apply { text = "Temizle"; textSize = 14f; setTextColor(col.accent); setPadding((10 * dp).toInt(), (8 * dp).toInt(), (10 * dp).toInt(), (8 * dp).toInt()); setOnClickListener { onClear() } })
        top.addView(TextView(c).apply { text = "ABC"; textSize = 14f; gravity = Gravity.CENTER; setTextColor(col.text); typeface = Typeface.DEFAULT_BOLD
            background = pill(col.func, 18 * dp); setOnClickListener { onAbc() } }, LayoutParams((60 * dp).toInt(), (36 * dp).toInt()))
        addView(top, LayoutParams(LayoutParams.MATCH_PARENT, (48 * dp).toInt()))
        val scroll = ScrollView(c)
        val list = LinearLayout(c).apply { orientation = VERTICAL; setPadding((8 * dp).toInt(), 0, (8 * dp).toInt(), (8 * dp).toInt()) }
        if (items.isEmpty()) list.addView(TextView(c).apply {
            text = "Kopyaladığın metinler burada görünür. Uzun basınca sabitleyebilir ya da silebilirsin."; setTextColor(col.sub); textSize = 14f
            setPadding((12 * dp).toInt(), (16 * dp).toInt(), (12 * dp).toInt(), 0) })
        items.forEach { s ->
            val row = FrameLayout(c).apply { background = pill(col.key, 12 * dp) }
            row.addView(TextView(c).apply {
                text = (if (s in pinned) "📌 " else "") + s; textSize = 15f; setTextColor(col.text); maxLines = 3; ellipsize = TextUtils.TruncateAt.END
                setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt())
            })
            row.setOnClickListener { onPick(s) }
            row.setOnLongClickListener { v ->
                val pm = android.widget.PopupMenu(c, v)
                pm.menu.add(if (s in pinned) "Sabitlemeyi kaldır" else "Sabitle"); pm.menu.add("Sil")
                pm.setOnMenuItemClickListener { mi -> if (mi.title == "Sil") onDelete(s) else onPin(s); true }
                pm.show(); true
            }
            list.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = (6 * dp).toInt() })
        }
        scroll.addView(list)
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, height - (48 * dp).toInt()))
    }
}
