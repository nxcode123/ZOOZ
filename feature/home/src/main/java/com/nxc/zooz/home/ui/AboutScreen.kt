package com.nxc.zooz.home.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.nxc.zooz.core.components.ZoozBrandFooter
import com.nxc.zooz.core.theme.ZoozBrandFont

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
    ),
    OpenSourceLib(
        name = "Apache Commons Compress",
        license = "Apache-2.0",
        url = "https://commons.apache.org/proper/commons-compress/",
        summary = "Pustaka Java untuk pembacaan dan ekstraksi arsip tar/gzip pada importer rootfs."
    ),
    OpenSourceLib(
        name = "XZ for Java (Tukaani)",
        license = "Public Domain",
        url = "https://tukaani.org/xz/java.html",
        summary = "Dekompresi aliran data .xz/.tar.xz pada importer rootfs Android."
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

    var isFeaturesExpanded by remember { mutableStateOf(false) }
    var isRulesExpanded by remember { mutableStateOf(false) }
    var isLicensesExpanded by remember { mutableStateOf(false) }
    var isProotDistributionExpanded by remember { mutableStateOf(false) }
    var isExtensionsExpanded by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color(0xFF0B0F17),
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = "Informasi Aplikasi",
                            fontFamily = ZoozBrandFont,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Kembali",
                                tint = Color(0xFF22D3EE)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFF0B0F17),
                        titleContentColor = Color.White
                    )
                )
                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.06f),
                    thickness = 1.dp
                )
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = this.maxHeight)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Kartu Identitas Atas (ringkas)
                    AppIdentityCard(
                        versionName = versionName,
                        versionCode = versionCode,
                        deviceArch = deviceArch
                    )

                    // 2. Accordion 1: Ringkasan Fitur Utama
                    AccordionCard(
                        title = "Ringkasan Fitur Utama",
                        subtitle = "5 fitur inti ZOOZ",
                        icon = Icons.Outlined.AutoAwesome,
                        accentColor = Color(0xFF22D3EE),
                        expanded = isFeaturesExpanded,
                        onToggle = { isFeaturesExpanded = !isFeaturesExpanded }
                    ) {
                        FeaturesAccordionContent()
                    }

                    // 3. Accordion 2: Aturan, Batasan & Tanggung Jawab
                    AccordionCard(
                        title = "Aturan, Batasan & Tanggung Jawab",
                        subtitle = "PRoot user-space, penggunaan & data",
                        icon = Icons.Outlined.Shield,
                        accentColor = Color(0xFFF43F5E),
                        expanded = isRulesExpanded,
                        onToggle = { isRulesExpanded = !isRulesExpanded }
                    ) {
                        RulesAccordionContent()
                    }

                    // 4. Accordion 3: Lisensi Open Source & Atribusi
                    AccordionCard(
                        title = "Lisensi Open Source & Atribusi",
                        subtitle = "9 pustaka & atribusi",
                        icon = Icons.Outlined.Code,
                        accentColor = Color(0xFF6366F1),
                        expanded = isLicensesExpanded,
                        onToggle = { isLicensesExpanded = !isLicensesExpanded }
                    ) {
                        LicensesAccordionContent(
                            libraries = openSourceLibraries,
                            onOpenUrl = { url ->
                                runCatching { uriHandler.openUri(url) }
                            }
                        )
                    }

                    // 5. Accordion 4: Distribusi PRoot & Image
                    AccordionCard(
                        title = "Distribusi PRoot & Image",
                        subtitle = "Infrastructure sponsored by Zabbly",
                        icon = Icons.Outlined.Public,
                        accentColor = Color(0xFF10B981),
                        expanded = isProotDistributionExpanded,
                        onToggle = { isProotDistributionExpanded = !isProotDistributionExpanded }
                    ) {
                        ProotDistributionAccordionContent(
                            onOpenUrl = { url ->
                                runCatching { uriHandler.openUri(url) }
                            }
                        )
                    }

                    // 6. Accordion 5: Ekstensi Code Editor (.vsix)
                    AccordionCard(
                        title = "Ekstensi Code Editor (.vsix)",
                        subtitle = "2 sumber paket ekstensi & tema",
                        icon = Icons.Rounded.Extension,
                        accentColor = Color(0xFF22D3EE),
                        expanded = isExtensionsExpanded,
                        onToggle = { isExtensionsExpanded = !isExtensionsExpanded },
                        iconBoxBackground = Color(0xFF22D3EE).copy(alpha = 0.12f),
                        iconBoxBorder = Color.White.copy(alpha = 0.30f)
                    ) {
                        ExtensionsAccordionContent(
                            onOpenUrl = { url ->
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            }
                        )
                    }
                }

                ZoozBrandFooter(
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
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

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF141A24)
        ),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Image(
                    bitmap = appIconBitmap,
                    contentDescription = "ZOOZ Icon",
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                )

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "ZOOZ – Linux Environment",
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = ZoozBrandFont,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        letterSpacing = 0.3.sp
                    )
                    Text(
                        text = "Lingkungan Distribusi Linux Terisolasi di Android",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8B98A9)
                    )
                }
            }

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.08f),
                thickness = 1.dp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Versi",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF8B98A9)
                    )
                    Text(
                        text = "$versionName ($versionCode)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Arsitektur",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF8B98A9)
                    )
                    Text(
                        text = deviceArch,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun AccordionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    iconBoxBackground: Color = accentColor.copy(alpha = 0.14f),
    iconBoxBorder: Color = accentColor.copy(alpha = 0.5f),
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF141A24)
        ),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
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
                        .background(iconBoxBackground, shape = RoundedCornerShape(10.dp))
                        .border(1.dp, iconBoxBorder, shape = RoundedCornerShape(10.dp)),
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
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Tutup" else "Buka",
                    tint = accentColor.copy(alpha = 0.9f),
                    modifier = Modifier.size(22.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.06f),
                        thickness = 1.dp
                    )
                    Column(
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
                        content = content
                    )
                }
            }
        }
    }
}

@Composable
private fun FeaturesAccordionContent() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FeatureBullet("Lingkungan Linux PRoot tanpa akses root (instalasi, backup & restore arsip)")
        FeatureBullet("Terminal PTY berkinerja tinggi dengan multi-sesi & pencarian teks")
        FeatureBullet("Code Editor dengan syntax highlighting, file explorer & dukungan ekstensi")
        FeatureBullet("Desktop Linux Native: Touchpad gestur presisi, dukungan mouse/keyboard eksternal, mode Game 2D & audio PulseAudio.")
        FeatureBullet("Web Browser Multi-Tab: Dilengkapi pemblokir iklan, DevTools, unduhan & putar media di latar belakang.")
    }
}

@Composable
private fun FeatureBullet(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(Color(0xFF22D3EE), shape = RoundedCornerShape(3.dp))
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.9f)
        )
    }
}

@Composable
private fun RulesAccordionContent() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
            color = Color.White
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF8B98A9),
            lineHeight = 18.sp
        )
    }
}

@Composable
private fun LicensesAccordionContent(
    libraries: List<OpenSourceLib>,
    onOpenUrl: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        libraries.forEachIndexed { index, lib ->
            CompactLibraryRow(lib = lib, onOpenUrl = onOpenUrl)
            if (index < libraries.lastIndex) {
                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.06f),
                    thickness = 1.dp
                )
            }
        }
    }
}

@Composable
private fun CompactLibraryRow(
    lib: OpenSourceLib,
    onOpenUrl: (String) -> Unit
) {
    var isDetailExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { isDetailExpanded = !isDetailExpanded }
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = lib.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFF6366F1).copy(alpha = 0.15f),
                border = BorderStroke(1.dp, Color(0xFF6366F1).copy(alpha = 0.3f))
            ) {
                Text(
                    text = lib.license,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFA5B4FC),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Icon(
                imageVector = if (isDetailExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (isDetailExpanded) "Sembunyikan detail" else "Lihat detail",
                tint = Color(0xFF8B98A9),
                modifier = Modifier.size(18.dp)
            )
        }

        AnimatedVisibility(visible = isDetailExpanded) {
            Column(
                modifier = Modifier.padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = lib.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8B98A9),
                    lineHeight = 17.sp
                )

                OutlinedButton(
                    onClick = { onOpenUrl(lib.url) },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Color(0xFF6366F1).copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color(0xFFA5B4FC)
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Buka URL Sumber", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun ProotDistributionAccordionContent(
    onOpenUrl: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ProotDistributionItem(
            title = "Linux Containers",
            description = "Repositori resmi image distribusi Linux (rootfs) untuk membuat container PRoot di ZOOZ.",
            url = "https://images.linuxcontainers.org/",
            onOpenUrl = onOpenUrl
        )
        ProotDistributionItem(
            title = "Zabbly",
            description = "Sponsor infrastruktur yang mendukung ketersediaan dan distribusi image Linux Containers.",
            url = "https://zabbly.com/",
            onOpenUrl = onOpenUrl
        )
    }
}

@Composable
private fun ProotDistributionItem(
    title: String,
    description: String,
    url: String,
    onOpenUrl: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0D121B))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            .clickable { onOpenUrl(url) }
            .padding(12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFE6EDF3)
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = Color(0xFF8B98A9)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = url,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = Color(0xFF22D3EE),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = Color(0xFF22D3EE),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun ExtensionsAccordionContent(
    onOpenUrl: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ExtensionItem(
            title = "Open VSX Registry",
            description = "Repositori open-source untuk ekstensi, tema, bahasa, dan snippet kompatibel VS Code (.vsix).",
            url = "https://open-vsx.org/",
            onOpenUrl = onOpenUrl
        )
        ExtensionItem(
            title = "VSIX Download",
            description = "Situs alternatif untuk mengunduh file paket .vsix secara langsung sebelum diimpor ke ZOOZ Editor.",
            url = "https://vsixdownload.tech/",
            onOpenUrl = onOpenUrl
        )
    }
}

@Composable
private fun ExtensionItem(
    title: String,
    description: String,
    url: String,
    onOpenUrl: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0D121B))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            .clickable { onOpenUrl(url) }
            .padding(12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFE6EDF3)
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = Color(0xFF8B98A9)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = url,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = Color(0xFF22D3EE),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = Color(0xFF22D3EE),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

