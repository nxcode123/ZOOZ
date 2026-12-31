package com.nxc.zooz.wizard.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import android.os.Build
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nxc.zooz.feature.wizard.R
import com.nxc.zooz.core.components.StepperHeader
import com.nxc.zooz.core.permission.PermissionChecker
import com.nxc.zooz.core.theme.TopBarEndColor
import com.nxc.zooz.core.theme.TopBarStartColor
import com.nxc.zooz.wizard.ui.steps.Step1SystemCheck
import com.nxc.zooz.wizard.ui.steps.Step2SelectArchive
import com.nxc.zooz.wizard.ui.steps.Step3SystemConfig
import com.nxc.zooz.wizard.ui.steps.Step4ReviewSummary
import com.nxc.zooz.wizard.ui.steps.Step5InstallProgress

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupWizardScreen(
    viewModel: SetupWizardViewModel,
    onNavigateToTerminal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showCancelInstallDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = uiState.isInstalling) {
        showCancelInstallDialog = true
    }

    if (showCancelInstallDialog) {
        AlertDialog(
            onDismissRequest = { showCancelInstallDialog = false },
            title = { Text("Batalkan Instalasi?") },
            text = { Text("Proses instalasi rootfs sedang berjalan. Jika dibatalkan, folder container yang belum selesai akan dihapus bersih dan dibatalkan. Lanjutkan?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelInstallDialog = false
                        viewModel.cancelInstallation()
                    }
                ) {
                    Text("Ya, Batalkan", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCancelInstallDialog = false }
                ) {
                    Text("Lanjutkan Instalasi")
                }
            }
        )
    }

    val context = LocalContext.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.runAudit() }

    val storagePermissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.runAudit() }

    val manageStorageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { viewModel.runAudit() }

    val archivePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> if (uri != null) viewModel.onArchiveSelected(uri) }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is WizardUiEffect.ShowSnackbar -> snackbarHostState.showSnackbar(effect.message)
                is WizardUiEffect.RequestNotificationPermission ->
                    notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                is WizardUiEffect.RequestStoragePermissions -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        manageStorageLauncher.launch(PermissionChecker.createAllFilesAccessIntent(context))
                    } else {
                        storagePermissionsLauncher.launch(
                            PermissionChecker.requiredMediaOrStoragePermissions().toTypedArray()
                        )
                    }
                }
                is WizardUiEffect.LaunchArchivePicker ->
                    archivePickerLauncher.launch(
                        arrayOf(
                            "application/gzip", "application/x-gzip",
                            "application/x-xz", "application/x-bzip2",
                            "application/x-tar", "application/octet-stream", "*/*"
                        )
                    )
                is WizardUiEffect.NavigateToTerminal -> onNavigateToTerminal()
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color(0xFF0B0F17),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TopBarStartColor,
                    scrolledContainerColor = TopBarEndColor,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier.background(
                    Brush.horizontalGradient(listOf(TopBarStartColor, TopBarEndColor))
                ),
                title = {
                    Text(
                        text = stringResource(R.string.wizard_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            StepperHeader(
                currentStepIndex = uiState.currentStep.index,
                totalSteps = WizardStep.entries.size,
                stepTitle = uiState.currentStep.title
            )

            AnimatedContent(
                targetState = uiState.currentStep,
                transitionSpec = {
                    val forward = targetState.index > initialState.index
                    if (forward) {
                        (slideInHorizontally { w -> w } + fadeIn()) togetherWith
                                (slideOutHorizontally { w -> -w } + fadeOut())
                    } else {
                        (slideInHorizontally { w -> -w } + fadeIn()) togetherWith
                                (slideOutHorizontally { w -> w } + fadeOut())
                    }
                },
                label = "wizard_step",
                modifier = Modifier.weight(1f)
            ) { step ->
                Box(modifier = Modifier.fillMaxSize()) {
                    when (step) {
                        WizardStep.SYSTEM_CHECK -> Step1SystemCheck(
                            report = uiState.auditReport,
                            isLoading = uiState.isAuditing,
                            onRefreshAudit = { viewModel.runAudit() },
                            onRequestNotificationPermission = { viewModel.requestNotificationPermission() },
                            onRequestStoragePermissions = { viewModel.requestStoragePermissions() },
                            onNext = { viewModel.goNextStep() }
                        )
                        WizardStep.SELECT_ARCHIVE -> Step2SelectArchive(
                            selectedUri = uiState.selectedArchiveUri,
                            report = uiState.archiveReport,
                            isInspecting = uiState.isInspectingArchive,
                            inspectFraction = uiState.inspectFraction,
                            inspectStatusMessage = uiState.inspectStatusMessage,
                            inspectLogs = uiState.inspectLogs,
                            expectedSha256 = uiState.expectedSha256,
                            onPickArchive = { viewModel.requestPickArchive() },
                            onSha256Changed = { viewModel.updateExpectedSha256(it) },
                            onBack = { viewModel.goPreviousStep() },
                            onNext = { viewModel.goNextStep() }
                        )
                        WizardStep.SYSTEM_CONFIG -> Step3SystemConfig(
                            containerName = uiState.containerName,
                            containerNameError = uiState.containerNameError,
                            usernameError = uiState.usernameError,
                            prootConfig = uiState.prootConfig,
                            userConfig = uiState.userConfig,
                            isConfigValid = uiState.isSystemConfigValid,
                            onContainerNameChanged = { viewModel.updateContainerName(it) },
                            onProotConfigChanged = { viewModel.updateProotConfig(it) },
                            onUserConfigChanged = { viewModel.updateUserConfig(it) },
                            onBack = { viewModel.goPreviousStep() },
                            onNext = { viewModel.goNextStep() }
                        )
                        WizardStep.REVIEW_SUMMARY -> Step4ReviewSummary(
                            auditReport = uiState.auditReport,
                            archiveReport = uiState.archiveReport,
                            containerName = uiState.containerName,
                            prootConfig = uiState.prootConfig,
                            userConfig = uiState.userConfig,
                            expectedSha256 = uiState.expectedSha256,
                            onBack = { viewModel.goPreviousStep() },
                            onStartInstall = { viewModel.startInstallation() }
                        )
                        WizardStep.INSTALL_PROGRESS -> Step5InstallProgress(
                            isInstalling = uiState.isInstalling,
                            fraction = uiState.installFraction,
                            statusMessage = uiState.installStatusMessage,
                            logs = uiState.installLogs,
                            errorMessage = uiState.installError,
                            installCompleted = uiState.installCompleted,
                            onRetry = { viewModel.startInstallation() },
                            onFinishToTerminal = { viewModel.finishToTerminal() }
                        )
                    }
                }
            }
        }
    }
}
