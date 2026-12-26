package com.kan9774.musicapp.data

import android.content.Context
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import org.json.JSONObject
import java.io.File

/** Serialización pura de la conexión para poder probarla en tests JVM. */
object ConnectionCodec {
    fun encode(config: ConnectionConfig): String = JSONObject().apply {
        put("host", config.host)
        put("port", config.port)
        put("token", config.token)
    }.toString()

    fun decode(raw: String?): ConnectionConfig? {
        if (raw.isNullOrBlank()) return null
        return try {
            val json = JSONObject(raw)
            val host = json.optString("host").trim()
            val port = json.optInt("port", -1)
            val token = json.optString("token")
            val normalized = ApiUrls.normalizeHost(host) ?: return null
            if (!ApiUrls.isValidPort(port) || token.isBlank()) return null
            ConnectionConfig(host = normalized, port = port, token = token)
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Guarda dirección, puerto y token en noBackupFilesDir: Android excluye ese
 * directorio del backup automático y de la transferencia entre dispositivos.
 */
object ConnectionStore {
    private const val FILE_NAME = "connection.json"

    private fun file(context: Context): File = File(context.noBackupFilesDir, FILE_NAME)

    fun load(context: Context): ConnectionConfig? {
        val f = file(context)
        if (!f.isFile) return null
        return try {
            ConnectionCodec.decode(f.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    fun save(context: Context, config: ConnectionConfig) {
        val f = file(context)
        f.parentFile?.mkdirs()
        f.writeText(ConnectionCodec.encode(config), Charsets.UTF_8)
    }

    fun clear(context: Context) {
        val f = file(context)
        if (f.exists()) f.delete()
    }
}
