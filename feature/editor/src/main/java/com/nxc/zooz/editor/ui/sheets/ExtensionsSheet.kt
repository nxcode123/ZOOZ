package com.nxc.zooz.editor.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nxc.zooz.editor.plugin.api.ExtensionManifest

import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsSheet(
    extensions: List<Triple<ExtensionManifest, Boolean, Boolean>>, // (Manifest, isEnabled, isActive)
    onToggleEnabled: (String, Boolean) -> Unit,
    onRunCommand: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onRefresh: () -> List<Triple<ExtensionManifest, Boolean, Boolean>> = { emptyList() }
) {
    var extensionList by remember(extensions) { mutableStateOf(extensions) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("Semua") }

    val filteredExtensions = extensionList.filter { (manifest, isEnabled, _) ->
        val matchesFilter = when (selectedFilter) {
            "Aktif" -> isEnabled
            "Kustom" -> !manifest.isBuiltin
            else -> true
        }
        val matchesQuery = searchQuery.isBlank() ||
                manifest.name.contains(searchQuery, ignoreCase = true) ||
                manifest.description.contains(searchQuery, ignoreCase = true) ||
                manifest.id.contains(searchQuery, ignoreCase = true)

        matchesFilter && matchesQuery
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF181A1F),
        contentColor = Color(0xFFF8F8F2),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color(0xFF8BE9FD).copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Extension,
                            contentDescription = null,
                            tint = Color(0xFF8BE9FD),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Ekstensi",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF8F8F2)
                        )
                        val activeCount = extensionList.count { (_, isEnabled, _) -> isEnabled }
                        val totalCount = extensionList.size
                        Text(
                            text = "$activeCount aktif • $totalCount terpasang",
                            fontSize = 12.sp,
                            color = Color(0xFF8B949E)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            val updated = onRefresh()
                            if (updated.isNotEmpty()) {
                                extensionList = updated
                            }
                        }
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Scan ulang",
                            tint = Color(0xFF8B949E)
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Tutup",
                            tint = Color(0xFF8B949E)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Search Bar Mini
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF21252B),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = Color(0xFF8B949E),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color(0xFFF8F8F2), fontSize = 13.sp),
                        modifier = Modifier.weight(1f),
                        decorationBox = { innerTextField ->
                            if (searchQuery.isEmpty()) {
                                Text("Cari ekstensi...", color = Color(0xFF5C6370), fontSize = 13.sp)
                            }
                            innerTextField()
                        }
                    )
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Hapus",
                                tint = Color(0xFF8B949E),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Filter Chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf("Semua", "Aktif", "Kustom").forEach { filter ->
                    val isSelected = selectedFilter == filter
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) Color(0xFF8BE9FD).copy(alpha = 0.2f) else Color(0xFF21252B),
                        border = if (isSelected) BorderStroke(1.dp, Color(0xFF8BE9FD)) else BorderStroke(1.dp, Color(0xFF3E4451)),
                        modifier = Modifier.clickable { selectedFilter = filter }
                    ) {
                        Text(
                            text = filter,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) Color(0xFF8BE9FD) else Color(0xFF8B949E),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Extension List / Cards
            if (filteredExtensions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (extensionList.isEmpty()) "Tidak ada ekstensi yang terpasang." else "Tidak ada ekstensi yang cocok.",
                        color = Color(0xFF8B949E),
                        fontSize = 13.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredExtensions) { (manifest, isEnabled, isActive) ->
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF21252B)),
                            border = BorderStroke(1.dp, Color(0xFF2D3139)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Left Square Icon (40.dp)
                                    ExtensionIconBox(manifest = manifest)

                                    // Center Info
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 12.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = manifest.name,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = Color(0xFFF8F8F2)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = Color(0xFF44475A).copy(alpha = 0.5f)
                                            ) {
                                                Text(
                                                    text = "v${manifest.version}",
                                                    fontSize = 10.sp,
                                                    color = Color(0xFF8B949E),
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(2.dp))

                                        Text(
                                            text = getLocalizedDescription(manifest),
                                            fontSize = 12.sp,
                                            color = Color(0xFFABB2BF),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        Spacer(modifier = Modifier.height(4.dp))

                                        Text(
                                            text = getScopeInfo(manifest),
                                            fontSize = 11.sp,
                                            color = Color(0xFF5C6370)
                                        )
                                    }

                                    // Right Switch
                                    Switch(
                                        checked = isEnabled,
                                        onCheckedChange = { isChecked ->
                                            onToggleEnabled(manifest.id, isChecked)
                                            val updated = onRefresh()
                                            extensionList = updated.ifEmpty {
                                                extensionList.map { item ->
                                                    if (item.first.id == manifest.id) {
                                                        val newIsActive = isChecked && (item.first.activationEvents.contains("*") || item.third)
                                                        Triple(item.first, isChecked, newIsActive)
                                                    } else {
                                                        item
                                                    }
                                                }
                                            }
                                        },
                                        modifier = Modifier.scale(0.85f),
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color(0xFF181A1F),
                                            checkedTrackColor = Color(0xFF50FA7B),
                                            uncheckedThumbColor = Color(0xFF8B949E),
                                            uncheckedTrackColor = Color(0xFF282C34),
                                            uncheckedBorderColor = Color(0xFF44475A)
                                        )
                                    )
                                }

                                // Action Button "Jalankan" if active & has commands
                                if (isActive && manifest.contributes.commands.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        manifest.contributes.commands.forEach { cmd ->
                                            Button(
                                                onClick = { onRunCommand(cmd.id) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color(0xFF50FA7B).copy(alpha = 0.15f),
                                                    contentColor = Color(0xFF50FA7B)
                                                ),
                                                shape = RoundedCornerShape(6.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                modifier = Modifier.height(28.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.PlayArrow,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Jalankan",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Footer Hint for Custom Extensions
            val hasCustomExtensions = extensionList.any { !it.first.isBuiltin }
            if (!hasCustomExtensions) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF21252B).copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, Color(0xFF2D3139)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = null,
                            tint = Color(0xFF8BE9FD),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Petunjuk: Masukkan folder ekstensi kustom (berisi manifest.json) ke /sdcard/ZOOZ/extensions/",
                            fontSize = 11.sp,
                            color = Color(0xFF8B949E),
                            lineHeight = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtensionIconBox(manifest: ExtensionManifest) {
    val (icon, tint, bgColor) = when (manifest.id) {
        "zooz.autopair" -> Triple(Icons.Rounded.Code, Color(0xFF8BE9FD), Color(0xFF8BE9FD).copy(alpha = 0.15f))
        "zooz.trim-whitespace" -> Triple(Icons.AutoMirrored.Rounded.FormatAlignLeft, Color(0xFFBD93F9), Color(0xFFBD93F9).copy(alpha = 0.15f))
        "zooz.json-formatter" -> Triple(Icons.Rounded.DataObject, Color(0xFFFFB86C), Color(0xFFFFB86C).copy(alpha = 0.15f))
        else -> Triple(Icons.Rounded.Extension, Color(0xFF50FA7B), Color(0xFF50FA7B).copy(alpha = 0.15f))
    }

    Box(
        modifier = Modifier
            .size(40.dp)
            .background(bgColor, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

private fun getLocalizedDescription(manifest: ExtensionManifest): String {
    return when (manifest.id) {
        "zooz.autopair" -> "Menutup tanda kurung/kutip otomatis & menjaga indentasi"
        "zooz.trim-whitespace" -> "Membersihkan spasi berlebih di akhir baris saat menyimpan"
        "zooz.json-formatter" -> "Merapikan format JSON (2 spasi) & validasi sintaks"
        else -> manifest.description.ifBlank { "Ekstensi kustom ZOOZ" }
    }
}

private fun getScopeInfo(manifest: ExtensionManifest): String {
    val origin = if (manifest.isBuiltin) "Bawaan" else "Kustom"
    val scope = if (manifest.activationEvents.contains("*") || manifest.activationEvents.isEmpty()) {
        "Semua bahasa"
    } else {
        val langs = manifest.activationEvents.mapNotNull { evt ->
            if (evt.startsWith("onLanguage:")) {
                evt.removePrefix("onLanguage:").uppercase()
            } else null
        }
        if (langs.isNotEmpty()) "Khusus ${langs.joinToString(", ")}" else "Semua bahasa"
    }
    return "$origin • $scope"
}
