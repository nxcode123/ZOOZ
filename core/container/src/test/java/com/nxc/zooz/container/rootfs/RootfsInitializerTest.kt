package com.nxc.zooz.container.rootfs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RootfsInitializerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testEnsureBasicTerminalCommandsIdempotent() {
        val rootfsDir = tempFolder.newFolder("rootfs")

        // First execution
        RootfsInitializer.ensureBasicTerminalCommands(rootfsDir)

        val clearFile = File(rootfsDir, "usr/local/bin/clear")
        val resetFile = File(rootfsDir, "usr/local/bin/reset")

        assertTrue("File clear harus ada", clearFile.exists())
        assertTrue("File clear harus executable", clearFile.canExecute())
        assertTrue("File reset harus ada", resetFile.exists())
        assertTrue("File reset harus executable", resetFile.canExecute())

        val clearContent = clearFile.readText()
        val resetContent = resetFile.readText()

        assertTrue("clear script harus mengandung fallback printf", clearContent.contains("printf '\\033[2J\\033[3J\\033[H'"))
        assertTrue("reset script harus mengandung fallback printf", resetContent.contains("printf '\\033c'"))

        // Second execution for idempotency check
        RootfsInitializer.ensureBasicTerminalCommands(rootfsDir)

        assertEquals("Isi clear file tidak boleh berubah pada eksekusi kedua", clearContent, clearFile.readText())
        assertEquals("Isi reset file tidak boleh berubah pada eksekusi kedua", resetContent, resetFile.readText())
    }
}
