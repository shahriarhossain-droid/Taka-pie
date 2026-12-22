package com.example

import android.content.Context

class AuthPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var biometricEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, value).apply()

    var language: String
        get() = prefs.getString(KEY_LANGUAGE, "bn") ?: "bn"
        set(value) {
            val normalized = if (value == "en") "en" else "bn"
            prefs.edit().putString(KEY_LANGUAGE, normalized).apply()
        }

    var isDarkTheme: Boolean
        get() = prefs.getBoolean(KEY_DARK_THEME, false)
        set(value) = prefs.edit().putBoolean(KEY_DARK_THEME, value).apply()

    var boundAccountUid: String?
        get() = prefs.getString(KEY_BOUND_UID, null)
        private set(value) = prefs.edit().putString(KEY_BOUND_UID, value).apply()

    var boundAccountLabel: String?
        get() = prefs.getString(KEY_BOUND_LABEL, null)
        private set(value) = prefs.edit().putString(KEY_BOUND_LABEL, value).apply()

    var boundAccountProvider: String?
        get() = prefs.getString(KEY_BOUND_PROVIDER, null)
        private set(value) = prefs.edit().putString(KEY_BOUND_PROVIDER, value).apply()

    /**
     * Attaches the current local app data (kept untouched in WebView localStorage)
     * to the first signed-in Firebase account. Never overwrites an existing binding
     * and never modifies or deletes local data.
     */
    fun attachLocalDataIfFirstLogin(uid: String, label: String, provider: String): Boolean {
        if (boundAccountUid.isNullOrBlank()) {
            prefs.edit()
                .putString(KEY_BOUND_UID, uid)
                .putString(KEY_BOUND_LABEL, label)
                .putString(KEY_BOUND_PROVIDER, provider)
                .apply()
            return true
        }
        return false
    }

    companion object {
        private const val PREFS_NAME = "kharachpati_auth_prefs"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_lock_enabled"
        private const val KEY_LANGUAGE = "ui_language"
        private const val KEY_DARK_THEME = "ui_dark_theme"
        private const val KEY_BOUND_UID = "bound_account_uid"
        private const val KEY_BOUND_LABEL = "bound_account_label"
        private const val KEY_BOUND_PROVIDER = "bound_account_provider"
    }
}
