package com.tunez.lifetree.data.api

import com.tunez.lifetree.data.model.task.CreateTaskRequest
import com.tunez.lifetree.data.model.task.CreateTaskResponse
import com.tunez.lifetree.data.model.task.DeleteTaskResponse
import com.tunez.lifetree.data.model.task.EditTaskRequest
import com.tunez.lifetree.data.model.task.EditTaskResponse
import com.tunez.lifetree.data.model.task.WorkspaceTasksResponse
import com.tunez.lifetree.data.model.task.UpdateTaskStatusRequest
import com.tunez.lifetree.data.model.task.UpdateTaskStatusResponse
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

interface TaskApi {

    @GET("workspaces/{workspaceId}/tasks")
    suspend fun getTasks(
        @Path("workspaceId") workspaceId: Int
    ): WorkspaceTasksResponse

    @POST("workspaces/{workspaceId}/tasks")
    suspend fun createTask(
        @Path("workspaceId") workspaceId: Int,
        @Body request: CreateTaskRequest
    ): CreateTaskResponse

    @PATCH("tasks/{id}")
    suspend fun editTask(
        @Path("id") taskId: Int,
        @Body request: EditTaskRequest
    ): EditTaskResponse

    @PATCH("tasks/{id}/status")
    suspend fun updateTaskStatus(
        @Path("id") taskId: Int,
        @Body request: UpdateTaskStatusRequest
    ): UpdateTaskStatusResponse

    @DELETE("tasks/{id}")
    suspend fun deleteTask(
        @Path("id") taskId: Int
    ): DeleteTaskResponse
}