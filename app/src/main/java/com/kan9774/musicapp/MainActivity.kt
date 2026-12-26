package com.kan9774.musicapp

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.focus.requestFocusToDpadMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isTv = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        setContent {
            MaterialTheme {
                HelloScreen(isTv = isTv)
            }
        }
    }
}

private val NearBlack = Color(0xFF0A0A0A)
private val UnfocusedContainer = Color(0xFF1F1F1F)
private val FocusedContainer = Color(0xFF4FC3F7)
private val FocusedBorder = Color(0xFFFFFFFF)

@androidx.compose.runtime.Composable
fun HelloScreen(isTv: Boolean) {
    var pressCount by remember { mutableIntStateOf(0) }
    val focusRequester = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(if (isFocused) 1.12f else 1f, label = "focusScale")

    // Put D-pad focus on the button as soon as the screen appears (TV remotes).
    LaunchedEffect(Unit) {
        focusRequester.requestFocusToDpadMode()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Music-App",
            color = Color.White,
            fontSize = 40.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Text(
            text = if (isTv) "Corriendo en TV" else "Corriendo en celular",
            color = Color(0xFFBDBDBD),
            fontSize = 20.sp,
            modifier = Modifier.padding(top = 12.dp, bottom = 32.dp),
            textAlign = TextAlign.Center
        )

        Button(
            onClick = { pressCount++ },
            modifier = Modifier
                .focusRequester(focusRequester)
                .onFocusEvent { focusEvent -> isFocused = focusEvent.isFocused }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin.Center
                }
                .border(
                    width = if (isFocused) 3.dp else 0.dp,
                    color = if (isFocused) FocusedBorder else Color.Transparent,
                    shape = RoundedCornerShape(12.dp)
                ),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isFocused) FocusedContainer else UnfocusedContainer,
                contentColor = if (isFocused) Color.Black else Color.White
            )
        ) {
            Text(
                text = "Pulsaciones: $pressCount",
                fontSize = 22.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}
