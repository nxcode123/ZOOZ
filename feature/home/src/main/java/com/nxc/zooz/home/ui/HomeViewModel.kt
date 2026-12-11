package com.nxc.zooz.home.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nxc.zooz.container.model.ContainerStorageInfo
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.gui.data.server.GuiServerManager
import com.nxc.zooz.terminal.domain.model.SessionStatus
import com.nxc.zooz.terminal.domain.usecase.ManageTerminalSessionUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(
    private val rootfsRepository: RootfsRepository,
    private val manageSession: ManageTerminalSessionUseCase,
    private val guiServerManager: GuiServerManager,
    private val dispatchers: DispatcherProvider
) : ViewModel() {

    private val containerStorageInfos = MutableStateFlow<Map<String, ContainerStorageInfo>>(emptyMap())

    init {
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

    val uiState: StateFlow<HomeUiState> = combine(
        rootfsRepository.observeContainers(),
        manageSession.sessions,
        guiServerManager.state,
        containerStorageInfos
    ) { containers, sessions, guiState, storageInfos ->
        val containerUis = containers.map { container ->
            val isRunning = sessions.any {
                it.containerId == container.id &&
                    (it.status == SessionStatus.RUNNING || it.status == SessionStatus.STARTING)
            }
            val isDesktopRunning = guiState.isRunning && guiState.containerId == container.id
            val info = storageInfos[container.id]
            val storageLabel = if (info != null) {
                if (info.reclaimableCacheBytes > 10 * 1024 * 1024L && info.formattedCache.isNotBlank()) {
                    "${info.formattedTotal} • ${info.formattedCache} cache"
                } else {
                    info.formattedTotal
                }
            } else {
                "Menghitung..."
            }
            ProotContainerUi(
                id = container.id,
                name = container.name,
                distroLabel = container.distroLabel,
                architecture = container.architecture,
                rootfsPath = container.rootfsPath,
                rootfsReady = true,
                isSessionRunning = isRunning,
                isDesktopRunning = isDesktopRunning,
                storageSizeLabel = storageLabel,
                reclaimableCacheBytes = info?.reclaimableCacheBytes ?: 0L,
                reclaimableCacheLabel = info?.formattedCache ?: ""
            )
        }
        HomeUiState(
            containers = containerUis,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(isLoading = true)
    )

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
            rootfsRepository: RootfsRepository,
            manageSession: ManageTerminalSessionUseCase,
            guiServerManager: GuiServerManager,
            dispatchers: DispatcherProvider
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HomeViewModel(
                    rootfsRepository = rootfsRepository,
                    manageSession = manageSession,
                    guiServerManager = guiServerManager,
                    dispatchers = dispatchers
                ) as T
            }
        }
    }
}
