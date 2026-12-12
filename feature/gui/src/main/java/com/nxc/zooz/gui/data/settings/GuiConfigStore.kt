package com.nxc.zooz.gui.data.settings

import android.content.Context
import androidx.core.content.edit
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
        val modeName = prefs.getString("display_mode_$containerId", GuiDisplayMode.NATIVE_VNC.name) ?: GuiDisplayMode.NATIVE_VNC.name
        val displayMode = when (modeName) {
            "NOVNC", "NOVNC_WEBVIEW", "NATIVE_VNC" -> GuiDisplayMode.NATIVE_VNC
            "VNC_EXTERNAL", "EXTERNAL_VNC" -> GuiDisplayMode.EXTERNAL_VNC
            "X11", "TERMUX_X11" -> GuiDisplayMode.NATIVE_VNC
            else -> runCatching { GuiDisplayMode.valueOf(modeName) }.getOrDefault(GuiDisplayMode.NATIVE_VNC)
        }
        val autoShowKeyboard = prefs.getBoolean("auto_show_keyboard_$containerId", false)
        val trackpadSens = prefs.getFloat("trackpad_sens_$containerId", 1.2f)

        return GuiContainerConfig(
            containerId = containerId,
            resolution = resolution,
            soundEnabled = sound,
            audioPcmPort = pcmPort,
            audioPulsePort = pulsePort,
            clipboardSync = clipboard,
            displayMode = displayMode,
            autoShowKeyboardOnTap = autoShowKeyboard,
            trackpadSensitivity = trackpadSens
        )
    }

    fun saveConfig(config: GuiContainerConfig) {
        prefs.edit {
            putString("res_${config.containerId}", config.resolution.name)
            putBoolean("sound_${config.containerId}", config.soundEnabled)
            putInt("pcm_port_${config.containerId}", config.audioPcmPort)
            putInt("pulse_port_${config.containerId}", config.audioPulsePort)
            putBoolean("clip_${config.containerId}", config.clipboardSync)
            putString("display_mode_${config.containerId}", config.displayMode.name)
            putBoolean("auto_show_keyboard_${config.containerId}", config.autoShowKeyboardOnTap)
            putFloat("trackpad_sens_${config.containerId}", config.trackpadSensitivity)
        }
    }
}
