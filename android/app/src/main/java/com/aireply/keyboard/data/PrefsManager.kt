package com.aireply.keyboard.data

import android.content.Context
import android.content.SharedPreferences

class PrefsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("ai_reply_prefs", Context.MODE_PRIVATE)

    var backendUrl: String
        get() = prefs.getString("backend_url", "http://10.0.2.2:8000") ?: "http://10.0.2.2:8000"
        set(value) = prefs.edit().putString("backend_url", value.trim().trimEnd('/')).apply()

    var learningModeEnabled: Boolean
        get() = prefs.getBoolean("learning_mode_enabled", true)
        set(value) = prefs.edit().putBoolean("learning_mode_enabled", value).apply()

    var autoReplyEnabled: Boolean
        get() = prefs.getBoolean("auto_reply_enabled", false)
        set(value) = prefs.edit().putBoolean("auto_reply_enabled", value).apply()

    var styleProfile: String
        get() = prefs.getString("style_profile", "") ?: ""
        set(value) = prefs.edit().putString("style_profile", value).apply()

    var firstLearnedAt: Long
        get() = prefs.getLong("first_learned_at", 0L)
        set(value) = prefs.edit().putLong("first_learned_at", value).apply()

    var lastIncomingMessage: String
        get() = prefs.getString("last_incoming_message", "") ?: ""
        set(value) = prefs.edit().putString("last_incoming_message", value).apply()

    var lastIncomingSender: String
        get() = prefs.getString("last_incoming_sender", "Friend") ?: "Friend"
        set(value) = prefs.edit().putString("last_incoming_sender", value).apply()

    var lastIncomingTimestamp: Long
        get() = prefs.getLong("last_incoming_timestamp", 0L)
        set(value) = prefs.edit().putLong("last_incoming_timestamp", value).apply()
}
