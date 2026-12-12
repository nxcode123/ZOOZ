package com.nxc.zooz.gui.domain.model

enum class GuiDisplayMode(val label: String, val subtitle: String) {
    NATIVE_VNC("ZOOZ Native Viewer", "Tampilan desktop langsung di dalam aplikasi (direkomendasikan)"),
    EXTERNAL_VNC("Klien VNC Eksternal", "Hubungkan desktop ke aplikasi VNC pihak ketiga seperti AVNC atau RealVNC")
}
