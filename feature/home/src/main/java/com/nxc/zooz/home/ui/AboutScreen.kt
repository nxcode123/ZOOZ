package com.nxc.zooz.home.ui

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.nxc.zooz.core.update.AppUpdateInfo
import com.nxc.zooz.core.update.AppUpdateManager
import com.nxc.zooz.core.update.AppUpdateResult
import com.nxc.zooz.home.ui.components.AppUpdateDialog
import kotlinx.coroutines.launch

private data class OpenSourceLib(
    val name: String,
    val license: String,
    val url: String,
    val summary: String
)

private val openSourceLibraries = listOf(
    OpenSourceLib(
        name = "PRoot",
        license = "GPLv2+",
        url = "https://github.com/proot-me/proot",
        summary = "User-space chroot & bind-mount implementation via ptrace untuk mengeksekusi sistem berkas Linux tanpa akses root."
    ),
    OpenSourceLib(
        name = "BusyBox",
        license = "GPLv2",
        url = "https://busybox.net",
        summary = "Swiss-army knife utilitas standar UNIX/Linux ringan dalam satu biner efisien."
    ),
    OpenSourceLib(
        name = "Sora Editor",
        license = "LGPL-2.1",
        url = "https://github.com/Rosemoe/sora-editor",
        summary = "Komponen editor kode berkinerja tinggi dengan dukungan syntax highlighting untuk Android."
    ),
    OpenSourceLib(
        name = "vnc-rs",
        license = "MIT / Apache-2.0",
        url = "https://github.com/HsuJv/vnc-rs",
        summary = "Library Rust RFB/VNC client untuk dekode dan rendering remote desktop secara native."
    ),
    OpenSourceLib(
        name = "Jetpack Compose & AndroidX",
        license = "Apache-2.0",
        url = "https://developer.android.com/jetpack",
        summary = "Toolkit UI modern deklaratif dan perpustakaan infrastruktur komponen Android."
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateInfoForDialog by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var currentVersionForDialog by remember { mutableStateOf("") }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var downloadUpdateProgress by remember { mutableIntStateOf(0) }

    val (versionName, versionCode) = remember(context) {
        runCatching {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }
            Pair(packageInfo.versionName ?: "0.1.0", code)
        }.getOrDefault(Pair("0.1.0", 1L))
    }

    val deviceArch = remember {
        Build.SUPPORTED_ABIS.firstOrNull() ?: "Unknown"
    }

    fun performManualUpdateCheck() {
        if (isCheckingUpdate) return
        isCheckingUpdate = true
        scope.launch {
            when (val result = AppUpdateManager.checkUpdate(context, isManualCheck = true)) {
                is AppUpdateResult.UpdateAvailable -> {
                    isCheckingUpdate = false
                    updateInfoForDialog = result.updateInfo
                    currentVersionForDialog = result.currentVersion
                }
                is AppUpdateResult.NoUpdateAvailable -> {
                    isCheckingUpdate = false
                    snackbarHostState.showSnackbar("ZOOZ sudah dalam versi terbaru (v${result.currentVersion}).")
                }
                is AppUpdateResult.NotConfigured -> {
                    isCheckingUpdate = false
                    snackbarHostState.showSnackbar("Repository GitHub belum dikonfigurasi (OWNER_GITHUB).")
                }
                is AppUpdateResult.Error -> {
                    isCheckingUpdate = false
                    snackbarHostState.showSnackbar("Gagal memeriksa pembaruan: Periksa koneksi internet.")
                }
            }
        }
    }

    updateInfoForDialog?.let { updateInfo ->
        AppUpdateDialog(
            updateInfo = updateInfo,
            currentVersion = currentVersionForDialog,
            isDownloading = isDownloadingUpdate,
            downloadProgress = downloadUpdateProgress,
            onConfirmUpdate = {
                isDownloadingUpdate = true
                scope.launch {
                    try {
                        val apkFile = AppUpdateManager.downloadApk(
                            context = context,
                            url = updateInfo.downloadUrl,
                            onProgress = { progress ->
                                downloadUpdateProgress = progress
                            }
                        )
                        isDownloadingUpdate = false
                        updateInfoForDialog = null
                        AppUpdateManager.installApk(context, apkFile)
                    } catch (e: Exception) {
                        isDownloadingUpdate = false
                        snackbarHostState.showSnackbar("Gagal mengunduh pembaruan: ${e.localizedMessage}")
                    }
                }
            },
            onDismissUpdate = { skip ->
                if (skip) {
                    AppUpdateManager.saveSkippedVersion(context, updateInfo.remoteVersion)
                }
                updateInfoForDialog = null
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Informasi Aplikasi",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Kartu Identitas Aplikasi
            item {
                AppIdentityCard(
                    versionName = versionName,
                    versionCode = versionCode,
                    deviceArch = deviceArch,
                    isCheckingUpdate = isCheckingUpdate,
                    onCheckUpdate = { performManualUpdateCheck() }
                )
            }

            // 2. Kartu Aturan, Batasan Teknis, & Larangan Penggunaan
            item {
                RulesAndLimitationsCard()
            }

            // 3. Kartu Lisensi Open Source & Atribusi
            item {
                Text(
                    text = "Lisensi Open Source & Atribusi",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }

            items(openSourceLibraries, key = { it.name }) { lib ->
                OpenSourceLibraryCard(
                    lib = lib,
                    onOpenUrl = { url ->
                        runCatching { uriHandler.openUri(url) }
                    }
                )
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun AppIdentityCard(
    versionName: String,
    versionCode: Long,
    deviceArch: String,
    isCheckingUpdate: Boolean,
    onCheckUpdate: () -> Unit
) {
    val context = LocalContext.current
    val appIconBitmap = remember(context) {
        context.packageManager.getApplicationIcon(context.packageName).toBitmap().asImageBitmap()
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Image(
                    bitmap = appIconBitmap,
                    contentDescription = "ZOOZ Icon",
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                )

                Column {
                    Text(
                        text = "ZOOZ — Linux Environment",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        text = "Lingkungan Distribusi Linux Terisolasi di Android",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoRow(label = "Versi Aplikasi", value = "$versionName ($versionCode)")
                InfoRow(label = "Arsitektur Perangkat", value = deviceArch)
            }

            Button(
                onClick = onCheckUpdate,
                enabled = !isCheckingUpdate,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (isCheckingUpdate) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Memeriksa Pembaruan...")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Cek Pembaruan")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Text(
                text = "Ringkasan Fitur Utama",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FeatureBullet("PRoot Linux tanpa akses root kernel")
                FeatureBullet("Terminal Rust PTY berkinerja tinggi")
                FeatureBullet("Code Editor dengan sintaks highlight")
                FeatureBullet("Native/External VNC Desktop")
                FeatureBullet("In-App Web Browser terintegrasi")
            }
        }
    }
}

@Composable
private fun RulesAndLimitationsCard() {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "Aturan, Batasan & Tanggung Jawab",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            SectionText(
                title = "Batasan Teknis (PRoot User-Space)",
                body = "Setiap kontainer berjalan di user-space memanfaatkan emulasi ptrace/PRoot tanpa hak akses root kernel Android. Fitur yang membutuhkan modul kernel langsung seperti daemon systemd penuh, Docker/LXC daemon, atau modifikasi jaringan kernel tidak didukung."
            )

            SectionText(
                title = "Aturan & Larangan Penggunaan",
                body = "Dilarang keras menggunakan ZOOZ untuk aktivitas ilegal, peretasan/penetrasi sistem tanpa izin tertulis, penyebaran malware, serangan jaringan (DoS/DDoS), atau tindakan apa pun yang melanggar hukum dan peraturan yang berlaku."
            )

            SectionText(
                title = "Tanggung Jawab Data",
                body = "Pengguna bertanggung jawab penuh atas seluruh perintah, skrip, dan data file yang dijalankan atau disimpan (termasuk akses penyimpanan /sdcard pada Code Editor). Penghapusan kontainer bersifat permanen dan data di dalamnya tidak dapat dikembalikan."
            )
        }
    }
}

@Composable
private fun OpenSourceLibraryCard(
    lib: OpenSourceLib,
    onOpenUrl: (String) -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .clickable { isExpanded = !isExpanded }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = lib.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = lib.license,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                IconButton(
                    onClick = { isExpanded = !isExpanded },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (isExpanded) "Tutup" else "Buka"
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = lib.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = { onOpenUrl(lib.url) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Buka URL Sumber", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun FeatureBullet(
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(6.dp)
        ) {}
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SectionText(
    title: String,
    body: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 18.sp
        )
    }
}
