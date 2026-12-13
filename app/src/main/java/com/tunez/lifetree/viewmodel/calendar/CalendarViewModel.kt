package com.tunez.lifetree.viewmodel.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tunez.lifetree.data.model.task.Task
import com.tunez.lifetree.data.model.workspace.Workspace
import com.tunez.lifetree.data.repository.TaskRepository
import com.tunez.lifetree.data.repository.WorkspaceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class CalendarUiState(
    val workspaces: List<Workspace> = emptyList(),
    val workspaceId: Int? = null,
    val tasks: List<Task> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null
)

class CalendarViewModel(
    private val workspaces: WorkspaceRepository,
    private val tasks: TaskRepository,
    private val initialWorkspaceId: Int?
) : ViewModel() {
    private val _state = MutableStateFlow(CalendarUiState())
    val state = _state.asStateFlow()
    private val reads = Mutex()

    init {
        viewModelScope.launch { workspaces.changes.collect { load() } }
    }

    fun selectWorkspace(id: Int) {
        val current = _state.value
        if (current.workspaceId == id || current.workspaces.none { it.id == id }) return
        _state.value = current.copy(workspaceId = id, tasks = emptyList(), loading = true, error = null)
        viewModelScope.launch {
            workspaces.rememberWorkspace(id)
            load()
        }
    }

    fun refresh() {
        if (_state.value.refreshing) return
        _state.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            try {
                workspaces.refreshFromServer()
                load()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.update { it.copy(error = "Не удалось обновить календарь") }
            } finally {
                _state.update { it.copy(refreshing = false) }
            }
        }
    }

    fun retry() {
        viewModelScope.launch { load() }
    }

    private suspend fun load() = reads.withLock {
        val current = _state.value
        try {
            val available = workspaces.getWorkspaces()
            val requested = current.workspaceId ?: initialWorkspaceId
            val selected = available.find { it.id == requested }
                ?: workspaces.selectedWorkspaceId()?.let { saved -> available.find { it.id == saved } }
                ?: available.firstOrNull()
            val list = selected?.let { tasks.getTasks(it.id) }.orEmpty()
            _state.update {
                if (it.workspaceId == current.workspaceId) {
                    it.copy(workspaces = available, workspaceId = selected?.id, tasks = list, loading = false, error = null)
                } else it
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            _state.update {
                if (it.workspaceId == current.workspaceId) it.copy(loading = false, error = "Не удалось загрузить календарь")
                else it
            }
        }
    }
}

class CalendarViewModelFactory(
    private val workspaces: WorkspaceRepository,
    private val tasks: TaskRepository,
    private val initialWorkspaceId: Int?
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass == CalendarViewModel::class.java)
        return CalendarViewModel(workspaces, tasks, initialWorkspaceId) as T
    }
}
