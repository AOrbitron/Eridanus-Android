package com.eridanus.assistant.data

import android.content.Context
import android.content.SharedPreferences

class ConfigManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("eridanus_prefs", Context.MODE_PRIVATE)

    var serverUrl: String
        get() = prefs.getString("server_url", "http://192.168.1.100:5007")
            ?: "http://192.168.1.100:5007"
        set(value) = prefs.edit().putString("server_url", normalizeServerUrl(value)).apply()

    /** WebUI Next session token obtained from POST /api/login */
    var sessionToken: String
        get() = prefs.getString("session_token", "") ?: ""
        set(value) = prefs.edit().putString("session_token", value.trim()).apply()

    /** Logged-in WebUI account name */
    var accountName: String
        get() = prefs.getString("account_name", "eridanus") ?: "eridanus"
        set(value) = prefs.edit().putString("account_name", value.trim()).apply()

    var mustChangePassword: Boolean
        get() = prefs.getBoolean("must_change_password", false)
        set(value) = prefs.edit().putBoolean("must_change_password", value).apply()

    /** Optional static webui.auth_token from basic_config.yaml for /api/android fallback */
    var authToken: String
        get() = prefs.getString("auth_token", "") ?: ""
        set(value) = prefs.edit().putString("auth_token", value.trim()).apply()

    /** Preferred token for API requests: WebUI session token first, then static auth_token */
    val effectiveToken: String
        get() = sessionToken.ifBlank { authToken }

    var bindQqId: Long
        get() = prefs.getLong("bind_qq_id", 0L)
        set(value) = prefs.edit().putLong("bind_qq_id", value).apply()

    var botName: String
        get() = prefs.getString("bot_name", "Eridanus") ?: "Eridanus"
        set(value) = prefs.edit().putString("bot_name", if (value.isBlank()) "Eridanus" else value.trim()).apply()

    /** Real bot QQ UIN synced from /api/protocol/info */
    var botUin: String
        get() = prefs.getString("bot_uin", "") ?: ""
        set(value) = prefs.edit().putString("bot_uin", value.trim()).apply()

    /** Real bot QQ nickname synced from /api/protocol/info */
    var botNickname: String
        get() = prefs.getString("bot_nickname", "") ?: ""
        set(value) = prefs.edit().putString("bot_nickname", value.trim()).apply()

    var atBotDefault: Boolean
        get() = prefs.getBoolean("at_bot_default", false)
        set(value) = prefs.edit().putBoolean("at_bot_default", value).apply()

    var isFloatingRunning: Boolean
        get() = prefs.getBoolean("is_floating_running", false)
        set(value) = prefs.edit().putBoolean("is_floating_running", value).apply()

    /** "system" | "light" | "dark" */
    var themeMode: String
        get() = prefs.getString("theme_mode", "system") ?: "system"
        set(value) = prefs.edit().putString("theme_mode", value).apply()

    var allowInsecureSsl: Boolean
        get() = prefs.getBoolean("allow_insecure_ssl", true)
        set(value) = prefs.edit().putBoolean("allow_insecure_ssl", value).apply()

    fun clearSession() {
        prefs.edit()
            .remove("session_token")
            .putBoolean("must_change_password", false)
            .apply()
    }

    fun clearConfig() {
        prefs.edit().clear().apply()
    }

    companion object {
        fun normalizeServerUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return ""
            return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "http://$trimmed"
            }
        }
    }
}
