package com.tunez.lifetree.data.repository

import com.tunez.lifetree.data.model.workspace.WorkspaceCreateResponse
import com.tunez.lifetree.data.model.workspace.WorkspaceUpdateResponse
import com.tunez.lifetree.data.sync.EntityKind
import com.tunez.lifetree.data.sync.OfflineData
import com.tunez.lifetree.data.sync.fields
import com.tunez.lifetree.data.sync.workspace

class WorkspaceRepository internal constructor(private val data: OfflineData) {
    val changes get() = data.changes
    suspend fun refreshFromServer() = data.refreshFromServer()
    suspend fun selectedWorkspaceId() = data.selectedWorkspaceId()
    suspend fun rememberWorkspace(id: Int) = data.rememberWorkspace(id)

    suspend fun getWorkspaces() = data.read { list(EntityKind.Workspace).map { it.workspace() }.sortedBy { it.id } }

    suspend fun getWorkspace(id: Int) = data.read { visible(EntityKind.Workspace, id).workspace() }

    suspend fun createWorkspace(name: String, description: String?): WorkspaceCreateResponse = data.edit {
        require(name.length in 3..100) { "Название должно содержать от 3 до 100 символов." }
        require(description == null || description.length <= 500) { "Описание должно содержать до 500 символов." }
        require(projection().list(EntityKind.Workspace).none { it.workspace().name == name }) {
            "Пространство с таким названием уже существует."
        }
        val key = create(EntityKind.Workspace, fields("name" to name, "description" to description))
        val created = projection().get(key).workspace()
        WorkspaceCreateResponse(created.id, created.name, created.description, created.createdAt)
    }

    suspend fun updateWorkspace(
        id: Int,
        name: String?,
        description: String?,
        changeDescription: Boolean,
        version: Int?
    ): WorkspaceUpdateResponse = data.edit {
        val view = projection()
        val record = view.visible(EntityKind.Workspace, id)
        require(name == null || view.list(EntityKind.Workspace).none { it.alias != id && it.workspace().name == name }) {
            "Пространство с таким названием уже существует."
        }
        val patch = buildList<Pair<String, Any?>> {
            if (name != null) add("name" to name)
            if (changeDescription) add("description" to description)
        }
        update(record, fields(*patch.toTypedArray()), version)
        val updated = projection().get(record.key).workspace()
        WorkspaceUpdateResponse(updated.id, updated.name, updated.updatedAt, updated.description)
    }

    suspend fun deleteWorkspace(id: Int, version: Int?) = data.edit {
        delete(projection().visible(EntityKind.Workspace, id), version)
    }
}
