package com.nxc.zooz.editor.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nxc.zooz.editor.model.EditorFileNode
import com.nxc.zooz.editor.model.FilePropertiesInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun UnsavedChangesExitDialog(
    onDismiss: () -> Unit,
    onDiscardAndExit: () -> Unit,
    onSaveAndExit: () -> Unit
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF141A24),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Ada perubahan belum disimpan",
                    style = TextStyle(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFE6EDF3)
                    )
                )
                Text(
                    text = "File yang sedang diedit memiliki perubahan yang belum disimpan. Simpan sebelum keluar?",
                    style = TextStyle(
                        fontSize = 13.sp,
                        color = Color(0xFF8B98A9)
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 1. Batal
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Batal",
                            style = TextStyle(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFCBD5E1)
                            )
                        )
                    }
                    // 2. Buang & Keluar
                    Box(
                        modifier = Modifier
                            .weight(1.2f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF43F5E).copy(alpha = 0.12f))
                            .border(1.dp, Color(0xFFF43F5E).copy(alpha = 0.30f), RoundedCornerShape(8.dp))
                            .clickable(onClick = onDiscardAndExit),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Buang & Keluar",
                            style = TextStyle(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFF43F5E)
                            )
                        )
                    }
                    // 3. Simpan & Keluar
                    Box(
                        modifier = Modifier
                            .weight(1.2f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF22D3EE))
                            .clickable(onClick = onSaveAndExit),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Simpan & Keluar",
                            style = TextStyle(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF0B0F17)
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CreateFileDialog(
    fileName: String,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onCreate: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat File Baru") },
        text = {
            OutlinedTextField(
                value = fileName,
                onValueChange = onValueChange,
                label = { Text("Nama File") },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = onCreate) {
                Text("Buat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun CreateFolderDialog(
    folderName: String,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onCreate: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat Folder Baru") },
        text = {
            OutlinedTextField(
                value = folderName,
                onValueChange = onValueChange,
                label = { Text("Nama Folder") },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = onCreate) {
                Text("Buat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun RenameDialog(
    node: EditorFileNode?,
    renameInput: String,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    if (node == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ubah Nama") },
        text = {
            OutlinedTextField(
                value = renameInput,
                onValueChange = onValueChange,
                label = { Text("Nama Baru") },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = onSave) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun DeleteDialog(
    node: EditorFileNode?,
    onDismiss: () -> Unit,
    onDelete: () -> Unit
) {
    if (node == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hapus ${node.name}?") },
        text = { Text("Tindakan ini tidak dapat dibatalkan.") },
        confirmButton = {
            TextButton(onClick = onDelete) {
                Text("Hapus", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun PropertiesDialog(
    info: FilePropertiesInfo?,
    isContainerRoot: Boolean,
    onToggleExecutable: () -> Unit,
    onDismiss: () -> Unit
) {
    if (info == null) return
    val dateStr = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault()).format(Date(info.lastModifiedMs))
    val sizeStr = if (info.isDirectory) "${info.itemCount ?: 0} item" else "${info.sizeBytes} bytes"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Properti: ${info.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Path Linux: ${info.linuxPath}", style = MaterialTheme.typography.bodySmall)
                Text("Tipe: ${if (info.isDirectory) "Direktori" else "File"}", style = MaterialTheme.typography.bodySmall)
                Text("Ukuran: $sizeStr", style = MaterialTheme.typography.bodySmall)
                Text("Terakhir Diubah: $dateStr", style = MaterialTheme.typography.bodySmall)
                Text("Izin: R:${if(info.isReadable) "1" else "0"} W:${if(info.isWritable) "1" else "0"} X:${if(info.isExecutable) "1" else "0"}", style = MaterialTheme.typography.bodySmall)

                if (!info.isDirectory && isContainerRoot) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Executable (+x)", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = info.isExecutable,
                            onCheckedChange = { onToggleExecutable() }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

@Composable
fun BinaryFileDialog(
    node: EditorFileNode?,
    onDismiss: () -> Unit,
    onForceOpen: () -> Unit
) {
    if (node == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("File Biner Terdeteksi") },
        text = { Text("File '${node.name}' tampak seperti file biner/non-teks. Tetap buka di editor?") },
        confirmButton = {
            TextButton(onClick = onForceOpen) {
                Text("Tetap Buka", color = MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun GoToLineDialog(
    initialLine: Int,
    onDismiss: () -> Unit,
    onGoToLine: (Int) -> Unit
) {
    var lineInput by remember { mutableStateOf(initialLine.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pergi ke Baris") },
        text = {
            OutlinedTextField(
                value = lineInput,
                onValueChange = { lineInput = it },
                label = { Text("Nomor Baris") },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val line = lineInput.toIntOrNull()
                if (line != null && line > 0) {
                    onGoToLine(line)
                }
            }) {
                Text("Lompat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
