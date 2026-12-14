package com.nxc.zooz.terminal.ui.components.bars

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tab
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

@OptIn(ExperimentalMaterial3Api::class)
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
    modifier: Modifier = Modifier
) {
    val formattedTitle = remember(activeSession?.title, activeSession?.sessionId) {
        formatSessionTitle(activeSession)
    }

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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = formattedTitle.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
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
            Box {
                IconButton(onClick = { onToggleMoreAction(true) }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Menu Opsi")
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
                    onSelectText = onSelectText
                )
            }
        }
    )
}
