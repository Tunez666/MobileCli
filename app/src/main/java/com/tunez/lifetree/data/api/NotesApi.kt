package com.tunez.lifetree.data.api

import com.tunez.lifetree.data.model.note.CreateNoteRequest
import com.tunez.lifetree.data.model.note.CreateTagRequest
import com.tunez.lifetree.data.model.note.Note
import com.tunez.lifetree.data.model.note.Tag
import com.tunez.lifetree.data.model.note.UpdateNoteRequest
import com.tunez.lifetree.data.model.note.UpdateTagRequest
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface NotesApi {
    @POST("notes")
    suspend fun createNote(@Body request: CreateNoteRequest): Note

    @GET("notes/workspace/{id}")
    suspend fun getNotes(@Path("id") workspaceId: Int, @Query("tagId") tagId: Int?): List<Note>

    @GET("notes/{id}")
    suspend fun getNote(@Path("id") id: Int): Note

    @PATCH("notes/{id}")
    suspend fun updateNote(@Path("id") id: Int, @Body request: UpdateNoteRequest): Note

    @DELETE("notes/{id}")
    suspend fun deleteNote(@Path("id") id: Int): Unit

    @POST("tags")
    suspend fun createTag(@Body request: CreateTagRequest): Tag

    @GET("tags/workspace/{id}")
    suspend fun getTags(@Path("id") workspaceId: Int): List<Tag>

    @PATCH("tags/{id}")
    suspend fun updateTag(@Path("id") id: Int, @Body request: UpdateTagRequest): Tag

    @DELETE("tags/{id}")
    suspend fun deleteTag(@Path("id") id: Int): Unit
}
