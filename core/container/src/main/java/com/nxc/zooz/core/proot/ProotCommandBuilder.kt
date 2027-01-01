package com.nxc.zooz.core.proot

import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.container.rootfs.RootfsInitializer
import com.nxc.zooz.core.fs.ZoozPaths
import com.nxc.zooz.core.shell.ShellEscaper
import com.nxc.zooz.data.nativebridge.ZoozNativeBridge
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

class ProotCommandBuilder(
    private val paths: ZoozPaths
) {

    fun buildLaunchCommand(
        prootConfig: ProotConfig,
        userConfig: UserAccountConfig,
        rootfsDir: File = paths.rootfsDir,
        forceDisableSeccomp: Boolean = false,
        customCommand: String? = null
    ): List<String> {
        paths.ensureBaseDirectories()
        repairRootfsPermissions(rootfsDir)

        if (ZoozNativeBridge.isNativeReady) {
            val configJson = createConfigJson(prootConfig, userConfig, rootfsDir, forceDisableSeccomp, customCommand)
            val jsonResult = ZoozNativeBridge.buildProotLaunchConfig(configJson)
            if (!jsonResult.isNullOrBlank()) {
                val root = JSONObject(jsonResult)
                val cmdArray = root.optJSONArray("command")
                if (cmdArray != null) {
                    val list = mutableListOf<String>()
                    for (i in 0 until cmdArray.length()) {
                        list.add(cmdArray.getString(i))
                    }
                    return list
                }
            }
        }

        return fallbackBuildLaunchCommand(prootConfig, userConfig, rootfsDir, forceDisableSeccomp, customCommand)
    }

    fun buildEnvironment(
        prootConfig: ProotConfig,
        userConfig: UserAccountConfig,
        forceDisableSeccomp: Boolean = false
    ): Array<String> {
        val envList = mutableListOf<String>()
        if (ZoozNativeBridge.isNativeReady) {
            val configJson = createConfigJson(prootConfig, userConfig, paths.rootfsDir, forceDisableSeccomp, null)
            val jsonResult = ZoozNativeBridge.buildProotLaunchConfig(configJson)
            if (!jsonResult.isNullOrBlank()) {
                val root = JSONObject(jsonResult)
                val envArray = root.optJSONArray("environment")
                if (envArray != null) {
                    for (i in 0 until envArray.length()) {
                        envList.add(envArray.getString(i))
                    }
                }
            }
        }

        if (envList.isEmpty()) {
            envList.addAll(fallbackBuildEnvironment(prootConfig, userConfig, forceDisableSeccomp))
        }

        if (envList.none { it.startsWith("TERM=") }) {
            envList.add("TERM=xterm-256color")
        }

        val pathIdx = envList.indexOfFirst { it.startsWith("PATH=") }
        if (pathIdx >= 0) {
            val currentPath = envList[pathIdx].substringAfter("PATH=")
            if (!currentPath.split(":").contains("/usr/local/bin")) {
                envList[pathIdx] = "PATH=/usr/local/bin:$currentPath"
            }
        } else {
            envList.add("PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin")
        }

        return envList.toTypedArray()
    }

    private fun createConfigJson(
        prootConfig: ProotConfig,
        userConfig: UserAccountConfig,
        rootfsDir: File,
        forceDisableSeccomp: Boolean,
        customCommand: String?
    ): String {
        paths.ensureBaseDirectories()
        val cfg = prootConfig.validated()
        val effectiveUser = userConfig.effectiveUser()
        val homeDir = userConfig.effectiveHomeDir()
        val shell = userConfig.shellPath.ifBlank { cfg.defaultShell }
        val dns = prootConfig.dnsServers.firstOrNull().orEmpty()

        val executableLoader = paths.prepareExecutableLoader()
        val loaderPath = when {
            executableLoader != null && executableLoader.exists() -> executableLoader.absolutePath
            paths.prootLoaderBinary.exists() -> paths.prootLoaderBinary.absolutePath
            else -> null
        }

        val root = JSONObject().apply {
            put("proot_binary", paths.prootBinary.absolutePath)
            put("rootfs_dir", rootfsDir.absolutePath)
            put("working_directory", cfg.workingDirectory)
            put("effective_user", effectiveUser)
            put("effective_home_dir", homeDir)
            put("shell_path", shell)
            put("link2symlink", cfg.link2Symlinks)
            put("kill_on_exit", forceDisableSeccomp || !cfg.useSeccomp)
            put("kernel_release", cfg.kernelRelease)
            put("mount_proc_sys_dev", cfg.mountProcSysDev)
            put("mount_sdcard", cfg.mountSdcard)
            put("shm_dir", paths.shmDir.absolutePath)
            put("shared_storage_dir", if (paths.sharedStorageDir.exists()) paths.sharedStorageDir.absolutePath else JSONObject.NULL)
            put("tmp_dir", paths.tmpDir.absolutePath)
            put("native_libs_dir", paths.nativeLibsDir.absolutePath)
            put("busybox_binary", if (paths.busyboxBinary.exists()) paths.busyboxBinary.absolutePath else JSONObject.NULL)
            put("loader_binary", loaderPath ?: JSONObject.NULL)
            put("hostname", prootConfig.hostname)
            put("dns_server", dns)
            put("custom_command", customCommand ?: JSONObject.NULL)
            put("extra_binds", JSONArray())
            put("extra_env", JSONArray())
        }
        return root.toString()
    }

    private fun fallbackBuildLaunchCommand(
        prootConfig: ProotConfig,
        userConfig: UserAccountConfig,
        rootfsDir: File,
        forceDisableSeccomp: Boolean,
        customCommand: String?
    ): List<String> {
        val cfg = prootConfig.validated()
        val effectiveUser = userConfig.effectiveUser()
        val homeDir = userConfig.effectiveHomeDir()
        val shell = userConfig.shellPath.ifBlank { cfg.defaultShell }
        val workDir = if (cfg.workingDirectory == "/root" && effectiveUser != "root") {
            homeDir
        } else {
            cfg.workingDirectory
        }

        val rootfsTmpDir = File(rootfsDir, "tmp").apply {
            mkdirs()
            runCatching {
                setReadable(true, false)
                setWritable(true, false)
                setExecutable(true, false)
            }
        }

        val cmd = mutableListOf<String>()
        cmd += paths.prootBinary.absolutePath

        cmd += listOf("-r", rootfsDir.absolutePath)
        cmd += listOf("-w", workDir)
        cmd += listOf("-0")

        if (cfg.link2Symlinks) {
            cmd += "--link2symlink"
        }

        if (forceDisableSeccomp || !cfg.useSeccomp) {
            cmd += "--kill-on-exit"
        }

        cmd += listOf("-k", cfg.kernelRelease)

        if (cfg.mountProcSysDev) {
            File(rootfsDir, "proc").mkdirs()
            File(rootfsDir, "sys").mkdirs()
            cmd += listOf("-b", "/dev")
            cmd += listOf("-b", "/proc")
            cmd += listOf("-b", "/sys")
            cmd += listOf("-b", "${paths.shmDir.absolutePath}:/dev/shm")

            val zoozProcDir = File(rootfsDir, "etc/zooz_proc")
            val uuidFile = File(zoozProcDir, "uuid")
            val bootIdFile = File(zoozProcDir, "boot_id")
            if (uuidFile.exists()) {
                cmd += listOf("-b", "${uuidFile.absolutePath}:/proc/sys/kernel/random/uuid")
            }
            if (bootIdFile.exists()) {
                cmd += listOf("-b", "${bootIdFile.absolutePath}:/proc/sys/kernel/random/boot_id")
            }
        }

        if (cfg.mountSdcard && paths.sharedStorageDir.exists()) {
            cmd += listOf("-b", "${paths.sharedStorageDir.absolutePath}:/mnt/sdcard")
            cmd += listOf("-b", "${paths.sharedStorageDir.absolutePath}:/sdcard")
        }

        if (rootfsTmpDir.exists()) {
            cmd += listOf("-b", "${rootfsTmpDir.absolutePath}:/tmp")
        }

        val hasBash = File(rootfsDir, "bin/bash").exists() || File(rootfsDir, "usr/bin/bash").exists()
        val (shellPath, shellArg) = if (hasBash) {
            Pair("/bin/bash", "--login")
        } else {
            Pair("/bin/sh", "-l")
        }

        val rootfsShCandidates = listOf(
            File(rootfsDir, "bin/sh"),
            File(rootfsDir, "usr/bin/sh"),
            File(rootfsDir, "bin/busybox"),
            File(rootfsDir, "usr/bin/busybox"),
            File(rootfsDir, "bin/bash"),
            File(rootfsDir, "usr/bin/bash")
        )
        rootfsShCandidates.forEach { candidate ->
            if (candidate.exists()) {
                candidate.setReadable(true, false)
                candidate.setExecutable(true, false)
            }
        }

        if (!customCommand.isNullOrBlank()) {
            cmd += listOf("/bin/sh", "-c", customCommand)
        } else if (effectiveUser != "root") {
            val innerShellCmd = "cd ${ShellEscaper.singleQuote(workDir)} 2>/dev/null || cd /; exec ${ShellEscaper.singleQuote(shell)} -l"
            val suCmd = "if command -v su >/dev/null 2>&1; then " +
                "exec su - ${ShellEscaper.singleQuote(effectiveUser)} -c ${ShellEscaper.singleQuote(innerShellCmd)}; " +
                "else cd ${ShellEscaper.singleQuote(workDir)} 2>/dev/null || cd /; exec ${ShellEscaper.singleQuote(shell)} -l; fi"
            cmd += listOf("/bin/sh", "-c", suCmd)
        } else {
            val resolvedShellPath = if (hasBash && File(rootfsDir, "bin/bash").exists()) {
                "/bin/bash"
            } else if (hasBash && File(rootfsDir, "usr/bin/bash").exists()) {
                "/usr/bin/bash"
            } else if (File(rootfsDir, "bin/sh").exists()) {
                "/bin/sh"
            } else if (File(rootfsDir, "usr/bin/sh").exists()) {
                "/usr/bin/sh"
            } else if (File(rootfsDir, "bin/busybox").exists()) {
                "/bin/busybox"
            } else if (File(rootfsDir, "usr/bin/busybox").exists()) {
                "/usr/bin/busybox"
            } else if (paths.busyboxBinary.exists()) {
                val hostBusybox = paths.busyboxBinary.absolutePath
                cmd += listOf("-b", "$hostBusybox:/tmp/busybox_host")
                "/tmp/busybox_host"
            } else {
                shellPath
            }

            if (resolvedShellPath.endsWith("busybox") || resolvedShellPath.endsWith("busybox_host")) {
                cmd += listOf(resolvedShellPath, "sh")
            } else {
                cmd += listOf(resolvedShellPath, shellArg)
            }
        }

        return cmd
    }

    private fun fallbackBuildEnvironment(
        prootConfig: ProotConfig,
        userConfig: UserAccountConfig,
        forceDisableSeccomp: Boolean
    ): Array<String> {
        val homeDir = userConfig.effectiveHomeDir()
        val effectiveUser = userConfig.effectiveUser()
        val dns = prootConfig.dnsServers.firstOrNull().orEmpty()
        val cfg = prootConfig.validated()

        val hasBash = File(paths.rootfsDir, "bin/bash").exists() || File(paths.rootfsDir, "usr/bin/bash").exists()
        val shellPath = if (hasBash) "/bin/bash" else "/bin/sh"

        val env = mutableListOf(
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:/system/bin",
            "PYTHONPATH=/etc/zooz_py",
            "HOME=$homeDir",
            "TERM=xterm-256color",
            "SHELL=$shellPath",
            "USER=$effectiveUser",
            "LANG=C.UTF-8",
            "HOSTNAME=${prootConfig.hostname}",
            "DNS_SERVER=$dns",
            "PROOT_TMP_DIR=${paths.tmpDir.absolutePath}",
            "LD_LIBRARY_PATH=${paths.nativeLibsDir.absolutePath}",
            "PULSE_SERVER=127.0.0.1:4714",
            "PS1=\\u@\\h:\\w\\$ ",
            "ENV=/etc/profile"
        )

        val executableLoader = paths.prepareExecutableLoader()
        val loaderPath = when {
            executableLoader != null && executableLoader.exists() -> executableLoader.absolutePath
            paths.prootLoaderBinary.exists() -> paths.prootLoaderBinary.absolutePath
            else -> null
        }
        if (loaderPath != null) {
            env += "PROOT_LOADER=$loaderPath"
        }

        if (forceDisableSeccomp || !cfg.useSeccomp) {
            env += "PROOT_NO_SECCOMP=1"
        }

        return env.toTypedArray()
    }

    fun repairRootfsPermissions(rootfsDir: File) {
        if (!rootfsDir.exists() || !rootfsDir.isDirectory) return

        RootfsInitializer.ensureProotAptCompatibility(rootfsDir)
        RootfsInitializer.ensureBasicTerminalCommands(rootfsDir)

        val binaryDirs = listOf("bin", "sbin", "usr/bin", "usr/sbin", "usr/local/bin", "usr/local/sbin")
        val linkerDirs = listOf(
            "lib", "lib64",
            "lib/aarch64-linux-gnu", "lib/arm-linux-gnueabihf",
            "lib/x86_64-linux-gnu", "lib/i386-linux-gnu",
            "usr/lib", "usr/lib64",
            "usr/lib/aarch64-linux-gnu", "usr/lib/arm-linux-gnueabihf",
            "usr/lib/x86_64-linux-gnu"
        )

        binaryDirs.forEach { rel ->
            val dir = File(rootfsDir, rel)
            if (dir.exists() && dir.isDirectory) {
                dir.walkTopDown().forEach { file ->
                    runCatching {
                        file.setReadable(true, false)
                        file.setExecutable(true, false)
                    }
                }
            }
        }

        linkerDirs.forEach { rel ->
            val dir = File(rootfsDir, rel)
            if (dir.exists() && dir.isDirectory) {
                dir.walkTopDown().forEach { file ->
                    if (file.name.startsWith("ld-") || file.name.contains(".so")) {
                        runCatching {
                            file.setReadable(true, false)
                            file.setExecutable(true, false)
                        }
                    }
                }
            }
        }

        ensureAptAndDnsConfig(rootfsDir)
    }

    private fun ensureAptAndDnsConfig(rootfsDir: File) {
        val etcDir = File(rootfsDir, "etc")
        if (!etcDir.exists()) return

        runCatching {
            val resolvConf = File(etcDir, "resolv.conf")
            if (java.nio.file.Files.isSymbolicLink(resolvConf.toPath()) || !resolvConf.exists() || resolvConf.length() == 0L) {
                java.nio.file.Files.deleteIfExists(resolvConf.toPath())
                resolvConf.writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\nnameserver 8.8.4.4\nnameserver 9.9.9.9\n")
                resolvConf.setReadable(true, false)
            }
        }

        runCatching {
            val zoozProcDir = File(etcDir, "zooz_proc").apply { mkdirs() }
            val uuidFile = File(zoozProcDir, "uuid")
            if (!uuidFile.exists()) {
                uuidFile.writeText("550e8400-e29b-41d4-a716-446655440000\n")
                uuidFile.setReadable(true, false)
            }
            val bootIdFile = File(zoozProcDir, "boot_id")
            if (!bootIdFile.exists()) {
                bootIdFile.writeText("6ba7b810-9dad-11d1-80b4-00c04fd430c8\n")
                bootIdFile.setReadable(true, false)
            }
        }

        runCatching {
            val zoozPyDir = File(etcDir, "zooz_py").apply { mkdirs() }
            val siteCustomize = File(zoozPyDir, "sitecustomize.py")
            if (!siteCustomize.exists() || !siteCustomize.readText().contains("_USE_POSIX_SPAWN")) {
                siteCustomize.writeText("import subprocess\nsubprocess._USE_POSIX_SPAWN = False\n")
                siteCustomize.setReadable(true, false)
            }
        }

        runCatching {
            val aptConfDir = File(etcDir, "apt/apt.conf.d").apply { mkdirs() }
            val noSandboxFile = File(aptConfDir, "99no-sandbox")
            if (!noSandboxFile.exists() || !noSandboxFile.readText().contains("APT::Sandbox::User")) {
                noSandboxFile.writeText("APT::Sandbox::User \"root\";\nAcquire::AllowUnauthenticated \"true\";\n")
                noSandboxFile.setReadable(true, false)
            }
        }

        listOf("tmp", "var/tmp", "var/lib/apt/lists/partial", "var/log/apt").forEach { rel ->
            File(rootfsDir, rel).apply {
                if (!exists()) mkdirs()
                runCatching {
                    setReadable(true, false)
                    setWritable(true, false)
                    setExecutable(true, false)
                }
            }
        }
    }
}
