package com.tunez.lifetree.viewmodel.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.tunez.lifetree.data.local.GoogleCalendarExporter
import com.tunez.lifetree.data.repository.TaskRepository
import com.tunez.lifetree.data.repository.WorkspaceRepository

class TasksViewModelFactory(
    private val workspaceRepository: WorkspaceRepository,
    private val taskRepository: TaskRepository,
    private val initialWorkspaceId: Int?,
    private val initialAllStatuses: Boolean,
    private val calendarExporter: GoogleCalendarExporter
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TasksViewModel::class.java)) {
            return TasksViewModel(
                workspaceRepository = workspaceRepository,
                taskRepository = taskRepository,
                initialWorkspaceId = initialWorkspaceId,
                initialAllStatuses = initialAllStatuses,
                calendarExporter = calendarExporter
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}