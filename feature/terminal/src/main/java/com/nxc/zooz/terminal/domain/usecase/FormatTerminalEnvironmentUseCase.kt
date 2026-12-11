package com.nxc.zooz.terminal.domain.usecase

import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.RootfsState

class FormatTerminalEnvironmentUseCase {
    operator fun invoke(rootfsState: RootfsState, prootConfig: ProotConfig): String {
        return when (rootfsState) {
            is RootfsState.Ready -> {
                val distro = rootfsState.distroName ?: "Ubuntu/24"
                val prootSuffix = if (prootConfig.useSeccomp) "proot" else "proot/no-seccomp"
                "$distro/$prootSuffix/2026"
            }
            is RootfsState.Installing -> "Installing..."
            is RootfsState.Corrupted -> "Corrupted"
            RootfsState.NotInstalled -> "No Rootfs"
        }
    }
}
