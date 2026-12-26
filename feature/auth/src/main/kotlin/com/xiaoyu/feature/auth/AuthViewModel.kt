package com.xiaoyu.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.xiaoyu.core.domain.AuthOutcome
import com.xiaoyu.core.domain.AuthRepository
import com.xiaoyu.core.domain.CredentialsValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthMode { LOGIN, REGISTER }

data class AuthUiState(
    val mode: AuthMode = AuthMode.LOGIN,
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val emailError: String? = null,
    val passwordError: String? = null,
    val confirmError: String? = null,
    val formError: String? = null,
    val showPassword: Boolean = false,
    val isSubmitting: Boolean = false,
)

class AuthViewModel(
    private val repository: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    init {
        // 登录成功后清空内存中的邮箱与密码，退出登录回到登录页时是干净的表单。
        viewModelScope.launch {
            repository.session.filterNotNull().first()
            _state.value = AuthUiState()
        }
    }

    fun onEmailChange(value: String) {
        _state.update { it.copy(email = value.take(254), emailError = null, formError = null) }
    }

    fun onPasswordChange(value: String) {
        _state.update {
            it.copy(
                password = value.take(CredentialsValidator.MAX_PASSWORD_LENGTH + 8),
                passwordError = null,
                confirmError = null,
                formError = null,
            )
        }
    }

    fun onConfirmPasswordChange(value: String) {
        _state.update {
            it.copy(
                confirmPassword = value.take(CredentialsValidator.MAX_PASSWORD_LENGTH + 8),
                confirmError = null,
                formError = null,
            )
        }
    }

    fun togglePasswordVisibility() {
        _state.update { it.copy(showPassword = !it.showPassword) }
    }

    fun switchMode(mode: AuthMode) {
        if (_state.value.isSubmitting || _state.value.mode == mode) return
        _state.update {
            it.copy(
                mode = mode,
                confirmPassword = "",
                passwordError = null,
                confirmError = null,
                formError = null,
            )
        }
    }

    fun submit() {
        val snapshot = _state.value
        if (snapshot.isSubmitting) return

        val email = CredentialsValidator.normalizeEmail(snapshot.email)
        val emailError = CredentialsValidator.validateEmail(email)
        val passwordError = CredentialsValidator.validatePassword(snapshot.password)
        val confirmError = if (
            snapshot.mode == AuthMode.REGISTER &&
            snapshot.password != snapshot.confirmPassword
        ) {
            if (snapshot.confirmPassword.isEmpty()) "请再次输入密码" else "两次输入的密码不一致"
        } else {
            null
        }

        if (emailError != null || passwordError != null || confirmError != null) {
            _state.update {
                it.copy(
                    emailError = emailError,
                    passwordError = passwordError,
                    confirmError = confirmError,
                    formError = null,
                )
            }
            return
        }

        _state.update {
            it.copy(
                isSubmitting = true,
                emailError = null,
                passwordError = null,
                confirmError = null,
                formError = null,
            )
        }

        viewModelScope.launch {
            val outcome = when (snapshot.mode) {
                AuthMode.LOGIN -> repository.login(email, snapshot.password)
                AuthMode.REGISTER -> repository.register(email, snapshot.password)
            }
            when (outcome) {
                is AuthOutcome.Success -> _state.update { it.copy(isSubmitting = false) }
                is AuthOutcome.Failure -> _state.update {
                    it.copy(isSubmitting = false, formError = outcome.message)
                }
            }
        }
    }

    companion object {
        fun factory(repository: AuthRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { AuthViewModel(repository) }
        }
    }
}
