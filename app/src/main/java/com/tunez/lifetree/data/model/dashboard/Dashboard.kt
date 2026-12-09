package com.tunez.lifetree.data.model.dashboard

import com.tunez.lifetree.data.model.workspace.Workspace
import kotlinx.serialization.Serializable

@Serializable
data class DashboardResponse(
    val workspaces: List<DashboardWorkspace>,
    val recentTasks: List<DashboardTask>
)

@Serializable
data class DashboardWorkspace(
    val id: Int,
    val name: String,
    val description: String?,
    val _count: WorkspaceTaskCount
)

@Serializable
data class WorkspaceTaskCount(
    val tasks: Int
)

@Serializable
data class DashboardTask(
    val id: Int,
    val name: String,
    val status: String,
    val start_date: String,
    val due_date: String,
    val workspace: DashboardTaskWorkspace
)

@Serializable
data class DashboardTaskWorkspace(
    val id: Int,
    val name: String
)