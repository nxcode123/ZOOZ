package com.nxc.zooz.wizard.ui.screens

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.container.repository.ConfigRepository
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.container.usecase.InspectArchiveUseCase
import com.nxc.zooz.container.usecase.InstallRootfsUseCase
import com.nxc.zooz.container.usecase.RunSystemAuditUseCase
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.core.result.AppResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SetupWizardViewModel(
    application: Application,
    private val isNewContainer: Boolean,
    private val targetContainerId: String?,
    private val runSystemAudit: RunSystemAuditUseCase,
    private val inspectArchive: InspectArchiveUseCase,
    private val installRootfs: InstallRootfsUseCase,
    private val configRepository: ConfigRepository,
    private val rootfsRepository: RootfsRepository,
    private val dispatchers: DispatcherProvider
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(WizardUiState())
    val uiState: StateFlow<WizardUiState> = _uiState.asStateFlow()

    private val _effects = Channel<WizardUiEffect>(Channel.BUFFERED)
    val effects: Flow<WizardUiEffect> = _effects.receiveAsFlow()

    private var installJob: Job? = null

    init {
        loadSavedConfigs()
        runAudit()
    }

    private fun loadSavedConfigs() {
        viewModelScope.launch(dispatchers.io) {
            val proot = configRepository.getProotConfigOnce()
            val user = configRepository.getUserAccountConfigOnce()
            _uiState.update {
                it.copy(
                    prootConfig = proot,
                    userConfig = user
                )
            }
        }
    }

    fun runAudit() {
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isAuditing = true) }
            when (val res = runSystemAudit()) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isAuditing = false,
                            auditReport = res.data
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isAuditing = false) }
                    _effects.send(WizardUiEffect.ShowSnackbar(res.message))
                }
                is AppResult.Progress -> Unit
            }
        }
    }

    fun requestNotificationPermission() {
        viewModelScope.launch {
            _effects.send(WizardUiEffect.RequestNotificationPermission)
        }
    }

    fun requestStoragePermissions() {
        viewModelScope.launch {
            _effects.send(WizardUiEffect.RequestStoragePermissions)
        }
    }

    fun requestPickArchive() {
        viewModelScope.launch {
            _effects.send(WizardUiEffect.LaunchArchivePicker)
        }
    }

    fun onArchiveSelected(uri: Uri) {
        _uiState.update {
            it.copy(
                selectedArchiveUri = uri,
                archiveReport = null,
                isInspectingArchive = true,
                inspectFraction = 0f,
                inspectStatusMessage = "Mulai pemeriksaan arsip...",
                inspectLogs = listOf("[INFO] Memulai pemeriksaan arsip rootfs..."),
                installCompleted = false
            )
        }
        viewModelScope.launch(dispatchers.io) {
            val sha = _uiState.value.expectedSha256.takeIf { it.isNotBlank() }
            inspectArchive(uri, sha).collect { result ->
                when (result) {
                    is AppResult.Progress -> {
                        _uiState.update { state ->
                            val updatedLogs = if (state.inspectLogs.lastOrNull() != "[INFO] ${result.message}") {
                                state.inspectLogs + "[INFO] ${result.message}"
                            } else {
                                state.inspectLogs
                            }
                            val trimmedLogs = if (updatedLogs.size > 100) updatedLogs.takeLast(100) else updatedLogs
                            state.copy(
                                isInspectingArchive = true,
                                inspectFraction = result.fraction ?: state.inspectFraction,
                                inspectStatusMessage = result.message,
                                inspectLogs = trimmedLogs
                            )
                        }
                    }
                    is AppResult.Success -> {
                        _uiState.update { state ->
                            state.copy(
                                isInspectingArchive = false,
                                inspectFraction = 1f,
                                inspectStatusMessage = "Pemeriksaan selesai.",
                                inspectLogs = state.inspectLogs + "[OK] Arsip berhasil diperiksa dan valid.",
                                archiveReport = result.data
                            )
                        }
                        applyDistroPreset(result.data.fileName)
                    }
                    is AppResult.Error -> {
                        _uiState.update { state ->
                            state.copy(
                                isInspectingArchive = false,
                                inspectStatusMessage = "Pemeriksaan gagal",
                                inspectLogs = state.inspectLogs + "[ERROR] ${result.message}"
                            )
                        }
                        _effects.send(WizardUiEffect.ShowSnackbar(result.message))
                    }
                }
            }
        }
    }

    private fun applyDistroPreset(fileName: String) {
        val lower = fileName.lowercase()
        val (shell, hostname) = when {
            "alpine" in lower -> "/bin/sh" to "alpine"
            "ubuntu" in lower -> "/bin/bash" to "ubuntu"
            "debian" in lower -> "/bin/bash" to "debian"
            "arch" in lower -> "/bin/bash" to "arch"
            "kali" in lower -> "/bin/bash" to "kali"
            else -> "/bin/sh" to "zooz-linux"
        }
        _uiState.update { state ->
            state.copy(
                prootConfig = state.prootConfig.copy(
                    defaultShell = shell,
                    hostname = hostname
                ),
                userConfig = state.userConfig.copy(
                    shellPath = shell
                )
            )
        }
    }

    fun updateExpectedSha256(value: String) {
        _uiState.update { it.copy(expectedSha256 = value) }
        val uri = _uiState.value.selectedArchiveUri
        if (uri != null && !_uiState.value.isInspectingArchive) {
            onArchiveSelected(uri)
        }
    }

    fun updateProotConfig(config: ProotConfig) {
        _uiState.update { it.copy(prootConfig = config) }
        viewModelScope.launch(dispatchers.io) {
            configRepository.updateProotConfig(config)
        }
    }

    fun updateUserConfig(config: UserAccountConfig) {
        _uiState.update { it.copy(userConfig = config) }
        viewModelScope.launch(dispatchers.io) {
            configRepository.updateUserAccountConfig(config)
        }
    }

    fun goNextStep() {
        val current = _uiState.value.currentStep
        val next = WizardStep.entries.firstOrNull { it.index == current.index + 1 } ?: return
        _uiState.update { it.copy(currentStep = next) }
        if (next == WizardStep.INSTALL_PROGRESS && !_uiState.value.isInstalling && !_uiState.value.installCompleted) {
            startInstallation()
        }
    }

    fun goPreviousStep() {
        if (_uiState.value.isInstalling) return
        val current = _uiState.value.currentStep
        val prev = WizardStep.entries.firstOrNull { it.index == current.index - 1 } ?: return
        _uiState.update { it.copy(currentStep = prev) }
    }

    fun startInstallation() {
        if (_uiState.value.isInstalling) return
        val uri = _uiState.value.selectedArchiveUri
        if (uri == null) {
            viewModelScope.launch {
                _effects.send(WizardUiEffect.ShowSnackbar("Silakan pilih file arsip rootfs terlebih dahulu."))
            }
            return
        }

        installJob?.cancel()
        _uiState.update {
            it.copy(
                currentStep = WizardStep.INSTALL_PROGRESS,
                isInstalling = true,
                installFraction = 0.02f,
                installStatusMessage = "Menyiapkan instalasi...",
                installLogs = listOf("[INFO] Memulai proses instalasi rootfs ZOOZ..."),
                installError = null,
                installCompleted = false
            )
        }

        val prootCfg = _uiState.value.prootConfig
        val userCfg = _uiState.value.userConfig
        val sha = _uiState.value.expectedSha256.takeIf { it.isNotBlank() }
        val rawFileName = _uiState.value.archiveReport?.fileName ?: "Ubuntu"
        val distroName = rawFileName.substringBefore(".").ifBlank { "Ubuntu" }
        val cleanTargetId = targetContainerId?.takeIf { it.isNotBlank() && it != "null" }
        val id = cleanTargetId ?: rootfsRepository.generateContainerId(distroName)

        installJob = viewModelScope.launch(dispatchers.io) {
            configRepository.updateProotConfigForContainer(id, prootCfg)
            configRepository.updateUserAccountConfigForContainer(id, userCfg)

            installRootfs(
                archiveUri = uri,
                prootConfig = prootCfg,
                userConfig = userCfg,
                expectedSha256 = sha,
                containerId = id,
                containerName = distroName,
                distroLabel = "Proot • BusyBox"
            ).collect { result ->
                when (result) {
                    is AppResult.Progress -> {
                        _uiState.update { state ->
                            val updatedLogs = if (state.installLogs.lastOrNull() != "[INFO] ${result.message}") {
                                state.installLogs + "[INFO] ${result.message}"
                            } else {
                                state.installLogs
                            }
                            state.copy(
                                isInstalling = true,
                                installFraction = result.fraction ?: state.installFraction,
                                installStatusMessage = result.message,
                                installLogs = updatedLogs
                            )
                        }
                    }
                    is AppResult.Success -> {
                        _uiState.update { state ->
                            state.copy(
                                isInstalling = false,
                                installFraction = 1f,
                                installStatusMessage = "Instalasi selesai di ${result.data.rootfsPath}",
                                installLogs = state.installLogs + "[OK] Rootfs siap digunakan.",
                                installCompleted = true,
                                installError = null
                            )
                        }
                    }
                    is AppResult.Error -> {
                        _uiState.update { state ->
                            state.copy(
                                isInstalling = false,
                                installStatusMessage = "Instalasi gagal",
                                installLogs = state.installLogs + "[ERROR] ${result.message}",
                                installError = result.message,
                                installCompleted = false
                            )
                        }
                    }
                }
            }
        }
    }

    fun finishToTerminal() {
        viewModelScope.launch {
            rootfsRepository.refreshRootfsState()
            _effects.send(WizardUiEffect.NavigateToTerminal)
        }
    }

    companion object {
        fun factory(
            application: Application,
            isNewContainer: Boolean,
            targetContainerId: String?,
            runSystemAudit: RunSystemAuditUseCase,
            inspectArchive: InspectArchiveUseCase,
            installRootfs: InstallRootfsUseCase,
            configRepository: ConfigRepository,
            rootfsRepository: RootfsRepository,
            dispatchers: DispatcherProvider
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SetupWizardViewModel(
                    application = application,
                    isNewContainer = isNewContainer,
                    targetContainerId = targetContainerId,
                    runSystemAudit = runSystemAudit,
                    inspectArchive = inspectArchive,
                    installRootfs = installRootfs,
                    configRepository = configRepository,
                    rootfsRepository = rootfsRepository,
                    dispatchers = dispatchers
                ) as T
            }
        }
    }
}
