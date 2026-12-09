package com.tunez.lifetree.data.api

import com.tunez.lifetree.data.model.dashboard.DashboardResponse
import com.tunez.lifetree.data.model.workspace.Workspace
import com.tunez.lifetree.data.model.workspace.WorkspaceCreateRequest
import com.tunez.lifetree.data.model.workspace.WorkspaceCreateResponse
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

interface WorkspaceApi {

    @GET("workspaces")
    suspend fun getWorkspaces(): List<Workspace>

    @POST("workspaces")
    suspend fun createWorkspace(
        @Body request: WorkspaceCreateRequest
    ): WorkspaceCreateResponse

    @GET("workspaces/{id}")
    suspend fun getWorkspace(
        @Path("id") id: Int
    ): Workspace

    @PATCH("workspaces/{id}")
    suspend fun updateWorkspace(
        @Path("id") id: Int,
        @Body request: WorkspaceCreateRequest
    ): Workspace

    @DELETE("workspaces/{id}")
    suspend fun deleteWorkspace(
        @Path("id") id: Int
    ): Unit

    @GET("dashboard")
    suspend fun getDashboard(): DashboardResponse
}