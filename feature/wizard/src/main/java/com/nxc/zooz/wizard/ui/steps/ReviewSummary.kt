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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nxc.zooz.feature.wizard.R
import com.nxc.zooz.container.model.ArchiveInspectionReport
import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.SystemAuditReport
import com.nxc.zooz.container.model.UserAccountConfig

@Composable
fun Step4ReviewSummary(
    auditReport: SystemAuditReport?,
    archiveReport: ArchiveInspectionReport?,
    containerName: String,
    prootConfig: ProotConfig,
    userConfig: UserAccountConfig,
    expectedSha256: String,
    onBack: () -> Unit,
    onStartInstall: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Ringkasan Target & Arsip", style = MaterialTheme.typography.titleMedium)
                        Text("ABI Perangkat: ${auditReport?.deviceAbi ?: "-"}", style = MaterialTheme.typography.bodySmall)
                        Text("File Arsip: ${archiveReport?.fileName ?: "-"}", style = MaterialTheme.typography.bodySmall)
                        Text("Format / Arsitektur: ${archiveReport?.archiveFormat ?: "-"} / ${archiveReport?.detectedArch ?: "-"}" , style = MaterialTheme.typography.bodySmall)
                        if (expectedSha256.isNotBlank()) {
                            Text("SHA-256: ${expectedSha256.trim()}", style = MaterialTheme.typography.labelMedium)
                        }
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
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Ringkasan Konfigurasi", style = MaterialTheme.typography.titleMedium)
                        Text("Nama Container: ${containerName.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall)
                        Text("Shell Default: ${prootConfig.defaultShell}", style = MaterialTheme.typography.bodySmall)
                        Text("Hostname: ${prootConfig.hostname}", style = MaterialTheme.typography.bodySmall)
                        Text("DNS: ${prootConfig.dnsServers.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                        Text("User Aktif: ${userConfig.effectiveUser()} (Home: ${userConfig.effectiveHomeDir()})", style = MaterialTheme.typography.bodySmall)
                        Text("Mount /sdcard: ${if (prootConfig.mountSdcard) "Ya" else "Tidak"}", style = MaterialTheme.typography.bodySmall)
                        Text("Seccomp: ${if (prootConfig.useSeccomp) "Aktif" else "Nonaktif"}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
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
                onClick = onStartInstall,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.action_install_now))
            }
        }
    }
}
