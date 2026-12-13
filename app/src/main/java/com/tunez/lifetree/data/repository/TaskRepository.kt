package com.tunez.lifetree.data.repository

import com.tunez.lifetree.data.model.task.CreateTaskRequest
import com.tunez.lifetree.data.model.task.CreateTaskResponse
import com.tunez.lifetree.data.model.task.DeleteTaskResponse
import com.tunez.lifetree.data.model.task.EditTaskRequest
import com.tunez.lifetree.data.model.task.EditTaskResponse
import com.tunez.lifetree.data.model.task.TaskStatus
import com.tunez.lifetree.data.model.task.UpdateTaskStatusRequest
import com.tunez.lifetree.data.model.task.UpdateTaskStatusResponse
import com.tunez.lifetree.data.sync.EntityKind
import com.tunez.lifetree.data.sync.OfflineData
import com.tunez.lifetree.data.sync.fields
import com.tunez.lifetree.data.sync.string
import com.tunez.lifetree.data.sync.task
import kotlinx.serialization.json.JsonObject

class TaskRepository internal constructor(private val data: OfflineData) {
    suspend fun getTasks(workspaceId: Int) = data.read {
        val workspace = raw(EntityKind.Workspace, workspaceId)?.key?.uuid
        list(EntityKind.Task).filter { it.data?.string("workspaceId") == workspace }
            .map { task(it) }.sortedByDescending { it.createdAt }
    }

    suspend fun createTask(workspaceId: Int, request: CreateTaskRequest): CreateTaskResponse = data.edit {
        val workspace = projection().visible(EntityKind.Workspace, workspaceId).key.uuid
        val key = create(EntityKind.Task, fields(
            "workspaceId" to workspace, "name" to request.name, "description" to request.description,
            "start_date" to request.start_date, "due_date" to request.due_date, "all_day" to request.all_day
        ), fields("status" to TaskStatus.TODO))
        val view = projection()
        val created = view.task(view.get(key))
        CreateTaskResponse(
            created.id, created.name, created.description, workspaceId, created.status,
            created.start_date, created.due_date, created.all_day, checkNotNull(created.createdAt)
        )
    }

    suspend fun editTask(taskId: Int, request: EditTaskRequest, version: Int?): EditTaskResponse = data.edit {
        val record = projection().visible(EntityKind.Task, taskId)
        val fields = fields(
            "description" to request.description, "start_date" to request.start_date,
            "due_date" to request.due_date, "all_day" to request.all_day,
            "name" to request.name
        )
        update(record, if (request.name == null) JsonObject(fields - "name") else fields, version)
        val view = projection()
        val task = view.task(view.get(record.key))
        EditTaskResponse(task.id, task.name, task.description, checkNotNull(task.createdAt), checkNotNull(task.updatedAt))
    }

    suspend fun updateTaskStatus(taskId: Int, request: UpdateTaskStatusRequest, version: Int?): UpdateTaskStatusResponse = data.edit {
        val record = projection().visible(EntityKind.Task, taskId)
        if (record.data?.string("status") != request.status) update(record, fields("status" to request.status), version)
        UpdateTaskStatusResponse("Статус изменён", taskId, request.status)
    }

    suspend fun deleteTask(taskId: Int, version: Int?): DeleteTaskResponse = data.edit {
        delete(projection().visible(EntityKind.Task, taskId), version)
        DeleteTaskResponse("Задача удалена", taskId)
    }
}
