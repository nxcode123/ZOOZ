package com.nxc.zooz.gui.data.environment

import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.container.rootfs.OsReleaseParser
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.gui.domain.model.DesktopEnvironment
import com.nxc.zooz.gui.domain.model.DistroFamily
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import kotlinx.coroutines.withContext

class GuiEnvironmentDetector(
    private val rootfsRepository: RootfsRepository,
    private val dispatchers: DispatcherProvider
) {
    suspend fun getDistroFamily(containerId: String): DistroFamily = withContext(dispatchers.io) {
        val container = rootfsRepository.getContainer(containerId) ?: return@withContext DistroFamily.UNKNOWN
        val rootfsDir = File(container.rootfsPath)
        if (existsInRootfs(rootfsDir, "etc/alpine-release")) return@withContext DistroFamily.ALPINE
        if (existsInRootfs(rootfsDir, "etc/arch-release")) return@withContext DistroFamily.ARCH
        if (existsInRootfs(rootfsDir, "etc/fedora-release")) return@withContext DistroFamily.FEDORA

        val distroStr = OsReleaseParser.parse(rootfsDir)?.lowercase() ?: ""
        when {
            distroStr.contains("alpine") -> DistroFamily.ALPINE
            distroStr.contains("arch") -> DistroFamily.ARCH
            distroStr.contains("fedora") -> DistroFamily.FEDORA
            else -> DistroFamily.DEBIAN_UBUNTU
        }
    }

    suspend fun isDesktopInstalled(containerId: String, de: DesktopEnvironment): Boolean = withContext(dispatchers.io) {
        val container = rootfsRepository.getContainer(containerId) ?: return@withContext false
        val rootfsDir = File(container.rootfsPath)

        val binName = de.binaryRelPath.substringAfterLast("/")
        val hasDeBinary = existsInRootfs(
            rootfsDir,
            de.binaryRelPath,
            "bin/$binName",
            "usr/bin/$binName",
            "usr/local/bin/$binName"
        ) || (de == DesktopEnvironment.XFCE4 && existsInRootfs(rootfsDir, "usr/bin/xfce4-session", "bin/xfce4-session"))
          || (de == DesktopEnvironment.LXQT && existsInRootfs(rootfsDir, "usr/bin/lxqt-session", "bin/lxqt-session"))
          || (de == DesktopEnvironment.OPENBOX && existsInRootfs(rootfsDir, "usr/bin/openbox", "bin/openbox"))

        val hasVnc = existsInRootfs(
            rootfsDir,
            "usr/bin/Xvnc", "bin/Xvnc",
            "usr/bin/Xtigervnc", "bin/Xtigervnc",
            "usr/bin/tigervncserver", "bin/tigervncserver",
            "usr/bin/vncserver", "bin/vncserver",
            "usr/bin/Xtightvnc", "bin/Xtightvnc",
            "usr/bin/tightvncserver", "bin/tightvncserver",
            "usr/bin/x11vnc", "bin/x11vnc"
        )
        hasDeBinary && hasVnc
    }

    suspend fun getInstalledDesktops(containerId: String): List<DesktopEnvironment> = withContext(dispatchers.io) {
        DesktopEnvironment.entries.filter { de ->
            isDesktopInstalled(containerId, de)
        }
    }

    suspend fun buildInstallCommand(containerId: String, de: DesktopEnvironment): String = withContext(dispatchers.io) {
        val family = getDistroFamily(containerId)
        val pkgs = when (family) {
            DistroFamily.ALPINE -> de.alpinePackages
            else -> de.ubuntuPackages
        }
        when (family) {
            DistroFamily.ALPINE -> {
                "sed -i 's|^#\\(.*community\\)|\\1|' /etc/apk/repositories && " +
                    "apk update && apk add --no-cache $pkgs tigervnc novnc py3-websockify dbus xrandr"
            }
            DistroFamily.ARCH -> {
                "pacman -Sy --noconfirm $pkgs tigervnc novnc python-websockify dbus xorg-xrandr"
            }
            DistroFamily.FEDORA -> {
                "dnf install -y $pkgs tigervnc-server novnc python3-websockify dbus-x11 xrandr"
            }
            else -> {
                "[ -s /etc/machine-id ] || (dbus-uuidgen --ensure 2>/dev/null || echo '550e8400e29b41d4a716446655440000' > /etc/machine-id); " +
                    "mkdir -p /var/lib/dbus && [ -s /var/lib/dbus/machine-id ] || cp /etc/machine-id /var/lib/dbus/machine-id 2>/dev/null; " +
                    "apt-get update && (DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends " +
                    "$pkgs tigervnc-standalone-server novnc python3-websockify dbus-x11 x11-xserver-utils || " +
                    "(printf '#!/bin/sh\\nexit 0\\n' > /var/lib/dpkg/info/systemd.postinst && " +
                    "dpkg --configure -a && DEBIAN_FRONTEND=noninteractive apt-get -f install -y))"
            }
        }
    }

    private fun existsInRootfs(rootfsDir: File, vararg relPaths: String): Boolean {
        return relPaths.any { raw ->
            val clean = raw.trimStart('/')
            val p = File(rootfsDir, clean).toPath()
            Files.exists(p, LinkOption.NOFOLLOW_LINKS) || Files.exists(p)
        }
    }
}
