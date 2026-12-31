package com.nxc.zooz.gui.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.nxc.zooz.core.theme.ZoozBrandFont
import com.nxc.zooz.gui.data.settings.GuiConfigStore
import com.nxc.zooz.gui.domain.model.DesktopEnvironment
import com.nxc.zooz.gui.domain.model.DesktopProfileMode
import com.nxc.zooz.gui.domain.model.GuiContainerConfig

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuiLauncherSheet(
    containerName: String,
    installedDesktops: List<DesktopEnvironment>,
    onInstallNew: () -> Unit,
    onLaunch: (DesktopEnvironment) -> Unit,
    onDismiss: () -> Unit,
    containerId: String? = null
) {
    var selectedDe by remember(installedDesktops) {
        mutableStateOf(installedDesktops.firstOrNull() ?: DesktopEnvironment.XFCE4)
    }
    val context = LocalContext.current
    val configStore = remember(context) { GuiConfigStore(context) }
    val config = remember(containerId) {
        containerId?.let { configStore.loadConfig(it) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141A24),
        contentColor = Color(0xFFF8F8F2),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.24f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF07131A))
                        .border(BorderStroke(1.dp, Color(0xFF22D3EE).copy(alpha = 0.3f)), RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DesktopWindows,
                        contentDescription = null,
                        tint = Color(0xFF22D3EE),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "Desktop Environment",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = ZoozBrandFont,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE6EDF3)
                        )
                    )
                    Text(
                        text = containerName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF8B98A9)
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            if (installedDesktops.isEmpty()) {
                // Card for empty state
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.04f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF22D3EE).copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DesktopWindows,
                                contentDescription = null,
                                tint = Color(0xFF22D3EE),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Text(
                            text = "Belum ada Desktop Environment terpasang",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = ZoozBrandFont,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE6EDF3)
                            )
                        )
                        Text(
                            text = "Pilih lingkungan desktop ringan untuk tampilan GUI.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF8B98A9)
                        )
                    }
                }

                Button(
                    onClick = onInstallNew,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF22D3EE),
                        contentColor = Color(0xFF0F172A)
                    )
                ) {
                    Text(
                        text = "Pasang Desktop Environment",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = ZoozBrandFont,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            } else {
                Text(
                    text = "Pilih Desktop Terpasang:",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = ZoozBrandFont,
                        color = Color(0xFF22D3EE)
                    )
                )

                installedDesktops.forEach { de ->
                    val isSelected = de == selectedDe
                    Surface(
                        onClick = { selectedDe = de },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) Color(0xFF22D3EE).copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f),
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) Color(0xFF22D3EE).copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .background(Color(0xFF22D3EE), shape = RoundedCornerShape(2.dp))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = de.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = ZoozBrandFont,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) Color(0xFFF1F5F9) else Color(0xFFE6EDF3)
                                    )
                                )
                                Text(
                                    text = de.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF8B98A9)
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color(0xFF22D3EE),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                TextButton(onClick = onInstallNew) {
                    Text(
                        text = "+ Pasang Desktop Lain",
                        color = Color(0xFF22D3EE),
                        fontFamily = ZoozBrandFont,
                        fontWeight = FontWeight.Medium
                    )
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                val effectiveConfig = config ?: GuiContainerConfig(containerId = containerId ?: "")
                val profileLabel = effectiveConfig.desktopProfileMode.label
                val resName = effectiveConfig.resolution.name
                val orientationLabel = effectiveConfig.desktopOrientation.label
                val dpiLabel = effectiveConfig.cursorDpi.label

                val audioStatus = if (effectiveConfig.soundEnabled) "Audio ON" else "Audio OFF"
                val clipStatus = if (effectiveConfig.clipboardSync) "Clipboard ON" else "Clipboard OFF"
                val scrollStatus = if (effectiveConfig.naturalScroll) "Natural Scroll ON" else "Natural Scroll OFF"
                val row2Text = if (effectiveConfig.desktopProfileMode == DesktopProfileMode.GAME_2D) {
                    val fpsLockStatus = if (effectiveConfig.gamePointerCapture) "ON" else "OFF"
                    "$audioStatus · $clipStatus · $scrollStatus · FPS Lock $fpsLockStatus"
                } else {
                    "$audioStatus · $clipStatus · $scrollStatus"
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0D121B))
                        .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Pengaturan aktif",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontFamily = ZoozBrandFont,
                                color = Color(0xFF8B98A9)
                            )
                        )
                        Text(
                            text = "$profileLabel · $resName · $orientationLabel · $dpiLabel DPI",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                color = Color(0xFFCBD5E1)
                            )
                        )
                        Text(
                            text = row2Text,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 10.sp,
                                color = Color(0xFF8B98A9)
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = {
                        onLaunch(selectedDe)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF22D3EE),
                        contentColor = Color(0xFF0F172A)
                    )
                ) {
                    Text(
                        text = "Jalankan Desktop",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = ZoozBrandFont,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}
