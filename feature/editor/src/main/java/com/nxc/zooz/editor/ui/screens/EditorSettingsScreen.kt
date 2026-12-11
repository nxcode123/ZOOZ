package com.nxc.zooz.editor.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nxc.zooz.editor.data.settings.EditorSettingsStore
import com.nxc.zooz.editor.domain.model.AutoSaveMode
import com.nxc.zooz.editor.domain.model.EditorFontPreset
import com.nxc.zooz.editor.domain.model.EditorSettings
import com.nxc.zooz.editor.ui.components.SoraEditorView
import com.nxc.zooz.editor.ui.theme.EditorTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val store = remember { EditorSettingsStore.getInstance(context) }
    val settings by store.settingsState.collectAsStateWithLifecycle()

    var showThemeDialog by remember { mutableStateOf(false) }
    var showSymbolDialog by remember { mutableStateOf(false) }
    var showRunCommandsDialog by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Live Preview Card
            LivePreviewCard(settings = settings)

            // Section 1: Tampilan & Font
            SettingsSectionHeader(title = "Tampilan & Font")

            // Theme Color Picker Item
            val currentTheme = remember(settings.themeId) {
                EditorTheme.entries.firstOrNull { it.id == settings.themeId } ?: EditorTheme.DRACULA
            }
            Surface(
                onClick = { showThemeDialog = true },
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF161B22),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(currentTheme.bg))
                                .border(1.dp, Color(currentTheme.accent), RoundedCornerShape(6.dp))
                        )
                        Column {
                            Text(
                                text = "Tema Warna",
                                style = MaterialTheme.typography.bodyMedium,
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

            // Font Preset & Import Custom Font
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Preset Font",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFC9D1D9)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EditorFontPreset.entries.forEach { preset ->
                        val selected = settings.fontPreset == preset
                        FilterChip(
                            selected = selected,
                            onClick = { store.update { it.copy(fontPreset = preset) } },
                            label = { Text(preset.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF00E5CC),
                                selectedLabelColor = Color(0xFF0D1117),
                                containerColor = Color(0xFF21262D),
                                labelColor = Color(0xFFC9D1D9)
                            )
                        )
                    }
                }

                Button(
                    onClick = { fontPickerLauncher.launch(arrayOf("*/*")) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF21262D),
                        contentColor = Color(0xFF00E5CC)
                    ),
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

            // Line Spacing Multiplier
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Spasi Baris",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFC9D1D9)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        1.0f to "Rapat 1.0x",
                        1.25f to "Normal 1.25x",
                        1.5f to "Lega 1.5x"
                    ).forEach { (mult, label) ->
                        val selected = (settings.lineSpacingMultiplier == mult)
                        FilterChip(
                            selected = selected,
                            onClick = { store.update { it.copy(lineSpacingMultiplier = mult) } },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF00E5CC),
                                selectedLabelColor = Color(0xFF0D1117),
                                containerColor = Color(0xFF21262D),
                                labelColor = Color(0xFFC9D1D9)
                            )
                        )
                    }
                }
            }

            SettingsSwitchItem(
                title = "Font Ligatures",
                subtitle = "Gabungkan karakter simbol seperti =>, !=, == menjadi simbol ligature",
                checked = settings.fontLigatures,
                onCheckedChange = { checked -> store.update { it.copy(fontLigatures = checked) } }
            )

            SettingsSwitchItem(
                title = "Pinch-to-Zoom",
                subtitle = "Perbesar atau perkecil teks menggunakan dua jari",
                checked = settings.pinchToZoom,
                onCheckedChange = { checked -> store.update { it.copy(pinchToZoom = checked) } }
            )

            SettingsSwitchItem(
                title = "Nomor Baris",
                subtitle = "Tampilkan angka baris di margin kiri editor",
                checked = settings.showLineNumbers,
                onCheckedChange = { checked -> store.update { it.copy(showLineNumbers = checked) } }
            )

            SettingsSwitchItem(
                title = "Highlight Baris Aktif",
                subtitle = "Sorot background baris tempat kursor berada",
                checked = settings.highlightCurrentLine,
                onCheckedChange = { checked -> store.update { it.copy(highlightCurrentLine = checked) } }
            )

            SettingsSwitchItem(
                title = "Render Whitespace",
                subtitle = "Tampilkan karakter spasi dan tab sebagai titik/garis samar",
                checked = settings.renderWhitespace,
                onCheckedChange = { checked -> store.update { it.copy(renderWhitespace = checked) } }
            )


            SettingsSwitchItem(
                title = "Word Wrap",
                subtitle = "Bungkus teks panjang agar muat di lebar layar",
                checked = settings.wordWrap,
                onCheckedChange = { checked -> store.update { it.copy(wordWrap = checked) } }
            )

            SettingsSwitchItem(
                title = "Sticky Scroll",
                subtitle = "Sematkan nama fungsi atau kelas teratas di bagian atas layar saat scroll",
                checked = settings.stickyScroll,
                onCheckedChange = { checked -> store.update { it.copy(stickyScroll = checked) } }
            )

            // Print Margin Column
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Print Margin",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFC9D1D9)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        0 to "Off",
                        80 to "80 Kolom",
                        100 to "100 Kolom",
                        120 to "120 Kolom"
                    ).forEach { (col, label) ->
                        val selected = (settings.printMarginColumn == col)
                        FilterChip(
                            selected = selected,
                            onClick = { store.update { it.copy(printMarginColumn = col) } },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF00E5CC),
                                selectedLabelColor = Color(0xFF0D1117),
                                containerColor = Color(0xFF21262D),
                                labelColor = Color(0xFFC9D1D9)
                            )
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF21262D))

            // Section 2: Mengetik & Keyboard
            SettingsSectionHeader(title = "Mengetik & Keyboard")

            // Tab Size
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Ukuran Tab",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFC9D1D9)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(2, 4, 8).forEach { size ->
                        val selected = settings.tabSize == size
                        FilterChip(
                            selected = selected,
                            onClick = { store.update { it.copy(tabSize = size) } },
                            label = { Text("$size karakter") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF00E5CC),
                                selectedLabelColor = Color(0xFF0D1117),
                                containerColor = Color(0xFF21262D),
                                labelColor = Color(0xFFC9D1D9)
                            )
                        )
                    }
                }
            }

            SettingsSwitchItem(
                title = "Indentasi Menggunakan Spasi",
                subtitle = "Konversi karakter Tab menjadi spasi sesuai ukuran tab",
                checked = settings.useSpacesForTab,
                onCheckedChange = { checked -> store.update { it.copy(useSpacesForTab = checked) } }
            )

            SettingsSwitchItem(
                title = "Auto-Close Kurung & Kutip",
                subtitle = "Otomatis menutup (), [], {}, \"\", dan '' saat diketik",
                checked = settings.autoCloseBrackets,
                onCheckedChange = { checked -> store.update { it.copy(autoCloseBrackets = checked) } }
            )

            SettingsSwitchItem(
                title = "Nonaktifkan Saran Keyboard",
                subtitle = "Cegah autocorrect dan saran kata keyboard agar tidak mengganggu sintaks kode",
                checked = settings.disableKeyboardSuggestions,
                onCheckedChange = { checked -> store.update { it.copy(disableKeyboardSuggestions = checked) } }
            )

            SettingsSwitchItem(
                title = "Cursor Blink",
                subtitle = "Aktifkan animasi kedip kursor teks",
                checked = settings.cursorBlinkEnabled,
                onCheckedChange = { checked -> store.update { it.copy(cursorBlinkEnabled = checked) } }
            )

            SettingsSwitchItem(
                title = "Tampilkan Symbol Bar",
                subtitle = "Tampilkan bar pintasan simbol di atas keyboard",
                checked = settings.showSymbolBar,
                onCheckedChange = { checked -> store.update { it.copy(showSymbolBar = checked) } }
            )

            // Button Kustomisasi Symbol Bar
            OutlinedButton(
                onClick = { showSymbolDialog = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF00E5CC)),
                border = BorderStroke(1.dp, Color(0xFF00E5CC)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Keyboard, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Kustomisasi Symbol Bar")
            }

            HorizontalDivider(color = Color(0xFF21262D))

            // Section 3: Explorer & Alur Kerja
            SettingsSectionHeader(title = "Explorer & Alur Kerja")

            SettingsSwitchItem(
                title = "Tampilkan File Tersembunyi",
                subtitle = "Tampilkan file dan folder berawalan titik (.gitignore, .env, dll)",
                checked = settings.showHiddenFiles,
                onCheckedChange = { checked -> store.update { it.copy(showHiddenFiles = checked) } }
            )

            // Auto-Save Mode
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Mode Auto-Save",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFC9D1D9)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AutoSaveMode.entries.forEach { mode ->
                        val selected = settings.autoSaveMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { store.update { it.copy(autoSaveMode = mode) } },
                            label = { Text(mode.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF00E5CC),
                                selectedLabelColor = Color(0xFF0D1117),
                                containerColor = Color(0xFF21262D),
                                labelColor = Color(0xFFC9D1D9)
                            )
                        )
                    }
                }
            }

            SettingsSwitchItem(
                title = "Keep Screen On",
                subtitle = "Jaga layar hp tetap menyala saat mengedit kode",
                checked = settings.keepScreenOn,
                onCheckedChange = { checked -> store.update { it.copy(keepScreenOn = checked) } }
            )

            // Button Run Command per Ekstensi
            OutlinedButton(
                onClick = { showRunCommandsDialog = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF00E5CC)),
                border = BorderStroke(1.dp, Color(0xFF00E5CC)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Run Command per Ekstensi")
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Bottom Reset Button
            OutlinedButton(
                onClick = {
                    store.resetToDefault()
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
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(theme.bg))
                                        .border(1.dp, Color(theme.accent), RoundedCornerShape(4.dp))
                                )
                                Text(
                                    text = theme.displayName,
                                    color = Color(0xFFE6EDF3),
                                    style = MaterialTheme.typography.bodyMedium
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

    if (showSymbolDialog) {
        CustomSymbolBarDialog(
            currentSymbols = settings.customSymbols,
            onDismiss = { showSymbolDialog = false },
            onSave = { updatedSymbols ->
                store.update { it.copy(customSymbols = updatedSymbols) }
                showSymbolDialog = false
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
    val activeTheme = remember(settings.themeId) {
        EditorTheme.entries.firstOrNull { it.id == settings.themeId } ?: EditorTheme.DRACULA
    }

    val snippet = """fun main() {
    val zooz = "Code Editor"
    println("Hello, ${'$'}zooz!")
    for (i in 1..3) {
        // Live preview active
    }
}"""

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(activeTheme.bg)),
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .border(1.dp, Color(activeTheme.divider), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(activeTheme.currentLine))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LIVE PREVIEW (${activeTheme.displayName})",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(activeTheme.accent)
                )
                Text(
                    text = "${settings.fontPreset.label} • %.1f sp".format(settings.fontSizeSp),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(activeTheme.gutterText)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                SoraEditorView(
                    filePath = "preview.kt",
                    content = snippet,
                    theme = activeTheme,
                    settings = settings,
                    onContentChange = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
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
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFE6EDF3)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF8B949E)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF0D1117),
                checkedTrackColor = Color(0xFF00E5CC),
                uncheckedThumbColor = Color(0xFF8B949E),
                uncheckedTrackColor = Color(0xFF21262D)
            )
        )
    }
}

@Composable
private fun CustomSymbolBarDialog(
    currentSymbols: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit
) {
    var symbols by remember(currentSymbols) { mutableStateOf(currentSymbols.toList()) }
    var newSymbol by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161B22),
        title = { Text("Kustomisasi Symbol Bar", color = Color(0xFFE6EDF3)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Add new symbol row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newSymbol,
                        onValueChange = { newSymbol = it },
                        placeholder = { Text("Simbol (misal: =>)", color = Color(0xFF8B949E)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFFE6EDF3),
                            unfocusedTextColor = Color(0xFFE6EDF3),
                            focusedBorderColor = Color(0xFF00E5CC),
                            unfocusedBorderColor = Color(0xFF30363D)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newSymbol.isNotBlank()) {
                                symbols = symbols + newSymbol.trim()
                                newSymbol = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5CC), contentColor = Color(0xFF0D1117))
                    ) {
                        Text("Tambah", fontWeight = FontWeight.Bold)
                    }
                }

                // Scrollable symbols list
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    symbols.forEachIndexed { index, sym ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF21262D),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = sym,
                                    color = Color(0xFF00E5CC),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    IconButton(
                                        onClick = {
                                            if (index > 0) {
                                                val mutable = symbols.toMutableList()
                                                val tmp = mutable[index]
                                                mutable[index] = mutable[index - 1]
                                                mutable[index - 1] = tmp
                                                symbols = mutable
                                            }
                                        },
                                        enabled = index > 0,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Naik", tint = if (index > 0) Color(0xFFE6EDF3) else Color(0xFF484F58), modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            if (index < symbols.size - 1) {
                                                val mutable = symbols.toMutableList()
                                                val tmp = mutable[index]
                                                mutable[index] = mutable[index + 1]
                                                mutable[index + 1] = tmp
                                                symbols = mutable
                                            }
                                        },
                                        enabled = index < symbols.size - 1,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Turun", tint = if (index < symbols.size - 1) Color(0xFFE6EDF3) else Color(0xFF484F58), modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            symbols = symbols.filterIndexed { i, _ -> i != index }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Hapus", tint = Color(0xFFFF5555), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                TextButton(
                    onClick = { symbols = EditorSettings.DEFAULT_CUSTOM_SYMBOLS },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Reset ke Default", color = Color(0xFF8B949E), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(symbols) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5CC), contentColor = Color(0xFF0D1117))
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

                // Add or edit item form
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
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Tambah / Update Mapping", fontWeight = FontWeight.Bold)
                }

                // Scrollable list of existing commands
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
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5CC), contentColor = Color(0xFF0D1117))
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
