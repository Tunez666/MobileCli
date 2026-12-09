package com.tunez.lifetree.viewmodel.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tunez.lifetree.data.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException

enum class SessionState {
    CHECKING,
    AUTHENTICATED,
    UNAUTHENTICATED,
    UNAVAILABLE
}

internal fun isInvalidSessionStatus(httpStatusCode: Int?): Boolean =
    httpStatusCode == 401

class SessionViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _sessionState =
        MutableStateFlow(SessionState.CHECKING)

    val sessionState: StateFlow<SessionState> =
        _sessionState.asStateFlow()

    init {
        checkSession()
    }

    private fun checkSession() {
        _sessionState.value = SessionState.CHECKING
        viewModelScope.launch {
            try {
                if (!authRepository.hasToken()) {
                    _sessionState.value = SessionState.UNAUTHENTICATED
                    return@launch
                }

                authRepository.getMe()
                _sessionState.value = SessionState.AUTHENTICATED
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                if (isInvalidSessionStatus((exception as? HttpException)?.code())) {
                    try {
                        authRepository.logout()
                        _sessionState.value = SessionState.UNAUTHENTICATED
                    } catch (logoutException: CancellationException) {
                        throw logoutException
                    } catch (logoutException: Exception) {
                        _sessionState.value = SessionState.UNAVAILABLE
                    }
                } else {
                    _sessionState.value = SessionState.UNAVAILABLE
                }
            }
        }
    }

    fun retrySessionCheck() {
        if (_sessionState.value != SessionState.CHECKING) {
            checkSession()
        }
    }

    fun markAuthenticated() {
        _sessionState.value = SessionState.AUTHENTICATED
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()

            _sessionState.value =
                SessionState.UNAUTHENTICATED
        }
    }
}