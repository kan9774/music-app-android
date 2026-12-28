package com.kan9774.musicapp.data

import android.content.Context
import com.kan9774.musicapp.api.ApiUrls
import org.json.JSONObject
import java.io.File

/** Solicitud de acceso pendiente para poder retomarla si se cierra la app. */
data class PendingAccess(
    val host: String,
    val port: Int,
    val requestId: String,
    val claimToken: String,
    val deviceName: String,
    val invitation: String = ""
)

object PendingAccessCodec {
    fun encode(pending: PendingAccess): String = JSONObject().apply {
        put("host", pending.host)
        put("port", pending.port)
        put("request_id", pending.requestId)
        put("claim_token", pending.claimToken)
        put("device_name", pending.deviceName)
        put("invitation", pending.invitation)
    }.toString()

    fun decode(raw: String?): PendingAccess? {
        if (raw.isNullOrBlank()) return null
        return try {
            val json = JSONObject(raw)
            val host = ApiUrls.normalizeHost(json.optString("host")) ?: return null
            val port = json.optInt("port", -1)
            val requestId = json.optString("request_id").trim()
            val claimToken = json.optString("claim_token").trim()
            if (!ApiUrls.isValidPort(port) || requestId.isEmpty() || claimToken.isEmpty()) return null
            PendingAccess(
                host = host,
                port = port,
                requestId = requestId,
                claimToken = claimToken,
                deviceName = json.optString("device_name"),
                invitation = json.optString("invitation")
            )
        } catch (_: Exception) {
            null
        }
    }
}

object PendingAccessStore {
    private const val FILE_NAME = "pending_access.json"

    private fun file(context: Context): File = File(context.noBackupFilesDir, FILE_NAME)

    fun load(context: Context): PendingAccess? {
        val f = file(context)
        if (!f.isFile) return null
        return try {
            PendingAccessCodec.decode(f.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    fun save(context: Context, pending: PendingAccess) {
        val f = file(context)
        f.parentFile?.mkdirs()
        f.writeText(PendingAccessCodec.encode(pending), Charsets.UTF_8)
    }

    fun clear(context: Context) {
        val f = file(context)
        if (f.exists()) f.delete()
    }
}
