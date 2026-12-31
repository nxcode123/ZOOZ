package com.nxc.zooz.gui.data.server

import com.nxc.zooz.container.repository.ConfigRepository
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.core.fs.ZoozPaths
import com.nxc.zooz.core.proot.ProotCommandBuilder
import com.nxc.zooz.gui.data.audio.GuiAudioPlayer
import com.nxc.zooz.gui.data.audio.PulseAudioCommandBuilder
import com.nxc.zooz.gui.data.settings.GuiConfigStore
import com.nxc.zooz.gui.domain.model.DesktopEnvironment
import com.nxc.zooz.gui.domain.model.GuiDisplayMode
import com.nxc.zooz.gui.domain.model.GuiServerState
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.Socket
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GuiServerManager(
    private val paths: ZoozPaths,
    private val rootfsRepository: RootfsRepository,
    private val configRepository: ConfigRepository,
    private val commandBuilder: ProotCommandBuilder,
    private val guiConfigStore: GuiConfigStore,
    private val guiAudioPlayer: GuiAudioPlayer,
    private val dispatchers: DispatcherProvider,
    private val appScope: CoroutineScope
) {
    private fun updateState(newState: GuiServerState) {
        val oldState = _state.value
        val oldContainerId = oldState.containerId
        val newContainerId = newState.containerId

        if (oldContainerId != null && oldContainerId != newContainerId) {
            com.nxc.zooz.container.ContainerSessionRegistry.updateGuiActive(oldContainerId, false)
        }

        _state.value = newState

        val active = newState is GuiServerState.Running
        val targetContainerId = newContainerId ?: oldContainerId
        if (!targetContainerId.isNullOrBlank()) {
            com.nxc.zooz.container.ContainerSessionRegistry.updateGuiActive(targetContainerId, active)
        }
    }

    private val _state = MutableStateFlow<GuiServerState>(GuiServerState.Idle())
    val state: StateFlow<GuiServerState> = _state.asStateFlow()

    private var prootProcess: Process? = null
    private val logList = mutableListOf<String>()
    private var currentWidth: Int = 0
    private var currentHeight: Int = 0

    fun startServer(
        containerId: String,
        de: DesktopEnvironment,
        mode: GuiDisplayMode,
        resolution: String = "1280x720"
    ) {
        appScope.launch(dispatchers.io) {
            val currentState = _state.value
            if (currentState is GuiServerState.Running && currentState.containerId == containerId) {
                val isPortActive = waitForPortReady(currentState.vncPort, timeoutMs = 300L)
                if (isPortActive) {
                    addLog("Server GUI untuk container $containerId sudah berjalan di port ${currentState.vncPort}. Reconnect cepat tanpa restart.")
                    return@launch
                }
            }

            if (waitForPortReady(5901, timeoutMs = 300L)) {
                val container = rootfsRepository.getContainer(containerId)
                val containerName = container?.name ?: containerId
                addLog("Port 5901 sudah aktif untuk container $containerId. Menghubungkan ulang state Running...")
                updateState(GuiServerState.Running(
                    containerId = containerId,
                    containerName = containerName,
                    mode = mode,
                    desktopEnv = de,
                    vncPort = 5901,
                    webPort = 6080,
                    statusMsg = "Desktop ${de.label} Aktif (Port 5901)",
                    logs = getLogs()
                ))
                return@launch
            }

            stopServerInternal()

            val container = rootfsRepository.getContainer(containerId) ?: return@launch
            val rootfsDir = File(container.rootfsPath)
            if (!rootfsDir.exists()) return@launch

            val prootCfg = configRepository.getProotConfigForContainer(containerId)
            val userCfg = configRepository.getUserAccountConfigForContainer(containerId)
            val guiConfig = guiConfigStore.loadConfig(containerId)
            val savedResolution = guiConfig.resolution.resolutionString
            val effectiveResolution = if (resolution != "1280x720" && resolution.isNotBlank()) {
                resolution
            } else if (savedResolution != "AUTO" && savedResolution.isNotBlank()) {
                savedResolution
            } else {
                "1280x720"
            }

            val parts = effectiveResolution.split("x")
            if (parts.size == 2) {
                currentWidth = parts[0].toIntOrNull() ?: 1280
                currentHeight = parts[1].toIntOrNull() ?: 720
            }

            logList.clear()
            addLog("Menyiapkan server GUI untuk ${container.name} (${de.label})...")

            updateState(GuiServerState.Starting(
                containerId = containerId,
                containerName = container.name,
                mode = mode,
                desktopEnv = de,
                statusMsg = "Memulai...",
                progress = 0.20f,
                logs = getLogs()
            ))

            try {
                val scriptFile = File(rootfsDir, "tmp/start_gui.sh")
                scriptFile.parentFile?.mkdirs()

                val scriptContent = buildString {
                    appendLine("#!/bin/sh")
                    appendLine("export HOME=/root")
                    appendLine("export USER=root")
                    appendLine("export DISPLAY=:1")
                    appendLine("export LANG=C.UTF-8")
                    appendLine("export LC_ALL=C.UTF-8")
                    appendLine("export PULSE_SERVER=127.0.0.1:${guiConfig.audioPulsePort}")
                    appendLine()
                    if (guiConfig.soundEnabled) {
                        appendLine("# 0. Start PulseAudio Daemon for PCM Audio Forwarding")
                        appendLine(
                            PulseAudioCommandBuilder.buildStartSnippet(
                                pcmPort = guiConfig.audioPcmPort,
                                pulsePort = guiConfig.audioPulsePort
                            )
                        )
                        appendLine()
                    }
                    appendLine("# 0b. Run preinvoke compatibility (e.g. bwrap divert for Ubuntu 26)")
                    appendLine("/usr/local/bin/zooz-dpkg-preinvoke >/dev/null 2>&1 || true")
                    appendLine()
                    appendLine("# 1. D-Bus Machine ID check")
                    appendLine("[ -s /etc/machine-id ] || (dbus-uuidgen --ensure 2>/dev/null || echo '550e8400e29b41d4a716446655440000' > /etc/machine-id)")
                    appendLine("mkdir -p /var/lib/dbus")
                    appendLine("[ -s /var/lib/dbus/machine-id ] || cp /etc/machine-id /var/lib/dbus/machine-id 2>/dev/null")
                    appendLine()

                    appendLine("# 2. Prepare X11 socket directory and cleanup old X11/XFCE sessions")
                    appendLine("DISPLAY_NUM=\"1\"")
                    appendLine("DISPLAY_VAL=\":\$DISPLAY_NUM\"")
                    appendLine("vncserver -kill \"\$DISPLAY_VAL\" >/dev/null 2>&1 || true")
                    appendLine("pkill -f \"Xtigervnc.*\$DISPLAY_VAL\" >/dev/null 2>&1 || true")
                    appendLine("pkill -f \"Xvnc.*\$DISPLAY_VAL\" >/dev/null 2>&1 || true")
                    appendLine("for proc in xfce4-panel xfdesktop xfsettingsd xfce4-session xfwm4; do")
                    appendLine("    pkill -TERM -f \"\$proc\" >/dev/null 2>&1 || true")
                    appendLine("done")
                    appendLine("sleep 0.3")
                    appendLine("for proc in xfce4-panel xfdesktop xfsettingsd xfce4-session xfwm4; do")
                    appendLine("    pkill -KILL -f \"\$proc\" >/dev/null 2>&1 || true")
                    appendLine("done")
                    appendLine("if ! pgrep -f \"Xtigervnc.*\$DISPLAY_VAL\" >/dev/null 2>&1 && ! pgrep -f \"Xvnc.*\$DISPLAY_VAL\" >/dev/null 2>&1; then")
                    appendLine("    rm -f \"/tmp/.X\$DISPLAY_NUM-lock\" \"/tmp/.X11-unix/X\$DISPLAY_NUM\" 2>/dev/null || true")
                    appendLine("fi")
                    appendLine("mkdir -p /tmp/.X11-unix")
                    appendLine("chmod 1777 /tmp/.X11-unix")
                    appendLine()
                    appendLine("# 3. Detect and start VNC Server")
                    appendLine("VNC_BIN=\"\"")
                    appendLine("for b in Xvnc Xtigervnc Xtightvnc vncserver; do")
                    appendLine("    if command -v \$b >/dev/null 2>&1; then")
                    appendLine("        VNC_BIN=\$b")
                    appendLine("        break")
                    appendLine("    fi")
                    appendLine("done")
                    appendLine()
                    appendLine("if [ \"\$VNC_BIN\" = \"vncserver\" ]; then")
                    appendLine("    vncserver :1 -geometry $effectiveResolution -depth 24 -SecurityTypes None -AlwaysShared -dpi 96 -localhost no &")
                    appendLine("elif [ -n \"\$VNC_BIN\" ]; then")
                    appendLine("    \$VNC_BIN :1 -geometry $effectiveResolution -depth 24 -rfbport 5901 -SecurityTypes None -AlwaysShared -dpi 96 -ac &")
                    appendLine("else")
                    appendLine("    echo \"ERROR: VNC server binary tidak ditemukan (Xvnc/vncserver).\"")
                    appendLine("    exit 1")
                    appendLine("fi")
                    appendLine()
                    appendLine("# Wait for X11 socket creation")
                    appendLine("for i in 1 2 3 4 5 6 7 8 9 10; do")
                    appendLine("    if [ -e /tmp/.X11-unix/X1 ]; then")
                    appendLine("        break")
                    appendLine("    fi")
                    appendLine("    sleep 0.5")
                    appendLine("done")
                    appendLine()
                    appendLine("# Disable screensaver/DPMS and XFWM4 software compositor")
                    appendLine("xset s off -dpms >/dev/null 2>&1 || true")
                    appendLine("xfconf-query -c xfwm4 -p /general/use_compositing -s false >/dev/null 2>&1 || true")
                    appendLine()
                    appendLine("# 4. Launch Desktop Environment in background")
                    appendLine("START_CMD=\"${de.startCommand}\"")
                    appendLine("if echo \"\$START_CMD\" | grep -q \"dbus-run-session\"; then")
                    appendLine("    \$START_CMD &")
                    appendLine("elif command -v dbus-run-session >/dev/null 2>&1; then")
                    appendLine("    dbus-run-session -- ${de.binaryRelPath.substringAfterLast("/")} &")
                    appendLine("elif command -v dbus-launch >/dev/null 2>&1; then")
                    appendLine("    dbus-launch --exit-with-session ${de.binaryRelPath.substringAfterLast("/")} &")
                    appendLine("else")
                    appendLine("    DE_BIN=\"${de.binaryRelPath.substringAfterLast("/")}\"")
                    appendLine("    \$DE_BIN &")
                    appendLine("fi")
                    appendLine()
                    appendLine("# 5. Final process in foreground (wait for VNC/X11)")
                    appendLine("wait")
                }
                scriptFile.writeText(scriptContent)
                scriptFile.setExecutable(true, false)

                paths.tmpDir.mkdirs()
                val baseArgs = commandBuilder.buildLaunchCommand(
                    prootConfig = prootCfg,
                    userConfig = userCfg,
                    rootfsDir = rootfsDir,
                    customCommand = "/bin/sh /tmp/start_gui.sh"
                )

                val envArray = commandBuilder.buildEnvironment(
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
                envMap["PROOT_TMPDIR"] = paths.tmpDir.absolutePath
                envMap["PROOT_NO_SECCOMP"] = "1"
                paths.tmpDir.mkdirs()
                pb.redirectErrorStream(true)

                val process = pb.start()
                prootProcess = process

                val curStarting = _state.value
                if (curStarting is GuiServerState.Starting && curStarting.containerId == containerId) {
                    updateState(curStarting.copy(progress = 0.45f))
                }

                appScope.launch(dispatchers.io) {
                    val targetPort = 5901
                    val startTime = System.currentTimeMillis()
                    var isReady = false
                    while (System.currentTimeMillis() - startTime < 15000L) {
                        try {
                            Socket("127.0.0.1", targetPort).use {
                                isReady = true
                                break
                            }
                        } catch (e: Exception) {
                            val elapsed = System.currentTimeMillis() - startTime
                            val currentProg = 0.45f + (elapsed.toFloat() / 15000f) * 0.45f
                            val cur = _state.value
                            if (cur is GuiServerState.Starting && cur.containerId == containerId) {
                                updateState(cur.copy(progress = currentProg.coerceAtMost(0.90f)))
                            }
                            TimeUnit.MILLISECONDS.sleep(300)
                        }
                    }
                    if (isReady && _state.value is GuiServerState.Starting && _state.value.containerId == containerId) {
                        addLog("Server GUI telah aktif dan merespons pada port $targetPort")
                        updateState(GuiServerState.Running(
                            containerId = containerId,
                            containerName = container.name,
                            mode = mode,
                            desktopEnv = de,
                            vncPort = 5901,
                            webPort = 6080,
                            statusMsg = "Desktop ${de.label} Aktif (Port $targetPort)",
                            logs = getLogs()
                        ))
                        if (guiConfig.soundEnabled) {
                            addLog("Memulai pemutar audio Android (Port PCM: ${guiConfig.audioPcmPort})...")
                            guiAudioPlayer.start(port = guiConfig.audioPcmPort)
                        }
                    } else if (_state.value is GuiServerState.Starting && _state.value.containerId == containerId) {
                        val lastErr = getLogs().lastOrNull() ?: "Timeout menunggu port $targetPort"
                        addLog("Error: Server GUI gagal merespons pada port $targetPort")
                        updateState(GuiServerState.Error(
                            containerId = containerId,
                            containerName = container.name,
                            mode = mode,
                            desktopEnv = de,
                            vncPort = 5901,
                            webPort = 6080,
                            errorMessage = lastErr,
                            logs = getLogs()
                        ))
                        runCatching { process.destroyForcibly() }
                    }
                }

                val reader = BufferedReader(InputStreamReader(process.inputStream))
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val l = line
                    if (!l.isNullOrBlank()) {
                        addLog(l)
                        val cur = _state.value
                        val currentLogs = getLogs()
                        updateState(when (cur) {
                            is GuiServerState.Starting -> cur.copy(logs = currentLogs)
                            is GuiServerState.Running -> cur.copy(logs = currentLogs)
                            is GuiServerState.Error -> cur.copy(logs = currentLogs)
                            is GuiServerState.Idle -> cur.copy(logs = currentLogs)
                        })
                    }
                }

                val exitCode = process.waitFor()
                addLog("Proses GUI keluar dengan kode: $exitCode")
                if (exitCode != 0 && (_state.value is GuiServerState.Running || _state.value is GuiServerState.Starting)) {
                    val lastErr = getLogs().lastOrNull() ?: "Proses GUI keluar dengan kode $exitCode"
                    updateState(GuiServerState.Error(
                        containerId = containerId,
                        containerName = container.name,
                        mode = mode,
                        desktopEnv = de,
                        vncPort = 5901,
                        webPort = 6080,
                        errorMessage = lastErr,
                        logs = getLogs()
                    ))
                }
            } catch (e: Exception) {
                addLog("Error GUI: ${e.localizedMessage}")
                updateState(GuiServerState.Error(
                    containerId = containerId,
                    containerName = container.name,
                    mode = mode,
                    desktopEnv = de,
                    errorMessage = e.localizedMessage ?: "Unknown error",
                    logs = getLogs()
                ))
            } finally {
                prootProcess = null
            }
        }
    }

    suspend fun waitForPortReady(port: Int, timeoutMs: Long = 15000L): Boolean = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            try {
                Socket("127.0.0.1", port).use { return@withContext true }
            } catch (e: Exception) {
                TimeUnit.MILLISECONDS.sleep(300)
            }
        }
        false
    }

    fun stopServer() {
        appScope.launch(dispatchers.io) {
            stopServerInternal()
        }
    }

    suspend fun resizeDisplay(containerId: String, width: Int, height: Int) = withContext(dispatchers.io) {
        if (width <= 0 || height <= 0) return@withContext
        if (width == currentWidth && height == currentHeight) return@withContext

        val currentState = _state.value
        if (currentState !is GuiServerState.Running) return@withContext

        currentWidth = width
        currentHeight = height

        addLog("Mengubah resolusi tampilan secara live ke ${width}x${height}...")

        val container = rootfsRepository.getContainer(containerId) ?: return@withContext
        val rootfsDir = File(container.rootfsPath)
        if (!rootfsDir.exists()) return@withContext

        val prootCfg = configRepository.getProotConfigForContainer(containerId)
        val userCfg = configRepository.getUserAccountConfigForContainer(containerId)

        val resizeScript = File(rootfsDir, "tmp/resize_gui.sh")
        resizeScript.parentFile?.mkdirs()

        val scriptContent = buildString {
            appendLine("#!/bin/sh")
            appendLine("export HOME=/root")
            appendLine("export USER=root")
            appendLine("export DISPLAY=:1")
            appendLine()
            appendLine("if ! command -v xrandr >/dev/null 2>&1; then")
            appendLine("    echo \"WARNING: xrandr tidak terpasang di rootfs. Live resize dilewati.\"")
            appendLine("    exit 0")
            appendLine("fi")
            appendLine()
            appendLine("W=$width")
            appendLine("H=$height")
            appendLine("MODE_NAME=\"\${W}x\${H}\"")
            appendLine("OUT_NAME=\$(xrandr 2>/dev/null | grep \" connected\" | cut -d' ' -f1 | head -n1)")
            appendLine("[ -z \"\$OUT_NAME\" ] && OUT_NAME=\"VNC-0\"")
            appendLine()
            appendLine("if xrandr -s \"\$MODE_NAME\" >/dev/null 2>&1; then")
            appendLine("    echo \"Resolusi berhasil diubah ke \$MODE_NAME via xrandr -s\"")
            appendLine("    exit 0")
            appendLine("fi")
            appendLine()
            appendLine("if ! xrandr 2>/dev/null | grep -q \"\$MODE_NAME\"; then")
            appendLine("    if command -v cvt >/dev/null 2>&1; then")
            appendLine("        MODELINE=\$(cvt \$W \$H 60 2>/dev/null | grep \"Modeline\" | sed 's/Modeline //')")
            appendLine("        if [ -n \"\$MODELINE\" ]; then")
            appendLine("            xrandr --newmode \$MODELINE 2>/dev/null || true")
            appendLine("            REAL_MODE=\$(echo \"\$MODELINE\" | awk '{print \$1}' | tr -d '\"')")
            appendLine("            xrandr --addmode \"\$OUT_NAME\" \"\$REAL_MODE\" 2>/dev/null || true")
            appendLine("            xrandr --output \"\$OUT_NAME\" --mode \"\$REAL_MODE\" 2>/dev/null || xrandr -s \"\$REAL_MODE\" 2>/dev/null || true")
            appendLine("        fi")
            appendLine("    else")
            appendLine("        xrandr --newmode \"\${MODE_NAME}_60.00\" 74.25 \$W 760 836 950 \$H 1080 1084 1120 +hsync +vsync 2>/dev/null || true")
            appendLine("        xrandr --addmode \"\$OUT_NAME\" \"\${MODE_NAME}_60.00\" 2>/dev/null || true")
            appendLine("        xrandr --output \"\$OUT_NAME\" --mode \"\${MODE_NAME}_60.00\" 2>/dev/null || xrandr -s \"\$MODE_NAME\" 2>/dev/null || true")
            appendLine("    fi")
            appendLine("else")
            appendLine("    xrandr --output \"\$OUT_NAME\" --mode \"\$MODE_NAME\" 2>/dev/null || xrandr -s \"\$MODE_NAME\" 2>/dev/null || true")
            appendLine("fi")
        }

        resizeScript.writeText(scriptContent)
        resizeScript.setExecutable(true, false)

        val baseArgs = commandBuilder.buildLaunchCommand(
            prootConfig = prootCfg,
            userConfig = userCfg,
            rootfsDir = rootfsDir,
            customCommand = "/bin/sh /tmp/resize_gui.sh"
        )

        val envArray = commandBuilder.buildEnvironment(
            prootConfig = prootCfg,
            userConfig = userCfg
        )

        val pb = ProcessBuilder(baseArgs)
        pb.directory(rootfsDir)
        val envMap = pb.environment()
        envMap.clear()
        envArray.forEach { entry ->
            val p = entry.split("=", limit = 2)
            if (p.size == 2) {
                envMap[p[0]] = p[1]
            }
        }
        envMap["PROOT_TMPDIR"] = paths.tmpDir.absolutePath
        envMap["PROOT_NO_SECCOMP"] = "1"
        pb.redirectErrorStream(true)

        try {
            val proc = pb.start()
            val reader = BufferedReader(InputStreamReader(proc.inputStream))
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                line?.takeIf { it.isNotBlank() }?.let { addLog(it) }
            }
            proc.waitFor(5, TimeUnit.SECONDS)
        } catch (e: Exception) {
            addLog("Gagal eksekusi resizeDisplay: ${e.localizedMessage}")
        }
    }

    private suspend fun stopServerInternal() {
        guiAudioPlayer.stop()

        val containerId = _state.value.containerId
        if (!containerId.isNullOrBlank()) {
            runCatching {
                val container = rootfsRepository.getContainer(containerId)
                if (container != null) {
                    val rootfsDir = File(container.rootfsPath)
                    if (rootfsDir.exists()) {
                        File(rootfsDir, "tmp/.X1-lock").delete()
                        File(rootfsDir, "tmp/.X11-unix/X1").delete()
                    }
                }
            }
        }

        runCatching {
            val pb = ProcessBuilder(
                "sh", "-c",
                "DISPLAY_NUM=\"1\"; DISPLAY_VAL=\":\$DISPLAY_NUM\"; " +
                "vncserver -kill \"\$DISPLAY_VAL\" >/dev/null 2>&1 || true; " +
                "pkill -f \"Xtigervnc.*\$DISPLAY_VAL\" >/dev/null 2>&1 || true; " +
                "pkill -f \"Xvnc.*\$DISPLAY_VAL\" >/dev/null 2>&1 || true; " +
                "for proc in xfce4-panel xfdesktop xfsettingsd xfce4-session xfwm4; do pkill -TERM -f \"\$proc\" >/dev/null 2>&1 || true; done; " +
                "sleep 0.3; " +
                "for proc in xfce4-panel xfdesktop xfsettingsd xfce4-session xfwm4; do pkill -KILL -f \"\$proc\" >/dev/null 2>&1 || true; done; " +
                "if ! pgrep -f \"Xtigervnc.*\$DISPLAY_VAL\" >/dev/null 2>&1 && ! pgrep -f \"Xvnc.*\$DISPLAY_VAL\" >/dev/null 2>&1; then " +
                "    rm -f \"/tmp/.X\$DISPLAY_NUM-lock\" \"/tmp/.X11-unix/X\$DISPLAY_NUM\" 2>/dev/null || true; " +
                "fi"
            )
            pb.start().waitFor(2, TimeUnit.SECONDS)
        }

        runCatching {
            prootProcess?.destroyForcibly()
        }
        prootProcess = null
        currentWidth = 0
        currentHeight = 0
        val currentState = _state.value
        updateState(GuiServerState.Idle(
            containerId = currentState.containerId,
            containerName = currentState.containerName,
            mode = currentState.mode,
            desktopEnv = currentState.desktopEnv,
            vncPort = currentState.vncPort,
            webPort = currentState.webPort,
            logs = getLogs()
        ))
    }

    fun getLogs(): List<String> {
        return synchronized(logList) {
            logList.toList()
        }
    }

    fun clearLogs() {
        synchronized(logList) {
            logList.clear()
        }
    }

    private fun addLog(msg: String) {
        synchronized(logList) {
            if (logList.size > 300) logList.removeAt(0)
            logList.add(msg)
        }
    }
}
