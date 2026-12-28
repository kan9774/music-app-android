package com.kan9774.musicapp.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.AccessClient
import com.kan9774.musicapp.api.AccessErrorKind
import com.kan9774.musicapp.api.AccessException
import com.kan9774.musicapp.api.AccessPollOutcome
import com.kan9774.musicapp.api.AccessStates
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.InviteLink
import com.kan9774.musicapp.api.InviteLinks
import com.kan9774.musicapp.data.PendingAccess
import com.kan9774.musicapp.data.PendingAccessStore
import com.kan9774.musicapp.ui.AppError
import com.kan9774.musicapp.ui.ErrorBanner
import com.kan9774.musicapp.ui.LocalAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Acceso de un celular por invitación: abre o pega el enlace, pide un nombre,
 * llama a `access/request` y consulta `access/claim` hasta que la PC apruebe.
 * La solicitud pendiente queda guardada para retomarla al reabrir la app.
 */
@Composable
fun MobileAccessScreen(
    initialLink: String?,
    pendingResume: PendingAccess?,
    canCancel: Boolean,
    onCancel: () -> Unit,
    onApproved: (ConnectionConfig, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current
    val latestOnApproved by rememberUpdatedState(onApproved)
    val client = remember { AccessClient() }

    var linkText by remember(initialLink) { mutableStateOf(initialLink.orEmpty()) }
    var deviceName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var waiting by remember(pendingResume?.requestId) { mutableStateOf(pendingResume) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var rejected by remember { mutableStateOf(false) }
    var alreadyClaimed by remember { mutableStateOf(false) }
    var lastLink by remember(pendingResume?.requestId) {
        mutableStateOf(
            pendingResume?.let {
                if (it.invitation.isNotBlank()) InviteLink(it.host, it.port, it.invitation) else null
            }
        )
    }
    var lastDeviceName by remember(pendingResume?.requestId) {
        mutableStateOf(pendingResume?.deviceName.orEmpty())
    }

    fun submitRequest(link: InviteLink, name: String) {
        if (busy) return
        busy = true
        error = null
        statusMessage = null
        rejected = false
        alreadyClaimed = false
        lastLink = link
        lastDeviceName = name
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    client.requestAccess(link, name)
                }
                val pending = PendingAccess(
                    host = link.host,
                    port = link.port,
                    requestId = result.requestId,
                    claimToken = result.claimToken,
                    deviceName = name,
                    invitation = link.code
                )
                PendingAccessStore.save(context, pending)
                waiting = pending
                statusMessage = result.message
            } catch (e: AccessException) {
                error = e.message ?: "No se pudo pedir acceso."
            } catch (_: Exception) {
                error = "No se pudo pedir acceso."
            } finally {
                busy = false
            }
        }
    }

    fun submitRawLink() {
        if (busy) return
        error = null
        val raw = linkText.trim()
        val name = deviceName.trim()
        if (raw.isEmpty()) {
            error = "Pegá el enlace de invitación o la dirección /invite de la PC."
            return
        }
        if (name.isEmpty()) {
            error = "Escribí un nombre para identificar este celular."
            return
        }
        val direct = InviteLinks.parse(raw)
        if (direct != null) {
            submitRequest(direct, name)
            return
        }
        busy = true
        scope.launch {
            try {
                val resolved = withContext(Dispatchers.IO) { client.resolveInvite(raw) }
                busy = false
                submitRequest(resolved, name)
            } catch (e: AccessException) {
                busy = false
                error = e.message
            } catch (_: Exception) {
                busy = false
                error = "No se pudo leer el enlace de invitación."
            }
        }
    }

    // Sondeo de access/claim mientras haya una solicitud pendiente.
    val pollKey = waiting?.let { "${it.requestId}|${it.claimToken}|${it.host}:${it.port}" }
    LaunchedEffect(pollKey) {
        val current = waiting ?: return@LaunchedEffect
        while (true) {
            try {
                val claim = withContext(Dispatchers.IO) {
                    client.claimAccess(
                        current.host,
                        current.port,
                        current.requestId,
                        current.claimToken
                    )
                }
                error = null
                when (val outcome = AccessStates.fromClaim(claim)) {
                    AccessPollOutcome.Pending -> {
                        statusMessage = "La PC todavía no respondió la solicitud."
                        delay(2_000)
                    }
                    AccessPollOutcome.Rejected -> {
                        PendingAccessStore.clear(context)
                        waiting = null
                        rejected = true
                        return@LaunchedEffect
                    }
                    AccessPollOutcome.AlreadyClaimed -> {
                        PendingAccessStore.clear(context)
                        waiting = null
                        alreadyClaimed = true
                        return@LaunchedEffect
                    }
                    is AccessPollOutcome.Approved -> {
                        PendingAccessStore.clear(context)
                        waiting = null
                        latestOnApproved(
                            ConnectionConfig(
                                host = current.host,
                                port = current.port,
                                token = outcome.token
                            ),
                            outcome.profileName
                        )
                        return@LaunchedEffect
                    }
                }
            } catch (e: AccessException) {
                if (e.kind == AccessErrorKind.UNREACHABLE || e.kind == AccessErrorKind.TIMEOUT) {
                    error = "No se pudo conectar con la PC. Reintentando…"
                    delay(3_000)
                } else {
                    PendingAccessStore.clear(context)
                    waiting = null
                    error = e.message
                    return@LaunchedEffect
                }
            } catch (_: Exception) {
                error = "No se pudo consultar la aprobación. Reintentando…"
                delay(3_000)
            }
        }
    }

    fun handleBack() {
        when {
            waiting != null -> {
                PendingAccessStore.clear(context)
                waiting = null
                error = null
                statusMessage = null
            }
            canCancel -> onCancel()
            else -> Unit
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (canCancel || waiting != null) {
            MobileBackButton(onClick = { handleBack() })
        }
        Text(
            text = "Vincular este celular",
            color = MobileText,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Abrí el enlace de invitación de la PC o pegalo acá. La PC tiene que aprobar este dispositivo.",
            color = MobileTextSecondary,
            fontSize = 14.sp
        )

        if (waiting != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MobileSurface)
                    .border(1.dp, MobileLine, RoundedCornerShape(14.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(color = accent)
                Text(
                    text = "Esperando aprobación",
                    color = MobileText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Aprobá «${waiting?.deviceName.orEmpty()}» en Ajustes → Perfiles y dispositivos de la PC (${waiting?.host}:${waiting?.port}).",
                    color = MobileTextSecondary,
                    fontSize = 13.sp
                )
                statusMessage?.let {
                    Text(text = it, color = MobileTextSecondary, fontSize = 12.sp)
                }
                error?.let { ErrorBanner(message = it) }
                MobileSecondaryButton(
                    text = "Cancelar espera",
                    onClick = { handleBack() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            OutlinedTextField(
                value = linkText,
                onValueChange = { linkText = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(text = "Enlace de invitación") },
                placeholder = {
                    Text(
                        text = "musicapp://invite?...  o  http://IP:8787/invite",
                        color = MobileTextSecondary,
                        fontSize = 13.sp
                    )
                },
                enabled = !busy,
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors
            )
            OutlinedTextField(
                value = deviceName,
                onValueChange = { deviceName = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(text = "Nombre del celular") },
                placeholder = { Text(text = "Ej. Celular de Ana", color = MobileTextSecondary) },
                enabled = !busy,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors
            )

            if (rejected) {
                ErrorBanner(message = "La PC rechazó la solicitud. Podés pedir acceso de nuevo.")
            }
            if (alreadyClaimed) {
                ErrorBanner(message = "Esta solicitud ya fue reclamada antes. Pedí acceso de nuevo para obtener otro token.")
            }
            error?.let { ErrorBanner(message = it) }

            if (rejected || alreadyClaimed) {
                val retryLink = lastLink
                val retryName = lastDeviceName
                MobilePrimaryButton(
                    text = "Pedir de nuevo",
                    onClick = {
                        if (retryLink != null && retryName.isNotBlank()) {
                            submitRequest(retryLink, retryName)
                        } else {
                            rejected = false
                            alreadyClaimed = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                MobilePrimaryButton(
                    text = if (busy) "Enviando…" else "Pedir acceso",
                    onClick = { submitRawLink() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (canCancel) {
                MobileSecondaryButton(
                    text = "Cancelar",
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}
