package com.nxc.zooz.core.shell

object ShellEscaper {

    fun singleQuote(value: String): String {
        if (value.isEmpty()) return "''"
        return "'" + value.replace("'", "'\"'\"'") + "'"
    }

    fun joinQuoted(args: Iterable<String>): String {
        return args.joinToString(" ") { singleQuote(it) }
    }

    fun isValidLinuxUsername(username: String): Boolean {
        if (username.isEmpty() || username.length > 32) return false
        return username.matches(Regex("^[a-z_][a-z0-9_-]{0,31}$"))
    }

    fun isValidHostname(hostname: String): Boolean {
        if (hostname.isEmpty() || hostname.length > 63) return false
        return hostname.matches(Regex("^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?$"))
    }
}
