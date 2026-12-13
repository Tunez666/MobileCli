package com.tunez.lifetree.data.repository

import com.tunez.lifetree.data.api.AuthApi
import com.tunez.lifetree.data.local.TokenStorage
import com.tunez.lifetree.data.model.auth.LoginRequest
import com.tunez.lifetree.data.model.auth.LoginResponse
import com.tunez.lifetree.data.model.auth.RegisterRequest
import com.tunez.lifetree.data.model.auth.RegisterResponse
import com.tunez.lifetree.data.model.user.SessionUser
import com.tunez.lifetree.data.sync.OfflineRuntime
import kotlinx.coroutines.flow.first

class AuthRepository internal constructor(
    private val authApi: AuthApi,
    private val tokenStorage: TokenStorage,
    private val offline: OfflineRuntime
) {

    suspend fun register(
        username: String,
        email: String,
        password: String
    ): RegisterResponse {

        return authApi.register(
            RegisterRequest(
                username = username,
                email = email,
                password = password
            )
        )
    }

    suspend fun login(
        email: String,
        password: String
    ): LoginResponse {

        val response = authApi.login(
            LoginRequest(
                email = email,
                password = password
            )
        )

        tokenStorage.saveToken(response.accessToken, response.user.id)

        return response
    }

    suspend fun getMe(): SessionUser {
        val token = tokenStorage.getToken()
        val user = authApi.getMe()
        if (token != null && tokenStorage.getToken() == token) tokenStorage.saveToken(token, user.userId)
        return user
    }

    suspend fun hasKnownAccount(): Boolean = tokenStorage.credentials() != null

    suspend fun hasToken(): Boolean {
        return !tokenStorage.accessToken.first().isNullOrBlank()
    }

    suspend fun logout(permanently: Boolean = false) {
        offline.endSession(permanently) { tokenStorage.clearToken() }
    }
}