package com.nxc.zooz.gui.domain.model

enum class DesktopEnvironment(
    val label: String,
    val subtitle: String,
    val binaryRelPath: String,
    val startCommand: String,
    val ubuntuPackages: String,
    val alpinePackages: String,
    val archPackages: String
) {
    XFCE4(
        label = "XFCE4",
        subtitle = "Seimbang, stabil & fitur lengkap (Rekomendasi)",
        binaryRelPath = "usr/bin/startxfce4",
        startCommand = "dbus-launch --exit-with-session startxfce4",
        ubuntuPackages = "xfce4 xfce4-terminal dbus-x11",
        alpinePackages = "xfce4 xfce4-terminal",
        archPackages = "xfce4 xfce4-terminal"
    ),
    LXQT(
        label = "LXQt",
        subtitle = "Lebih ringan & hemat RAM",
        binaryRelPath = "usr/bin/startlxqt",
        startCommand = "dbus-launch --exit-with-session startlxqt",
        ubuntuPackages = "lxqt qterminal dbus-x11",
        alpinePackages = "lxqt-session qterminal openbox",
        archPackages = "lxqt qterminal"
    ),
    OPENBOX(
        label = "Openbox",
        subtitle = "Super minimalis & paling cepat",
        binaryRelPath = "usr/bin/openbox-session",
        startCommand = "dbus-launch --exit-with-session openbox-session",
        ubuntuPackages = "openbox xterm dbus-x11",
        alpinePackages = "openbox xterm",
        archPackages = "openbox xterm"
    ),
    MATE(
        label = "MATE",
        subtitle = "Tampilan klasik ala GNOME 2",
        binaryRelPath = "usr/bin/mate-session",
        startCommand = "dbus-launch --exit-with-session mate-session",
        ubuntuPackages = "mate-desktop-environment-core mate-terminal dbus-x11",
        alpinePackages = "mate-desktop-environment mate-terminal",
        archPackages = "mate mate-terminal"
    )
}

enum class DistroFamily {
    ALPINE, DEBIAN_UBUNTU, ARCH, FEDORA, UNKNOWN
}

enum class PackageManagerType {
    APT, APK, PACMAN, UNKNOWN
}
