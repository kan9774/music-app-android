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
    ) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .padding(horizontal = SIDE_MARGIN_DP.dp, vertical = VERTICAL_MARGIN_DP.dp)
    ) {
        SideMenu(
            section = section,
            onSelect = onSelectSection,
            focusRequest = focusRequest
        )
        Spacer(modifier = Modifier.width(24.dp))
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (detail != null) {
                    DetailScreen(
                        config = config,
                        detail = detail,
                        focusRequest = focusRequest,
                        onBack = onCloseDetail,
                        onPlay = onPlayDetail
                    )
                } else {
                    when (section) {
                        MainSection.HOME -> HomeScreen(
                            config = config,
                            catalog = catalog,
                            focusRequest = focusRequest,
                            onOpenCollection = onOpenCollection
                        )

                        MainSection.LIBRARY -> LibraryScreen(
                            config = config,
                            catalog = catalog,
                            gridState = libraryGridState,
                            focusRequest = focusRequest,
                            onFocusTrack = onLibraryFocus,
                            onPlayTrack = onPlayLibraryTrack
                        )

                        MainSection.SETTINGS -> SettingsScreen(
                            config = config,
                            accent = accent,
                            onAccentChange = onAccentChange,
                            onChangeConnection = onChangeConnection,
                            focusRequest = focusRequest,
                            onFocusKey = onSettingsFocus
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            NowPlayingBar(
                config = config,
                playbackState = playback.state,
                onClick = onOpenPlayerFromBar,
                focusRequest = focusRequest
            )
        }
    }
}
