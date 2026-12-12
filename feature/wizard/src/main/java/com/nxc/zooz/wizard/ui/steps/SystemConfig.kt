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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nxc.zooz.feature.wizard.R
import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.UserAccountConfig

@Composable
fun Step3SystemConfig(
    containerName: String,
    containerNameError: String?,
    usernameError: String?,
    prootConfig: ProotConfig,
    userConfig: UserAccountConfig,
    isConfigValid: Boolean,
    onContainerNameChanged: (String) -> Unit,
    onProotConfigChanged: (ProotConfig) -> Unit,
    onUserConfigChanged: (UserAccountConfig) -> Unit,
    onBack: () -> Unit,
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Identitas & Nama Container",
                            style = MaterialTheme.typography.titleMedium
                        )

                        OutlinedTextField(
                            value = containerName,
                            onValueChange = onContainerNameChanged,
                            label = { Text("Nama Container") },
                            isError = containerNameError != null,
                            supportingText = containerNameError?.let { err ->
                                {
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Lingkungan PRoot & Jaringan",
                            style = MaterialTheme.typography.titleMedium
                        )

                        OutlinedTextField(
                            value = prootConfig.hostname,
                            onValueChange = { onProotConfigChanged(prootConfig.copy(hostname = it)) },
                            label = { Text("Hostname") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = prootConfig.dnsServers.joinToString(", "),
                            onValueChange = { raw ->
                                val parsed = raw.split(",")
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                onProotConfigChanged(
                                    prootConfig.copy(
                                        dnsServers = parsed.ifEmpty { listOf("1.1.1.1", "8.8.8.8") }
                                    )
                                )
                            },
                            label = { Text("DNS Server (pisah koma)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = prootConfig.defaultShell,
                            onValueChange = { onProotConfigChanged(prootConfig.copy(defaultShell = it)) },
                            label = { Text("Shell Default") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        ConfigToggleRow(
                            title = "Mount /sdcard ke /mnt/sdcard",
                            checked = prootConfig.mountSdcard,
                            onCheckedChange = { onProotConfigChanged(prootConfig.copy(mountSdcard = it)) }
                        )

                        ConfigToggleRow(
                            title = "Mount /proc, /sys, /dev & /dev/shm",
                            checked = prootConfig.mountProcSysDev,
                            onCheckedChange = { onProotConfigChanged(prootConfig.copy(mountProcSysDev = it)) }
                        )

                        ConfigToggleRow(
                            title = "Aktifkan --link2symlink",
                            checked = prootConfig.link2Symlinks,
                            onCheckedChange = { onProotConfigChanged(prootConfig.copy(link2Symlinks = it)) }
                        )

                        ConfigToggleRow(
                            title = "Gunakan Seccomp (matikan bila kernel tidak mendukung)",
                            checked = prootConfig.useSeccomp,
                            onCheckedChange = { onProotConfigChanged(prootConfig.copy(useSeccomp = it)) }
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Akun Pengguna Linux",
                            style = MaterialTheme.typography.titleMedium
                        )

                        ConfigToggleRow(
                            title = "Login langsung sebagai root",
                            checked = userConfig.loginAsRoot,
                            onCheckedChange = { onUserConfigChanged(userConfig.copy(loginAsRoot = it)) }
                        )

                        if (!userConfig.loginAsRoot) {
                            OutlinedTextField(
                                value = userConfig.username,
                                onValueChange = { onUserConfigChanged(userConfig.copy(username = it)) },
                                label = { Text("Username Non-Root (POSIX)") },
                                isError = usernameError != null,
                                supportingText = usernameError?.let { err ->
                                    {
                                        Text(
                                            text = err,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        ConfigToggleRow(
                            title = "Buat user sudo (NOPASSWD)",
                            checked = userConfig.createSudoUser,
                            onCheckedChange = { onUserConfigChanged(userConfig.copy(createSudoUser = it)) }
                        )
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
                onClick = onNext,
                enabled = isConfigValid,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.action_next))
            }
        }
    }
}

@Composable
private fun ConfigToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
