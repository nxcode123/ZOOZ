package com.nxc.zooz.core.fs

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import androidx.core.content.getSystemService
import java.io.File

data class RemovableStorageVolume(
    val label: String,
    val rootDir: File
)

object StorageVolumeHelper {

    fun detectRemovableVolumes(context: Context): List<RemovableStorageVolume> {
        val volumes = mutableListOf<RemovableStorageVolume>()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val storageManager = context.getSystemService<StorageManager>()
                val storageVolumes = storageManager?.storageVolumes ?: emptyList()
                for (vol in storageVolumes) {
                    if (vol.isRemovable && !vol.isPrimary) {
                        val state = vol.state
                        if (state == Environment.MEDIA_MOUNTED || state == Environment.MEDIA_MOUNTED_READ_ONLY) {
                            val dir = vol.directory
                            if (dir != null && dir.exists() && dir.canRead()) {
                                val label = vol.getDescription(context) ?: "USB OTG"
                                volumes.add(RemovableStorageVolume(label, dir))
                            }
                        }
                    }
                }
            }

            // Fallback / API < 30 scan / extra check if StorageManager didn't catch or empty
            if (volumes.isEmpty()) {
                val storageDir = File("/storage")
                if (storageDir.exists() && storageDir.isDirectory) {
                    val children = storageDir.listFiles()
                    if (children != null) {
                        for (file in children) {
                            val name = file.name.lowercase()
                            if (file.isDirectory && file.canRead() &&
                                name != "emulated" && name != "self" && name != "sdcard0" && name != "base"
                            ) {
                                volumes.add(RemovableStorageVolume(file.name, file))
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return volumes
    }
}
