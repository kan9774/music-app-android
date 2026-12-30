package com.kan9774.musicapp.overlay

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.kan9774.musicapp.ui.AppSurface
import com.kan9774.musicapp.ui.AppText
import com.kan9774.musicapp.ui.AppTextSecondary
import com.kan9774.musicapp.ui.LocalAccent

/** Explicación corta antes de pedir el permiso de mostrar sobre otras apps. */
@Composable
fun PillPermissionDialog(
    onAllow: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalAccent.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Píldora flotante", color = AppText) },
        text = {
            Text(
                "Para controlar la música desde otras apps, permití que Music-App se muestre sobre otras apps. Si no, la app sigue funcionando igual.",
                color = AppTextSecondary
            )
        },
        confirmButton = {
            TextButton(onClick = onAllow) {
                Text("Permitir", color = accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Ahora no", color = AppTextSecondary)
            }
        },
        containerColor = AppSurface
    )
}
