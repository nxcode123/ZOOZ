package com.nxc.zooz

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.nxc.zooz.data.nativebridge.NativeEvents
import com.nxc.zooz.data.nativebridge.ZoozNativeBridge
import com.nxc.zooz.di.AppContainer

class ZoozApp : Application() {

    val container by lazy {
        AppContainer(applicationContext)
    }

    val applicationScope get() = container.applicationScope
    val dispatchers get() = container.dispatchers
    val paths get() = container.paths
    val preferencesStore get() = container.preferencesStore
    val configRepository get() = container.configRepository
    val nativePtyBridge get() = container.nativePtyBridge
    val prootCommandBuilder get() = container.prootCommandBuilder
    val rootfsRepository get() = container.rootfsRepository
    val terminalSessionRepository get() = container.terminalSessionRepository
    val runSystemAuditUseCase get() = container.runSystemAuditUseCase
    val inspectArchiveUseCase get() = container.inspectArchiveUseCase
    val installRootfsUseCase get() = container.installRootfsUseCase
    val manageBackupUseCase get() = container.manageBackupUseCase
    val manageTerminalSessionUseCase get() = container.manageTerminalSessionUseCase
    val guiEnvironmentDetector get() = container.guiEnvironmentDetector
    val guiEnvironmentInstaller get() = container.guiEnvironmentInstaller
    val guiConfigStore get() = container.guiConfigStore
    val guiServerManager get() = container.guiServerManager
    val browserTabManager get() = container.browserTabManager

    override fun onCreate() {
        super.onCreate()
        paths.ensureBaseDirectories()
        createNotificationChannel()
        runCatching {
            ZoozNativeBridge.nativeInit(NativeEvents)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID_SESSION,
                getString(R.string.fgs_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.fgs_channel_description)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID_SESSION = "zooz_session_channel"
        const val NOTIFICATION_ID_SESSION = 1001
    }
}
