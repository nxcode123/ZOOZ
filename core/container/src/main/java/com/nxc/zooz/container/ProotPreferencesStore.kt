package com.nxc.zooz.container

import android.content.Context
import android.content.SharedPreferences
import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.container.repository.ConfigRepository
import com.nxc.zooz.core.fs.ZoozPaths
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class ProotPreferencesStore(
    private val context: Context,
    private val paths: ZoozPaths
) : ConfigRepository {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _prootConfig = MutableStateFlow(loadProotConfig())
    override val prootConfig: Flow<ProotConfig> = _prootConfig.asStateFlow()

    private val _userAccountConfig = MutableStateFlow(loadUserAccountConfig())
    override val userAccountConfig: Flow<UserAccountConfig> = _userAccountConfig.asStateFlow()

    override suspend fun getProotConfigOnce(): ProotConfig {
        val current = loadProotConfig()
        _prootConfig.value = current
        return current
    }

    override suspend fun getUserAccountConfigOnce(): UserAccountConfig {
        val current = loadUserAccountConfig()
        _userAccountConfig.value = current
        return current
    }

    override suspend fun updateProotConfig(config: ProotConfig) {
        val clean = config.validated()
        val dnsJoined = clean.dnsServers.joinToString(",")
        val defaultWorkDir = if (clean.workingDirectory == "/root" && !_userAccountConfig.value.loginAsRoot) {
            _userAccountConfig.value.effectiveHomeDir()
        } else {
            clean.workingDirectory
        }
        prefs.edit()
            .putString(KEY_HOSTNAME, clean.hostname)
            .putString(KEY_DNS_SERVERS, dnsJoined)
            .putBoolean(KEY_MOUNT_SDCARD, clean.mountSdcard)
            .putBoolean(KEY_MOUNT_PROC_SYS_DEV, clean.mountProcSysDev)
            .putBoolean(KEY_LINK2_SYMLINKS, clean.link2Symlinks)
            .putBoolean(KEY_USE_SECCOMP, clean.useSeccomp)
            .putString(KEY_KERNEL_RELEASE, clean.kernelRelease)
            .putString(KEY_DEFAULT_SHELL, clean.defaultShell)
            .putString(KEY_WORKING_DIR, defaultWorkDir)
            .apply()
        _prootConfig.value = clean.copy(workingDirectory = defaultWorkDir)
    }

    override suspend fun updateUserAccountConfig(config: UserAccountConfig) {
        val cleanUsername = config.username.trim().ifEmpty { "zooz" }
        val cleanShell = config.shellPath.trim().ifEmpty { "/bin/sh" }
        val clean = config.copy(
            username = cleanUsername,
            shellPath = cleanShell
        )
        prefs.edit()
            .putString(KEY_USERNAME, clean.username)
            .putBoolean(KEY_LOGIN_AS_ROOT, clean.loginAsRoot)
            .putBoolean(KEY_CREATE_SUDO_USER, clean.createSudoUser)
            .putString(KEY_SUDO_PASSWORD, clean.sudoPassword)
            .putString(KEY_USER_SHELL, clean.shellPath)
            .apply()
        _userAccountConfig.value = clean
    }

    private fun containerPrefs(containerId: String): SharedPreferences =
        context.getSharedPreferences("zooz_proot_prefs_$containerId", Context.MODE_PRIVATE)

    override suspend fun getProotConfigForContainer(containerId: String): ProotConfig {
        val sp = containerPrefs(containerId)
        if (!sp.contains("hostname")) return getProotConfigOnce()
        return ProotConfig(
            hostname = sp.getString("hostname", "zooz-linux") ?: "zooz-linux",
            dnsServers = (sp.getString("dns_servers", "1.1.1.1,8.8.8.8") ?: "1.1.1.1,8.8.8.8")
                .split(",").map { it.trim() }.filter { it.isNotEmpty() },
            mountSdcard = sp.getBoolean("mount_sdcard", true),
            mountProcSysDev = sp.getBoolean("mount_proc_sys_dev", true),
            link2Symlinks = sp.getBoolean("link2_symlinks", true),
            useSeccomp = sp.getBoolean("use_seccomp", true),
            kernelRelease = sp.getString("kernel_release", "6.1.0-zooz-proot") ?: "6.1.0-zooz-proot",
            defaultShell = sp.getString("default_shell", "/bin/sh") ?: "/bin/sh",
            workingDirectory = sp.getString("working_dir", "/root") ?: "/root"
        )
    }

    override suspend fun updateProotConfigForContainer(containerId: String, config: ProotConfig) {
        containerPrefs(containerId).edit().apply {
            putString("hostname", config.hostname)
            putString("dns_servers", config.dnsServers.joinToString(","))
            putBoolean("mount_sdcard", config.mountSdcard)
            putBoolean("mount_proc_sys_dev", config.mountProcSysDev)
            putBoolean("link2_symlinks", config.link2Symlinks)
            putBoolean("use_seccomp", config.useSeccomp)
            putString("kernel_release", config.kernelRelease)
            putString("default_shell", config.defaultShell)
            putString("working_dir", config.workingDirectory)
            apply()
        }
    }

    override suspend fun getUserAccountConfigForContainer(containerId: String): UserAccountConfig {
        val sp = containerPrefs(containerId)
        if (!sp.contains("username")) return getUserAccountConfigOnce()
        return UserAccountConfig(
            username = sp.getString("username", "zooz") ?: "zooz",
            loginAsRoot = sp.getBoolean("login_as_root", true),
            createSudoUser = sp.getBoolean("create_sudo_user", false),
            sudoPassword = sp.getString("sudo_password", "") ?: "",
            shellPath = sp.getString("user_shell", "/bin/sh") ?: "/bin/sh"
        )
    }

    override suspend fun updateUserAccountConfigForContainer(containerId: String, config: UserAccountConfig) {
        containerPrefs(containerId).edit().apply {
            putString("username", config.username)
            putBoolean("login_as_root", config.loginAsRoot)
            putBoolean("create_sudo_user", config.createSudoUser)
            putString("sudo_password", config.sudoPassword)
            putString("user_shell", config.shellPath)
            apply()
        }
    }

    private fun loadProotConfig(): ProotConfig {
        val default = ProotConfig()
        val hostname = prefs.getString(KEY_HOSTNAME, default.hostname) ?: default.hostname
        val dnsRaw = prefs.getString(KEY_DNS_SERVERS, default.dnsServers.joinToString(","))
            ?: default.dnsServers.joinToString(",")
        val dnsList = dnsRaw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { default.dnsServers }

        val fallbackWorkDir = if (paths.hasActiveRootfs()) "/root" else default.workingDirectory
        return ProotConfig(
            hostname = hostname,
            dnsServers = dnsList,
            mountSdcard = prefs.getBoolean(KEY_MOUNT_SDCARD, default.mountSdcard),
            mountProcSysDev = prefs.getBoolean(KEY_MOUNT_PROC_SYS_DEV, default.mountProcSysDev),
            link2Symlinks = prefs.getBoolean(KEY_LINK2_SYMLINKS, default.link2Symlinks),
            useSeccomp = prefs.getBoolean(KEY_USE_SECCOMP, default.useSeccomp),
            kernelRelease = prefs.getString(KEY_KERNEL_RELEASE, default.kernelRelease)
                ?: default.kernelRelease,
            defaultShell = prefs.getString(KEY_DEFAULT_SHELL, default.defaultShell)
                ?: default.defaultShell,
            workingDirectory = prefs.getString(KEY_WORKING_DIR, fallbackWorkDir)
                ?: fallbackWorkDir
        ).validated()
    }

    private fun loadUserAccountConfig(): UserAccountConfig {
        val default = UserAccountConfig()
        return UserAccountConfig(
            username = prefs.getString(KEY_USERNAME, default.username) ?: default.username,
            loginAsRoot = prefs.getBoolean(KEY_LOGIN_AS_ROOT, default.loginAsRoot),
            createSudoUser = prefs.getBoolean(KEY_CREATE_SUDO_USER, default.createSudoUser),
            sudoPassword = prefs.getString(KEY_SUDO_PASSWORD, default.sudoPassword)
                ?: default.sudoPassword,
            shellPath = prefs.getString(KEY_USER_SHELL, default.shellPath) ?: default.shellPath
        )
    }

    companion object {
        private const val PREFS_NAME = "zooz_proot_prefs"
        private const val KEY_HOSTNAME = "hostname"
        private const val KEY_DNS_SERVERS = "dns_servers"
        private const val KEY_MOUNT_SDCARD = "mount_sdcard"
        private const val KEY_MOUNT_PROC_SYS_DEV = "mount_proc_sys_dev"
        private const val KEY_LINK2_SYMLINKS = "link2_symlinks"
        private const val KEY_USE_SECCOMP = "use_seccomp"
        private const val KEY_KERNEL_RELEASE = "kernel_release"
        private const val KEY_DEFAULT_SHELL = "default_shell"
        private const val KEY_WORKING_DIR = "working_dir"

        private const val KEY_USERNAME = "username"
        private const val KEY_LOGIN_AS_ROOT = "login_as_root"
        private const val KEY_CREATE_SUDO_USER = "create_sudo_user"
        private const val KEY_SUDO_PASSWORD = "sudo_password"
        private const val KEY_USER_SHELL = "user_shell"
    }
}
