package com.tunez.lifetree.data.api

import com.tunez.lifetree.data.model.user.DeleteAccountResponse
import com.tunez.lifetree.data.model.user.UpdateProfileRequest
import com.tunez.lifetree.data.model.user.UpdatePasswordRequest
import com.tunez.lifetree.data.model.user.User
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH

interface UsersApi {
    @GET("users/me")
    suspend fun getProfile(): User

    @PATCH("users/me")
    suspend fun updateProfile(@Body request: UpdateProfileRequest): User

    @PATCH("users/me/password")
    suspend fun updatePassword(@Body request: UpdatePasswordRequest): User

    @DELETE("users/account")
    suspend fun deleteAccount(): DeleteAccountResponse
}
