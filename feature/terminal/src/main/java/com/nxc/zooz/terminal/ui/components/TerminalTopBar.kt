package com.nxc.zooz.terminal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nxc.zooz.core.theme.TopBarEndColor
import com.nxc.zooz.core.theme.TopBarStartColor
import com.nxc.zooz.terminal.domain.model.TerminalSessionState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalTopBar(
    activeSession: TerminalSessionState?,
    environmentText: String,
    sessionCount: Int,
    isDataTransferring: Boolean,
    ramUsageText: String = "-- MB",
    onBack: () -> Unit,
    onOpenSessionManager: () -> Unit,
    onNewSession: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleMoreAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = TopBarStartColor,
            scrolledContainerColor = TopBarEndColor,
            titleContentColor = MaterialTheme.colorScheme.onSurface
        ),
        modifier = modifier.background(
            Brush.horizontalGradient(listOf(TopBarStartColor, TopBarEndColor))
        ),
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
            }
        },
        title = {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = activeSession?.title ?: "Terminal",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (isDataTransferring) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF00E5CC))
                        )
                    }
                }
                Text(
                    text = "$environmentText | RAM $ramUsageText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        actions = {
            IconButton(onClick = onToggleSearch) {
                Icon(Icons.Default.Search, contentDescription = "Cari di Output")
            }
            IconButton(onClick = onOpenSessionManager) {
                BadgedBox(
                    badge = {
                        if (sessionCount > 1) {
                            Badge { Text("$sessionCount") }
                        }
                    }
                ) {
                    Icon(Icons.Default.Tab, contentDescription = "Manajer Sesi")
                }
            }
            IconButton(onClick = onNewSession) {
                Icon(Icons.Default.Add, contentDescription = "Sesi Baru")
            }
            IconButton(onClick = onToggleMoreAction) {
                Icon(Icons.Default.MoreVert, contentDescription = "Menu Opsi")
            }
        }
    )
}
