package com.barslan.kulaklik
class Dene : android.app.Activity() {
    override fun onCreate(b: android.os.Bundle?) {
        super.onCreate(b); val l = android.widget.LinearLayout(this).apply { orientation = 1; setBackgroundColor(0xFF6A78AA.toInt()); setPadding(40, 160, 40, 0) }
        val e = getSharedPreferences("kulaklik_w", 0)
        fun ek(ad: String, w: Int, h: Int, s: Int = -1, ch: Boolean = false) {
            e.edit().clear().putString("name", ad).putBoolean("conn", true).putInt("l", if (s < 0) 85 else -1).putInt("r", if (s < 0) 100 else -1).putInt("c", if (s < 0) 28 else -1).putInt("s", s).putBoolean("chr", ch).commit()
            l.addView(android.widget.ImageView(this).apply { setImageBitmap(BatteryWidget.drawRings(this@Dene, w, h)) }, android.widget.LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = 30 })
        }
        ek("FreeBuds 5i", 150, 57); ek("Burak'ın AirPods Pro 2. Nesil", 150, 57, ch = true); ek("HUAWEI FreeBuds Pro 3 Ceramic White Special", 150, 57); ek("HUAWEI FreeBuds SE 3", 150, 57); ek("HUAWEI FreeBuds SE 3", 170, 75); ek("FreeBuds 5i", 138, 50); ek("Sony WH-1000XM5 Kablosuz Kulaklık", 150, 57, 64)
        setContentView(l)
    }
}
