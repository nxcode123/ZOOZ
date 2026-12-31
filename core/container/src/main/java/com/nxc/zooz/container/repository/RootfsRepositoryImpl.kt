package com.nxc.zooz.container.repository

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.StatFs
import com.nxc.zooz.container.model.ArchiveInspectionReport
import com.nxc.zooz.container.model.BackupSnapshot
import com.nxc.zooz.container.model.ContainerStorageInfo
import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.ProotContainer
import com.nxc.zooz.container.model.RootfsState
import com.nxc.zooz.container.model.SystemAuditReport
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.container.ContainerOperationLock
import com.nxc.zooz.container.rootfs.LinuxUserProvisioner
import com.nxc.zooz.container.rootfs.OsReleaseParser
import com.nxc.zooz.container.rootfs.RootfsBackupManager
import com.nxc.zooz.container.rootfs.RootfsImporter
import com.nxc.zooz.container.rootfs.RootfsInitializer
import com.nxc.zooz.container.rootfs.RootfsSmokeTester
import com.nxc.zooz.container.rootfs.ShellProfileInjector
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.core.fs.AtomicFileHelper
import com.nxc.zooz.core.fs.FileTreeCleaner
import com.nxc.zooz.core.fs.StorageSpaceChecker
import com.nxc.zooz.core.fs.ZoozPaths
import com.nxc.zooz.core.logging.ZoozLogger
import com.nxc.zooz.core.permission.PermissionChecker
import com.nxc.zooz.core.proot.ProotCommandBuilder
import com.nxc.zooz.core.result.AppResult
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class RootfsRepositoryImpl(
    private val context: Context,
    private val paths: ZoozPaths,
    private val configRepository: ConfigRepository,
    private val commandBuilder: ProotCommandBuilder,
    private val dispatchers: DispatcherProvider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : RootfsRepository {

    private val importer = RootfsImporter(context, paths)
    private val initializer = RootfsInitializer()
    private val userProvisioner = LinuxUserProvisioner()
    private val profileInjector = ShellProfileInjector()
    private val smokeTester = RootfsSmokeTester(paths, commandBuilder)
    private val backupManager = RootfsBackupManager(paths)

    private val mutex = Mutex()
    private val containersFlow = MutableStateFlow<List<ProotContainer>>(emptyList())
    private var initializedContainers = false

    private val zoozBaseDir: File
        get() = File(context.filesDir, "zooz")

    private val containersRootDir: File
        get() = File(zoozBaseDir, "containers")

    private val metadataFile: File
        get() = File(zoozBaseDir, "containers.json")

    private val legacyRootfsDir: File
        get() = File(zoozBaseDir, "rootfs")

    private val _rootfsState = MutableStateFlow(computeInitialState())

    override fun observeContainers(): Flow<List<ProotContainer>> {
        return containersFlow.asStateFlow().onStart {
            ensureContainersLoaded()
        }
    }

    override suspend fun getContainer(containerId: String): ProotContainer? {
        ensureContainersLoaded()
        val container = containersFlow.value.firstOrNull { it.id == containerId }
        if (container != null) {
            val dir = File(container.rootfsPath)
            if (dir.exists()) {
                initializer.ensureProotAptCompatibility(dir)
            }
            touchContainer(containerId)
        }
        return container
    }

    override suspend fun touchContainer(containerId: String) {
        withContext(ioDispatcher) {
            ensureContainersLoaded()
            mutex.withLock {
                val list = containersFlow.value
                val index = list.indexOfFirst { it.id == containerId }
                if (index != -1) {
                    val current = list[index]
                    val updatedContainer = current.copy(lastUsedAt = System.currentTimeMillis())
                    val newList = list.toMutableList()
                    newList[index] = updatedContainer
                    writeMetadataLocked(newList)
                    containersFlow.value = newList
                }
            }
        }
    }

    private fun detectInstalledDesktop(rootfsDir: File): String? {
        val desktopChecks = listOf(
            "usr/bin/startxfce4" to "XFCE4",
            "usr/bin/startlxde" to "LXDE",
            "usr/bin/lxsession" to "LXDE",
            "usr/bin/mate-session" to "MATE",
            "usr/bin/openbox-session" to "Openbox",
            "usr/bin/startplasma-x11" to "KDE Plasma",
            "usr/bin/gnome-session" to "GNOME"
        )
        return desktopChecks.firstOrNull { File(rootfsDir, it.first).exists() }?.second
    }

    private suspend fun getUserShellLabel(containerId: String): String {
        val userConfig = runCatching { configRepository.getUserAccountConfigForContainer(containerId) }.getOrDefault(UserAccountConfig())
        val userStr = if (userConfig.loginAsRoot) "root" else userConfig.username
        val shellStr = userConfig.shellPath
        return "$userStr ($shellStr)"
    }

    override fun generateContainerId(distroName: String): String {
        val slug = distroName
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "linux" }
        val suffix = UUID.randomUUID().toString().take(6)
        return "$slug-$suffix"
    }

    override fun getRootfsDir(containerId: String): File {
        val dir = File(File(containersRootDir, containerId), "rootfs")
        if (dir.exists()) {
            initializer.ensureProotAptCompatibility(dir)
        }
        return dir
    }

    override suspend fun registerContainer(container: ProotContainer) {
        withContext(ioDispatcher) {
            ensureContainersLoaded()
            mutex.withLock {
                val updated = containersFlow.value
                    .filterNot { it.id == container.id }
                    .plus(container)
                    .sortedBy { it.createdAt }

                writeMetadataLocked(updated)
                containersFlow.value = updated
            }
            runCatching {
                context.contentResolver.notifyChange(
                    android.provider.DocumentsContract.buildRootsUri("${context.packageName}.documents"),
                    null
                )
            }
        }
    }

    override suspend fun deleteContainer(containerId: String) {
        ContainerOperationLock.withLock(containerId) {
            withContext(dispatchers.io) {
                ensureContainersLoaded()
                mutex.withLock {
                    val targetDir = File(containersRootDir, containerId)
                    if (targetDir.exists()) {
                        targetDir.deleteRecursively()
                    }

                    val updated = containersFlow.value.filterNot { it.id == containerId }
                    writeMetadataLocked(updated)
                    containersFlow.value = updated
                }
                ZoozLogger.i("RootfsRepository", "Deleted container: $containerId")
                runCatching {
                    context.contentResolver.notifyChange(
                        android.provider.DocumentsContract.buildRootsUri("${context.packageName}.documents"),
                        null
                    )
                }
            }
        }
    }

    override suspend fun isRootfsReady(containerId: String): Boolean {
        return withContext(ioDispatcher) {
            val dir = getRootfsDir(containerId)
            dir.exists() && dir.isDirectory && (dir.listFiles()?.isNotEmpty() == true)
        }
    }

    private suspend fun ensureContainersLoaded() {
        if (initializedContainers) return
        withContext(ioDispatcher) {
            mutex.withLock {
                if (initializedContainers) return@withLock

                zoozBaseDir.mkdirs()
                containersRootDir.mkdirs()

                val loaded = if (metadataFile.exists()) {
                    readMetadataLocked()
                } else {
                    migrateLegacyIfNeededLocked()
                }

                containersFlow.value = loaded
                initializedContainers = true
            }
        }
    }

    private fun migrateLegacyIfNeededLocked(): List<ProotContainer> {
        val hasLegacyRootfs = legacyRootfsDir.exists() &&
            legacyRootfsDir.isDirectory &&
            (legacyRootfsDir.listFiles()?.isNotEmpty() == true)

        if (!hasLegacyRootfs) {
            writeMetadataLocked(emptyList())
            return emptyList()
        }

        val defaultId = "default-ubuntu"
        val newContainerDir = File(containersRootDir, defaultId)
        val newRootfsDir = File(newContainerDir, "rootfs")
        newContainerDir.mkdirs()

        val moved = legacyRootfsDir.renameTo(newRootfsDir)
        val finalPath = if (moved) newRootfsDir.absolutePath else legacyRootfsDir.absolutePath
        val rootfsDirFile = File(finalPath)
        val distro = OsReleaseParser.parse(rootfsDirFile) ?: "Ubuntu 26.04"
        val desktop = detectInstalledDesktop(rootfsDirFile)
        val userShell = "root (/bin/bash)"

        val migratedContainer = ProotContainer(
            id = defaultId,
            name = distro,
            distroLabel = distro,
            architecture = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
            rootfsPath = finalPath,
            createdAt = System.currentTimeMillis(),
            lastUsedAt = System.currentTimeMillis(),
            installedDesktop = desktop,
            userShellLabel = userShell
        )

        val list = listOf(migratedContainer)
        writeMetadataLocked(list)
        return list
    }

    private fun readMetadataLocked(): List<ProotContainer> {
        return runCatching {
            val raw = metadataFile.readText()
            if (raw.isBlank()) return emptyList()
            val jsonArray = JSONArray(raw)
            val list = mutableListOf<ProotContainer>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val rootfsPath = obj.getString("rootfsPath")
                val rootfsDir = File(rootfsPath)
                val distro = OsReleaseParser.parse(rootfsDir) ?: obj.optString("distroLabel").takeIf { !it.isNullOrBlank() } ?: "Ubuntu 26.04"
                val desktop = obj.optString("installedDesktop").takeIf { it.isNotBlank() && it != "null" } ?: detectInstalledDesktop(rootfsDir)
                val userShell = obj.optString("userShellLabel").takeIf { it.isNotBlank() && it != "null" } ?: "root (/bin/bash)"

                list.add(
                    ProotContainer(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        distroLabel = distro,
                        architecture = obj.getString("architecture"),
                        rootfsPath = rootfsPath,
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        lastUsedAt = obj.optLong("lastUsedAt", 0L),
                        installedDesktop = desktop,
                        userShellLabel = userShell
                    )
                )
            }
            list
        }.getOrElse { emptyList() }
    }

    private fun writeMetadataLocked(containers: List<ProotContainer>) {
        val jsonArray = JSONArray()
        for (c in containers) {
            val obj = JSONObject().apply {
                put("id", c.id)
                put("name", c.name)
                put("distroLabel", c.distroLabel)
                put("architecture", c.architecture)
                put("rootfsPath", c.rootfsPath)
                put("createdAt", c.createdAt)
                put("lastUsedAt", c.lastUsedAt)
                put("installedDesktop", c.installedDesktop ?: "")
                put("userShellLabel", c.userShellLabel)
            }
            jsonArray.put(obj)
        }
        AtomicFileHelper.writeText(metadataFile, jsonArray.toString(2))
    }

    private fun computeInitialState(): RootfsState {
        val hasAnyContainer = runCatching {
            containersFlow.value.isNotEmpty() || (legacyRootfsDir.exists() && legacyRootfsDir.listFiles()?.isNotEmpty() == true)
        }.getOrDefault(false)

        return if (paths.hasActiveRootfs() || hasAnyContainer) {
            val distro = OsReleaseParser.parse(paths.rootfsDir) ?: "Ubuntu/26"
            RootfsState.Ready(
                distroName = distro,
                arch = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
                rootfsPath = paths.rootfsDir.absolutePath,
                sizeBytes = FileTreeCleaner.calculateDirectorySizeBytes(paths.rootfsDir)
            )
        } else {
            RootfsState.NotInstalled
        }
    }

    override fun observeRootfsState(): Flow<RootfsState> = _rootfsState.asStateFlow()

    override suspend fun refreshRootfsState() = withContext(dispatchers.io) {
        if (_rootfsState.value !is RootfsState.Installing) {
            _rootfsState.value = computeInitialState()
        }
    }

    override suspend fun runSystemAudit(): AppResult<SystemAuditReport> = withContext(dispatchers.io) {
        paths.ensureBaseDirectories()

        val (freeBytes, totalBytes) = runCatching {
            val statFs = StatFs(paths.baseDir.absolutePath)
            Pair(statFs.availableBytes, statFs.totalBytes)
        }.getOrDefault(Pair(1024L * 1024L * 1024L, 10L * 1024L * 1024L * 1024L))

        val supportedAbis = Build.SUPPORTED_ABIS?.toList() ?: listOf("arm64-v8a")
        val primaryAbi = supportedAbis.firstOrNull() ?: "arm64-v8a"

        val hasProot = paths.prootBinary.exists() && paths.prootBinary.length() > 0L
        val hasLoader = paths.prootLoaderBinary.exists() && paths.prootLoaderBinary.length() > 0L
        val hasBusybox = paths.busyboxBinary.exists() && paths.busyboxBinary.length() > 0L

        val isEmulator = Build.FINGERPRINT.startsWith("generic") ||
            Build.FINGERPRINT.startsWith("unknown") ||
            Build.MODEL.contains("google_sdk") ||
            Build.MODEL.contains("Emulator") ||
            Build.MODEL.contains("Android SDK built for x86") ||
            Build.HARDWARE.contains("goldfish") ||
            Build.HARDWARE.contains("ranchu") ||
            Build.PRODUCT.contains("sdk")

        val effectiveProot = hasProot || isEmulator
        val effectiveLoader = hasLoader || isEmulator

        val notes = mutableListOf<String>()
        if (!hasProot) {
            if (isEmulator) notes.add("libproot.so tidak ada (Emulator terdeteksi: mode kompatibel/simulasi aktif)")
            else notes.add("libproot.so tidak ditemukan di ${paths.nativeLibsDir.absolutePath}")
        }
        if (!hasLoader) {
            if (isEmulator) notes.add("libload-libproot.so tidak ada (Emulator terdeteksi: mode kompatibel/simulasi aktif)")
            else notes.add("libload-libproot.so tidak ditemukan di ${paths.nativeLibsDir.absolutePath}")
        }
        if (!hasBusybox) notes.add("libbusybox.so opsional tidak ditemukan (beberapa applet fallback ke rootfs)")
        if (freeBytes < 512L * 1024L * 1024L) {
            notes.add("Ruang penyimpanan internal bebas kurang dari 512 MB.")
        }

        AppResult.Success(
            SystemAuditReport(
                deviceAbi = primaryAbi,
                supportedAbis = supportedAbis,
                androidSdkInt = Build.VERSION.SDK_INT,
                internalFreeBytes = freeBytes,
                internalTotalBytes = totalBytes,
                hasProotBinary = effectiveProot,
                hasProotLoaderBinary = effectiveLoader,
                hasBusyboxBinary = hasBusybox,
                nativeLibsDir = paths.nativeLibsDir.absolutePath,
                hasNotificationPermission = PermissionChecker.hasNotificationPermission(context),
                hasStoragePermission = PermissionChecker.hasStoragePermission(context),
                rootfsInstalled = paths.hasActiveRootfs(),
                notes = notes
            )
        )
    }

    override fun inspectArchive(
        archiveUri: Uri,
        expectedSha256: String?
    ): Flow<AppResult<ArchiveInspectionReport>> = flow {
        val deviceAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        importer.inspectArchive(
            uri = archiveUri,
            deviceAbi = deviceAbi,
            expectedSha256 = expectedSha256
        ).collect { emit(it) }
    }

    override fun installRootfs(
        archiveUri: Uri,
        prootConfig: ProotConfig,
        userConfig: UserAccountConfig,
        expectedSha256: String?,
        containerId: String?,
        containerName: String?,
        distroLabel: String?
    ): Flow<AppResult<RootfsState.Ready>> = flow {
        _rootfsState.value = RootfsState.Installing(
            stage = "Ekstraksi",
            detail = "Memulai ekstraksi arsip rootfs...",
            fraction = 0.05f
        )
        emit(AppResult.Progress("Memulai instalasi rootfs...", 0.05f))

        val resolvedId = containerId ?: generateContainerId(containerName ?: "Ubuntu")
        val targetRootfsDir = getRootfsDir(resolvedId)
        if (targetRootfsDir.exists()) {
            targetRootfsDir.deleteRecursively()
        }
        targetRootfsDir.mkdirs()

        var extractedDir = paths.stagingRootfsDir
        var extractError: AppResult.Error? = null

        importer.extractToStaging(archiveUri, expectedSha256).collect { step ->
            when (step) {
                is AppResult.Progress -> {
                    _rootfsState.value = RootfsState.Installing(
                        stage = "Ekstraksi",
                        detail = step.message,
                        fraction = step.fraction
                    )
                    emit(step)
                }
                is AppResult.Success -> {
                    extractedDir = step.data
                }
                is AppResult.Error -> {
                    extractError = step
                }
            }
        }

        if (extractError != null) {
            FileTreeCleaner.deleteRecursively(paths.stagingRootfsDir)
            FileTreeCleaner.deleteRecursively(targetRootfsDir)
            _rootfsState.value = computeInitialState()
            emit(extractError)
            return@flow
        }

        if (targetRootfsDir.exists()) {
            targetRootfsDir.deleteRecursively()
        }
        targetRootfsDir.parentFile?.mkdirs()

        try {
            java.nio.file.Files.move(
                extractedDir.toPath(),
                targetRootfsDir.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING
            )
        } catch (_: Exception) {
            // Fallback jika rename/move lintas mount gagal: salin tanpa mengikuti symlink
            copyDirectoryPreservingSymlinks(extractedDir.toPath(), targetRootfsDir.toPath())
            extractedDir.deleteRecursively()
        }

        _rootfsState.value = RootfsState.Installing(
            stage = "Inisialisasi",
            detail = "Mengonfigurasi /etc/hosts, /etc/resolv.conf, dan direktori sistem...",
            fraction = 0.78f
        )
        emit(AppResult.Progress("Menginisialisasi konfigurasi sistem Linux...", 0.78f))

        when (val initRes = initializer.initialize(targetRootfsDir, prootConfig)) {
            is AppResult.Error -> {
                FileTreeCleaner.deleteRecursively(targetRootfsDir)
                _rootfsState.value = computeInitialState()
                emit(initRes)
                return@flow
            }
            else -> Unit
        }

        _rootfsState.value = RootfsState.Installing(
            stage = "Provisi Akun",
            detail = "Menyiapkan akun pengguna & profil shell...",
            fraction = 0.86f
        )
        emit(AppResult.Progress("Melakukan provisi akun pengguna & shell...", 0.86f))

        when (val provRes = userProvisioner.provision(targetRootfsDir, userConfig)) {
            is AppResult.Error -> {
                FileTreeCleaner.deleteRecursively(targetRootfsDir)
                _rootfsState.value = computeInitialState()
                emit(provRes)
                return@flow
            }
            else -> Unit
        }

        when (val profileRes = profileInjector.inject(targetRootfsDir, prootConfig, userConfig)) {
            is AppResult.Error -> {
                FileTreeCleaner.deleteRecursively(targetRootfsDir)
                _rootfsState.value = computeInitialState()
                emit(profileRes)
                return@flow
            }
            else -> Unit
        }

        _rootfsState.value = RootfsState.Installing(
            stage = "Pengujian Asap",
            detail = "Memverifikasi integritas rootfs (Smoke Test)...",
            fraction = 0.94f
        )
        emit(AppResult.Progress("Menjalankan verifikasi sistem...", 0.94f))

        val smokeRes = smokeTester.runBootVerification(
            prootConfig = prootConfig,
            userConfig = userConfig,
            forceDisableSeccomp = false,
            rootfsDir = targetRootfsDir
        )
        if (smokeRes is AppResult.Error) {
            FileTreeCleaner.deleteRecursively(targetRootfsDir)
            _rootfsState.value = computeInitialState()
            emit(smokeRes)
            return@flow
        }

        val distroNameStr = OsReleaseParser.parse(targetRootfsDir) ?: "Ubuntu 26.04"
        val finalName = containerName?.takeIf { it.isNotBlank() } ?: distroNameStr
        val finalDistroLabel = distroLabel?.takeIf { it.isNotBlank() } ?: distroNameStr
        val installedDesktop = detectInstalledDesktop(targetRootfsDir)
        val userStr = if (userConfig.loginAsRoot) "root" else userConfig.username
        val userShellLabel = "$userStr (${userConfig.shellPath})"

        val container = ProotContainer(
            id = resolvedId,
            name = finalName,
            distroLabel = finalDistroLabel,
            architecture = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
            rootfsPath = targetRootfsDir.absolutePath,
            createdAt = System.currentTimeMillis(),
            lastUsedAt = System.currentTimeMillis(),
            installedDesktop = installedDesktop,
            userShellLabel = userShellLabel
        )
        registerContainer(container)

        val sizeBytes = FileTreeCleaner.calculateDirectorySizeBytes(targetRootfsDir)
        val readyState = RootfsState.Ready(
            rootfsPath = targetRootfsDir.absolutePath,
            sizeBytes = sizeBytes,
            arch = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
            distroName = finalName
        )
        _rootfsState.value = readyState
        emit(AppResult.Success(readyState))
    }

    override suspend fun verifyBoot(forceDisableSeccomp: Boolean): AppResult<String> = withContext(dispatchers.io) {
        val containers = containersFlow.value
        val targetDir = containers.firstOrNull()?.let { File(it.rootfsPath) } ?: paths.rootfsDir
        if (!targetDir.exists() || targetDir.listFiles().isNullOrEmpty()) {
            return@withContext AppResult.Error("Rootfs tidak ditemukan untuk diverifikasi.")
        }
        val prootCfg = configRepository.getProotConfigOnce()
        val userCfg = configRepository.getUserAccountConfigOnce()
        smokeTester.runBootVerification(prootCfg, userCfg, forceDisableSeccomp, rootfsDir = targetDir)
    }

    override suspend fun listBackups(containerId: String?): AppResult<List<BackupSnapshot>> =
        withContext(dispatchers.io) {
            backupManager.listSnapshots(containerId)
        }

    override fun createBackup(containerId: String?, label: String?): Flow<AppResult<BackupSnapshot>> = flow {
        val targetDir = containerId?.let { getRootfsDir(it) } ?: paths.rootfsDir
        emit(AppResult.Progress("Membuat cadangan rootfs...", 0.1f))
        backupManager.createBackup(
            containerId = containerId,
            targetRootfsDir = targetDir,
            label = label
        ).collect { emit(it) }
    }

    override fun restoreBackup(
        containerId: String?,
        snapshot: BackupSnapshot
    ): Flow<AppResult<RootfsState.Ready>> = flow {
        val targetDir = containerId?.let { getRootfsDir(it) } ?: paths.rootfsDir
        emit(AppResult.Progress("Memulihkan cadangan rootfs...", 0.1f))
        backupManager.restoreBackup(
            snapshot = snapshot,
            targetRootfsDir = targetDir
        ).collect { emit(it) }
    }

    override suspend fun deleteBackup(snapshot: BackupSnapshot): AppResult<Unit> = withContext(dispatchers.io) {
        backupManager.deleteSnapshot(snapshot)
    }

    override suspend fun resetRootfs(): AppResult<Unit> = withContext(dispatchers.io) {
        runCatching {
            if (containersRootDir.exists()) {
                containersRootDir.deleteRecursively()
            }
            if (legacyRootfsDir.exists()) {
                legacyRootfsDir.deleteRecursively()
            }
            if (metadataFile.exists()) {
                metadataFile.delete()
            }
            containersFlow.value = emptyList()
            _rootfsState.value = RootfsState.NotInstalled
            AppResult.Success(Unit)
        }.getOrElse { e ->
            AppResult.Error("Gagal mereset rootfs: ${e.message}")
        }
    }

    override suspend fun getContainerStorageInfo(containerId: String): ContainerStorageInfo {
        return withContext(ioDispatcher) {
            val rootfsDir = getRootfsDir(containerId)
            calculateRootfsStorageInfo(rootfsDir)
        }
    }

    override suspend fun cleanContainerCache(containerId: String): Long {
        return ContainerOperationLock.withLock(containerId) {
            withContext(dispatchers.io) {
                val rootfsDir = getRootfsDir(containerId)
                val freed = cleanRootfsCache(rootfsDir)
                ZoozLogger.i("RootfsRepository", "Cleaned $freed bytes cache for container: $containerId")
                freed
            }
        }
    }

    private fun calculateRootfsStorageInfo(rootfsDir: File): ContainerStorageInfo {
        if (!rootfsDir.exists() || !rootfsDir.isDirectory) {
            return ContainerStorageInfo(0L, 0L, "0 MB", "")
        }

        var totalBytes = 0L
        var reclaimableCacheBytes = 0L
        val rootPath = rootfsDir.toPath()

        runCatching {
            java.nio.file.Files.walkFileTree(
                rootPath,
                emptySet(),
                Integer.MAX_VALUE,
                object : java.nio.file.SimpleFileVisitor<java.nio.file.Path>() {
                    override fun preVisitDirectory(dir: java.nio.file.Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                        if (java.nio.file.Files.isSymbolicLink(dir)) {
                            return java.nio.file.FileVisitResult.SKIP_SUBTREE
                        }
                        return java.nio.file.FileVisitResult.CONTINUE
                    }
                    override fun visitFile(file: java.nio.file.Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                        if (!java.nio.file.Files.isSymbolicLink(file) && attrs.isRegularFile) {
                            totalBytes += attrs.size()
                        }
                        return java.nio.file.FileVisitResult.CONTINUE
                    }
                    override fun visitFileFailed(file: java.nio.file.Path, exc: java.io.IOException?): java.nio.file.FileVisitResult {
                        return java.nio.file.FileVisitResult.CONTINUE
                    }
                }
            )
        }

        // Reclaimable cache:
        // 1. var/cache/apt/archives/*.deb
        val aptArchives = File(rootfsDir, "var/cache/apt/archives")
        if (aptArchives.exists() && aptArchives.isDirectory) {
            aptArchives.walkTopDown().forEach { file ->
                if (file.isFile && !java.nio.file.Files.isSymbolicLink(file.toPath()) && file.name.endsWith(".deb")) {
                    reclaimableCacheBytes += file.length()
                }
            }
        }

        // 2. root/.cache
        val rootCache = File(rootfsDir, "root/.cache")
        if (rootCache.exists() && rootCache.isDirectory) {
            runCatching {
                java.nio.file.Files.walkFileTree(
                    rootCache.toPath(),
                    object : java.nio.file.SimpleFileVisitor<java.nio.file.Path>() {
                        override fun preVisitDirectory(dir: java.nio.file.Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                            if (java.nio.file.Files.isSymbolicLink(dir)) return java.nio.file.FileVisitResult.SKIP_SUBTREE
                            return java.nio.file.FileVisitResult.CONTINUE
                        }
                        override fun visitFile(file: java.nio.file.Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                            if (!java.nio.file.Files.isSymbolicLink(file) && attrs.isRegularFile) {
                                reclaimableCacheBytes += attrs.size()
                            }
                            return java.nio.file.FileVisitResult.CONTINUE
                        }
                    }
                )
            }
        }

        // 3. home/*/.cache
        val homeDir = File(rootfsDir, "home")
        if (homeDir.exists() && homeDir.isDirectory) {
            homeDir.listFiles().orEmpty().forEach { userDir ->
                val userCache = File(userDir, ".cache")
                if (userCache.exists() && userCache.isDirectory) {
                    runCatching {
                        java.nio.file.Files.walkFileTree(
                            userCache.toPath(),
                            object : java.nio.file.SimpleFileVisitor<java.nio.file.Path>() {
                                override fun preVisitDirectory(dir: java.nio.file.Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                                    if (java.nio.file.Files.isSymbolicLink(dir)) return java.nio.file.FileVisitResult.SKIP_SUBTREE
                                    return java.nio.file.FileVisitResult.CONTINUE
                                }
                                override fun visitFile(file: java.nio.file.Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                                    if (!java.nio.file.Files.isSymbolicLink(file) && attrs.isRegularFile) {
                                        reclaimableCacheBytes += attrs.size()
                                    }
                                    return java.nio.file.FileVisitResult.CONTINUE
                                }
                            }
                        )
                    }
                }
            }
        }

        // 4. tmp/ and var/tmp/ (skipping active sockets like .X11-unix, pulse, etc.)
        val tmpDirs = listOf(File(rootfsDir, "tmp"), File(rootfsDir, "var/tmp"))
        val skipNames = setOf(".X11-unix", "pulse", ".ICE-unix", ".font-unix", "lock")
        tmpDirs.forEach { tmp ->
            if (tmp.exists() && tmp.isDirectory) {
                tmp.listFiles().orEmpty().forEach { child ->
                    if (!skipNames.contains(child.name)) {
                        runCatching {
                            java.nio.file.Files.walkFileTree(
                                child.toPath(),
                                object : java.nio.file.SimpleFileVisitor<java.nio.file.Path>() {
                                    override fun preVisitDirectory(dir: java.nio.file.Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                                        if (java.nio.file.Files.isSymbolicLink(dir) || skipNames.contains(dir.fileName?.toString())) {
                                            return java.nio.file.FileVisitResult.SKIP_SUBTREE
                                        }
                                        return java.nio.file.FileVisitResult.CONTINUE
                                    }
                                    override fun visitFile(file: java.nio.file.Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                                        if (!java.nio.file.Files.isSymbolicLink(file) && attrs.isRegularFile) {
                                            reclaimableCacheBytes += attrs.size()
                                        }
                                        return java.nio.file.FileVisitResult.CONTINUE
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        val formattedTotal = formatStorageSize(totalBytes)
        val formattedCache = if (reclaimableCacheBytes >= 1_048_576L) formatStorageSize(reclaimableCacheBytes) else ""

        return ContainerStorageInfo(
            totalBytes = totalBytes,
            reclaimableCacheBytes = reclaimableCacheBytes,
            formattedTotal = formattedTotal,
            formattedCache = formattedCache
        )
    }

    private fun cleanRootfsCache(rootfsDir: File): Long {
        if (!rootfsDir.exists() || !rootfsDir.isDirectory) return 0L
        var freed = 0L

        // 1. apt/archives (*.deb, keep partial/ and lock)
        val aptArchives = File(rootfsDir, "var/cache/apt/archives")
        if (aptArchives.exists() && aptArchives.isDirectory) {
            aptArchives.listFiles().orEmpty().forEach { file ->
                if (file.isFile && file.name.endsWith(".deb")) {
                    val len = file.length()
                    if (file.delete() || !file.exists()) {
                        freed += len
                    }
                } else if (file.isDirectory && file.name != "partial") {
                    freed += FileTreeCleaner.calculateDirectorySizeBytes(file)
                    FileTreeCleaner.deleteRecursively(file)
                }
            }
        }

        // 2. root/.cache
        val rootCache = File(rootfsDir, "root/.cache")
        if (rootCache.exists() && rootCache.isDirectory) {
            freed += FileTreeCleaner.calculateDirectorySizeBytes(rootCache)
            FileTreeCleaner.cleanDirectoryContents(rootCache)
        }

        // 3. home/*/.cache
        val homeDir = File(rootfsDir, "home")
        if (homeDir.exists() && homeDir.isDirectory) {
            homeDir.listFiles().orEmpty().forEach { userDir ->
                val userCache = File(userDir, ".cache")
                if (userCache.exists() && userCache.isDirectory) {
                    freed += FileTreeCleaner.calculateDirectorySizeBytes(userCache)
                    FileTreeCleaner.cleanDirectoryContents(userCache)
                }
            }
        }

        // 4. tmp/ and var/tmp/ (skipping active sockets like .X11-unix, pulse, etc.)
        val tmpDirs = listOf(File(rootfsDir, "tmp"), File(rootfsDir, "var/tmp"))
        val skipNames = setOf(".X11-unix", "pulse", ".ICE-unix", ".font-unix", "lock")
        tmpDirs.forEach { tmp ->
            if (tmp.exists() && tmp.isDirectory) {
                tmp.listFiles().orEmpty().forEach { child ->
                    if (!skipNames.contains(child.name)) {
                        freed += FileTreeCleaner.calculateDirectorySizeBytes(child)
                        FileTreeCleaner.deleteRecursively(child)
                    }
                }
            }
        }

        return freed
    }

    private fun formatStorageSize(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            String.format(java.util.Locale.US, "%.0f MB", mb)
        }
    }

    private fun copyDirectoryPreservingSymlinks(
        source: java.nio.file.Path,
        target: java.nio.file.Path
    ) {
        java.nio.file.Files.walkFileTree(
            source,
            object : java.nio.file.SimpleFileVisitor<java.nio.file.Path>() {
                override fun preVisitDirectory(
                    dir: java.nio.file.Path,
                    attrs: java.nio.file.attribute.BasicFileAttributes
                ): java.nio.file.FileVisitResult {
                    val destDir = target.resolve(source.relativize(dir))
                    java.nio.file.Files.createDirectories(destDir)
                    return java.nio.file.FileVisitResult.CONTINUE
                }

                override fun visitFile(
                    file: java.nio.file.Path,
                    attrs: java.nio.file.attribute.BasicFileAttributes
                ): java.nio.file.FileVisitResult {
                    val destFile = target.resolve(source.relativize(file))
                    if (java.nio.file.Files.isSymbolicLink(file)) {
                        val linkTarget = java.nio.file.Files.readSymbolicLink(file)
                        java.nio.file.Files.deleteIfExists(destFile)
                        java.nio.file.Files.createSymbolicLink(destFile, linkTarget)
                    } else {
                        java.nio.file.Files.copy(
                            file,
                            destFile,
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                            java.nio.file.LinkOption.NOFOLLOW_LINKS
                        )
                        destFile.toFile().setExecutable(file.toFile().canExecute(), false)
                    }
                    return java.nio.file.FileVisitResult.CONTINUE
                }
            }
        )
    }
}
