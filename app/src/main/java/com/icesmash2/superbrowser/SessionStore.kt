package com.icesmash2.superbrowser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Saves the open tiles' addresses so a session can be reopened after the app is closed. */
class SessionStore(context: Context) {

    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)

    var generation: Int
        get() = prefs.getInt("generation", 0)
        set(value) = prefs.edit().putInt("generation", value).apply()

    var lastUrl: String
        get() = prefs.getString("last_url", "") ?: ""
        set(value) = prefs.edit().putString("last_url", value).apply()

    var lastCount: Int
        get() = prefs.getInt("last_count", 4)
        set(value) = prefs.edit().putInt("last_count", value).apply()

    var chromeIdentity: Boolean
        get() = prefs.getBoolean("chrome_identity", true)
        set(value) = prefs.edit().putBoolean("chrome_identity", value).apply()

    /** Saves each open tile's number and current address. */
    fun saveTiles(tiles: List<Pair<Int, String?>>) {
        val arr = JSONArray()
        tiles.forEach { (index, url) ->
            arr.put(JSONObject().put("i", index).put("url", url ?: ""))
        }
        prefs.edit().putString("tiles", arr.toString()).apply()
    }

    /** Saved tiles as (tile number, address) pairs. */
    fun savedTiles(): List<Pair<Int, String>> {
        val raw = prefs.getString("tiles", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.optJSONObject(i)
                if (obj != null) obj.optInt("i", i) to obj.optString("url", "")
                else i to arr.optString(i, "")
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun clearTiles() {
        prefs.edit().remove("tiles").apply()
    }

    companion object {
        fun profileName(generation: Int, index: Int) = "g${generation}_t${index + 1}"
        fun profilePrefix(generation: Int) = "g${generation}_"
    }
}
