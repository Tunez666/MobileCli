package com.tunez.lifetree.data.model.task

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

@Serializable
data class Task(
    val id: Int,
    val name: String,
    val description: String? = null,
    val status: String,
    val start_date: String? = null,
    val all_day: Boolean? = null,
    val due_date: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val workspaceId: Int? = null,
    val workspace: TaskWorkspace? = null,
    val version: Int? = null
)

object TaskStatus {
    const val TODO = "todo"
    const val IN_PROGRESS = "in_progress"
    const val DONE = "done"
}

fun Task.isOpen(): Boolean =
    status == TaskStatus.TODO || status == TaskStatus.IN_PROGRESS

@Serializable
data class TaskWorkspace(
    val id: Int,
    val name: String
)

@Serializable
data class WorkspaceTasksResponse(
    val tasks: List<Task>,
    val total: Int
)

@Serializable
data class CreateTaskRequest(
    val name: String,
    val description: String? = null,
    val start_date: String? = null,
    val due_date: String? = null,
    val all_day: Boolean? = null
)

@Serializable
@OptIn(ExperimentalSerializationApi::class)
data class EditTaskRequest(
    val name: String? = null,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val description: String? = null,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val start_date: String? = null,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val due_date: String? = null,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val all_day: Boolean? = null
)

@Serializable
data class UpdateTaskStatusRequest(
    val status: String
)

@Serializable
data class UpdateTaskStatusResponse(
    val message: String,
    val id: Int,
    val status: String
)

@Serializable
data class CreateTaskResponse(
    val id: Int,
    val name: String,
    val description: String? = null,
    val workspaceId: Int,
    val status: String,
    val start_date: String? = null,
    val due_date: String? = null,
    val all_day: Boolean? = null,
    val createdAt: String
)

@Serializable
data class EditTaskResponse(
    val id: Int,
    val name: String,
    val description: String? = null,
    val createdAt: String,
    val updatedAt: String
)

@Serializable
data class DeleteTaskResponse(
    val message: String,
    val id: Int
)