package com.tunez.lifetree.viewmodel.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tunez.lifetree.data.local.GoogleCalendarExporter
import com.tunez.lifetree.data.model.task.CreateTaskRequest
import com.tunez.lifetree.data.model.task.CreateTaskResponse
import com.tunez.lifetree.data.model.task.EditTaskRequest
import com.tunez.lifetree.data.model.task.Task
import com.tunez.lifetree.data.model.task.TaskStatus
import com.tunez.lifetree.data.model.task.UpdateTaskStatusRequest
import com.tunez.lifetree.data.model.workspace.Workspace
import com.tunez.lifetree.data.repository.TaskRepository
import com.tunez.lifetree.data.repository.WorkspaceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TaskSort { Newest, DueDate, Name }

data class TasksUiState(
    val workspaces: List<Workspace> = emptyList(),
    val selectedWorkspaceId: Int? = null,
    val tasks: List<Task> = emptyList(),
    val isLoadingWorkspaces: Boolean = true,
    val isLoadingTasks: Boolean = false,
    val isSaving: Boolean = false,
    val operationTaskId: Int? = null,
    val operationSucceeded: Boolean = false,
    val error: String? = null,
    val statusFilter: String? = TaskStatus.IN_PROGRESS,
    val isRefreshing: Boolean = false,
    val createdTask: CreateTaskResponse? = null,
    val calendarExported: Boolean? = null,
    val sort: TaskSort = TaskSort.Newest
) {
    val visibleTasks: List<Task>
        get() {
            val matching = if (statusFilter == null) tasks else tasks.filter { it.status == statusFilter }
            return when (sort) {
                TaskSort.Newest -> matching.sortedByDescending { it.createdAt }
                TaskSort.DueDate -> matching.sortedWith(
                    compareBy<Task> { it.due_date == null }.thenBy { it.due_date }.thenByDescending { it.createdAt }
                )
                TaskSort.Name -> matching.sortedBy { it.name.lowercase() }
            }
        }
}

class TasksViewModel(
    private val workspaceRepository: WorkspaceRepository,
    private val taskRepository: TaskRepository,
    private val initialWorkspaceId: Int?,
    initialAllStatuses: Boolean,
    private val calendarExporter: GoogleCalendarExporter
) : ViewModel() {

    private val _uiState = MutableStateFlow(TasksUiState(statusFilter = if (initialAllStatuses) null else TaskStatus.IN_PROGRESS))
    val uiState: StateFlow<TasksUiState> = _uiState.asStateFlow()

    init {
        loadWorkspaces()
        viewModelScope.launch {
            workspaceRepository.changes.collect {
                _uiState.first { !it.isLoadingWorkspaces && !it.isLoadingTasks && !it.isSaving }
                loadWorkspaces(preserveVisible = true).join()
            }
        }
    }

    fun selectStatusFilter(status: String?) {
        _uiState.update { it.copy(statusFilter = status) }
    }

    fun selectSort(sort: TaskSort) { _uiState.update { it.copy(sort = sort) } }

    fun loadWorkspaces(preserveVisible: Boolean = false, fromGesture: Boolean = false) =
        viewModelScope.launch {
            val previous = _uiState.value
            if (!preserveVisible) _uiState.update { it.copy(isLoadingWorkspaces = true, error = null) }
            try {
                if (fromGesture) workspaceRepository.refreshFromServer()
                val workspaces = workspaceRepository.getWorkspaces()
                val selectedId = when {
                    workspaces.isEmpty() -> null
                    workspaces.any { it.id == _uiState.value.selectedWorkspaceId } ->
                        _uiState.value.selectedWorkspaceId
                    workspaces.any { it.id == initialWorkspaceId } -> initialWorkspaceId
                    else -> workspaceRepository.selectedWorkspaceId()?.takeIf { id -> workspaces.any { it.id == id } }
                        ?: workspaces.first().id
                }
                if (preserveVisible) {
                    val tasks = if (selectedId != null) taskRepository.getTasks(selectedId) else emptyList()
                    if (_uiState.value === previous) {
                        _uiState.value = previous.copy(workspaces = workspaces, selectedWorkspaceId = selectedId, tasks = tasks)
                    }
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        workspaces = workspaces,
                        selectedWorkspaceId = selectedId,
                        isLoadingWorkspaces = false,
                        isLoadingTasks = selectedId != null,
                        isRefreshing = it.isRefreshing && selectedId != null,
                        tasks = if (it.isRefreshing && it.selectedWorkspaceId == selectedId) it.tasks else emptyList(),
                        error = null
                    )
                }
                if (selectedId != null) loadTasks(selectedId)
            } catch (exception: Exception) {
                if (exception is CancellationException) throw exception
                if (preserveVisible) return@launch
                _uiState.update {
                    it.copy(
                        isLoadingWorkspaces = false,
                        isLoadingTasks = false,
                        isRefreshing = false,
                        error = exception.message ?: "Не удалось загрузить пространства"
                    )
                }
            }
        }

    fun selectWorkspace(workspaceId: Int) {
        if (_uiState.value.isRefreshing || _uiState.value.workspaces.none { it.id == workspaceId }) return
        _uiState.update {
            it.copy(
                selectedWorkspaceId = workspaceId,
                tasks = emptyList(),
                isLoadingTasks = true,
                error = null
            )
        }
        viewModelScope.launch {
            workspaceRepository.rememberWorkspace(workspaceId)
            loadTasks(workspaceId)
        }
    }

    fun refresh() = startRefresh(fromGesture = false)

    fun refreshFromGesture() {
        startRefresh(fromGesture = true)
    }

    private fun startRefresh(fromGesture: Boolean) {
        val current = _uiState.value
        if (current.isLoadingTasks || current.isLoadingWorkspaces || current.isSaving || current.isRefreshing) return
        _uiState.update { it.copy(isRefreshing = fromGesture) }
        val workspaceId = current.selectedWorkspaceId
        if (fromGesture || workspaceId == null) loadWorkspaces(fromGesture = fromGesture)
        else {
            _uiState.update { it.copy(isLoadingTasks = true, error = null) }
            viewModelScope.launch {
            workspaceRepository.rememberWorkspace(workspaceId)
            loadTasks(workspaceId)
        }
        }
    }

    private suspend fun loadTasks(workspaceId: Int) {
        try {
            val tasks = taskRepository.getTasks(workspaceId)
            _uiState.update {
                if (it.selectedWorkspaceId == workspaceId) {
                    it.copy(tasks = tasks, isLoadingTasks = false, isRefreshing = false, error = null)
                } else {
                    it
                }
            }
        } catch (exception: Exception) {
            if (exception is CancellationException) throw exception
            _uiState.update {
                if (it.selectedWorkspaceId == workspaceId) {
                    it.copy(
                        isLoadingTasks = false,
                        isRefreshing = false,
                        error = exception.message ?: "Не удалось загрузить задачи"
                    )
                } else {
                    it
                }
            }
        }
    }

    fun createTask(request: CreateTaskRequest, googleCalendarId: Long? = null) {
        val workspaceId = _uiState.value.selectedWorkspaceId ?: return
        if (request.name.trim().length < 3) {
            _uiState.update { it.copy(error = "Название должно содержать не менее 3 символов") }
            return
        }
        if (_uiState.value.isSaving) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    operationTaskId = null,
                    operationSucceeded = false,
                    error = null
                )
            }
            try {
                val created = taskRepository.createTask(workspaceId, request)
                val event = googleCalendarId?.let { calendarExporter.export(created, it) }
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        isLoadingTasks = it.selectedWorkspaceId == workspaceId,
                        operationSucceeded = true,
                        createdTask = created,
                        calendarExported = googleCalendarId?.let { event != null }
                    )
                }
                refreshTasksAfterMutation(workspaceId)
            } catch (exception: Exception) {
                if (exception is CancellationException) throw exception
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        error = exception.message ?: "Не удалось создать задачу"
                    )
                }
            }
        }
    }

    fun editTask(taskId: Int, request: EditTaskRequest, version: Int?) {
        mutateTask(taskId) {
            taskRepository.editTask(taskId, request, version)
        }
    }

    fun deleteTask(taskId: Int, version: Int?) {
        mutateTask(taskId) {
            taskRepository.deleteTask(taskId, version)
        }
    }

    fun updateTaskStatus(taskId: Int, status: String) {
        val workspaceId = _uiState.value.selectedWorkspaceId ?: return
        val task = _uiState.value.tasks.firstOrNull { it.id == taskId } ?: return
        if (status !in setOf(TaskStatus.TODO, TaskStatus.IN_PROGRESS, TaskStatus.DONE)) return
        if (task.status == status || _uiState.value.isSaving) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    operationTaskId = taskId,
                    operationSucceeded = false,
                    error = null
                )
            }
            try {
                val response = taskRepository.updateTaskStatus(
                    taskId,
                    UpdateTaskStatusRequest(status),
                    task.version
                )
                if (response.id != taskId) {
                    throw IllegalStateException("Сервер вернул другую задачу")
                }
                _uiState.update {
                    it.copy(
                        tasks = it.tasks.map { currentTask ->
                            if (currentTask.id == response.id) {
                                currentTask.copy(status = response.status)
                            } else {
                                currentTask
                            }
                        },
                        isSaving = false,
                        operationTaskId = null,
                        operationSucceeded = true,
                        isLoadingTasks = it.selectedWorkspaceId == workspaceId
                    )
                }
                refreshTasksAfterMutation(workspaceId)
            } catch (exception: Exception) {
                if (exception is CancellationException) throw exception
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        operationTaskId = null,
                        error = exception.message ?: "Не удалось изменить статус задачи"
                    )
                }
            }
        }
    }

    private fun mutateTask(taskId: Int, action: suspend () -> Any) {
        val workspaceId = _uiState.value.selectedWorkspaceId ?: return
        if (_uiState.value.isSaving) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    operationTaskId = taskId,
                    operationSucceeded = false,
                    error = null
                )
            }
            try {
                action()
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        operationTaskId = null,
                        operationSucceeded = true,
                        isLoadingTasks = it.selectedWorkspaceId == workspaceId
                    )
                }
                refreshTasksAfterMutation(workspaceId)
            } catch (exception: Exception) {
                if (exception is CancellationException) throw exception
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        operationTaskId = null,
                        error = exception.message ?: "Не удалось изменить задачу"
                    )
                }
            }
        }
    }

    private suspend fun refreshTasksAfterMutation(workspaceId: Int) {
        try {
            val tasks = taskRepository.getTasks(workspaceId)
            _uiState.update {
                if (it.selectedWorkspaceId == workspaceId) {
                    it.copy(tasks = tasks, isLoadingTasks = false, isRefreshing = false, error = null)
                } else {
                    it
                }
            }
        } catch (exception: Exception) {
            if (exception is CancellationException) throw exception
            _uiState.update {
                if (it.selectedWorkspaceId == workspaceId) {
                    it.copy(
                        isLoadingTasks = false,
                        error = exception.message ?: "Операция выполнена, но список не удалось обновить"
                    )
                } else {
                    it
                }
            }
        }
    }

    fun consumeCreatedTask() {
        _uiState.update { it.copy(createdTask = null, calendarExported = null) }
    }

    suspend fun showCreatedTask(task: CreateTaskResponse): Task? {
        val saved = taskRepository.getTasks(task.workspaceId).find { it.id == task.id } ?: return null
        if (_uiState.value.selectedWorkspaceId != task.workspaceId) selectWorkspace(task.workspaceId)
        selectStatusFilter(saved.status)
        return saved
    }

    fun clearOperationSucceeded() {
        _uiState.update { it.copy(operationSucceeded = false) }
    }
}
