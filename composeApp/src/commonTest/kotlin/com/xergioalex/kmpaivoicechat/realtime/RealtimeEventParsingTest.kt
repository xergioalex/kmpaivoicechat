package com.xergioalex.kmpaivoicechat.realtime

import com.xergioalex.kmpaivoicechat.chat.ChatJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RealtimeEventParsingTest {

    @Test
    fun parses_session_created_envelope() {
        val payload = """{"type":"session.created","event_id":"abc-1"}"""
        val envelope = ChatJson.decodeFromString(IncomingEnvelope.serializer(), payload)
        assertEquals("session.created", envelope.type)
        assertEquals("abc-1", envelope.eventId)
        assertNull(envelope.delta)
        assertNull(envelope.error)
    }

    @Test
    fun parses_audio_delta_with_base64() {
        val payload = """{"type":"response.audio.delta","delta":"AAEC"}"""
        val envelope = ChatJson.decodeFromString(IncomingEnvelope.serializer(), payload)
        assertEquals("response.audio.delta", envelope.type)
        assertEquals("AAEC", envelope.delta)
    }

    @Test
    fun parses_user_transcript_completed() {
        val payload = """{"type":"conversation.item.input_audio_transcription.completed","transcript":"Hello there"}"""
        val envelope = ChatJson.decodeFromString(IncomingEnvelope.serializer(), payload)
        assertEquals("Hello there", envelope.transcript)
    }

    @Test
    fun parses_error_envelope() {
        val payload = """{"type":"error","error":{"message":"rate limit exceeded","type":"rate_limit","code":"429"}}"""
        val envelope = ChatJson.decodeFromString(IncomingEnvelope.serializer(), payload)
        assertEquals("error", envelope.type)
        assertEquals("rate limit exceeded", envelope.error?.message)
        assertEquals("rate_limit", envelope.error?.type)
    }

    @Test
    fun ignores_unknown_fields() {
        val payload = """{"type":"response.created","new_field":"future-shape","extra":42}"""
        val envelope = ChatJson.decodeFromString(IncomingEnvelope.serializer(), payload)
        assertEquals("response.created", envelope.type)
    }

    @Test
    fun outgoing_session_update_has_required_fields() {
        val payload = RealtimeOutgoing.sessionUpdate(instructions = "Be brief.")
        val text = ChatJson.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            payload,
        )
        assertTrue("session.update" in text)
        assertTrue("server_vad" in text)
        assertTrue("pcm16" in text)
        assertTrue("Be brief." in text)
    }

    @Test
    fun outgoing_audio_buffer_append_carries_base64_payload() {
        val payload = RealtimeOutgoing.audioBufferAppend("AAEC")
        val text = ChatJson.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            payload,
        )
        assertTrue("input_audio_buffer.append" in text)
        assertTrue("AAEC" in text)
    }
}
