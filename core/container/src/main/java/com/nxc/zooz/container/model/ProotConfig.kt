package com.nxc.zooz.container.model

data class ProotConfig(
    val hostname: String = "zooz-linux",
    val dnsServers: List<String> = listOf("1.1.1.1", "8.8.8.8"),
    val mountSdcard: Boolean = true,
    val mountProcSysDev: Boolean = true,
    val link2Symlinks: Boolean = true,
    val useSeccomp: Boolean = true,
    val kernelRelease: String = "6.1.0-zooz-proot",
    val defaultShell: String = "/bin/sh",
    val workingDirectory: String = "/root"
) {
    fun validated(): ProotConfig {
        val cleanHost = hostname.trim().ifEmpty { "zooz-linux" }
        val cleanDns = dnsServers.map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("1.1.1.1") }
        val cleanShell = defaultShell.trim().ifEmpty { "/bin/sh" }
        val cleanWorkDir = workingDirectory.trim().ifEmpty { "/" }
        return copy(
            hostname = cleanHost,
            dnsServers = cleanDns,
            defaultShell = cleanShell,
            workingDirectory = cleanWorkDir
        )
    }
}
