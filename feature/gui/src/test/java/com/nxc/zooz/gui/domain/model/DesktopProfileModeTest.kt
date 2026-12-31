package com.nxc.zooz.gui.domain.model

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DesktopProfileModeTest {

    @Test
    fun testDesktopProfileModeDefaultsAndValues() {
        assertEquals(3, DesktopProfileMode.entries.size)
        assertEquals(DesktopProfileMode.STANDARD, DesktopProfileMode.valueOf("STANDARD"))
        assertEquals(DesktopProfileMode.GAME_2D, DesktopProfileMode.valueOf("GAME_2D"))
        assertEquals(DesktopProfileMode.GAMING_3D, DesktopProfileMode.valueOf("GAMING_3D"))
    }

    @Test
    fun testGaming3dCompatibilityNonArm64() {
        val result = checkGaming3dCompatibility(null, arrayOf("x86_64"))
        assertFalse(result.isCompatible)
        assertTrue(result.message.contains("ARM64"))
    }

    @Test
    fun testGaming3dCompatibilityAlpine() {
        val tempDir = Files.createTempDirectory("alpine_test").toFile()
        try {
            File(tempDir, "etc").mkdirs()
            File(tempDir, "etc/alpine-release").writeText("3.18.0")
            val result = checkGaming3dCompatibility(tempDir, arrayOf("arm64-v8a"))
            assertFalse(result.isCompatible)
            assertTrue(result.message.contains("distro glibc"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testGaming3dCompatibilityUbuntuGlibC() {
        val tempDir = Files.createTempDirectory("ubuntu_test").toFile()
        try {
            File(tempDir, "etc").mkdirs()
            File(tempDir, "etc/os-release").writeText("ID=ubuntu\nNAME=\"Ubuntu\"\n")
            val result = checkGaming3dCompatibility(tempDir, arrayOf("arm64-v8a"))
            assertTrue(result.isCompatible)
            assertTrue(result.message.contains("Segera hadir"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
