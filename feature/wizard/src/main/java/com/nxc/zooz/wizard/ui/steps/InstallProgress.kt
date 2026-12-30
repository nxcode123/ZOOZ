package com.nxc.zooz.wizard.ui.steps

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.nxc.zooz.feature.wizard.R
import com.nxc.zooz.core.components.ConsoleLogViewer

@Composable
fun Step5InstallProgress(
    isInstalling: Boolean,
    fraction: Float?,
    statusMessage: String,
    logs: List<String>,
    errorMessage: String?,
    installCompleted: Boolean,
    onRetry: () -> Unit,
    onFinishToTerminal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            SelectionContainer {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = statusMessage.ifEmpty { "Memproses instalasi..." },
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (fraction != null) {
                        LinearProgressIndicator(
                            progress = { fraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "${(fraction.coerceIn(0f, 1f) * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (isInstalling) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        ConsoleLogViewer(
            lines = logs,
            expand = true,
            modifier = Modifier.weight(1f)
        )

        if (!isInstalling && errorMessage != null) {
            SelectionContainer {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val fullLog = buildString {
                            appendLine("--- STATUS ---")
                            appendLine(statusMessage)
                            appendLine("--- ERROR ---")
                            appendLine(errorMessage)
                            appendLine("--- LOGS ---")
                            logs.forEach { appendLine(it) }
                        }
                        clipboardManager.setText(AnnotatedString(fullLog))
                        Toast.makeText(context, "Info error dan log berhasil disalin ke clipboard", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    Text("Salin Info Error")
                }
                Button(
                    onClick = onRetry,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_retry_install))
                }
            }
        } else if (!isInstalling && installCompleted) {
            Button(
                onClick = onFinishToTerminal,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.action_install_completed))
            }
        }
    }
}
