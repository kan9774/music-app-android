package com.kan9774.musicapp

import android.Manifest
import android.app.UiModeManager
import android.content.Intent
import android.widget.Toast
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.media3.common.Player
import com.kan9774.musicapp.catalog.CatalogState
import com.kan9774.musicapp.data.AppSettingsStore
import com.kan9774.musicapp.data.ConnectionStore
import com.kan9774.musicapp.playback.PlaybackService
import com.kan9774.musicapp.playback.PlaybackSession
import com.kan9774.musicapp.overlay.PillLogic
import com.kan9774.musicapp.overlay.PillPermission
import com.kan9774.musicapp.overlay.PillPermissionDialog
import kotlinx.coroutines.launch
import com.kan9774.musicapp.ui.AccentOption
import com.kan9774.musicapp.ui.AppBackground
import com.kan9774.musicapp.ui.AppError
import com.kan9774.musicapp.ui.AppOnAccent
import com.kan9774.musicapp.ui.AppSurface
import com.kan9774.musicapp.ui.AppText
import com.kan9774.musicapp.ui.CollectionDetail
import com.kan9774.musicapp.ui.ConnectionScreen
import com.kan9774.musicapp.ui.CrashScreen
import com.kan9774.musicapp.ui.FocusRequest
import com.kan9774.musicapp.ui.FocusTarget
import com.kan9774.musicapp.ui.HomeRowModel
import com.kan9774.musicapp.ui.InterTypography
import com.kan9774.musicapp.ui.LocalAccent
import com.kan9774.musicapp.ui.MainScaffold
import com.kan9774.musicapp.ui.MainSection
import com.kan9774.musicapp.ui.PlayerScreen
import com.kan9774.musicapp.ui.plusCardKey
import com.kan9774.musicapp.ui.mobile.MobileMusicAppRoot

class MainActivity : ComponentActivity() {
    private lateinit var playback: PlaybackSession
    private val inviteLinkState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashReporter.install(applicationContext)
        super.onCreate(savedInstanceState)
        playback = PlaybackSession(applicationContext)
        val tv = isTelevision()
        if (!tv) captureInviteIntent(intent)
        if (!tv) {
            // Interfaz de celular: dibujar detrás de las barras del sistema y la cámara,
            // con íconos claros sobre el fondo casi negro.
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
        }
        setContent {
            val accent = AppSettingsStore.loadAccent(this)
            var crashDetail by remember { mutableStateOf(CrashReporter.load(this)) }
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = AppBackground,
                    surface = AppSurface,
                    primary = accent.color,
                    onPrimary = AppOnAccent,
                    onBackground = AppText,
                    onSurface = AppText,
                    error = AppError
                ),
                // Inter en toda la app de celular; en TV se conserva la tipografía original.
                typography = if (tv) Typography() else InterTypography
            ) {
                // En Android TV mantener la pantalla encendida solo mientras haya
                // reproducción activa (también durante la carga del siguiente tema).
                val keepScreenOn = playback.state.isPlaying || playback.state.isBuffering
                LaunchedEffect(keepScreenOn) {
                    if (tv) {
                        if (keepScreenOn) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }
                }
                CompositionLocalProvider(LocalAccent provides accent.color) {
                    val detail = crashDetail
                    val pillPermissionAsked = remember {
                        mutableStateOf(AppSettingsStore.pillPermissionAsked(this))
                    }
                    if (detail != null) {
                        CrashScreen(
                            detail = detail,
                            onContinue = {
                                CrashReporter.clear(this)
                                crashDetail = null
                            }
                        )
                    } else if (tv) {
                        MusicAppRoot(playback)
                    } else {
                        MobileMusicAppRoot(
                            playback = playback,
                            inviteLink = inviteLinkState.value,
                            onInviteConsumed = { inviteLinkState.value = null }
                        )
                    }
                    if (
                        !tv &&
                        !PillPermission.canDrawOverlays(this) &&
                        !pillPermissionAsked.value &&
                        playback.state.currentTrackId != null
                    ) {
                        PillPermissionDialog(
                            onAllow = {
                                pillPermissionAsked.value = true
                                AppSettingsStore.markPillPermissionAsked(this)
                                runCatching {
                                    startActivity(PillPermission.settingsIntent(this))
                                }
                            },
                            onDismiss = {
                                pillPermissionAsked.value = true
                                AppSettingsStore.markPillPermissionAsked(this)
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!isTelevision()) captureInviteIntent(intent)
    }

    private fun captureInviteIntent(intent: Intent?) {
        val data = intent?.dataString?.trim().orEmpty()
        if (data.startsWith("musicapp://invite", ignoreCase = true)) {
            inviteLinkState.value = data
        }
    }

    private fun isTelevision(): Boolean {
        if (packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_TELEVISION)
        ) {
            return true
        }
        val uiMode = getSystemService(UI_MODE_SERVICE) as? UiModeManager ?: return false
        return uiMode.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (::playback.isInitialized && handleMediaKey(keyCode)) return true
        return super.onKeyDown(keyCode, event)
    }

    private fun handleMediaKey(keyCode: Int): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> {
                playback.togglePlayPause()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                playback.play()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> {
                playback.pause()
                true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                playback.next()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                playback.previous()
                true
            }
            else -> false
        }
    }

    override fun onStart() {
        super.onStart()
        // Al volver a la app, la píldora deja de mostrarse.
        PlaybackService.hidePill(this)
    }

    override fun onStop() {
        super.onStop()
        // Al salir de la app, la píldora aparece si hay reproducción.
        if (!isTelevision() && ::playback.isInitialized) {
            val state = playback.state
            if (PillLogic.shouldShowPill(state.currentTrackId != null, state.playbackState)) {
                PlaybackService.showPill(this)
            }
        }
    }

    override fun onDestroy() {
        if (::playback.isInitialized) {
            // Al cerrar la app (p. ej. con Atrás) estando en pausa, el servicio se
            // detiene; si sigue reproduciendo o cargando, sigue en segundo plano.
            val s = playback.state
            if (isFinishing && !s.isPlaying && s.playbackState != Player.STATE_BUFFERING) {
                stopService(Intent(applicationContext, PlaybackService::class.java))
            }
            playback.release()
        }
        super.onDestroy()
    }
}

@Composable
fun MusicAppRoot(playback: PlaybackSession) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var connection by remember { mutableStateOf(ConnectionStore.load(context)) }
    var editingConnection by remember { mutableStateOf(connection == null) }
    var showPlayer by remember { mutableStateOf(false) }
    var accent by remember { mutableStateOf(AppSettingsStore.loadAccent(context)) }
    var section by remember(connection) { mutableStateOf(MainSection.HOME) }
    var homeFocusKey by remember(connection) { mutableStateOf<String?>(null) }
    var libraryFocusId by remember(connection) { mutableStateOf<String?>(null) }
    var settingsFocusKey by remember(connection) { mutableStateOf<String?>("change-connection") }
    var focusNonce by remember { mutableStateOf(0) }
    var focusRequest by remember { mutableStateOf<FocusRequest?>(null) }
    var playerReturnTarget by remember { mutableStateOf<FocusTarget>(FocusTarget.Menu(MainSection.HOME)) }
    var detail by remember(connection) { mutableStateOf<CollectionDetail?>(null) }
    var detailFromGrid by remember { mutableStateOf(false) }
    var lastHomeKey by remember { mutableStateOf<String?>(null) }
    var lastGridKey by remember { mutableStateOf<String?>(null) }
    var homeGrid by remember { mutableStateOf<HomeRowModel?>(null) }

    val catalog = remember(connection) { connection?.let { CatalogState(it) } }
    val libraryGridState = remember(connection) { LazyGridState() }

    fun requestFocus(target: FocusTarget) {
        focusNonce++
        focusRequest = FocusRequest(target, focusNonce)
    }

    fun toggleLike(track: com.kan9774.musicapp.api.Track) {
        val cat = catalog ?: return
        scope.launch {
            cat.toggleLike(track)?.let { message ->
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun currentContentFocus(): FocusTarget = when {
        detail != null -> FocusTarget.Detail(lastHomeKey)
        homeGrid != null -> FocusTarget.Grid(lastGridKey)
        section == MainSection.HOME -> FocusTarget.Home(homeFocusKey)
        section == MainSection.LIBRARY -> FocusTarget.Library(libraryFocusId)
        else -> FocusTarget.Settings(settingsFocusKey)
    }

    DisposableEffect(playback) {
        playback.connect()
        onDispose { }
    }

    LaunchedEffect(connection) {
        val current = connection
        if (current != null && !editingConnection) {
            requestFocus(FocusTarget.Menu(section))
            // Carga una sola vez al abrir la app (o al conectar); volver a
            // Inicio no recarga. Los me gusta se refrescan siempre al abrir.
            val cat = catalog
            if (cat != null) {
                if (!cat.loaded) launch { cat.refresh() }
                launch { cat.refreshLikes() }
            }
        }
    }

    CompositionLocalProvider(LocalAccent provides accent.color) {
        val current = connection
        when {
            current == null || editingConnection -> {
                if (current != null) {
                    BackHandler { editingConnection = false }
                }
                ConnectionScreen(
                    initial = current,
                    canCancel = current != null,
                    onCancel = {
                        editingConnection = false
                        requestFocus(FocusTarget.Settings("change-connection"))
                    },
                    onConnected = { config ->
                        val previous = connection
                        ConnectionStore.save(context, config)
                        if (previous != null && previous != config) {
                            playback.clearPlayback()
                            showPlayer = false
                        }
                        connection = config
                        editingConnection = false
                        if (previous == config) {
                            requestFocus(FocusTarget.Settings("change-connection"))
                        }
                    }
                )
            }

            showPlayer -> {
                val state = catalog
                PlayerScreen(
                    config = current,
                    playback = playback,
                    focusRequest = focusRequest,
                    onBack = {
                        showPlayer = false
                        requestFocus(playerReturnTarget)
                    },
                    likesSupported = state?.likesSupported == true,
                    liked = playback.state.currentTrackId?.let { id ->
                        state?.likedIds?.contains(id) == true
                    } == true,
                    onToggleLike = ::toggleLike
                )
            }

            else -> {
                val state = catalog
                if (state != null) {
                    BackHandler(enabled = detail != null || section != MainSection.HOME || homeGrid != null) {
                        when {
                            detail != null -> {
                                val fromGrid = detailFromGrid
                                detail = null
                                detailFromGrid = false
                                if (fromGrid) {
                                    requestFocus(FocusTarget.Grid(lastGridKey))
                                } else {
                                    requestFocus(FocusTarget.Home(lastHomeKey))
                                }
                            }
                            section != MainSection.HOME -> {
                                section = MainSection.HOME
                                requestFocus(FocusTarget.Home(homeFocusKey))
                            }
                            homeGrid != null -> {
                                val grid = homeGrid
                                homeGrid = null
                                if (grid != null) {
                                    // "Atrás" vuelve a la tarjeta "+" de esa fila.
                                    requestFocus(FocusTarget.Home(plusCardKey(grid.kind)))
                                }
                            }
                        }
                    }

                    MainScaffold(
                        config = current,
                        catalog = state,
                        playback = playback,
                        section = section,
                        onSelectSection = { newSection ->
                            detail = null
                            detailFromGrid = false
                            homeGrid = null
                            section = newSection
                            if (newSection == MainSection.HOME) homeFocusKey = lastHomeKey
                            requestFocus(FocusTarget.Menu(newSection))
                        },
                        accent = accent,
                        onAccentChange = { option ->
                            accent = option
                            AppSettingsStore.saveAccent(context, option)
                        },
                        onChangeConnection = { editingConnection = true },
                        libraryGridState = libraryGridState,
                        focusRequest = focusRequest,
                        onLibraryFocus = { id -> libraryFocusId = id },
                        onSettingsFocus = { key -> settingsFocusKey = key },
                        onOpenPlayerFromBar = {
                            playerReturnTarget = FocusTarget.NowPlaying
                            showPlayer = true
                            requestFocus(FocusTarget.Player("play"))
                        },
                        onPlayLibraryTrack = { track ->
                            playback.playFromLibrary(
                                config = current,
                                loadedTracks = state.tracks,
                                selectedTrackId = track.id,
                                nextOffset = state.tracks.size,
                                hasMore = false
                            )
                            playerReturnTarget = FocusTarget.Library(track.id)
                            showPlayer = true
                            requestFocus(FocusTarget.Player("play"))
                        },
                        detail = detail,
                        onCloseDetail = {
                            val fromGrid = detailFromGrid
                            detail = null
                            detailFromGrid = false
                            if (fromGrid) {
                                requestFocus(FocusTarget.Grid(lastGridKey))
                            } else {
                                requestFocus(FocusTarget.Home(lastHomeKey))
                            }
                        },
                        onOpenCollection = { opened ->
                            val fromGrid = homeGrid != null
                            if (fromGrid) {
                                lastGridKey = opened.key
                            } else {
                                lastHomeKey = opened.key
                            }
                            detailFromGrid = fromGrid
                            detail = opened
                            requestFocus(FocusTarget.Detail(opened.key))
                        },
                        onPlayDetail = { tracks, selectedTrackId, shuffleAll ->
                            playback.playCollection(
                                config = current,
                                tracks = tracks,
                                selectedTrackId = selectedTrackId,
                                shuffleAll = shuffleAll
                            )
                            playerReturnTarget = FocusTarget.Detail(lastHomeKey)
                            showPlayer = true
                            requestFocus(FocusTarget.Player("play"))
                        },
                        homeGrid = homeGrid,
                        onCloseHomeGrid = {
                            val grid = homeGrid
                            homeGrid = null
                            if (grid != null) {
                                requestFocus(FocusTarget.Home(plusCardKey(grid.kind)))
                            }
                        },
                        onOpenGrid = { row ->
                            homeGrid = row
                            lastGridKey = null
                            requestFocus(FocusTarget.Grid(null))
                        },
                        onRefreshLibrary = {
                            val cat = catalog
                            if (cat != null) scope.launch { cat.refresh() }
                        },
                        onGridFocus = { key -> lastGridKey = key },
                        onHomeFocus = { key -> homeFocusKey = key },
                        onFocusMenu = { requestFocus(FocusTarget.Menu(section)) },
                        onFocusNowPlaying = { requestFocus(FocusTarget.NowPlaying) },
                        onNowPlayingUp = { requestFocus(currentContentFocus()) },
                        onToggleLike = ::toggleLike
                    )
                }
            }
        }
    }
}
