package com.nxc.zooz.terminal.ui.components.bars

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nxc.zooz.core.theme.TopBarEndColor
import com.nxc.zooz.core.theme.TopBarStartColor
import com.nxc.zooz.terminal.domain.model.TerminalSessionState

private data class FormattedSessionTitle(
    val title: String,
    val badge: String?
)

private fun formatSessionTitle(session: TerminalSessionState?): FormattedSessionTitle {
    if (session == null) {
        return FormattedSessionTitle(title = "Terminal", badge = null)
    }

    val titleText = session.title.trim()
    val regex = Regex("""^(.*?)\s*\((\d+)\)$""")
    val match = regex.find(titleText)

    if (match != null) {
        val cleanName = match.groupValues[1].ifBlank { "Terminal" }
        val num = match.groupValues[2]
        return FormattedSessionTitle(title = cleanName, badge = "#$num")
    }

    val sessionNumFromId = session.sessionId.filter { it.isDigit() }.takeIf { it.isNotEmpty() }
    val badgeText = sessionNumFromId?.let { "#$it" }

    return FormattedSessionTitle(title = titleText, badge = badgeText)
}

@Composable
fun TerminalTopBar(
    activeSession: TerminalSessionState?,
    sessionCount: Int,
    isDataTransferring: Boolean,
    onBack: () -> Unit,
    onOpenSessionManager: () -> Unit,
    onNewSession: () -> Unit,
    onToggleSearch: () -> Unit,
    isMoreActionExpanded: Boolean,
    onToggleMoreAction: (Boolean) -> Unit,
    onClearOutput: () -> Unit,
    onCopyOutput: () -> Unit,
    onExportLogs: () -> Unit,
    onResetSession: () -> Unit,
    onOpenQuickSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenBrowser: () -> Unit,
    onSelectText: () -> Unit,
    showExtraKeys: Boolean,
    onToggleExtraKeys: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formattedTitle = remember(activeSession?.title, activeSession?.sessionId) {
        formatSessionTitle(activeSession)
    }

    Surface(
        color = Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.horizontalGradient(listOf(TopBarStartColor, TopBarEndColor)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Back button
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Kembali",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Title & Session Badge
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = formattedTitle.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (!formattedTitle.badge.isNullOrEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ) {
                            Text(
                                text = formattedTitle.badge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium
                                ),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (isDataTransferring) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF00E5CC))
                        )
                    }
                }

                // 4 Action Buttons Grouped in Row with spacedBy(2.dp)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Search
                    IconButton(
                        onClick = onToggleSearch,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Cari di Output",
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Folder (Session Manager)
                    IconButton(
                        onClick = onOpenSessionManager,
                        modifier = Modifier.size(36.dp)
                    ) {
                        BadgedBox(
                            badge = {
                                if (sessionCount > 1) {
                                    Badge { Text("$sessionCount") }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = "Manajer Sesi",
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Add (New Session)
                    IconButton(
                        onClick = onNewSession,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Sesi Baru",
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // MoreVert (Options menu)
                    Box {
                        IconButton(
                            onClick = { onToggleMoreAction(true) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Menu Opsi",
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TerminalMoreAction(
                            expanded = isMoreActionExpanded,
                            onDismissRequest = { onToggleMoreAction(false) },
                            onClearOutput = onClearOutput,
                            onCopyOutput = onCopyOutput,
                            onExportLogs = onExportLogs,
                            onResetSession = onResetSession,
                            onOpenQuickSettings = onOpenQuickSettings,
                            onOpenSettings = onOpenSettings,
                            onOpenEditor = onOpenEditor,
                            onOpenBrowser = onOpenBrowser,
                            onSelectText = onSelectText,
                            showExtraKeys = showExtraKeys,
                            onToggleExtraKeys = onToggleExtraKeys
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )
        }
    }
}
