package com.kan9774.musicapp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Límite y limpieza LRU sencilla de las portadas guardadas en disco. */
object CoverDiskCache {
    const val MAX_BYTES = 50L * 1024L * 1024L

    @Synchronized
    fun put(file: File, bytes: ByteArray) {
        file.parentFile?.mkdirs()
        file.writeBytes(bytes)
        file.setLastModified(System.currentTimeMillis())
        prune(file.parentFile)
    }

    @Synchronized
    fun touch(file: File) {
        runCatching { file.setLastModified(System.currentTimeMillis()) }
    }

    @Synchronized
    fun prune(dir: File?, maxBytes: Long = MAX_BYTES) {
        if (dir == null || !dir.isDirectory || maxBytes < 0L) return
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return
        files.sortedBy { it.lastModified() }.forEach { file ->
            if (total > maxBytes) {
                val size = file.length()
                if (file.delete()) total -= size
            }
        }
    }
}

/**
 * Carga portadas por ID desde /api/v1/tracks/{id}/cover con Authorization en
 * cabecera. Cachea en memoria y en disco (máximo 50 MB); si no hay portada
 * devuelve null y la UI muestra el reemplazo.
 */
object CoverRepository {
    private val memory = LruCache<String, ImageBitmap>(120)
    private val missing = java.util.Collections.synchronizedSet(HashSet<String>())

    private fun key(config: ConnectionConfig, trackId: String, size: Int): String =
        "${config.baseUrl}|$trackId|$size"

    fun memoryCached(config: ConnectionConfig, trackId: String, size: Int): ImageBitmap? =
        memory.get(key(config, trackId, size))

    private fun diskFile(context: Context, cacheKey: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(cacheKey.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(File(context.cacheDir, "covers"), name)
    }

    suspend fun load(
        context: Context,
        config: ConnectionConfig,
        trackId: String,
        size: Int
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        val cacheKey = key(config, trackId, size)
        memory.get(cacheKey)?.let { return@withContext it }
        if (missing.contains(cacheKey)) return@withContext null

        val file = diskFile(context, cacheKey)
        if (file.isFile) {
            val cached = runCatching {
                val bytes = file.readBytes()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
            if (cached != null) {
                memory.put(cacheKey, cached)
                CoverDiskCache.touch(file)
                return@withContext cached
            }
            runCatching { file.delete() }
        }

        var connection: HttpURLConnection? = null
        try {
            val url = ApiUrls.trackCoverUrl(config, trackId, size)
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 12_000
                instanceFollowRedirects = false
                setRequestProperty("Authorization", "Bearer ${config.token}")
                setRequestProperty("Accept", "image/*")
            }
            val code = connection.responseCode
            if (code != 200) {
                if (code == 404 || code == 401 || code == 403) missing.add(cacheKey)
                return@withContext null
            }
            val bytes = connection.inputStream.use { it.readBytes() }
            if (bytes.isEmpty()) return@withContext null
            val bitmap: Bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: return@withContext null
            val image = bitmap.asImageBitmap()
            memory.put(cacheKey, image)
            runCatching { CoverDiskCache.put(file, bytes) }
            image
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}

@Composable
fun TrackCover(
    track: Track,
    config: ConnectionConfig,
    sizeDp: Dp,
    pixelSize: Int,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(shape)
            .background(AppSurface),
        contentAlignment = Alignment.Center
    ) {
        val image by produceState<ImageBitmap?>(
            initialValue = if (track.hasCover == false) null else CoverRepository.memoryCached(config, track.id, pixelSize),
            key1 = track.id,
            key2 = config.baseUrl,
            key3 = track.hasCover
        ) {
            if (track.hasCover != false) {
                value = CoverRepository.load(context.applicationContext, config, track.id, pixelSize)
            }
        }
        val loaded = image
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = "Portada de ${track.displayTitle}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CoverPlaceholder(sizeDp)
        }
    }
}

@Composable
fun PlayerCover(
    config: ConnectionConfig,
    trackId: String?,
    sizeDp: Dp,
    pixelSize: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(RoundedCornerShape(12.dp))
            .background(AppSurface),
        contentAlignment = Alignment.Center
    ) {
        if (trackId == null) {
            CoverPlaceholder(sizeDp)
        } else {
            val image by produceState<ImageBitmap?>(
                initialValue = CoverRepository.memoryCached(config, trackId, pixelSize),
                key1 = trackId,
                key2 = config.baseUrl
            ) {
                value = CoverRepository.load(context.applicationContext, config, trackId, pixelSize)
            }
            val loaded = image
            if (loaded != null) {
                Image(
                    bitmap = loaded,
                    contentDescription = "Portada del tema",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                CoverPlaceholder(sizeDp)
            }
        }
    }
}

@Composable
fun CoverPlaceholder(sizeDp: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppSurface),
        contentAlignment = Alignment.Center
    ) {
        TvIconView(
            icon = TvIcon.MUSIC,
            tint = AppTextSecondary.copy(alpha = 0.7f),
            modifier = Modifier.size((sizeDp * 0.42f).coerceIn(14.dp, 96.dp))
        )
    }
}
