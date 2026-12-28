package com.kan9774.musicapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.catalog.CatalogState
import com.kan9774.musicapp.playback.PlaybackSession

@Composable
fun MainScaffold(
    config: ConnectionConfig,
    catalog: CatalogState,
    playback: PlaybackSession,
    section: MainSection,
    onSelectSection: (MainSection) -> Unit,
    accent: AccentOption,
    onAccentChange: (AccentOption) -> Unit,
    onChangeConnection: () -> Unit,
    libraryGridState: LazyGridState,
    focusRequest: FocusRequest?,
    onLibraryFocus: (String) -> Unit,
    onSettingsFocus: (String) -> Unit,
    onOpenPlayerFromBar: () -> Unit,
    onPlayLibraryTrack: (Track) -> Unit,
    detail: CollectionDetail?,
    onCloseDetail: () -> Unit,
    onOpenCollection: (CollectionDetail) -> Unit,
    onPlayDetail: (
        tracks: List<Track>,
        selectedTrackId: String?,
        shuffleAll: Boolean
    ) -> Unit,
    homeGrid: HomeRowModel?,
    onCloseHomeGrid: () -> Unit,
    onOpenGrid: (HomeRowModel) -> Unit,
    onRefreshLibrary: () -> Unit,
    onGridFocus: (String) -> Unit,
    onHomeFocus: (String) -> Unit,
    onFocusMenu: () -> Unit,
    onFocusNowPlaying: () -> Unit,
    onNowPlayingUp: () -> Unit,
    onToggleLike: (Track) -> Unit = {}
) {
    val focusManager = LocalFocusManager.current
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .padding(horizontal = SIDE_MARGIN_DP.dp, vertical = VERTICAL_MARGIN_DP.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Encabezado de la app (ícono + "Music-App") arriba del menú.
            AppHeader(modifier = Modifier.fillMaxWidth())
            Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                SideMenu(
                    section = section,
                    onSelect = onSelectSection,
                    focusRequest = focusRequest
                )
                Spacer(modifier = Modifier.width(24.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onPreviewKeyEvent { event ->
                            // Izquierda navega dentro del contenido; en el borde izquierdo
                            // (o si no hay destino interno) pasa al menú lateral.
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                                if (focusManager.moveFocus(FocusDirection.Left)) {
                                    true
                                } else {
                                    onFocusMenu()
                                    true
                                }
                            } else {
                                false
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        if (detail != null) {
                            DetailScreen(
                                config = config,
                                catalog = catalog,
                                detail = detail,
                                focusRequest = focusRequest,
                                onBack = onCloseDetail,
                                onPlay = onPlayDetail,
                                onToggleLike = onToggleLike
                            )
                        } else if (homeGrid != null) {
                            HomeGridScreen(
                                config = config,
                                row = homeGrid,
                                focusRequest = focusRequest,
                                onBack = onCloseHomeGrid,
                                onOpenCollection = onOpenCollection,
                                onFocusKey = onGridFocus
                            )
                        } else {
                            when (section) {
                                MainSection.HOME -> HomeScreen(
                                    config = config,
                                    catalog = catalog,
                                    focusRequest = focusRequest,
                                    onOpenCollection = onOpenCollection,
                                    onOpenGrid = onOpenGrid,
                                    onFocusNowPlaying = onFocusNowPlaying,
                                    onFocusKey = onHomeFocus
                                )

                                MainSection.LIBRARY -> LibraryScreen(
                                    config = config,
                                    catalog = catalog,
                                    gridState = libraryGridState,
                                    focusRequest = focusRequest,
                                    onFocusTrack = onLibraryFocus,
                                    onPlayTrack = onPlayLibraryTrack,
                                    onToggleLike = onToggleLike
                                )

                                MainSection.SETTINGS -> SettingsScreen(
                                    config = config,
                                    accent = accent,
                                    onAccentChange = onAccentChange,
                                    onChangeConnection = onChangeConnection,
                                    focusRequest = focusRequest,
                                    onFocusKey = onSettingsFocus,
                                    onRefreshLibrary = onRefreshLibrary
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    // La barra "Sonando ahora" queda fuera del área desplazable:
                    // no tapa contenido de las listas.
                    NowPlayingBar(
                        config = config,
                        playbackState = playback.state,
                        onClick = onOpenPlayerFromBar,
                        focusRequest = focusRequest,
                        onPrev = { playback.previous() },
                        onTogglePlayPause = { playback.togglePlayPause() },
                        onNext = { playback.next() },
                        onNavigateUp = onNowPlayingUp
                    )
                }
            }
        }
    }
}
