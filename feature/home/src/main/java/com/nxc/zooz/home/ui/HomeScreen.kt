package com.nxc.zooz.home.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nxc.zooz.core.update.AppUpdateManager
import com.nxc.zooz.core.update.GITHUB_REPO_URL
import com.nxc.zooz.home.ui.components.AppUpdateDialog
import kotlinx.coroutines.launch

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    onAddContainer: () -> Unit,
    onOpenAbout: () -> Unit = {},
    onOpenTerminal: (containerId: String) -> Unit,
    onOpenEditor: () -> Unit = {},
    onOpenContainerEditor: (containerId: String) -> Unit = {},
    onNavigateToDesktop: (containerId: String) -> Unit = {},
    onStopSession: (containerId: String) -> Unit,
    onOpenSettings: (containerId: String) -> Unit,
    onOpenLauncher: (containerId: String, containerName: String, rootfsPath: String) -> Unit,
    onDeleteContainer: (containerId: String) -> Unit = { viewModel.deleteContainer(it) },
    onCleanCache: (String, (String) -> Unit) -> Unit = { id, cb -> viewModel.cleanCache(id, cb) },
    onOpenBrowser: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    HomeScreen(
        uiState = uiState,
        onAddContainer = onAddContainer,
        onOpenAbout = onOpenAbout,
        onOpenTerminal = onOpenTerminal,
        onOpenEditor = onOpenEditor,
        onOpenContainerEditor = onOpenContainerEditor,
        onNavigateToDesktop = onNavigateToDesktop,
        onStopSession = onStopSession,
        onOpenSettings = onOpenSettings,
        onOpenLauncher = onOpenLauncher,
        onDeleteContainer = onDeleteContainer,
        onCleanCache = onCleanCache,
        onShowUpdateDialog = { viewModel.showUpdateDialog() },
        onDismissUpdateDialog = { skip -> viewModel.dismissUpdateDialog(skip) },
        onOpenBrowser = onOpenBrowser
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onAddContainer: () -> Unit,
    onOpenAbout: () -> Unit = {},
    onOpenTerminal: (containerId: String) -> Unit,
    onOpenEditor: () -> Unit = {},
    onOpenContainerEditor: (containerId: String) -> Unit = {},
    onNavigateToDesktop: (containerId: String) -> Unit = {},
    onStopSession: (containerId: String) -> Unit,
    onOpenSettings: (containerId: String) -> Unit,
    onOpenLauncher: (containerId: String, containerName: String, rootfsPath: String) -> Unit,
    onDeleteContainer: (containerId: String) -> Unit,
    onCleanCache: (String, (String) -> Unit) -> Unit,
    onShowUpdateDialog: () -> Unit = {},
    onDismissUpdateDialog: (skipThisVersion: Boolean) -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    var containerToDelete by remember { mutableStateOf<ProotContainerUi?>(null) }
    var containerToCleanCache by remember { mutableStateOf<ProotContainerUi?>(null) }

    if (uiState.showUpdateDialog && uiState.availableUpdate != null) {
        val updateInfo = uiState.availableUpdate
        val currentVersion = if (uiState.currentVersion.isNotBlank()) {
            uiState.currentVersion
        } else {
            AppUpdateManager.getCurrentVersion(context)
        }
        AppUpdateDialog(
            updateInfo = updateInfo,
            currentVersion = currentVersion,
            onConfirmUpdate = {
                val targetUrl = updateInfo.htmlUrl.ifBlank { GITHUB_REPO_URL }
                try {
                    uriHandler.openUri(targetUrl)
                } catch (_: Exception) {}
                onDismissUpdateDialog(false)
            },
            onDismissUpdate = { skip ->
                onDismissUpdateDialog(skip)
            }
        )
    }

    containerToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { containerToDelete = null },
            title = { Text("Hapus Kontainer?") },
            text = {
                Text("Seluruh data rootfs untuk \"${target.name}\" akan dihapus permanen dan sesi yang aktif akan dihentikan.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteContainer(target.id)
                        containerToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { containerToDelete = null }) {
                    Text("Batal")
                }
            }
        )
    }

    containerToCleanCache?.let { target ->
        AlertDialog(
            onDismissRequest = { containerToCleanCache = null },
            title = { Text("Bersihkan Cache Kontainer?") },
            text = {
                Text("Cache aman (paket apt terunduh, cache .cache home/root, dan file tmp lama) sekitar ${target.reclaimableCacheLabel.ifBlank { "beberapa MB" }} akan dibersihkan dari \"${target.name}\".")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val targetId = target.id
                        containerToCleanCache = null
                        onCleanCache(targetId) { freed ->
                            scope.launch {
                                snackbarHostState.showSnackbar("Berhasil membersihkan $freed cache disk.")
                            }
                        }
                    }
                ) {
                    Text("Bersihkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { containerToCleanCache = null }) {
                    Text("Batal")
                }
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    val context = LocalContext.current
                    val versionName = remember(context) {
                        runCatching {
                            @Suppress("DEPRECATION")
                            context.packageManager.getPackageInfo(context.packageName, 0).versionName
                        }.getOrNull() ?: "0.1.0"
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ZOOZ",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                letterSpacing = 1.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = " | v$versionName",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "Linux Environment",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (uiState.availableUpdate != null) {
                            OutlinedButton(
                                onClick = onShowUpdateDialog,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color.Transparent,
                                    contentColor = Color(0xFFFFC400)
                                ),
                                border = BorderStroke(1.2.dp, Color(0xFFFFC400)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp),
                                shape = RoundedCornerShape(50)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = "Pembaruan Tersedia",
                                    modifier = Modifier.size(15.dp),
                                    tint = Color(0xFFFFC400)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Update",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFFFC400),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        OutlinedIconButton(
                            onClick = onOpenEditor,
                            modifier = Modifier.size(32.dp),
                            shape = CircleShape,
                            colors = IconButtonDefaults.outlinedIconButtonColors(
                                containerColor = Color.Transparent,
                                contentColor = Color(0xFFC084FC)
                            ),
                            border = BorderStroke(1.2.dp, Color(0xFFC084FC))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = "Buka Code Editor",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        OutlinedIconButton(
                            onClick = onOpenBrowser,
                            modifier = Modifier.size(32.dp),
                            shape = CircleShape,
                            colors = IconButtonDefaults.outlinedIconButtonColors(
                                containerColor = Color.Transparent,
                                contentColor = Color(0xFF38BDF8)
                            ),
                            border = BorderStroke(1.2.dp, Color(0xFF38BDF8))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = "Buka Browser",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        OutlinedIconButton(
                            onClick = onOpenAbout,
                            modifier = Modifier.size(32.dp),
                            shape = CircleShape,
                            colors = IconButtonDefaults.outlinedIconButtonColors(
                                containerColor = Color.Transparent,
                                contentColor = Color(0xFF94A3B8)
                            ),
                            border = BorderStroke(1.2.dp, Color(0xFF94A3B8))
                        ) {
                            Text(
                                text = "i",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF94A3B8)
                            )
                        }
                        OutlinedIconButton(
                            onClick = onAddContainer,
                            modifier = Modifier.size(32.dp),
                            shape = CircleShape,
                            colors = IconButtonDefaults.outlinedIconButtonColors(
                                containerColor = Color.Transparent,
                                contentColor = Color(0xFF2DD4BF)
                            ),
                            border = BorderStroke(1.2.dp, Color(0xFF2DD4BF))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Tambah Kontainer Proot",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }
            uiState.containers.isEmpty() -> {
                EmptyContainerState(
                    onAddContainer = onAddContainer,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        items = uiState.containers,
                        key = { it.id }
                    ) { container ->
                        ProotContainerCard(
                            container = container,
                            onOpenTerminal = { onOpenTerminal(container.id) },
                            onOpenDesktop = {
                                if (container.isDesktopRunning) {
                                    onNavigateToDesktop(container.id)
                                } else {
                                    onOpenLauncher(container.id, container.name, container.rootfsPath)
                                }
                            },
                            onOpenEditor = { onOpenContainerEditor(container.id) },
                            onStopSession = { onStopSession(container.id) },
                            onOpenSettings = { onOpenSettings(container.id) },
                            onCleanCache = { containerToCleanCache = container },
                            onDelete = { containerToDelete = container }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProotContainerCard(
    container: ProotContainerUi,
    onOpenTerminal: () -> Unit,
    onOpenDesktop: () -> Unit,
    onOpenEditor: () -> Unit,
    onStopSession: () -> Unit,
    onOpenSettings: () -> Unit,
    onCleanCache: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Column {
                        Text(
                            text = container.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = container.distroLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusBadge(
                        terminalCount = container.terminalCount,
                        isGuiActive = container.isGuiActive
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalIconButton(
                            onClick = onOpenEditor,
                            modifier = Modifier.size(34.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = "Editor Kode",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onCleanCache,
                            modifier = Modifier.size(34.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (container.reclaimableCacheBytes >= 1_048_576L)
                                    MaterialTheme.colorScheme.tertiaryContainer
                                else
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CleaningServices,
                                contentDescription = "Bersihkan Cache",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.size(34.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Pengaturan",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(34.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Hapus Kontainer",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Sistem & Shell",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = container.systemAndShellLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetadataItem(
                            label = "Arsitektur",
                            value = container.architecture,
                            modifier = Modifier.weight(1f)
                        )
                        MetadataItem(
                            label = "Ukuran Disk",
                            value = container.storageSizeLabel,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetadataItem(
                            label = "Desktop",
                            value = container.desktopLabel,
                            modifier = Modifier.weight(1f)
                        )
                        MetadataItem(
                            label = "Cache",
                            value = container.reclaimableCacheLabel,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            val anyRunning = container.terminalCount > 0 || container.isGuiActive

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenTerminal,
                    enabled = container.rootfsReady,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (container.isSessionRunning) "Lanjutkan" else "Terminal",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                FilledTonalButton(
                    onClick = onOpenDesktop,
                    enabled = container.rootfsReady,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DesktopWindows,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (container.isDesktopRunning) "Lihat GUI" else "Desktop",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (anyRunning) {
                    OutlinedButton(
                        onClick = onStopSession,
                        modifier = Modifier.height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyContainerState(
    onAddContainer: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Belum ada kontainer proot",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Ketuk tombol + di atas untuk membuat environment Linux baru.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onAddContainer) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Tambah Kontainer")
        }
    }
}

@Composable
private fun StatusBadge(
    terminalCount: Int,
    isGuiActive: Boolean
) {
    val isRunning = terminalCount > 0 || isGuiActive
    val containerColor = if (isRunning) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val textColor = if (isRunning) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    val dotAlpha = if (isRunning) {
        val transition = rememberInfiniteTransition(label = "home_badge_pulse")
        val alpha by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.3f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = 900,
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "home_badge_alpha"
        )
        alpha
    } else {
        1f
    }

    val dotColor = if (isRunning) {
        Color(0xFF00E5CC).copy(alpha = dotAlpha)
    } else {
        textColor.copy(alpha = 0.7f)
    }

    val badgeText = when {
        terminalCount > 0 && isGuiActive -> "Terminal ($terminalCount) • GUI"
        terminalCount > 0 -> "Terminal ($terminalCount)"
        isGuiActive -> "GUI Aktif"
        else -> "Siap"
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = textColor
            )
        }
    }
}

@Composable
private fun MetadataItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
