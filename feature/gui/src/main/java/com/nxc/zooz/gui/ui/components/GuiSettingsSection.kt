package com.nxc.zooz.gui.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nxc.zooz.gui.data.settings.GuiConfigStore
import com.nxc.zooz.gui.domain.model.GuiResolution

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState

@Composable
fun GuiSettingsSection(
    configStore: GuiConfigStore,
    containerId: String,
    modifier: Modifier = Modifier
) {
    var config by remember { mutableStateOf(configStore.loadConfig(containerId)) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "Pengaturan GUI & Desktop", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

            Text(text = "Mode Resolusi Tampilan:", style = MaterialTheme.typography.bodyMedium)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                GuiResolution.entries.forEach { res ->
                    FilterChip(
                        selected = config.resolution == res,
                        onClick = {
                            config = config.copy(resolution = res)
                            configStore.saveConfig(config)
                        },
                        label = { Text(res.name) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Forwarding Audio (PulseAudio)", style = MaterialTheme.typography.bodyMedium)
                    Text(text = "Putar suara Linux via Android AudioTrack (PCM :4713)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = config.soundEnabled,
                    onCheckedChange = {
                        config = config.copy(soundEnabled = it)
                        configStore.saveConfig(config)
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Sinkronisasi Clipboard", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = config.clipboardSync,
                    onCheckedChange = {
                        config = config.copy(clipboardSync = it)
                        configStore.saveConfig(config)
                    }
                )
            }
        }
    }
}
