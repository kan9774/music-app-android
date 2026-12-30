package com.kan9774.musicapp.data

import android.content.Context
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.catalog.LibraryProfile
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Asocia cada conexión (servidor + token, identificado solo por un hash) con el
 * último perfil conocido. Permite mostrar la caché correcta al reabrir la app
 * sin guardar el token en el archivo del catálogo.
 */
object LibraryCacheBindingStore {
    private const val FILE_NAME = "library_cache_bindings.json"

    private fun file(context: Context): File =
        File(context.noBackupFilesDir, FILE_NAME)

    private fun bindingKey(config: ConnectionConfig): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${config.host}:${config.port}|${config.token}".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    @Synchronized
    fun load(context: Context, config: ConnectionConfig): LibraryProfile? {
        val root = readRoot(context) ?: return null
        val item = root.optJSONObject(bindingKey(config)) ?: return null
        val id = if (item.has("profile_id") && !item.isNull("profile_id")) {
            item.optInt("profile_id", -1).takeIf { it >= 0 }
        } else {
            null
        }
        val name = if (item.has("profile_name") && !item.isNull("profile_name")) {
            item.optString("profile_name", "")
        } else {
            ""
        }
        if (id == null && name.isBlank()) return null
        return LibraryProfile(id = id, name = name)
    }

    @Synchronized
    fun save(context: Context, config: ConnectionConfig, profile: LibraryProfile) {
        val root = readRoot(context) ?: JSONObject()
        root.put(bindingKey(config), JSONObject().apply {
            if (profile.id != null) put("profile_id", profile.id) else put("profile_id", JSONObject.NULL)
            put("profile_name", profile.name)
        })
        writeRoot(context, root)
    }

    @Synchronized
    fun clear(context: Context, config: ConnectionConfig) {
        val root = readRoot(context) ?: return
        root.remove(bindingKey(config))
        writeRoot(context, root)
    }

    @Synchronized
    fun clearAll(context: Context) {
        runCatching {
            val target = file(context)
            if (target.exists()) target.delete()
        }
    }

    private fun readRoot(context: Context): JSONObject? {
        val target = file(context)
        if (!target.isFile) return null
        return runCatching { JSONObject(target.readText(Charsets.UTF_8)) }.getOrNull()
    }

    private fun writeRoot(context: Context, root: JSONObject) {
        runCatching {
            val target = file(context)
            target.parentFile?.mkdirs()
            val temp = File(target.parentFile, "$FILE_NAME.tmp")
            temp.writeText(root.toString(), Charsets.UTF_8)
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                target.writeText(temp.readText(Charsets.UTF_8), Charsets.UTF_8)
                temp.delete()
            }
        }
    }
}
