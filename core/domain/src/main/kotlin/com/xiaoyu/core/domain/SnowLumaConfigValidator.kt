package com.xiaoyu.core.domain

/** 把用户输入的地址整理成 ws:// 或 wss://，并在连接前给出人话错误。 */
object SnowLumaConfigValidator {
    fun normalizeWsUrl(raw: String): String {
        var value = raw.trim()
        if (value.isEmpty()) return ""
        if (!value.contains("://")) value = "ws://$value"
        return when {
            value.startsWith("http://", ignoreCase = true) -> "ws://" + value.substring(7)
            value.startsWith("https://", ignoreCase = true) -> "wss://" + value.substring(8)
            else -> value
        }
    }

    fun validate(rawUrl: String): String? {
        val normalized = normalizeWsUrl(rawUrl)
        if (normalized.isEmpty()) return "请输入 SnowLuma 的 WebSocket 地址"
        if (!normalized.startsWith("ws://", ignoreCase = true) &&
            !normalized.startsWith("wss://", ignoreCase = true)
        ) {
            return "地址需以 ws:// 或 wss:// 开头"
        }
        val afterScheme = normalized.substringAfter("://")
        val authority = afterScheme
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
        if (authority.isBlank()) return "地址缺少主机名或 IP"
        if (authority.any { it.isWhitespace() }) return "地址格式不正确"

        val hostPort = authority.substringAfterLast('@')
        if (hostPort.isBlank() || hostPort.startsWith(":")) return "地址缺少主机名或 IP"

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
        if (host.isBlank()) return "地址缺少主机名或 IP"
        if (portPart.isNotEmpty()) {
            val port = portPart.toIntOrNull() ?: return "端口格式不正确"
            if (port !in 1..65535) return "端口需在 1–65535 之间"
        }
        return null
    }
}
