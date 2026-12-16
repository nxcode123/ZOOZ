package com.nxc.zooz.home.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.nxc.zooz.core.update.AppUpdateInfo
import java.util.Locale

@Composable
fun AppUpdateDialog(
    updateInfo: AppUpdateInfo,
    currentVersion: String,
    onConfirmUpdate: () -> Unit,
    onDismissUpdate: (skipThisVersion: Boolean) -> Unit
) {
    val accentColor = Color(0xFF2DD4BF)
    val view = LocalView.current

    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (Build.VERSION.SDK_INT >= 31) {
            window?.setDimAmount(0.65f)
        }
    }

    Dialog(
        onDismissRequest = {
            onDismissUpdate(true)
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(24.dp),
            color = Color.Transparent
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF131D2B).copy(alpha = 0.88f),
                                Color(0xFF090E16).copy(alpha = 0.92f)
                            )
                        )
                    )
                    .border(
                        BorderStroke(
                            1.2.dp,
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFFFFC400).copy(alpha = 0.65f),
                                    Color(0xFF2DD4BF).copy(alpha = 0.65f)
                                )
                            )
                        ),
                        RoundedCornerShape(24.dp)
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header (Icon + Title)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(accentColor.copy(alpha = 0.12f))
                                .border(1.dp, accentColor.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Text(
                            text = "Pembaruan Tersedia",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    // Version Summary Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.04f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "v$currentVersion",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF94A3B8)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color(0xFF94A3B8)
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = accentColor.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, accentColor)
                                ) {
                                    Text(
                                        text = "v${updateInfo.remoteVersion}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = accentColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (updateInfo.fileSize > 0) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.White.copy(alpha = 0.06f)
                                ) {
                                    Text(
                                        text = formatFileSize(updateInfo.fileSize),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(0xFF94A3B8),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "Catatan Perubahan:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor
                    )

                    // Changelog Box
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.04f))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ReleaseMarkdownText(markdown = updateInfo.changelog)
                        }
                    }

                    // Buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
                    ) {
                        OutlinedButton(
                            onClick = { onDismissUpdate(true) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.Transparent,
                                contentColor = Color(0xFF94A3B8)
                            ),
                            border = BorderStroke(1.2.dp, Color(0xFF64748B).copy(alpha = 0.7f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Tidak",
                                color = Color(0xFF94A3B8),
                                fontWeight = FontWeight.Medium
                            )
                        }
                        OutlinedButton(
                            onClick = onConfirmUpdate,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = accentColor.copy(alpha = 0.10f),
                                contentColor = accentColor
                            ),
                            border = BorderStroke(1.3.dp, accentColor),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Ya",
                                color = accentColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReleaseMarkdownText(markdown: String, modifier: Modifier = Modifier) {
    val accentColor = Color(0xFF2DD4BF)
    val defaultColor = Color.White.copy(alpha = 0.9f)
    val codeBgColor = Color.White.copy(alpha = 0.08f)

    val lines = markdown.lines()
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (line in lines) {
            val trimmed = line.trimStart()
            when {
                trimmed.startsWith("### ") -> {
                    val content = trimmed.removePrefix("### ").trim()
                    Text(
                        text = buildAnnotatedStringWithInline(content, accentColor, codeBgColor),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                    )
                }
                trimmed.startsWith("## ") -> {
                    val content = trimmed.removePrefix("## ").trim()
                    Text(
                        text = buildAnnotatedStringWithInline(content, accentColor, codeBgColor),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                    )
                }
                trimmed.startsWith("# ") -> {
                    val content = trimmed.removePrefix("# ").trim()
                    Text(
                        text = buildAnnotatedStringWithInline(content, accentColor, codeBgColor),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                    )
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    val content = trimmed.substring(2).trim()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                        Text(
                            text = buildAnnotatedStringWithInline(content, accentColor, codeBgColor),
                            style = MaterialTheme.typography.bodySmall,
                            color = defaultColor,
                            lineHeight = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                trimmed.isEmpty() -> {
                    Spacer(modifier = Modifier.height(4.dp))
                }
                else -> {
                    Text(
                        text = buildAnnotatedStringWithInline(line, accentColor, codeBgColor),
                        style = MaterialTheme.typography.bodySmall,
                        color = defaultColor,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

private fun buildAnnotatedStringWithInline(
    text: String,
    accentColor: Color,
    codeBgColor: Color
): AnnotatedString {
    return buildAnnotatedString {
        val pattern = Regex(
            """\[([^]]+)\]\(([^)]+)\)|(https?://[^\s)]+)|(\*\*([^*]+)\*\*)|(\*([^*]+)\*)|(`([^`]+)`)"""
        )
        var lastIndex = 0
        val matches = pattern.findAll(text)

        for (match in matches) {
            if (match.range.first > lastIndex) {
                append(text.substring(lastIndex, match.range.first))
            }

            when {
                match.groupValues[1].isNotEmpty() && match.groupValues[2].isNotEmpty() -> {
                    val title = match.groupValues[1]
                    val url = match.groupValues[2]
                    val start = length
                    append(title)
                    val end = length
                    addStyle(
                        SpanStyle(
                            color = accentColor,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = TextDecoration.Underline
                        ),
                        start,
                        end
                    )
                    addLink(
                        LinkAnnotation.Url(
                            url = url,
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = accentColor,
                                    textDecoration = TextDecoration.Underline
                                )
                            )
                        ),
                        start,
                        end
                    )
                }
                match.groupValues[3].isNotEmpty() -> {
                    val url = match.groupValues[3]
                    val start = length
                    append(url)
                    val end = length
                    addStyle(
                        SpanStyle(
                            color = accentColor,
                            textDecoration = TextDecoration.Underline
                        ),
                        start,
                        end
                    )
                    addLink(
                        LinkAnnotation.Url(
                            url = url,
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = accentColor,
                                    textDecoration = TextDecoration.Underline
                                )
                            )
                        ),
                        start,
                        end
                    )
                }
                match.groupValues[5].isNotEmpty() -> {
                    val boldText = match.groupValues[5]
                    val start = length
                    append(boldText)
                    val end = length
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color.White), start, end)
                }
                match.groupValues[7].isNotEmpty() -> {
                    val italicText = match.groupValues[7]
                    val start = length
                    append(italicText)
                    val end = length
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
                }
                match.groupValues[9].isNotEmpty() -> {
                    val codeText = match.groupValues[9]
                    val start = length
                    append(codeText)
                    val end = length
                    addStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = accentColor,
                            background = codeBgColor
                        ),
                        start,
                        end
                    )
                }
            }
            lastIndex = match.range.last + 1
        }

        if (lastIndex < text.length) {
            append(text.substring(lastIndex))
        }
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "Tidak diketahui"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%.0f KB", kb)
    }
}
