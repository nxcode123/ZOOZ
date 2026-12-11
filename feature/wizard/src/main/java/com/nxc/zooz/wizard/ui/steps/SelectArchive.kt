package com.nxc.zooz.wizard.ui.steps

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nxc.zooz.feature.wizard.R
import com.nxc.zooz.container.model.ArchiveInspectionReport
import com.nxc.zooz.core.components.BadgeSeverity
import com.nxc.zooz.core.components.ConsoleLogViewer
import com.nxc.zooz.core.components.StatusBadge
import java.util.Locale

@Composable
fun Step2SelectArchive(
    selectedUri: Uri?,
    report: ArchiveInspectionReport?,
    isInspecting: Boolean,
    expectedSha256: String,
    onPickArchive: () -> Unit,
    onSha256Changed: (String) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    inspectFraction: Float = 0f,
    inspectStatusMessage: String = "",
    inspectLogs: List<String> = emptyList()
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isInspecting) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = inspectStatusMessage.ifBlank { "Memeriksa arsip..." },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${(inspectFraction * 100).toInt()}%",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { inspectFraction },
                    modifier = Modifier.fillMaxWidth()
                )
                ConsoleLogViewer(
                    lines = inspectLogs,
                    modifier = Modifier.fillMaxWidth(),
                    expand = false,
                    maxHeight = 160.dp
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Arsip Rootfs Linux (.tar.gz / .tar.xz / .tar.bz2 / .tar)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = selectedUri?.toString() ?: "Belum ada file arsip yang dipilih.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onPickArchive,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Pilih File Rootfs")
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = expectedSha256,
                    onValueChange = onSha256Changed,
                    label = { Text("SHA-256 Opsional") },
                    placeholder = { Text("Tempel hash SHA-256 untuk verifikasi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (report != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = report.fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusBadge(
                                    label = if (report.isValid) "Valid" else "Perlu Cek",
                                    severity = if (report.isValid) BadgeSeverity.SUCCESS else BadgeSeverity.WARNING
                                )
                            }

                            val sizeMb = report.sizeBytes / (1024.0 * 1024.0)
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Format: %s • Ukuran: %.1f MB • Entri: %d",
                                    report.archiveFormat,
                                    sizeMb,
                                    report.entryCount
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "Arsitektur ELF: ${report.detectedArch ?: "Tidak terdeteksi"} (Perangkat: ${report.deviceAbi})",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "Struktur: ${if (report.hasTopLevelWrapper) "Folder wrapper (${report.topLevelEntryName})" else "Langsung rootfs"}",
                                style = MaterialTheme.typography.bodySmall
                            )

                            if (report.sha256Matched != null) {
                                val isMatched = report.sha256Matched == true
                                Text(
                                    text = "SHA-256: ${if (isMatched) "Cocok" else "Tidak cocok"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isMatched) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                )
                            }

                            report.warnings.forEach { warn ->
                                Text(
                                    text = "• $warn",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectedUri == null || report?.isValid != true) {
            Text(
                text = when {
                    selectedUri == null -> "Silakan pilih file arsip rootfs (.tar.gz / .tar.xz / .tar.bz2) terlebih dahulu."
                    isInspecting -> "Sedang memeriksa arsip..."
                    report != null && !report.isValid -> "Arsip tidak valid atau tidak kompatibel dengan arsitektur perangkat."
                    else -> ""
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.action_back))
            }
            Button(
                onClick = onNext,
                enabled = report?.isValid == true && !isInspecting,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.action_next))
            }
        }
    }
}
