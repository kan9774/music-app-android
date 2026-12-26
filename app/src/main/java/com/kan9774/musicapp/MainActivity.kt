package com.kan9774.musicapp

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.data.ConnectionStore
import com.kan9774.musicapp.ui.ConnectionScreen
import com.kan9774.musicapp.ui.NearBlack
import com.kan9774.musicapp.ui.PlayerScreen
import com.kan9774.musicapp.ui.TrackListScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                MusicAppRoot(applicationContext)
            }
        }
    }
}

@Composable
fun MusicAppRoot(context: Context) {
    var connection by remember { mutableStateOf(ConnectionStore.load(context)) }
    var editingConnection by remember { mutableStateOf(connection == null) }
    var selectedTrack by remember { mutableStateOf<Track?>(null) }

    val current = connection
    when {
        current == null || editingConnection -> {
            if (current != null) {
                BackHandler { editingConnection = false }
            }
            ConnectionScreen(
                initial = current,
                canCancel = current != null,
                onCancel = { editingConnection = false },
                onConnected = { config: ConnectionConfig ->
                    ConnectionStore.save(context, config)
                    connection = config
                    selectedTrack = null
                    editingConnection = false
                }
            )
        }

        selectedTrack != null -> {
            key(selectedTrack!!.id) {
                PlayerScreen(
                    config = current,
                    track = selectedTrack!!,
                    onBack = { selectedTrack = null }
                )
            }
        }

        else -> {
            key(current) {
                TrackListScreen(
                    config = current,
                    onChangeConnection = {
                        selectedTrack = null
                        editingConnection = true
                    },
                    onSelectTrack = { track -> selectedTrack = track }
                )
            }
        }
    }
}
