package com.nxc.zooz.container.rootfs

import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.core.result.AppResult
import java.io.File
import java.nio.file.Files

class RootfsInitializer {

    private val binaryDirs = listOf(
        "bin",
        "sbin",
        "usr/bin",
        "usr/sbin",
        "usr/local/bin",
        "usr/local/sbin"
    )

    private val linkerDirs = listOf(
        "lib",
        "lib64",
        "lib/aarch64-linux-gnu",
        "lib/arm-linux-gnueabihf",
        "lib/x86_64-linux-gnu",
        "lib/i386-linux-gnu",
        "usr/lib",
        "usr/lib64",
        "usr/lib/aarch64-linux-gnu",
        "usr/lib/arm-linux-gnueabihf",
        "usr/lib/x86_64-linux-gnu"
    )

    fun initialize(
        rootfsDir: File,
        prootConfig: ProotConfig
    ): AppResult<Unit> {
        if (!rootfsDir.exists() || !rootfsDir.isDirectory) {
            return AppResult.Error("Direktori rootfs tidak ditemukan: ${rootfsDir.absolutePath}")
        }

        return runCatching {
            val dirs = listOf(
                "dev",
                "proc",
                "sys",
                "tmp",
                "var/tmp",
                "run",
                "root",
                "home",
                "mnt/sdcard",
                "etc"
            )
            dirs.forEach { rel ->
                val dir = File(rootfsDir, rel)
                if (!dir.exists()) {
                    dir.mkdirs()
                }
            }

            // Pastikan /tmp dan /var/tmp dapat diakses & ditulis
            listOf("tmp", "var/tmp").forEach { rel ->
                File(rootfsDir, rel).apply {
                    setReadable(true, false)
                    setWritable(true, false)
                    setExecutable(true, false)
                }
            }

            // Pastikan binary shell & utilitas inti dapat dieksekusi
            binaryDirs.forEach { rel ->
                val dir = File(rootfsDir, rel)
                if (dir.exists() && dir.isDirectory) {
                    ensureExecutablesInDir(dir, recursive = (rel == "usr/local/bin" || rel == "usr/local/sbin"), rootfsDir = rootfsDir)
                }
            }

            // Pastikan utilitas esensial (seperti rm, cp, mv, sh) ada dan dapat dieksekusi
            ensureEssentialBinaries(rootfsDir)

            // Pastikan dynamic linker (ld-linux / ld-musl) dan shared object inti dapat dibaca & dieksekusi
            linkerDirs.forEach { rel ->
                val dir = File(rootfsDir, rel)
                if (dir.exists() && dir.isDirectory) {
                    dir.walkTopDown()
                        .filter { it.isFile }
                        .filter { it.name.startsWith("ld-") || it.name.contains(".so") }
                        .forEach { file ->
                            file.setReadable(true, false)
                            file.setExecutable(true, false)
                        }
                }
            }

            // Tulis /etc/hostname
            val host = prootConfig.hostname.trim().ifEmpty { "zooz-linux" }
            File(rootfsDir, "etc/hostname").writeText("$host\n")

            // Tulis /etc/hosts
            File(rootfsDir, "etc/hosts").writeText(
                "127.0.0.1 localhost $host\n" +
                    "::1 localhost ip6-localhost ip6-loopback\n"
            )

            // Pastikan kompatibilitas APT & PRoot (machine-id, policy-rc.d, apt.conf.d hook)
            ensureProotAptCompatibility(rootfsDir)
            ensureBasicTerminalCommands(rootfsDir)

            // Tulis /etc/resolv.conf (Hapus symlink jika ada agar tidak mengarah ke stub resolver systemd yang mati di PRoot)
            val resolvConf = File(rootfsDir, "etc/resolv.conf")
            runCatching {
                if (Files.isSymbolicLink(resolvConf.toPath()) || resolvConf.exists()) {
                    Files.deleteIfExists(resolvConf.toPath())
                }
            }
            val dnsLines = prootConfig.dnsServers
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty { listOf("1.1.1.1", "8.8.8.8", "8.8.4.4", "9.9.9.9") }
                .joinToString("\n") { "nameserver $it" }
            resolvConf.writeText("$dnsLines\n")
            resolvConf.setReadable(true, false)

            // Buat /etc/zooz_proc/uuid dan /etc/zooz_proc/boot_id untuk menghindari error /proc/sys/kernel/random/
            val zoozProcDir = File(rootfsDir, "etc/zooz_proc").apply { mkdirs() }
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

            // Buat /etc/zooz_py/sitecustomize.py untuk menonaktifkan posix_spawn di subprocess Python
            val zoozPyDir = File(rootfsDir, "etc/zooz_py").apply { mkdirs() }
            val siteCustomize = File(zoozPyDir, "sitecustomize.py")
            if (!siteCustomize.exists()) {
                siteCustomize.writeText(
                    "import subprocess\nsubprocess._USE_POSIX_SPAWN = False\n"
                )
                siteCustomize.setReadable(true, false)
            }

            // Buat konfigurasi APT agar tidak mengganti user ke _apt saat 'apt update'
            // Di lingkungan PRoot Android, perubahan UID/GID _apt ditolak oleh sandbox, menyebabkan error 'apt update'
            val aptConfDir = File(rootfsDir, "etc/apt/apt.conf.d").apply { mkdirs() }
            val noSandboxFile = File(aptConfDir, "99no-sandbox")
            noSandboxFile.writeText(
                "APT::Sandbox::User \"root\";\n" +
                    "Acquire::AllowUnauthenticated \"true\";\n"
            )
            noSandboxFile.setReadable(true, false)

            // Pastikan direktori apt & dpkg ada dan dapat ditulis
            listOf("var/lib/apt/lists/partial", "var/log/apt", "var/lib/dpkg").forEach { rel ->
                File(rootfsDir, rel).apply {
                    mkdirs()
                    setReadable(true, false)
                    setWritable(true, false)
                }
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { ex ->
                AppResult.Error(
                    message = "Gagal menginisialisasi rootfs: ${ex.message ?: "kesalahan tidak diketahui"}",
                    cause = ex
                )
            }
        )
    }

    private fun ensureExecutablesInDir(dir: File, recursive: Boolean, rootfsDir: File) {
        dir.listFiles()?.forEach { child ->
            val path = child.toPath()
            if (Files.isSymbolicLink(path)) {
                child.setReadable(true, false)
                child.setExecutable(true, false)
                runCatching {
                    val realTarget = Files.readSymbolicLink(path)
                    val targetFile = if (realTarget.isAbsolute) {
                        val relStr = realTarget.toString()
                        val absoluteTarget = File(relStr)
                        if (absoluteTarget.exists()) absoluteTarget else File(rootfsDir, relStr.removePrefix("/"))
                    } else {
                        File(child.parentFile, realTarget.toString()).canonicalFile
                    }
                    if (targetFile.exists() && targetFile.isFile) {
                        targetFile.setReadable(true, false)
                        targetFile.setExecutable(true, false)
                    }
                }
            } else if (child.isFile) {
                child.setReadable(true, false)
                child.setExecutable(true, false)
            } else if (recursive && child.isDirectory && !Files.isSymbolicLink(path)) {
                ensureExecutablesInDir(child, recursive = true, rootfsDir = rootfsDir)
            }
        }
    }

    private fun ensureEssentialBinaries(rootfsDir: File) {
        val binDir = File(rootfsDir, "bin").apply { mkdirs() }
        val usrBinDir = File(rootfsDir, "usr/bin").apply { mkdirs() }

        val coreutilsFile = listOf(
            File(rootfsDir, "usr/bin/coreutils"),
            File(rootfsDir, "bin/coreutils"),
            File(rootfsDir, "usr/lib/cargo/bin/coreutils")
        ).firstOrNull { it.exists() && it.isFile }

        val essentialCommands = listOf(
            "rm", "cp", "mv", "ln", "chmod", "chown", "mkdir", "rmdir", "cat",
            "echo", "true", "false", "sleep", "touch", "grep", "sed", "awk", "find", "sh"
        )

        essentialCommands.forEach { cmd ->
            val binPath = File(binDir, cmd)
            val usrBinPath = File(usrBinDir, cmd)

            val existsInBin = binPath.exists() || Files.isSymbolicLink(binPath.toPath())
            val existsInUsrBin = usrBinPath.exists() || Files.isSymbolicLink(usrBinPath.toPath())

            if (!existsInBin && !existsInUsrBin) {
                if (coreutilsFile != null) {
                    runCatching {
                        val targetRel = java.nio.file.Paths.get(if (coreutilsFile.absolutePath.contains("usr/bin")) "../usr/bin/coreutils" else "../../bin/coreutils")
                        Files.createSymbolicLink(binPath.toPath(), targetRel)
                    }
                }
            }
        }
    }

    fun ensureProotAptCompatibility(rootfsDir: File) {
        if (!rootfsDir.exists() || !rootfsDir.isDirectory) return

        runCatching {
            val etcDir = File(rootfsDir, "etc")
            if (etcDir.exists()) {
                val machineIdFile = File(etcDir, "machine-id")
                if (!machineIdFile.exists() || machineIdFile.length() == 0L) {
                    val newId = java.util.UUID.randomUUID().toString().replace("-", "") + "\n"
                    machineIdFile.writeText(newId)
                    machineIdFile.setReadable(true, false)
                }

                // Salin/tulis juga ke var/lib/dbus/machine-id jika foldernya ada
                val dbusDir = File(rootfsDir, "var/lib/dbus")
                if (dbusDir.exists() || File(rootfsDir, "var/lib").exists()) {
                    dbusDir.mkdirs()
                    val dbusMachineId = File(dbusDir, "machine-id")
                    if (!dbusMachineId.exists() || dbusMachineId.length() == 0L) {
                        if (machineIdFile.exists() && machineIdFile.length() > 0L) {
                            machineIdFile.copyTo(dbusMachineId, overwrite = true)
                        } else {
                            val newId = java.util.UUID.randomUUID().toString().replace("-", "") + "\n"
                            dbusMachineId.writeText(newId)
                        }
                        dbusMachineId.setReadable(true, false)
                    }
                }
            }

            // Buat usr/sbin/policy-rc.d
            val sbinDir = File(rootfsDir, "usr/sbin").apply { mkdirs() }
            val policyRcD = File(sbinDir, "policy-rc.d")
            if (!policyRcD.exists() || policyRcD.length() == 0L) {
                policyRcD.writeText("#!/bin/sh\nexit 101\n")
                policyRcD.setReadable(true, false)
                policyRcD.setWritable(true, true)
                policyRcD.setExecutable(true, false)
            }

            // Tulis /etc/environment agar PATH tersedia untuk SEMUA proses (termasuk dpkg, non-login shell)
            val etcEnvFile = File(rootfsDir, "etc/environment")
            val etcEnvContent = "PATH=\"/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin\"\n"
            if (!etcEnvFile.exists() || !etcEnvFile.readText().contains("/usr/local/sbin")) {
                etcEnvFile.writeText(etcEnvContent)
                etcEnvFile.setReadable(true, false)
            }

            // Buat /usr/local/bin/zooz-dpkg-preinvoke
            val localBinDir = File(rootfsDir, "usr/local/bin").apply { mkdirs() }
            val preinvokeFile = File(localBinDir, "zooz-dpkg-preinvoke")
            val preinvokeContent = "#!/bin/sh\n" +
                "export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin\n" +
                "[ -s /etc/machine-id ] || printf '%s\\n' \"\$(cat /proc/sys/kernel/random/uuid | tr -d -)\" > /etc/machine-id 2>/dev/null || true\n" +
                "if [ -x /usr/bin/dpkg-divert ] && [ ! -d /run/systemd/system ]; then\n" +
                "  for bin in systemd-machine-id-setup systemctl systemd-sysusers systemd-tmpfiles; do\n" +
                "    if [ -e \"/usr/bin/\$bin\" ] && ! dpkg-divert --list \"/usr/bin/\$bin\" | grep -q zooz; then\n" +
                "      dpkg-divert --local --rename --divert \"/usr/bin/\$bin.zooz-distrib\" --add \"/usr/bin/\$bin\" >/dev/null 2>&1 || true\n" +
                "      printf '#!/bin/sh\\nexit 0\\n' > \"/usr/bin/\$bin\"\n" +
                "      chmod 755 \"/usr/bin/\$bin\"\n" +
                "    fi\n" +
                "  done\n" +
                "  if [ -e /usr/bin/journalctl ] && ! dpkg-divert --list /usr/bin/journalctl | grep -q zooz; then\n" +
                "    dpkg-divert --local --rename --divert /usr/bin/journalctl.zooz-distrib --add /usr/bin/journalctl >/dev/null 2>&1 || true\n" +
                "    printf '#!/bin/sh\\ncase \"\$*\" in *--update-catalog*) exit 0;; esac\\nexec /usr/bin/journalctl.zooz-distrib \"\$@\"\\n' > /usr/bin/journalctl\n" +
                "    chmod 755 /usr/bin/journalctl\n" +
                "  fi\n" +
                "  if [ -e /usr/bin/bwrap ] && ! dpkg-divert --list /usr/bin/bwrap | grep -q zooz; then\n" +
                "    dpkg-divert --local --rename --divert /usr/bin/bwrap.zooz-distrib --add /usr/bin/bwrap >/dev/null 2>&1 || true\n" +
                "    cat << 'EOF' > /usr/bin/bwrap\n" +
                "#!/bin/sh\n" +
                "while [ \$# -gt 0 ]; do\n" +
                "  case \"\$1\" in\n" +
                "    --unshare-*|--die-with-parent|--clearenv|--new-session|--share-net|--as-pid-1)\n" +
                "      shift ;;\n" +
                "    --chdir)\n" +
                "      cd \"\$2\" 2>/dev/null || true\n" +
                "      shift 2 ;;\n" +
                "    --setenv)\n" +
                "      export \"\$2=\$3\"\n" +
                "      shift 3 ;;\n" +
                "    --unsetenv)\n" +
                "      unset \"\$2\"\n" +
                "      shift 2 ;;\n" +
                "    --dev|--proc|--tmpfs|--dir|--remount-ro|--seccomp|--sync-fd|--info-fd|--json-status-fd|--userns|--userns2|--pidns|--uid|--gid|--hostname|--cap-add|--cap-drop|--disable-userns|--assert-userns-disabled)\n" +
                "      shift 2 ;;\n" +
                "    --bind|--bind-try|--dev-bind|--dev-bind-try|--ro-bind|--ro-bind-try|--symlink|--chmod|--file|--bind-data|--ro-bind-data)\n" +
                "      shift 3 ;;\n" +
                "    --)\n" +
                "      shift\n" +
                "      break ;;\n" +
                "    -*)\n" +
                "      shift ;;\n" +
                "    *)\n" +
                "      break ;;\n" +
                "  esac\n" +
                "done\n" +
                "exec \"\$@\"\n" +
                "EOF\n" +
                "    chmod 755 /usr/bin/bwrap\n" +
                "  fi\n" +
                "fi\n" +
                "if [ -f /var/lib/dpkg/info/systemd.postinst ]; then\n" +
                "  getent group messagebus >/dev/null 2>&1 || groupadd -r messagebus 2>/dev/null || true\n" +
                "  getent passwd messagebus >/dev/null 2>&1 || useradd -r -g messagebus -d /nonexistent -s /usr/sbin/nologin messagebus 2>/dev/null || true\n" +
                "fi\n" +
                "exit 0\n"

            if (!preinvokeFile.exists() || preinvokeFile.readText() != preinvokeContent) {
                preinvokeFile.writeText(preinvokeContent)
                preinvokeFile.setReadable(true, false)
                preinvokeFile.setWritable(true, true)
                preinvokeFile.setExecutable(true, false)
            }

            // Buat etc/apt/apt.conf.d/99zooz-proot (khusus distro berbasis Debian/Ubuntu yang memiliki etc/apt/apt.conf.d)
            val aptConfDir = File(rootfsDir, "etc/apt/apt.conf.d")
            val aptDir = File(rootfsDir, "etc/apt")
            if (aptDir.exists() || aptConfDir.exists()) {
                aptConfDir.mkdirs()
                val prootAptConf = File(aptConfDir, "99zooz-proot")
                val aptConfContent = "DPkg::Pre-Invoke { \"export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin || true\"; };\n" +
                    "DPkg::Pre-Invoke { \"/usr/local/bin/zooz-dpkg-preinvoke || true\"; };\n"

                if (!prootAptConf.exists() || prootAptConf.readText() != aptConfContent) {
                    prootAptConf.writeText(aptConfContent)
                    prootAptConf.setReadable(true, false)
                }
            }

            ensureBasicTerminalCommands(rootfsDir)
        }
    }

    fun ensureBasicTerminalCommands(rootfsDir: File) {
        if (!rootfsDir.exists() || !rootfsDir.isDirectory) return
        runCatching {
            val localBinDir = File(rootfsDir, "usr/local/bin")
            if (!localBinDir.exists()) {
                localBinDir.mkdirs()
            }
            localBinDir.setReadable(true, false)
            localBinDir.setExecutable(true, false)

            val clearFile = File(localBinDir, "clear")
            val clearContent = "#!/bin/sh\n" +
                "if [ -x /usr/bin/clear ]; then\n" +
                "    exec /usr/bin/clear \"$@\"\n" +
                "fi\n" +
                "if [ -x /bin/clear ]; then\n" +
                "    exec /bin/clear \"$@\"\n" +
                "fi\n" +
                "printf '\\033[2J\\033[3J\\033[H'\n"

            if (!clearFile.exists() || clearFile.readText() != clearContent) {
                clearFile.writeText(clearContent)
                clearFile.setReadable(true, false)
                clearFile.setExecutable(true, false)
            }

            val resetFile = File(localBinDir, "reset")
            val resetContent = "#!/bin/sh\n" +
                "if [ -x /usr/bin/reset ]; then\n" +
                "    exec /usr/bin/reset \"$@\"\n" +
                "fi\n" +
                "if [ -x /bin/reset ]; then\n" +
                "    exec /bin/reset \"$@\"\n" +
                "fi\n" +
                "printf '\\033c'\n"

            if (!resetFile.exists() || resetFile.readText() != resetContent) {
                resetFile.writeText(resetContent)
                resetFile.setReadable(true, false)
                resetFile.setExecutable(true, false)
            }
        }
    }

    companion object {
        fun ensureProotAptCompatibility(rootfsDir: File) {
            RootfsInitializer().ensureProotAptCompatibility(rootfsDir)
        }

        fun ensureBasicTerminalCommands(rootfsDir: File) {
            RootfsInitializer().ensureBasicTerminalCommands(rootfsDir)
        }
    }
}
