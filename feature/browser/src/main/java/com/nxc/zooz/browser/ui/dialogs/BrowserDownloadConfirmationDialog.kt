package com.nxc.zooz.browser.ui.dialogs

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nxc.zooz.browser.model.DownloadDestination
import com.nxc.zooz.browser.model.PendingDownload
import com.nxc.zooz.container.model.ProotContainer

@Composable
fun BrowserDownloadConfirmationDialog(
    pendingDownload: PendingDownload,
    containers: List<ProotContainer>,
    onConfirm: (DownloadDestination) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedDestination by remember {
        mutableStateOf<DownloadDestination>(
            if (containers.isNotEmpty()) {
                DownloadDestination.ProotContainerTarget(
                    containerId = containers.first().id,
                    containerName = containers.first().name,
                    rootfsPath = containers.first().rootfsPath
                )
            } else {
                DownloadDestination.HpStorage
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Konfirmasi Tujuan Unduhan", style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = pendingDownload.fileName,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (pendingDownload.contentLength > 0) {
                    val formattedSize = Formatter.formatShortFileSize(context, pendingDownload.contentLength)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Ukuran: $formattedSize",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Pilih lokasi penyimpanan:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedDestination = DownloadDestination.HpStorage }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            RadioButton(
                                selected = selectedDestination is DownloadDestination.HpStorage,
                                onClick = { selectedDestination = DownloadDestination.HpStorage }
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    "Penyimpanan HP (Downloads)",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                )
                                Text(
                                    "DownloadManager Sistem",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        containers.forEach { container ->
                            val target = DownloadDestination.ProotContainerTarget(
                                containerId = container.id,
                                containerName = container.name,
                                rootfsPath = container.rootfsPath
                            )
                            val isSelected = selectedDestination == target
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedDestination = target }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { selectedDestination = target }
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        "Container PRoot (${container.name} -> ~/Downloads)",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                    )
                                    Text(
                                        "Simpan ke rootfs/root/Downloads",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedDestination) }
            ) {
                Text("Unduh")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
