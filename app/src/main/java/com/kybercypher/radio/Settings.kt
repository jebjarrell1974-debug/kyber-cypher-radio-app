package com.kybercypher.radio

import android.content.Context
import com.kybercypher.radio.audio.EqBands
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("radio", Context.MODE_PRIVATE)

    private val _gains = MutableStateFlow(readGains())
    val gains: StateFlow<List<Float>> = _gains

    private val _wifiOnly = MutableStateFlow(prefs.getBoolean("wifiOnly", false))
    val wifiOnly: StateFlow<Boolean> = _wifiOnly

    var look: Int
        get() = prefs.getInt("look", 0)
        set(value) = prefs.edit().putInt("look", value).apply()

    fun setGains(value: List<Float>) {
        _gains.value = value
        prefs.edit().putString("gains", value.joinToString(",")).apply()
    }

    fun setWifiOnly(value: Boolean) {
        _wifiOnly.value = value
        prefs.edit().putBoolean("wifiOnly", value).apply()
    }

    private fun readGains(): List<Float> {
        val saved = prefs.getString("gains", null)?.split(",")?.mapNotNull { it.toFloatOrNull() }
        return saved?.takeIf { it.size == EqBands.HZ.size } ?: EqBands.FLAT
    }
}
