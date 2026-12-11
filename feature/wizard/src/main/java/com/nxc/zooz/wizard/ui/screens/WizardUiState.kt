package com.nxc.zooz.wizard.ui.screens

import android.net.Uri
import com.nxc.zooz.container.model.ArchiveInspectionReport
import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.SystemAuditReport
import com.nxc.zooz.container.model.UserAccountConfig

enum class WizardStep(val index: Int, val title: String) {
    SYSTEM_CHECK(0, "Cek Sistem & Izin"),
    SELECT_ARCHIVE(1, "Pilih Arsip Rootfs"),
    SYSTEM_CONFIG(2, "Konfigurasi Sistem & Akun"),
    REVIEW_SUMMARY(3, "Ringkasan Instalasi"),
    INSTALL_PROGRESS(4, "Proses Instalasi Rootfs")
}

data class WizardUiState(
    val currentStep: WizardStep = WizardStep.SYSTEM_CHECK,
    val auditReport: SystemAuditReport? = null,
    val isAuditing: Boolean = false,
    val selectedArchiveUri: Uri? = null,
    val archiveReport: ArchiveInspectionReport? = null,
    val isInspectingArchive: Boolean = false,
    val inspectFraction: Float = 0f,
    val inspectStatusMessage: String = "",
    val inspectLogs: List<String> = emptyList(),
    val expectedSha256: String = "",
    val prootConfig: ProotConfig = ProotConfig(),
    val userConfig: UserAccountConfig = UserAccountConfig(),
    val isInstalling: Boolean = false,
    val installFraction: Float? = null,
    val installStatusMessage: String = "",
    val installLogs: List<String> = emptyList(),
    val installError: String? = null,
    val installCompleted: Boolean = false
)
