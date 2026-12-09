package com.tunez.lifetree.data.repository

import com.tunez.lifetree.data.api.WorkspaceApi
import com.tunez.lifetree.data.model.dashboard.DashboardResponse
import com.tunez.lifetree.data.model.workspace.Workspace
import com.tunez.lifetree.data.model.workspace.WorkspaceCreateRequest
import com.tunez.lifetree.data.model.workspace.WorkspaceCreateResponse

class WorkspaceRepository(
    private val workspaceApi: WorkspaceApi
) {

    suspend fun getWorkspaces(): List<Workspace> {
        return workspaceApi.getWorkspaces()
    }

    suspend fun createWorkspace(
        name: String,
        description: String?
    ): WorkspaceCreateResponse {
        return workspaceApi.createWorkspace(
            WorkspaceCreateRequest(name = name, description = description)
        )
    }

    suspend fun getWorkspace(id: Int): Workspace {
        return workspaceApi.getWorkspace(id)
    }

    suspend fun updateWorkspace(
        id: Int,
        name: String,
        description: String?
    ): Workspace {
        return workspaceApi.updateWorkspace(
            id = id,
            WorkspaceCreateRequest(name = name, description = description)
        )
    }

    suspend fun deleteWorkspace(id: Int) {
        workspaceApi.deleteWorkspace(id)
    }

    suspend fun getDashboard(): DashboardResponse {
        return workspaceApi.getDashboard()
    }
}