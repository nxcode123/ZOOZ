package com.nxc.zooz.gui.domain.model

sealed class GuiServerState {
    abstract val containerId: String?
    abstract val containerName: String
    abstract val mode: GuiDisplayMode
    abstract val desktopEnv: DesktopEnvironment
    abstract val vncPort: Int
    abstract val webPort: Int
    abstract val logs: List<String>

    val isIdle: Boolean get() = this is Idle
    val isStarting: Boolean get() = this is Starting
    val isRunning: Boolean get() = this is Running
    val isError: Boolean get() = this is Error

    val statusMessage: String
        get() = when (this) {
            is Idle -> "Idle"
            is Starting -> statusMsg
            is Running -> statusMsg
            is Error -> errorMessage
        }

    data class Idle(
        override val containerId: String? = null,
        override val containerName: String = "",
        override val mode: GuiDisplayMode = GuiDisplayMode.NATIVE_VNC,
        override val desktopEnv: DesktopEnvironment = DesktopEnvironment.XFCE4,
        override val vncPort: Int = 5901,
        override val webPort: Int = 6080,
        override val logs: List<String> = emptyList()
    ) : GuiServerState()

    data class Starting(
        override val containerId: String,
        override val containerName: String,
        override val mode: GuiDisplayMode,
        override val desktopEnv: DesktopEnvironment,
        override val vncPort: Int = 5901,
        override val webPort: Int = 6080,
        val statusMsg: String,
        val progress: Float = 0.15f,
        override val logs: List<String>
    ) : GuiServerState()

    data class Running(
        override val containerId: String,
        override val containerName: String,
        override val mode: GuiDisplayMode,
        override val desktopEnv: DesktopEnvironment,
        override val vncPort: Int = 5901,
        override val webPort: Int = 6080,
        val statusMsg: String,
        override val logs: List<String>
    ) : GuiServerState()

    data class Error(
        override val containerId: String?,
        override val containerName: String,
        override val mode: GuiDisplayMode,
        override val desktopEnv: DesktopEnvironment,
        override val vncPort: Int = 5901,
        override val webPort: Int = 6080,
        val errorMessage: String,
        override val logs: List<String>
    ) : GuiServerState()
}
