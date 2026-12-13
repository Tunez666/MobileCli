package com.tunez.lifetree.data.model.workspace

import kotlinx.serialization.Serializable

@Serializable
data class Workspace(
    val id: Int,
    val name: String,
    val description: String?,
    val userId: Int?,
    val createdAt: String,
    val updatedAt: String,
    val version: Int? = null
)

@Serializable
data class WorkspaceCreateRequest(
    val name: String,
    val description: String? = null
)

@Serializable
data class WorkspaceRenameRequest(val name: String)

@Serializable
data class WorkspaceUpdateResponse(
    val id: Int,
    val name: String,
    val updatedAt: String,
    val description: String? = null
)

@Serializable
data class WorkspaceCreateResponse(
    val id: Int,
    val name: String,
    val description: String?,
    val createdAt: String
)
