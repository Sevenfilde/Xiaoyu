package com.xiaoyu.core.domain

import com.xiaoyu.core.model.NextcloudConfig

/** Nextcloud 配置的规范化与校验；错误文案直接给界面使用。 */
object NextcloudConfigValidator {
    const val MIN_BACKUP_PASSWORD_LENGTH = 8
    const val MAX_BACKUP_PASSWORD_LENGTH = 128
    const val DEFAULT_REMOTE_DIR = "Xiaoyu"

    private val CONTROL_CHARS = Regex("[\\x00-\\x1F\\x7F]")

    fun normalizeServerUrl(raw: String): String {
        var value = raw.trim()
        if (value.isEmpty()) return ""
        if (!value.contains("://")) value = "https://$value"
        return value.trimEnd('/')
    }

    fun normalizeRemoteDir(raw: String): String {
        val segments = raw.trim()
            .replace('\\', '/')
            .split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return if (segments.isEmpty()) DEFAULT_REMOTE_DIR else segments.joinToString("/")
    }

    fun validateServerUrl(raw: String): String? {
        val normalized = normalizeServerUrl(raw)
        if (normalized.isEmpty()) return "请输入 Nextcloud 服务器地址"
        val lower = normalized.lowercase()
        val secure = lower.startsWith("https://")
        if (!secure && !lower.startsWith("http://")) return "服务器地址需以 http:// 或 https:// 开头"
        val prefixLength = if (secure) 8 else 7
        val rest = normalized.substring(prefixLength)
        if (rest.contains('?') || rest.contains('#')) return "服务器地址不要包含 ? 或 #"
        val authority = rest.substringBefore('/')
        if (authority.isBlank()) return "地址缺少主机名"
        if (authority.any { it.isWhitespace() }) return "服务器地址格式不正确"
        val hostPort = authority.substringAfterLast('@')
        if (hostPort.isBlank() || hostPort.startsWith(":")) return "地址缺少主机名"

        val host: String
        val portPart: String
        if (hostPort.startsWith("[")) {
            val closing = hostPort.indexOf(']')
            if (closing < 0) return "IPv6 地址格式不正确"
            host = hostPort.substring(1, closing)
            portPart = hostPort.substring(closing + 1).removePrefix(":")
        } else if (hostPort.contains(':')) {
            host = hostPort.substringBeforeLast(':')
            portPart = hostPort.substringAfterLast(':')
        } else {
            host = hostPort
            portPart = ""
        }
        if (host.isBlank()) return "地址缺少主机名"
        if (portPart.isNotEmpty()) {
            val port = portPart.toIntOrNull() ?: return "端口格式不正确"
            if (port !in 1..65535) return "端口需在 1–65535 之间"
        }
        return null
    }

    fun validateUsername(raw: String): String? {
        val value = raw.trim()
        return when {
            value.isEmpty() -> "请输入 Nextcloud 用户名"
            value.length > 128 -> "用户名过长"
            CONTROL_CHARS.containsMatchIn(value) -> "用户名包含不可用字符"
            else -> null
        }
    }

    fun validateAppPassword(raw: String): String? = when {
        raw.isEmpty() -> "请输入 Nextcloud 应用密码"
        raw.length > 512 -> "应用密码过长"
        else -> null
    }

    fun validateBackupPassword(raw: String): String? = when {
        raw.isEmpty() -> "请设置备份密码"
        raw.length < MIN_BACKUP_PASSWORD_LENGTH -> "备份密码至少需要 $MIN_BACKUP_PASSWORD_LENGTH 位"
        raw.length > MAX_BACKUP_PASSWORD_LENGTH -> "备份密码不能超过 $MAX_BACKUP_PASSWORD_LENGTH 位"
        raw.isBlank() -> "备份密码不能全是空格"
        else -> null
    }

    fun validateRemoteDir(raw: String): String? {
        val value = raw.trim()
        if (value.length > 200) return "远程目录过长"
        if (value.contains('\\')) return "远程目录请使用 / 分隔"
        if (CONTROL_CHARS.containsMatchIn(value)) return "远程目录包含不可用字符"
        val segments = value.split('/').map { it.trim() }
        if (segments.any { it == "." || it == ".." }) return "远程目录不能包含 . 或 .."
        return null
    }

    fun validate(config: NextcloudConfig): List<String> = buildList {
        validateServerUrl(config.serverUrl)?.let(::add)
        validateUsername(config.username)?.let(::add)
        validateAppPassword(config.appPassword)?.let(::add)
        validateBackupPassword(config.backupPassword)?.let(::add)
        validateRemoteDir(config.remoteDir)?.let(::add)
    }
}
