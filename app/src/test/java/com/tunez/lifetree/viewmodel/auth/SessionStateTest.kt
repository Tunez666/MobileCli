package com.tunez.lifetree.viewmodel.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionStateTest {

    @Test
    fun onlyUnauthorizedResponseInvalidatesSession() {
        assertTrue(isInvalidSessionStatus(401))
        assertFalse(isInvalidSessionStatus(null))
        assertFalse(isInvalidSessionStatus(403))
        assertFalse(isInvalidSessionStatus(500))
    }
}