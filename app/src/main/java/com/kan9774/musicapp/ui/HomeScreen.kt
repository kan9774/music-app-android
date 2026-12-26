package com.kan9774.musicapp.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp

@Composable
fun HomeScreen(
    focusRequest: FocusRequest?,
    onFocusKey: (String) -> Unit,
    onOpenCollection: (Any) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = "Inicio",
            color = AppTextSecondary,
            fontSize = 16.sp,
            modifier = Modifier
        )
    }
}
