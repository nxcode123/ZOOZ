package com.nxc.zooz.gui.ui.components

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nxc.zooz.core.components.ConsoleLogViewer
import com.nxc.zooz.core.components.ZoozConfirmDialog
import com.nxc.zooz.gui.data.environment.GuiInstallProgress
import com.nxc.zooz.gui.domain.model.DesktopEnvironment

@Composable
fun GuiInstallDialog(
    desktopEnvironment: DesktopEnvironment,
    progress: GuiInstallProgress,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onLaunch: () -> Unit
) {
    var showCancelConfirm by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    val animatedProgress by animateFloatAsState(
        targetValue = progress.percent / 100f,
        label = "installProgress"
    )

    Dialog(
        onDismissRequest = {
            if (progress.isFinished) {
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = progress.isFinished,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.925f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header & Percentage Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Memasang ${desktopEnvironment.label}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = desktopEnvironment.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${progress.percent}%",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                // LinearProgressIndicator with animateFloatAsState
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                    )
                    Text(
                        text = progress.stageLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Live Log Viewer (fixed height 220.dp, using ConsoleLogViewer)
                ConsoleLogViewer(
                    lines = progress.logList,
                    modifier = Modifier.fillMaxWidth(),
                    expand = false,
                    maxHeight = 220.dp
                )

                // Error message banner if any
                if (progress.errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = progress.errorMessage,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!progress.isFinished) {
                        OutlinedButton(
                            onClick = { showCancelConfirm = true }
                        ) {
                            Text("Batal")
                        }
                    } else if (progress.errorMessage != null) {
                        OutlinedButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(progress.logList.joinToString("\n")))
                                Toast.makeText(context, "Log disalin ke clipboard", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Salin Log")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onDismiss
                        ) {
                            Text("Tutup")
                        }
                    } else {
                        Button(
                            onClick = onLaunch,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Jalankan Desktop", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showCancelConfirm) {
        ZoozConfirmDialog(
            title = "Batalkan Instalasi?",
            message = "Proses pemasangan akan dihentikan. Paket yang belum selesai mungkin rusak.",
            confirmLabel = "Ya, Batalkan",
            cancelLabel = "Lanjutkan",
            isDestructive = true,
            onConfirm = {
                showCancelConfirm = false
                onCancel()
                onDismiss()
            },
            onDismiss = { showCancelConfirm = false }
        )
    }
}
