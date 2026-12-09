package com.tunez.lifetree.data.model.task

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskStatusTest {

    @Test
    fun onlyUnfinishedStatusesAreOpen() {
        assertTrue(task(TaskStatus.TODO).isOpen())
        assertTrue(task(TaskStatus.IN_PROGRESS).isOpen())
        assertFalse(task(TaskStatus.DONE).isOpen())
        assertFalse(task("unknown").isOpen())
    }

    private fun task(status: String) = Task(
        id = 1,
        name = "Тестовая задача",
        status = status
    )
}