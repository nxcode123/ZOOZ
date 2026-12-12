package com.nxc.zooz.gui.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalContext
import com.nxc.zooz.gui.data.settings.GuiConfigStore
import com.nxc.zooz.gui.domain.model.DesktopEnvironment
import com.nxc.zooz.gui.domain.model.GuiDisplayMode
import com.nxc.zooz.gui.domain.model.GuiResolution

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuiLauncherSheet(
    containerName: String,
    installedDesktops: List<DesktopEnvironment>,
    onInstallNew: () -> Unit,
    onLaunch: (DesktopEnvironment, GuiDisplayMode) -> Unit,
    onDismiss: () -> Unit,
    containerId: String? = null
) {
    var selectedDe by remember(installedDesktops) {
        mutableStateOf(installedDesktops.firstOrNull() ?: DesktopEnvironment.XFCE4)
    }
    val context = LocalContext.current
    val configStore = remember(context) { GuiConfigStore(context) }
    var config by remember(containerId) {
        mutableStateOf(containerId?.let { configStore.loadConfig(it) })
    }
    var selectedMode by remember(config) {
        mutableStateOf(config?.displayMode ?: GuiDisplayMode.NATIVE_VNC)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(imageVector = Icons.Rounded.DesktopWindows, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(text = "Desktop Environment", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(text = containerName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            HorizontalDivider()

            if (installedDesktops.isEmpty()) {
                Text(text = "Belum ada Desktop Environment yang terpasang di kontainer ini.", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onInstallNew, modifier = Modifier.fillMaxWidth()) {
                    Text("Pasang Desktop Environment")
                }
            } else {
                Text(text = "Pilih Desktop Terpasang:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                installedDesktops.forEach { de ->
                    val isSelected = de == selectedDe
                    Surface(
                        onClick = { selectedDe = de },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = de.label, fontWeight = FontWeight.SemiBold)
                                Text(text = de.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (isSelected) {
                                Icon(imageVector = Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                TextButton(onClick = onInstallNew) {
                    Text("+ Pasang Desktop Lain")
                }

                HorizontalDivider()

                Text(text = "Mode Resolusi:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    GuiResolution.entries.forEach { res ->
                        FilterChip(
                            selected = config?.resolution == res,
                            onClick = {
                                config?.let { cur ->
                                    val updated = cur.copy(resolution = res)
                                    config = updated
                                    configStore.saveConfig(updated)
                                }
                            },
                            label = { Text(res.name) }
                        )
                    }
                }

                HorizontalDivider()

                Text(text = "Mode Tampilan:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                GuiDisplayMode.entries.forEach { mode ->
                    val isSelected = mode == selectedMode
                    Surface(
                        onClick = { selectedMode = mode },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = mode.label, fontWeight = FontWeight.SemiBold)
                                Text(text = mode.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (isSelected) {
                                Icon(imageVector = Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        config?.let { cur ->
                            val updated = cur.copy(displayMode = selectedMode)
                            config = updated
                            configStore.saveConfig(updated)
                        }
                        onLaunch(selectedDe, selectedMode)
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Jalankan Desktop", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
