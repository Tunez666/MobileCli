package com.tunez.lifetree.data.model.workspace

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkspaceRenameTest {
    @Test
    fun requestOnlySendsName() {
        assertEquals(
            """{"name":"Работа"}""",
            Json.encodeToString(WorkspaceRenameRequest("Работа"))
        )
    }

    @Test
    fun parsesPatchResponseWithoutUserId() {
        val json = Json { ignoreUnknownKeys = true }
        val response = json.decodeFromString<WorkspaceUpdateResponse>(
            """
            {
                "id": 7,
                "name": "Работа",
                "description": "План",
                "createdAt": "2026-01-01",
                "updatedAt": "2026-01-02"
            }
            """.trimIndent()
        )

        assertEquals(WorkspaceUpdateResponse(7, "Работа", "2026-01-02"), response)
    }
}
