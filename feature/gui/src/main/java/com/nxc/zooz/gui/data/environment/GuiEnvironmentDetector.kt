package com.nxc.zooz.gui.data.environment

import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.container.rootfs.OsReleaseParser
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.gui.domain.model.DesktopEnvironment
import com.nxc.zooz.gui.domain.model.DistroFamily
import com.nxc.zooz.gui.domain.model.PackageManagerType
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import kotlinx.coroutines.withContext

class GuiEnvironmentDetector(
    private val rootfsRepository: RootfsRepository,
    private val dispatchers: DispatcherProvider
) {
    suspend fun detectPackageManager(rootfsDir: File): PackageManagerType = withContext(dispatchers.io) {
        // 1. Binary checks in rootfs
        val hasApt = existsInRootfs(rootfsDir, "usr/bin/apt-get", "bin/apt-get", "usr/bin/apt", "bin/apt")
        val hasApk = existsInRootfs(rootfsDir, "sbin/apk", "usr/sbin/apk", "usr/bin/apk", "bin/apk")
        val hasPacman = existsInRootfs(rootfsDir, "usr/bin/pacman", "bin/pacman", "usr/sbin/pacman", "sbin/pacman")

        if (hasApk) return@withContext PackageManagerType.APK
        if (hasPacman) return@withContext PackageManagerType.PACMAN
        if (hasApt) return@withContext PackageManagerType.APT

        // 2. Release files & os-release
        if (existsInRootfs(rootfsDir, "etc/alpine-release")) return@withContext PackageManagerType.APK
        if (existsInRootfs(rootfsDir, "etc/arch-release")) return@withContext PackageManagerType.PACMAN
        if (existsInRootfs(rootfsDir, "etc/debian_version") || existsInRootfs(rootfsDir, "etc/ubuntu-release")) return@withContext PackageManagerType.APT

        val distroStr = OsReleaseParser.parse(rootfsDir)?.lowercase() ?: ""
        when {
            distroStr.contains("alpine") || distroStr.contains("postmarketos") -> PackageManagerType.APK
            distroStr.contains("arch") -> PackageManagerType.PACMAN
            distroStr.contains("debian") || distroStr.contains("ubuntu") -> PackageManagerType.APT
            else -> PackageManagerType.UNKNOWN
        }
    }

    suspend fun getDistroFamily(containerId: String): DistroFamily = withContext(dispatchers.io) {
        val container = rootfsRepository.getContainer(containerId) ?: return@withContext DistroFamily.UNKNOWN
        val rootfsDir = File(container.rootfsPath)
        when (detectPackageManager(rootfsDir)) {
            PackageManagerType.APK -> DistroFamily.ALPINE
            PackageManagerType.PACMAN -> DistroFamily.ARCH
            PackageManagerType.APT -> DistroFamily.DEBIAN_UBUNTU
            else -> DistroFamily.UNKNOWN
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
        val container = rootfsRepository.getContainer(containerId) ?: return@withContext ""
        val rootfsDir = File(container.rootfsPath)
        val pm = detectPackageManager(rootfsDir)

        when (pm) {
            PackageManagerType.APK -> {
                val pkgs = "${de.alpinePackages} tigervnc dbus dbus-x11 xrandr ttf-dejavu"
                "sed -i 's|^#\\(.*community\\)|\\1|' /etc/apk/repositories && " +
                    "apk update && apk add --no-cache $pkgs"
            }
            PackageManagerType.PACMAN -> {
                val pkgs = "${de.archPackages} tigervnc dbus xorg-xrandr ttf-dejavu"
                "pacman -Sy --noconfirm $pkgs"
            }
            PackageManagerType.APT -> {
                val pkgs = de.ubuntuPackages
                "[ -s /etc/machine-id ] || (dbus-uuidgen --ensure 2>/dev/null || echo '550e8400e29b41d4a716446655440000' > /etc/machine-id); " +
                    "mkdir -p /var/lib/dbus && [ -s /var/lib/dbus/machine-id ] || cp /etc/machine-id /var/lib/dbus/machine-id 2>/dev/null; " +
                    "apt-get update && (DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends " +
                    "$pkgs tigervnc-standalone-server dbus-x11 x11-xserver-utils || " +
                    "(printf '#!/bin/sh\\nexit 0\\n' > /var/lib/dpkg/info/systemd.postinst && " +
                    "dpkg --configure -a && DEBIAN_FRONTEND=noninteractive apt-get -f install -y))"
            }
            else -> {
                val family = getDistroFamily(containerId)
                when (family) {
                    DistroFamily.ALPINE -> {
                        val pkgs = "${de.alpinePackages} tigervnc dbus dbus-x11 xrandr ttf-dejavu"
                        "sed -i 's|^#\\(.*community\\)|\\1|' /etc/apk/repositories && " +
                            "apk update && apk add --no-cache $pkgs"
                    }
                    DistroFamily.ARCH -> {
                        val pkgs = "${de.archPackages} tigervnc dbus xorg-xrandr ttf-dejavu"
                        "pacman -Sy --noconfirm $pkgs"
                    }
                    else -> {
                        val pkgs = de.ubuntuPackages
                        "[ -s /etc/machine-id ] || (dbus-uuidgen --ensure 2>/dev/null || echo '550e8400e29b41d4a716446655440000' > /etc/machine-id); " +
                            "mkdir -p /var/lib/dbus && [ -s /var/lib/dbus/machine-id ] || cp /etc/machine-id /var/lib/dbus/machine-id 2>/dev/null; " +
                            "apt-get update && (DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends " +
                            "$pkgs tigervnc-standalone-server dbus-x11 x11-xserver-utils || " +
                            "(printf '#!/bin/sh\\nexit 0\\n' > /var/lib/dpkg/info/systemd.postinst && " +
                            "dpkg --configure -a && DEBIAN_FRONTEND=noninteractive apt-get -f install -y))"
                    }
                }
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
