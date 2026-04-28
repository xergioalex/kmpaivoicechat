package com.xergioalex.kmpaivoicechat.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TranscriptionResponseParsingTest {

    @Test
    fun parses_simple_transcription_response() {
        val payload = """{"text":"Hola, ¿cómo estás?"}"""
        val parsed = ChatJson.decodeFromString(TranscriptionResponse.serializer(), payload)
        assertEquals("Hola, ¿cómo estás?", parsed.text)
    }

    @Test
    fun parses_response_with_extra_fields() {
        val payload = """{"text":"hi","language":"en","duration":1.2}"""
        val parsed = ChatJson.decodeFromString(TranscriptionResponse.serializer(), payload)
        assertEquals("hi", parsed.text)
    }

    @Test
    fun parses_response_with_empty_text() {
        val payload = """{"text":""}"""
        val parsed = ChatJson.decodeFromString(TranscriptionResponse.serializer(), payload)
        assertTrue(parsed.text.isEmpty())
    }
}
