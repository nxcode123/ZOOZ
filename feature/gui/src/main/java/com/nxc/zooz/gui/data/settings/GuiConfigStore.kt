package com.nxc.zooz.gui.data.settings

import android.content.Context
import androidx.core.content.edit
import com.nxc.zooz.gui.domain.model.CursorDpiPreset
import com.nxc.zooz.gui.domain.model.DesktopOrientation
import com.nxc.zooz.gui.domain.model.DesktopProfileMode
import com.nxc.zooz.gui.domain.model.GuiContainerConfig
import com.nxc.zooz.gui.domain.model.GuiDisplayMode
import com.nxc.zooz.gui.domain.model.GuiResolution

class GuiConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("zooz_gui_prefs", Context.MODE_PRIVATE)

    fun loadConfig(containerId: String): GuiContainerConfig {
        val resName = prefs.getString("res_$containerId", GuiResolution.AUTO.name) ?: GuiResolution.AUTO.name
        val resolution = runCatching { GuiResolution.valueOf(resName) }.getOrDefault(GuiResolution.AUTO)
        val sound = prefs.getBoolean("sound_$containerId", true)
        val pcmPort = prefs.getInt("pcm_port_$containerId", 4713)
        val pulsePort = prefs.getInt("pulse_port_$containerId", 4714)
        val clipboard = prefs.getBoolean("clip_$containerId", true)
        val displayMode = GuiDisplayMode.NATIVE_VNC
        val autoShowKeyboard = prefs.getBoolean("auto_show_keyboard_$containerId", false)

        val dpiName = prefs.getString("dpi_preset_$containerId", null)
        val cursorDpi = if (dpiName != null) {
            runCatching { CursorDpiPreset.valueOf(dpiName) }.getOrDefault(CursorDpiPreset.DPI_800)
        } else {
            val legacySens = prefs.getFloat("trackpad_sens_$containerId", 1.0f)
            CursorDpiPreset.fromSensitivity(legacySens)
        }

        val orientationName = prefs.getString("desktop_orientation_$containerId", DesktopOrientation.AUTO.name) ?: DesktopOrientation.AUTO.name
        val desktopOrientation = runCatching { DesktopOrientation.valueOf(orientationName) }.getOrDefault(DesktopOrientation.AUTO)

        val naturalScroll = prefs.getBoolean("natural_scroll_$containerId", true)

        val profileName = prefs.getString("desktop_profile_mode_$containerId", DesktopProfileMode.STANDARD.name) ?: DesktopProfileMode.STANDARD.name
        val desktopProfileMode = runCatching { DesktopProfileMode.valueOf(profileName) }.getOrDefault(DesktopProfileMode.STANDARD)

        val gamePointerCapture = prefs.getBoolean("game_pointer_capture_$containerId", false)

        return GuiContainerConfig(
            containerId = containerId,
            resolution = resolution,
            soundEnabled = sound,
            audioPcmPort = pcmPort,
            audioPulsePort = pulsePort,
            clipboardSync = clipboard,
            displayMode = displayMode,
            autoShowKeyboardOnTap = autoShowKeyboard,
            cursorDpi = cursorDpi,
            desktopOrientation = desktopOrientation,
            naturalScroll = naturalScroll,
            trackpadSensitivity = cursorDpi.multiplier,
            desktopProfileMode = desktopProfileMode,
            gamePointerCapture = gamePointerCapture
        )
    }

    fun saveConfig(config: GuiContainerConfig) {
        prefs.edit {
            putString("res_${config.containerId}", config.resolution.name)
            putBoolean("sound_${config.containerId}", config.soundEnabled)
            putInt("pcm_port_${config.containerId}", config.audioPcmPort)
            putInt("pulse_port_${config.containerId}", config.audioPulsePort)
            putBoolean("clip_${config.containerId}", config.clipboardSync)
            putString("display_mode_${config.containerId}", GuiDisplayMode.NATIVE_VNC.name)
            putBoolean("auto_show_keyboard_${config.containerId}", config.autoShowKeyboardOnTap)
            putString("dpi_preset_${config.containerId}", config.cursorDpi.name)
            putFloat("trackpad_sens_${config.containerId}", config.cursorDpi.multiplier)
            putString("desktop_orientation_${config.containerId}", config.desktopOrientation.name)
            putBoolean("natural_scroll_${config.containerId}", config.naturalScroll)
            putString("desktop_profile_mode_${config.containerId}", config.desktopProfileMode.name)
            putBoolean("game_pointer_capture_${config.containerId}", config.gamePointerCapture)
        }
    }
}
