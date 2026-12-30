package com.diego.epicmusic.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import com.diego.epicmusic.domain.model.Track
import com.diego.epicmusic.ui.theme.BgSurfaceElevated
import com.diego.epicmusic.ui.theme.NeonCyan
import com.diego.epicmusic.ui.theme.NeonPink
import com.diego.epicmusic.ui.theme.TextPrimary
import com.diego.epicmusic.ui.theme.TextSecondary

@Composable
fun DeleteTrackDialog(
    track: Track,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurfaceElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Text(
                text = "Eliminar permanentemente",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "¿Seguro que deseas borrar \"${track.title}\" del dispositivo? Esta acción no se puede deshacer."
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = "Eliminar",
                    color = NeonPink,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancelar", color = NeonCyan)
            }
        }
    )
}
