package com.nxc.zooz.gui.data.environment

import com.nxc.zooz.container.repository.ConfigRepository
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.container.rootfs.RootfsInitializer
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.core.proot.ProotCommandBuilder
import com.nxc.zooz.core.result.AppResult
import com.nxc.zooz.gui.domain.model.DesktopEnvironment
import com.nxc.zooz.gui.domain.model.PackageManagerType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.atomic.AtomicReference

data class GuiInstallProgress(
    val percent: Int = 0,
    val stageLabel: String = "Menyiapkan instalasi...",
    val logList: List<String> = emptyList(),
    val logLine: String = "",
    val isFinished: Boolean = false,
    val errorMessage: String? = null
)

class GuiEnvironmentInstaller(
    private val rootfsRepository: RootfsRepository,
    private val configRepository: ConfigRepository,
    private val prootCommandBuilder: ProotCommandBuilder,
    private val guiEnvironmentDetector: GuiEnvironmentDetector,
    private val dispatchers: DispatcherProvider
) {
    private val activeProcess = AtomicReference<Process?>()

    fun cancel() {
        activeProcess.getAndSet(null)?.destroyForcibly()
    }

    fun install(containerId: String, de: DesktopEnvironment): Flow<GuiInstallProgress> = flow {
        val logLines = mutableListOf<String>()
        var currentPercent = 0
        var currentStage = "Menyiapkan instalasi..."

        emit(GuiInstallProgress(0, "Menyiapkan direktori rootfs...", emptyList(), "", false, null))

        val container = rootfsRepository.getContainer(containerId)
        if (container == null) {
            emit(GuiInstallProgress(0, "Gagal", listOf("Kontainer tidak ditemukan"), "Kontainer tidak ditemukan", true, "Kontainer tidak ditemukan"))
            return@flow
        }

        val rootfsDir = File(container.rootfsPath)
        if (!rootfsDir.exists()) {
            emit(GuiInstallProgress(0, "Gagal", listOf("Direktori rootfs tidak ditemukan"), "Direktori rootfs tidak ditemukan", true, "Direktori rootfs tidak ditemukan"))
            return@flow
        }

        // 1. Deteksi Distro & Package Manager Otomatis (APT, APK, PACMAN)
        val pm = guiEnvironmentDetector.detectPackageManager(rootfsDir)
        if (pm == PackageManagerType.UNKNOWN) {
            val err = "Distro atau package manager tidak dikenali / tidak didukung. Harap gunakan rootfs berbasis Debian/Ubuntu (APT), Alpine Linux (APK), atau Arch Linux (PACMAN)."
            logLines.add("[ERROR] $err")
            emit(GuiInstallProgress(0, "Gagal", logLines.toList(), err, true, err))
            return@flow
        }

        logLines.add("[INFO] Package manager terdeteksi: $pm")
        emit(GuiInstallProgress(3, "Mempersiapkan lingkungan...", logLines.toList(), "[INFO] Package manager terdeteksi: $pm", false, null))

        val prootCfg = configRepository.getProotConfigForContainer(containerId)
        val userCfg = configRepository.getUserAccountConfigForContainer(containerId)

        // 2. Hanya jalankan RootfsInitializer untuk distro berbasis Debian/Ubuntu (APT)
        if (pm == PackageManagerType.APT) {
            val initResult = RootfsInitializer().initialize(rootfsDir, prootCfg)
            if (initResult is AppResult.Error) {
                emit(GuiInstallProgress(0, "Gagal Inisialisasi", listOf(initResult.message), initResult.message, true, initResult.message))
                return@flow
            }
            logLines.add("[INFO] Rootfs diinisialisasi berhasil untuk APT")
        } else {
            logLines.add("[INFO] Melewati RootfsInitializer untuk non-APT ($pm)")
        }

        emit(GuiInstallProgress(5, "Mempersiapkan perintah instalasi...", logLines.toList(), "[INFO] Mempersiapkan perintah instalasi...", false, null))

        val installCmd = guiEnvironmentDetector.buildInstallCommand(containerId, de)

        val baseArgs = prootCommandBuilder.buildLaunchCommand(
            prootConfig = prootCfg,
            userConfig = userCfg,
            rootfsDir = rootfsDir,
            customCommand = installCmd
        )

        val envArray = prootCommandBuilder.buildEnvironment(
            prootConfig = prootCfg,
            userConfig = userCfg
        )

        val pb = ProcessBuilder(baseArgs)
        pb.directory(rootfsDir)
        val envMap = pb.environment()
        envMap.clear()
        envArray.forEach { entry ->
            val parts = entry.split("=", limit = 2)
            if (parts.size == 2) {
                envMap[parts[0]] = parts[1]
            }
        }
        envMap["DEBIAN_FRONTEND"] = "noninteractive"
        envMap["PROOT_TMPDIR"] = File(rootfsDir, "tmp").absolutePath
        envMap["PROOT_NO_SECCOMP"] = "1"
        File(rootfsDir, "tmp").mkdirs()
        pb.redirectErrorStream(true)

        val process = runCatching { pb.start() }.getOrElse { ex ->
            val err = "Gagal memulai proses: ${ex.message}"
            logLines.add("[ERROR] $err")
            emit(GuiInstallProgress(0, "Gagal Memulai Proses", logLines.toList(), err, true, ex.message))
            return@flow
        }

        activeProcess.set(process)

        var updateLineCount = 0
        var getLineCount = 0
        var unpackLineCount = 0

        val apkRegex = Regex("""^\s*\(\s*(\d+)\s*/\s*(\d+)\s*\)""")

        try {
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    val lower = line.lowercase()
                    val stage: String
                    val pct: Int

                    when (pm) {
                        PackageManagerType.APT -> {
                            when {
                                lower.contains("hit:") || (lower.contains("get:") && (lower.contains("rel-") || lower.contains("inrelease") || lower.contains("packages"))) -> {
                                    updateLineCount++
                                    pct = (5 + (updateLineCount * 2).coerceAtMost(10)).coerceIn(5, 15)
                                    stage = "Memperbarui repositori..."
                                }
                                lower.contains("get:") || lower.contains("fetched") -> {
                                    getLineCount++
                                    pct = (15 + (getLineCount * 2).coerceAtMost(40)).coerceIn(15, 55)
                                    stage = "Mengunduh paket..."
                                }
                                lower.contains("unpacking") || lower.contains("setting up") || lower.contains("processing triggers") -> {
                                    unpackLineCount++
                                    pct = (55 + (unpackLineCount * 3).coerceAtMost(40)).coerceIn(55, 95)
                                    stage = "Memasang & mengonfigurasi..."
                                }
                                else -> {
                                    pct = currentPercent
                                    stage = currentStage
                                }
                            }
                        }
                        PackageManagerType.APK -> {
                            val match = apkRegex.find(line)
                            when {
                                match != null -> {
                                    val current = match.groupValues[1].toInt()
                                    val total = match.groupValues[2].toInt()
                                    pct = if (total > 0) (15 + (current * 80 / total)).coerceIn(15, 95) else currentPercent
                                    stage = "Memasang paket Alpine ($current/$total)..."
                                }
                                lower.contains("fetch") || lower.contains("updating repositories") -> {
                                    updateLineCount++
                                    pct = (5 + (updateLineCount * 2).coerceAtMost(10)).coerceIn(0, 15)
                                    stage = "Memperbarui repositori Alpine..."
                                }
                                lower.contains("installing") || lower.contains("upgrading") -> {
                                    unpackLineCount++
                                    pct = (15 + (unpackLineCount * 2).coerceAtMost(80)).coerceIn(15, 95)
                                    stage = "Memasang paket..."
                                }
                                else -> {
                                    pct = currentPercent
                                    stage = currentStage
                                }
                            }
                        }
                        PackageManagerType.PACMAN -> {
                            when {
                                lower.contains("synchronizing package databases") || lower.contains("resolving dependencies") || lower.contains("looking for conflicting") -> {
                                    updateLineCount++
                                    pct = (5 + (updateLineCount * 2).coerceAtMost(10)).coerceIn(0, 15)
                                    stage = "Sinkronisasi database Arch..."
                                }
                                lower.contains("downloading") -> {
                                    getLineCount++
                                    pct = (15 + (getLineCount * 2).coerceAtMost(40)).coerceIn(15, 55)
                                    stage = "Mengunduh paket Arch..."
                                }
                                lower.contains("installing") || lower.contains("upgrading") || lower.contains("loading packages") -> {
                                    unpackLineCount++
                                    pct = (55 + (unpackLineCount * 3).coerceAtMost(40)).coerceIn(55, 95)
                                    stage = "Memasang & mengonfigurasi Arch..."
                                }
                                else -> {
                                    pct = currentPercent
                                    stage = currentStage
                                }
                            }
                        }
                        else -> {
                            pct = currentPercent
                            stage = currentStage
                        }
                    }

                    logLines.add(line)
                    currentPercent = pct.coerceAtLeast(currentPercent)
                    currentStage = stage

                    emit(
                        GuiInstallProgress(
                            percent = currentPercent,
                            stageLabel = currentStage,
                            logList = logLines.toList(),
                            logLine = line,
                            isFinished = false,
                            errorMessage = null
                        )
                    )

                    line = reader.readLine()
                }
            }

            val exitCode = process.waitFor()
            activeProcess.set(null)

            // 95% -> 100%: verifikasi ulang lewat GuiEnvironmentDetector
            emit(GuiInstallProgress(95, "Verifikasi...", logLines.toList(), "[INFO] Memverifikasi instalasi desktop...", false, null))

            val isInstalled = guiEnvironmentDetector.isDesktopInstalled(containerId, de)
            if (exitCode == 0 || isInstalled) {
                logLines.add("[OK] Desktop ${de.label} berhasil dipasang!")
                emit(GuiInstallProgress(100, "Selesai", logLines.toList(), "[OK] Desktop ${de.label} berhasil dipasang!", true, null))
            } else {
                val err = "Instalasi selesai dengan exit code $exitCode, namun desktop tidak terdeteksi."
                logLines.add("[ERROR] $err")
                emit(GuiInstallProgress(currentPercent, "Gagal Verifikasi", logLines.toList(), "[ERROR] $err", true, err))
            }
        } catch (e: Exception) {
            activeProcess.set(null)
            val err = e.message ?: "Error tidak dikenal"
            logLines.add("[ERROR] $err")
            if (e is kotlinx.coroutines.CancellationException) {
                emit(GuiInstallProgress(currentPercent, "Dibatalkan", logLines.toList(), "[WARN] Instalasi dibatalkan oleh pengguna", true, "Dibatalkan"))
            } else {
                emit(GuiInstallProgress(currentPercent, "Gagal", logLines.toList(), "[ERROR] $err", true, err))
            }
        }
    }.flowOn(dispatchers.io)
}
