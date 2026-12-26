package com.nxc.zooz.container.rootfs

import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.core.result.AppResult
import com.nxc.zooz.core.shell.ShellEscaper
import java.io.File

class ShellProfileInjector {

    fun inject(
        rootfsDir: File,
        prootConfig: ProotConfig,
        userConfig: UserAccountConfig
    ): AppResult<Unit> {
        if (!rootfsDir.exists() || !rootfsDir.isDirectory) {
            return AppResult.Error("Direktori rootfs tidak ditemukan untuk injeksi profil shell.")
        }

        return runCatching {
            val cleanHost = prootConfig.hostname.trim().ifEmpty { "zooz-linux" }
            val homeRel = userConfig.effectiveHomeDir().removePrefix("/")
            val targetHome = File(rootfsDir, homeRel).apply { mkdirs() }

            val snippet = buildString {
                appendLine("# >>> ZOOZ SHELL PROFILE >>>")
                appendLine("export TERM=xterm-256color")
                appendLine("export LANG=C.UTF-8")
                appendLine("export HOSTNAME=${ShellEscaper.singleQuote(cleanHost)}")
                appendLine("export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:\$PATH")
                appendLine("alias ll='ls -la --color=auto' 2>/dev/null || alias ll='ls -la'")
                appendLine("# <<< ZOOZ SHELL PROFILE <<<")
            }

            listOf(".profile", ".bashrc").forEach { rcName ->
                val rcFile = File(targetHome, rcName)
                val existing = if (rcFile.exists()) rcFile.readText() else ""
                if (!existing.contains("# >>> ZOOZ SHELL PROFILE >>>")) {
                    val separator = if (existing.isEmpty() || existing.endsWith("\n")) "" else "\n"
                    rcFile.writeText(existing + separator + snippet)
                }
            }

            val etcDir = File(rootfsDir, "etc").apply { mkdirs() }
            val etcProfile = File(etcDir, "profile")
            val etcExisting = if (etcProfile.exists()) etcProfile.readText() else ""
            if (!etcExisting.contains("# >>> ZOOZ SHELL PROFILE >>>")) {
                val etcSnippet = buildString {
                    appendLine("# >>> ZOOZ SHELL PROFILE >>>")
                    appendLine("export PS1='\\u@\\h:\\w\\$ '")
                    appendLine("export TERM=xterm-256color")
                    appendLine("export LANG=C.UTF-8")
                    appendLine("export HOSTNAME=${ShellEscaper.singleQuote(cleanHost)}")
                    appendLine("export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:\$PATH")
                    appendLine("# <<< ZOOZ SHELL PROFILE >>>")
                }
                val separator = if (etcExisting.isEmpty() || etcExisting.endsWith("\n")) "" else "\n"
                etcProfile.writeText(etcExisting + separator + etcSnippet)
            }

            // Tulis /etc/profile.d/zooz-path.sh agar PATH lengkap dimuat oleh SEMUA user,
            // termasuk user baru dan shell non-login, tanpa perlu konfigurasi manual
            val profileDDir = File(etcDir, "profile.d").apply { mkdirs() }
            val zoozPathScript = File(profileDDir, "zooz-path.sh")
            val zoozPathContent = buildString {
                appendLine("#!/bin/sh")
                appendLine("# Ditulis otomatis oleh ZOOZ — jangan diedit manual")
                appendLine("export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin\${PATH:+:\$PATH}")
                appendLine("export TERM=\${TERM:-xterm-256color}")
                appendLine("export LANG=\${LANG:-C.UTF-8}")
            }
            if (!zoozPathScript.exists() || !zoozPathScript.readText().contains("ZOOZ")) {
                zoozPathScript.writeText(zoozPathContent)
                zoozPathScript.setReadable(true, false)
                zoozPathScript.setExecutable(true, false)
            }

            // Pastikan /etc/profile membaca profile.d jika belum ada mekanismenya
            val etcProfileAfter = File(etcDir, "profile")
            val etcProfileText = etcProfileAfter.readText()
            val profileDLoader = "for f in /etc/profile.d/*.sh; do [ -r \"\$f\" ] && . \"\$f\"; done"
            if (!etcProfileText.contains("profile.d")) {
                val separator2 = if (etcProfileText.endsWith("\n")) "" else "\n"
                etcProfileAfter.appendText("$separator2$profileDLoader\n")
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { ex ->
                AppResult.Error(
                    message = "Gagal menginjeksi profil shell: ${ex.message ?: "kesalahan tidak diketahui"}",
                    cause = ex
                )
            }
        )
    }
}
