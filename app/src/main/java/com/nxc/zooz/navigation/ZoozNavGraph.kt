package com.nxc.zooz.navigation

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
    val context = LocalContext.current
    var activeLauncherInfo by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showInstallDialogForContainerId by remember { mutableStateOf<String?>(null) }
    var selectedDeToInstall by remember { mutableStateOf(DesktopEnvironment.XFCE4) }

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
                showInstallDialogForContainerId = containerId
                selectedDeToInstall = DesktopEnvironment.XFCE4
            },
            onLaunch = { de, mode ->
                activeLauncherInfo = null
                app.guiServerManager.startServer(containerId, de, mode)
                when (mode) {
                    GuiDisplayMode.NATIVE_VNC -> {
                        navController.navigate(ZoozRoute.GuiViewer.route(containerId)) {
                            launchSingleTop = true
                        }
                    }
                    GuiDisplayMode.EXTERNAL_VNC -> {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("vnc://127.0.0.1:5901"))
                        runCatching { context.startActivity(intent) }
                    }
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

    if (showInstallDialogForContainerId != null) {
        val targetId = showInstallDialogForContainerId!!
        AlertDialog(
            onDismissRequest = { showInstallDialogForContainerId = null },
            title = { Text("Pasang Desktop Environment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pilih Desktop Environment untuk dipasang:")
                    DesktopEnvironment.entries.forEach { de ->
                        Surface(
                            onClick = { selectedDeToInstall = de },
                            shape = RoundedCornerShape(12.dp),
                            color = if (de == selectedDeToInstall) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(de.label, modifier = Modifier.padding(12.dp))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val de = selectedDeToInstall
                        showInstallDialogForContainerId = null
                        installTarget = Pair(targetId, de)
                    }
                ) {
                    Text("Pasang")
                }
            },
            dismissButton = {
                TextButton(onClick = { showInstallDialogForContainerId = null }) {
                    Text("Batal")
                }
            }
        )
    }

    val navigateQuickly: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.startDestinationId) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = { fadeIn(animationSpec = tween(180)) },
        exitTransition = { fadeOut(animationSpec = tween(180)) },
        popEnterTransition = { fadeIn(animationSpec = tween(180)) },
        popExitTransition = { fadeOut(animationSpec = tween(180)) },
        modifier = modifier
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
                    navController.popBackStack()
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
                    navController.popBackStack()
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
            )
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
                    navController.popBackStack()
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
                    navigateQuickly(ZoozRoute.Editor.route(containerId))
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
                    navController.popBackStack()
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
                    navigateQuickly(ZoozRoute.Terminal.route(containerId))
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
                    navController.popBackStack()
                }
            )
        }

        composable(ZoozRoute.Browser.route) {
            val factory = remember(app) {
                BrowserViewModel.factory(
                    application = app,
                    rootfsRepository = app.rootfsRepository
                )
            }
            val viewModel: BrowserViewModel = viewModel(factory = factory)
            BrowserScreen(
                onBack = {
                    navController.popBackStack()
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
            )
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
                    navController.popBackStack()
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
                    navController.popBackStack()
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
