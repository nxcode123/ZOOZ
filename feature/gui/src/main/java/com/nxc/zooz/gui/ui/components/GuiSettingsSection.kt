package com.nxc.zooz.gui.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nxc.zooz.core.theme.ZoozBrandFont
import com.nxc.zooz.gui.data.settings.GuiConfigStore
import com.nxc.zooz.gui.domain.model.GuiDisplayMode
import com.nxc.zooz.gui.domain.model.GuiResolution
import java.util.Locale

@Composable
fun GuiSettingsSection(
    configStore: GuiConfigStore,
    containerId: String,
    modifier: Modifier = Modifier
) {
    var config by remember(containerId) { mutableStateOf(configStore.loadConfig(containerId)) }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Pengaturan Desktop & VNC",
                style = MaterialTheme.typography.titleMedium,
                fontFamily = ZoozBrandFont,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF22D3EE)
            )

            // 1. Mode Resolusi Tampilan
            Text(text = "Mode Resolusi Tampilan", style = MaterialTheme.typography.bodyMedium, color = Color.White)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                GuiResolution.entries.forEach { res ->
                    val selected = config.resolution == res
                    FilterChip(
                        selected = selected,
                        onClick = {
                            config = config.copy(resolution = res)
                            configStore.saveConfig(config)
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color(0xFF0C131D),
                            labelColor = Color(0xFF8B98A9),
                            selectedContainerColor = Color(0xFF0C2A33),
                            selectedLabelColor = Color(0xFF22D3EE)
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = Color.White.copy(alpha = 0.08f),
                            selectedBorderColor = Color(0xFF22D3EE).copy(alpha = 0.6f)
                        ),
                        label = { Text(res.name, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) }
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

            // 2. Mode Tampilan (Native / External)
            Text(text = "Mode Tampilan", style = MaterialTheme.typography.bodyMedium, color = Color.White)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                GuiDisplayMode.entries.forEach { mode ->
                    val selected = config.displayMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = {
                            config = config.copy(displayMode = mode)
                            configStore.saveConfig(config)
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color(0xFF0C131D),
                            labelColor = Color(0xFF8B98A9),
                            selectedContainerColor = Color(0xFF0C2A33),
                            selectedLabelColor = Color(0xFF22D3EE)
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = Color.White.copy(alpha = 0.08f),
                            selectedBorderColor = Color(0xFF22D3EE).copy(alpha = 0.6f)
                        ),
                        label = { Text(if (mode == GuiDisplayMode.NATIVE_VNC) "Native VNC" else "External VNC", fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) }
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

            // 3. Tap 1x Buka Soft Keyboard
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(text = "Tap 1x Buka Soft Keyboard", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Text(text = "Otomatis tampilkan keyboard saat mengetuk layar", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8B98A9))
                }
                Switch(
                    checked = config.autoShowKeyboardOnTap,
                    onCheckedChange = {
                        config = config.copy(autoShowKeyboardOnTap = it)
                        configStore.saveConfig(config)
                    }
                )
            }

            // 4. Sensitivitas Trackpad
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Sensitivitas Trackpad", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Text(
                        text = String.format(Locale.US, "%.1fx", config.trackpadSensitivity),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8B98A9)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Slider(
                    value = config.trackpadSensitivity,
                    onValueChange = {
                        config = config.copy(trackpadSensitivity = it)
                        configStore.saveConfig(config)
                    },
                    valueRange = 0.5f..2.5f,
                    steps = 19,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF22D3EE),
                        activeTrackColor = Color(0xFF22D3EE),
                        inactiveTrackColor = Color(0xFF1E293B)
                    )
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

            // 5. Forwarding Audio PulseAudio
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(text = "Forwarding Audio (PulseAudio)", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Text(text = "Putar suara Linux via Android AudioTrack (PCM :4713)", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8B98A9))
                }
                Switch(
                    checked = config.soundEnabled,
                    onCheckedChange = {
                        config = config.copy(soundEnabled = it)
                        configStore.saveConfig(config)
                    }
                )
            }

            // 6. Sinkronisasi Clipboard
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Sinkronisasi Clipboard", style = MaterialTheme.typography.bodyMedium, color = Color.White)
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
