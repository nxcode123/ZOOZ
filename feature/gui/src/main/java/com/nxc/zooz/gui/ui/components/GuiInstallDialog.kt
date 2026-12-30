package com.nxc.zooz.gui.ui.components

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nxc.zooz.core.components.ConsoleLogViewer
import com.nxc.zooz.core.components.ZoozConfirmDialog
import com.nxc.zooz.core.theme.ZoozBrandFont
import com.nxc.zooz.gui.data.environment.GuiInstallProgress
import com.nxc.zooz.gui.domain.model.DesktopEnvironment

@Composable
fun GuiInstallDialog(
    containerName: String,
    onDismiss: () -> Unit,
    onConfirmInstall: (DesktopEnvironment) -> Unit
) {
    var selectedDe by remember { mutableStateOf(DesktopEnvironment.XFCE4) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.925f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF141A24),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Pilih Desktop",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = ZoozBrandFont,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE6EDF3)
                        )
                    )
                    Text(
                        text = "$containerName • Pilih lingkungan desktop yang ingin dipasang.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8B98A9)
                    )
                }

                // 4 Choices (XFCE4, LXQt, Openbox, MATE)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopEnvironment.entries.forEach { de ->
                        val isSelected = de == selectedDe
                        Surface(
                            onClick = { selectedDe = de },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) Color(0xFF22D3EE).copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) Color(0xFF22D3EE).copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .fillMaxHeight()
                                            .background(Color(0xFF22D3EE), shape = RoundedCornerShape(2.dp))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = de.label,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = ZoozBrandFont,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isSelected) Color(0xFFF1F5F9) else Color(0xFFE6EDF3)
                                            )
                                        )
                                        if (de == DesktopEnvironment.XFCE4) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFF22D3EE).copy(alpha = 0.15f)
                                            ) {
                                                Text(
                                                    text = "Rekomendasi",
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF22D3EE)
                                                    )
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = de.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF8B98A9)
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color(0xFF22D3EE),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF94A3B8))
                    ) {
                        Text("Batal")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirmInstall(selectedDe) },
                        modifier = Modifier.height(40.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF22D3EE),
                            contentColor = Color(0xFF0F172A)
                        )
                    ) {
                        Text(
                            text = "Pasang",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = ZoozBrandFont,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }
    }
}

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
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF141A24),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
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
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = ZoozBrandFont,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE6EDF3)
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = desktopEnvironment.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF8B98A9)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF22D3EE).copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, Color(0xFF22D3EE).copy(alpha = 0.3f))
                    ) {
                        Text(
                            text = "${progress.percent}%",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF22D3EE)
                        )
                    }
                }

                // Progress Bar & Status
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = Color(0xFF22D3EE),
                        trackColor = Color.White.copy(alpha = 0.08f)
                    )
                    Text(
                        text = progress.stageLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF22D3EE),
                        fontWeight = FontWeight.Medium
                    )
                }

                // Live Log Viewer with Dark Slate Glass background Color(0xFF0C1017)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0C1017))
                        .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)), RoundedCornerShape(10.dp))
                ) {
                    ConsoleLogViewer(
                        lines = progress.logList,
                        modifier = Modifier.fillMaxWidth(),
                        expand = false,
                        maxHeight = 200.dp
                    )
                }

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
                            onClick = { showCancelConfirm = true },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFFF43F5E).copy(alpha = 0.35f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF43F5E))
                        ) {
                            Text("Batal")
                        }
                    } else if (progress.errorMessage != null) {
                        OutlinedButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(progress.logList.joinToString("\n")))
                                Toast.makeText(context, "Log disalin ke clipboard", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF94A3B8))
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Salin Log")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF22D3EE),
                                contentColor = Color(0xFF0F172A)
                            )
                        ) {
                            Text("Tutup", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = onLaunch,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF22D3EE),
                                contentColor = Color(0xFF0F172A)
                            )
                        ) {
                            Text(
                                text = "Jalankan Desktop",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = ZoozBrandFont,
                                    fontWeight = FontWeight.Bold
                                )
                            )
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
