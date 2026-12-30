package com.kan9774.musicapp.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.media3.common.Player
import com.kan9774.musicapp.data.ConnectionStore
import com.kan9774.musicapp.ui.CoverRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Ventana flotante sobre otras apps. Vive dentro de PlaybackService y usa el
 * mismo Player de la sesión; no crea un reproductor aparte.
 */
class PillOverlay(
    private val context: Context,
    private val onNext: () -> Unit,
    private val onPrevious: () -> Unit,
    private val onTogglePlayPause: () -> Unit,
    private val onOpenApp: () -> Unit
) {
    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val density = context.resources.displayMetrics.density
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var coverJob: Job? = null
    private var currentTrackId: String? = null

    private val view = PillOverlayView(context).apply {
        listener = object : PillOverlayView.Listener {
            override fun onPillGesture(action: PillAction) = handleGesture(action)
            override fun onPillInteraction() {
                if (expanded) scheduleAutoShrink()
            }
        }
    }

    private var params: WindowManager.LayoutParams? = null
    private var expanded = false
    private var showing = false

    val isShowing: Boolean get() = showing

    private val autoShrink = Runnable {
        if (expanded) setExpanded(false)
    }

    private fun dp(value: Float): Int = (value * density).toInt()

    fun show() {
        if (showing) return
        if (!PillPermission.canDrawOverlays(context)) return
        val layout = buildParams(expanded = false)
        val added = runCatching { windowManager.addView(view, layout) }.isSuccess
        if (!added) return
        params = layout
        showing = true
        expanded = false
        view.setExpanded(false)
    }

    fun hide() {
        if (!showing) return
        handler.removeCallbacks(autoShrink)
        runCatching { windowManager.removeView(view) }
        showing = false
        expanded = false
        view.setExpanded(false)
        coverJob?.cancel()
        coverJob = null
        currentTrackId = null
    }

    fun release() {
        hide()
        scope.cancel()
    }

    fun updatePlayer(player: Player) {
        val metadata = player.mediaMetadata
        val title = metadata.title?.toString()?.trim().orEmpty().ifEmpty { "Sin título" }
        val artist = metadata.artist?.toString()?.trim().orEmpty().ifEmpty { "Artista desconocido" }
        view.setTrack(title, artist)
        view.setPlaying(player.isPlaying)
        val trackId = player.currentMediaItem?.mediaId
        if (trackId != currentTrackId) {
            currentTrackId = trackId
            view.setCover(null)
            coverJob?.cancel()
            coverJob = null
            if (trackId != null) loadCover(trackId)
        }
    }

    private fun loadCover(trackId: String) {
        val config = ConnectionStore.load(context) ?: return
        coverJob = scope.launch {
            val image = CoverRepository.load(context.applicationContext, config, trackId, 256)
            if (trackId == currentTrackId && showing && image != null) {
                view.setCover(image.asAndroidBitmap())
            }
        }
    }

    private fun setExpanded(value: Boolean) {
        if (!showing) {
            expanded = value
            view.setExpanded(value)
            return
        }
        if (expanded == value) {
            if (value) scheduleAutoShrink()
            return
        }
        expanded = value
        handler.removeCallbacks(autoShrink)
        val layout = params ?: return
        val size = if (value) largeSize() else smallSize()
        layout.width = size.first
        layout.height = size.second
        view.setExpanded(value)
        runCatching { windowManager.updateViewLayout(view, layout) }
        if (value) scheduleAutoShrink()
    }

    private fun scheduleAutoShrink() {
        handler.removeCallbacks(autoShrink)
        if (expanded) {
            handler.postDelayed(autoShrink, PillLogic.AUTO_SHRINK_MS)
        }
    }

    private fun handleGesture(action: PillAction) {
        when (action) {
            PillAction.EXPAND -> setExpanded(true)
            PillAction.SHRINK -> setExpanded(false)
            PillAction.NEXT -> {
                onNext()
                if (expanded) scheduleAutoShrink()
            }
            PillAction.PREVIOUS -> {
                onPrevious()
                if (expanded) scheduleAutoShrink()
            }
            PillAction.TOGGLE_PLAY_PAUSE -> {
                onTogglePlayPause()
                if (expanded) scheduleAutoShrink()
            }
            PillAction.OPEN_APP -> {
                hide()
                onOpenApp()
            }
            PillAction.NONE -> Unit
        }
    }

    private fun smallSize(): Pair<Int, Int> = dp(112f) to dp(44f)

    private fun largeSize(): Pair<Int, Int> {
        val screenWidth = context.resources.displayMetrics.widthPixels
        val desired = dp(340f)
        val available = (screenWidth - dp(20f)).coerceAtLeast(dp(220f))
        return minOf(desired, available) to dp(112f)
    }

    private fun buildParams(expanded: Boolean): WindowManager.LayoutParams {
        val size = if (expanded) largeSize() else smallSize()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        return WindowManager.LayoutParams(
            size.first,
            size.second,
            type,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = topInsetPx() + dp(8f)
        }
    }

    /** Deja la píldora debajo de la cámara/recorte y la barra de estado. */
    private fun topInsetPx(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()
            )
            return insets.top
        }
        val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else 0
    }
}
