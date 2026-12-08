package com.lingti.smsforward

import android.content.Context
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("forward", Context.MODE_PRIVATE)

    var webhook: String
        get() = sp.getString("webhook", "") ?: ""
        set(v) = sp.edit().putString("webhook", v.trim()).apply()

    var secret: String
        get() = sp.getString("secret", "") ?: ""
        set(v) = sp.edit().putString("secret", v.trim()).apply()

    var deviceName: String
        get() = sp.getString("device", null) ?: "${Build.MANUFACTURER} ${Build.MODEL}"
        set(v) = sp.edit().putString("device", v.trim()).apply()

    var enabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    fun simNumber(slot: Int): String = sp.getString("sim_number_$slot", "") ?: ""
    fun setSimNumber(slot: Int, v: String) = sp.edit().putString("sim_number_$slot", v.trim()).apply()

    fun log(line: String) {
        synchronized(LOCK) {
            val arr = JSONArray(sp.getString("log", "[]"))
            arr.put(JSONObject().put("t", System.currentTimeMillis()).put("m", line))
            val trimmed = JSONArray()
            for (i in maxOf(0, arr.length() - MAX_LOG) until arr.length()) trimmed.put(arr.get(i))
            sp.edit().putString("log", trimmed.toString()).apply()
        }
    }

    fun logs(): List<Pair<Long, String>> {
        val arr = JSONArray(sp.getString("log", "[]"))
        return (arr.length() - 1 downTo 0).map {
            val o = arr.getJSONObject(it)
            o.getLong("t") to o.getString("m")
        }
    }

    companion object {
        private const val MAX_LOG = 100
        private val LOCK = Any()
    }
}
