package com.nxc.zooz.gui.domain.model

enum class GuiDisplayMode(val label: String, val subtitle: String) {
    NOVNC("ZOOZ Viewer (noVNC)", "Tampil langsung di dalam aplikasi ZOOZ via Web"),
    VNC_EXTERNAL("VNC Eksternal", "Hubungkan via AVNC / RealVNC ke 127.0.0.1:5901"),
    X11("X11 Lokal (:0)", "Kirim tampilan ke XServer XSDL / Termux:X11")
}
