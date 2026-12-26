package com.kan9774.musicapp.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ApiFailure
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.LocalApiClient
import com.kan9774.musicapp.connect.ConnectionHttpServer
import com.kan9774.musicapp.connect.LocalLan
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

    val latestOnConnected by rememberUpdatedState(onConnected)
    var connectUrl by remember { mutableStateOf<String?>(null) }
    var serverNotice by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val mainHandler = Handler(Looper.getMainLooper())
        var serverPort = 0
        val ip = LocalLan.localIpv4Address()
        val hostAddress = ip?.hostAddress.orEmpty()
        val server = if (ip == null) {
            serverNotice = "No se encontró una red local. Podés cargar la conexión manualmente."
            null
        } else {
            ConnectionHttpServer(
                bindAddress = ip,
                verify = { config ->
                    try {
                        LocalApiClient(config).verifyConnection()
                        null
                    } catch (e: ApiFailure) {
                        e.message
                    } catch (_: Exception) {
                        ApiFailure.unreachable().message
                    }
                },
                onConnected = { config ->
                    mainHandler.post { latestOnConnected(config) }
                },
                onCodeChanged = { newCode ->
                    mainHandler.post {
                        connectUrl = ConnectionHttpServer.connectUrl(hostAddress, serverPort, newCode)
                    }
                }
            )
        }
        if (server != null) {
            try {
                server.start()
                serverPort = server.localPort
                connectUrl = ConnectionHttpServer.connectUrl(hostAddress, serverPort, server.code)
            } catch (_: Exception) {
                serverNotice = "No se pudo abrir el servidor para el celular en esta red."
                server.stop()
            }
        }
        onDispose {
            server?.stop()
        }
    }

    val portFocus = remember { FocusRequester() }
    val tokenFocus = remember { FocusRequester() }
    val connectFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

    // Al entrar se enfoca el botón Conectar (no un campo de texto) para que el
    // teclado no se abra solo en la TV.
    LaunchedEffect(Unit) {
        runCatching { connectFocus.requestFocus() }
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .padding(horizontal = SIDE_MARGIN_DP.dp, vertical = VERTICAL_MARGIN_DP.dp)
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 1400.dp)
                .fillMaxSize()
                .align(Alignment.Center),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Conectar con la PC",
                    color = AppText,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Escaneá el QR con el celular para cargar dirección, puerto y token, o ingresalos manualmente a la derecha.",
                    color = AppTextSecondary,
                    fontSize = 14.sp
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Panel izquierdo: QR y URL siempre visibles.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .border(1.dp, AppLine, RoundedCornerShape(14.dp))
                        .background(AppSurface, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Cargar desde el celular",
                        color = AppText,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    val url = connectUrl
                    val notice = serverNotice
                    if (url != null) {
                        QrImage(url = url, sizeDp = 180)
                        Text(
                            text = "O abrí esta dirección en el celular:",
                            color = AppTextSecondary,
                            fontSize = 12.sp
                        )
                        Text(
                            text = url,
                            color = AppText,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "El código del QR sirve para un solo uso desde la red local.",
                            color = AppTextSecondary,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Text(
                            text = notice ?: "Abriendo el servidor para el celular…",
                            color = AppTextSecondary,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 24.dp)
                        )
                    }
                }

                // Panel derecho: carga manual.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .border(1.dp, AppLine, RoundedCornerShape(14.dp))
                        .background(AppSurface, RoundedCornerShape(14.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Carga manual",
                        color = AppText,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    TvTextField(
                        value = host,
                        onValueChange = { host = it; errorMessage = null },
                        label = "Dirección (IP o nombre de la PC)",
                        enabled = !connecting,
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Next,
                        onImeAction = { runCatching { portFocus.requestFocus() } }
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TvButton(
                            text = if (connecting) "Conectando…" else "Conectar",
                            onClick = { submit() },
                            enabled = !connecting,
                            modifier = Modifier.weight(1f),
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
        }
    }
}

@Composable
private fun QrImage(url: String, sizeDp: Int) {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        bitmap = withContext(Dispatchers.Default) {
            QrCodeRenderer.render(url, sizePx = 640)
        }
    }
    bitmap?.let { image ->
        Image(
            bitmap = image,
            contentDescription = "Código QR para cargar la conexión desde el celular",
            modifier = Modifier
                .size(sizeDp.dp)
                .background(Color.White, RoundedCornerShape(8.dp))
                .padding(6.dp),
            contentScale = ContentScale.Fit
        )
    } ?: Box(modifier = Modifier.size(sizeDp.dp))
}
