package com.tunez.lifetree.viewmodel.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.tunez.lifetree.data.repository.TaskRepository
import com.tunez.lifetree.data.repository.WorkspaceRepository

class DashboardViewModelFactory(
    private val workspaceRepository: WorkspaceRepository,
    private val taskRepository: TaskRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(
        modelClass: Class<T>
    ): T {

        if (modelClass.isAssignableFrom(DashboardViewModel::class.java)) {
            return DashboardViewModel(
                workspaceRepository = workspaceRepository,
                taskRepository = taskRepository
            ) as T
        }

        throw IllegalArgumentException(
            "Unknown ViewModel class"
        )
    }
}