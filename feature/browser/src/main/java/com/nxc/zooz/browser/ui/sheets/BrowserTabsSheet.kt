package com.nxc.zooz.browser.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nxc.zooz.browser.model.BrowserTab
import com.nxc.zooz.core.theme.ZoozBrandFont

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserTabsSheet(
    tabs: List<BrowserTab>,
    activeTabId: String,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141A24),
        contentColor = Color(0xFFF8F8F2),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.24f)) },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tab Aktif (${tabs.size})",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = ZoozBrandFont,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE2E8F0)
                    )
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Chip: + Tab Baru
                    Surface(
                        onClick = {
                            onNewTab()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF22D3EE).copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color(0xFF22D3EE).copy(alpha = 0.30f)),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF22D3EE))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Tab Baru",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = ZoozBrandFont,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF22D3EE)
                                )
                            )
                        }
                    }

                    // Chip: Samaran
                    Surface(
                        onClick = {
                            onNewIncognitoTab()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF818CF8).copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color(0xFF818CF8).copy(alpha = 0.30f)),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF818CF8))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Samaran",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = ZoozBrandFont,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF818CF8)
                                )
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 1.dp)
            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tabs, key = { it.id }) { tab ->
                    val isActive = tab.id == activeTabId
                    val accentColor = if (tab.isIncognito) Color(0xFF818CF8) else Color(0xFF22D3EE)

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isActive) {
                            if (tab.isIncognito) Color(0xFF818CF8).copy(alpha = 0.12f)
                            else Color(0xFF22D3EE).copy(alpha = 0.10f)
                        } else {
                            Color.White.copy(alpha = 0.04f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isActive) accentColor.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.08f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectTab(tab.id)
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isActive) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .background(accentColor, shape = RoundedCornerShape(2.dp))
                                )
                                Spacer(Modifier.width(10.dp))
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (tab.isIncognito) {
                                        Icon(
                                            Icons.Rounded.Security,
                                            contentDescription = "Incognito",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .padding(end = 4.dp),
                                            tint = Color(0xFF818CF8)
                                        )
                                    }
                                    Text(
                                        text = tab.title.ifBlank { "Tab Baru" },
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = ZoozBrandFont,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFF1F5F9)
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = tab.url,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = Color(0xFF94A3B8)
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = { onCloseTab(tab.id) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Tutup tab",
                                    tint = Color(0xFF94A3B8),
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
