package com.kan9774.musicapp.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "buttonScale")
    val shape = RoundedCornerShape(12.dp)
    var buttonModifier = modifier
        .onFocusEvent { focused = it.isFocused }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin.Center
        }
        .border(
            width = if (focused) 3.dp else 0.dp,
            color = if (focused) FocusedBorder else Color.Transparent,
            shape = shape
        )
    if (focusRequester != null) {
        buttonModifier = buttonModifier.focusRequester(focusRequester)
    }

    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = buttonModifier,
        shape = shape,
        contentPadding = if (compact) {
            PaddingValues(horizontal = 14.dp, vertical = 6.dp)
        } else {
            PaddingValues(horizontal = 20.dp, vertical = 10.dp)
        },
        colors = ButtonDefaults.buttonColors(
            containerColor = if (focused) FocusedContainer else UnfocusedContainer,
            contentColor = if (focused) Color.Black else Color.White,
            disabledContainerColor = Color(0xFF161616),
            disabledContentColor = Color(0xFF777777)
        )
    ) {
        Text(
            text = text,
            fontSize = if (compact) 18.sp else 22.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal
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
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            disabledTextColor = Color(0xFF9E9E9E),
            focusedContainerColor = UnfocusedContainer,
            unfocusedContainerColor = UnfocusedContainer,
            disabledContainerColor = UnfocusedContainer,
            focusedBorderColor = FocusedBorder,
            unfocusedBorderColor = Color(0xFF6B6B6B),
            disabledBorderColor = Color(0xFF3A3A3A),
            focusedLabelColor = Color.White,
            unfocusedLabelColor = MutedText,
            cursorColor = Color.White
        )
    )
}

@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(ErrorContainer, RoundedCornerShape(10.dp))
            .border(1.dp, ErrorColor, RoundedCornerShape(10.dp))
            .padding(12.dp)
    ) {
        Text(
            text = message,
            color = ErrorColor,
            fontSize = 17.sp
        )
    }
}
