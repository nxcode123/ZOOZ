package com.nxc.zooz.gui.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nxc.zooz.core.theme.ZoozBrandFont
import com.nxc.zooz.gui.data.settings.GuiConfigStore
import com.nxc.zooz.gui.domain.model.CursorDpiPreset
import com.nxc.zooz.gui.domain.model.DesktopOrientation
import com.nxc.zooz.gui.domain.model.DesktopProfileMode
import com.nxc.zooz.gui.domain.model.GuiResolution
import com.nxc.zooz.gui.domain.model.checkGaming3dCompatibility
import java.io.File
import java.util.Locale

@Composable
fun GuiSettingsSection(
    configStore: GuiConfigStore,
    containerId: String,
    modifier: Modifier = Modifier
) {
    var config by remember(containerId) { mutableStateOf(configStore.loadConfig(containerId)) }
    val context = LocalContext.current
    val rootfsDir = remember(containerId) {
        containerId.let { cid ->
            val f = File(context.filesDir, "containers/$cid/rootfs")
            if (f.exists()) f else File(context.filesDir, "rootfs_$cid")
        }
    }
    val gaming3dCompat = remember(rootfsDir) {
        checkGaming3dCompatibility(rootfsDir)
    }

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
                text = "Konfigurasi Desktop",
                style = MaterialTheme.typography.titleMedium,
                fontFamily = ZoozBrandFont,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF22D3EE),
                modifier = Modifier.padding(top = 8.dp)
            )

            // Mode Desktop Section
            Text(
                text = "Mode Desktop",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                DesktopProfileMode.entries.forEach { mode ->
                    val isSelected = config.desktopProfileMode == mode
                    val isCompatible = if (mode == DesktopProfileMode.GAMING_3D) gaming3dCompat.isCompatible else true
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) mode.color.copy(alpha = 0.15f)
                                else Color.White.copy(alpha = 0.04f)
                            )
                            .border(
                                BorderStroke(
                                    1.dp,
                                    if (isSelected) mode.color.copy(alpha = 0.6f)
                                    else Color.White.copy(alpha = 0.08f)
                                ),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(enabled = isCompatible) {
                                config = config.copy(desktopProfileMode = mode)
                                configStore.saveConfig(config)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = ZoozBrandFont,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (!isCompatible) Color.Gray else if (isSelected) mode.color else Color(0xFFC5CEE0)
                                )
                            )
                            if (mode.badge != null) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(mode.color.copy(alpha = 0.2f))
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = mode.badge,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = mode.color
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (config.desktopProfileMode == DesktopProfileMode.GAMING_3D) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = if (gaming3dCompat.isCompatible)
                            "Segera hadir: VirGL / Turnip+Zink & Box64+Wine untuk container ARM64 glibc."
                        else
                            gaming3dCompat.message,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (gaming3dCompat.isCompatible) Color(0xFF818CF8) else Color(0xFFEF4444)
                        )
                    )
                    Text(
                        text = "• Mendukung: Ubuntu, Debian, Kali, Arch, Fedora, Rocky Linux (khusus HP arm64-v8a).",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 10.sp,
                            color = Color(0xFF10B981).copy(alpha = 0.85f)
                        )
                    )
                    Text(
                        text = "• Tidak mendukung: Alpine Linux (musl) dan perangkat 32-bit (armeabi-v7a).",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 10.sp,
                            color = Color(0xFF8B98A9)
                        )
                    )
                }
            } else {
                val summaryText = when (config.desktopProfileMode) {
                    DesktopProfileMode.STANDARD -> "Hemat daya & adaptif (60 FPS aktif / 20 FPS idle)."
                    DesktopProfileMode.GAME_2D -> "Lock 60 FPS konstan untuk game 2D/retro & emulator ringan."
                    else -> ""
                }
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        color = Color(0xFF8B98A9)
                    )
                )
            }

            if (config.desktopProfileMode == DesktopProfileMode.GAME_2D) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Kunci Kursor Mouse Eksternal (FPS)",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = ZoozBrandFont,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            )
                        )
                        Text(
                            text = "Pointer Capture untuk game 2D/FPS (Esc untuk keluar)",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                color = Color(0xFF8B98A9)
                            )
                        )
                    }
                    Switch(
                        checked = config.gamePointerCapture,
                        onCheckedChange = { checked ->
                            config = config.copy(gamePointerCapture = checked)
                            configStore.saveConfig(config)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF10B981),
                            checkedTrackColor = Color(0xFF10B981).copy(alpha = 0.3f)
                        )
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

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

            // 4. Sensitivitas Trackpad (DPI Preset 4 mode)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Sensitivitas Trackpad", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                Text(
                    text = "${config.cursorDpi.label} DPI • ${String.format(Locale.US, "%.1fx", config.cursorDpi.multiplier)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8B98A9)
                )
            }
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
                            config = config.copy(
                                cursorDpi = dpi,
                                trackpadSensitivity = dpi.multiplier
                            )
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
                        label = { Text(dpi.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) }
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

            // 5. Orientasi Layar Desktop
            Text(text = "Orientasi Layar Desktop", style = MaterialTheme.typography.bodyMedium, color = Color.White)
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
                            config = config.copy(desktopOrientation = orientation)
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
                        label = { Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) }
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

            // 6. Natural Scroll Touchpad
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(text = "Natural Scroll Touchpad", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Text(text = "Geser 2 jari ke atas untuk menggulir halaman ke bawah", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8B98A9))
                }
                Switch(
                    checked = config.naturalScroll,
                    onCheckedChange = {
                        config = config.copy(naturalScroll = it)
                        configStore.saveConfig(config)
                    }
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

            // 6b. Panduan Gestur Touchpad
            var showTouchpadGuide by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showTouchpadGuide = true }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TouchApp,
                        contentDescription = null,
                        tint = Color(0xFF22D3EE),
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(text = "Panduan Gestur Touchpad", style = MaterialTheme.typography.bodyMedium, color = Color.White, fontWeight = FontWeight.Medium)
                        Text(text = "Ringkasan gestur 1, 2, & 3 jari pada viewer", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8B98A9))
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Buka Panduan",
                    tint = Color(0xFF8B98A9),
                    modifier = Modifier.size(20.dp)
                )
            }

            if (showTouchpadGuide) {
                Dialog(onDismissRequest = { showTouchpadGuide = false }) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF141A24),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.TouchApp,
                                    contentDescription = null,
                                    tint = Color(0xFF22D3EE),
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Panduan Gestur Touchpad",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = ZoozBrandFont,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }

                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TouchpadGestureItem(
                                    fingers = "1 Jari",
                                    description = "• Geser: Menggerakkan kursor\n• Tap: Klik kiri\n• Tap sudut kiri bawah: Tampilkan / sembunyikan keyboard virtual\n• Tap sudut kanan bawah: Klik kanan\n• Double tap: Buka / Enter\n• Double tap & geser: Drag / pilih teks"
                                )
                                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                                TouchpadGestureItem(
                                    fingers = "2 Jari",
                                    description = "• Tap: Klik kanan\n• Geser atas/bawah & kiri/kanan: Scroll halaman\n• Jepit / regangkan: Zoom kanvas (1x–4x)"
                                )
                                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                                TouchpadGestureItem(
                                    fingers = "3 Jari",
                                    description = "• Geser atas: Task View / Alt+Tab\n• Geser bawah: Tampilkan desktop\n• Geser kiri/kanan: Pindah jendela aktif\n• Tap: Pencarian / App Finder"
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { showTouchpadGuide = false }) {
                                    Text("Mengerti", color = Color(0xFF22D3EE), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

            // 7. Forwarding Audio PulseAudio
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

            // 8. Sinkronisasi Clipboard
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

@Composable
private fun TouchpadGestureItem(fingers: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            color = Color(0xFF0C131D),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f))
        ) {
            Text(
                text = fingers,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF22D3EE),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFC5CEE0)
        )
    }
}
