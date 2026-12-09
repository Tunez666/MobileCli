package com.tunez.lifetree.data.repository

import com.tunez.lifetree.data.api.NotesApi
import com.tunez.lifetree.data.model.note.CreateNoteRequest
import com.tunez.lifetree.data.model.note.CreateTagRequest
import com.tunez.lifetree.data.model.note.UpdateNoteRequest
import com.tunez.lifetree.data.model.note.UpdateTagRequest

class NotesRepository(private val api: NotesApi) {
    suspend fun getNotes(workspaceId: Int, tagId: Int?) = api.getNotes(workspaceId, tagId)
    suspend fun getNote(id: Int) = api.getNote(id)
    suspend fun createNote(request: CreateNoteRequest) = api.createNote(request)
    suspend fun updateNote(id: Int, request: UpdateNoteRequest) = api.updateNote(id, request)
    suspend fun deleteNote(id: Int) = api.deleteNote(id)

    suspend fun getTags(workspaceId: Int) = api.getTags(workspaceId)
    suspend fun createTag(request: CreateTagRequest) = api.createTag(request)
    suspend fun updateTag(id: Int, request: UpdateTagRequest) = api.updateTag(id, request)
    suspend fun deleteTag(id: Int) = api.deleteTag(id)
}
