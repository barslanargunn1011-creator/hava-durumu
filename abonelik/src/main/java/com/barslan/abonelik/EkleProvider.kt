package com.barslan.abonelik

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/** Araç Takip'in MTV'yi buraya eklemesi için. İzin yalnızca aynı imzalı uygulamalarda olur. */
class EkleProvider : ContentProvider() {
    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val c = context ?: return null
        // call() manifestteki izne bakmaz, burada denetlenir
        c.enforceCallingPermission("com.barslan.YEDEK", null)
        // Ev Masrafları: ödendi işaretli faturalar (TL karşılığıyla)
        if (method == "odenen") {
            val st = Store.settings(c)
            val a = org.json.JSONArray(); Store.subs(c).filter { it.bill }.forEach { s -> s.paid.forEach { (gun, t) -> a.put(org.json.JSONObject().put("id", s.id).put("ad", s.name).put("gun", gun).put("tutar", st.toTry(if (t > 0) t else s.amount, s.currency))) } }
            return Bundle().apply { putString("liste", a.toString()) }
        }
        val name = extras?.getString("name")?.trim().orEmpty()
        if (method != "fatura" || name.isEmpty()) return null
        val amount = extras!!.getDouble("amount", 0.0); val list = Store.subs(c); val old = list.firstOrNull { it.name == name }
        if (old != null) Store.saveSubs(c, list.map { if (it.id == old.id && amount > 0) it.copy(amount = amount) else it })
        else Store.saveSubs(c, list + Sub(System.currentTimeMillis(), name, amount, every = extras.getInt("months", 6).coerceAtLeast(1), start = extras.getLong("start"), category = "Fatura", bill = true, remindDays = 7))
        return Bundle().apply { putString("sonuc", if (old != null) "guncellendi" else "eklendi") }
    }
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
