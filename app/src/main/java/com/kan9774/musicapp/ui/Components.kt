package com.kan9774.musicapp.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Reintenta pedir foco hasta que el nodo esté medido y adjunto al árbol. */
suspend fun requestFocusWhenReady(requester: FocusRequester?) {
    if (requester == null) return
    repeat(12) {
        val ok = runCatching { requester.requestFocus() }.getOrDefault(false)
        if (ok) return
        delay(32)
    }
}

/**
 * Tarjeta enfocable con el estilo común de la app: borde fino blanco al 15%,
 * esquinas redondeadas y, con foco, borde de 2dp del color de acento y fondo más claro.
 */
@Composable
fun TvFocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {},
    content: @Composable BoxScope.(focused: Boolean) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val accent = LocalAccent.current
    val scale by animateFloatAsState(if (focused) 1.015f else 1f, label = "cardScale")
    var cardModifier = modifier
        .onFocusChanged { state ->
            focused = state.isFocused
            if (state.isFocused) onFocused()
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin.Center
        }
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .clip(shape)
        .background(if (focused) AppSurfaceFocused else AppSurface)
        .border(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) accent else AppLine,
            shape = shape
        )
        .clickable(enabled = enabled, onClick = onClick)
        .padding(contentPadding)
    Box(modifier = cardModifier) {
        content(focused)
    }
}

/** Botón redondo con ícono para controles del reproductor y navegación. */
@Composable
fun TvIconButton(
    icon: TvIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    accent: Boolean = false,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {},
    outerBorder: Boolean = true
) {
    var focused by remember { mutableStateOf(false) }
    val accentColor = LocalAccent.current
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "iconBtnScale")
    val background = when {
        accent && focused -> lerp(accentColor, Color.White, 0.18f)
        accent -> accentColor
        focused -> AppSurfaceFocused
        else -> AppSurface
    }
    val tint = when {
        !enabled -> AppTextSecondary.copy(alpha = 0.45f)
        accent -> AppOnAccent
        else -> AppText
    }
    var buttonModifier = modifier
        .onFocusChanged { state ->
            focused = state.isFocused
            if (state.isFocused) onFocused()
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin.Center
        }
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .size(size)
        .clip(CircleShape)
        .background(background)
        .border(
            width = if (focused) 2.dp else if (outerBorder) 1.dp else 0.dp,
            color = when {
                focused -> accentColor
                outerBorder -> AppLine
                else -> Color.Transparent
            },
            shape = CircleShape
        )
        .clickable(enabled = enabled, onClick = onClick)
    Box(modifier = buttonModifier, contentAlignment = Alignment.Center) {
        TvIconView(
            icon = icon,
            tint = tint,
            modifier = Modifier.size(size * 0.46f)
        )
    }
}

@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    focusRequester: FocusRequester? = null
) {
    var focused by remember { mutableStateOf(false) }
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(12.dp)
    var buttonModifier = modifier
        .onFocusChanged { focused = it.isFocused }
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .clip(shape)
        .background(if (focused) AppSurfaceFocused else AppSurface)
        .border(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) accent else AppLine,
            shape = shape
        )
        .clickable(enabled = enabled, onClick = onClick)
        .padding(
            PaddingValues(
                horizontal = if (compact) 14.dp else 18.dp,
                vertical = if (compact) 8.dp else 10.dp
            )
        )
    Box(modifier = buttonModifier, contentAlignment = Alignment.Center) {
        Text(
            text = text,
            color = if (enabled) AppText else AppTextSecondary.copy(alpha = 0.5f),
            fontSize = if (compact) 14.sp else 16.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: () -> Unit = {},
    focusRequester: FocusRequester? = null
) {
    var focused by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val accent = LocalAccent.current
    val scale by animateFloatAsState(if (focused) 1.02f else 1f, label = "fieldScale")

    var fieldModifier = modifier
        .fillMaxWidth()
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin.Center
        }
        .onFocusChanged { focused = it.isFocused }
        .onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) {
                val key = event.key
                if (key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter) {
                    keyboardController?.show()
                }
            }
            false
        }
    if (focusRequester != null) {
        fieldModifier = fieldModifier.focusRequester(focusRequester)
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = fieldModifier,
        enabled = enabled,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onNext = { onImeAction() },
            onDone = { onImeAction() },
            onGo = { onImeAction() },
            onSend = { onImeAction() }
        ),
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = AppText,
            unfocusedTextColor = AppText,
            disabledTextColor = AppTextSecondary,
            focusedContainerColor = AppSurfaceFocused,
            unfocusedContainerColor = AppSurface,
            disabledContainerColor = AppSurface,
            focusedBorderColor = accent,
            unfocusedBorderColor = AppLine,
            disabledBorderColor = AppLine,
            focusedLabelColor = accent,
            unfocusedLabelColor = AppTextSecondary,
            cursorColor = accent
        )
    )
}

@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(AppErrorContainer)
            .border(1.dp, AppError.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(12.dp)
    ) {
        Text(
            text = message,
            color = AppError,
            fontSize = 15.sp,
            textAlign = TextAlign.Center
        )
    }
}
