package com.nxc.zooz.gui.domain.model

enum class GuiResolution(val label: String, val width: Int, val height: Int) {
    AUTO("Otomatis (AUTO)", 0, 0),
    HD("HD (1280x720)", 1280, 720),
    FHD("Full HD (1920x1080)", 1920, 1080),
    WXGA("WXGA (1366x768)", 1366, 768),
    XGA("XGA (1024x768)", 1024, 768);

    val resolutionString: String get() = if (this == AUTO) "AUTO" else "${width}x${height}"

    companion object {
        fun calculateTargetResolution(
            viewportWidthPx: Int,
            viewportHeightPx: Int,
            mode: GuiResolution
        ): Pair<Int, Int> {
            if (mode != AUTO) {
                return Pair(mode.width, mode.height)
            }
            if (viewportWidthPx <= 0 || viewportHeightPx <= 0) {
                return Pair(1280, 720)
            }
            val minSide = minOf(viewportWidthPx, viewportHeightPx)
            val shortSide = minOf(720, minSide)
            val (rawW, rawH) = if (viewportWidthPx < viewportHeightPx) {
                val w = shortSide
                val h = (shortSide.toDouble() * viewportHeightPx / viewportWidthPx).toInt()
                Pair(w, h)
            } else {
                val h = shortSide
                val w = (shortSide.toDouble() * viewportWidthPx / viewportHeightPx).toInt()
                Pair(w, h)
            }
            val w = (rawW / 4) * 4
            val h = (rawH / 4) * 4
            return Pair(maxOf(4, w), maxOf(4, h))
        }
    }
}

data class GuiContainerConfig(
    val containerId: String,
    val resolution: GuiResolution = GuiResolution.AUTO,
    val soundEnabled: Boolean = true,
    val audioPcmPort: Int = 4713,
    val audioPulsePort: Int = 4714,
    val clipboardSync: Boolean = true,
    val displayMode: GuiDisplayMode = GuiDisplayMode.NATIVE_VNC,
    val autoShowKeyboardOnTap: Boolean = false,
    val trackpadSensitivity: Float = 1.2f
)
