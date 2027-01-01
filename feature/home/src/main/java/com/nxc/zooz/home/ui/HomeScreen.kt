package com.nxc.zooz.home.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nxc.zooz.core.theme.ZoozBrandFont
import com.nxc.zooz.core.update.AppUpdateManager
import com.nxc.zooz.core.update.GITHUB_REPO_URL
import com.nxc.zooz.home.ui.components.AppUpdateDialog
import com.nxc.zooz.home.ui.components.ParallelogramIconButton
import com.nxc.zooz.home.ui.components.ParallelogramPillButton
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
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
    val view = LocalView.current

    LaunchedEffect(Unit) {
        val window = view.context.findActivity()?.window
        if (window != null) {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.systemBars())
            @Suppress("DEPRECATION")
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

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
            containerColor = Color(0xFF141A24),
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    "Hapus Kontainer?",
                    fontFamily = ZoozBrandFont,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            text = {
                Text(
                    "Seluruh data rootfs untuk \"${target.name}\" akan dihapus permanen dan sesi yang aktif akan dihentikan.",
                    color = Color(0xFFCBD5E1)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteContainer(target.id)
                        containerToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = Color(0xFFF43F5E)
                    )
                ) {
                    Text("Hapus", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { containerToDelete = null }) {
                    Text("Batal", color = Color(0xFF94A3B8))
                }
            }
        )
    }

    containerToCleanCache?.let { target ->
        AlertDialog(
            onDismissRequest = { containerToCleanCache = null },
            containerColor = Color(0xFF141A24),
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    "Bersihkan Cache Kontainer?",
                    fontFamily = ZoozBrandFont,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            text = {
                Text(
                    "Cache aman (paket apt terunduh, cache .cache home/root, dan file tmp lama) sekitar ${target.reclaimableCacheLabel.ifBlank { "beberapa MB" }} akan dibersihkan dari \"${target.name}\".",
                    color = Color(0xFFCBD5E1)
                )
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
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = Color(0xFF22D3EE)
                    )
                ) {
                    Text("Bersihkan", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { containerToCleanCache = null }) {
                    Text("Batal", color = Color(0xFF94A3B8))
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
                                fontFamily = ZoozBrandFont,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                letterSpacing = 1.5.sp,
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
                    val hasUpdate = uiState.availableUpdate != null
                    val skew = 10.dp
                    val visualGap = 3.dp
                    Row(
                        modifier = Modifier.padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(visualGap - skew)
                    ) {
                        if (hasUpdate) {
                            ParallelogramPillButton(
                                onClick = onShowUpdateDialog,
                                accentColor = Color(0xFFFBBF24),
                                containerColor = Color(0xFF2B2110),
                                borderColor = Color(0xFFF59E0B).copy(alpha = 0.7f),
                                contentColor = Color(0xFFFBBF24),
                                text = "Update",
                                icon = Icons.Outlined.ArrowDownward,
                                skewDp = skew,
                                flatStart = true,
                                flatEnd = false
                            )
                        }
                        ParallelogramIconButton(
                            onClick = onOpenEditor,
                            accentColor = Color(0xFF22D3EE),
                            containerColor = Color(0xFF141A24),
                            borderColor = Color.White.copy(alpha = 0.12f),
                            iconTint = Color(0xFF22D3EE),
                            contentDescription = "Buka Code Editor",
                            icon = Icons.Outlined.Code,
                            skewDp = skew,
                            flatStart = !hasUpdate,
                            flatEnd = false
                        )
                        ParallelogramIconButton(
                            onClick = onOpenBrowser,
                            accentColor = Color(0xFF818CF8),
                            containerColor = Color(0xFF141A24),
                            borderColor = Color.White.copy(alpha = 0.12f),
                            iconTint = Color(0xFF818CF8),
                            contentDescription = "Buka Browser",
                            icon = Icons.Outlined.Language,
                            skewDp = skew,
                            flatStart = false,
                            flatEnd = false
                        )
                        ParallelogramIconButton(
                            onClick = onOpenAbout,
                            accentColor = Color(0xFFCBD5E1),
                            containerColor = Color(0xFF141A24),
                            borderColor = Color.White.copy(alpha = 0.12f),
                            iconTint = Color(0xFFCBD5E1),
                            contentDescription = "Tentang Aplikasi",
                            icon = Icons.Outlined.Info,
                            skewDp = skew,
                            flatStart = false,
                            flatEnd = false
                        )
                        ParallelogramIconButton(
                            onClick = onAddContainer,
                            accentColor = Color(0xFF34D399),
                            containerColor = Color(0xFF0F2D22),
                            borderColor = Color(0xFF10B981).copy(alpha = 0.7f),
                            iconTint = Color(0xFF34D399),
                            contentDescription = "Tambah Kontainer Proot",
                            icon = Icons.Outlined.Add,
                            skewDp = skew,
                            flatStart = false,
                            flatEnd = true
                        )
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
                val isAccordionActive = uiState.containers.size >= 3
                var expandedContainerId by remember(uiState.containers) {
                    mutableStateOf<String?>(
                        if (isAccordionActive) {
                            uiState.containers.firstOrNull {
                                it.terminalCount > 0 || it.isGuiActive || it.isSessionRunning || it.isDesktopRunning
                            }?.id
                        } else {
                            null
                        }
                    )
                }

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
                        val isExpanded = if (isAccordionActive) {
                            container.id == expandedContainerId
                        } else {
                            true
                        }

                        ProotContainerCard(
                            container = container,
                            isAccordionActive = isAccordionActive,
                            isExpanded = isExpanded,
                            onToggleExpand = {
                                if (isAccordionActive) {
                                    expandedContainerId = if (container.id == expandedContainerId) null else container.id
                                }
                            },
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

@Composable
private fun ProotContainerCard(
    container: ProotContainerUi,
    isAccordionActive: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenDesktop: () -> Unit,
    onOpenEditor: () -> Unit,
    onStopSession: () -> Unit,
    onOpenSettings: () -> Unit,
    onCleanCache: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rotationAngle by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        label = "expandIconRotation"
    )

    val accentColor = remember(container.name, container.distroLabel) {
        distroAccentColor("${container.name} ${container.distroLabel}")
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF141A24),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            // Header Baris Utama / Compact Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isAccordionActive) {
                            Modifier.clickable(onClick = onToggleExpand)
                        } else Modifier
                    )
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Kiri + Tengah
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .height(IntrinsicSize.Min)
                ) {
                    // Garis Aksen Vertikal Kiri
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(accentColor, shape = RoundedCornerShape(2.dp))
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = container.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = ZoozBrandFont,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (!isExpanded && isAccordionActive) {
                            // Subtitle Mode Ringkas: ● Siap • <ukuran disk>
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                val isRunning = container.isSessionRunning || container.isDesktopRunning || container.terminalCount > 0 || container.isGuiActive
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isRunning) Color(0xFF10B981) else Color(0xFF10B981).copy(alpha = 0.7f))
                                )
                                val statusStr = if (isRunning) "Aktif" else "Siap"
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(
                                            SpanStyle(
                                                color = if (isRunning) Color(0xFF10B981) else Color(0xFF8B98A9),
                                                fontWeight = if (isRunning) FontWeight.Medium else FontWeight.Normal
                                            )
                                        ) {
                                            append(statusStr)
                                        }
                                        withStyle(
                                            SpanStyle(
                                                color = Color(0xFF8B98A9),
                                                fontWeight = FontWeight.Normal
                                            )
                                        ) {
                                            append(" • ${container.storageSizeLabel}")
                                        }
                                    },
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            // Subtitle Terbuka / Default: Distro Label
                            Text(
                                text = container.distroLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 13.sp,
                                color = Color(0xFF8B98A9),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Kanan
                if (!isExpanded && isAccordionActive) {
                    // Mode Ringkas: Tombol Stop (jika anyRunning), Terminal, Desktop, ExpandMore icon
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isRunning = container.isSessionRunning || container.isDesktopRunning || container.terminalCount > 0 || container.isGuiActive
                        if (isRunning) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFF43F5E).copy(alpha = 0.14f))
                                    .border(1.dp, Color(0xFFF43F5E).copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                    .clickable(onClick = onStopSession),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "Stop",
                                    tint = Color(0xFFF43F5E),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        QuickActionButton(
                            onClick = onOpenTerminal,
                            enabled = container.rootfsReady,
                            icon = Icons.Outlined.Terminal,
                            contentDescription = "Terminal Cepat",
                            accentColor = Color(0xFF22D3EE)
                        )
                        QuickActionButton(
                            onClick = onOpenDesktop,
                            enabled = container.rootfsReady,
                            icon = Icons.Outlined.DesktopWindows,
                            contentDescription = "Desktop Cepat",
                            accentColor = Color(0xFF6366F1)
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "Buka Detail",
                            tint = Color(0xFF8B98A9),
                            modifier = Modifier
                                .size(22.dp)
                                .rotate(rotationAngle)
                        )
                    }
                } else {
                    // Mode Terbuka (Full Card Header Right Side)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusBadge(
                                terminalCount = container.terminalCount,
                                isGuiActive = container.isGuiActive,
                                isSessionRunning = container.isSessionRunning,
                                isDesktopRunning = container.isDesktopRunning
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ActionIconButton(
                                    onClick = onOpenEditor,
                                    icon = Icons.Outlined.Code,
                                    contentDescription = "Editor Kode",
                                    accentColor = Color(0xFF38BDF8)
                                )
                                ActionIconButton(
                                    onClick = onCleanCache,
                                    icon = Icons.Outlined.CleaningServices,
                                    contentDescription = "Bersihkan Cache",
                                    accentColor = Color(0xFF94A3B8)
                                )
                                ActionIconButton(
                                    onClick = onOpenSettings,
                                    icon = Icons.Outlined.Settings,
                                    contentDescription = "Pengaturan",
                                    accentColor = Color(0xFF94A3B8)
                                )
                                ActionIconButton(
                                    onClick = onDelete,
                                    icon = Icons.Outlined.Delete,
                                    contentDescription = "Hapus Kontainer",
                                    accentColor = Color(0xFFF43F5E)
                                )
                            }
                        }

                        if (isAccordionActive) {
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = "Tutup Detail",
                                tint = Color(0xFF8B98A9),
                                modifier = Modifier
                                    .size(22.dp)
                                    .rotate(rotationAngle)
                            )
                        }
                    }
                }
            }

            // Animated Visibility untuk Bagian Detail Kartu Penuh
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Panel Info Spesifikasi (tengah)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.03f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Bagian atas: label "Sistem & Shell" + nilai
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Sistem & Shell",
                                    fontSize = 11.sp,
                                    color = Color(0xFF8B98A9)
                                )
                                Text(
                                    text = container.systemAndShellLabel,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.06f),
                                thickness = 1.dp
                            )

                            // Grid 2x2
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Arsitektur
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Arsitektur",
                                        fontSize = 11.sp,
                                        color = Color(0xFF8B98A9)
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Memory,
                                            contentDescription = null,
                                            tint = Color(0xFF94A3B8),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = container.architecture,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                // Ukuran Disk
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Ukuran Disk",
                                        fontSize = 11.sp,
                                        color = Color(0xFF8B98A9)
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Storage,
                                            contentDescription = null,
                                            tint = Color(0xFF94A3B8),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = container.storageSizeLabel,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    val progress = remember(container.id, container.storageSizeBytes) {
                                        val maxBytes = 10L * 1024 * 1024 * 1024
                                        if (container.storageSizeBytes > 0) {
                                            (container.storageSizeBytes.toFloat() / maxBytes).coerceIn(0.05f, 1f)
                                        } else 0.05f
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color(0xFF262F3F))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(progress)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(Color(0xFF22D3EE))
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Desktop
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Desktop",
                                        fontSize = 11.sp,
                                        color = Color(0xFF8B98A9)
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (container.desktopLabel.equals("CLI Only", ignoreCase = true)) {
                                                Icons.Outlined.Terminal
                                            } else {
                                                Icons.Outlined.DesktopWindows
                                            },
                                            contentDescription = null,
                                            tint = Color(0xFF94A3B8),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = container.desktopLabel,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                // Cache
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Cache",
                                        fontSize = 11.sp,
                                        color = Color(0xFF8B98A9)
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Dns,
                                            contentDescription = null,
                                            tint = Color(0xFF94A3B8),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = if (container.reclaimableCacheLabel.isNotBlank()) container.reclaimableCacheLabel else "< 1 MB",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Tombol Aksi Utama (Terminal & Desktop)
                    val anyRunning = container.terminalCount > 0 || container.isGuiActive || container.isSessionRunning || container.isDesktopRunning

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onOpenTerminal,
                            enabled = container.rootfsReady,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Transparent
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        brush = Brush.horizontalGradient(
                                            listOf(Color(0xFF22D3EE), Color(0xFF00C2FF))
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Terminal,
                                        contentDescription = null,
                                        tint = Color(0xFF07131A),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (container.isSessionRunning) "Lanjutkan" else "Terminal",
                                        color = Color(0xFF07131A),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = onOpenDesktop,
                            enabled = container.rootfsReady,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF201E42),
                            border = BorderStroke(1.dp, Color(0xFF6366F1).copy(alpha = 0.7f))
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DesktopWindows,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (container.isDesktopRunning) "Lihat GUI" else "Desktop",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }

                        if (anyRunning) {
                            Surface(
                                onClick = onStopSession,
                                modifier = Modifier.size(44.dp),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Stop,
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
        }
    }
}

@Composable
private fun QuickActionButton(
    onClick: () -> Unit,
    enabled: Boolean,
    icon: ImageVector,
    contentDescription: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.size(34.dp),
            shape = RoundedCornerShape(8.dp),
            color = accentColor.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (enabled) accentColor else accentColor.copy(alpha = 0.4f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ActionIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Surface(
            onClick = onClick,
            modifier = modifier.size(32.dp),
            shape = RoundedCornerShape(8.dp),
            color = accentColor.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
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
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Ketuk tombol + di atas untuk membuat environment Linux baru.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF8B98A9)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onAddContainer,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF22D3EE),
                contentColor = Color(0xFF07131A)
            )
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Tambah Kontainer", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatusBadge(
    terminalCount: Int,
    isGuiActive: Boolean,
    isSessionRunning: Boolean = false,
    isDesktopRunning: Boolean = false
) {
    val isRunning = terminalCount > 0 || isGuiActive || isSessionRunning || isDesktopRunning
    val isGui = isGuiActive || isDesktopRunning
    val badgeText = when {
        terminalCount > 0 && isGui -> "Aktif ($terminalCount) • GUI"
        terminalCount > 0 -> "Aktif ($terminalCount)"
        isGui -> "Aktif GUI"
        isSessionRunning -> "Aktif"
        else -> "Siap"
    }
    val dotColor = if (isRunning) Color(0xFF10B981) else Color(0xFF10B981).copy(alpha = 0.7f)
    val textColor = if (isRunning) Color(0xFF34D399) else Color(0xFF34D399).copy(alpha = 0.9f)

    Surface(
        shape = CircleShape,
        color = Color(0xFF0F2D22),
        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = badgeText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor
            )
        }
    }
}

