package com.kan9774.musicapp

import android.content.Context
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.data.ConnectionStore

/**
 * Guarda el detalle del último cierre por excepción para mostrarlo en la
 * próxima apertura. Antes de guardar elimina tokens, direcciones y URLs.
 */
object CrashReporter {
    private const val PREFS = "musicapp_crash"
    private const val KEY_DETAIL = "detail"
    private const val MAX_LEN = 6000

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                record(appContext, thread, error)
            } catch (_: Throwable) {
                // Nunca interferir con el cierre original por la excepción.
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun record(context: Context, thread: Thread, error: Throwable) {
        val raw = buildString {
            append("Hilo: ${thread.name}\n")
            append(error.javaClass.name)
            error.message?.let { append(": ").append(it) }
            append("\n")
            append(error.stackTraceToString())
        }
        save(context, raw)
    }

    fun save(context: Context, raw: String) {
        val sanitized = sanitize(raw, ConnectionStore.load(context))
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DETAIL, sanitized.take(MAX_LEN))
            .commit()
    }

    fun load(context: Context): String? =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_DETAIL, null)
            ?.takeIf { it.isNotBlank() }

    fun clear(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_DETAIL)
            .commit()
    }

    fun sanitize(raw: String, config: ConnectionConfig?): String {
        var s = raw
        if (config != null) {
            if (config.token.isNotBlank()) s = s.replace(config.token, "[token]")
            if (config.host.isNotBlank()) s = s.replace(config.host, "[dirección]")
        }
        s = s.replace(Regex("(?i)Bearer\\s+\\S+"), "Bearer [token]")
        s = s.replace(Regex("(?i)https?://\\S+"), "[url]")
        s = s.replace(Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b"), "[dirección]")
        s = s.replace(Regex("\\b[0-9a-fA-F]{24,}\\b"), "[token]")
        s = s.replace(Regex("\\b[A-Za-z0-9_\\-]{32,}\\b"), "[token]")
        return s
    }
}
