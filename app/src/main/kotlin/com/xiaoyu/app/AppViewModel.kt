package com.xiaoyu.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.xiaoyu.core.domain.AuthRepository
import com.xiaoyu.core.model.Account
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

sealed interface SessionState {
    data object Loading : SessionState
    data object LoggedOut : SessionState
    data class LoggedIn(val account: Account) : SessionState
}

/** 只回答一个问题：现在该显示加载页、邮箱登录页，还是主界面。 */
class AppViewModel(authRepository: AuthRepository) : ViewModel() {

    val sessionState: StateFlow<SessionState> = authRepository.session
        .map<Account?, SessionState> { account ->
            if (account == null) SessionState.LoggedOut else SessionState.LoggedIn(account)
        }
        .onStart { emit(SessionState.Loading) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SessionState.Loading)

    companion object {
        fun factory(authRepository: AuthRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { AppViewModel(authRepository) }
        }
    }
}
