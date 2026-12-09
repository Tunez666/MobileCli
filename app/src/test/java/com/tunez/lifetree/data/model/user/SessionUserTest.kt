package com.tunez.lifetree.data.model.user

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionUserTest {

    @Test
    fun parsesBackendAuthMeResponse() {
        val user = Json.decodeFromString<SessionUser>(
            """{"userId":7,"username":"tunez","email":"user@example.com"}"""
        )

        assertEquals(7, user.userId)
        assertEquals("tunez", user.username)
        assertEquals("user@example.com", user.email)
    }
}