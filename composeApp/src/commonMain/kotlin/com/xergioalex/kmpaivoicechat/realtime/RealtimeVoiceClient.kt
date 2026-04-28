package com.xergioalex.kmpaivoicechat.realtime

import com.xergioalex.kmpaivoicechat.chat.ChatJson
import com.xergioalex.kmpaivoicechat.chat.OpenAIConfig
import com.xergioalex.kmpaivoicechat.voice.fromBase64
import com.xergioalex.kmpaivoicechat.voice.toBase64
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.headers
import io.ktor.client.request.url
import io.ktor.http.HttpHeaders
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/**
 * Wraps the OpenAI Realtime websocket. Lifecycle: [connect] opens the socket
 * and emits [RealtimeEvent.Connected] / [RealtimeEvent.SessionReady]. Audio
 * chunks captured from the microphone are pushed via [sendAudioChunk]. The
 * server's audio deltas come back through the [events] flow as
 * [RealtimeEvent.AssistantAudioChunk] (raw PCM16 LE 24kHz mono).
 */
class RealtimeVoiceClient(
    private val apiKey: String,
    private val httpClient: HttpClient,
    private val model: String = OpenAIConfig.OPENAI_REALTIME_MODEL,
    private val instructions: String = OpenAIConfig.REALTIME_INSTRUCTIONS,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _events = MutableSharedFlow<RealtimeEvent>(
        replay = 0,
        extraBufferCapacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: Flow<RealtimeEvent> = _events.asSharedFlow()

    private var session: DefaultClientWebSocketSession? = null
    private var receiverJob: Job? = null
    private val sessionReady = CompletableDeferred<Unit>()

    suspend fun connect() {
        if (session != null) return
        if (apiKey.isBlank()) {
            _events.tryEmit(RealtimeEvent.Failure("Missing OpenAI API key."))
            return
        }
        val ws = try {
            httpClient.webSocketSession {
                url("${OpenAIConfig.REALTIME_WS_URL}?model=$model")
                headers {
                    append(HttpHeaders.Authorization, "Bearer $apiKey")
                    append("OpenAI-Beta", "realtime=v1")
                }
            }
        } catch (e: Throwable) {
            _events.tryEmit(RealtimeEvent.Failure("Could not open realtime websocket: ${e.message}"))
            return
        }
        session = ws
        _events.tryEmit(RealtimeEvent.Connected)
        receiverJob = scope.launch { listen(ws) }
        sendJson(RealtimeOutgoing.sessionUpdate(instructions))
    }

    /** Pushes a raw PCM16 LE 24kHz mono chunk to the server (will be base64-wrapped). */
    suspend fun sendAudioChunk(pcm: ByteArray) {
        if (pcm.isEmpty()) return
        sendJson(RealtimeOutgoing.audioBufferAppend(pcm.toBase64()))
    }

    suspend fun disconnect() {
        receiverJob?.cancel()
        receiverJob = null
        session?.let {
            runCatching { it.close() }
        }
        session = null
        _events.tryEmit(RealtimeEvent.Disconnected)
    }

    fun shutdown() {
        scope.cancel()
    }

    private suspend fun sendJson(payload: JsonObject) {
        val ws = session ?: return
        runCatching { ws.send(Frame.Text(ChatJson.encodeToString(JsonObject.serializer(), payload))) }
            .onFailure { _events.tryEmit(RealtimeEvent.Failure("Send failed: ${it.message}")) }
    }

    private suspend fun listen(ws: DefaultClientWebSocketSession) {
        try {
            for (frame in ws.incoming) {
                if (frame !is Frame.Text) continue
                val text = frame.readText()
                handleEvent(text)
            }
            _events.tryEmit(RealtimeEvent.Disconnected)
        } catch (e: Throwable) {
            _events.tryEmit(RealtimeEvent.Failure("Receive failed: ${e.message}"))
            _events.tryEmit(RealtimeEvent.Disconnected)
        }
    }

    private fun handleEvent(json: String) {
        val envelope = runCatching {
            ChatJson.decodeFromString(IncomingEnvelope.serializer(), json)
        }.getOrNull() ?: return

        when (envelope.type) {
            "session.created", "session.updated" -> {
                if (!sessionReady.isCompleted) sessionReady.complete(Unit)
                _events.tryEmit(RealtimeEvent.SessionReady)
            }
            "input_audio_buffer.speech_started" ->
                _events.tryEmit(RealtimeEvent.UserStartedSpeaking)
            "input_audio_buffer.speech_stopped" ->
                _events.tryEmit(RealtimeEvent.UserStoppedSpeaking)
            "response.created" ->
                _events.tryEmit(RealtimeEvent.AssistantStartedResponse)
            "response.audio.delta" -> envelope.delta?.let { b64 ->
                runCatching { b64.fromBase64() }
                    .getOrNull()
                    ?.let { _events.tryEmit(RealtimeEvent.AssistantAudioChunk(it)) }
            }
            "response.audio_transcript.delta" -> envelope.delta?.let {
                _events.tryEmit(RealtimeEvent.AssistantTranscriptDelta(it))
            }
            "conversation.item.input_audio_transcription.completed" ->
                envelope.transcript?.takeIf { it.isNotBlank() }?.let {
                    _events.tryEmit(RealtimeEvent.UserTranscript(it))
                }
            "response.audio.done", "response.done" ->
                _events.tryEmit(RealtimeEvent.AssistantDone)
            "error" -> envelope.error?.message?.let {
                _events.tryEmit(RealtimeEvent.Failure(it))
            }
        }
    }
}
