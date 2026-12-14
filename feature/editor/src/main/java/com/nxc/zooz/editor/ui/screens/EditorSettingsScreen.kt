package com.nxc.zooz.editor.ui.screens

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.core.content.edit
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nxc.zooz.editor.model.*
import com.nxc.zooz.editor.storage.EditorSettingsStore
import com.nxc.zooz.editor.theme.EditorTheme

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

    var showThemeDialog by remember { mutableStateOf(false) }
    var showRunCommandsDialog by remember { mutableStateOf(false) }

    // Sync autoCloseBrackets with zooz.autopair extension preference on screen launch
    LaunchedEffect(Unit) {
        val extAutoPairEnabled = extPrefs.getBoolean("ext_enabled_zooz.autopair", true)
        if (extAutoPairEnabled != settings.autoCloseBrackets) {
            store.update { it.copy(autoCloseBrackets = extAutoPairEnabled) }
        }
    }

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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color(0xFF0D1117),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF161B22),
                    titleContentColor = Color(0xFFE6EDF3),
                    navigationIconContentColor = Color(0xFFE6EDF3),
                    actionIconContentColor = Color(0xFFE6EDF3)
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                    }
                },
                title = {
                    Text(
                        text = "Pengaturan Code Editor",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                actions = {
                    IconButton(onClick = {
                        store.resetToDefault()
                        extPrefs.edit { putBoolean("ext_enabled_zooz.autopair", true) }
                        Toast.makeText(context, "Pengaturan di-reset ke default", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset Default")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Live Preview Card
            LivePreviewCard(settings = settings)

            // Section 1: Tampilan & Font
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
                border = BorderStroke(1.dp, Color(0xFF21262D)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsSectionHeader(title = "Tampilan & Font")
                    HorizontalDivider(color = Color(0xFF21262D))

                    // Theme Color Picker Item
                    val currentTheme = remember(settings.themeId) {
                        EditorTheme.entries.firstOrNull { it.id == settings.themeId } ?: EditorTheme.DRACULA
                    }
                    Surface(
                        onClick = { showThemeDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF21262D),
                        border = BorderStroke(1.dp, Color(0xFF30363D)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ThemePreviewBox(theme = currentTheme)
                                Column {
                                    Text(
                                        text = "Tema Warna",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFFE6EDF3)
                                    )
                                    Text(
                                        text = currentTheme.displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF8B949E)
                                    )
                                }
                            }
                            Icon(
                                Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = Color(currentTheme.accent)
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0xFF21262D))

                    // Preset Font & Import Custom Font
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Preset Font",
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
                            EditorFontPreset.entries.forEach { preset ->
                                ZoozChoiceChip(
                                    selected = settings.fontPreset == preset,
                                    onClick = { store.update { it.copy(fontPreset = preset) } },
                                    label = preset.label
                                )
                            }
                        }

                        Button(
                            onClick = { fontPickerLauncher.launch(arrayOf("*/*")) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF21262D),
                                contentColor = Color(0xFF00E5CC)
                            ),
                            border = BorderStroke(1.dp, Color(0xFF30363D)),
                            shape = RoundedCornerShape(8.dp),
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
                                style = MaterialTheme.typography.bodyMedium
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

                    HorizontalDivider(color = Color(0xFF21262D))

                    // Font Size Slider
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ukuran Font",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFFC9D1D9)
                            )
                            Text(
                                text = "%.1f sp".format(settings.fontSizeSp),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF00E5CC)
                            )
                        }
                        Slider(
                            value = settings.fontSizeSp,
                            onValueChange = { newSize ->
                                store.update { it.copy(fontSizeSp = (newSize * 2).toInt() / 2f) }
                            },
                            valueRange = 10f..24f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFF00E5CC),
                                activeTrackColor = Color(0xFF00E5CC),
                                inactiveTrackColor = Color(0xFF30363D)
                            )
                        )
                    }

                    HorizontalDivider(color = Color(0xFF21262D))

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

                    HorizontalDivider(color = Color(0xFF21262D))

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

                    HorizontalDivider(color = Color(0xFF21262D))

                    // Toggles for Tampilan & Font
                    SettingsSwitchItem(
                        title = "Font Ligatures",
                        subtitle = "Gabungkan karakter simbol seperti =>, !=, == menjadi simbol ligature",
                        checked = settings.fontLigatures,
                        onCheckedChange = { checked -> store.update { it.copy(fontLigatures = checked) } }
                    )
                    HorizontalDivider(color = Color(0xFF21262D))

                    SettingsSwitchItem(
                        title = "Pinch-to-Zoom",
                        subtitle = "Perbesar atau perkecil teks menggunakan dua jari",
                        checked = settings.pinchToZoom,
                        onCheckedChange = { checked -> store.update { it.copy(pinchToZoom = checked) } }
                    )
                    HorizontalDivider(color = Color(0xFF21262D))

                    SettingsSwitchItem(
                        title = "Nomor Baris",
                        subtitle = "Tampilkan angka baris di margin kiri editor",
                        checked = settings.showLineNumbers,
                        onCheckedChange = { checked -> store.update { it.copy(showLineNumbers = checked) } }
                    )
                    HorizontalDivider(color = Color(0xFF21262D))

                    SettingsSwitchItem(
                        title = "Highlight Baris Aktif",
                        subtitle = "Sorot background baris tempat kursor berada",
                        checked = settings.highlightCurrentLine,
                        onCheckedChange = { checked -> store.update { it.copy(highlightCurrentLine = checked) } }
                    )
                    HorizontalDivider(color = Color(0xFF21262D))

                    SettingsSwitchItem(
                        title = "Render Whitespace",
                        subtitle = "Tampilkan karakter spasi dan tab sebagai titik/garis samar",
                        checked = settings.renderWhitespace,
                        onCheckedChange = { checked -> store.update { it.copy(renderWhitespace = checked) } }
                    )
                    HorizontalDivider(color = Color(0xFF21262D))

                    SettingsSwitchItem(
                        title = "Word Wrap",
                        subtitle = "Bungkus teks panjang agar muat di lebar layar",
                        checked = settings.wordWrap,
                        onCheckedChange = { checked -> store.update { it.copy(wordWrap = checked) } }
                    )
                    HorizontalDivider(color = Color(0xFF21262D))

                    SettingsSwitchItem(
                        title = "Sticky Scroll",
                        subtitle = "Sematkan nama fungsi atau kelas teratas di bagian atas layar saat scroll",
                        checked = settings.stickyScroll,
                        onCheckedChange = { checked -> store.update { it.copy(stickyScroll = checked) } }
                    )
                }
            }

            // Section 2: Mengetik & Keyboard
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
                border = BorderStroke(1.dp, Color(0xFF21262D)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsSectionHeader(title = "Mengetik & Keyboard")
                    HorizontalDivider(color = Color(0xFF21262D))

                    // Tab Size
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

                    HorizontalDivider(color = Color(0xFF21262D))

                    SettingsSwitchItem(
                        title = "Indentasi Menggunakan Spasi",
                        subtitle = "Konversi karakter Tab menjadi spasi sesuai ukuran tab",
                        checked = settings.useSpacesForTab,
                        onCheckedChange = { checked -> store.update { it.copy(useSpacesForTab = checked) } }
                    )
                    HorizontalDivider(color = Color(0xFF21262D))

                    SettingsSwitchItem(
                        title = "Auto-Close Kurung & Kutip",
                        subtitle = "Otomatis menutup (), [], {}, \"\", dan '' saat diketik (sinkron dengan zooz.autopair)",
                        checked = settings.autoCloseBrackets,
                        onCheckedChange = { checked ->
                            store.update { it.copy(autoCloseBrackets = checked) }
                            extPrefs.edit { putBoolean("ext_enabled_zooz.autopair", checked) }
                        }
                    )
                    HorizontalDivider(color = Color(0xFF21262D))

                    SettingsSwitchItem(
                        title = "Nonaktifkan Saran Keyboard",
                        subtitle = "Cegah autocorrect dan saran kata keyboard agar tidak mengganggu sintaks kode",
                        checked = settings.disableKeyboardSuggestions,
                        onCheckedChange = { checked -> store.update { it.copy(disableKeyboardSuggestions = checked) } }
                    )
                    HorizontalDivider(color = Color(0xFF21262D))

                    SettingsSwitchItem(
                        title = "Cursor Blink",
                        subtitle = "Aktifkan animasi kedip kursor teks",
                        checked = settings.cursorBlinkEnabled,
                        onCheckedChange = { checked -> store.update { it.copy(cursorBlinkEnabled = checked) } }
                    )
                }
            }

            // Section 3: Explorer & Alur Kerja
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
                border = BorderStroke(1.dp, Color(0xFF21262D)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsSectionHeader(title = "Explorer & Alur Kerja")
                    HorizontalDivider(color = Color(0xFF21262D))

                    SettingsSwitchItem(
                        title = "Tampilkan File Tersembunyi",
                        subtitle = "Tampilkan file dan folder berawalan titik (.gitignore, .env, dll)",
                        checked = settings.showHiddenFiles,
                        onCheckedChange = { checked -> store.update { it.copy(showHiddenFiles = checked) } }
                    )
                    HorizontalDivider(color = Color(0xFF21262D))

                    // Auto-Save Mode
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

                    HorizontalDivider(color = Color(0xFF21262D))

                    SettingsSwitchItem(
                        title = "Keep Screen On",
                        subtitle = "Jaga layar hp tetap menyala saat mengedit kode",
                        checked = settings.keepScreenOn,
                        onCheckedChange = { checked -> store.update { it.copy(keepScreenOn = checked) } }
                    )
                    HorizontalDivider(color = Color(0xFF21262D))

                    // Button Run Command per Ekstensi
                    OutlinedButton(
                        onClick = { showRunCommandsDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF00E5CC)),
                        border = BorderStroke(1.dp, Color(0xFF00E5CC)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Run Command per Ekstensi")
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Bottom Reset Button
            OutlinedButton(
                onClick = {
                    store.resetToDefault()
                    extPrefs.edit { putBoolean("ext_enabled_zooz.autopair", true) }
                    Toast.makeText(context, "Pengaturan di-reset ke default", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF5555)),
                border = BorderStroke(1.dp, Color(0xFFFF5555)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Reset Pengaturan ke Default")
            }
        }
    }

    if (showThemeDialog) {
        val currentTheme = remember(settings.themeId) {
            EditorTheme.entries.firstOrNull { it.id == settings.themeId } ?: EditorTheme.DRACULA
        }
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Pilih Tema Editor", color = Color(0xFFE6EDF3)) },
            containerColor = Color(0xFF161B22),
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    EditorTheme.entries.forEach { theme ->
                        Surface(
                            onClick = {
                                store.update { it.copy(themeId = theme.id) }
                                EditorTheme.save(context, theme)
                                showThemeDialog = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (theme == currentTheme) Color(0xFF21262D) else Color(0xFF0D1117),
                            border = BorderStroke(
                                1.dp,
                                if (theme == currentTheme) Color(0xFF00E5CC) else Color(0xFF30363D)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ThemePreviewBox(theme = theme)
                                Text(
                                    text = theme.displayName,
                                    color = Color(0xFFE6EDF3),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (theme == currentTheme) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("Tutup", color = Color(0xFF00E5CC))
                }
            }
        )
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
private fun LivePreviewCard(settings: EditorSettings) {
    val context = LocalContext.current
    val activeTheme = remember(settings.themeId) {
        EditorTheme.entries.firstOrNull { it.id == settings.themeId } ?: EditorTheme.DRACULA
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
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(activeTheme.bg)),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(activeTheme.divider), RoundedCornerShape(14.dp))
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
private fun ThemePreviewBox(theme: EditorTheme) {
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
private fun ZoozChoiceChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) Color(0xFF00E5CC).copy(alpha = 0.18f) else Color(0xFF21262D),
        border = BorderStroke(
            1.dp,
            if (selected) Color(0xFF00E5CC) else Color(0xFF30363D)
        ),
        modifier = modifier.height(34.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                ),
                color = if (selected) Color(0xFF00E5CC) else Color(0xFFC9D1D9)
            )
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF00E5CC)
    )
}

@Composable
private fun SettingsSwitchItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFE6EDF3)
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8B949E)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF0D1117),
                checkedTrackColor = Color(0xFF00E5CC),
                uncheckedThumbColor = Color(0xFF8B949E),
                uncheckedTrackColor = Color(0xFF21262D),
                uncheckedBorderColor = Color(0xFF30363D)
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
    var commands by remember(currentCommands) { mutableStateOf(currentCommands.toMap()) }
    var extInput by remember { mutableStateOf("") }
    var cmdInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161B22),
        title = { Text("Run Command per Ekstensi", color = Color(0xFFE6EDF3)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Gunakan {file} sebagai placeholder path file yang dieksekusi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8B949E)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = extInput,
                        onValueChange = { extInput = it },
                        placeholder = { Text("Ekstensi (py)", color = Color(0xFF8B949E), fontSize = 12.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFFE6EDF3),
                            unfocusedTextColor = Color(0xFFE6EDF3),
                            focusedBorderColor = Color(0xFF00E5CC),
                            unfocusedBorderColor = Color(0xFF30363D)
                        ),
                        modifier = Modifier.weight(0.35f)
                    )
                    OutlinedTextField(
                        value = cmdInput,
                        onValueChange = { cmdInput = it },
                        placeholder = { Text("Command (python3 {file})", color = Color(0xFF8B949E), fontSize = 12.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFFE6EDF3),
                            unfocusedTextColor = Color(0xFFE6EDF3),
                            focusedBorderColor = Color(0xFF00E5CC),
                            unfocusedBorderColor = Color(0xFF30363D)
                        ),
                        modifier = Modifier.weight(0.65f)
                    )
                }

                Button(
                    onClick = {
                        val cleanExt = extInput.trim().lowercase().removePrefix(".")
                        val cleanCmd = cmdInput.trim()
                        if (cleanExt.isNotBlank() && cleanCmd.isNotBlank()) {
                            commands = commands + (cleanExt to cleanCmd)
                            extInput = ""
                            cmdInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5CC), contentColor = Color(0xFF0D1117)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Tambah / Update Mapping", fontWeight = FontWeight.Bold)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    commands.forEach { (ext, cmd) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF21262D),
                            border = BorderStroke(1.dp, Color(0xFF30363D)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ".$ext",
                                        color = Color(0xFF00E5CC),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        text = cmd,
                                        color = Color(0xFFE6EDF3),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { commands = commands - ext },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Hapus", tint = Color(0xFFFF5555), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                TextButton(
                    onClick = { commands = EditorSettings.DEFAULT_RUN_COMMANDS },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Reset ke Default", color = Color(0xFF8B949E), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(commands) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5CC), contentColor = Color(0xFF0D1117)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = Color(0xFF8B949E))
            }
        }
    )
}
