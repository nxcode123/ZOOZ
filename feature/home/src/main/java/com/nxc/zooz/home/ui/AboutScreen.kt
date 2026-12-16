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
import androidx.compose.material.icons.rounded.Security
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
        name = "vnc-rs",
        license = "MIT / Apache-2.0",
        url = "https://github.com/HsuJv/vnc-rs",
        summary = "Library Rust RFB/VNC client untuk dekode dan rendering remote desktop secara native."
    ),
    OpenSourceLib(
        name = "adblock-rust",
        license = "MPL-2.0",
        url = "https://github.com/brave/adblock-rust",
        summary = "Engine pemblokir iklan & tracker pada Web Browser."
    ),
    OpenSourceLib(
        name = "ropey",
        license = "MIT",
        url = "https://github.com/cessen/ropey",
        summary = "Text buffer berbasis rope berkecepatan tinggi pada Code Editor."
    ),
    OpenSourceLib(
        name = "tar / flate2 / xz2",
        license = "MIT / Apache-2.0",
        url = "https://crates.io",
        summary = "Engine ekstraksi & kompresi arsip rootfs Rust."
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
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
                    deviceArch = deviceArch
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
    deviceArch: String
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Text(
                text = "Ringkasan Fitur Utama",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FeatureBullet("Lingkungan Linux PRoot tanpa akses root (instalasi, backup & restore arsip)")
                FeatureBullet("Terminal PTY berkinerja tinggi dengan multi-sesi & pencarian teks")
                FeatureBullet("Code Editor dengan syntax highlighting, file explorer & dukungan ekstensi")
                FeatureBullet("Desktop VNC Native & Eksternal dengan dukungan audio")
                FeatureBullet("Web Browser Multi-Tab dengan pemblokir iklan & mode samaran")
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
