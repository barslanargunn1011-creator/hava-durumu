package com.barslan.kulaklik

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** style: 0 kulak içi, 1 kulak üstü, 2 AirPods / Beats (sol-sağ pil BLE'den okunur), 3 Huawei FreeBuds (SPP ile) */
data class Saved(val address: String, val name: String, val style: Int, val enabled: Boolean = true)

object Store {
    private fun p(c: Context) = c.getSharedPreferences("kulaklik", Context.MODE_PRIVATE)

    fun all(c: Context): List<Saved> {
        val a = try { JSONArray(p(c).getString("devices", "[]")) } catch (_: Exception) { JSONArray() }
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Saved(o.getString("a"), o.optString("n"), o.optInt("s"), o.optBoolean("e", true))
        }
    }

    private fun write(c: Context, list: List<Saved>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("a", it.address).put("n", it.name).put("s", it.style).put("e", it.enabled)) }
        p(c).edit().putString("devices", a.toString()).apply()
    }

    fun get(c: Context, address: String) = all(c).firstOrNull { it.address == address }

    fun put(c: Context, s: Saved) {
        val l = all(c).toMutableList()
        val i = l.indexOfFirst { it.address == s.address }
        if (i >= 0) l[i] = s else l += s
        write(c, l)
    }

    fun remove(c: Context, address: String) = write(c, all(c).filterNot { it.address == address })

    fun showAll(c: Context) = p(c).getBoolean("all", false)
    fun setShowAll(c: Context, v: Boolean) = p(c).edit().putBoolean("all", v).apply()

    fun seconds(c: Context) = p(c).getInt("sec", 8)
    fun setSeconds(c: Context, v: Int) = p(c).edit().putInt("sec", v).apply()
}
