package com.nxc.zooz.browser.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

val DEV_PORTS = listOf(3000, 5173, 8000, 8080, 8888)

@Composable
fun BrowserTopBar(
    urlInput: String,
    onUrlInputChange: (String) -> Unit,
    onLoadUrl: (String) -> Unit,
    isLoading: Boolean,
    progress: Int,
    onReload: () -> Unit,
    onStopLoading: () -> Unit,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    currentUrl: String,
    isLocalUrl: (String) -> Boolean,
    onEditingChanged: (Boolean) -> Unit,
    showDevPortBar: Boolean,
    modifier: Modifier = Modifier
) {
    val scheme = remember(currentUrl) {
        runCatching { Uri.parse(currentUrl).scheme?.lowercase() }.getOrNull() ?: ""
    }
    val isLocal = remember(currentUrl) { isLocalUrl(currentUrl) }

    Surface(
        color = Color(0xFF0F141C),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF141A24),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when {
                            scheme == "https" -> {
                                Icon(
                                    Icons.Outlined.Lock,
                                    contentDescription = "HTTPS Aman",
                                    tint = Color(0xFF10B981),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            isLocal -> {
                                Icon(
                                    Icons.Outlined.Dns,
                                    contentDescription = "Server Lokal",
                                    tint = Color(0xFF22D3EE),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            scheme == "http" -> {
                                Icon(
                                    Icons.Outlined.LockOpen,
                                    contentDescription = "HTTP Tidak Aman",
                                    tint = Color(0xFFF59E0B),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        BasicTextField(
                            value = urlInput,
                            onValueChange = onUrlInputChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = Color(0xFFE6EDF3)
                            ),
                            cursorBrush = SolidColor(Color(0xFF22D3EE)),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(onGo = { onLoadUrl(urlInput) }),
                            modifier = Modifier
                                .onFocusChanged { onEditingChanged(it.isFocused) }
                                .onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown &&
                                        (event.key == Key.Enter || event.key == Key.NumPadEnter)
                                    ) {
                                        onLoadUrl(urlInput)
                                        true
                                    } else {
                                        false
                                    }
                                }
                                .weight(1f),
                            decorationBox = { field ->
                                Box(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (urlInput.isEmpty()) {
                                        Text(
                                            "Alamat, port, atau pencarian",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color(0xFF8B98A9),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    field()
                                }
                            }
                        )
                    }
                }
                IconButton(onClick = if (isLoading) onStopLoading else onReload) {
                    Icon(
                        if (isLoading) Icons.Outlined.Close else Icons.Outlined.Refresh,
                        contentDescription = if (isLoading) "Hentikan" else "Muat ulang",
                        tint = Color(0xFFE6EDF3)
                    )
                }
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        if (isBookmarked) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (isBookmarked) "Hapus bookmark" else "Tambah bookmark",
                        tint = if (isBookmarked) Color(0xFF22D3EE) else Color(0xFFE6EDF3)
                    )
                }
            }

            AnimatedVisibility(visible = showDevPortBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DEV_PORTS.forEach { port ->
                        val uri = runCatching { Uri.parse(currentUrl) }.getOrNull()
                        val isSelected = uri?.port == port && isLocalUrl(currentUrl)
                        FilterChip(
                            selected = isSelected,
                            onClick = { onLoadUrl("http://localhost:$port") },
                            label = { Text(":$port") }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            ) {
                if (isLoading) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.06f),
                thickness = 1.dp
            )
        }
    }
}
