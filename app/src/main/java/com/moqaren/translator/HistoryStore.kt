package com.moqaren.translator

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class HistoryStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("mutarjimi_history", Context.MODE_PRIVATE)

    fun load(): List<Pair<String, String>> {
        val raw = prefs.getString("items", "[]") ?: "[]"
        val arr = JSONArray(raw)
        val out = mutableListOf<Pair<String, String>>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(o.getString("in") to o.getString("out"))
        }
        return out
    }

    fun add(input: String, output: String) {
        val list = load().toMutableList()
        list.add(0, input to output)
        while (list.size > 50) list.removeAt(list.size - 1)
        val arr = JSONArray()
        list.forEach { (a, b) ->
            arr.put(JSONObject().put("in", a).put("out", b))
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }

    fun clear() = prefs.edit().remove("items").apply()
}
