package com.tunez.lifetree.viewmodel.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tunez.lifetree.data.model.task.Task
import com.tunez.lifetree.data.model.task.isOpen
import com.tunez.lifetree.data.model.workspace.Workspace
import com.tunez.lifetree.data.repository.TaskRepository
import com.tunez.lifetree.data.repository.WorkspaceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface WorkspaceTaskPreviewState {
    object Loading : WorkspaceTaskPreviewState
    data class Loaded(val tasks: List<Task>) : WorkspaceTaskPreviewState
    object Error : WorkspaceTaskPreviewState
}

sealed interface DashboardUiState {
    object Loading : DashboardUiState
    data class Success(
        val workspaces: List<Workspace>,
        val taskPreviews: Map<Int, WorkspaceTaskPreviewState> = emptyMap()
    ) : DashboardUiState
    object Empty : DashboardUiState
    data class Error(val message: String) : DashboardUiState
}

sealed interface CreateWorkspaceUiState {
    object Idle : CreateWorkspaceUiState
    object Loading : CreateWorkspaceUiState
    object Success : CreateWorkspaceUiState
    data class Error(val message: String) : CreateWorkspaceUiState
}

class DashboardViewModel(
    private val workspaceRepository: WorkspaceRepository,
    private val taskRepository: TaskRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<DashboardUiState>(DashboardUiState.Loading)
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private val _createWorkspaceState = MutableStateFlow<CreateWorkspaceUiState>(CreateWorkspaceUiState.Idle)
    val createWorkspaceState: StateFlow<CreateWorkspaceUiState> = _createWorkspaceState.asStateFlow()

    private val _selectedWorkspaceId = MutableStateFlow<Int?>(null)
    val selectedWorkspaceId: StateFlow<Int?> = _selectedWorkspaceId.asStateFlow()

    init {
        loadDashboard()
    }

    fun loadDashboard() {
        viewModelScope.launch {
            loadWorkspaces()
        }
    }

    private suspend fun loadWorkspaces() {
        _uiState.value = DashboardUiState.Loading
        try {
            val workspaces = workspaceRepository.getWorkspaces()
            val selectedWorkspaceId = _selectedWorkspaceId.value

            if (workspaces.isEmpty()) {
                _selectedWorkspaceId.value = null
                _uiState.value = DashboardUiState.Empty
            } else {
                if (workspaces.none { it.id == selectedWorkspaceId }) {
                    _selectedWorkspaceId.value = workspaces.first().id
                }
                _uiState.value = DashboardUiState.Success(
                    workspaces = workspaces,
                    taskPreviews = workspaces.associate { it.id to WorkspaceTaskPreviewState.Loading }
                )
                loadWorkspacePreviews(workspaces)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _uiState.value = DashboardUiState.Error(e.message ?: "Не удалось загрузить пространства")
        }
    }

    private suspend fun loadWorkspacePreviews(workspaces: List<Workspace>) {
        coroutineScope {
            workspaces.map { workspace ->
                async { loadWorkspacePreview(workspace.id) }
            }.awaitAll()
        }
    }

    private suspend fun loadWorkspacePreview(workspaceId: Int) {
        try {
            val openTasks = taskRepository.getTasks(workspaceId)
                .filter(Task::isOpen)
                .take(MAX_PREVIEW_TASKS)
            _uiState.update { current ->
                if (current is DashboardUiState.Success) {
                    current.copy(
                        taskPreviews = current.taskPreviews +
                            (workspaceId to WorkspaceTaskPreviewState.Loaded(openTasks))
                    )
                } else {
                    current
                }
            }
        } catch (exception: Exception) {
            if (exception is CancellationException) throw exception
            _uiState.update { current ->
                if (current is DashboardUiState.Success) {
                    current.copy(
                        taskPreviews = current.taskPreviews +
                            (workspaceId to WorkspaceTaskPreviewState.Error)
                    )
                } else {
                    current
                }
            }
        }
    }

    fun retryWorkspacePreview(workspaceId: Int) {
        viewModelScope.launch {
            _uiState.update { current ->
                if (current is DashboardUiState.Success) {
                    current.copy(
                        taskPreviews = current.taskPreviews +
                            (workspaceId to WorkspaceTaskPreviewState.Loading)
                    )
                } else {
                    current
                }
            }
            loadWorkspacePreview(workspaceId)
        }
    }

    fun selectWorkspace(id: Int) {
        _selectedWorkspaceId.value = id
    }

    fun createWorkspace(name: String, description: String?) {
        viewModelScope.launch {
            _createWorkspaceState.value = CreateWorkspaceUiState.Loading
            try {
                val response = workspaceRepository.createWorkspace(
                    name = name.trim(),
                    description = description?.trim()?.takeIf { it.isNotEmpty() }
                )
                _selectedWorkspaceId.value = response.id
                _createWorkspaceState.value = CreateWorkspaceUiState.Success
                loadWorkspaces()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _createWorkspaceState.value = CreateWorkspaceUiState.Error(e.message ?: "Failed to create workspace")
            }
        }
    }

    fun resetCreateWorkspaceState() {
        _createWorkspaceState.value = CreateWorkspaceUiState.Idle
    }

    private companion object {
        const val MAX_PREVIEW_TASKS = 3
    }
}