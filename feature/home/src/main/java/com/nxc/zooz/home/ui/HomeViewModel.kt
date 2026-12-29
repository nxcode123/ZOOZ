package com.nxc.zooz.home.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nxc.zooz.container.ContainerSessionRegistry
import com.nxc.zooz.container.model.ContainerStorageInfo
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.core.logging.ZoozLogger
import com.nxc.zooz.core.update.AppUpdateInfo
import com.nxc.zooz.core.update.AppUpdateManager
import com.nxc.zooz.core.update.AppUpdateResult
import com.nxc.zooz.gui.data.server.GuiServerManager
import com.nxc.zooz.terminal.domain.model.SessionStatus
import com.nxc.zooz.terminal.domain.usecase.ManageTerminalSessionUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private data class UpdateState(
    val availableUpdate: AppUpdateInfo? = null,
    val showUpdateDialog: Boolean = false,
    val currentVersion: String = ""
)

class HomeViewModel(
    private val context: Context,
    private val rootfsRepository: RootfsRepository,
    private val manageSession: ManageTerminalSessionUseCase,
    private val guiServerManager: GuiServerManager,
    private val dispatchers: DispatcherProvider
) : ViewModel() {

    private val containerStorageInfos = MutableStateFlow<Map<String, ContainerStorageInfo>>(emptyMap())
    private val availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    private val showUpdateDialog = MutableStateFlow(false)
    private val currentVersion = MutableStateFlow("")

    private val updateState = combine(
        availableUpdate,
        showUpdateDialog,
        currentVersion
    ) { info, show, version ->
        UpdateState(info, show, version)
    }

    init {
        viewModelScope.launch(dispatchers.io) {
            val apiUrl = AppUpdateManager.getLatestReleaseApiUrl() ?: "N/A"
            val currentVersionStr = AppUpdateManager.getCurrentVersion(context.applicationContext)
            when (val result = AppUpdateManager.checkUpdate(context.applicationContext, isManualCheck = false)) {
                is AppUpdateResult.UpdateAvailable -> {
                    ZoozLogger.d("HomeViewModel", "Update available: remote=${result.updateInfo.remoteVersion}, current=${result.currentVersion}, API URL: $apiUrl")
                    availableUpdate.value = result.updateInfo
                    currentVersion.value = result.currentVersion
                }
                is AppUpdateResult.NoUpdateAvailable -> {
                    ZoozLogger.d("HomeViewModel", "No update available. currentVersion=${result.currentVersion}, API URL: $apiUrl")
                    currentVersion.value = result.currentVersion
                }
                is AppUpdateResult.Error -> {
                    ZoozLogger.e("HomeViewModel", "App update check error: ${result.exception.message}, currentVersion=$currentVersionStr, API URL: $apiUrl", result.exception)
                }
                is AppUpdateResult.NotConfigured -> {
                    ZoozLogger.w("HomeViewModel", "App update check not configured. currentVersion=$currentVersionStr, API URL: $apiUrl")
                }
            }
        }

        viewModelScope.launch(dispatchers.io) {
            rootfsRepository.observeContainers().collect { containers ->
                val infoMap = mutableMapOf<String, ContainerStorageInfo>()
                containers.forEach { container ->
                    val info = rootfsRepository.getContainerStorageInfo(container.id)
                    infoMap[container.id] = info
                }
                containerStorageInfos.value = infoMap
            }
        }
    }

    private fun formatRelativeTime(timestamp: Long): String {
        if (timestamp <= 0L) return "Belum pernah"
        val diff = System.currentTimeMillis() - timestamp
        if (diff < 0) return "Baru saja"
        val minutes = diff / (60 * 1000)
        val hours = minutes / 60
        val days = hours / 24
        return when {
            minutes < 1 -> "Baru saja"
            minutes < 60 -> "$minutes mnt lalu"
            hours < 24 -> "$hours jam lalu"
            days < 7 -> "$days hari lalu"
            else -> {
                val sdf = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault())
                sdf.format(java.util.Date(timestamp))
            }
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        rootfsRepository.observeContainers(),
        manageSession.sessions,
        guiServerManager.state,
        containerStorageInfos,
        updateState
    ) { containers, sessions, guiState, storageInfos, updateInfo ->
        val runtimeStatuses = ContainerSessionRegistry.statuses.value
        val containerUis = containers.map { container ->
            val runtimeStatus = runtimeStatuses[container.id] ?: com.nxc.zooz.container.ContainerRuntimeStatus()
            val terminalCount = runtimeStatus.terminalCount
            val isGuiActive = runtimeStatus.isGuiActive

            val isRunning = sessions.any {
                it.containerId == container.id &&
                    (it.status == SessionStatus.RUNNING || it.status == SessionStatus.STARTING)
            } || terminalCount > 0
            val isDesktopRunning = (guiState.isRunning && guiState.containerId == container.id) || isGuiActive

            val info = storageInfos[container.id]
            val storageLabel = info?.formattedTotal ?: "Menghitung..."

            val cacheLabel = if (info != null) {
                val bytes = info.reclaimableCacheBytes
                if (bytes < 1_048_576L) {
                    "< 1 MB"
                } else {
                    val mb = bytes / (1024.0 * 1024.0)
                    if (mb >= 1024.0) {
                        val gb = mb / 1024.0
                        val formattedGb = String.format(java.util.Locale.US, "%.1f GB", gb)
                        if (formattedGb.endsWith(".0 GB")) {
                            "${formattedGb.substringBefore(".0")} GB"
                        } else {
                            formattedGb
                        }
                    } else {
                        String.format(java.util.Locale.US, "%.0f MB", mb)
                    }
                }
            } else {
                "..."
            }

            val systemAndShell = "${container.distroLabel} • ${container.userShellLabel}"
            val desktop = container.installedDesktop?.takeIf { it.isNotBlank() } ?: "CLI Only"
            val lastUsed = formatRelativeTime(container.lastUsedAt)

            ProotContainerUi(
                id = container.id,
                name = container.name,
                distroLabel = container.distroLabel,
                systemAndShellLabel = systemAndShell,
                architecture = container.architecture,
                rootfsPath = container.rootfsPath,
                rootfsReady = true,
                isSessionRunning = isRunning,
                isDesktopRunning = isDesktopRunning,
                terminalCount = terminalCount,
                isGuiActive = isGuiActive,
                storageSizeBytes = info?.totalBytes ?: 0L,
                storageSizeLabel = storageLabel,
                reclaimableCacheBytes = info?.reclaimableCacheBytes ?: 0L,
                reclaimableCacheLabel = cacheLabel,
                desktopLabel = desktop,
                lastUsedLabel = lastUsed
            )
        }
        HomeUiState(
            containers = containerUis,
            isLoading = false,
            availableUpdate = updateInfo.availableUpdate,
            showUpdateDialog = updateInfo.showUpdateDialog,
            currentVersion = updateInfo.currentVersion
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(isLoading = true)
    )

    fun showUpdateDialog() {
        showUpdateDialog.value = true
    }

    fun dismissUpdateDialog(skipThisVersion: Boolean = false) {
        showUpdateDialog.value = false
        if (skipThisVersion) {
            val updateInfo = availableUpdate.value
            if (updateInfo != null) {
                viewModelScope.launch(dispatchers.io) {
                    AppUpdateManager.saveSkippedVersion(context.applicationContext, updateInfo.remoteVersion)
                }
            }
        }
    }

    fun cleanCache(containerId: String, onCleaned: (String) -> Unit) {
        viewModelScope.launch(dispatchers.io) {
            val freedBytes = rootfsRepository.cleanContainerCache(containerId)
            val info = rootfsRepository.getContainerStorageInfo(containerId)
            val currentMap = containerStorageInfos.value.toMutableMap()
            currentMap[containerId] = info
            containerStorageInfos.value = currentMap

            val freedStr = if (freedBytes >= 1024 * 1024L) {
                String.format(java.util.Locale.US, "%.1f MB", freedBytes / (1024.0 * 1024.0))
            } else {
                "${freedBytes / 1024} KB"
            }
            onCleaned(freedStr)
        }
    }

    fun stopSession(containerId: String) {
        viewModelScope.launch(dispatchers.io) {
            manageSession.sessions.value
                .filter { it.containerId == containerId }
                .forEach { manageSession.closeSession(it.sessionId, force = true) }

            if (guiServerManager.state.value.containerId == containerId) {
                guiServerManager.stopServer()
            }
        }
    }

    fun deleteContainer(containerId: String) {
        viewModelScope.launch(dispatchers.io) {
            manageSession.sessions.value
                .filter { it.containerId == containerId }
                .forEach { manageSession.closeSession(it.sessionId, force = true) }

            if (guiServerManager.state.value.containerId == containerId) {
                guiServerManager.stopServer()
            }

            rootfsRepository.deleteContainer(containerId)
        }
    }

    companion object {
        fun factory(
            context: Context,
            rootfsRepository: RootfsRepository,
            manageSession: ManageTerminalSessionUseCase,
            guiServerManager: GuiServerManager,
            dispatchers: DispatcherProvider
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HomeViewModel(
                    context = context,
                    rootfsRepository = rootfsRepository,
                    manageSession = manageSession,
                    guiServerManager = guiServerManager,
                    dispatchers = dispatchers
                ) as T
            }
        }
    }
}
