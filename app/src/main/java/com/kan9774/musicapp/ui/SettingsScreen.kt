package com.kan9774.musicapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ConnectionConfig

@Composable
fun SettingsScreen(
    config: ConnectionConfig,
    accent: AccentOption,
    onAccentChange: (AccentOption) -> Unit,
    onChangeConnection: () -> Unit,
    focusRequest: FocusRequest?,
    onFocusKey: (String) -> Unit,
    onRefreshLibrary: () -> Unit
) {
    val optionRequesters = remember {
        AccentOption.entries.associateWith { FocusRequester() }
    }
    val changeFocus = remember { FocusRequester() }

    LaunchedEffect(focusRequest) {
        val target = focusRequest?.target
        if (target is FocusTarget.Settings) {
            val key = target.key
            if (key == "change-connection") {
                requestFocusWhenReady(changeFocus)
            } else if (key != null && key.startsWith("accent:")) {
                val option = AccentOption.entries.firstOrNull { "accent:${it.name}" == key }
                if (option != null) requestFocusWhenReady(optionRequesters[option])
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 2.dp)
    ) {
        Text(
            text = "Ajustes",
            color = AppText,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "Color de acento",
            color = AppTextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 16.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AccentOption.entries.forEach { option ->
                val selected = option == accent
                val key = "accent:${option.name}"
                TvFocusCard(
                    onClick = { onAccentChange(option) },
                    modifier = Modifier
                        .weight(1f)
                        .height(74.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    focusRequester = optionRequesters.getValue(option),
                    onFocused = { onFocusKey(key) }
                ) { focused ->
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(option.color)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) AppText else AppLine,
                                    shape = CircleShape
                                )
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.label,
                                color = AppText,
                                fontSize = 14.sp,
                                fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                            if (selected) {
                                Text(
                                    text = "Elegido",
                                    color = LocalAccent.current,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        TvButton(
            text = "Actualizar biblioteca",
            onClick = onRefreshLibrary,
            modifier = Modifier.padding(top = 16.dp)
        )

        Text(
            text = "Conexión",
            color = AppTextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 20.dp)
        )

        TvFocusCard(
            onClick = onChangeConnection,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(64.dp),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            focusRequester = changeFocus,
            onFocused = { onFocusKey("change-connection") }
        ) { focused ->
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PC ${config.host}:${config.port}",
                        color = AppText,
                        fontSize = 15.sp,
                        fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = "Cambiar dirección, puerto o token",
                        color = AppTextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
                Text(
                    text = "Cambiar conexión",
                    color = LocalAccent.current,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}
