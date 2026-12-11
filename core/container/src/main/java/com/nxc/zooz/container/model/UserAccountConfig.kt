package com.nxc.zooz.container.model

data class UserAccountConfig(
    val username: String = "zooz",
    val loginAsRoot: Boolean = true,
    val createSudoUser: Boolean = false,
    val sudoPassword: String = "",
    val shellPath: String = "/bin/sh"
) {
    fun effectiveUser(): String {
        return if (loginAsRoot) "root" else username.trim().ifEmpty { "root" }
    }

    fun effectiveHomeDir(): String {
        val user = effectiveUser()
        return if (user == "root") "/root" else "/home/$user"
    }
}
