package com.nxc.zooz.wizard.ui.screens

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nxc.zooz.container.ContainerOperationLock
import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.container.repository.ConfigRepository
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.container.usecase.InspectArchiveUseCase
import com.nxc.zooz.container.usecase.InstallRootfsUseCase
import com.nxc.zooz.container.usecase.RunSystemAuditUseCase
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.core.fs.FileTreeCleaner
import com.nxc.zooz.core.result.AppResult
import com.nxc.zooz.core.shell.ShellEscaper
import java.io.File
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
    private var activeInstallingContainerId: String? = null

    init {
        loadSavedConfigs()
        runAudit()
        viewModelScope.launch(dispatchers.io) {
            rootfsRepository.observeContainers().collect { containers ->
                _uiState.update { state ->
                    val updatedState = state.copy(existingContainers = containers)
                    validateContainerNameInternal(updatedState, state.containerName)
                }
            }
        }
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

    private fun generateUniqueContainerName(baseName: String, existingContainers: List<com.nxc.zooz.container.model.ProotContainer>): String {
        var candidate = baseName
        var counter = 2
        while (existingContainers.any { it.name.equals(candidate, ignoreCase = true) && it.id != targetContainerId }) {
            candidate = "$baseName $counter"
            counter++
        }
        return candidate
    }

    private fun applyDistroPreset(fileName: String) {
        val lower = fileName.lowercase()
        val (shell, hostname, distroCleanName) = when {
            "alpine" in lower -> Triple("/bin/sh", "alpine", "Alpine")
            "ubuntu" in lower -> Triple("/bin/bash", "ubuntu", "Ubuntu")
            "debian" in lower -> Triple("/bin/bash", "debian", "Debian")
            "arch" in lower -> Triple("/bin/bash", "arch", "ArchLinux")
            "kali" in lower -> Triple("/bin/bash", "kali", "Kali")
            else -> Triple("/bin/sh", "zooz-linux", "LinuxContainer")
        }
        _uiState.update { state ->
            val uniqueName = generateUniqueContainerName(distroCleanName, state.existingContainers)
            val updatedState = state.copy(
                containerName = uniqueName,
                prootConfig = state.prootConfig.copy(
                    defaultShell = shell,
                    hostname = hostname
                ),
                userConfig = state.userConfig.copy(
                    shellPath = shell
                )
            )
            validateContainerNameInternal(updatedState, uniqueName)
        }
    }

    fun updateContainerName(name: String) {
        _uiState.update { state ->
            validateContainerNameInternal(state, name)
        }
    }

    private fun validateContainerNameInternal(state: WizardUiState, name: String): WizardUiState {
        val trimmed = name.trim()
        val error = when {
            trimmed.isEmpty() -> "Nama container tidak boleh kosong."
            trimmed.contains("/") || trimmed.contains("..") || trimmed.contains("\\") -> "Nama container mengandung karakter path ilegal ('/' atau '..')."
            state.existingContainers.any { it.name.equals(trimmed, ignoreCase = true) && it.id != targetContainerId } -> "Nama container sudah digunakan oleh container lain."
            else -> null
        }
        return state.copy(containerName = name, containerNameError = error)
    }

    fun updateUsername(username: String) {
        val trimmed = username.trim()
        val error = when {
            trimmed.isEmpty() -> "Username Linux tidak boleh kosong."
            !ShellEscaper.isValidLinuxUsername(trimmed) -> "Username harus berhuruf kecil, angka, atau '-'/'_', diawali huruf/underscore, tanpa spasi."
            else -> null
        }
        _uiState.update {
            it.copy(
                userConfig = it.userConfig.copy(username = username),
                usernameError = error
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
        _uiState.update {
            val trimmed = config.username.trim()
            val error = if (!config.loginAsRoot && (trimmed.isEmpty() || !ShellEscaper.isValidLinuxUsername(trimmed))) {
                "Username Linux tidak valid."
            } else {
                null
            }
            it.copy(userConfig = config, usernameError = error)
        }
        viewModelScope.launch(dispatchers.io) {
            configRepository.updateUserAccountConfig(config)
        }
    }

    fun goNextStep() {
        val current = _uiState.value.currentStep
        val next = WizardStep.entries.firstOrNull { it.index == current.index + 1 } ?: return
        if (current == WizardStep.SYSTEM_CONFIG && !_uiState.value.isSystemConfigValid) {
            viewModelScope.launch {
                _effects.send(WizardUiEffect.ShowSnackbar("Mohon periksa kembali input konfigurasi sistem & akun."))
            }
            return
        }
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
        val prootCfg = _uiState.value.prootConfig
        val userCfg = _uiState.value.userConfig
        val sha = _uiState.value.expectedSha256.takeIf { it.isNotBlank() }
        val containerNameStr = _uiState.value.containerName.trim().ifEmpty { "Ubuntu" }
        val cleanTargetId = targetContainerId?.takeIf { it.isNotBlank() && it != "null" }
        val id = cleanTargetId ?: rootfsRepository.generateContainerId(containerNameStr)
        activeInstallingContainerId = id

        _uiState.update {
            it.copy(
                currentStep = WizardStep.INSTALL_PROGRESS,
                isInstalling = true,
                installFraction = 0.02f,
                installStatusMessage = "Menyiapkan instalasi...",
                installLogs = listOf("[INFO] Memulai proses instalasi rootfs ZOOZ untuk container '$containerNameStr'..."),
                installError = null,
                installCompleted = false
            )
        }

        installJob = viewModelScope.launch(dispatchers.io) {
            ContainerOperationLock.withLock(id) {
                configRepository.updateProotConfigForContainer(id, prootCfg)
                configRepository.updateUserAccountConfigForContainer(id, userCfg)

                var installationSuccess = false
                try {
                    installRootfs(
                        archiveUri = uri,
                        prootConfig = prootCfg,
                        userConfig = userCfg,
                        expectedSha256 = sha,
                        containerId = id,
                        containerName = containerNameStr,
                        distroLabel = "Proot • Linux"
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
                                installationSuccess = true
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
                                cleanupFailedInstallation(id)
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
                } catch (e: Exception) {
                    cleanupFailedInstallation(id)
                    _uiState.update { state ->
                        state.copy(
                            isInstalling = false,
                            installStatusMessage = "Instalasi dibatalkan atau gagal",
                            installLogs = state.installLogs + "[ERROR] ${e.message ?: "Dibatalkan"}",
                            installError = e.message ?: "Instalasi dibatalkan",
                            installCompleted = false
                        )
                    }
                }
            }
        }
    }

    fun cancelInstallation() {
        val id = activeInstallingContainerId
        installJob?.cancel()
        installJob = null

        viewModelScope.launch(dispatchers.io) {
            if (id != null) {
                cleanupFailedInstallation(id)
            }
            _uiState.update { state ->
                state.copy(
                    isInstalling = false,
                    installStatusMessage = "Instalasi dibatalkan oleh pengguna.",
                    installLogs = state.installLogs + "[WARNING] Instalasi dibatalkan. Folder dan entry container dibersihkan.",
                    installError = "Instalasi dibatalkan oleh pengguna.",
                    installCompleted = false
                )
            }
        }
    }

    private suspend fun cleanupFailedInstallation(containerId: String) {
        runCatching {
            val dir = rootfsRepository.getRootfsDir(containerId)
            FileTreeCleaner.deleteRecursively(dir)
            rootfsRepository.deleteContainer(containerId)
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
