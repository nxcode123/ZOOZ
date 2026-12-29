package com.nxc.zooz.terminal.data.repository

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.nxc.zooz.container.ContainerSessionRegistry
import com.nxc.zooz.container.repository.ConfigRepository
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.core.fs.ZoozPaths
import com.nxc.zooz.core.proot.ProotCommandBuilder
import com.nxc.zooz.core.result.AppResult
import com.nxc.zooz.data.nativebridge.NativePtyBridge
import com.nxc.zooz.terminal.data.session.TerminalSessionRunner
import com.nxc.zooz.terminal.data.session.ZoozSessionService
import com.nxc.zooz.terminal.domain.model.SessionStatus
import com.nxc.zooz.terminal.domain.model.TerminalSessionState
import com.nxc.zooz.terminal.domain.repository.TerminalSessionRepository
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TerminalSessionRepositoryImpl(
    private val context: Context,
    private val paths: ZoozPaths,
    private val rootfsRepository: RootfsRepository,
    private val configRepository: ConfigRepository,
    private val commandBuilder: ProotCommandBuilder,
    private val ptyBridge: NativePtyBridge,
    private val dispatchers: DispatcherProvider,
    private val appScope: CoroutineScope
) : TerminalSessionRepository {

    private val runners = ConcurrentHashMap<String, TerminalSessionRunner>()
    private val sessionOrder = mutableListOf<String>()
    private val counter = AtomicInteger(1)
    private val stateLock = Any()

    private val _sessions = MutableStateFlow<List<TerminalSessionState>>(emptyList())
    override val sessions: StateFlow<List<TerminalSessionState>> = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    override val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    override suspend fun createSession(
        containerId: String,
        title: String?,
        cols: Int,
        rows: Int
    ): AppResult<TerminalSessionState> = withContext(dispatchers.io) {
        val container = rootfsRepository.getContainer(containerId)
            ?: return@withContext AppResult.Error("Kontainer tidak ditemukan: $containerId")

        val rootfsDir = File(container.rootfsPath)
        if (!rootfsDir.exists() || !rootfsDir.isDirectory) {
            return@withContext AppResult.Error("Rootfs direktori tidak valid untuk kontainer $containerId")
        }

        val prootCfg = configRepository.getProotConfigForContainer(containerId)
        val userCfg = configRepository.getUserAccountConfigForContainer(containerId)

        val seq = counter.getAndIncrement()
        val id = "term_$seq"
        val resolvedTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: "${container.name} ($seq)"

        val runner = TerminalSessionRunner(
            sessionId = id,
            containerId = containerId,
            initialTitle = resolvedTitle,
            rootfsDir = rootfsDir,
            paths = paths,
            commandBuilder = commandBuilder,
            ptyBridge = ptyBridge,
            dispatchers = dispatchers,
            scope = appScope,
            onStateChanged = { updated ->
                publishSessionsSnapshot(updated)
            }
        )

        synchronized(stateLock) {
            runners[id] = runner
            sessionOrder.add(id)
            _activeSessionId.value = id
        }
        publishSessionsSnapshot(runner.currentState)

        startForegroundSessionService()

        val result = runner.start(
            prootConfig = prootCfg,
            userConfig = userCfg,
            cols = cols,
            rows = rows
        )

        if (result is AppResult.Error) {
            return@withContext result
        }

        AppResult.Success(runner.currentState)
    }

    override fun selectSession(sessionId: String) {
        synchronized(stateLock) {
            if (runners.containsKey(sessionId)) {
                _activeSessionId.value = sessionId
            }
        }
    }

    override suspend fun sendInput(sessionId: String, input: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            val runner = runners[sessionId] ?: return@withContext AppResult.Error("Sesi tidak ditemukan: $sessionId")
            runner.sendInput(input)
        }

    override suspend fun sendRawBytes(sessionId: String, bytes: ByteArray): AppResult<Unit> =
        withContext(dispatchers.io) {
            val runner = runners[sessionId] ?: return@withContext AppResult.Error("Sesi tidak ditemukan: $sessionId")
            runner.sendBytes(bytes)
        }

    override suspend fun resizeSession(sessionId: String, cols: Int, rows: Int, xpixel: Int, ypixel: Int): AppResult<Unit> =
        withContext(dispatchers.io) {
            val runner = runners[sessionId] ?: return@withContext AppResult.Error("Sesi tidak ditemukan: $sessionId")
            runner.resize(cols, rows, xpixel, ypixel)
        }

    override suspend fun closeSession(sessionId: String, force: Boolean): AppResult<Unit> =
        withContext(dispatchers.io) {
            val runner = synchronized(stateLock) {
                sessionOrder.remove(sessionId)
                runners.remove(sessionId)
            }
            runner?.stop(force = force)

            synchronized(stateLock) {
                if (_activeSessionId.value == sessionId) {
                    _activeSessionId.value = sessionOrder.lastOrNull()
                }
            }

            publishSessionsSnapshot(null)

            if (runners.isEmpty()) {
                stopForegroundSessionService()
            }

            AppResult.Success(Unit)
        }

    override suspend fun closeAllSessions(force: Boolean): AppResult<Unit> =
        withContext(dispatchers.io) {
            val list = synchronized(stateLock) {
                val copy = runners.values.toList()
                runners.clear()
                sessionOrder.clear()
                _activeSessionId.value = null
                copy
            }
            for (runner in list) {
                runner.stop(force = force)
            }
            publishSessionsSnapshot(null)
            stopForegroundSessionService()
            AppResult.Success(Unit)
        }

    override fun clearSessionOutput(sessionId: String) {
        runners[sessionId]?.clearOutput()
    }

    override fun getActiveSessionPids(): List<Int> {
        return runners.values.map { it.getPid() }.filter { it > 0 }
    }

    private val trackedContainerIds = ConcurrentHashMap.newKeySet<String>()

    private fun publishSessionsSnapshot(updatedRunnerState: TerminalSessionState?) {
        val list = synchronized(stateLock) {
            sessionOrder.mapNotNull { id ->
                if (id == updatedRunnerState?.sessionId) updatedRunnerState
                else runners[id]?.currentState
            }
        }
        _sessions.value = list
        if (list.isNotEmpty() && (_activeSessionId.value == null || !sessionOrder.contains(_activeSessionId.value))) {
            _activeSessionId.value = sessionOrder.lastOrNull()
        }
        updateContainerTerminalCounts(list)

        val activeCount = list.count { it.status == SessionStatus.RUNNING || it.status == SessionStatus.STARTING }
        if (activeCount > 0) {
            runCatching {
                ZoozSessionService.activeSessionCount = activeCount
                val activeSession = list.find { it.sessionId == _activeSessionId.value } ?: list.firstOrNull()
                ZoozSessionService.activeContainerId = activeSession?.containerId
                val intent = Intent(context, ZoozSessionService::class.java).apply {
                    action = ZoozSessionService.ACTION_UPDATE
                    putExtra(ZoozSessionService.EXTRA_ACTIVE_SESSIONS, activeCount)
                }
                context.startService(intent)
            }
        } else if (list.isEmpty() || activeCount == 0) {
            stopForegroundSessionService()
        }
    }

    private fun updateContainerTerminalCounts(list: List<TerminalSessionState>) {
        val activeCounts = list
            .filter { it.containerId.isNotBlank() && (it.status == SessionStatus.RUNNING || it.status == SessionStatus.STARTING) }
            .groupBy { it.containerId }
            .mapValues { (_, sessions) -> sessions.size }

        synchronized(stateLock) {
            trackedContainerIds.addAll(list.map { it.containerId }.filter { it.isNotBlank() })
            trackedContainerIds.addAll(runners.values.map { it.containerId }.filter { it.isNotBlank() })
        }

        for (containerId in trackedContainerIds) {
            val count = activeCounts[containerId] ?: 0
            ContainerSessionRegistry.updateTerminalCount(containerId, count)
        }
    }

    private fun startForegroundSessionService() {
        runCatching {
            val count = _sessions.value.count { it.status == SessionStatus.RUNNING || it.status == SessionStatus.STARTING }.coerceAtLeast(1)
            ZoozSessionService.activeSessionCount = count
            val activeSession = _sessions.value.find { it.sessionId == _activeSessionId.value } ?: _sessions.value.firstOrNull()
            ZoozSessionService.activeContainerId = activeSession?.containerId
            ZoozSessionService.onStopRequested = {
                appScope.launch(dispatchers.io) {
                    closeAllSessions(force = true)
                }
            }
            val intent = Intent(context, ZoozSessionService::class.java).apply {
                action = ZoozSessionService.ACTION_START
                putExtra(ZoozSessionService.EXTRA_ACTIVE_SESSIONS, count)
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private fun stopForegroundSessionService() {
        runCatching {
            val intent = Intent(context, ZoozSessionService::class.java)
            context.stopService(intent)
        }
    }
}
