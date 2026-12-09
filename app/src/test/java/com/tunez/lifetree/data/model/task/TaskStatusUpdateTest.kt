package com.tunez.lifetree.data.model.task

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class TaskStatusUpdateTest {

    @Test
    fun requestUsesBackendStatusFieldAndValue() {
        val request = UpdateTaskStatusRequest(TaskStatus.IN_PROGRESS)

        assertEquals("""{"status":"in_progress"}""", Json.encodeToString(request))
    }

    @Test
    fun responseParsesBackendUpdateShape() {
        val response = Json.decodeFromString<UpdateTaskStatusResponse>(
            """{"message":"Статус задачи успешно обновлен","id":5,"status":"done"}"""
        )

        assertEquals(5, response.id)
        assertEquals(TaskStatus.DONE, response.status)
    }
}