package com.nxc.zooz.wizard.ui.steps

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nxc.zooz.feature.wizard.R
import com.nxc.zooz.container.model.SystemAuditReport
import com.nxc.zooz.core.components.BadgeSeverity
import com.nxc.zooz.core.components.StatusBadge
import java.util.Locale

@Composable
fun Step1SystemCheck(
    report: SystemAuditReport?,
    isLoading: Boolean,
    onRefreshAudit: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestStoragePermissions: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Arsitektur & Perangkat",
                                style = MaterialTheme.typography.titleMedium
                            )
                            StatusBadge(
                                label = report?.deviceAbi ?: "Mengecek...",
                                severity = BadgeSeverity.INFO
                            )
                        }
                        Text(
                            text = "ABI Didukung: ${report?.supportedAbis?.joinToString(", ") ?: "-"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Android SDK: ${report?.androidSdkInt ?: "-"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            item {
                val hasStorage = report?.hasMinimumStorage == true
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ruang Penyimpanan Internal",
                                style = MaterialTheme.typography.titleMedium
                            )
                            StatusBadge(
                                label = if (hasStorage) "Cukup (>= 512 MB)" else "Kurang",
                                severity = if (hasStorage) BadgeSeverity.SUCCESS else BadgeSeverity.ERROR
                            )
                        }
                        val freeMb = (report?.internalFreeBytes ?: 0L) / (1024.0 * 1024.0)
                        val totalMb = (report?.internalTotalBytes ?: 0L) / (1024.0 * 1024.0)
                        Text(
                            text = String.format(
                                Locale.US,
                                "Tersedia %.1f MB dari %.1f MB",
                                freeMb,
                                totalMb
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            item {
                val hasCoreBinaries = report?.hasProotBinary == true && report.hasProotLoaderBinary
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
                                text = "Binary Native PRoot",
                                style = MaterialTheme.typography.titleMedium
                            )
                            StatusBadge(
                                label = if (hasCoreBinaries) "Siap" else "Tidak Lengkap",
                                severity = if (hasCoreBinaries) BadgeSeverity.SUCCESS else BadgeSeverity.ERROR
                            )
                        }
                        Text(
                            text = "libproot.so: ${if (report?.hasProotBinary == true) "Ada" else "Tidak ada"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "load-libproot.so: ${if (report?.hasProotLoaderBinary == true) "Ada" else "Tidak ada"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "libbusybox.so: ${if (report?.hasBusyboxBinary == true) "Ada" else "Opsional / Tidak ada"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Path: ${report?.nativeLibsDir ?: "-"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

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
                            text = "Izin Aplikasi",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Notifikasi Foreground Service",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (report?.hasNotificationPermission == true) {
                                StatusBadge("Diizinkan", BadgeSeverity.SUCCESS)
                            } else {
                                OutlinedButton(onClick = onRequestNotificationPermission) {
                                    Text("Izinkan")
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Akses Penyimpanan / Media",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (report?.hasStoragePermission == true) {
                                StatusBadge("Diizinkan", BadgeSeverity.SUCCESS)
                            } else {
                                OutlinedButton(onClick = onRequestStoragePermissions) {
                                    Text("Izinkan")
                                }
                            }
                        }
                    }
                }
            }

            if (!report?.notes.isNullOrEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Catatan Diagnostik",
                                style = MaterialTheme.typography.titleSmall
                            )
                            report?.notes.orEmpty().forEach { note ->
                                Text(
                                    text = "• $note",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        if (report == null || !report.isReadyForInstall) {
            Text(
                text = if (report == null) "Memeriksa sistem..." else "Persyaratan sistem belum terpenuhi (pastikan binary PRoot siap dan penyimpanan cukup).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onRefreshAudit,
                modifier = Modifier.weight(1f)
            ) {
                Text("Cek Ulang")
            }
            Button(
                onClick = onNext,
                enabled = report?.isReadyForInstall == true,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.action_next))
            }
        }
    }
}
