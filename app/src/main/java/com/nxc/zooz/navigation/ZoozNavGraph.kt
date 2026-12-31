package com.nxc.zooz.navigation

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.nxc.zooz.ZoozApp
import com.nxc.zooz.browser.ui.screens.BrowserScreen
import com.nxc.zooz.browser.ui.screens.BrowserViewModel
import com.nxc.zooz.core.logging.ZoozLogger
import com.nxc.zooz.editor.ui.screens.EditorScreen
import com.nxc.zooz.editor.ui.screens.EditorSettingsScreen
import com.nxc.zooz.editor.ui.screens.EditorViewModel
import androidx.compose.runtime.LaunchedEffect
import com.nxc.zooz.gui.data.environment.GuiEnvironmentInstaller
import com.nxc.zooz.gui.data.environment.GuiInstallProgress
import com.nxc.zooz.gui.domain.model.DesktopEnvironment
import com.nxc.zooz.gui.domain.model.GuiDisplayMode
import com.nxc.zooz.gui.ui.components.GuiInstallDialog
import com.nxc.zooz.gui.ui.components.GuiLauncherSheet
import com.nxc.zooz.gui.ui.components.GuiSettingsSection
import com.nxc.zooz.gui.ui.screens.GuiViewerScreen
import com.nxc.zooz.home.ui.AboutScreen
import com.nxc.zooz.home.ui.HomeRoute
import com.nxc.zooz.home.ui.HomeViewModel
import com.nxc.zooz.settings.ui.SettingsRoute
import com.nxc.zooz.settings.ui.SettingsViewModel
import com.nxc.zooz.terminal.ui.screens.TerminalScreen
import com.nxc.zooz.terminal.ui.screens.TerminalViewModel
import com.nxc.zooz.wizard.ui.screens.SetupWizardScreen
import com.nxc.zooz.wizard.ui.screens.SetupWizardViewModel
import kotlinx.coroutines.launch

@Composable
fun ZoozNavGraph(
    app: ZoozApp,
    navController: NavHostController,
    startDestination: String,
    modifier: Modifier = Modifier
) {
    var activeLauncherInfo by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showInstallDialogInfo by remember { mutableStateOf<Pair<String, String>?>(null) }

    if (activeLauncherInfo != null) {
        val (containerId, containerName) = activeLauncherInfo!!
        val installedDesktops by produceState(initialValue = emptyList<DesktopEnvironment>(), containerId) {
            value = app.guiEnvironmentDetector.getInstalledDesktops(containerId)
        }

        GuiLauncherSheet(
            containerName = containerName,
            installedDesktops = installedDesktops,
            containerId = containerId,
            onInstallNew = {
                activeLauncherInfo = null
                showInstallDialogInfo = Pair(containerId, containerName)
            },
            onLaunch = { de ->
                activeLauncherInfo = null
                app.guiServerManager.startServer(containerId, de, GuiDisplayMode.NATIVE_VNC)
                navController.navigate(ZoozRoute.GuiViewer.route(containerId)) {
                    launchSingleTop = true
                }
            },
            onDismiss = { activeLauncherInfo = null }
        )
    }

    var installTarget by remember { mutableStateOf<Pair<String, DesktopEnvironment>?>(null) }
    var installProgress by remember { mutableStateOf<GuiInstallProgress?>(null) }
    var activeInstaller by remember { mutableStateOf<GuiEnvironmentInstaller?>(null) }

    LaunchedEffect(installTarget) {
        val target = installTarget
        if (target != null) {
            val (containerId, de) = target
            val installer = app.guiEnvironmentInstaller
            activeInstaller = installer
            installer.install(containerId, de).collect { progress ->
                installProgress = progress
            }
        } else {
            installProgress = null
            activeInstaller = null
        }
    }

    if (installTarget != null && installProgress != null) {
        val (containerId, de) = installTarget!!
        GuiInstallDialog(
            desktopEnvironment = de,
            progress = installProgress!!,
            onCancel = {
                activeInstaller?.cancel()
                installTarget = null
            },
            onDismiss = {
                installTarget = null
            },
            onLaunch = {
                installTarget = null
                app.guiServerManager.startServer(containerId, de, GuiDisplayMode.NATIVE_VNC)
                navController.navigate(ZoozRoute.GuiViewer.route(containerId)) {
                    launchSingleTop = true
                }
            }
        )
    }

    if (showInstallDialogInfo != null) {
        val (targetId, containerName) = showInstallDialogInfo!!
        GuiInstallDialog(
            containerName = containerName,
            onDismiss = { showInstallDialogInfo = null },
            onConfirmInstall = { de ->
                showInstallDialogInfo = null
                installTarget = Pair(targetId, de)
            }
        )
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = { fadeIn(animationSpec = tween(220)) },
        exitTransition = { fadeOut(animationSpec = tween(180)) },
        popEnterTransition = { fadeIn(animationSpec = tween(220)) },
        popExitTransition = { fadeOut(animationSpec = tween(180)) },
        modifier = modifier.background(Color(0xFF0B0F17))
    ) {
        composable(
            route = "wizard?isNewContainer={isNewContainer}&targetContainerId={targetContainerId}",
            arguments = listOf(
                navArgument("isNewContainer") {
                    type = NavType.BoolType
                    defaultValue = true
                },
                navArgument("targetContainerId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val isNewContainer = backStackEntry.arguments?.getBoolean("isNewContainer") ?: true
            val targetContainerId = backStackEntry.arguments
                ?.getString("targetContainerId")
                ?.takeIf { it.isNotBlank() && it != "null" }

            val factory = remember(app, isNewContainer, targetContainerId) {
                SetupWizardViewModel.factory(
                    application = app,
                    isNewContainer = isNewContainer,
                    targetContainerId = targetContainerId,
                    runSystemAudit = app.runSystemAuditUseCase,
                    inspectArchive = app.inspectArchiveUseCase,
                    installRootfs = app.installRootfsUseCase,
                    configRepository = app.configRepository,
                    rootfsRepository = app.rootfsRepository,
                    dispatchers = app.dispatchers
                )
            }
            val viewModel: SetupWizardViewModel = viewModel(factory = factory)

            SetupWizardScreen(
                viewModel = viewModel,
                onNavigateToTerminal = {
                    navController.navigate(ZoozRoute.Home.route) {
                        popUpTo(ZoozRoute.Home.route) {
                            inclusive = false
                        }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(ZoozRoute.Home.route) {
            val factory = remember(app) {
                HomeViewModel.factory(
                    context = app,
                    rootfsRepository = app.rootfsRepository,
                    manageSession = app.manageTerminalSessionUseCase,
                    guiServerManager = app.guiServerManager,
                    dispatchers = app.dispatchers
                )
            }
            val viewModel: HomeViewModel = viewModel(factory = factory)

            HomeRoute(
                viewModel = viewModel,
                onAddContainer = {
                    navController.navigate(ZoozRoute.Wizard.route(isNewContainer = true)) {
                        launchSingleTop = true
                    }
                },
                onOpenAbout = {
                    navController.navigate(ZoozRoute.About.route) {
                        launchSingleTop = true
                    }
                },
                onOpenTerminal = { containerId ->
                    navController.navigate(ZoozRoute.Terminal.route(containerId)) {
                        launchSingleTop = true
                    }
                },
                onOpenEditor = {
                    val targetContainerId = viewModel.uiState.value.containers.firstOrNull()?.id ?: "default"
                    navController.navigate(ZoozRoute.Editor.route(targetContainerId)) {
                        launchSingleTop = true
                    }
                },
                onOpenContainerEditor = { containerId ->
                    navController.navigate(ZoozRoute.Editor.route(containerId)) {
                        launchSingleTop = true
                    }
                },
                onNavigateToDesktop = { containerId ->
                    val currentDe = app.guiServerManager.state.value.desktopEnv
                    app.guiServerManager.startServer(containerId, currentDe, GuiDisplayMode.NATIVE_VNC)
                    navController.navigate(ZoozRoute.GuiViewer.route(containerId)) {
                        launchSingleTop = true
                    }
                },
                onStopSession = { containerId ->
                    viewModel.stopSession(containerId)
                },
                onOpenSettings = { containerId ->
                    navController.navigate(ZoozRoute.Settings.route(containerId)) {
                        launchSingleTop = true
                    }
                },
                onOpenLauncher = { containerId, containerName, _ ->
                    activeLauncherInfo = containerId to containerName
                },
                onOpenBrowser = {
                    navController.navigate(ZoozRoute.Browser.route()) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(ZoozRoute.About.route) {
            AboutScreen(
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(ZoozRoute.Home.route) {
                            launchSingleTop = true
                        }
                    }
                }
            )
        }

        composable(
            route = ZoozRoute.Terminal.ROUTE_PATTERN,
            arguments = listOf(
                navArgument("containerId") {
                    type = NavType.StringType
                },
                navArgument("initialWorkDir") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            ),
            enterTransition = { fadeIn(tween(220)) },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { fadeOut(tween(180)) }
        ) { backStackEntry ->
            val containerId = backStackEntry.arguments?.getString("containerId") ?: "default"
            val initialWorkDirEncoded = backStackEntry.arguments?.getString("initialWorkDir")
            val initialWorkDir = initialWorkDirEncoded?.let { java.net.URLDecoder.decode(it, "UTF-8") }

            val factory = remember(app, containerId, initialWorkDir) {
                TerminalViewModel.factory(
                    containerId = containerId,
                    initialWorkDir = initialWorkDir,
                    manageSession = app.manageTerminalSessionUseCase,
                    rootfsRepository = app.rootfsRepository,
                    configRepository = app.configRepository,
                    dispatchers = app.dispatchers,
                    context = app
                )
            }
            val viewModel: TerminalViewModel = viewModel(factory = factory)

            TerminalScreen(
                viewModel = viewModel,
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(ZoozRoute.Home.route) {
                            launchSingleTop = true
                        }
                    }
                },
                onOpenSettings = {
                    navController.navigate(ZoozRoute.Settings.route(containerId)) {
                        launchSingleTop = true
                    }
                },
                onOpenWizard = {
                    navController.navigate(ZoozRoute.Wizard.route(isNewContainer = true)) {
                        launchSingleTop = true
                    }
                },
                onOpenEditor = {
                    navController.navigate(ZoozRoute.Editor.route(containerId)) {
                        launchSingleTop = true
                    }
                },
                onOpenBrowser = {
                    navController.navigate(ZoozRoute.Browser.route()) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(
            route = ZoozRoute.Editor.ROUTE_PATTERN,
            arguments = listOf(
                navArgument("containerId") {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val containerId = backStackEntry.arguments?.getString("containerId") ?: return@composable

            val factory = remember(app, containerId) {
                EditorViewModel.factory(
                    containerId = containerId,
                    initialFilePath = null,
                    rootfsRepository = app.rootfsRepository,
                    dispatchers = app.dispatchers,
                    configRepository = app.configRepository,
                    prootCommandBuilder = app.prootCommandBuilder
                )
            }
            val viewModel: EditorViewModel = viewModel(factory = factory)

            EditorScreen(
                viewModel = viewModel,
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(ZoozRoute.Home.route) {
                            launchSingleTop = true
                        }
                    }
                },
                onOpenTerminalHere = { linuxPath ->
                    navController.navigate(ZoozRoute.Terminal.route(containerId, initialWorkDir = linuxPath)) {
                        launchSingleTop = true
                    }
                },
                onRunInTerminal = { targetId, command ->
                    val activeSession = app.manageTerminalSessionUseCase.sessions.value
                        .firstOrNull { it.containerId == targetId }
                    if (activeSession != null) {
                        app.applicationScope.launch {
                            app.manageTerminalSessionUseCase.sendInput(activeSession.sessionId, "$command\n")
                        }
                    } else {
                        app.applicationScope.launch {
                            val created = app.manageTerminalSessionUseCase.createSession(containerId = targetId)
                            if (created is com.nxc.zooz.core.result.AppResult.Success) {
                                app.manageTerminalSessionUseCase.sendInput(created.data.sessionId, "$command\n")
                            }
                        }
                    }
                    navController.navigate(ZoozRoute.Terminal.route(targetId)) {
                        launchSingleTop = true
                    }
                },
                onOpenTerminal = {
                    navController.navigate(ZoozRoute.Terminal.route(containerId)) {
                        launchSingleTop = true
                    }
                },
                onOpenBrowser = {
                    navController.navigate(ZoozRoute.Browser.route()) {
                        launchSingleTop = true
                    }
                },
                onOpenEditorSettings = {
                    navController.navigate(ZoozRoute.EditorSettings.route) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(ZoozRoute.EditorSettings.route) {
            EditorSettingsScreen(
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(ZoozRoute.Home.route) {
                            launchSingleTop = true
                        }
                    }
                }
            )
        }

        composable(ZoozRoute.Browser.route) {
            val factory = remember(app) {
                BrowserViewModel.factory(
                    application = app,
                    rootfsRepository = app.rootfsRepository,
                    browserTabManager = app.browserTabManager
                )
            }
            val viewModel: BrowserViewModel = viewModel(factory = factory)
            BrowserScreen(
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(ZoozRoute.Home.route) {
                            launchSingleTop = true
                        }
                    }
                },
                viewModel = viewModel
            )
        }

        composable(
            route = ZoozRoute.GuiViewer.ROUTE_PATTERN,
            arguments = listOf(
                navArgument("containerId") {
                    type = NavType.StringType
                }
            ),
            enterTransition = { fadeIn(tween(220)) },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { fadeOut(tween(180)) }
        ) { backStackEntry ->
            val containerId = backStackEntry.arguments?.getString("containerId") ?: return@composable

            val containerName by produceState(initialValue = containerId, containerId) {
                val container = app.rootfsRepository.getContainer(containerId)
                if (container != null) {
                    value = container.name
                }
            }

            GuiViewerScreen(
                serverManager = app.guiServerManager,
                containerId = containerId,
                containerName = containerName,
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(ZoozRoute.Home.route) {
                            launchSingleTop = true
                        }
                    }
                }
            )
        }

        composable(
            route = ZoozRoute.Settings.routePattern,
            arguments = listOf(
                navArgument("containerId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val containerId = backStackEntry.arguments
                ?.getString("containerId")
                ?.takeIf { it.isNotBlank() && it != "null" }

            val factory = remember(app, containerId) {
                SettingsViewModel.factory(
                    containerId = containerId,
                    configRepository = app.configRepository,
                    rootfsRepository = app.rootfsRepository,
                    manageBackup = app.manageBackupUseCase,
                    manageSession = app.manageTerminalSessionUseCase,
                    dispatchers = app.dispatchers
                )
            }
            val viewModel: SettingsViewModel = viewModel(factory = factory)

            SettingsRoute(
                viewModel = viewModel,
                serverManager = app.guiServerManager,
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(ZoozRoute.Home.route) {
                            launchSingleTop = true
                        }
                    }
                },
                guiSettingsContent = {
                    GuiSettingsSection(
                        configStore = app.guiConfigStore,
                        containerId = containerId ?: "default"
                    )
                }
            )
        }
    }
}

