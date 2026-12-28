package com.kan9774.musicapp.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track
import org.json.JSONArray
import org.json.JSONObject

const val EXTRA_QUEUE_MANUAL = "com.kan9774.musicapp.QUEUE_MANUAL"

/** Estado serializable de la cola para restaurarla al volver a abrir la app. */
data class PersistedQueue(
    val entries: List<QueueItem>,
    val currentIndex: Int,
    val positionMs: Long,
    val shuffleEnabled: Boolean,
    val repeatMode: RepeatMode,
    val configKey: String
)

/** Codificación JSON pura, probada en tests JVM. */
object QueuePersistenceCodec {
    fun encode(state: PersistedQueue): String {
        val entries = JSONArray()
        for (item in state.entries) {
            val track = item.track
            val obj = JSONObject()
                .put("id", track.id)
                .put("title", track.title)
                .put("manual", item.isManual)
            track.artist?.let { obj.put("artist", it) }
            track.album?.let { obj.put("album", it) }
            track.durationSeconds?.let { obj.put("duration_seconds", it) }
            track.hasCover?.let { obj.put("has_cover", it) }
            track.genre?.let { obj.put("genre", it) }
            track.trackNumber?.let { obj.put("track_number", it) }
            entries.put(obj)
        }
        return JSONObject()
            .put("entries", entries)
            .put("current_index", state.currentIndex)
            .put("position_ms", state.positionMs)
            .put("shuffle", state.shuffleEnabled)
            .put("repeat", state.repeatMode.name)
            .put("config", state.configKey)
            .toString()
    }

    fun decode(raw: String?): PersistedQueue? {
        if (raw.isNullOrBlank()) return null
        return try {
            val root = JSONObject(raw)
            val array = root.optJSONArray("entries") ?: return null
            val entries = ArrayList<QueueItem>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val title = obj.optString("title")
                if (id.isEmpty() || title.isEmpty()) continue
                val track = Track(
                    id = id,
                    title = title,
                    artist = obj.optString("artist").takeIf { it.isNotEmpty() && it != "null" },
                    album = obj.optString("album").takeIf { it.isNotEmpty() && it != "null" },
                    durationSeconds = if (obj.has("duration_seconds")) obj.optDouble("duration_seconds") else null,
                    hasCover = if (obj.has("has_cover")) obj.optBoolean("has_cover") else null,
                    genre = obj.optString("genre").takeIf { it.isNotEmpty() && it != "null" },
                    trackNumber = if (obj.has("track_number")) obj.optInt("track_number") else null
                )
                entries.add(QueueItem(track, obj.optBoolean("manual", false)))
            }
            if (entries.isEmpty()) return null
            val repeat = runCatching { RepeatMode.valueOf(root.optString("repeat", "OFF")) }
                .getOrDefault(RepeatMode.OFF)
            PersistedQueue(
                entries = entries,
                currentIndex = root.optInt("current_index", 0).coerceIn(0, entries.lastIndex),
                positionMs = root.optLong("position_ms", 0L).coerceAtLeast(0L),
                shuffleEnabled = root.optBoolean("shuffle", false),
                repeatMode = repeat,
                configKey = root.optString("config", "")
            )
        } catch (_: Exception) {
            null
        }
    }
}

fun ConnectionConfig.queueConfigKey(): String = "$host:$port"

/** Crea el MediaItem que usa el reproductor, marcando si se agregó a mano. */
fun playbackMediaItem(config: ConnectionConfig, track: Track, isManual: Boolean): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(track.displayTitle)
        .setArtist(track.displayArtist)
        .setAlbumTitle(track.album)
        .setExtras(android.os.Bundle().apply { putBoolean(EXTRA_QUEUE_MANUAL, isManual) })
        .apply {
            if (track.hasCover != false) {
                setArtworkUri(Uri.parse(ApiUrls.trackCoverUrl(config, track.id, 300)))
            }
        }
        .build()
    return MediaItem.Builder()
        .setMediaId(track.id)
        .setUri(ApiUrls.trackAudioUrl(config, track.id))
        .setMediaMetadata(metadata)
        .build()
}

fun mediaItemIsManual(item: MediaItem): Boolean =
    item.mediaMetadata.extras?.getBoolean(EXTRA_QUEUE_MANUAL, false) ?: false

/** Guardado en SharedPreferences privadas de la app. */
object QueuePersistenceStore {
    private const val PREFS = "music_app_queue"
    private const val KEY_QUEUE = "queue_state"

    fun load(context: Context): PersistedQueue? =
        QueuePersistenceCodec.decode(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_QUEUE, null)
        )

    fun save(context: Context, state: PersistedQueue) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_QUEUE, QueuePersistenceCodec.encode(state))
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_QUEUE)
            .apply()
    }

    /** Captura la cola actual del Player y la guarda si tiene temas. */
    fun saveFromPlayer(context: Context, player: Player, configKey: String) {
        val count = player.mediaItemCount
        if (count <= 0) return
        val entries = ArrayList<QueueItem>(count)
        for (i in 0 until count) {
            val item = player.getMediaItemAt(i)
            val id = item.mediaId ?: continue
            val metadata = item.mediaMetadata
            val track = Track(
                id = id,
                title = metadata.title?.toString()?.trim().orEmpty().ifEmpty { "Sin título" },
                artist = metadata.artist?.toString()?.trim()?.ifEmpty { null },
                album = metadata.albumTitle?.toString()?.trim()?.ifEmpty { null },
                durationSeconds = metadata.durationMs?.takeIf { it > 0 }?.let { it / 1000.0 },
                hasCover = if (metadata.artworkUri != null) true else null
            )
            entries.add(QueueItem(track, mediaItemIsManual(item)))
        }
        if (entries.isEmpty()) return
        val current = player.currentMediaItemIndex.coerceIn(0, entries.lastIndex)
        val repeat = when (player.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            else -> RepeatMode.OFF
        }
        save(
            context,
            PersistedQueue(
                entries = entries,
                currentIndex = current,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = repeat,
                configKey = configKey
            )
        )
    }

    /** Restaura la cola guardada en el player (en pausa) si corresponde a la conexión actual. */
    fun restoreIntoPlayer(context: Context, player: Player, config: ConnectionConfig): Boolean {
        val saved = load(context) ?: return false
        if (saved.entries.isEmpty()) return false
        if (saved.configKey.isNotEmpty() && saved.configKey != config.queueConfigKey()) return false
        val items = saved.entries.map { playbackMediaItem(config, it.track, it.isManual) }
        val index = saved.currentIndex.coerceIn(0, items.lastIndex)
        player.setMediaItems(items, index, saved.positionMs)
        player.shuffleModeEnabled = saved.shuffleEnabled
        player.repeatMode = when (saved.repeatMode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        }
        player.prepare()
        player.playWhenReady = false
        return true
    }
}
