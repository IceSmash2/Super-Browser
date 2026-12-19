package com.icesmash2.superbrowser

import android.content.Context
import org.json.JSONArray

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

    fun saveTiles(urls: List<String?>) {
        val arr = JSONArray()
        urls.forEach { arr.put(it ?: "") }
        prefs.edit().putString("tiles", arr.toString()).apply()
    }

    fun savedTiles(): List<String> {
        val raw = prefs.getString("tiles", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it, "") }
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
