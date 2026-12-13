package com.tunez.lifetree.data.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

internal interface SyncApi {
    @GET("sync/bootstrap")
    suspend fun bootstrap(@Header("Authorization") authorization: String): Bootstrap

    @POST("sync/push")
    suspend fun push(@Header("Authorization") authorization: String, @Body request: PushRequest): PushResponse

    @GET("sync/pull")
    suspend fun pull(
        @Header("Authorization") authorization: String,
        @Query("cursor") cursor: String,
        @Query("limit") limit: Int = 100
    ): PullResponse
}

@Serializable
internal data class Bootstrap(val cursor: String, val data: BootstrapData)

@Serializable
internal data class BootstrapData(
    val workspaces: List<JsonObject>,
    val tasks: List<JsonObject>,
    val notes: List<JsonObject>,
    val tags: List<JsonObject>,
    val noteTags: List<JsonObject>
) {
    fun groups() = listOf(
        EntityKind.Workspace to workspaces, EntityKind.Task to tasks,
        EntityKind.Note to notes, EntityKind.Tag to tags, EntityKind.NoteTag to noteTags
    )
}

@Serializable
internal data class PushRequest(val deviceId: String, val operations: List<WireOperation>)

@Serializable
internal data class WireOperation(
    val operationId: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val baseVersion: Int? = null,
    val payload: JsonObject? = null
)

@Serializable
internal data class PushResponse(val results: List<PushResult>)

@Serializable
internal data class PushResult(
    val operationId: String,
    val entityId: String,
    val status: String,
    val version: Int? = null,
    val data: JsonObject? = null,
    val serverVersion: Int? = null,
    val serverData: JsonObject? = null,
    val code: String? = null,
    val originalResult: PushResult? = null
)

@Serializable
internal data class PullResponse(val nextCursor: String, val hasMore: Boolean, val changes: List<PullChange>)

@Serializable
internal data class PullChange(
    val revision: String,
    val entityType: String,
    val entityId: String,
    val version: Int,
    val data: JsonObject?
)
