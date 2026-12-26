package com.xiaoyu.core.data

import com.xiaoyu.core.domain.SnowLumaApiException
import com.xiaoyu.core.domain.SnowLumaConnectionException
import com.xiaoyu.core.domain.SnowLumaProtocolException
import com.xiaoyu.core.domain.SnowLumaTimeoutException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** 把底层异常翻译成用户能照着排查的中文提示，不把堆栈或令牌带到界面上。 */
object ConnectionErrors {
    fun describe(error: Throwable): String = when (error) {
        is SnowLumaApiException -> error.wording
            ?.takeIf { it.isNotBlank() }
            ?.let { "SnowLuma 返回错误：$it" }
            ?: "SnowLuma 返回错误（${error.retcode}）"

        is SnowLumaTimeoutException -> "连接或响应超时，请检查地址和网络"

        is SnowLumaProtocolException -> "SnowLuma 返回了无法识别的数据，请确认服务端版本"

        is SnowLumaConnectionException -> {
            val raw = error.message.orEmpty()
            when {
                raw.contains("401") || raw.contains("403") ->
                    "访问令牌不正确，或服务端未启用 Universal WebSocket 服务"

                raw.contains("404") ->
                    "地址路径不正确，请确认填写的是 OneBot WebSocket 端口（不是管理面板端口）"

                raw.contains("超时") || raw.contains("timeout", ignoreCase = true) ->
                    "连接超时，请检查地址和网络"

                raw.isNotBlank() -> raw
                else -> "连接已断开"
            }
        }

        is UnknownHostException -> "找不到主机，请检查地址是否填写正确"
        is ConnectException -> "无法连接到 SnowLuma，请确认服务已启动且手机与电脑在同一网络"
        is SocketTimeoutException -> "连接超时，请检查网络"
        is IOException -> "网络连接失败，请检查手机与电脑是否在同一网络"
        is IllegalArgumentException -> error.message?.takeIf { it.isNotBlank() } ?: "地址格式不正确"
        else -> error.message?.takeIf { it.isNotBlank() } ?: "连接失败"
    }
}
