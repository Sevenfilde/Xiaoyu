package com.xiaoyu.core.domain

/** 登录表单与仓库共用的校验规则，保证界面和领域层说的是同一件事。 */
object CredentialsValidator {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    const val MIN_PASSWORD_LENGTH = 6
    const val MAX_PASSWORD_LENGTH = 64

    fun normalizeEmail(raw: String): String = raw.trim().lowercase()

    fun validateEmail(email: String): String? {
        val normalized = normalizeEmail(email)
        return when {
            normalized.isEmpty() -> "请输入邮箱地址"
            normalized.length > 254 || !EMAIL_REGEX.matches(normalized) -> "邮箱格式不正确"
            else -> null
        }
    }

    fun validatePassword(password: String): String? = when {
        password.isEmpty() -> "请输入密码"
        password.length < MIN_PASSWORD_LENGTH -> "密码至少需要 $MIN_PASSWORD_LENGTH 位"
        password.length > MAX_PASSWORD_LENGTH -> "密码不能超过 $MAX_PASSWORD_LENGTH 位"
        password.isBlank() -> "密码不能全是空格"
        else -> null
    }
}
