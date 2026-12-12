package com.nxc.zooz.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nxc.zooz.core.logging.ZoozLogger
import kotlinx.coroutines.launch
import com.nxc.zooz.container.model.BackupSnapshot
import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.RootfsState
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.core.components.BadgeSeverity
import com.nxc.zooz.core.components.StatusBadge
import com.nxc.zooz.core.components.ZoozConfirmDialog
import com.nxc.zooz.core.theme.TopBarEndColor
import com.nxc.zooz.core.theme.TopBarStartColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    guiSettingsContent: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    SettingsScreen(
        viewModel = viewModel,
        onBack = onBack,
        guiSettingsContent = guiSettingsContent,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    guiSettingsContent: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SettingsUiEffect.ShowSnackbar -> snackbarHostState.showSnackbar(effect.message)
                is SettingsUiEffect.NavigateBack -> onBack()
            }
        }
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Pengaturan Kontainer") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                RootfsStatusCard(
                    state = uiState.rootfsState,
                    onResetClicked = { viewModel.requestDeleteContainer() }
                )
            }

            item {
                ProotConfigCard(
                    config = uiState.prootConfig,
                    onSave = { viewModel.updateProotConfig(it); viewModel.saveConfigurations() }
                )
            }

            item {
                UserAccountCard(
                    config = uiState.userConfig,
                    onSave = { viewModel.updateUserConfig(it); viewModel.saveConfigurations() }
                )
            }

            item { SectionLabel("Manajemen Backup & Snapshot") }
            item {
                BackupManagementCard(
                    isBusy = uiState.isBusy,
                    onCreateBackup = { label ->
                        viewModel.updateBackupLabel(label)
                        viewModel.createBackup()
                    }
                )
            }

            if (uiState.backups.isNotEmpty()) {
                items(uiState.backups, key = { it.id }) { snapshot ->
                    BackupSnapshotCard(
                        snapshot = snapshot,
                        onRestore = { viewModel.requestRestore(snapshot) },
                        onDelete = { viewModel.requestDeleteSnapshot(snapshot) },
                        isBusy = uiState.isBusy
                    )
                }
            }

            item { SectionLabel("Mode GUI / Tampilan Desktop") }
            item {
                guiSettingsContent()
            }

            item { SectionLabel("Diagnostik") }
            item {
                DiagnosticsCard(
                    onCopyLogs = {
                        val logs = ZoozLogger.exportFormattedLogs()
                        clipboardManager.setText(AnnotatedString(logs))
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Log diagnostik telah disalin ke clipboard.")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary
    )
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "Konfigurasi PRoot", style = MaterialTheme.typography.titleMedium)

            OutlinedTextField(
                value = hostname,
                onValueChange = { hostname = it },
                label = { Text("Hostname") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = dnsServers,
                onValueChange = { dnsServers = it },
                label = { Text("DNS Servers (dipisah koma)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mount Penyimpanan (SDCard)")
                Switch(checked = mountSdcard, onCheckedChange = { mountSdcard = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mount Proc/Sys/Dev")
                Switch(checked = mountProcSysDev, onCheckedChange = { mountProcSysDev = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Gunakan Link2Symlinks")
                Switch(checked = link2Symlinks, onCheckedChange = { link2Symlinks = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Gunakan Seccomp Filter")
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
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Simpan PRoot Config")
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "Akun Pengguna Linux", style = MaterialTheme.typography.titleMedium)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Login sebagai Root")
                Switch(checked = loginAsRoot, onCheckedChange = { loginAsRoot = it })
            }

            if (!loginAsRoot) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    onSave(config.copy(username = username, loginAsRoot = loginAsRoot))
                },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Simpan User Config")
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = "Status Rootfs", style = MaterialTheme.typography.titleMedium)
            when (state) {
                is RootfsState.Ready -> {
                    StatusBadge(label = "Terpasang", severity = BadgeSeverity.SUCCESS)
                    Text("Path: ${state.rootfsPath}", style = MaterialTheme.typography.bodySmall)
                    Text("Ukuran: ${state.sizeBytes / (1024 * 1024)} MB", style = MaterialTheme.typography.bodySmall)
                }
                is RootfsState.Installing -> {
                    StatusBadge(label = "Menginstal...", severity = BadgeSeverity.INFO)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                else -> {
                    StatusBadge(label = "Belum Terpasang", severity = BadgeSeverity.WARNING)
                }
            }

            OutlinedButton(
                onClick = onResetClicked,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Reset Rootfs")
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = labelInput,
                onValueChange = { labelInput = it },
                label = { Text("Label Snapshot (opsional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    onCreateBackup(labelInput)
                    labelInput = ""
                },
                enabled = !isBusy,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Buat Snapshot Backup")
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = snapshot.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(text = "Ukuran: ${snapshot.sizeBytes / (1024 * 1024)} MB", style = MaterialTheme.typography.bodySmall)
                Text(text = "Dibuat: ${dateFormat.format(Date(snapshot.createdAtEpochMs))}", style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onRestore, enabled = !isBusy) {
                    Icon(Icons.Default.Restore, contentDescription = "Restore", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onDelete, enabled = !isBusy) {
                    Icon(Icons.Default.Delete, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsCard(
    onCopyLogs: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Log Diagnostik", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Salin log diagnostik aplikasi untuk keperluan analisis masalah.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            OutlinedButton(
                onClick = onCopyLogs,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Salin Log Diagnostik")
            }
        }
    }
}
