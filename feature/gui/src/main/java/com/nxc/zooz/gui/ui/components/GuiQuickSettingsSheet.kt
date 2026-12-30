package com.nxc.zooz.gui.ui.components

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
import com.nxc.zooz.gui.domain.model.CursorDpiPreset
import com.nxc.zooz.gui.domain.model.DesktopOrientation
import com.nxc.zooz.gui.domain.model.GuiContainerConfig
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuiQuickSettingsSheet(
    config: GuiContainerConfig,
    onConfigChanged: (GuiContainerConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF141A24),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = "Pengaturan Cepat VNC",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF22D3EE)
            )

            // 1. Tap 1x Buka Soft Keyboard Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(
                        text = "Tap 1x Buka Soft Keyboard",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                    Text(
                        text = "Otomatis tampilkan keyboard saat mengetuk layar jika tidak memakai keyboard fisik",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF8B98A9)
                    )
                }
                Switch(
                    checked = config.autoShowKeyboardOnTap,
                    onCheckedChange = { checked ->
                        onConfigChanged(config.copy(autoShowKeyboardOnTap = checked))
                    }
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

            // 2. Sensitivitas Trackpad (DPI Preset 4 mode)
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sensitivitas Trackpad",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                    Text(
                        text = "${config.cursorDpi.label} DPI • ${String.format(Locale.US, "%.1fx", config.cursorDpi.multiplier)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF8B98A9)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    CursorDpiPreset.entries.forEach { dpi ->
                        val selected = config.cursorDpi == dpi
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onConfigChanged(config.copy(cursorDpi = dpi, trackpadSensitivity = dpi.multiplier))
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
                            label = { Text(dpi.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) }
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

            // 3. Orientasi Layar Desktop
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Orientasi Layar Desktop",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DesktopOrientation.entries.forEach { orientation ->
                        val selected = config.desktopOrientation == orientation
                        val label = when (orientation) {
                            DesktopOrientation.AUTO -> "AUTO"
                            DesktopOrientation.PORTRAIT -> "Portrait"
                            DesktopOrientation.LANDSCAPE -> "Landscape"
                        }
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onConfigChanged(config.copy(desktopOrientation = orientation))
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
                            label = { Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) }
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

            // 4. Natural Scroll Touchpad
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(
                        text = "Natural Scroll Touchpad",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                    Text(
                        text = "Geser 2 jari ke atas untuk menggulir halaman ke bawah",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF8B98A9)
                    )
                }
                Switch(
                    checked = config.naturalScroll,
                    onCheckedChange = { checked ->
                        onConfigChanged(config.copy(naturalScroll = checked))
                    }
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

            // 5. Audio Desktop (PulseAudio) Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(
                        text = "Audio Desktop (PulseAudio)",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                    Text(
                        text = "Aktifkan streaming audio dari container VNC",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF8B98A9)
                    )
                }
                Switch(
                    checked = config.soundEnabled,
                    onCheckedChange = { checked ->
                        onConfigChanged(config.copy(soundEnabled = checked))
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
