package com.tunez.lifetree.viewmodel.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tunez.lifetree.data.model.task.Task
import com.tunez.lifetree.data.model.task.isOpen
import com.tunez.lifetree.data.model.workspace.Workspace
import com.tunez.lifetree.data.repository.TaskRepository
import com.tunez.lifetree.data.repository.WorkspaceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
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

sealed interface WorkspaceChangeState {
    object Idle : WorkspaceChangeState
    object Loading : WorkspaceChangeState
    object Success : WorkspaceChangeState
    data class Error(val message: String) : WorkspaceChangeState
}

class DashboardViewModel(
    private val workspaceRepository: WorkspaceRepository,
    private val taskRepository: TaskRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<DashboardUiState>(DashboardUiState.Loading)
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private val _createWorkspaceState = MutableStateFlow<CreateWorkspaceUiState>(CreateWorkspaceUiState.Idle)
    val createWorkspaceState: StateFlow<CreateWorkspaceUiState> = _createWorkspaceState.asStateFlow()

    private val _workspaceChangeState = MutableStateFlow<WorkspaceChangeState>(WorkspaceChangeState.Idle)
    val workspaceChangeState = _workspaceChangeState.asStateFlow()

    private val _selectedWorkspaceId = MutableStateFlow<Int?>(null)
    val selectedWorkspaceId: StateFlow<Int?> = _selectedWorkspaceId.asStateFlow()

    private var dashboardLoad: Job? = null
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    init {
        viewModelScope.launch {
            workspaceRepository.changes.collect {
                dashboardLoad?.join()
                _createWorkspaceState.first { it != CreateWorkspaceUiState.Loading }
                _workspaceChangeState.first { it != WorkspaceChangeState.Loading }
                loadWorkspaces(preserveVisible = true)
            }
        }
    }

    fun loadDashboard() = startDashboardLoad(fromGesture = false)

    fun refreshDashboard() {
        startDashboardLoad(fromGesture = true)
    }

    private fun startDashboardLoad(fromGesture: Boolean) {
        if (dashboardLoad?.isActive == true ||
            _workspaceChangeState.value == WorkspaceChangeState.Loading ||
            _createWorkspaceState.value == CreateWorkspaceUiState.Loading
        ) return
        dashboardLoad = viewModelScope.launch {
            _isRefreshing.value = fromGesture
            try {
                if (fromGesture) workspaceRepository.refreshFromServer()
                loadWorkspaces()
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private suspend fun loadWorkspaces(preserveVisible: Boolean = false) {
        val previous = _uiState.value as? DashboardUiState.Success
        if ((!_isRefreshing.value && !preserveVisible) || previous == null) _uiState.value = DashboardUiState.Loading
        try {
            val workspaces = workspaceRepository.getWorkspaces()
            val savedId = if (_selectedWorkspaceId.value == null) workspaceRepository.selectedWorkspaceId() else null
            val selectedWorkspaceId = _selectedWorkspaceId.value ?: savedId

            if (workspaces.isEmpty()) {
                _selectedWorkspaceId.value = null
                _uiState.value = DashboardUiState.Empty
            } else {
                if (workspaces.none { it.id == selectedWorkspaceId }) {
                    _selectedWorkspaceId.value = workspaces.first().id
                } else if (_selectedWorkspaceId.value == null) {
                    _selectedWorkspaceId.value = selectedWorkspaceId
                }
                _uiState.value = DashboardUiState.Success(
                    workspaces = workspaces,
                    taskPreviews = workspaces.associate { workspace ->
                        workspace.id to (previous?.taskPreviews?.get(workspace.id)
                            ?.takeIf { _isRefreshing.value || preserveVisible } ?: WorkspaceTaskPreviewState.Loading)
                    }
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
                if (current is DashboardUiState.Success && workspaceId in current.taskPreviews) {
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
                if (current is DashboardUiState.Success && workspaceId in current.taskPreviews) {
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
        viewModelScope.launch { workspaceRepository.rememberWorkspace(id) }
    }

    fun createWorkspace(name: String, description: String?) {
        if (_isRefreshing.value || _createWorkspaceState.value == CreateWorkspaceUiState.Loading ||
            _workspaceChangeState.value == WorkspaceChangeState.Loading
        ) return
        _createWorkspaceState.value = CreateWorkspaceUiState.Loading
        viewModelScope.launch {
            try {
                val response = workspaceRepository.createWorkspace(
                    name = name.trim(),
                    description = description?.trim()?.takeIf { it.isNotEmpty() }
                )
                if (_selectedWorkspaceId.value == null) selectWorkspace(response.id)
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

    fun updateWorkspace(id: Int, name: String?, description: String?, changeDescription: Boolean, version: Int?) {
        val trimmedName = name?.trim()
        if (trimmedName != null && trimmedName.length !in 3..100) return
        if (description != null && description.length > 500) return
        changeWorkspace(id, "Не удалось изменить рабочее пространство") {
            val updated = workspaceRepository.updateWorkspace(id, trimmedName, description, changeDescription, version)
            check(updated.id == id) { "Сервер вернул другое пространство" }
            _uiState.update { current ->
                if (current is DashboardUiState.Success) {
                    current.copy(workspaces = current.workspaces.map { workspace ->
                        if (workspace.id == id) {
                            workspace.copy(name = updated.name, description = updated.description, updatedAt = updated.updatedAt)
                        } else {
                            workspace
                        }
                    })
                } else {
                    current
                }
            }
        }
    }

    fun deleteWorkspace(id: Int, version: Int?) {
        changeWorkspace(id, "Не удалось удалить пространство") {
            workspaceRepository.deleteWorkspace(id, version)
            val current = _uiState.value as? DashboardUiState.Success ?: return@changeWorkspace
            val remaining = current.workspaces.filterNot { it.id == id }
            if (_selectedWorkspaceId.value == id) {
                _selectedWorkspaceId.value = remaining.firstOrNull()?.id
            }
            _uiState.value = if (remaining.isEmpty()) {
                DashboardUiState.Empty
            } else {
                current.copy(workspaces = remaining, taskPreviews = current.taskPreviews - id)
            }
        }
    }

    fun resetWorkspaceChangeState() {
        if (_workspaceChangeState.value != WorkspaceChangeState.Loading) {
            _workspaceChangeState.value = WorkspaceChangeState.Idle
        }
    }

    private fun changeWorkspace(id: Int, errorMessage: String, action: suspend () -> Unit) {
        val current = _uiState.value as? DashboardUiState.Success ?: return
        if (_isRefreshing.value || _workspaceChangeState.value == WorkspaceChangeState.Loading ||
            _createWorkspaceState.value == CreateWorkspaceUiState.Loading ||
            current.workspaces.none { it.id == id }
        ) return

        _workspaceChangeState.value = WorkspaceChangeState.Loading
        viewModelScope.launch {
            try {
                action()
                _workspaceChangeState.value = WorkspaceChangeState.Success
            } catch (exception: Exception) {
                if (exception is CancellationException) throw exception
                val detail = (exception as? retrofit2.HttpException)?.code()
                val message = if (detail == null) errorMessage else "$errorMessage (HTTP $detail)"
                _workspaceChangeState.value = WorkspaceChangeState.Error(message)
            }
        }
    }

    private companion object {
        const val MAX_PREVIEW_TASKS = 3
    }
}
