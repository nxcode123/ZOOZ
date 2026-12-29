package com.nxc.zooz.editor.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nxc.zooz.container.model.ProotContainer
import com.nxc.zooz.core.fs.RemovableStorageVolume
import com.nxc.zooz.core.permission.PermissionChecker
import com.nxc.zooz.editor.model.EditorFileNode
import com.nxc.zooz.editor.model.ExplorerClipboard
import com.nxc.zooz.editor.model.ExplorerClipboardMode
import com.nxc.zooz.editor.model.ExplorerRootMode
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import java.io.File

fun distroAccentColor(label: String): Color {
    val lower = label.lowercase()
    return when {
        lower.contains("ubuntu") -> Color(0xFFF97316)
        lower.contains("kali") -> Color(0xFF3B82F6)
        lower.contains("alpine") -> Color(0xFF22D3EE)
        lower.contains("debian") -> Color(0xFFEC4899)
        lower.contains("arch") -> Color(0xFF38BDF8)
        lower.contains("fedora") -> Color(0xFF60A5FA)
        else -> Color(0xFF22D3EE)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExplorerSidebar(
    containerName: String,
    activeContainerId: String,
    containers: List<ProotContainer>,
    onSelectContainer: (String) -> Unit,
    currentDirPath: String,
    rootfsPath: String,
    rootMode: ExplorerRootMode,
    files: List<EditorFileNode>,
    clipboard: ExplorerClipboard?,
    otgVolumes: List<RemovableStorageVolume>,
    selectedOtgRoot: File?,
    isUsingSafOtg: Boolean,
    onSwitchRoot: (ExplorerRootMode) -> Unit,
    onRefreshOtg: () -> Unit,
    onOpenSafTree: () -> Unit,
    onNavigateUp: () -> Unit,
    onCreateFile: () -> Unit,
    onCreateFolder: () -> Unit,
    onPaste: () -> Unit,
    onClearClipboard: () -> Unit,
    onNodeClick: (EditorFileNode) -> Unit,
    onNodeLongPress: (EditorFileNode) -> Unit,
    contextMenuNode: EditorFileNode?,
    showContextMenu: Boolean,
    onDismissContextMenu: () -> Unit,
    onOpenTerminalHere: (EditorFileNode) -> Unit,
    onCopy: (EditorFileNode) -> Unit,
    onCut: (EditorFileNode) -> Unit,
    onRename: (EditorFileNode) -> Unit,
    onCopyPath: (EditorFileNode) -> Unit,
    onProperties: (EditorFileNode) -> Unit,
    onDelete: (EditorFileNode) -> Unit
) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onSwitchRoot(ExplorerRootMode.PHONE_STORAGE)
    }

    var showContainerMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .background(Color(0xFF0B0E14))
            .padding(12.dp)
    ) {
        Box(modifier = Modifier.wrapContentSize()) {
            Text(
                text = containerName,
                style = MaterialTheme.typography.titleSmall,
                color = Color(0xFFE6EDF3),
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (rootMode == ExplorerRootMode.CONTAINER) {
                            showContainerMenu = !showContainerMenu
                        }
                    }
                    .padding(vertical = 2.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        // Root Switcher Tabs/Chips: Linux, Internal, OTG
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                FilterChip(
                    selected = rootMode == ExplorerRootMode.CONTAINER,
                    onClick = {
                        if (rootMode == ExplorerRootMode.CONTAINER) {
                            showContainerMenu = !showContainerMenu
                        } else {
                            onSwitchRoot(ExplorerRootMode.CONTAINER)
                            showContainerMenu = true
                        }
                    },
                    label = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val activeContainer = containers.firstOrNull { it.id == activeContainerId }
                            val distroColor = distroAccentColor(activeContainer?.let { "${it.name} ${it.distroLabel}" } ?: containerName)
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(distroColor, CircleShape)
                            )
                            Text(
                                text = containerName,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Select Container",
                                modifier = Modifier
                                    .size(12.dp)
                                    .graphicsLayer(rotationZ = if (showContainerMenu) 180f else 0f)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            FilterChip(
                selected = rootMode == ExplorerRootMode.PHONE_STORAGE,
                onClick = {
                    onSwitchRoot(ExplorerRootMode.PHONE_STORAGE)
                    showContainerMenu = false
                },
                label = { Text("Internal", fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = rootMode == ExplorerRootMode.USB_OTG,
                onClick = {
                    onSwitchRoot(ExplorerRootMode.USB_OTG)
                    showContainerMenu = false
                },
                label = { Text("OTG", fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.weight(1f)
            )
        }

        AnimatedVisibility(
            visible = showContainerMenu,
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                color = Color(0xFF141A24),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    containers.forEach { container ->
                        val isActive = container.id == activeContainerId
                        val distroColor = distroAccentColor("${container.name} ${container.distroLabel}")
                        
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isActive) distroColor.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable {
                                    showContainerMenu = false
                                    onSelectContainer(container.id)
                                }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isActive) {
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .height(20.dp)
                                        .background(distroColor, RoundedCornerShape(2.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .background(distroColor, CircleShape)
                                )
                            }

                            Text(
                                text = container.name,
                                color = if (isActive) Color(0xFFE6EDF3) else Color(0xFFCBD5E1),
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            if (isActive) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Active",
                                    tint = distroColor,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        val displayPath = remember(currentDirPath, rootMode, rootfsPath, selectedOtgRoot, otgVolumes, isUsingSafOtg) {
            when (rootMode) {
                ExplorerRootMode.CONTAINER -> {
                    if (currentDirPath.startsWith(rootfsPath)) {
                        val sub = currentDirPath.removePrefix(rootfsPath)
                        if (sub.isEmpty()) "/" else if (sub.startsWith("/")) sub else "/$sub"
                    } else {
                        currentDirPath.ifEmpty { "/" }
                    }
                }
                ExplorerRootMode.PHONE_STORAGE -> {
                    @Suppress("SdCardPath")
                    val formatted = currentDirPath
                        .replace("/storage/emulated/0", "/sdcard")
                        .replace("/storage/emulated/legacy", "/sdcard")
                    formatted.ifEmpty { "/sdcard" }
                }
                ExplorerRootMode.USB_OTG -> {
                    if (isUsingSafOtg) {
                        try {
                            val uri = Uri.parse(currentDirPath)
                            uri.lastPathSegment ?: "SAF OTG"
                        } catch (_: Exception) {
                            "SAF OTG"
                        }
                    } else if (selectedOtgRoot != null) {
                        val rootPath = selectedOtgRoot.absolutePath
                        val volName = selectedOtgRoot.name.ifEmpty { otgVolumes.firstOrNull()?.label ?: "OTG" }
                        if (currentDirPath.startsWith(rootPath)) {
                            val rel = currentDirPath.removePrefix(rootPath)
                            if (rel.isEmpty() || rel == "/") "/$volName" else "/$volName$rel"
                        } else {
                            currentDirPath.ifEmpty { "/$volName" }
                        }
                    } else {
                        currentDirPath.ifEmpty { "/OTG" }
                    }
                }
            }
        }

        val pathScrollState = rememberScrollState()
        LaunchedEffect(displayPath) {
            pathScrollState.scrollTo(pathScrollState.maxValue)
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(pathScrollState)
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = displayPath,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                color = Color(0xFF8B949E),
                fontSize = 11.sp,
                softWrap = false,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.height(4.dp))

        // Extra OTG controls if USB_OTG is selected
        if (rootMode == ExplorerRootMode.USB_OTG) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onOpenSafTree,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF238636)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Pilih Folder OTG (SAF)", color = Color.White, fontSize = 10.sp)
                }
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(onClick = onRefreshOtg, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Scan OTG", tint = Color(0xFF58A6FF), modifier = Modifier.size(16.dp))
                }
            }

            if (otgVolumes.isNotEmpty() && !isUsingSafOtg) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Volume: ${selectedOtgRoot?.name ?: otgVolumes.first().label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8B949E),
                    fontSize = 11.sp
                )
            } else if (isUsingSafOtg) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Mode: SAF OTG Aktif",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF00E5CC),
                    fontSize = 11.sp
                )
            }
        }

        // Permission Banner for Phone Storage if needed
        if (rootMode == ExplorerRootMode.PHONE_STORAGE && !PermissionChecker.hasAllFilesAccess(context)) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = Color(0xFF1F242C),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                        text = "Akses semua file diperlukan untuk membaca file non-media (.py, .sh, .txt) di Android 11+.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFF0883E),
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = {
                            val intent = PermissionChecker.createAllFilesAccessIntent(context)
                            permissionLauncher.launch(intent)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF238636)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Izinkan Akses Semua File", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Clipboard active banner if present
        if (clipboard != null) {
            Surface(
                color = Color(0xFF1F242C),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${if (clipboard.mode == ExplorerClipboardMode.COPY) "Copy" else "Cut"}: ${clipboard.node.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF00E5CC),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = onPaste, contentPadding = PaddingValues(4.dp)) {
                            Text("Paste", color = Color(0xFF58A6FF), fontSize = 10.sp)
                        }
                        TextButton(onClick = onClearClipboard, contentPadding = PaddingValues(4.dp)) {
                            Text("Batal", color = Color(0xFF8B949E), fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        // Header Navigation & Actions Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onNavigateUp, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Naik", tint = Color(0xFF8B949E), modifier = Modifier.size(16.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onCreateFile, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = "File Baru", tint = Color(0xFFE6EDF3), modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onCreateFolder, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = "Folder Baru", tint = Color(0xFFE6EDF3), modifier = Modifier.size(16.dp))
                }
                if (clipboard != null) {
                    IconButton(onClick = onPaste, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", tint = Color(0xFF00E5CC), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        HorizontalDivider(color = Color(0xFF21262D), modifier = Modifier.padding(vertical = 8.dp))

        // Files List with Long-Press & MoreVert Context Menu
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(files) { node ->
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .combinedClickable(
                                onClick = { onNodeClick(node) },
                                onLongClick = { onNodeLongPress(node) }
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (node.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Description,
                            contentDescription = null,
                            tint = if (node.isDirectory) Color(0xFF58A6FF) else Color(0xFF8B949E),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFE6EDF3),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onNodeLongPress(node) },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                contentDescription = "Opsi",
                                tint = Color(0xFF8B949E),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Context Menu Dropdown
        if (showContextMenu && contextMenuNode != null) {
            val node = contextMenuNode
            DropdownMenu(
                expanded = showContextMenu,
                onDismissRequest = onDismissContextMenu
            ) {
                if (!node.isSaf) {
                    DropdownMenuItem(
                        text = { Text("Open Terminal Here") },
                        onClick = {
                            onDismissContextMenu()
                            onOpenTerminalHere(node)
                        },
                        leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Copy") },
                    onClick = {
                        onDismissContextMenu()
                        onCopy(node)
                    },
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                DropdownMenuItem(
                    text = { Text("Cut") },
                    onClick = {
                        onDismissContextMenu()
                        onCut(node)
                    },
                    leadingIcon = { Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                DropdownMenuItem(
                    text = { Text("Rename") },
                    onClick = {
                        onDismissContextMenu()
                        onRename(node)
                    },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                DropdownMenuItem(
                    text = { Text("Copy Linux Path") },
                    onClick = {
                        onDismissContextMenu()
                        onCopyPath(node)
                    },
                    leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                DropdownMenuItem(
                    text = { Text("Properties") },
                    onClick = {
                        onDismissContextMenu()
                        onProperties(node)
                    },
                    leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        onDismissContextMenu()
                        onDelete(node)
                    },
                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) }
                )
            }
        }
    }
}
