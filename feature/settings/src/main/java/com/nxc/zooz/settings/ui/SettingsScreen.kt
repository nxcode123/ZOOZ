package com.nxc.zooz.settings.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nxc.zooz.container.model.BackupSnapshot
import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.RootfsState
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.core.components.ConsoleLogViewer
import com.nxc.zooz.core.components.ZoozBrandFooter
import com.nxc.zooz.core.components.ZoozConfirmDialog
import com.nxc.zooz.core.logging.ZoozLogger
import com.nxc.zooz.core.theme.ZoozBrandFont
import com.nxc.zooz.gui.data.server.GuiServerManager
import com.nxc.zooz.settings.ui.components.SettingsCategoryCard
import com.nxc.zooz.settings.ui.components.SettingsSectionHeader
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    serverManager: GuiServerManager,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    guiSettingsContent: @Composable () -> Unit = {}
) {
    SettingsScreen(
        viewModel = viewModel,
        serverManager = serverManager,
        onBack = onBack,
        guiSettingsContent = guiSettingsContent,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    serverManager: GuiServerManager,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    guiSettingsContent: @Composable () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val serverState by serverManager.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()

    var activeCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    var showGuiLogsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SettingsUiEffect.ShowSnackbar -> snackbarHostState.showSnackbar(effect.message)
                is SettingsUiEffect.NavigateBack -> onBack()
            }
        }
    }

    BackHandler(enabled = activeCategory != null) {
        activeCategory = null
    }

    uiState.pendingDeleteSnapshot?.let { target ->
        ZoozConfirmDialog(
            title = "Hapus Backup",
            message = "Hapus snapshot backup \"${target.displayName}\"?",
            confirmLabel = "Hapus",
            isDestructive = true,
            onConfirm = { viewModel.confirmDeleteSnapshot() },
            onDismiss = { viewModel.dismissDeleteDialog() }
        )
    }

    uiState.pendingRestoreSnapshot?.let { target ->
        ZoozConfirmDialog(
            title = "Pulihkan Backup",
            message = "Pulihkan snapshot \"${target.displayName}\"? Data kontainer saat ini akan ditimpa.",
            confirmLabel = "Pulihkan",
            isDestructive = true,
            onConfirm = { viewModel.confirmRestore() },
            onDismiss = { viewModel.dismissRestoreDialog() }
        )
    }

    if (uiState.showDeleteContainerDialog) {
        ZoozConfirmDialog(
            title = "Hapus Kontainer / Reset Rootfs",
            message = "Tindakan ini akan menghapus seluruh data di dalam rootfs kontainer secara permanen!",
            confirmLabel = "Hapus",
            isDestructive = true,
            onConfirm = { viewModel.confirmDeleteContainer() },
            onDismiss = { viewModel.dismissDeleteContainerDialog() }
        )
    }

    if (showGuiLogsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showGuiLogsSheet = false },
            containerColor = Color(0xFF141A24)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.75f)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Log Server GUI (${serverState.desktopEnv.label})",
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = ZoozBrandFont,
                        color = Color.White
                    )
                    TextButton(onClick = { serverManager.clearLogs() }) {
                        Text("Bersihkan Log", color = Color(0xFFF43F5E))
                    }
                }

                ConsoleLogViewer(
                    lines = serverState.logs,
                    expand = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color(0xFF090E17),
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = activeCategory?.title ?: "Pengaturan Kontainer",
                            fontFamily = ZoozBrandFont,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    },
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
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali",
                                tint = Color(0xFF22D3EE)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFF090E17),
                        titleContentColor = Color.White
                    )
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 1.dp)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val minScreenHeight = this.maxHeight
            if (activeCategory == null) {
                // 4-Category Menu
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minScreenHeight)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        TopCompactHeader(uiState = uiState)

                        SettingsCategoryCard(
                            title = "Sistem & PRoot",
                            summary = "${uiState.prootConfig.hostname} • ${if (uiState.userConfig.loginAsRoot) "Root" else uiState.userConfig.username}",
                            icon = Icons.Outlined.Terminal,
                            accentColor = Color(0xFF38BDF8),
                            miniIcon = Icons.Outlined.Memory,
                            onClick = { activeCategory = SettingsCategory.SYSTEM_PROOT }
                        )

                        SettingsCategoryCard(
                            title = "Desktop & VNC",
                            summary = "Konfigurasi Resolusi, Display, Audio & Clipboard",
                            icon = Icons.Outlined.DesktopWindows,
                            accentColor = Color(0xFF2DD4BF),
                            miniIcon = null,
                            onClick = { activeCategory = SettingsCategory.DESKTOP_VNC }
                        )

                        val rootfsSummary = when (val s = uiState.rootfsState) {
                            is RootfsState.Ready -> "Terpasang • ${s.sizeBytes / (1024 * 1024)} MB"
                            else -> "Belum terpasang"
                        }
                        SettingsCategoryCard(
                            title = "Penyimpanan & Backup",
                            summary = rootfsSummary,
                            icon = Icons.Outlined.Storage,
                            accentColor = Color(0xFF10B981),
                            miniIcon = Icons.Outlined.Storage,
                            onClick = { activeCategory = SettingsCategory.STORAGE_BACKUP }
                        )

                        SettingsCategoryCard(
                            title = "Diagnostik & Log",
                            summary = "Log Aplikasi & Server GUI",
                            icon = Icons.Outlined.BugReport,
                            accentColor = Color(0xFF14B8A6),
                            miniIcon = null,
                            onClick = { activeCategory = SettingsCategory.DIAGNOSTICS }
                        )
                    }

                    ZoozBrandFooter(
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            } else {
                // Sub-Panel Detail
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minScreenHeight)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        when (activeCategory) {
                            SettingsCategory.SYSTEM_PROOT -> {
                                SettingsSectionHeader(title = "Identitas & Jaringan")
                                ProotConfigCard(
                                    config = uiState.prootConfig,
                                    onSave = { viewModel.updateProotConfig(it); viewModel.saveConfigurations() }
                                )
                                SettingsSectionHeader(title = "Akun Pengguna Linux")
                                UserAccountCard(
                                    config = uiState.userConfig,
                                    onSave = { viewModel.updateUserConfig(it); viewModel.saveConfigurations() }
                                )
                            }
                            SettingsCategory.DESKTOP_VNC -> {
                                SettingsSectionHeader(title = "Konfigurasi VNC & GUI")
                                guiSettingsContent()
                            }
                            SettingsCategory.STORAGE_BACKUP -> {
                                SettingsSectionHeader(title = "Status Rootfs & Reset")
                                RootfsStatusCard(
                                    state = uiState.rootfsState,
                                    onResetClicked = { viewModel.requestDeleteContainer() }
                                )
                                SettingsSectionHeader(title = "Snapshot & Backup")
                                BackupManagementCard(
                                    isBusy = uiState.isBusy,
                                    onCreateBackup = { label ->
                                        viewModel.updateBackupLabel(label)
                                        viewModel.createBackup()
                                    }
                                )
                                if (uiState.backups.isNotEmpty()) {
                                    uiState.backups.forEach { snapshot ->
                                        key(snapshot.id) {
                                            BackupSnapshotCard(
                                                snapshot = snapshot,
                                                onRestore = { viewModel.requestRestore(snapshot) },
                                                onDelete = { viewModel.requestDeleteSnapshot(snapshot) },
                                                isBusy = uiState.isBusy
                                            )
                                        }
                                    }
                                }
                            }
                            SettingsCategory.DIAGNOSTICS -> {
                                SettingsSectionHeader(title = "Diagnostik & Server GUI")
                                DiagnosticsCard(
                                    onCopyLogs = {
                                        val logs = ZoozLogger.exportFormattedLogs()
                                        clipboardManager.setText(AnnotatedString(logs))
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("Log diagnostik telah disalin ke clipboard.")
                                        }
                                    },
                                    onOpenGuiLogs = {
                                        showGuiLogsSheet = true
                                    }
                                )
                            }
                            null -> {}
                        }
                    }

                    ZoozBrandFooter(
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TopCompactHeader(uiState: SettingsUiState) {
    val rootfsSizeMb = when (val state = uiState.rootfsState) {
        is RootfsState.Ready -> state.sizeBytes / (1024 * 1024)
        else -> 8
    }
    val statusText = when (uiState.rootfsState) {
        is RootfsState.Ready -> "TERPASANG"
        is RootfsState.Installing -> "INSTALL"
        else -> "BELUM"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Baris atas
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Icon Container: 48.dp, RoundedCornerShape(12.dp), fill Color(0xFF0C2A33), border 1.dp cyan
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0xFF0C2A33), shape = RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.8f), shape = RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Terminal,
                            contentDescription = null,
                            tint = Color(0xFF22D3EE),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = uiState.containerNameInput.ifBlank { "Alpine" },
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = ZoozBrandFont,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Storage,
                                contentDescription = null,
                                tint = Color(0xFF8B98A9),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Rootfs: $rootfsSizeMb MB",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF8B98A9)
                            )
                        }
                    }
                }

                // Status pill: RoundedCornerShape(50), fill Color(0xFF0F2D22), border 1.dp green
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF0F2D22),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(Color(0xFF34D399), shape = CircleShape)
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF34D399)
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

            // Baris bawah
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Sistem & Shell",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF8B98A9)
                )
                Text(
                    text = "${uiState.containerNameInput.ifBlank { "Alpine" }} 3.24.4 • ${if (uiState.userConfig.loginAsRoot) "root" else uiState.userConfig.username}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCBD5E1)
                )
            }
        }
    }
}

@Composable
private fun ProotConfigCard(
    config: ProotConfig,
    onSave: (ProotConfig) -> Unit
) {
    var hostname by remember(config.hostname) { mutableStateOf(config.hostname) }
    var dnsServers by remember(config.dnsServers) { mutableStateOf(config.dnsServers.joinToString(", ")) }
    var mountSdcard by remember(config.mountSdcard) { mutableStateOf(config.mountSdcard) }
    var mountProcSysDev by remember(config.mountProcSysDev) { mutableStateOf(config.mountProcSysDev) }
    var link2Symlinks by remember(config.link2Symlinks) { mutableStateOf(config.link2Symlinks) }
    var useSeccomp by remember(config.useSeccomp) { mutableStateOf(config.useSeccomp) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Konfigurasi PRoot",
                style = MaterialTheme.typography.titleMedium,
                fontFamily = ZoozBrandFont,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            OutlinedTextField(
                value = hostname,
                onValueChange = { hostname = it },
                label = { Text("Hostname", color = Color(0xFF8B98A9)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = dnsServers,
                onValueChange = { dnsServers = it },
                label = { Text("DNS Servers (dipisah koma)", color = Color(0xFF8B98A9)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mount Penyimpanan (SDCard)", color = Color.White)
                Switch(checked = mountSdcard, onCheckedChange = { mountSdcard = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mount Proc/Sys/Dev", color = Color.White)
                Switch(checked = mountProcSysDev, onCheckedChange = { mountProcSysDev = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Gunakan Link2Symlinks", color = Color.White)
                Switch(checked = link2Symlinks, onCheckedChange = { link2Symlinks = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Gunakan Seccomp Filter", color = Color.White)
                Switch(checked = useSeccomp, onCheckedChange = { useSeccomp = it })
            }

            Button(
                onClick = {
                    val dnsList = dnsServers.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(
                        config.copy(
                            hostname = hostname,
                            dnsServers = dnsList,
                            mountSdcard = mountSdcard,
                            mountProcSysDev = mountProcSysDev,
                            link2Symlinks = link2Symlinks,
                            useSeccomp = useSeccomp
                        )
                    )
                },
                modifier = Modifier.align(Alignment.End),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF22D3EE),
                    contentColor = Color(0xFF07131A)
                )
            ) {
                Text("Simpan PRoot Config", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun UserAccountCard(
    config: UserAccountConfig,
    onSave: (UserAccountConfig) -> Unit
) {
    var username by remember(config.username) { mutableStateOf(config.username) }
    var loginAsRoot by remember(config.loginAsRoot) { mutableStateOf(config.loginAsRoot) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Akun Pengguna Linux",
                style = MaterialTheme.typography.titleMedium,
                fontFamily = ZoozBrandFont,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Login sebagai Root", color = Color.White)
                Switch(checked = loginAsRoot, onCheckedChange = { loginAsRoot = it })
            }

            if (!loginAsRoot) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username", color = Color(0xFF8B98A9)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    onSave(config.copy(username = username, loginAsRoot = loginAsRoot))
                },
                modifier = Modifier.align(Alignment.End),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF22D3EE),
                    contentColor = Color(0xFF07131A)
                )
            ) {
                Text("Simpan User Config", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RootfsStatusCard(
    state: RootfsState,
    onResetClicked: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Status Rootfs",
                style = MaterialTheme.typography.titleMedium,
                fontFamily = ZoozBrandFont,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            when (state) {
                is RootfsState.Ready -> {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF0F2D22),
                        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "Terpasang",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF34D399)
                        )
                    }
                    Text("Path: ${state.rootfsPath}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8B98A9))
                    Text("Ukuran: ${state.sizeBytes / (1024 * 1024)} MB", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8B98A9))
                }
                is RootfsState.Installing -> {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF0C2A33),
                        border = BorderStroke(1.dp, Color(0xFF22D3EE).copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "Menginstal...",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF22D3EE)
                        )
                    }
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF22D3EE),
                        trackColor = Color(0xFF1E293B)
                    )
                }
                else -> {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF31151B),
                        border = BorderStroke(1.dp, Color(0xFFF43F5E).copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "Belum Terpasang",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF43F5E)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onResetClicked,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFFF43F5E).copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF43F5E)),
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Reset Rootfs", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BackupManagementCard(
    isBusy: Boolean,
    onCreateBackup: (String) -> Unit
) {
    var labelInput by remember { mutableStateOf("") }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = labelInput,
                onValueChange = { labelInput = it },
                label = { Text("Label Snapshot (opsional)", color = Color(0xFF8B98A9)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    onCreateBackup(labelInput)
                    labelInput = ""
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF22D3EE),
                    contentColor = Color(0xFF07131A)
                ),
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Buat Snapshot Backup", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BackupSnapshotCard(
    snapshot: BackupSnapshot,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    isBusy: Boolean
) {
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = snapshot.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = ZoozBrandFont,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Ukuran: ${snapshot.sizeBytes / (1024 * 1024)} MB",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8B98A9)
                )
                Text(
                    text = "Dibuat: ${dateFormat.format(Date(snapshot.createdAtEpochMs))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8B98A9)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onRestore, enabled = !isBusy) {
                    Icon(Icons.Default.Restore, contentDescription = "Restore", tint = Color(0xFF22D3EE))
                }
                IconButton(onClick = onDelete, enabled = !isBusy) {
                    Icon(Icons.Default.Delete, contentDescription = "Hapus", tint = Color(0xFFF43F5E))
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsCard(
    onCopyLogs: () -> Unit,
    onOpenGuiLogs: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Log Diagnostik & Server GUI",
                style = MaterialTheme.typography.titleMedium,
                fontFamily = ZoozBrandFont,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = "Salin log diagnostik aplikasi atau lihat log server GUI secara real-time.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF8B98A9)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCopyLogs,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFF22D3EE).copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF22D3EE)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Salin Log App", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onOpenGuiLogs,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF22D3EE),
                        contentColor = Color(0xFF07131A)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Log Server GUI", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
