package com.nxc.zooz.settings.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nxc.zooz.container.model.BackupSnapshot
import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.ProotContainer
import com.nxc.zooz.container.model.RootfsState
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.container.repository.ConfigRepository
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.container.usecase.ManageBackupUseCase
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.core.fs.FileTreeCleaner
import com.nxc.zooz.core.result.AppResult
import com.nxc.zooz.terminal.domain.usecase.ManageTerminalSessionUseCase
import java.io.File
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val containerId: String? = null,
    val containerNameInput: String = "",
    val rootfsState: RootfsState = RootfsState.NotInstalled,
    val prootConfig: ProotConfig = ProotConfig(),
    val userConfig: UserAccountConfig = UserAccountConfig(),
    val backups: List<BackupSnapshot> = emptyList(),
    val backupLabelInput: String = "",
    val isBusy: Boolean = false,
    val operationMessage: String? = null,
    val operationFraction: Float? = null,
    val pendingDeleteSnapshot: BackupSnapshot? = null,
    val pendingRestoreSnapshot: BackupSnapshot? = null,
    val showDeleteContainerDialog: Boolean = false
)

sealed interface SettingsUiEffect {
    data class ShowSnackbar(val message: String) : SettingsUiEffect
    data object NavigateBack : SettingsUiEffect
}

class SettingsViewModel(
    private val containerId: String?,
    private val configRepository: ConfigRepository,
    private val rootfsRepository: RootfsRepository,
    private val manageBackup: ManageBackupUseCase,
    private val manageSession: ManageTerminalSessionUseCase,
    private val dispatchers: DispatcherProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState(containerId = containerId))
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _effects = Channel<SettingsUiEffect>(Channel.BUFFERED)
    val effects: Flow<SettingsUiEffect> = _effects.receiveAsFlow()

    private var activeContainer: ProotContainer? = null

    init {
        loadContainerContext()
        refreshBackups()
    }

    private fun loadContainerContext() {
        viewModelScope.launch(dispatchers.io) {
            if (containerId != null) {
                val container = rootfsRepository.getContainer(containerId)
                activeContainer = container
                val rootfsDir = container?.let { File(it.rootfsPath) }
                val readyState = if (container != null && rootfsDir != null && rootfsDir.exists()) {
                    RootfsState.Ready(
                        distroName = container.name,
                        arch = container.architecture,
                        rootfsPath = container.rootfsPath,
                        sizeBytes = FileTreeCleaner.calculateDirectorySizeBytes(rootfsDir)
                    )
                } else {
                    RootfsState.NotInstalled
                }
                val prootCfg = configRepository.getProotConfigForContainer(containerId)
                val userCfg = configRepository.getUserAccountConfigForContainer(containerId)

                _uiState.update {
                    it.copy(
                        containerNameInput = container?.name ?: "",
                        rootfsState = readyState,
                        prootConfig = prootCfg,
                        userConfig = userCfg
                    )
                }
            } else {
                val prootCfg = configRepository.getProotConfigOnce()
                val userCfg = configRepository.getUserAccountConfigOnce()
                _uiState.update {
                    it.copy(
                        prootConfig = prootCfg,
                        userConfig = userCfg
                    )
                }
            }
        }
    }

    fun refreshBackups() {
        viewModelScope.launch(dispatchers.io) {
            when (val res = manageBackup.listBackups(containerId)) {
                is AppResult.Success -> _uiState.update { it.copy(backups = res.data) }
                is AppResult.Error -> _effects.send(SettingsUiEffect.ShowSnackbar(res.message))
                is AppResult.Progress -> Unit
            }
        }
    }

    fun updateContainerName(name: String) {
        _uiState.update { it.copy(containerNameInput = name) }
    }

    fun updateBackupLabel(label: String) {
        _uiState.update { it.copy(backupLabelInput = label) }
    }

    fun updateProotConfig(config: ProotConfig) {
        _uiState.update { it.copy(prootConfig = config) }
    }

    fun updateUserConfig(config: UserAccountConfig) {
        _uiState.update { it.copy(userConfig = config) }
    }

    fun saveConfigurations() {
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isBusy = true, operationMessage = "Menyimpan konfigurasi...") }
            runCatching {
                val state = _uiState.value
                if (containerId != null) {
                    configRepository.updateProotConfigForContainer(containerId, state.prootConfig)
                    configRepository.updateUserAccountConfigForContainer(containerId, state.userConfig)

                    val trimmedName = state.containerNameInput.trim()
                    val current = activeContainer
                    if (current != null && trimmedName.isNotEmpty() && trimmedName != current.name) {
                        val renamed = current.copy(name = trimmedName)
                        rootfsRepository.registerContainer(renamed)
                        activeContainer = renamed
                    }
                } else {
                    configRepository.updateProotConfig(state.prootConfig)
                    configRepository.updateUserAccountConfig(state.userConfig)
                }
            }.onSuccess {
                _uiState.update { it.copy(isBusy = false, operationMessage = null, operationFraction = null) }
                _effects.send(SettingsUiEffect.ShowSnackbar("Konfigurasi kontainer tersimpan."))
            }.onFailure { ex ->
                _uiState.update { it.copy(isBusy = false, operationMessage = null, operationFraction = null) }
                _effects.send(SettingsUiEffect.ShowSnackbar("Gagal menyimpan konfigurasi: ${ex.message}"))
            }
        }
    }

    fun createBackup() {
        if (_uiState.value.isBusy) return
        val label = _uiState.value.backupLabelInput.takeIf { it.isNotBlank() }
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isBusy = true, operationMessage = "Membuat snapshot backup...", operationFraction = 0.05f) }
            runCatching {
                manageBackup.createBackup(containerId, label).collect { item ->
                    when (item) {
                        is AppResult.Progress -> _uiState.update {
                            it.copy(isBusy = true, operationMessage = item.message, operationFraction = item.fraction)
                        }
                        is AppResult.Success -> {
                            _uiState.update {
                                it.copy(isBusy = false, backupLabelInput = "", operationMessage = null, operationFraction = null)
                            }
                            refreshBackups()
                            _effects.send(SettingsUiEffect.ShowSnackbar("Backup dibuat: ${item.data.displayName}"))
                        }
                        is AppResult.Error -> {
                            _uiState.update { it.copy(isBusy = false, operationMessage = null, operationFraction = null) }
                            _effects.send(SettingsUiEffect.ShowSnackbar("Gagal membuat backup: ${item.message}"))
                        }
                    }
                }
            }.onFailure { ex ->
                _uiState.update { it.copy(isBusy = false, operationMessage = null, operationFraction = null) }
                _effects.send(SettingsUiEffect.ShowSnackbar("Gagal membuat backup: ${ex.message ?: "Kesalahan tidak diketahui"}"))
            }
        }
    }

    fun requestRestore(snapshot: BackupSnapshot) {
        _uiState.update { it.copy(pendingRestoreSnapshot = snapshot) }
    }

    fun dismissRestoreDialog() {
        _uiState.update { it.copy(pendingRestoreSnapshot = null) }
    }

    fun confirmRestore() {
        val snapshot = _uiState.value.pendingRestoreSnapshot ?: return
        _uiState.update { it.copy(pendingRestoreSnapshot = null) }
        viewModelScope.launch(dispatchers.io) {
            closeTargetSessions()
            _uiState.update {
                it.copy(isBusy = true, operationMessage = "Memulihkan snapshot ${snapshot.displayName}...", operationFraction = 0.1f)
            }
            runCatching {
                manageBackup.restoreBackup(containerId, snapshot).collect { item ->
                    when (item) {
                        is AppResult.Progress -> _uiState.update {
                            it.copy(isBusy = true, operationMessage = item.message, operationFraction = item.fraction)
                        }
                        is AppResult.Success -> {
                            _uiState.update { it.copy(isBusy = false, operationMessage = null, operationFraction = null) }
                            loadContainerContext()
                            _effects.send(SettingsUiEffect.ShowSnackbar("Rootfs berhasil di-restore."))
                        }
                        is AppResult.Error -> {
                            _uiState.update { it.copy(isBusy = false, operationMessage = null, operationFraction = null) }
                            _effects.send(SettingsUiEffect.ShowSnackbar("Gagal me-restore backup: ${item.message}"))
                        }
                    }
                }
            }.onFailure { ex ->
                _uiState.update { it.copy(isBusy = false, operationMessage = null, operationFraction = null) }
                _effects.send(SettingsUiEffect.ShowSnackbar("Gagal me-restore backup: ${ex.message ?: "Kesalahan tidak diketahui"}"))
            }
        }
    }

    fun requestDeleteSnapshot(snapshot: BackupSnapshot) {
        _uiState.update { it.copy(pendingDeleteSnapshot = snapshot) }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(pendingDeleteSnapshot = null) }
    }

    fun confirmDeleteSnapshot() {
        val snapshot = _uiState.value.pendingDeleteSnapshot ?: return
        _uiState.update { it.copy(pendingDeleteSnapshot = null) }
        viewModelScope.launch(dispatchers.io) {
            when (val res = manageBackup.deleteBackup(snapshot)) {
                is AppResult.Success -> {
                    refreshBackups()
                    _effects.send(SettingsUiEffect.ShowSnackbar("Backup dihapus."))
                }
                is AppResult.Error -> _effects.send(SettingsUiEffect.ShowSnackbar(res.message))
                is AppResult.Progress -> Unit
            }
        }
    }

    fun requestDeleteContainer() {
        _uiState.update { it.copy(showDeleteContainerDialog = true) }
    }

    fun dismissDeleteContainerDialog() {
        _uiState.update { it.copy(showDeleteContainerDialog = false) }
    }

    fun confirmDeleteContainer() {
        _uiState.update { it.copy(showDeleteContainerDialog = false, isBusy = true, operationMessage = "Menghapus kontainer...") }
        viewModelScope.launch(dispatchers.io) {
            closeTargetSessions()
            if (containerId != null) {
                rootfsRepository.deleteContainer(containerId)
                _uiState.update { it.copy(isBusy = false, operationMessage = null, operationFraction = null) }
                _effects.send(SettingsUiEffect.ShowSnackbar("Kontainer dihapus."))
                _effects.send(SettingsUiEffect.NavigateBack)
            } else {
                when (val res = manageBackup.resetRootfs()) {
                    is AppResult.Success -> {
                        _uiState.update { it.copy(isBusy = false, operationMessage = null, operationFraction = null) }
                        _effects.send(SettingsUiEffect.ShowSnackbar("Semua rootfs direset."))
                        _effects.send(SettingsUiEffect.NavigateBack)
                    }
                    is AppResult.Error -> {
                        _uiState.update { it.copy(isBusy = false, operationMessage = null, operationFraction = null) }
                        _effects.send(SettingsUiEffect.ShowSnackbar(res.message))
                    }
                    is AppResult.Progress -> Unit
                }
            }
        }
    }

    private suspend fun closeTargetSessions() {
        if (containerId != null) {
            manageSession.sessions.value
                .filter { it.containerId == containerId }
                .forEach { manageSession.closeSession(it.sessionId, force = true) }
        } else {
            manageSession.closeAllSessions(force = true)
        }
    }

    companion object {
        fun factory(
            containerId: String?,
            configRepository: ConfigRepository,
            rootfsRepository: RootfsRepository,
            manageBackup: ManageBackupUseCase,
            manageSession: ManageTerminalSessionUseCase,
            dispatchers: DispatcherProvider
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SettingsViewModel(
                    containerId = containerId,
                    configRepository = configRepository,
                    rootfsRepository = rootfsRepository,
                    manageBackup = manageBackup,
                    manageSession = manageSession,
                    dispatchers = dispatchers
                ) as T
            }
        }
    }
}
