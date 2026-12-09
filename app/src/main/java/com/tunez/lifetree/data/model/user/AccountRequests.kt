package com.tunez.lifetree.data.model.user

import kotlinx.serialization.Serializable

@Serializable
data class UpdateProfileRequest(
    val username: String? = null,
    val email: String? = null
)

// A regular class keeps credentials out of the generated toString representation.
@Serializable
class UpdatePasswordRequest(val currentPassword: String, val newPassword: String)

@Serializable
data class DeleteAccountResponse(val message: String)

