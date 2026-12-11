package com.nxc.zooz.editor.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.nxc.zooz.editor.domain.model.EditorTab
import java.io.File
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenTabsSheet(
    tabs: List<EditorTab>,
    activeTabPath: String?,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseTabs: (Set<String>) -> Unit,
    onCloseOthers: (String) -> Unit,
    onCloseAll: () -> Unit,
    onMoveTab: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var showConfirmCloseOthers by remember { mutableStateOf(false) }
    var showConfirmCloseAll by remember { mutableStateOf(false) }
    var showConfirmCloseSelected by remember { mutableStateOf(false) }

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedTabIds by remember { mutableStateOf(emptySet<String>()) }

    val lazyListState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current

    var draggingTabId by remember { mutableStateOf<String?>(null) }
    var draggingOffsetY by remember { mutableStateOf(0f) }

    val currentTabs by rememberUpdatedState(tabs)
    val currentOnMove by rememberUpdatedState(onMoveTab)

    // Auto-scroll effect
    LaunchedEffect(draggingTabId) {
        while (draggingTabId != null) {
            val layoutInfo = lazyListState.layoutInfo
            val viewportHeight = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == draggingTabId }
            if (itemInfo != null) {
                val itemTop = itemInfo.offset + draggingOffsetY
                val itemBottom = itemTop + itemInfo.size
                val edgeThreshold = viewportHeight * 0.15f

                if (itemTop < layoutInfo.viewportStartOffset + edgeThreshold) {
                    lazyListState.scrollBy(-16f)
                } else if (itemBottom > layoutInfo.viewportEndOffset - edgeThreshold) {
                    lazyListState.scrollBy(16f)
                }
            }
            delay(16L)
        }
    }

    val dragModifier = if (!isSelectionMode && searchQuery.isBlank()) {
        Modifier.pointerInput(Unit) {
            detectDragGesturesAfterLongPress(
                onDragStart = { startOffset ->
                    val layoutInfo = lazyListState.layoutInfo
                    val tappedItem = layoutInfo.visibleItemsInfo.firstOrNull { item ->
                        startOffset.y.toInt() in item.offset..(item.offset + item.size)
                    }
                    if (tappedItem != null) {
                        draggingTabId = tappedItem.key as? String
                        draggingOffsetY = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    val tabId = draggingTabId ?: return@detectDragGesturesAfterLongPress
                    draggingOffsetY += dragAmount.y

                    val layoutInfo = lazyListState.layoutInfo
                    val visibleItems = layoutInfo.visibleItemsInfo
                    val currentItemInfo = visibleItems.firstOrNull { it.key == tabId } ?: return@detectDragGesturesAfterLongPress
                    val currentIdx = currentTabs.indexOfFirst { it.filePath == tabId }
                    if (currentIdx == -1) return@detectDragGesturesAfterLongPress

                    val draggedCenter = currentItemInfo.offset + draggingOffsetY + currentItemInfo.size / 2f

                    // Check next item
                    if (currentIdx < currentTabs.size - 1) {
                        val nextKey = currentTabs[currentIdx + 1].filePath
                        val nextItem = visibleItems.firstOrNull { it.key == nextKey }
                        if (nextItem != null) {
                            val nextCenter = nextItem.offset + nextItem.size / 2f
                            if (draggedCenter > nextCenter) {
                                val nextIdx = currentIdx + 1
                                currentOnMove(currentIdx, nextIdx)
                                draggingOffsetY -= (nextItem.offset - currentItemInfo.offset)
                            }
                        }
                    }

                    // Check prev item
                    if (currentIdx > 0) {
                        val prevKey = currentTabs[currentIdx - 1].filePath
                        val prevItem = visibleItems.firstOrNull { it.key == prevKey }
                        if (prevItem != null) {
                            val prevCenter = prevItem.offset + prevItem.size / 2f
                            if (draggedCenter < prevCenter) {
                                val prevIdx = currentIdx - 1
                                currentOnMove(currentIdx, prevIdx)
                                draggingOffsetY += (currentItemInfo.offset - prevItem.offset)
                            }
                        }
                    }
                },
                onDragEnd = {
                    draggingTabId = null
                    draggingOffsetY = 0f
                },
                onDragCancel = {
                    draggingTabId = null
                    draggingOffsetY = 0f
                }
            )
        }
    } else {
        Modifier
    }

    val filteredTabs = remember(tabs, searchQuery) {
        if (searchQuery.isBlank()) {
            tabs
        } else {
            val query = searchQuery.trim().lowercase()
            tabs.filter {
                it.fileName.lowercase().contains(query) || it.filePath.lowercase().contains(query)
            }
        }
    }

    if (showConfirmCloseOthers) {
        val targetPath = activeTabPath ?: tabs.firstOrNull()?.filePath
        AlertDialog(
            onDismissRequest = { showConfirmCloseOthers = false },
            title = { Text("Tutup Tab Lainnya?") },
            text = { Text("Ada tab lain yang belum disimpan. Yakin ingin menutup semua tab selain tab ini?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmCloseOthers = false
                        if (targetPath != null) {
                            onCloseOthers(targetPath)
                        }
                    }
                ) {
                    Text("Tutup", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmCloseOthers = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showConfirmCloseAll) {
        AlertDialog(
            onDismissRequest = { showConfirmCloseAll = false },
            title = { Text("Tutup Semua Tab?") },
            text = { Text("Ada tab yang belum disimpan. Yakin ingin menutup semua tab?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmCloseAll = false
                        onCloseAll()
                        isSelectionMode = false
                        selectedTabIds = emptySet()
                    }
                ) {
                    Text("Tutup Semua", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmCloseAll = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showConfirmCloseSelected) {
        AlertDialog(
            onDismissRequest = { showConfirmCloseSelected = false },
            title = { Text("Tutup Tab Terpilih?") },
            text = { Text("Beberapa tab yang dipilih belum disimpan. Yakin ingin menutupnya?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmCloseSelected = false
                        onCloseTabs(selectedTabIds)
                        isSelectionMode = false
                        selectedTabIds = emptySet()
                    }
                ) {
                    Text("Tutup", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmCloseSelected = false }) {
                    Text("Batal")
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161B22),
        contentColor = Color(0xFFE6EDF3),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            // Header: Judul & Tombol Aksi Cepat / Selection Mode
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (!isSelectionMode) {
                    Text(
                        text = "Tab Aktif (${tabs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE6EDF3)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                isSelectionMode = true
                                selectedTabIds = emptySet()
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Checklist,
                                contentDescription = "Pilih Tab",
                                tint = Color(0xFF00E5CC),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        val activePath = activeTabPath ?: tabs.firstOrNull()?.filePath
                        if (tabs.size > 1 && activePath != null) {
                            TextButton(
                                onClick = {
                                    val hasDirtyOthers = tabs.any { it.filePath != activePath && it.isDirty }
                                    if (hasDirtyOthers) {
                                        showConfirmCloseOthers = true
                                    } else {
                                        onCloseOthers(activePath)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Close Others",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF8B949E)
                                )
                            }
                        }

                        if (tabs.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    val hasDirty = tabs.any { it.isDirty }
                                    if (hasDirty) {
                                        showConfirmCloseAll = true
                                    } else {
                                        onCloseAll()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Close All",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                } else {
                    // Selection Mode Header
                    Text(
                        text = "${selectedTabIds.size} Dipilih",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00E5CC)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = {
                                val allFilteredIds = filteredTabs.map { it.filePath }.toSet()
                                if (selectedTabIds.size == allFilteredIds.size) {
                                    selectedTabIds = emptySet()
                                } else {
                                    selectedTabIds = allFilteredIds
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (selectedTabIds.size == filteredTabs.size) "Batal" else "Pilih Semua",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF00E5CC)
                            )
                        }

                        Button(
                            onClick = {
                                if (selectedTabIds.isNotEmpty()) {
                                    val hasDirtySelected = tabs.any { it.filePath in selectedTabIds && it.isDirty }
                                    if (hasDirtySelected) {
                                        showConfirmCloseSelected = true
                                    } else {
                                        onCloseTabs(selectedTabIds)
                                        isSelectionMode = false
                                        selectedTabIds = emptySet()
                                    }
                                }
                            },
                            enabled = selectedTabIds.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                disabledContainerColor = Color(0xFF30363D)
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                text = "Tutup (${selectedTabIds.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }

                        IconButton(
                            onClick = {
                                isSelectionMode = false
                                selectedTabIds = emptySet()
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Keluar Mode Seleksi",
                                tint = Color(0xFF8B949E),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        "Cari nama file atau path...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF8B949E)
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = Color(0xFF8B949E)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Clear",
                                tint = Color(0xFF8B949E)
                            )
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF21262D),
                    unfocusedContainerColor = Color(0xFF21262D),
                    focusedBorderColor = Color(0xFF00E5CC),
                    unfocusedBorderColor = Color(0xFF30363D),
                    focusedTextColor = Color(0xFFE6EDF3),
                    unfocusedTextColor = Color(0xFFE6EDF3)
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Daftar Tab (LazyColumn)
            if (filteredTabs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) "Tidak ada tab aktif" else "Tidak ada tab yang cocok",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF8B949E)
                    )
                }
            } else {
                LazyColumn(
                    state = lazyListState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .then(dragModifier)
                ) {
                    items(filteredTabs, key = { it.filePath }) { tab ->
                        val isActive = tab.filePath == activeTabPath
                        val isSelected = tab.filePath in selectedTabIds
                        val isDragging = draggingTabId == tab.filePath

                        val itemModifier = if (isDragging) {
                            Modifier
                                .zIndex(10f)
                                .graphicsLayer {
                                    translationY = draggingOffsetY
                                    scaleX = 1.03f
                                    scaleY = 1.03f
                                    shadowElevation = 12f
                                }
                        } else {
                            Modifier.animateItem()
                        }

                        TabItemRow(
                            tab = tab,
                            isActive = isActive,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            isDragging = isDragging,
                            onToggleSelection = {
                                selectedTabIds = if (isSelected) {
                                    selectedTabIds - tab.filePath
                                } else {
                                    selectedTabIds + tab.filePath
                                }
                            },
                            onSelect = {
                                if (isSelectionMode) {
                                    selectedTabIds = if (isSelected) {
                                        selectedTabIds - tab.filePath
                                    } else {
                                        selectedTabIds + tab.filePath
                                    }
                                } else {
                                    onSelectTab(tab.filePath)
                                    onDismiss()
                                }
                            },
                            onClose = { onCloseTab(tab.filePath) },
                            modifier = itemModifier
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabItemRow(
    tab: EditorTab,
    isActive: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isDragging: Boolean,
    onToggleSelection: () -> Unit,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = remember(tab.fileName) {
        val index = tab.fileName.lastIndexOf('.')
        if (index > 0 && index < tab.fileName.length - 1) {
            tab.fileName.substring(index + 1).uppercase()
        } else {
            "FILE"
        }
    }

    val parentPath = remember(tab.filePath) {
        try {
            if (tab.isSaf) {
                val uriStr = tab.documentUriString ?: tab.filePath
                val lastSlash = uriStr.lastIndexOf('/')
                if (lastSlash > 0) uriStr.substring(0, lastSlash) else uriStr
            } else {
                val file = File(tab.filePath)
                file.parent ?: ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(10.dp),
        color = if (isDragging) Color(0xFF282A36) else if (isActive) Color(0xFF282A36) else Color(0xFF21262D),
        border = if (isDragging || isActive) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF00E5CC)) else null,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { _ -> onToggleSelection() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = Color(0xFF00E5CC),
                        uncheckedColor = Color(0xFF8B949E),
                        checkmarkColor = Color(0xFF161B22)
                    ),
                    modifier = Modifier.size(20.dp)
                )
            }

            // Badge Ekstensi File
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isActive) Color(0xFF00E5CC).copy(alpha = 0.2f) else Color(0xFF30363D)
            ) {
                Text(
                    text = ext.take(4),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isActive) Color(0xFF00E5CC) else Color(0xFF8B949E),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }

            // Nama File & Parent Path
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = tab.fileName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isActive) Color(0xFFE6EDF3) else Color(0xFFC9D1D9),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    // Indikator Tab Dirty
                    if (tab.isDirty) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF00E5CC))
                        )
                    }
                }

                if (parentPath.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = parentPath,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF8B949E),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Tombol Close Tab (hanya di mode normal)
            if (!isSelectionMode) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Tutup ${tab.fileName}",
                        tint = Color(0xFF8B949E),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
