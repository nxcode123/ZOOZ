package com.nxc.zooz.browser.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

val DEV_PORTS = listOf(3000, 5173, 8000, 8080, 8888)

@Composable
fun BrowserTopBar(
    urlInput: String,
    onUrlInputChange: (String) -> Unit,
    onLoadUrl: (String) -> Unit,
    isLoading: Boolean,
    progress: Int,
    isDesktopMode: Boolean,
    onToggleDesktopMode: () -> Unit,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    logsCount: Int,
    isAdblockEnabled: Boolean,
    blockedCount: Int,
    onToggleAdblock: () -> Unit,
    onOpenConsole: () -> Unit,
    onOpenFindInPage: () -> Unit,
    onOpenDownloadsSheet: () -> Unit = {},
    onClearBrowsingData: () -> Unit,
    onOpenExternal: () -> Unit,
    onBack: () -> Unit,
    currentUrl: String,
    isLocalUrl: (String) -> Boolean,
    onEditingChanged: (Boolean) -> Unit,
    showDevPortBar: Boolean,
    onToggleDevPortBar: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val scheme = remember(currentUrl) {
        runCatching { Uri.parse(currentUrl).scheme?.lowercase() }.getOrNull() ?: ""
    }
    val isLocal = remember(currentUrl) { isLocalUrl(currentUrl) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup browser")
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when {
                            scheme == "https" -> {
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = "HTTPS Aman",
                                    tint = Color(0xFF10B981),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            isLocal -> {
                                Icon(
                                    Icons.Rounded.Dns,
                                    contentDescription = "Server Lokal",
                                    tint = Color(0xFF0284C7),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            scheme == "http" -> {
                                Icon(
                                    Icons.Rounded.LockOpen,
                                    contentDescription = "HTTP Tidak Aman",
                                    tint = Color(0xFFF59E0B),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        BasicTextField(
                            value = urlInput,
                            onValueChange = onUrlInputChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(onGo = { onLoadUrl(urlInput) }),
                            modifier = Modifier
                                .onFocusChanged { onEditingChanged(it.isFocused) }
                                .weight(1f),
                            decorationBox = { field ->
                                Box(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (urlInput.isEmpty()) {
                                        Text(
                                            "Alamat, port, atau pencarian",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    field()
                                }
                            }
                        )
                    }
                }
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        if (isBookmarked) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = if (isBookmarked) "Hapus bookmark" else "Tambah bookmark",
                        tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Menu browser")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("AdBlock ($blockedCount diblokir)")
                                    Switch(
                                        checked = isAdblockEnabled,
                                        onCheckedChange = null,
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    if (isAdblockEnabled) Icons.Rounded.Shield else Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = if (isAdblockEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                onToggleAdblock()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isDesktopMode) "Mode mobile" else "Mode desktop") },
                            leadingIcon = {
                                Icon(
                                    if (isDesktopMode) Icons.Rounded.PhoneAndroid else Icons.Rounded.DesktopMac,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleDesktopMode()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Cari di Halaman") },
                            leadingIcon = { Icon(Icons.Rounded.FindInPage, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOpenFindInPage()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Konsol JS ($logsCount)") },
                            leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOpenConsole()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Unduhan") },
                            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOpenDownloadsSheet()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Bar Port Dev (:3000)")
                                    Switch(
                                        checked = showDevPortBar,
                                        onCheckedChange = null,
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Dns,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                onToggleDevPortBar()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Buka di browser eksternal") },
                            leadingIcon = { Icon(Icons.Rounded.OpenInBrowser, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOpenExternal()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Bersihkan Data Browsing") },
                            leadingIcon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onClearBrowsingData()
                            }
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showDevPortBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DEV_PORTS.forEach { port ->
                        val uri = runCatching { Uri.parse(currentUrl) }.getOrNull()
                        val isSelected = uri?.port == port && isLocalUrl(currentUrl)
                        FilterChip(
                            selected = isSelected,
                            onClick = { onLoadUrl("http://localhost:$port") },
                            label = { Text(":$port") }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            ) {
                if (isLoading) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
