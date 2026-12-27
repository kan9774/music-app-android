package com.kan9774.musicapp.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.R

/** Encabezado de la app: ícono + "Music-App", en el color de acento elegido. */
@Composable
fun AppHeader(modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Image(
            painter = painterResource(R.mipmap.ic_launcher),
            contentDescription = "Music-App",
            modifier = Modifier.size(32.dp)
        )
        Text(
            text = "Music-App",
            color = accent,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
