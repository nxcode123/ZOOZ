package com.nxc.zooz.editor.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nxc.zooz.core.components.ZoozBrandFooter
import com.nxc.zooz.core.theme.ZoozBrandFont
import com.nxc.zooz.editor.model.*
import com.nxc.zooz.editor.storage.EditorSettingsStore
import com.nxc.zooz.editor.theme.EditorThemeModel

enum class EditorSettingsCategory(val title: String) {
    DISPLAY_BEHAVIOR("Perilaku Tampilan"),
    TYPING_KEYBOARD("Mengetik & Keyboard"),
    EXPLORER_WORKFLOW("Explorer & Alur Kerja")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val store = remember { EditorSettingsStore.getInstance(context) }
    val settings by store.settingsState.collectAsStateWithLifecycle()
    val extPrefs = remember { context.getSharedPreferences("zooz_extensions_prefs", Context.MODE_PRIVATE) }

    var activeCategory by remember { mutableStateOf<EditorSettingsCategory?>(null) }
    var showRunCommandsDialog by remember { mutableStateOf(false) }

    // Sync autoCloseBrackets with zooz.autopair extension preference on screen launch
    LaunchedEffect(Unit) {
        val extAutoPairEnabled = extPrefs.getBoolean("ext_enabled_zooz.autopair", true)
        if (extAutoPairEnabled != settings.autoCloseBrackets) {
            store.update { it.copy(autoCloseBrackets = extAutoPairEnabled) }
        }
    }

    BackHandler(enabled = activeCategory != null) {
        activeCategory = null
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color(0xFF0D1117),
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFF161B22),
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color(0xFF22D3EE),
                        actionIconContentColor = Color(0xFFE6EDF3)
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                if (activeCategory != null) {
                                    activeCategory = null
                                } else {
                                    onBack()
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                        }
                    },
                    title = {
                        Text(
                            text = activeCategory?.title ?: "Pengaturan Code Editor",
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = ZoozBrandFont,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        if (activeCategory == null) {
                            IconButton(onClick = {
                                store.resetToDefault()
                                extPrefs.edit { putBoolean("ext_enabled_zooz.autopair", true) }
                                Toast.makeText(context, "Pengaturan di-reset ke default", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset Default", tint = Color(0xFFF43F5E))
                            }
                        }
                    }
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 1.dp)
            }
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val minScreenHeight = this.maxHeight

            if (activeCategory == null) {
                // Main Screen
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minScreenHeight)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Live Preview Card
                        LivePreviewCard(settings = settings)

                        // Category 1: Perilaku Tampilan
                        EditorSettingsCategoryCard(
                            title = "Perilaku Tampilan",
                            summary = "Spasi Baris • Print Margin • Zoom & Nomor Baris",
                            icon = Icons.Outlined.Palette,
                            accentColor = Color(0xFF22D3EE),
                            onClick = { activeCategory = EditorSettingsCategory.DISPLAY_BEHAVIOR }
                        )

                        // Category 2: Mengetik & Keyboard
                        EditorSettingsCategoryCard(
                            title = "Mengetik & Keyboard",
                            summary = "Tab ${settings.tabSize} spasi • Auto-Close • Cursor",
                            icon = Icons.Outlined.Keyboard,
                            accentColor = Color(0xFF2DD4BF),
                            onClick = { activeCategory = EditorSettingsCategory.TYPING_KEYBOARD }
                        )

                        // Category 3: Explorer & Alur Kerja
                        EditorSettingsCategoryCard(
                            title = "Explorer & Alur Kerja",
                            summary = "Auto-Save: ${settings.autoSaveMode.label} • Run Command",
                            icon = Icons.Outlined.FolderOpen,
                            accentColor = Color(0xFF6366F1),
                            onClick = { activeCategory = EditorSettingsCategory.EXPLORER_WORKFLOW }
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        // Reset Button
                        OutlinedButton(
                            onClick = {
                                store.resetToDefault()
                                extPrefs.edit { putBoolean("ext_enabled_zooz.autopair", true) }
                                Toast.makeText(context, "Pengaturan di-reset ke default", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF43F5E)),
                            border = BorderStroke(1.dp, Color(0xFFF43F5E)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Reset Pengaturan ke Default", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    ZoozBrandFooter(
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
            } else {
                // Sub-Panel Detail
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minScreenHeight)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        when (activeCategory) {
                            EditorSettingsCategory.DISPLAY_BEHAVIOR -> {
                                LivePreviewCard(settings = settings)

                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        SettingsSectionHeader(title = "Perilaku Tampilan")
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        // Line Spacing Multiplier
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "Spasi Baris",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = Color(0xFFC9D1D9)
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                listOf(
                                                    1.0f to "Rapat 1.0x",
                                                    1.25f to "Normal 1.25x",
                                                    1.5f to "Lega 1.5x"
                                                ).forEach { (mult, label) ->
                                                    ZoozChoiceChip(
                                                        selected = settings.lineSpacingMultiplier == mult,
                                                        onClick = { store.update { it.copy(lineSpacingMultiplier = mult) } },
                                                        label = label
                                                    )
                                                }
                                            }
                                        }

                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        // Print Margin
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "Print Margin",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = Color(0xFFC9D1D9)
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                listOf(
                                                    0 to "Off",
                                                    80 to "80 Kolom",
                                                    100 to "100 Kolom",
                                                    120 to "120 Kolom"
                                                ).forEach { (col, label) ->
                                                    ZoozChoiceChip(
                                                        selected = settings.printMarginColumn == col,
                                                        onClick = { store.update { it.copy(printMarginColumn = col) } },
                                                        label = label
                                                    )
                                                }
                                            }
                                        }

                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        SettingsSwitchItem(
                                            title = "Pinch-to-Zoom",
                                            subtitle = "Perbesar atau perkecil teks menggunakan dua jari",
                                            checked = settings.pinchToZoom,
                                            onCheckedChange = { checked -> store.update { it.copy(pinchToZoom = checked) } }
                                        )
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        SettingsSwitchItem(
                                            title = "Nomor Baris",
                                            subtitle = "Tampilkan angka baris di margin kiri editor",
                                            checked = settings.showLineNumbers,
                                            onCheckedChange = { checked -> store.update { it.copy(showLineNumbers = checked) } }
                                        )
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        SettingsSwitchItem(
                                            title = "Highlight Baris Aktif",
                                            subtitle = "Sorot background baris tempat kursor berada",
                                            checked = settings.highlightCurrentLine,
                                            onCheckedChange = { checked -> store.update { it.copy(highlightCurrentLine = checked) } }
                                        )
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        SettingsSwitchItem(
                                            title = "Render Whitespace",
                                            subtitle = "Tampilkan karakter spasi dan tab sebagai titik/garis samar",
                                            checked = settings.renderWhitespace,
                                            onCheckedChange = { checked -> store.update { it.copy(renderWhitespace = checked) } }
                                        )
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        SettingsSwitchItem(
                                            title = "Word Wrap",
                                            subtitle = "Bungkus teks panjang agar muat di lebar layar",
                                            checked = settings.wordWrap,
                                            onCheckedChange = { checked -> store.update { it.copy(wordWrap = checked) } }
                                        )
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        SettingsSwitchItem(
                                            title = "Sticky Scroll",
                                            subtitle = "Sematkan nama fungsi atau kelas teratas di bagian atas layar saat scroll",
                                            checked = settings.stickyScroll,
                                            onCheckedChange = { checked -> store.update { it.copy(stickyScroll = checked) } }
                                        )
                                    }
                                }
                            }

                            EditorSettingsCategory.TYPING_KEYBOARD -> {
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        SettingsSectionHeader(title = "Mengetik & Keyboard")
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "Ukuran Tab",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = Color(0xFFC9D1D9)
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                listOf(2, 4, 8).forEach { size ->
                                                    ZoozChoiceChip(
                                                        selected = settings.tabSize == size,
                                                        onClick = { store.update { it.copy(tabSize = size) } },
                                                        label = "$size spasi"
                                                    )
                                                }
                                            }
                                        }

                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        SettingsSwitchItem(
                                            title = "Indentasi Menggunakan Spasi",
                                            subtitle = "Konversi karakter Tab menjadi spasi sesuai ukuran tab",
                                            checked = settings.useSpacesForTab,
                                            onCheckedChange = { checked -> store.update { it.copy(useSpacesForTab = checked) } }
                                        )
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        SettingsSwitchItem(
                                            title = "Auto-Close Kurung & Kutip",
                                            subtitle = "Otomatis menutup (), [], {}, \"\", dan '' saat diketik (sinkron dengan zooz.autopair)",
                                            checked = settings.autoCloseBrackets,
                                            onCheckedChange = { checked ->
                                                store.update { it.copy(autoCloseBrackets = checked) }
                                                extPrefs.edit { putBoolean("ext_enabled_zooz.autopair", checked) }
                                            }
                                        )
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        SettingsSwitchItem(
                                            title = "Nonaktifkan Saran Keyboard",
                                            subtitle = "Cegah autocorrect dan saran kata keyboard agar tidak mengganggu sintaks kode",
                                            checked = settings.disableKeyboardSuggestions,
                                            onCheckedChange = { checked -> store.update { it.copy(disableKeyboardSuggestions = checked) } }
                                        )
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        SettingsSwitchItem(
                                            title = "Cursor Blink",
                                            subtitle = "Aktifkan animasi kedip kursor teks",
                                            checked = settings.cursorBlinkEnabled,
                                            onCheckedChange = { checked -> store.update { it.copy(cursorBlinkEnabled = checked) } }
                                        )
                                    }
                                }
                            }

                            EditorSettingsCategory.EXPLORER_WORKFLOW -> {
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        SettingsSectionHeader(title = "Explorer & Alur Kerja")
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        SettingsSwitchItem(
                                            title = "Tampilkan File Tersembunyi",
                                            subtitle = "Tampilkan file dan folder berawalan titik (.gitignore, .env, dll)",
                                            checked = settings.showHiddenFiles,
                                            onCheckedChange = { checked -> store.update { it.copy(showHiddenFiles = checked) } }
                                        )
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "Mode Auto-Save",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = Color(0xFFC9D1D9)
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                AutoSaveMode.entries.forEach { mode ->
                                                    ZoozChoiceChip(
                                                        selected = settings.autoSaveMode == mode,
                                                        onClick = { store.update { it.copy(autoSaveMode = mode) } },
                                                        label = mode.label
                                                    )
                                                }
                                            }
                                        }

                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        SettingsSwitchItem(
                                            title = "Keep Screen On",
                                            subtitle = "Jaga layar hp tetap menyala saat mengedit kode",
                                            checked = settings.keepScreenOn,
                                            onCheckedChange = { checked -> store.update { it.copy(keepScreenOn = checked) } }
                                        )
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                                        OutlinedButton(
                                            onClick = { showRunCommandsDialog = true },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF22D3EE)),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Run Command per Ekstensi")
                                        }
                                    }
                                }
                            }

                            null -> {}
                        }
                    }

                    ZoozBrandFooter(
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
            }
        }
    }

    if (showRunCommandsDialog) {
        CustomRunCommandsDialog(
            currentCommands = settings.customRunCommands,
            onDismiss = { showRunCommandsDialog = false },
            onSave = { updatedCommands ->
                store.update { it.copy(customRunCommands = updatedCommands) }
                showRunCommandsDialog = false
            }
        )
    }
}

@Composable
private fun EditorSettingsCategoryCard(
    title: String,
    summary: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF141A24)
        ),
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
                    .size(42.dp)
                    .background(accentColor.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp))
                    .border(1.dp, accentColor.copy(alpha = 0.6f), shape = RoundedCornerShape(10.dp)),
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
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = ZoozBrandFont,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = summary,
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
                tint = Color(0xFF60A5FA).copy(alpha = 0.8f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun LivePreviewCard(settings: EditorSettings) {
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
                withStyle(SpanStyle(color = Color(activeTheme.comment))) {
                    append("// Live Preview Kode Editor ZOOZ")
                }
            },
            buildAnnotatedString {
                withStyle(SpanStyle(color = Color(activeTheme.keyword))) { append("fun ") }
                withStyle(SpanStyle(color = Color(activeTheme.function))) { append("hitungTotal") }
                withStyle(SpanStyle(color = Color(activeTheme.textNormal))) { append("(jumlah: ") }
                withStyle(SpanStyle(color = Color(activeTheme.function))) { append("Int") }
                withStyle(SpanStyle(color = Color(activeTheme.textNormal))) { append("): ") }
                withStyle(SpanStyle(color = Color(activeTheme.function))) { append("Double") }
                withStyle(SpanStyle(color = Color(activeTheme.operator))) { append(" {") }
            },
            buildAnnotatedString {
                withStyle(SpanStyle(color = Color(activeTheme.keyword))) { append("    val ") }
                withStyle(SpanStyle(color = Color(activeTheme.textNormal))) { append("ppn ") }
                withStyle(SpanStyle(color = Color(activeTheme.operator))) { append("= ") }
                withStyle(SpanStyle(color = Color(activeTheme.literal))) { append("0.11") }
                withStyle(SpanStyle(color = Color(activeTheme.comment))) { append(" // 11% pajak") }
            },
            buildAnnotatedString {
                withStyle(SpanStyle(color = Color(activeTheme.keyword))) { append("    val ") }
                withStyle(SpanStyle(color = Color(activeTheme.textNormal))) { append("harga ") }
                withStyle(SpanStyle(color = Color(activeTheme.operator))) { append("= ") }
                withStyle(SpanStyle(color = Color(activeTheme.literal))) { append("25000.0") }
            },
            buildAnnotatedString {
                withStyle(SpanStyle(color = Color(activeTheme.keyword))) { append("    return ") }
                withStyle(SpanStyle(color = Color(activeTheme.textNormal))) { append("jumlah ") }
                withStyle(SpanStyle(color = Color(activeTheme.operator))) { append("* ") }
                withStyle(SpanStyle(color = Color(activeTheme.textNormal))) { append("harga ") }
                withStyle(SpanStyle(color = Color(activeTheme.operator))) { append("* (") }
                withStyle(SpanStyle(color = Color(activeTheme.literal))) { append("1.0") }
                withStyle(SpanStyle(color = Color(activeTheme.operator))) { append(" + ") }
                withStyle(SpanStyle(color = Color(activeTheme.textNormal))) { append("ppn") }
                withStyle(SpanStyle(color = Color(activeTheme.operator))) { append(")") }
            },
            buildAnnotatedString {
                withStyle(SpanStyle(color = Color(activeTheme.operator))) { append("}") }
            }
        )
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(activeTheme.bg)),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(activeTheme.currentLine))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(activeTheme.accent))
                    )
                    Text(
                        text = "LIVE PREVIEW (${activeTheme.displayName})",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        ),
                        color = Color(activeTheme.accent)
                    )
                }
                Text(
                    text = "${settings.fontPreset.label} • %.1f sp".format(settings.fontSizeSp),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(activeTheme.gutterText)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
            ) {
                codeLines.forEachIndexed { index, lineText ->
                    val isCurrentLine = (index == 2) && settings.highlightCurrentLine
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isCurrentLine) Modifier.background(Color(activeTheme.currentLine))
                                else Modifier
                            )
                            .padding(horizontal = 12.dp, vertical = 2.dp),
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
                                modifier = Modifier.width(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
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
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontFamily = ZoozBrandFont,
        fontWeight = FontWeight.Bold,
        color = Color(0xFFE6EDF3)
    )
}

@Composable
private fun ZoozChoiceChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) Color(0xFF22D3EE).copy(alpha = 0.2f) else Color(0xFF0D1117),
        border = BorderStroke(
            1.dp,
            if (selected) Color(0xFF22D3EE) else Color.White.copy(alpha = 0.08f)
        ),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) Color(0xFF22D3EE) else Color(0xFF8B949E),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun SettingsSwitchItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFE6EDF3)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF8B949E)
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF0D1117),
                checkedTrackColor = Color(0xFF22D3EE),
                uncheckedThumbColor = Color(0xFF8B949E),
                uncheckedTrackColor = Color(0xFF21262D)
            )
        )
    }
}

@Composable
private fun CustomRunCommandsDialog(
    currentCommands: Map<String, String>,
    onDismiss: () -> Unit,
    onSave: (Map<String, String>) -> Unit
) {
    val commandsMap = remember { mutableStateMapOf<String, String>().apply { putAll(currentCommands) } }
    var newKey by remember { mutableStateOf("") }
    var newVal by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Run Command per Ekstensi", color = Color(0xFFE6EDF3), fontFamily = ZoozBrandFont) },
        containerColor = Color(0xFF161B22),
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                if (commandsMap.isEmpty()) {
                    Text("Belum ada custom run command.", color = Color(0xFF8B949E), fontSize = 13.sp)
                } else {
                    commandsMap.forEach { (k, v) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(k, color = Color(0xFF22D3EE), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(v, color = Color(0xFF8B949E), fontSize = 11.sp)
                            }
                            IconButton(onClick = {
                                commandsMap.remove(k)
                            }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Hapus", tint = Color(0xFFF43F5E), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                OutlinedTextField(
                    value = newKey,
                    onValueChange = { newKey = it },
                    placeholder = { Text("ID Ekstensi/Command", color = Color(0xFF8B949E)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newVal,
                    onValueChange = { newVal = it },
                    placeholder = { Text("Command Script", color = Color(0xFF8B949E)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (newKey.isNotBlank() && newVal.isNotBlank()) {
                            commandsMap[newKey] = newVal
                            newKey = ""
                            newVal = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22D3EE), contentColor = Color(0xFF0D1117))
                ) {
                    Text("Tambah Command", fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(commandsMap) }) {
                Text("Simpan", color = Color(0xFF22D3EE))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = Color(0xFF8B949E))
            }
        }
    )
}
