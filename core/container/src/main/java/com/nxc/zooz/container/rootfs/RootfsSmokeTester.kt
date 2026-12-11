package com.nxc.zooz.container.rootfs

import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.core.fs.ZoozPaths
import com.nxc.zooz.core.proot.ProotCommandBuilder
import com.nxc.zooz.core.result.AppResult
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

class RootfsSmokeTester(
    private val paths: ZoozPaths,
    private val commandBuilder: ProotCommandBuilder
) {

    fun runBootVerification(
        prootConfig: ProotConfig,
        userConfig: UserAccountConfig,
        forceDisableSeccomp: Boolean = false,
        rootfsDir: File = paths.rootfsDir
    ): AppResult<String> {
        if (!hasCoreStructure(rootfsDir)) {
            return AppResult.Error("Rootfs belum terpasang atau tidak memiliki struktur direktori inti.")
        }
        if (!paths.prootBinary.exists()) {
            return AppResult.Error("Binary libproot.so tidak ditemukan di ${paths.prootBinary.absolutePath}.")
        }

        paths.ensureBaseDirectories()
        File(rootfsDir, "tmp").mkdirs()

        // Re-apply executable permissions on shell binaries and linker libraries
        // in case the rootfs was restored from a backup or placed manually.
        repairRootfsPermissions(rootfsDir)

        val loaderFile = paths.prepareExecutableLoader()

        val probeScript = "echo 'ZOOZ_BOOT_OK'; pwd; cat /etc/os-release 2>/dev/null || true; ls /bin /usr/bin 2>/dev/null || true; exit 0"
        val baseCmd = commandBuilder.buildLaunchCommand(
            prootConfig = prootConfig,
            userConfig = userConfig,
            rootfsDir = rootfsDir,
            forceDisableSeccomp = forceDisableSeccomp,
            customCommand = probeScript
        )

        val envEntries = commandBuilder.buildEnvironment(
            prootConfig = prootConfig,
            userConfig = userConfig,
            forceDisableSeccomp = forceDisableSeccomp
        ).toMutableList().apply {
            if (loaderFile != null && loaderFile.exists()) {
                removeAll { it.startsWith("PROOT_LOADER=") }
                add("PROOT_LOADER=${loaderFile.absolutePath}")
            }
        }

        val firstAttempt = executeCommand(baseCmd, envEntries, rootfsDir)

        if (firstAttempt is AppResult.Error &&
            firstAttempt.message.contains("Permission denied", ignoreCase = true) &&
            paths.busyboxBinary.exists()
        ) {
            val busyboxCmd = replaceShellWithBusybox(baseCmd, paths.busyboxBinary.absolutePath)
            val fallbackAttempt = executeCommand(busyboxCmd, envEntries, rootfsDir)
            if (fallbackAttempt is AppResult.Success) {
                return AppResult.Success(
                    "[Fallback BusyBox] ${fallbackAttempt.data}"
                )
            }
        }

        return firstAttempt
    }

    private fun hasCoreStructure(rootfsDir: File): Boolean {
        if (!rootfsDir.exists() || !rootfsDir.isDirectory) return false
        val hasEtc = File(rootfsDir, "etc").isDirectory
        val hasBin = File(rootfsDir, "bin").isDirectory || File(rootfsDir, "usr/bin").isDirectory
        return hasEtc && hasBin
    }

    /**
     * Re-applies executable permissions on shell binaries and linker libraries inside the
     * rootfs. This is necessary when a rootfs is restored from a backup or placed manually,
     * because Android strips execute bits when files are written to app-private storage.
     */
    private fun repairRootfsPermissions(rootfsDir: File) {
        commandBuilder.repairRootfsPermissions(rootfsDir)
    }

    private fun replaceShellWithBusybox(cmd: List<String>, busyboxPath: String): List<String> {
        if (cmd.size < 3) return cmd
        val tail = cmd.takeLast(3)
        val isShellTail = (tail[0] == "/bin/sh" || tail[0] == "/usr/bin/sh" || tail[0] == "sh") && tail[1] == "-c"
        if (!isShellTail) return cmd

        val prefix = cmd.dropLast(3)
        return prefix + listOf(busyboxPath, "sh", "-c", tail[2])
    }

    private fun executeCommand(
        cmd: List<String>,
        envEntries: List<String>,
        workingDir: File
    ): AppResult<String> {
        return runCatching {
            val pb = ProcessBuilder(cmd)
            pb.directory(workingDir)
            pb.environment().apply {
                clear()
                envEntries.forEach { entry ->
                    val idx = entry.indexOf('=')
                    if (idx > 0) {
                        put(entry.substring(0, idx), entry.substring(idx + 1))
                    }
                }
            }
            pb.redirectErrorStream(true)

            // Guarantee PROOT_TMP_DIR exists at the exact moment proot starts,
            // not just when the command was constructed.
            paths.tmpDir.mkdirs()

            val process = pb.start()
            val outputBuilder = StringBuilder()

            val readerThread = Thread {
                BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        outputBuilder.appendLine(line)
                        line = reader.readLine()
                    }
                }
            }
            readerThread.start()

            val finished = process.waitFor(20, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                readerThread.join(1000)
                return AppResult.Error(
                    "Uji boot PRoot melewati batas waktu (timeout 20 detik). Coba gunakan Mode Aman (No Seccomp)."
                )
            }

            readerThread.join(2000)
            val exitCode = process.exitValue()
            val output = outputBuilder.toString().trim()

            if (exitCode == 0) {
                AppResult.Success(
                    if (output.isNotEmpty()) output else "Uji boot PRoot berhasil (exit=0)."
                )
            } else {
                AppResult.Error(
                    message = "Uji boot gagal (exit=$exitCode): ${output.ifEmpty { "tidak ada output" }}",
                    recoverable = true
                )
            }
        }.getOrElse { ex ->
            AppResult.Error(
                message = "Gagal menjalankan uji boot PRoot: ${ex.message ?: "kesalahan tidak diketahui"}",
                cause = ex
            )
        }
    }
}
