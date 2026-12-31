package com.nxc.zooz.di

import android.content.Context
import com.nxc.zooz.container.ProotPreferencesStore
import com.nxc.zooz.container.repository.ConfigRepository
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.container.repository.RootfsRepositoryImpl
import com.nxc.zooz.container.usecase.InspectArchiveUseCase
import com.nxc.zooz.container.usecase.InstallRootfsUseCase
import com.nxc.zooz.container.usecase.ManageBackupUseCase
import com.nxc.zooz.container.usecase.RunSystemAuditUseCase
import com.nxc.zooz.core.coroutine.DefaultDispatcherProvider
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.core.fs.ZoozPaths
import com.nxc.zooz.core.proot.ProotCommandBuilder
import com.nxc.zooz.data.nativebridge.NativePtyBridge
import com.nxc.zooz.gui.data.audio.GuiAudioPlayer
import com.nxc.zooz.gui.data.environment.GuiEnvironmentDetector
import com.nxc.zooz.gui.data.environment.GuiEnvironmentInstaller
import com.nxc.zooz.gui.data.server.GuiServerManager
import com.nxc.zooz.gui.data.settings.GuiConfigStore
import com.nxc.zooz.terminal.data.repository.TerminalSessionRepositoryImpl
import com.nxc.zooz.terminal.domain.repository.TerminalSessionRepository
import com.nxc.zooz.terminal.domain.usecase.ManageTerminalSessionUseCase
import com.nxc.zooz.browser.manager.BrowserTabManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

class AppContainer(private val context: Context) {

    val dispatchers: DispatcherProvider by lazy {
        DefaultDispatcherProvider()
    }

    val applicationScope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + dispatchers.default)
    }

    val paths: ZoozPaths by lazy {
        ZoozPaths(context)
    }

    val preferencesStore: ProotPreferencesStore by lazy {
        ProotPreferencesStore(context, paths)
    }

    val browserTabManager: BrowserTabManager by lazy {
        BrowserTabManager(context.applicationContext)
    }

    val configRepository: ConfigRepository
        get() = preferencesStore

    val nativePtyBridge: NativePtyBridge by lazy {
        NativePtyBridge()
    }

    val prootCommandBuilder: ProotCommandBuilder by lazy {
        ProotCommandBuilder(paths)
    }

    val rootfsRepository: RootfsRepository by lazy {
        RootfsRepositoryImpl(
            context = context,
            paths = paths,
            configRepository = configRepository,
            commandBuilder = prootCommandBuilder,
            dispatchers = dispatchers
        )
    }

    val terminalSessionRepository: TerminalSessionRepository by lazy {
        TerminalSessionRepositoryImpl(
            context = context,
            paths = paths,
            rootfsRepository = rootfsRepository,
            configRepository = configRepository,
            commandBuilder = prootCommandBuilder,
            ptyBridge = nativePtyBridge,
            dispatchers = dispatchers,
            appScope = applicationScope
        )
    }

    val runSystemAuditUseCase: RunSystemAuditUseCase by lazy {
        RunSystemAuditUseCase(rootfsRepository)
    }

    val inspectArchiveUseCase: InspectArchiveUseCase by lazy {
        InspectArchiveUseCase(rootfsRepository)
    }

    val installRootfsUseCase: InstallRootfsUseCase by lazy {
        InstallRootfsUseCase(rootfsRepository, configRepository)
    }

    val manageBackupUseCase: ManageBackupUseCase by lazy {
        ManageBackupUseCase(rootfsRepository)
    }

    val manageTerminalSessionUseCase: ManageTerminalSessionUseCase by lazy {
        ManageTerminalSessionUseCase(terminalSessionRepository)
    }

    val guiEnvironmentDetector: GuiEnvironmentDetector by lazy {
        GuiEnvironmentDetector(
            rootfsRepository = rootfsRepository,
            dispatchers = dispatchers
        )
    }

    val guiEnvironmentInstaller: GuiEnvironmentInstaller by lazy {
        GuiEnvironmentInstaller(
            rootfsRepository = rootfsRepository,
            configRepository = configRepository,
            prootCommandBuilder = prootCommandBuilder,
            guiEnvironmentDetector = guiEnvironmentDetector,
            dispatchers = dispatchers
        )
    }

    val guiConfigStore: GuiConfigStore by lazy {
        GuiConfigStore(context)
    }

    val guiAudioPlayer: GuiAudioPlayer by lazy {
        GuiAudioPlayer(applicationScope)
    }

    val guiServerManager: GuiServerManager by lazy {
        GuiServerManager(
            paths = paths,
            rootfsRepository = rootfsRepository,
            configRepository = configRepository,
            commandBuilder = prootCommandBuilder,
            guiConfigStore = guiConfigStore,
            guiAudioPlayer = guiAudioPlayer,
            dispatchers = dispatchers,
            appScope = applicationScope
        )
    }
}
