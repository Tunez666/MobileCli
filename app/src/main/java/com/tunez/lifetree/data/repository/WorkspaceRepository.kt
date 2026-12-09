package com.tunez.lifetree.data.repository

import com.tunez.lifetree.data.api.WorkspaceApi
import com.tunez.lifetree.data.model.dashboard.DashboardResponse
import com.tunez.lifetree.data.model.workspace.Workspace
import com.tunez.lifetree.data.model.workspace.WorkspaceCreateRequest
import com.tunez.lifetree.data.model.workspace.WorkspaceCreateResponse
import com.tunez.lifetree.data.model.workspace.WorkspaceRenameRequest
import com.tunez.lifetree.data.model.workspace.WorkspaceUpdateResponse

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

    suspend fun renameWorkspace(
        id: Int,
        name: String
    ): WorkspaceUpdateResponse {
        return workspaceApi.renameWorkspace(id, WorkspaceRenameRequest(name))
    }

    suspend fun deleteWorkspace(id: Int) {
        workspaceApi.deleteWorkspace(id)
    }

    suspend fun getDashboard(): DashboardResponse {
        return workspaceApi.getDashboard()
    }
}
