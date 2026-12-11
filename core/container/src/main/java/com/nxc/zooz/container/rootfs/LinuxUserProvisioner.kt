package com.nxc.zooz.container.rootfs

import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.core.result.AppResult
import com.nxc.zooz.core.shell.ShellEscaper
import java.io.File

class LinuxUserProvisioner {

    fun provision(
        rootfsDir: File,
        userConfig: UserAccountConfig
    ): AppResult<Unit> {
        if (!rootfsDir.exists() || !rootfsDir.isDirectory) {
            return AppResult.Error("Direktori rootfs tidak ditemukan untuk provisi akun.")
        }

        val cleanUser = userConfig.username.trim().ifEmpty { "zooz" }
        if (!userConfig.loginAsRoot && !ShellEscaper.isValidLinuxUsername(cleanUser)) {
            return AppResult.Error("Nama pengguna Linux tidak valid: $cleanUser")
        }

        return runCatching {
            val etcDir = File(rootfsDir, "etc").apply { mkdirs() }
            val passwdFile = File(etcDir, "passwd")
            val groupFile = File(etcDir, "group")
            val sudoersD = File(etcDir, "sudoers.d")

            if (!passwdFile.exists()) {
                passwdFile.writeText(
                    "root:x:0:0:root:/root:/bin/sh\n" +
                        "nobody:x:65534:65534:nobody:/:/usr/sbin/nologin\n"
                )
            }

            if (!groupFile.exists()) {
                groupFile.writeText(
                    "root:x:0:root\n" +
                        "sudo:x:27:root\n" +
                        "wheel:x:10:root\n" +
                        "inet:x:3003:root,zooz,_apt\n" +
                        "nogroup:x:65534:nobody\n"
                )
            } else {
                var groupText = groupFile.readText()
                if (!groupText.contains("inet:")) {
                    if (!groupText.endsWith("\n")) groupText += "\n"
                    groupText += "inet:x:3003:root,zooz,_apt\n"
                    groupFile.writeText(groupText)
                }
            }

            if (!userConfig.loginAsRoot || userConfig.createSudoUser) {
                val homeDir = File(rootfsDir, "home/$cleanUser").apply { mkdirs() }
                val shell = userConfig.shellPath.ifBlank { "/bin/sh" }
                val uid = 1000
                val gid = 1000

                var passwdText = passwdFile.readText()
                val entryLine = "$cleanUser:x:$uid:$gid:$cleanUser:/home/$cleanUser:$shell"
                if (!passwdText.lines().any { it.startsWith("$cleanUser:") }) {
                    if (!passwdText.endsWith("\n")) passwdText += "\n"
                    passwdText += "$entryLine\n"
                    passwdFile.writeText(passwdText)
                }

                var groupText = groupFile.readText()
                val userGroupLine = "$cleanUser:x:$gid:$cleanUser"
                if (!groupText.lines().any { it.startsWith("$cleanUser:") }) {
                    if (!groupText.endsWith("\n")) groupText += "\n"
                    groupText += "$userGroupLine\n"
                }

                groupText = groupText.lines().map { line ->
                    if ((line.startsWith("sudo:") || line.startsWith("wheel:")) &&
                        !line.split(":").lastOrNull().orEmpty().split(",").contains(cleanUser)
                    ) {
                        val trimmed = line.trimEnd(':')
                        if (trimmed.endsWith(":")) "$trimmed$cleanUser" else "$trimmed,$cleanUser"
                    } else {
                        line
                    }
                }.joinToString("\n") + "\n"
                groupFile.writeText(groupText)

                if (userConfig.createSudoUser && File(etcDir, "sudoers").exists() || userConfig.createSudoUser) {
                    sudoersD.mkdirs()
                    File(sudoersD, "zooz-$cleanUser").writeText(
                        "$cleanUser ALL=(ALL) NOPASSWD:ALL\n"
                    )
                }

                homeDir.setReadable(true, false)
                homeDir.setWritable(true, false)
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { ex ->
                AppResult.Error(
                    message = "Gagal melakukan provisi akun Linux: ${ex.message ?: "kesalahan tidak diketahui"}",
                    cause = ex
                )
            }
        )
    }
}
