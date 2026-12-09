package com.tunez.lifetree.viewmodel.tasks

import com.tunez.lifetree.data.model.task.Task
import com.tunez.lifetree.data.model.task.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class TasksUiStateTest {
    private val todo = Task(id = 1, name = "К выполнению", status = TaskStatus.TODO)
    private val active = Task(id = 2, name = "В процессе", status = TaskStatus.IN_PROGRESS)
    private val done = Task(id = 3, name = "Выполнена", status = TaskStatus.DONE)
    private val state = TasksUiState(tasks = listOf(todo, active, done))

    @Test
    fun defaultFilterShowsInProgressTasks() {
        assertEquals(listOf(active), state.visibleTasks)
    }

    @Test
    fun selectingStatusFiltersTheSameTaskList() {
        assertEquals(listOf(todo), state.copy(statusFilter = TaskStatus.TODO).visibleTasks)
        assertEquals(listOf(done), state.copy(statusFilter = TaskStatus.DONE).visibleTasks)
        assertEquals(state.tasks, state.copy(statusFilter = null).visibleTasks)
    }

    @Test
    fun refreshedTasksRetainTheSelectedFilter() {
        val completed = active.copy(status = TaskStatus.DONE)
        val newActive = todo.copy(status = TaskStatus.IN_PROGRESS)

        assertEquals(emptyList<Task>(), state.copy(tasks = listOf(todo, completed)).visibleTasks)
        assertEquals(listOf(newActive), state.copy(tasks = listOf(newActive, completed)).visibleTasks)
    }
}
