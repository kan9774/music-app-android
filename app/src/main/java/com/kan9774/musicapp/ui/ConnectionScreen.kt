package com.kan9774.musicapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ApiFailure
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.LocalApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ConnectionScreen(
    initial: ConnectionConfig?,
    canCancel: Boolean,
    onCancel: () -> Unit,
    onConnected: (ConnectionConfig) -> Unit
) {
    var host by remember { mutableStateOf(initial?.host ?: "") }
    var portText by remember {
        mutableStateOf((initial?.port ?: ApiUrls.DEFAULT_PORT).toString())
    }
    var token by remember { mutableStateOf(initial?.token ?: "") }
    var showToken by remember { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val addressFocus = remember { FocusRequester() }
    val portFocus = remember { FocusRequester() }
    val tokenFocus = remember { FocusRequester() }
    val connectFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        runCatching { addressFocus.requestFocus() }
    }

    fun submit() {
        if (connecting) return
        errorMessage = null

        val normalizedHost = ApiUrls.normalizeHost(host)
        if (normalizedHost == null) {
            errorMessage = "Dirección inválida. Escribí solo la IP o el nombre de la PC, sin http:// ni rutas."
            return
        }
        val port = portText.trim().toIntOrNull()
        if (port == null || !ApiUrls.isValidPort(port)) {
            errorMessage = "Puerto inválido. Tiene que ser un número entre 1 y 65535 (por defecto 8787)."
            return
        }
        val trimmedToken = token.trim()
        if (trimmedToken.isEmpty()) {
            errorMessage = "Ingresá el token del servidor."
            return
        }

        val config = ConnectionConfig(host = normalizedHost, port = port, token = trimmedToken)
        connecting = true
        scope.launch {
            val failure = withContext(Dispatchers.IO) {
                try {
                    LocalApiClient(config).verifyConnection()
                    null
                } catch (e: ApiFailure) {
                    e
                } catch (_: Exception) {
                    ApiFailure.unreachable()
                }
            }
            connecting = false
            if (failure == null) {
                errorMessage = null
                onConnected(config)
            } else {
                errorMessage = failure.message
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NearBlack)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 40.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Conectar con la PC",
                color = Color.White,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Music-App usa el servidor de música de tu PC en la red local. Ingresá la dirección, el puerto y el token que muestra la PC.",
                color = MutedText,
                fontSize = 18.sp
            )

            TvTextField(
                value = host,
                onValueChange = { host = it; errorMessage = null },
                label = "Dirección (IP o nombre de la PC)",
                enabled = !connecting,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Next,
                onImeAction = { runCatching { portFocus.requestFocus() } },
                focusRequester = addressFocus
            )

            TvTextField(
                value = portText,
                onValueChange = { newValue ->
                    portText = newValue.filter { it.isDigit() }.take(5)
                    errorMessage = null
                },
                label = "Puerto (por defecto 8787)",
                enabled = !connecting,
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next,
                onImeAction = { runCatching { tokenFocus.requestFocus() } },
                focusRequester = portFocus
            )

            TvTextField(
                value = token,
                onValueChange = { token = it; errorMessage = null },
                label = "Token del servidor",
                enabled = !connecting,
                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                onImeAction = { submit() },
                focusRequester = tokenFocus
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                TvButton(
                    text = if (showToken) "Ocultar token" else "Mostrar token",
                    onClick = { showToken = !showToken },
                    enabled = !connecting,
                    compact = true
                )
            }

            errorMessage?.let { message ->
                ErrorBanner(message = message)
            }

            TvButton(
                text = if (connecting) "Conectando…" else "Conectar",
                onClick = { submit() },
                enabled = !connecting,
                modifier = Modifier.fillMaxWidth(),
                focusRequester = connectFocus
            )

            if (canCancel) {
                TvButton(
                    text = "Cancelar",
                    onClick = onCancel,
                    enabled = !connecting,
                    compact = true
                )
            }
        }
    }
}
