package com.nxc.zooz.browser.ui.dialogs

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nxc.zooz.browser.engine.BrowserDownloadHandler
import com.nxc.zooz.browser.model.PendingDownload
import com.nxc.zooz.core.theme.ZoozBrandFont

data class ContextMenuData(
    val linkUrl: String? = null,
    val imageUrl: String? = null
)

@Composable
fun BrowserContextMenuDialog(
    data: ContextMenuData,
    onOpenInNewTab: (String) -> Unit,
    onStartDownload: (PendingDownload) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val linkUrl = data.linkUrl?.takeIf { it.isNotBlank() }
    val imageUrl = data.imageUrl?.takeIf { it.isNotBlank() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF141A24),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = when {
                        linkUrl != null && imageUrl != null -> "Tautan & Gambar"
                        linkUrl != null -> "Pilihan Tautan"
                        else -> "Pilihan Gambar"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = ZoozBrandFont,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE6EDF3)
                    )
                )

                val previewText = linkUrl ?: imageUrl ?: ""
                if (previewText.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF1E293B),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = previewText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = Color(0xFF22D3EE)
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                }

                if (linkUrl != null) {
                    ContextMenuItem(
                        icon = Icons.AutoMirrored.Outlined.OpenInNew,
                        text = "Buka di Tab Baru",
                        onClick = {
                            onDismiss()
                            onOpenInNewTab(linkUrl)
                        }
                    )

                    ContextMenuItem(
                        icon = Icons.Outlined.ContentCopy,
                        text = "Salin Tautan",
                        onClick = {
                            onDismiss()
                            copyToClipboard(context, "Tautan", linkUrl)
                        }
                    )

                    ContextMenuItem(
                        icon = Icons.Outlined.Download,
                        text = "Unduh Tautan",
                        onClick = {
                            onDismiss()
                            val filename = BrowserDownloadHandler.resolveFileName(linkUrl, null, null)
                            val pending = PendingDownload(
                                url = linkUrl,
                                fileName = filename
                            )
                            onStartDownload(pending)
                        }
                    )
                }

                if (linkUrl != null && imageUrl != null) {
                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                if (imageUrl != null) {
                    ContextMenuItem(
                        icon = Icons.Outlined.Image,
                        text = "Salin URL Gambar",
                        onClick = {
                            onDismiss()
                            copyToClipboard(context, "URL Gambar", imageUrl)
                        }
                    )

                    ContextMenuItem(
                        icon = Icons.Outlined.Download,
                        text = "Unduh Gambar",
                        onClick = {
                            onDismiss()
                            val filename = BrowserDownloadHandler.resolveFileName(imageUrl, null, "image/*")
                            val pending = PendingDownload(
                                url = imageUrl,
                                mimeType = "image/*",
                                fileName = if (filename.endsWith(".bin")) "image_${System.currentTimeMillis()}.jpg" else filename
                            )
                            onStartDownload(pending)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextMenuItem(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF22D3EE),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFE6EDF3)
                )
            )
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, "$label disalin ke papan klip", Toast.LENGTH_SHORT).show()
    }
}
