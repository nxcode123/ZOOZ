package com.nxc.zooz.browser.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DesktopMac
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserMenuSheet(
    onOpenBookmarksHistorySheet: () -> Unit,
    onOpenDownloadsSheet: () -> Unit,
    onOpenFindInPage: () -> Unit,
    onOpenConsole: () -> Unit,
    isBrowserFullscreen: Boolean,
    onToggleBrowserFullscreen: () -> Unit,
    isAdblockEnabled: Boolean,
    blockedCount: Int,
    onToggleAdblock: () -> Unit,
    isDesktopMode: Boolean,
    onToggleDesktopMode: () -> Unit,
    showDevPortBar: Boolean,
    onToggleDevPortBar: () -> Unit,
    isPlayInBackground: Boolean,
    onTogglePlayInBackground: () -> Unit,
    onOpenExternal: () -> Unit,
    onBack: () -> Unit,
    onClearBrowsingData: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141A24),
        contentColor = Color(0xFFF8F8F2),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.24f)) },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // a. Baris Aksi Cepat (5 tombol kotak ikon)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // 1. Bookmark
                QuickActionButton(
                    icon = Icons.Outlined.Bookmarks,
                    label = "Bookmark",
                    color = Color(0xFF22D3EE),
                    onClick = {
                        onDismiss()
                        onOpenBookmarksHistorySheet()
                    },
                    modifier = Modifier.weight(1f)
                )

                // 2. Unduhan
                QuickActionButton(
                    icon = Icons.Rounded.Download,
                    label = "Unduhan",
                    color = Color(0xFF2DD4BF),
                    onClick = {
                        onDismiss()
                        onOpenDownloadsSheet()
                    },
                    modifier = Modifier.weight(1f)
                )

                // 3. Cari
                QuickActionButton(
                    icon = Icons.Rounded.FindInPage,
                    label = "Cari",
                    color = Color(0xFF22D3EE),
                    onClick = {
                        onDismiss()
                        onOpenFindInPage()
                    },
                    modifier = Modifier.weight(1f)
                )

                // 4. DevTools
                QuickActionButton(
                    icon = Icons.Rounded.Terminal,
                    label = "DevTools",
                    color = Color(0xFF10B981),
                    onClick = {
                        onDismiss()
                        onOpenConsole()
                    },
                    modifier = Modifier.weight(1f)
                )

                // 5. Layar Penuh
                QuickActionButton(
                    icon = if (isBrowserFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    label = if (isBrowserFullscreen) "Keluar" else "Layar Penuh",
                    color = Color(0xFF22D3EE),
                    onClick = {
                        onDismiss()
                        onToggleBrowserFullscreen()
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // b. Grup Pengaturan & Toggle (kartu Dark Slate Glass, baris kompak 42.dp)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0F141C),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    val adBlockColor = if (isAdblockEnabled) Color(0xFF10B981) else Color(0xFF22D3EE)
                    MenuToggleRow(
                        icon = Icons.Rounded.Shield,
                        label = "AdBlock ($blockedCount diblokir)",
                        color = adBlockColor,
                        checked = isAdblockEnabled,
                        onCheckedChange = { onToggleAdblock() }
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 1.dp)
                    MenuToggleRow(
                        icon = if (isDesktopMode) Icons.Rounded.PhoneAndroid else Icons.Rounded.DesktopMac,
                        label = "Mode Desktop",
                        color = Color(0xFF818CF8),
                        checked = isDesktopMode,
                        onCheckedChange = { onToggleDesktopMode() }
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 1.dp)
                    MenuToggleRow(
                        icon = Icons.Rounded.Dns,
                        label = "Bar Port Dev (:3000)",
                        color = Color(0xFF818CF8),
                        checked = showDevPortBar,
                        onCheckedChange = { onToggleDevPortBar() }
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 1.dp)
                    MenuToggleRow(
                        icon = Icons.Rounded.PlayArrow,
                        label = "Putar di Latar Belakang",
                        color = Color(0xFFF59E0B),
                        checked = isPlayInBackground,
                        onCheckedChange = { onTogglePlayInBackground() }
                    )
                }
            }

            // c. Grup Utilitas (baris kompak 40.dp)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0F141C),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    MenuItemRow(
                        icon = Icons.Rounded.OpenInBrowser,
                        label = "Buka di Browser Eksternal",
                        color = Color(0xFFCBD5E1),
                        onClick = {
                            onDismiss()
                            onOpenExternal()
                        }
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 1.dp)
                    MenuItemRow(
                        icon = Icons.Outlined.Close,
                        label = "Tutup Browser",
                        color = Color(0xFFCBD5E1),
                        onClick = {
                            onDismiss()
                            onBack()
                        }
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 1.dp)
                    MenuItemRow(
                        icon = Icons.Rounded.DeleteForever,
                        label = "Bersihkan Data Browsing",
                        color = Color(0xFFF43F5E),
                        textColor = Color(0xFFF43F5E),
                        onClick = {
                            onDismiss()
                            onClearBrowsingData()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .background(Color(0xFF0F141C), RoundedCornerShape(12.dp))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFFCBD5E1),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun MenuToggleRow(
    icon: ImageVector,
    label: String,
    color: Color,
    checked: Boolean,
    onCheckedChange: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onCheckedChange)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .background(color.copy(alpha = 0.14f), RoundedCornerShape(7.dp))
                    .border(1.dp, color.copy(alpha = 0.20f), RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFE2E8F0),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = { onCheckedChange() },
            modifier = Modifier
                .padding(start = 8.dp)
                .scale(0.8f)
        )
    }
}

@Composable
private fun MenuItemRow(
    icon: ImageVector,
    label: String,
    color: Color,
    textColor: Color = Color(0xFFE2E8F0),
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .background(color.copy(alpha = 0.14f), RoundedCornerShape(7.dp))
                .border(1.dp, color.copy(alpha = 0.20f), RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(15.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
