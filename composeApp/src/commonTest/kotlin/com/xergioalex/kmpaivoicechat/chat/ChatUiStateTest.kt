package com.xergioalex.kmpaivoicechat.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatUiStateTest {

    @Test
    fun default_state_is_empty_idle_and_errorless() {
        val state = ChatUiState()
        assertTrue(state.messages.isEmpty())
        assertEquals("", state.input)
        assertFalse(state.isLoading)
        assertNull(state.error)
    }

    @Test
    fun copying_state_preserves_unset_fields() {
        val initial = ChatUiState(input = "hi")
        val updated = initial.copy(isLoading = true)
        assertEquals("hi", updated.input)
        assertTrue(updated.isLoading)
    }
}
