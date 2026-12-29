package com.nxc.zooz.editor.ui.sheets

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nxc.zooz.core.theme.ZoozBrandFont
import com.nxc.zooz.editor.model.EditorFontPreset
import com.nxc.zooz.editor.model.EditorSettings
import com.nxc.zooz.editor.plugin.api.ExtensionManifest
import com.nxc.zooz.editor.plugin.vsix.*
import com.nxc.zooz.editor.storage.EditorSettingsStore
import com.nxc.zooz.editor.theme.EditorThemeModel
import com.nxc.zooz.editor.ui.screens.EditorViewModel
import java.io.File
import org.json.JSONArray

enum class CustomizationSubPage {
    HUB, THEMES, FONTS, PLUGINS, LANGUAGES
}

enum class LanguageItemType(val label: String, val color: Color) {
    SNIPPET("Snippet", Color(0xFF10B981)),
    LANGUAGE_CONFIG("Bahasa", Color(0xFF3B82F6)),
    GRAMMAR("Grammar", Color(0xFF8B5CF6))
}

data class CustomLanguageItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val type: LanguageItemType,
    val packageId: String,
    val onDelete: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorCustomizationSheet(
    onDismiss: () -> Unit,
    viewModel: EditorViewModel? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val store = remember { EditorSettingsStore.getInstance(context) }
    val settings by store.settingsState.collectAsStateWithLifecycle()

    var currentSubPage by remember { mutableStateOf(CustomizationSubPage.HUB) }
    var extensionList by remember {
        mutableStateOf(viewModel?.getRegisteredExtensions(context) ?: emptyList())
    }
    var customThemes by remember { mutableStateOf(EditorThemeModel.loadAll(context)) }
    var languageItems by remember { mutableStateOf(loadCustomLanguageItems(context)) }

    fun refreshAll() {
        customThemes = EditorThemeModel.loadAll(context)
        extensionList = viewModel?.rescanExtensions(context) ?: emptyList()
        languageItems = loadCustomLanguageItems(context)
    }

    fun getFileName(context: android.content.Context, uri: Uri): String {
        var result: String? = null
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1) {
                        result = cursor.getString(nameIndex)
                    }
                }
            }
        }
        if (result == null) {
            result = uri.path
            val cut = result?.lastIndexOf('/')
            if (cut != null && cut != -1) {
                result = result?.substring(cut + 1)
            }
        }
        return result ?: "imported_file"
    }

    val vsixPackageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val fileName = getFileName(context, uri)
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalArgumentException("Tidak dapat membaca file")

                val isZip = fileName.endsWith(".vsix", ignoreCase = true) ||
                        fileName.endsWith(".zip", ignoreCase = true) ||
                        (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() && bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte())

                if (isZip) {
                    val result = java.io.ByteArrayInputStream(bytes).use { stream ->
                        VsixPackageImporter.importVsix(context, stream)
                    }
                    Toast.makeText(context, result.summaryMessage(), Toast.LENGTH_LONG).show()
                    refreshAll()
                    if (result.themesCount > 0) {
                        currentSubPage = CustomizationSubPage.THEMES
                    } else if (result.snippetsCount > 0 || result.langConfigsCount > 0 || result.grammarsCount > 0) {
                        currentSubPage = CustomizationSubPage.LANGUAGES
                    }
                } else {
                    val contentStr = String(bytes, Charsets.UTF_8)
                    val trimmed = contentStr.trim()
                    val isJson = fileName.endsWith(".json", ignoreCase = true) ||
                            fileName.endsWith(".jsonc", ignoreCase = true) ||
                            trimmed.startsWith("{")

                    if (isJson) {
                        val fallbackName = fileName.substringBeforeLast('.')
                            .ifBlank { "imported_item" }
                        when (val res = importSingleJson(context, contentStr, fallbackName)) {
                            is SingleJsonImportResult.Theme -> {
                                Toast.makeText(context, "Berhasil mengimpor tema: ${res.name}", Toast.LENGTH_SHORT).show()
                                refreshAll()
                                currentSubPage = CustomizationSubPage.THEMES
                            }
                            is SingleJsonImportResult.LanguageConfig -> {
                                Toast.makeText(context, "Berhasil mengimpor config bahasa: ${res.langId}", Toast.LENGTH_SHORT).show()
                                refreshAll()
                                currentSubPage = CustomizationSubPage.LANGUAGES
                            }
                            is SingleJsonImportResult.Grammar -> {
                                Toast.makeText(context, "Berhasil mengimpor grammar: ${res.scopeName}", Toast.LENGTH_SHORT).show()
                                refreshAll()
                                currentSubPage = CustomizationSubPage.LANGUAGES
                            }
                            is SingleJsonImportResult.Snippet -> {
                                Toast.makeText(context, "Berhasil mengimpor snippet (${res.count} item)", Toast.LENGTH_SHORT).show()
                                refreshAll()
                                currentSubPage = CustomizationSubPage.LANGUAGES
                            }
                            is SingleJsonImportResult.Unrecognized -> {
                                Toast.makeText(context, "Format JSON tidak dikenali sebagai tema, snippet, config bahasa, atau grammar.", Toast.LENGTH_LONG).show()
                            }
                        }
                    } else {
                        Toast.makeText(context, "Format file tidak didukung (.vsix, .zip, .json, .jsonc)", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(context, e.message ?: "Gagal mengimpor file", Toast.LENGTH_LONG).show()
            }
        }
    }

    val activeTheme = remember(settings.themeId, customThemes) {
        EditorThemeModel.find(context, settings.themeId)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141A24),
        contentColor = Color(0xFFF8F8F2),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.2f)) },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 16.dp, vertical = 4.dp)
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
                    if (currentSubPage != CustomizationSubPage.HUB) {
                        IconButton(
                            onClick = { currentSubPage = CustomizationSubPage.HUB },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Kembali ke Hub",
                                tint = Color(0xFF22D3EE)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color(0xFF22D3EE).copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Palette,
                                contentDescription = null,
                                tint = Color(0xFF22D3EE),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                    }

                    Column {
                        Text(
                            text = when (currentSubPage) {
                                CustomizationSubPage.HUB -> "Kustomisasi Editor"
                                CustomizationSubPage.THEMES -> "Tema Warna"
                                CustomizationSubPage.FONTS -> "Preset Font & Ukuran"
                                CustomizationSubPage.PLUGINS -> "Ekstensi & Plugin"
                                CustomizationSubPage.LANGUAGES -> "Snippet & Bahasa"
                            },
                            fontSize = 18.sp,
                            fontFamily = ZoozBrandFont,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF8F8F2)
                        )
                        if (currentSubPage == CustomizationSubPage.HUB) {
                            val activePluginCount = extensionList.count { it.second }
                            Text(
                                text = "${activeTheme.displayName} • ${settings.fontPreset.label} • $activePluginCount plugin aktif",
                                fontSize = 12.sp,
                                color = Color(0xFF8B949E)
                            )
                        }
                    }
                }

                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Tutup",
                        tint = Color(0xFF8B949E)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (currentSubPage) {
                CustomizationSubPage.HUB -> {
                    HubView(
                        activeTheme = activeTheme,
                        allThemesCount = customThemes.size,
                        settings = settings,
                        extensionList = extensionList,
                        languageItemsCount = languageItems.size,
                        onImportVsix = { vsixPackageLauncher.launch(arrayOf("*/*")) },
                        onNavigate = { subPage -> currentSubPage = subPage }
                    )
                }
                CustomizationSubPage.THEMES -> {
                    ThemesView(
                        allThemes = customThemes,
                        currentThemeId = settings.themeId,
                        onSelectTheme = { themeId ->
                            store.update { it.copy(themeId = themeId) }
                        },
                        onDeleteCustomTheme = { themeId ->
                            VsixThemeImporter.deleteCustomTheme(context, themeId)
                            if (settings.themeId == themeId) {
                                store.update { it.copy(themeId = "dracula") }
                            }
                            refreshAll()
                        }
                    )
                }
                CustomizationSubPage.FONTS -> {
                    FontsView(
                        settings = settings,
                        store = store
                    )
                }
                CustomizationSubPage.PLUGINS -> {
                    PluginsView(
                        extensionList = extensionList,
                        onToggleEnabled = { pluginId, enabled ->
                            viewModel?.setExtensionEnabled(pluginId, enabled, context)
                            extensionList = viewModel?.getRegisteredExtensions(context) ?: emptyList()
                        },
                        onRunCommand = { commandId ->
                            viewModel?.executeExtensionCommand(commandId, context)
                        },
                        onRefresh = {
                            extensionList = viewModel?.rescanExtensions(context) ?: emptyList()
                        }
                    )
                }
                CustomizationSubPage.LANGUAGES -> {
                    LanguagesView(
                        items = languageItems,
                        onImportVsix = { vsixPackageLauncher.launch(arrayOf("*/*")) },
                        onRefresh = { refreshAll() }
                    )
                }
            }
        }
    }
}

@Composable
private fun HubView(
    activeTheme: EditorThemeModel,
    allThemesCount: Int,
    settings: EditorSettings,
    extensionList: List<Triple<ExtensionManifest, Boolean, Boolean>>,
    languageItemsCount: Int,
    onImportVsix: () -> Unit,
    onNavigate: (CustomizationSubPage) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = onImportVsix,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF22D3EE)),
            border = BorderStroke(1.dp, Color(0xFF22D3EE)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Outlined.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Impor Paket (.vsix / .json)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(modifier = Modifier.height(4.dp))

        CategoryCard(
            title = "Tema Warna",
            subtitle = "${activeTheme.displayName} • $allThemesCount tema",
            icon = Icons.Outlined.Palette,
            accentColor = Color(0xFF22D3EE),
            onClick = { onNavigate(CustomizationSubPage.THEMES) }
        )

        CategoryCard(
            title = "Preset Font",
            subtitle = "${settings.fontPreset.label} • %.1f sp".format(settings.fontSizeSp),
            icon = Icons.Outlined.TextFields,
            accentColor = Color(0xFF2DD4BF),
            onClick = { onNavigate(CustomizationSubPage.FONTS) }
        )

        val activeCount = extensionList.count { it.second }
        val totalCount = extensionList.size
        CategoryCard(
            title = "Ekstensi & Plugin",
            subtitle = "$activeCount aktif • $totalCount terpasang",
            icon = Icons.Outlined.Extension,
            accentColor = Color(0xFF6366F1),
            onClick = { onNavigate(CustomizationSubPage.PLUGINS) }
        )

        CategoryCard(
            title = "Snippet & Bahasa",
            subtitle = "$languageItemsCount paket/config terpasang",
            icon = Icons.Outlined.Code,
            accentColor = Color(0xFF10B981),
            onClick = { onNavigate(CustomizationSubPage.LANGUAGES) }
        )
    }
}

@Composable
private fun CategoryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2230)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(36.dp)
                    .background(accentColor, shape = RoundedCornerShape(2.dp))
            )

            Spacer(modifier = Modifier.width(12.dp))

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(accentColor.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp))
                    .border(1.dp, accentColor.copy(alpha = 0.4f), shape = RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = ZoozBrandFont,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8B98A9),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Color(0xFF8B98A9),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ThemesView(
    allThemes: List<EditorThemeModel>,
    currentThemeId: String,
    onSelectTheme: (String) -> Unit,
    onDeleteCustomTheme: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(allThemes) { theme ->
            val isSelected = theme.id == currentThemeId
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) Color(0xFF212836) else Color(0xFF1B2230)
                ),
                border = BorderStroke(
                    1.dp,
                    if (isSelected) Color(0xFF22D3EE) else Color.White.copy(alpha = 0.08f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTheme(theme.id) }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        SheetThemePreviewBox(theme = theme)
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = theme.displayName,
                                    color = Color(0xFFE6EDF3),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                                if (theme.isCustom) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = Color(0xFF22D3EE).copy(alpha = 0.15f),
                                        border = BorderStroke(1.dp, Color(0xFF22D3EE).copy(alpha = 0.4f))
                                    ) {
                                        Text(
                                            text = "VSIX",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF22D3EE),
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isSelected) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF10B981).copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, Color(0xFF10B981))
                            ) {
                                Text(
                                    text = "Aktif",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF10B981),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        } else {
                            Button(
                                onClick = { onSelectTheme(theme.id) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF22D3EE).copy(alpha = 0.15f),
                                    contentColor = Color(0xFF22D3EE)
                                ),
                                shape = RoundedCornerShape(6.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("Pakai", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (theme.isCustom) {
                            IconButton(
                                onClick = { onDeleteCustomTheme(theme.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = "Hapus Tema",
                                    tint = Color(0xFFF43F5E),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FontsView(
    settings: EditorSettings,
    store: EditorSettingsStore
) {
    val context = LocalContext.current
    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val success = store.importCustomFont(context, uri)
            if (success) {
                Toast.makeText(context, "Font berhasil diimpor", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Gagal mengimpor font", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SheetLivePreviewCard(settings = settings)

        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2230)),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Preset Font",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFC9D1D9)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EditorFontPreset.entries.forEach { preset ->
                        val selected = settings.fontPreset == preset
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) Color(0xFF22D3EE).copy(alpha = 0.2f) else Color(0xFF141A24),
                            border = BorderStroke(
                                1.dp,
                                if (selected) Color(0xFF22D3EE) else Color.White.copy(alpha = 0.1f)
                            ),
                            modifier = Modifier.clickable {
                                store.update { it.copy(fontPreset = preset) }
                            }
                        ) {
                            Text(
                                text = preset.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) Color(0xFF22D3EE) else Color(0xFF8B949E),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Button(
                    onClick = { fontPickerLauncher.launch(arrayOf("*/*")) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF141A24),
                        contentColor = Color(0xFF22D3EE)
                    ),
                    border = BorderStroke(1.dp, Color(0xFF22D3EE).copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Rounded.UploadFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (settings.customFontPath != null) "Ganti Font Custom (.ttf/.otf)" else "Impor Font (.ttf/.otf)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (settings.fontPreset == EditorFontPreset.CUSTOM && settings.customFontPath != null) {
                    Text(
                        text = "File: ${settings.customFontPath}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF8B949E),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2230)),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ukuran Font",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFC9D1D9)
                    )
                    Text(
                        text = "%.1f sp".format(settings.fontSizeSp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF22D3EE)
                    )
                }
                Slider(
                    value = settings.fontSizeSp,
                    onValueChange = { newSize ->
                        store.update { it.copy(fontSizeSp = (newSize * 2).toInt() / 2f) }
                    },
                    valueRange = 10f..24f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF22D3EE),
                        activeTrackColor = Color(0xFF22D3EE),
                        inactiveTrackColor = Color(0xFF141A24)
                    )
                )
            }
        }

        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2230)),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Font Ligatures",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE6EDF3)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Gabungkan karakter simbol seperti =>, !=, == menjadi simbol ligature",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8B949E)
                    )
                }
                Switch(
                    checked = settings.fontLigatures,
                    onCheckedChange = { checked ->
                        store.update { it.copy(fontLigatures = checked) }
                    },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = Color(0xFF22D3EE),
                        checkedThumbColor = Color(0xFF141A24)
                    )
                )
            }
        }
    }
}

@Composable
private fun PluginsView(
    extensionList: List<Triple<ExtensionManifest, Boolean, Boolean>>,
    onToggleEnabled: (String, Boolean) -> Unit,
    onRunCommand: (String) -> Unit,
    onRefresh: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("Semua") }

    val filtered = extensionList.filter { (manifest, isEnabled, _) ->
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

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF1B2230),
                modifier = Modifier
                    .weight(1f)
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

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Scan ulang", tint = Color(0xFF22D3EE))
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf("Semua", "Aktif", "Kustom").forEach { filter ->
                val isSelected = selectedFilter == filter
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) Color(0xFF6366F1).copy(alpha = 0.2f) else Color(0xFF1B2230),
                    border = BorderStroke(1.dp, if (isSelected) Color(0xFF6366F1) else Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.clickable { selectedFilter = filter }
                ) {
                    Text(
                        text = filter,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) Color(0xFF818CF8) else Color(0xFF8B949E),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text("Tidak ada ekstensi yang cocok.", color = Color(0xFF8B949E), fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered) { (manifest, isEnabled, isActive) ->
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2230)),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SheetExtensionIconBox(manifest = manifest)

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
                                            color = Color.White.copy(alpha = 0.08f)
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
                                        text = getSheetLocalizedDescription(manifest),
                                        fontSize = 12.sp,
                                        color = Color(0xFFABB2BF),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Switch(
                                    checked = isEnabled,
                                    onCheckedChange = { isChecked ->
                                        onToggleEnabled(manifest.id, isChecked)
                                    },
                                    modifier = Modifier.scale(0.85f),
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color(0xFF141A24),
                                        checkedTrackColor = Color(0xFF10B981)
                                    )
                                )
                            }

                            if (isActive && manifest.contributes.commands.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    manifest.contributes.commands.forEach { cmd ->
                                        Button(
                                            onClick = { onRunCommand(cmd.id) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF10B981).copy(alpha = 0.15f),
                                                contentColor = Color(0xFF10B981)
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

        Spacer(modifier = Modifier.height(6.dp))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFF1B2230).copy(alpha = 0.6f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Info,
                    contentDescription = null,
                    tint = Color(0xFF6366F1),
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

@Composable
private fun LanguagesView(
    items: List<CustomLanguageItem>,
    onImportVsix: () -> Unit,
    onRefresh: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("Semua") }

    val filtered = items.filter { item ->
        val matchesFilter = when (selectedFilter) {
            "Snippet" -> item.type == LanguageItemType.SNIPPET
            "Bahasa" -> item.type == LanguageItemType.LANGUAGE_CONFIG
            "Grammar" -> item.type == LanguageItemType.GRAMMAR
            else -> true
        }
        val matchesQuery = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.subtitle.contains(searchQuery, ignoreCase = true) ||
                item.packageId.contains(searchQuery, ignoreCase = true)
        matchesFilter && matchesQuery
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF1B2230),
                modifier = Modifier
                    .weight(1f)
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
                                Text("Cari snippet & grammar...", color = Color(0xFF5C6370), fontSize = 13.sp)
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

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = Color(0xFF10B981))
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf("Semua", "Snippet", "Bahasa", "Grammar").forEach { filter ->
                val isSelected = selectedFilter == filter
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) Color(0xFF10B981).copy(alpha = 0.2f) else Color(0xFF1B2230),
                    border = BorderStroke(1.dp, if (isSelected) Color(0xFF10B981) else Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.clickable { selectedFilter = filter }
                ) {
                    Text(
                        text = filter,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) Color(0xFF10B981) else Color(0xFF8B949E),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (items.isEmpty()) "Belum ada snippet, config bahasa, atau grammar yang diimpor." else "Tidak ada item yang cocok.",
                    color = Color(0xFF8B949E),
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered) { item ->
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2230)),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = item.type.color.copy(alpha = 0.18f),
                                        border = BorderStroke(1.dp, item.type.color.copy(alpha = 0.5f))
                                    ) {
                                        Text(
                                            text = item.type.label,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = item.type.color,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = item.title,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color(0xFFF8F8F2),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = item.subtitle,
                                    fontSize = 11.sp,
                                    color = Color(0xFF8B949E),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = {
                                    item.onDelete()
                                    onRefresh()
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = "Hapus Item",
                                    tint = Color(0xFFF43F5E),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetExtensionIconBox(manifest: ExtensionManifest) {
    val (icon, tint, bgColor) = when (manifest.id) {
        "zooz.autopair" -> Triple(Icons.Rounded.Code, Color(0xFF22D3EE), Color(0xFF22D3EE).copy(alpha = 0.15f))
        "zooz.trim-whitespace" -> Triple(Icons.AutoMirrored.Rounded.FormatAlignLeft, Color(0xFFBD93F9), Color(0xFFBD93F9).copy(alpha = 0.15f))
        "zooz.json-formatter" -> Triple(Icons.Rounded.DataObject, Color(0xFFFFB86C), Color(0xFFFFB86C).copy(alpha = 0.15f))
        else -> Triple(Icons.Outlined.Extension, Color(0xFF10B981), Color(0xFF10B981).copy(alpha = 0.15f))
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

private fun getSheetLocalizedDescription(manifest: ExtensionManifest): String {
    return when (manifest.id) {
        "zooz.autopair" -> "Menutup tanda kurung/kutip otomatis & menjaga indentasi"
        "zooz.trim-whitespace" -> "Membersihkan spasi berlebih di akhir baris saat menyimpan"
        "zooz.json-formatter" -> "Merapikan format JSON (2 spasi) & validasi sintaks"
        else -> manifest.description.ifBlank { "Ekstensi kustom ZOOZ" }
    }
}

@Composable
private fun SheetThemePreviewBox(theme: EditorThemeModel) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(theme.bg))
            .border(1.dp, Color(theme.divider), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Color(theme.keyword))
            )
            Box(
                modifier = Modifier
                    .width(10.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(theme.function))
            )
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(Color(theme.literal))
            )
        }
    }
}

@Composable
private fun SheetLivePreviewCard(settings: EditorSettings) {
    val context = LocalContext.current
    val activeTheme = remember(settings.themeId) {
        EditorThemeModel.find(context, settings.themeId)
    }
    val fontFamily = remember(settings.fontPreset, settings.customFontPath) {
        FontFamily(EditorSettingsStore.loadTypeface(context, settings))
    }

    val codeLines = remember(activeTheme) {
        listOf(
            buildAnnotatedString {
                withStyle(SpanStyle(color = Color(activeTheme.comment))) { append("// Live Preview Font ZOOZ") }
            },
            buildAnnotatedString {
                withStyle(SpanStyle(color = Color(activeTheme.keyword))) { append("fun ") }
                withStyle(SpanStyle(color = Color(activeTheme.function))) { append("hello") }
                withStyle(SpanStyle(color = Color(activeTheme.textNormal))) { append("(): ") }
                withStyle(SpanStyle(color = Color(activeTheme.function))) { append("String") }
                withStyle(SpanStyle(color = Color(activeTheme.operator))) { append(" {") }
            },
            buildAnnotatedString {
                withStyle(SpanStyle(color = Color(activeTheme.keyword))) { append("    return ") }
                withStyle(SpanStyle(color = Color(activeTheme.literal))) { append("\"Hello World!\"") }
            },
            buildAnnotatedString {
                withStyle(SpanStyle(color = Color(activeTheme.operator))) { append("}") }
            }
        )
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(activeTheme.bg)),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            codeLines.forEachIndexed { index, lineText ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (settings.showLineNumbers) {
                        Text(
                            text = "${index + 1}",
                            fontSize = settings.fontSizeSp.sp,
                            lineHeight = (settings.fontSizeSp * settings.lineSpacingMultiplier).sp,
                            fontFamily = fontFamily,
                            color = Color(activeTheme.gutterText),
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Text(
                        text = lineText,
                        fontSize = settings.fontSizeSp.sp,
                        lineHeight = (settings.fontSizeSp * settings.lineSpacingMultiplier).sp,
                        fontFamily = fontFamily,
                        softWrap = settings.wordWrap,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private fun loadCustomLanguageItems(context: android.content.Context): List<CustomLanguageItem> {
    val result = mutableListOf<CustomLanguageItem>()

    val snippetsDir = File(context.filesDir, "zooz_editor_snippets")
    if (snippetsDir.exists() && snippetsDir.isDirectory) {
        snippetsDir.listFiles { f -> f.extension == "json" }?.forEach { file ->
            val packageId = file.nameWithoutExtension
            try {
                val jsonArr = JSONArray(file.readText())
                val count = jsonArr.length()
                val sampleLang = if (count > 0) jsonArr.getJSONObject(0).optString("language", "all") else "all"
                result.add(
                    CustomLanguageItem(
                        id = "snippet_$packageId",
                        title = packageId,
                        subtitle = "$count snippet • $sampleLang",
                        type = LanguageItemType.SNIPPET,
                        packageId = packageId,
                        onDelete = {
                            VsixSnippetImporter.deleteSnippetsByPackage(context, packageId)
                        }
                    )
                )
            } catch (_: Exception) {}
        }
    }

    val configDir = File(context.filesDir, "zooz_editor_langconfigs")
    if (configDir.exists() && configDir.isDirectory) {
        configDir.listFiles { f -> f.extension == "json" }?.forEach { file ->
            val langId = file.nameWithoutExtension
            val item = VsixLanguageConfigImporter.loadLanguageConfig(context, langId)
            if (item != null) {
                result.add(
                    CustomLanguageItem(
                        id = "langconfig_$langId",
                        title = "Config ${item.languageId.uppercase()}",
                        subtitle = "Komentar: ${item.lineComment ?: "N/A"} • ${item.autoClosingPairs.size} pair",
                        type = LanguageItemType.LANGUAGE_CONFIG,
                        packageId = item.languageId,
                        onDelete = {
                            file.delete()
                        }
                    )
                )
            }
        }
    }

    val grammarDir = File(context.filesDir, "zooz_editor_grammars")
    if (grammarDir.exists() && grammarDir.isDirectory) {
        grammarDir.listFiles { f -> f.extension == "json" }?.forEach { file ->
            val langId = file.nameWithoutExtension
            val item = VsixGrammarImporter.loadGrammar(context, langId)
            if (item != null) {
                result.add(
                    CustomLanguageItem(
                        id = "grammar_$langId",
                        title = "Grammar ${item.languageId.uppercase()}",
                        subtitle = "${item.scopeName.ifBlank { "default" }} • ${item.keywords.size} keyword",
                        type = LanguageItemType.GRAMMAR,
                        packageId = item.packageId,
                        onDelete = {
                            file.delete()
                        }
                    )
                )
            }
        }
    }

    return result
}
