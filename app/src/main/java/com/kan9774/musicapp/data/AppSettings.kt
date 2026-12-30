package com.kan9774.musicapp.data

import android.content.Context
import com.kan9774.musicapp.ui.AccentOption

/** Preferencia de acento guardada en SharedPreferences privadas de la app. */
object AppSettingsStore {
    private const val PREFS = "music_app_settings"
    private const val KEY_ACCENT = "accent"
    private const val KEY_PILL_PERMISSION_ASKED = "pill_permission_asked"

    fun loadAccent(context: Context): AccentOption {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ACCENT, null)
        return AccentOption.fromStored(raw)
    }

    fun saveAccent(context: Context, accent: AccentOption) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACCENT, accent.name)
            .apply()
    }

    fun pillPermissionAsked(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_PILL_PERMISSION_ASKED, false)
    }

    fun markPillPermissionAsked(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PILL_PERMISSION_ASKED, true)
            .apply()
    }
}
