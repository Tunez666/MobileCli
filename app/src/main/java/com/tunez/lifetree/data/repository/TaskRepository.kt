package com.tunez.lifetree.data.repository

import com.tunez.lifetree.data.api.TaskApi
import com.tunez.lifetree.data.model.task.CreateTaskRequest
import com.tunez.lifetree.data.model.task.CreateTaskResponse
import com.tunez.lifetree.data.model.task.DeleteTaskResponse
import com.tunez.lifetree.data.model.task.EditTaskRequest
import com.tunez.lifetree.data.model.task.EditTaskResponse
import com.tunez.lifetree.data.model.task.Task
import com.tunez.lifetree.data.model.task.UpdateTaskStatusRequest
import com.tunez.lifetree.data.model.task.UpdateTaskStatusResponse

class TaskRepository(
    private val taskApi: TaskApi
) {

    suspend fun getTasks(workspaceId: Int): List<Task> =
        taskApi.getTasks(workspaceId).tasks

    suspend fun createTask(
        workspaceId: Int,
        request: CreateTaskRequest
    ): CreateTaskResponse = taskApi.createTask(workspaceId, request)

    suspend fun editTask(
        taskId: Int,
        request: EditTaskRequest
    ): EditTaskResponse = taskApi.editTask(taskId, request)

    suspend fun updateTaskStatus(
        taskId: Int,
        request: UpdateTaskStatusRequest
    ): UpdateTaskStatusResponse = taskApi.updateTaskStatus(taskId, request)

    suspend fun deleteTask(taskId: Int): DeleteTaskResponse =
        taskApi.deleteTask(taskId)
}