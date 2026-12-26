package com.nxc.zooz.terminal.data.session

import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.core.fs.ZoozPaths
import com.nxc.zooz.core.proot.ProotCommandBuilder
import com.nxc.zooz.core.result.AppResult
import com.nxc.zooz.data.nativebridge.NativeEvents
import com.nxc.zooz.data.nativebridge.NativePtyBridge
import com.nxc.zooz.terminal.domain.model.SessionStatus
import com.nxc.zooz.terminal.domain.model.TerminalSessionState
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class TerminalSessionRunner(
    val sessionId: String,
    val containerId: String,
    initialTitle: String,
    private val rootfsDir: File,
    private val paths: ZoozPaths,
    private val commandBuilder: ProotCommandBuilder,
    private val ptyBridge: NativePtyBridge,
    private val dispatchers: DispatcherProvider,
    private val scope: CoroutineScope,
    private val onStateChanged: (TerminalSessionState) -> Unit
) {

    companion object {
        private val ansiRegex = Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]")
        private const val MAX_OUTPUT_CHARS = 300_000
    }

    private val lock = Any()
    private val isClosing = AtomicBoolean(false)

    @Volatile
    private var pid: Int = -1

    @Volatile
    private var masterFd: Int = -1

    var currentState: TerminalSessionState = TerminalSessionState(
        sessionId = sessionId,
        containerId = containerId,
        title = initialTitle,
        status = SessionStatus.STARTING,
        createdAtEpochMs = System.currentTimeMillis(),
        outputText = ""
    )
        private set

    fun start(
        prootConfig: ProotConfig,
        userConfig: UserAccountConfig,
        cols: Int = 80,
        rows: Int = 24
    ): AppResult<TerminalSessionState> {
        if (!rootfsDir.exists() || rootfsDir.listFiles().isNullOrEmpty()) {
            updateState {
                it.copy(
                    status = SessionStatus.ERROR,
                    errorMessage = "Rootfs belum terpasang di ${rootfsDir.absolutePath}."
                )
            }
            return AppResult.Error("Rootfs belum terpasang.", recoverable = false)
        }

        if (!paths.prootBinary.exists()) {
            updateState {
                it.copy(
                    status = SessionStatus.ERROR,
                    errorMessage = "Binary libproot.so tidak ditemukan."
                )
            }
            return AppResult.Error("Binary libproot.so tidak ditemukan.", recoverable = false)
        }

        paths.ensureBaseDirectories()
        val loaderFile = paths.prepareExecutableLoader()
        val disableSeccomp = !prootConfig.useSeccomp

        val cmdList = commandBuilder.buildLaunchCommand(
            prootConfig = prootConfig,
            userConfig = userConfig,
            rootfsDir = rootfsDir,
            forceDisableSeccomp = disableSeccomp
        )
        val envArray = commandBuilder.buildEnvironment(
            prootConfig = prootConfig,
            userConfig = userConfig,
            forceDisableSeccomp = disableSeccomp
        ).toMutableList().apply {
            if (loaderFile != null && loaderFile.exists()) {
                removeAll { it.startsWith("PROOT_LOADER=") }
                add("PROOT_LOADER=${loaderFile.absolutePath}")
            }
        }

        val executable = cmdList.first()

        val spawnResult = ptyBridge.spawn(
            executable = executable,
            argv = cmdList.toTypedArray(),
            envp = envArray.toTypedArray(),
            workingDir = rootfsDir.absolutePath,
            cols = cols,
            rows = rows
        )

        if (!spawnResult.isSuccess) {
            val msg = "Gagal memulai proses PTY, errno=${spawnResult.errorErrno}"
            updateState {
                it.copy(
                    status = SessionStatus.ERROR,
                    errorMessage = msg
                )
            }
            return AppResult.Error(msg)
        }

        pid = spawnResult.pid
        masterFd = spawnResult.masterFd

        NativeEvents.onDiagnosticLog("INFO", "Session", "${currentState.title} started: ${cmdList.joinToString(" ")} (rootfs: ${rootfsDir.absolutePath})")

        scope.launch(dispatchers.io) {
            val buffer = ByteArray(4096)
            val smartFilterKeywords = listOf(
                "proot error",
                "proot warning",
                "posix_openpt",
                "/dev/pts",
                "Exec format error",
                "Permission denied",
                "Temporary failure resolving",
                "Segmentation fault"
            )
            while (!isClosing.get() && masterFd >= 0) {
                val n = ptyBridge.read(masterFd, buffer, 0, buffer.size)
                if (n > 0) {
                    val chunk = String(buffer, 0, n, StandardCharsets.UTF_8)
                    updateState { state ->
                        val newOutput = appendOutputText(state.outputText, chunk)
                        state.copy(outputText = newOutput)
                    }
                    val lines = chunk.split("\r\n", "\n", "\r")
                    for (line in lines) {
                        val cleanLine = line.replace(ansiRegex, "").trim()
                        if (cleanLine.isNotEmpty()) {
                            val lower = cleanLine.lowercase()
                            if (smartFilterKeywords.any { lower.contains(it) }) {
                                val level = if (lower.contains("error") || lower.contains("denied") || lower.contains("segmentation") || lower.contains("resolving")) "ERROR" else "WARN"
                                NativeEvents.onDiagnosticLog(level, "PTY", "[${currentState.title}] $cleanLine")
                            }
                        }
                    }
                } else if (n < 0) {
                    break
                } else {
                    delay(50)
                }
            }
        }

        scope.launch(dispatchers.io) {
            while (!isClosing.get() && pid > 0) {
                val waitRes = ptyBridge.waitForChild(pid, nonBlocking = true)
                if (waitRes.hasExited) {
                    closeMasterFdSafely()
                    val exitCode = waitRes.exitCode
                    val statusCode = waitRes.statusCode
                    val isKilled = exitCode == 137 || statusCode == 9
                    val level = if (exitCode == 0) "INFO" else "ERROR"
                    val msg = if (isKilled) {
                        "${currentState.title} terminated (signal 9 - Phantom Process Killer?)"
                    } else if (exitCode == 0) {
                        "${currentState.title} exited normally (code 0)"
                    } else {
                        "${currentState.title} terminated with exit code $exitCode"
                    }
                    NativeEvents.onDiagnosticLog(level, "Session", msg)

                    updateState { state ->
                        state.copy(
                            status = SessionStatus.EXITED,
                            exitCode = exitCode
                        )
                    }
                    break
                }
                delay(500)
            }
        }

        val running = updateState {
            it.copy(
                status = SessionStatus.RUNNING,
                cols = cols,
                rows = rows,
                errorMessage = null
            )
        }

        return AppResult.Success(running)
    }

    fun sendInput(text: String): AppResult<Unit> {
        return sendBytes(text.toByteArray(StandardCharsets.UTF_8))
    }

    fun sendBytes(bytes: ByteArray): AppResult<Unit> {
        if (currentState.status != SessionStatus.RUNNING || masterFd < 0) {
            return AppResult.Error("Sesi terminal tidak aktif.")
        }
        val res = ptyBridge.write(masterFd, bytes, 0, bytes.size)
        return if (res >= 0) AppResult.Success(Unit)
        else AppResult.Error("Gagal menulis input ke PTY.")
    }

    fun resize(cols: Int, rows: Int, xpixel: Int = 0, ypixel: Int = 0): AppResult<Unit> {
        if (masterFd >= 0) {
            ptyBridge.resize(masterFd, cols, rows, xpixel, ypixel)
        }
        updateState { it.copy(cols = cols, rows = rows) }
        return AppResult.Success(Unit)
    }

    fun stop(force: Boolean = false) {
        isClosing.set(true)
        if (pid > 0) {
            ptyBridge.kill(pid, if (force) NativePtyBridge.SIGKILL else NativePtyBridge.SIGTERM)
        }
        closeMasterFdSafely()
        pid = -1
        updateState {
            it.copy(
                status = SessionStatus.STOPPED,
                exitCode = it.exitCode ?: 0
            )
        }
    }

    fun clearOutput() {
        updateState { it.copy(outputText = "") }
    }

    fun getPid(): Int = pid

    private fun closeMasterFdSafely() {
        val fdToClose = synchronized(lock) {
            val fd = masterFd
            masterFd = -1
            fd
        }
        if (fdToClose >= 0) {
            runCatching { ptyBridge.closeFd(fdToClose) }
        }
    }

    private fun appendOutputText(current: String, chunk: String): String {
        val combined = current + chunk
        return if (combined.length > MAX_OUTPUT_CHARS) {
            combined.takeLast(MAX_OUTPUT_CHARS)
        } else {
            combined
        }
    }

    private fun updateState(transform: (TerminalSessionState) -> TerminalSessionState): TerminalSessionState {
        val updated = synchronized(lock) {
            val next = transform(currentState)
            currentState = next
            next
        }
        onStateChanged(updated)
        return updated
    }
}
