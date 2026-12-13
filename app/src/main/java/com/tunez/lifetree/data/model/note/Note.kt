package com.tunez.lifetree.data.model.note

import kotlinx.serialization.Serializable

@Serializable
data class Note(
    val id: Int,
    val workspaceId: Int,
    val title: String,
    val content: String,
    val isPinned: Boolean,
    val createdAt: String,
    val updatedAt: String,
    val tags: List<NoteTag>,
    val version: Int? = null
)

@Serializable
data class NoteTag(val tag: Tag, val linkUuid: String? = null)

@Serializable
data class Tag(val id: Int, val workspaceId: Int, val name: String, val color: String?, val version: Int? = null)

@Serializable
data class CreateNoteRequest(
    val workspaceId: Int,
    val title: String,
    val content: String,
    val isPinned: Boolean,
    val tagIds: List<Int>
)

@Serializable
data class UpdateNoteRequest(
    val title: String? = null,
    val content: String? = null,
    val isPinned: Boolean? = null,
    val tagIds: List<Int>? = null
)

@Serializable
data class CreateTagRequest(val workspaceId: Int, val name: String, val color: String? = null)

// No default for color. The update must send an explicit null to remove a custom color.
@Serializable
data class UpdateTagRequest(val name: String, val color: String?)
