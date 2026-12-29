package com.nxc.zooz.browser.ui.sheets

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.ConsoleMessage
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nxc.zooz.browser.engine.BrowserDevToolsBridge
import com.nxc.zooz.browser.model.ConsoleLogEntry
import com.nxc.zooz.core.theme.ZoozBrandFont
import org.json.JSONArray
import org.json.JSONObject

data class NetworkItem(
    val name: String,
    val initiatorType: String,
    val duration: Long,
    val transferSize: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserDevToolsSheet(
    activeWebView: WebView?,
    logs: List<ConsoleLogEntry>,
    onDismiss: () -> Unit,
    onClearLogs: () -> Unit,
    onAddLog: (ConsoleMessage.MessageLevel, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Console", "Elements", "Network", "Storage")

    var domSnapshot by remember { mutableStateOf<Map<String, Any>>(emptyMap()) }
    var isSnapshotLoading by remember { mutableStateOf(false) }

    var networkItems by remember { mutableStateOf<List<NetworkItem>>(emptyList()) }
    var isNetworkLoading by remember { mutableStateOf(false) }

    var localStorageMap by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var sessionStorageMap by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var cookiesStr by remember { mutableStateOf("") }
    var isStorageLoading by remember { mutableStateOf(false) }
    var activeStorageSubTab by remember { mutableIntStateOf(0) }

    var consoleFilter by remember { mutableStateOf("All") }
    var replInput by remember { mutableStateOf("") }
    val consoleListState = rememberLazyListState()

    fun loadDomSnapshot() {
        isSnapshotLoading = true
        BrowserDevToolsBridge.evalJs(activeWebView, BrowserDevToolsBridge.domSnapshotScript) { jsonStr ->
            isSnapshotLoading = false
            runCatching {
                val obj = JSONObject(jsonStr)
                val map = mutableMapOf<String, Any>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    map[key] = obj.get(key)
                }
                domSnapshot = map
            }.onFailure {
                domSnapshot = mapOf("error" to (it.message ?: "Failed to parse snapshot"))
            }
        }
    }

    fun loadNetworkEntries() {
        isNetworkLoading = true
        BrowserDevToolsBridge.evalJs(activeWebView, BrowserDevToolsBridge.networkEntriesScript) { jsonStr ->
            isNetworkLoading = false
            runCatching {
                val arr = JSONArray(jsonStr)
                val list = mutableListOf<NetworkItem>()
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    list.add(
                        NetworkItem(
                            name = item.optString("name", ""),
                            initiatorType = item.optString("initiatorType", "other"),
                            duration = item.optLong("duration", 0L),
                            transferSize = item.optLong("transferSize", 0L)
                        )
                    )
                }
                networkItems = list
            }.onFailure {
                networkItems = emptyList()
            }
        }
    }

    fun loadStorageData() {
        isStorageLoading = true
        BrowserDevToolsBridge.evalJs(activeWebView, BrowserDevToolsBridge.storageDataScript) { jsonStr ->
            isStorageLoading = false
            runCatching {
                val obj = JSONObject(jsonStr)
                val localObj = obj.optJSONObject("localStorage") ?: JSONObject()
                val localMap = mutableMapOf<String, String>()
                val localKeys = localObj.keys()
                while (localKeys.hasNext()) {
                    val k = localKeys.next()
                    localMap[k] = localObj.optString(k, "")
                }
                localStorageMap = localMap

                val sessionObj = obj.optJSONObject("sessionStorage") ?: JSONObject()
                val sessionMap = mutableMapOf<String, String>()
                val sessionKeys = sessionObj.keys()
                while (sessionKeys.hasNext()) {
                    val k = sessionKeys.next()
                    sessionMap[k] = sessionObj.optString(k, "")
                }
                sessionStorageMap = sessionMap

                cookiesStr = obj.optString("cookies", "")
            }.onFailure {
                localStorageMap = emptyMap()
                sessionStorageMap = emptyMap()
                cookiesStr = ""
            }
        }
    }

    LaunchedEffect(selectedTab) {
        when (selectedTab) {
            1 -> loadDomSnapshot()
            2 -> loadNetworkEntries()
            3 -> loadStorageData()
        }
    }

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty() && selectedTab == 0) {
            runCatching { consoleListState.scrollToItem(logs.lastIndex) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF141A24),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Zooz DevTools",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = ZoozBrandFont,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE6EDF3)
                    )
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        when (selectedTab) {
                            0 -> onClearLogs()
                            1 -> loadDomSnapshot()
                            2 -> loadNetworkEntries()
                            3 -> loadStorageData()
                        }
                    }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Muat Ulang", tint = Color(0xFF22D3EE))
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Tutup", tint = Color(0xFFE6EDF3))
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color(0xFF0F141C),
                contentColor = Color(0xFF22D3EE),
                edgePadding = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .background(Color(0xFF0F141C), RoundedCornerShape(8.dp))
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = when (index) {
                                    0 -> "Console (${logs.size})"
                                    1 -> "Elements"
                                    2 -> "Network (${networkItems.size})"
                                    else -> "Storage"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = ZoozBrandFont,
                                    fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selectedTab == index) Color(0xFF22D3EE) else Color(0xFF8B98A9)
                                )
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF0F141C),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
            ) {
                when (selectedTab) {
                    0 -> ConsoleTabContent(
                        logs = logs,
                        consoleFilter = consoleFilter,
                        onFilterChange = { consoleFilter = it },
                        onClearLogs = onClearLogs,
                        replInput = replInput,
                        onReplInputChange = { replInput = it },
                        onRunRepl = { code ->
                            if (code.isNotBlank()) {
                                onAddLog(ConsoleMessage.MessageLevel.LOG, "> $code")
                                BrowserDevToolsBridge.evalJs(activeWebView, code) { result ->
                                    onAddLog(ConsoleMessage.MessageLevel.LOG, "< $result")
                                }
                                replInput = ""
                            }
                        },
                        listState = consoleListState
                    )
                    1 -> ElementsTabContent(
                        snapshot = domSnapshot,
                        isLoading = isSnapshotLoading,
                        onRefresh = { loadDomSnapshot() }
                    )
                    2 -> NetworkTabContent(
                        items = networkItems,
                        isLoading = isNetworkLoading,
                        onRefresh = { loadNetworkEntries() }
                    )
                    3 -> StorageTabContent(
                        localStorageMap = localStorageMap,
                        sessionStorageMap = sessionStorageMap,
                        cookiesStr = cookiesStr,
                        isLoading = isStorageLoading,
                        subTab = activeStorageSubTab,
                        onSubTabChange = { activeStorageSubTab = it },
                        onRefresh = { loadStorageData() },
                        onRemoveItem = { type, key ->
                            val script = BrowserDevToolsBridge.removeStorageItemScript(type, key)
                            BrowserDevToolsBridge.evalJs(activeWebView, script) { _ ->
                                loadStorageData()
                            }
                        },
                        onClearStorage = { type ->
                            val script = BrowserDevToolsBridge.clearStorageScript(type)
                            BrowserDevToolsBridge.evalJs(activeWebView, script) { _ ->
                                loadStorageData()
                            }
                        },
                        onAddItem = { type, key, value ->
                            val script = BrowserDevToolsBridge.setStorageItemScript(type, key, value)
                            BrowserDevToolsBridge.evalJs(activeWebView, script) { _ ->
                                loadStorageData()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun ConsoleTabContent(
    logs: List<ConsoleLogEntry>,
    consoleFilter: String,
    onFilterChange: (String) -> Unit,
    onClearLogs: () -> Unit,
    replInput: String,
    onReplInputChange: (String) -> Unit,
    onRunRepl: (String) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState
) {
    val filteredLogs = remember(logs, consoleFilter) {
        when (consoleFilter) {
            "Log" -> logs.filter { it.level == ConsoleMessage.MessageLevel.LOG }
            "Warn" -> logs.filter { it.level == ConsoleMessage.MessageLevel.WARNING }
            "Error" -> logs.filter { it.level == ConsoleMessage.MessageLevel.ERROR }
            else -> logs
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("All", "Log", "Warn", "Error").forEach { filter ->
                FilterChip(
                    selected = consoleFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter, style = MaterialTheme.typography.bodySmall) }
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onClearLogs) {
                Text("Bersihkan", color = Color(0xFFF43F5E))
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (filteredLogs.isEmpty()) {
                Text(
                    "Belum ada log.",
                    color = Color(0xFF8B98A9),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filteredLogs) { log ->
                        Text(
                            text = log.text,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = when (log.level) {
                                ConsoleMessage.MessageLevel.ERROR -> Color(0xFFF43F5E)
                                ConsoleMessage.MessageLevel.WARNING -> Color(0xFFF59E0B)
                                else -> Color(0xFFE6EDF3)
                            }
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = replInput,
                onValueChange = onReplInputChange,
                placeholder = { Text("Evaluasi JavaScript...", color = Color(0xFF8B98A9), style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFFE6EDF3)
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onRunRepl(replInput) }),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = { onRunRepl(replInput) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22D3EE), contentColor = Color(0xFF0F141C))
            ) {
                Text("Run", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ElementsTabContent(
    snapshot: Map<String, Any>,
    isLoading: Boolean,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    val html = snapshot["html"] as? String ?: ""
    val title = snapshot["title"] as? String ?: "-"
    val url = snapshot["url"] as? String ?: "-"
    val dimensions = snapshot["dimensions"] as? String ?: "-"
    val elementCount = snapshot["elementCount"] ?: 0
    val scriptCount = snapshot["scriptCount"] ?: 0
    val imgCount = snapshot["imgCount"] ?: 0
    val linkCount = snapshot["linkCount"] ?: 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("DOM & HTML Source", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color(0xFFE6EDF3))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onRefresh, enabled = !isLoading) {
                    Text(if (isLoading) "Memuat..." else "Muat Ulang Snapshot")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("HTML Source", html))
                        Toast.makeText(context, "HTML source disalin", Toast.LENGTH_SHORT).show()
                    },
                    enabled = html.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22D3EE), contentColor = Color(0xFF0F141C))
                ) {
                    Text("Salin Source")
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Title: $title", style = MaterialTheme.typography.bodySmall, color = Color(0xFFE6EDF3), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("URL: $url", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8B98A9), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Viewport: $dimensions | Elements: $elementCount | Scripts: $scriptCount | Img: $imgCount | Links: $linkCount", style = MaterialTheme.typography.bodySmall, color = Color(0xFF22D3EE))
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color(0xFF0A0E14), RoundedCornerShape(8.dp))
                .padding(8.dp)
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    Text(
                        text = if (html.isBlank()) "Snapshot kosong atau halaman belum siap." else html,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFFE6EDF3)
                    )
                }
            }
        }
    }
}

@Composable
fun NetworkTabContent(
    items: List<NetworkItem>,
    isLoading: Boolean,
    onRefresh: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Resource Network (${items.size})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color(0xFFE6EDF3))
            Button(onClick = onRefresh, enabled = !isLoading) {
                Text(if (isLoading) "Memuat..." else "Muat Ulang")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            if (items.isEmpty()) {
                Text(
                    text = "Belum ada resource network tercatat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8B98A9),
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(items) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFF22D3EE),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Type: ${item.initiatorType}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8B98A9))
                                    Text("Durasi: ${item.duration} ms", style = MaterialTheme.typography.labelSmall, color = Color(0xFF10B981))
                                    Text("Size: ${item.transferSize} B", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF59E0B))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StorageTabContent(
    localStorageMap: Map<String, String>,
    sessionStorageMap: Map<String, String>,
    cookiesStr: String,
    isLoading: Boolean,
    subTab: Int,
    onSubTabChange: (Int) -> Unit,
    onRefresh: () -> Unit,
    onRemoveItem: (String, String) -> Unit,
    onClearStorage: (String) -> Unit,
    onAddItem: (String, String, String) -> Unit
) {
    val context = LocalContext.current
    var showAddDialog by remember { mutableStateOf(false) }
    var newKey by remember { mutableStateOf("") }
    var newValue by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(selected = subTab == 0, onClick = { onSubTabChange(0) }, label = { Text("Local (${localStorageMap.size})") })
                FilterChip(selected = subTab == 1, onClick = { onSubTabChange(1) }, label = { Text("Session (${sessionStorageMap.size})") })
                FilterChip(selected = subTab == 2, onClick = { onSubTabChange(2) }, label = { Text("Cookies") })
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Muat Ulang", tint = Color(0xFF22D3EE))
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (subTab != 2) {
                Button(onClick = { showAddDialog = true }, modifier = Modifier.height(36.dp)) {
                    Text("+ Tambah", style = MaterialTheme.typography.labelSmall)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { onClearStorage(if (subTab == 0) "localStorage" else "sessionStorage") },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E)),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text("Hapus Semua", style = MaterialTheme.typography.labelSmall)
                }
            } else {
                Button(
                    onClick = { onClearStorage("cookies") },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E)),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text("Hapus Cookies", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when (subTab) {
                0 -> StorageMapList(localStorageMap, "localStorage", onRemoveItem, context)
                1 -> StorageMapList(sessionStorageMap, "sessionStorage", onRemoveItem, context)
                2 -> CookiesView(cookiesStr, context)
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Tambah ${if (subTab == 0) "LocalStorage" else "SessionStorage"}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newKey, onValueChange = { newKey = it }, label = { Text("Key") }, singleLine = true)
                    OutlinedTextField(value = newValue, onValueChange = { newValue = it }, label = { Text("Value") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (newKey.isNotBlank()) {
                        onAddItem(if (subTab == 0) "localStorage" else "sessionStorage", newKey, newValue)
                        newKey = ""
                        newValue = ""
                        showAddDialog = false
                    }
                }) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
fun StorageMapList(
    map: Map<String, String>,
    storageType: String,
    onRemoveItem: (String, String) -> Unit,
    context: Context
) {
    if (map.isEmpty()) {
        Text("Tidak ada data penyimpanan.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8B98A9), modifier = Modifier.padding(16.dp))
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(map.entries.toList()) { entry ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.key, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Color(0xFF22D3EE))
                            Text(entry.value, style = MaterialTheme.typography.bodySmall, color = Color(0xFFE6EDF3), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Row {
                            IconButton(onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Value", entry.value))
                                Toast.makeText(context, "Nilai disalin", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Salin", tint = Color(0xFF8B98A9), modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onRemoveItem(storageType, entry.key) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Hapus", tint = Color(0xFFF43F5E), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CookiesView(cookiesStr: String, context: Context) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Cookies", cookiesStr))
                Toast.makeText(context, "Cookies disalin", Toast.LENGTH_SHORT).show()
            }, modifier = Modifier.height(36.dp)) {
                Text("Salin Cookies", style = MaterialTheme.typography.labelSmall)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color(0xFF0A0E14), RoundedCornerShape(8.dp))
                .padding(8.dp)
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    Text(
                        text = if (cookiesStr.isBlank()) "Tidak ada cookie aktif." else cookiesStr,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFFE6EDF3)
                    )
                }
            }
        }
    }
}
