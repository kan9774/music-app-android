package com.kan9774.musicapp.ui.mobile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.catalog.CatalogState
import com.kan9774.musicapp.catalog.LibraryDiagnostics
import com.kan9774.musicapp.catalog.LibraryDiagnosticsFormat
import com.kan9774.musicapp.ui.AccentOption
import com.kan9774.musicapp.ui.ErrorBanner
import com.kan9774.musicapp.ui.LocalAccent
import com.kan9774.musicapp.ui.TvIcon
import com.kan9774.musicapp.ui.TvIconView
import kotlinx.coroutines.launch

@Composable
fun MobileSearchScreen(
    config: ConnectionConfig,
    catalog: CatalogState,
    onPlayTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onOpenSettings: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val results = remember(query, catalog.tracks) {
        filterTracks(catalog.tracks, query)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Buscar",
                color = MobileText,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            MobileIconButton(
                icon = MobileIcon.SETTINGS,
                contentDescription = "Ajustes",
                onClick = onOpenSettings,
                size = 44.dp
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        val accent = LocalAccent.current
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            placeholder = {
                Text(
                    text = "Título, artista o álbum",
                    color = MobileTextSecondary,
                    fontSize = 15.sp
                )
            },
            leadingIcon = {
                Box(
                    modifier = Modifier.padding(start = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TvIconView(
                        icon = TvIcon.SEARCH,
                        tint = MobileTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MobileText,
                unfocusedTextColor = MobileText,
                cursorColor = accent,
                focusedContainerColor = MobileSurface,
                unfocusedContainerColor = MobileSurface,
                focusedBorderColor = accent,
                unfocusedBorderColor = MobileLine,
                focusedPlaceholderColor = MobileTextSecondary,
                unfocusedPlaceholderColor = MobileTextSecondary
            )
        )
        Spacer(modifier = Modifier.height(8.dp))
        when {
            catalog.loading && catalog.tracks.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accent)
                }
            }

            catalog.error != null && catalog.tracks.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = catalog.error.orEmpty(),
                        color = MobileTextSecondary,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }

            query.isBlank() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Buscá por título, artista o álbum.",
                        color = MobileTextSecondary,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }

            results.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No se encontraron temas.",
                        color = MobileTextSecondary,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)
                ) {
                    items(results, key = { it.id }) { track ->
                        MobileTrackRow(
                            config = config,
                            track = track,
                            onClick = {
                                keyboard?.hide()
                                onPlayTrack(track)
                            },
                            liked = track.id in catalog.likedIds,
                            onToggleLike = if (catalog.likesSupported) {
                                { onToggleLike(track) }
                            } else {
                                null
                            },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MobileSettingsScreen(
    config: ConnectionConfig,
    accent: AccentOption,
    currentProfileName: String?,
    diagnostics: LibraryDiagnostics?,
    onAddDevice: () -> Unit,
    onAccentChange: (AccentOption) -> Unit,
    onChangeConnection: () -> Unit,
    onRefreshLibrary: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            MobileBackButton(onClick = onBack)
        }
        Text(
            text = "Ajustes",
            color = MobileText,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        Text(
            text = "Color de acento",
            color = MobileTextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AccentOption.entries.forEach { option ->
                val selected = option == accent
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) MobileSurface else Color.Transparent)
                        .clickable { onAccentChange(option) }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(option.color)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MobileText else MobileLine,
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = option.label,
                        color = MobileText,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .height(50.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MobileSurface)
                .border(1.dp, MobileLine, RoundedCornerShape(12.dp))
                .clickable(onClick = onRefreshLibrary),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Actualizar biblioteca",
                color = MobileText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Text(
            text = "Diagnóstico de Biblioteca",
            color = MobileTextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MobileSurface)
                .border(1.dp, MobileLine, RoundedCornerShape(12.dp))
                .padding(14.dp)
        ) {
            LibraryDiagnosticsFormat.detailLines(diagnostics).forEach { line ->
                Text(
                    text = line,
                    color = MobileText,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, MobileLine, RoundedCornerShape(10.dp))
                    .clickable {
                        val text = LibraryDiagnosticsFormat.fullText(diagnostics)
                        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        manager.setPrimaryClip(
                            ClipData.newPlainText("Diagnóstico de Biblioteca", text)
                        )
                        Toast.makeText(context, "Diagnóstico copiado", Toast.LENGTH_SHORT).show()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Copiar",
                    color = LocalAccent.current,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Text(
            text = "Perfil",
            color = MobileTextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MobileSurface)
                .border(1.dp, MobileLine, RoundedCornerShape(12.dp))
                .padding(14.dp)
        ) {
            Text(
                text = "Perfil actual: ${currentProfileName?.takeIf { it.isNotBlank() } ?: "—"}",
                color = MobileText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "El perfil lo decide la PC al aprobar este dispositivo.",
                color = MobileTextSecondary,
                fontSize = 12.sp
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .height(50.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MobileSurface)
                .border(1.dp, MobileLine, RoundedCornerShape(12.dp))
                .clickable(onClick = onAddDevice),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Agregar dispositivo / pegar invitación",
                color = MobileText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Text(
            text = "Conexión",
            color = MobileTextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MobileSurface)
                .border(1.dp, MobileLine, RoundedCornerShape(12.dp))
                .clickable(onClick = onChangeConnection)
                .padding(14.dp)
        ) {
            Text(
                text = "PC ${config.host}:${config.port}",
                color = MobileText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Cambiar dirección, puerto o token",
                color = MobileTextSecondary,
                fontSize = 12.sp
            )
        }
    }
}
