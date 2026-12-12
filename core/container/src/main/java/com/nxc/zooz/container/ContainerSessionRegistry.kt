package com.nxc.zooz.container

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ContainerRuntimeStatus(
    val terminalCount: Int = 0,
    val isGuiActive: Boolean = false
)

object ContainerSessionRegistry {
    private val _statuses = MutableStateFlow<Map<String, ContainerRuntimeStatus>>(emptyMap())
    val statuses: StateFlow<Map<String, ContainerRuntimeStatus>> = _statuses.asStateFlow()

    private val lock = Any()

    fun updateTerminalCount(containerId: String, count: Int) {
        if (containerId.isBlank()) return
        synchronized(lock) {
            val currentMap = _statuses.value.toMutableMap()
            val existing = currentMap[containerId] ?: ContainerRuntimeStatus()
            val updated = existing.copy(terminalCount = count.coerceAtLeast(0))
            if (updated.terminalCount == 0 && !updated.isGuiActive) {
                currentMap.remove(containerId)
            } else {
                currentMap[containerId] = updated
            }
            _statuses.value = currentMap
        }
    }

    fun updateGuiActive(containerId: String, active: Boolean) {
        if (containerId.isBlank()) return
        synchronized(lock) {
            val currentMap = _statuses.value.toMutableMap()
            val existing = currentMap[containerId] ?: ContainerRuntimeStatus()
            val updated = existing.copy(isGuiActive = active)
            if (updated.terminalCount == 0 && !updated.isGuiActive) {
                currentMap.remove(containerId)
            } else {
                currentMap[containerId] = updated
            }
            _statuses.value = currentMap
        }
    }

    fun getStatus(containerId: String): ContainerRuntimeStatus {
        return _statuses.value[containerId] ?: ContainerRuntimeStatus()
    }
}
