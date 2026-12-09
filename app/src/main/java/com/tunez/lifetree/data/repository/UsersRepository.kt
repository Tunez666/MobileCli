package com.tunez.lifetree.data.repository

import com.tunez.lifetree.data.api.UsersApi
import com.tunez.lifetree.data.model.user.UpdatePasswordRequest
import com.tunez.lifetree.data.model.user.UpdateProfileRequest

class UsersRepository(private val api: UsersApi) {
    suspend fun getProfile() = api.getProfile()

    suspend fun updateName(name: String) = api.updateProfile(UpdateProfileRequest(username = name))

    suspend fun updateEmail(email: String) = api.updateProfile(UpdateProfileRequest(email = email))

    suspend fun updatePassword(currentPassword: String, newPassword: String) =
        api.updatePassword(UpdatePasswordRequest(currentPassword, newPassword))

    suspend fun deleteAccount() {
        api.deleteAccount()
    }
}

