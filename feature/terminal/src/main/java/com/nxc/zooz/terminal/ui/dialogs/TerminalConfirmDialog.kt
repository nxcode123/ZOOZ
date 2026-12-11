package com.nxc.zooz.terminal.ui.dialogs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.nxc.zooz.terminal.ui.screens.TerminalConfirmDialogState

@Composable
fun TerminalConfirmDialog(
    state: TerminalConfirmDialogState?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    if (state == null) return

    val (title, message) = when (state) {
        is TerminalConfirmDialogState.CloseSession ->
            Pair("Tutup Sesi '${state.sessionTitle}'?", "Proses aktif dalam sesi ini akan dihentikan.")
        is TerminalConfirmDialogState.ResetTerminal ->
            Pair("Reset Sesi Terminal?", "Buffer terminal akan dibersihkan dan sesi akan dimulai ulang.")
        is TerminalConfirmDialogState.ConfirmBack ->
            Pair("Keluar dari Terminal?", "Sesi Linux PRoot masih berjalan di latar belakang (dapat diakses kembali dari notification).")
        is TerminalConfirmDialogState.Custom ->
            Pair(state.title, state.message)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(text = title)
        },
        text = {
            Text(text = message)
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when (state) {
                        is TerminalConfirmDialogState.Custom -> state.onConfirm()
                        else -> onConfirm()
                    }
                    onDismiss()
                }
            ) {
                Text("Ya, Lanjutkan", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
