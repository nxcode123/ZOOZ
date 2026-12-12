package com.nxc.zooz.gui.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
        sheetState = sheetState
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
                style = MaterialTheme.typography.titleLarge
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
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = "Otomatis tampilkan keyboard saat mengetuk layar jika tidak memakai keyboard fisik",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.autoShowKeyboardOnTap,
                    onCheckedChange = { checked ->
                        onConfigChanged(config.copy(autoShowKeyboardOnTap = checked))
                    }
                )
            }

            HorizontalDivider()

            // 2. Sensitivitas Trackpad Slider
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sensitivitas Trackpad",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = String.format(Locale.US, "%.1fx", config.trackpadSensitivity),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Slider(
                    value = config.trackpadSensitivity,
                    onValueChange = { value ->
                        onConfigChanged(config.copy(trackpadSensitivity = value))
                    },
                    valueRange = 0.5f..2.5f,
                    steps = 19
                )
            }

            HorizontalDivider()

            // 3. Audio Desktop (PulseAudio) Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(
                        text = "Audio Desktop (PulseAudio)",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = "Aktifkan streaming audio dari container VNC",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
