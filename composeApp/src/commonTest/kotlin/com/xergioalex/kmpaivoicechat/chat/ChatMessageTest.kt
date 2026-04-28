package com.xergioalex.kmpaivoicechat.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ChatMessageTest {

    @Test
    fun chat_message_keeps_role_and_content() {
        val msg = ChatMessage(id = "1", role = ChatRole.User, content = "hi")
        assertEquals(ChatRole.User, msg.role)
        assertEquals("hi", msg.content)
        assertEquals("1", msg.id)
    }

    @Test
    fun chat_messages_with_different_ids_are_not_equal() {
        val a = ChatMessage(id = "1", role = ChatRole.User, content = "hi")
        val b = ChatMessage(id = "2", role = ChatRole.User, content = "hi")
        assertNotEquals(a, b)
    }
}
