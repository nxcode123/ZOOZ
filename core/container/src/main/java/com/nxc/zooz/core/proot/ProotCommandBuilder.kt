package com.nxc.zooz.core.proot

import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.container.rootfs.RootfsInitializer
import com.nxc.zooz.core.fs.ZoozPaths
import com.nxc.zooz.core.shell.ShellEscaper
import java.io.File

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
        val cfg = prootConfig.validated()
        val effectiveUser = userConfig.effectiveUser()
        val homeDir = userConfig.effectiveHomeDir()
        val shell = userConfig.shellPath.ifBlank { cfg.defaultShell }
        val workDir = if (cfg.workingDirectory == "/root" && effectiveUser != "root") {
            homeDir
        } else {
            cfg.workingDirectory
        }

        paths.ensureBaseDirectories()
        repairRootfsPermissions(rootfsDir)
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
        // Ensure execute bits are set on all candidates and their targets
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

    fun buildEnvironment(
        prootConfig: ProotConfig,
        userConfig: UserAccountConfig,
        forceDisableSeccomp: Boolean = false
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

        // Perbaiki /etc/resolv.conf jika mati atau berupa symlink rusak
        runCatching {
            val resolvConf = File(etcDir, "resolv.conf")
            if (java.nio.file.Files.isSymbolicLink(resolvConf.toPath()) || !resolvConf.exists() || resolvConf.length() == 0L) {
                java.nio.file.Files.deleteIfExists(resolvConf.toPath())
                resolvConf.writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\nnameserver 8.8.4.4\nnameserver 9.9.9.9\n")
                resolvConf.setReadable(true, false)
            }
        }

        // Perbaiki /etc/zooz_proc/uuid dan /etc/zooz_proc/boot_id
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

        // Perbaiki /etc/zooz_py/sitecustomize.py agar subprocess Python menggunakan fork + execve stabil di PRoot
        runCatching {
            val zoozPyDir = File(etcDir, "zooz_py").apply { mkdirs() }
            val siteCustomize = File(zoozPyDir, "sitecustomize.py")
            if (!siteCustomize.exists() || !siteCustomize.readText().contains("_USE_POSIX_SPAWN")) {
                siteCustomize.writeText("import subprocess\nsubprocess._USE_POSIX_SPAWN = False\n")
                siteCustomize.setReadable(true, false)
            }
        }

        // Perbaiki /etc/apt/apt.conf.d/99no-sandbox agar 'apt update' berjalan tanpa drop ke user _apt yang gagal di PRoot
        runCatching {
            val aptConfDir = File(etcDir, "apt/apt.conf.d").apply { mkdirs() }
            val noSandboxFile = File(aptConfDir, "99no-sandbox")
            if (!noSandboxFile.exists() || !noSandboxFile.readText().contains("APT::Sandbox::User")) {
                noSandboxFile.writeText("APT::Sandbox::User \"root\";\nAcquire::AllowUnauthenticated \"true\";\n")
                noSandboxFile.setReadable(true, false)
            }
        }

        // Pastikan direktori tempat apt menulis paket & lisensi dapat diakses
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