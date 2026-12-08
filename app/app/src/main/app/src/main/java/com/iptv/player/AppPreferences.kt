package com.iptv.player
import android.content.Context
import androidx.core.content.edit

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("iptv_player_prefs", Context.MODE_PRIVATE)

    var savedM3uUrl: String
        get() = prefs.getString("m3u_url", "") ?: ""
        set(value) = prefs.edit { putString("m3u_url", value) }

    var denoiseEnabled: Boolean
        get() = prefs.getBoolean("denoise_enabled", false)
        set(value) = prefs.edit { putBoolean("denoise_enabled", value) }

    var denoiseStrength: Float
        get() = prefs.getFloat("denoise_strength", 0.15f)
        set(value) = prefs.edit { putFloat("denoise_strength", value) }
}
