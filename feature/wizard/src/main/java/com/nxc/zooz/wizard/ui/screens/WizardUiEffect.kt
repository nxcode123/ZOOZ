package com.nxc.zooz.wizard.ui.screens

sealed interface WizardUiEffect {
    data class ShowSnackbar(val message: String) : WizardUiEffect
    data object RequestNotificationPermission : WizardUiEffect
    data object RequestStoragePermissions : WizardUiEffect
    data object LaunchArchivePicker : WizardUiEffect
    data object NavigateToTerminal : WizardUiEffect
}
