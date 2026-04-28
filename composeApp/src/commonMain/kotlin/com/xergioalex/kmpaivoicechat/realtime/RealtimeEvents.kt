package com.xergioalex.kmpaivoicechat.realtime

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Outgoing client → server payloads for the OpenAI Realtime API. Only the
 * subset used by this demo is modeled. Each helper returns a [JsonObject]
 * ready to be serialized.
 */
internal object RealtimeOutgoing {
    fun sessionUpdate(
        instructions: String,
        voice: String = "alloy",
    ): JsonObject = buildJsonObject {
        put("type", "session.update")
        putJsonObject("session") {
            put("instructions", instructions)
            put("voice", voice)
            put("modalities", buildJsonArray { add(JsonPrimitive("audio")); add(JsonPrimitive("text")) })
            put("input_audio_format", "pcm16")
            put("output_audio_format", "pcm16")
            putJsonObject("turn_detection") {
                put("type", "server_vad")
                put("threshold", 0.5)
                put("prefix_padding_ms", 300)
                put("silence_duration_ms", 600)
            }
            putJsonObject("input_audio_transcription") {
                put("model", "whisper-1")
            }
        }
    }

    fun audioBufferAppend(base64Pcm: String): JsonObject = buildJsonObject {
        put("type", "input_audio_buffer.append")
        put("audio", base64Pcm)
    }

    fun audioBufferCommit(): JsonObject = buildJsonObject {
        put("type", "input_audio_buffer.commit")
    }

    fun responseCreate(): JsonObject = buildJsonObject {
        put("type", "response.create")
    }
}

@Serializable
internal data class IncomingEnvelope(
    val type: String,
    @SerialName("event_id") val eventId: String? = null,
    val delta: String? = null,
    val transcript: String? = null,
    val response: JsonElement? = null,
    val item: JsonElement? = null,
    val error: IncomingError? = null,
)

@Serializable
internal data class IncomingError(
    val message: String? = null,
    val type: String? = null,
    val code: String? = null,
)

/** High-level events surfaced to the UI. */
sealed interface RealtimeEvent {
    data object Connected : RealtimeEvent
    data object SessionReady : RealtimeEvent
    data object UserStartedSpeaking : RealtimeEvent
    data object UserStoppedSpeaking : RealtimeEvent
    data object AssistantStartedResponse : RealtimeEvent
    data class AssistantAudioChunk(val pcm: ByteArray) : RealtimeEvent {
        override fun equals(other: Any?): Boolean =
            other is AssistantAudioChunk && pcm.contentEquals(other.pcm)
        override fun hashCode(): Int = pcm.contentHashCode()
    }
    data class AssistantTranscriptDelta(val text: String) : RealtimeEvent
    data class UserTranscript(val text: String) : RealtimeEvent
    data object AssistantDone : RealtimeEvent
    data class Failure(val message: String) : RealtimeEvent
    data object Disconnected : RealtimeEvent
}
