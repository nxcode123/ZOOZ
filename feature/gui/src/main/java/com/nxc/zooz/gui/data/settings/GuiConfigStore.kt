package com.nxc.zooz.gui.data.settings

import android.content.Context
import androidx.core.content.edit
import com.nxc.zooz.gui.domain.model.GuiContainerConfig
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

        return GuiContainerConfig(
            containerId = containerId,
            resolution = resolution,
            soundEnabled = sound,
            audioPcmPort = pcmPort,
            audioPulsePort = pulsePort,
            clipboardSync = clipboard
        )
    }

    fun saveConfig(config: GuiContainerConfig) {
        prefs.edit {
            putString("res_${config.containerId}", config.resolution.name)
            putBoolean("sound_${config.containerId}", config.soundEnabled)
            putInt("pcm_port_${config.containerId}", config.audioPcmPort)
            putInt("pulse_port_${config.containerId}", config.audioPulsePort)
            putBoolean("clip_${config.containerId}", config.clipboardSync)
        }
    }
}
