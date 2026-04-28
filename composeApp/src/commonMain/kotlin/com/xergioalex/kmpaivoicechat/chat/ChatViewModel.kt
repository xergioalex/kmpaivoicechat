package com.xergioalex.kmpaivoicechat.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xergioalex.kmpaivoicechat.voice.AudioRecorder
import com.xergioalex.kmpaivoicechat.voice.AudioRecorderException
import com.xergioalex.kmpaivoicechat.voice.MicrophonePermission
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

class ChatViewModel(
    private val chatService: OpenAIChatService,
    private val transcriptionService: OpenAITranscriptionService? = null,
    private val audioRecorder: AudioRecorder? = null,
    private val microphonePermission: MicrophonePermission? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var idCounter: Long = 0L
    private var recordingTimerJob: Job? = null

    val voiceMessagesAvailable: Boolean
        get() = transcriptionService != null && audioRecorder != null && (audioRecorder.isAvailable || microphonePermission != null)

    fun onInputChange(value: String) {
        _state.update { it.copy(input = value) }
    }

    fun send() {
        val current = _state.value
        val trimmed = current.input.trim()
        if (trimmed.isEmpty() || current.isLoading || current.isRecording || current.isTranscribing) return

        val historyForRequest = current.messages
        val userMessage = ChatMessage(id = nextId(), role = ChatRole.User, content = trimmed)
        _state.update {
            it.copy(
                messages = it.messages + userMessage,
                input = "",
                isLoading = true,
                error = null,
            )
        }
        viewModelScope.launch { sendUserMessage(historyForRequest, trimmed) }
    }

    fun startRecording() {
        val recorder = audioRecorder ?: return
        val permission = microphonePermission ?: return
        if (_state.value.isRecording || _state.value.isTranscribing || _state.value.isLoading) return

        viewModelScope.launch {
            val granted = permission.isGranted() || permission.request()
            if (!granted) {
                _state.update { it.copy(error = "Microphone permission was not granted.") }
                return@launch
            }
            try {
                recorder.start()
                _state.update { it.copy(isRecording = true, recordingMillis = 0L, error = null) }
                recordingTimerJob = launch {
                    val mark = TimeSource.Monotonic.markNow()
                    while (recorder.isRecording) {
                        _state.update { it.copy(recordingMillis = mark.elapsedNow().inWholeMilliseconds) }
                        delay(200)
                    }
                }
            } catch (e: AudioRecorderException) {
                _state.update { it.copy(error = e.message ?: "Could not start recording") }
            }
        }
    }

    fun stopRecordingAndSend() {
        val recorder = audioRecorder ?: return
        val service = transcriptionService ?: return
        if (!_state.value.isRecording) return

        viewModelScope.launch {
            val historyForRequest: List<ChatMessage>
            val userText: String
            try {
                val audio = recorder.stop()
                recordingTimerJob?.cancel()
                recordingTimerJob = null
                if (audio.bytes.isEmpty() || audio.durationMillis < 250) {
                    _state.update {
                        it.copy(
                            isRecording = false,
                            recordingMillis = 0L,
                            error = "Recording was too short.",
                        )
                    }
                    return@launch
                }
                _state.update {
                    it.copy(isRecording = false, recordingMillis = 0L, isTranscribing = true)
                }
                val transcript = service.transcribe(audio).trim()
                if (transcript.isBlank()) {
                    _state.update {
                        it.copy(isTranscribing = false, error = "We couldn't understand the audio.")
                    }
                    return@launch
                }
                val userMessage = ChatMessage(id = nextId(), role = ChatRole.User, content = transcript)
                historyForRequest = _state.value.messages
                userText = transcript
                _state.update {
                    it.copy(
                        messages = it.messages + userMessage,
                        isTranscribing = false,
                        isLoading = true,
                        error = null,
                    )
                }
            } catch (e: OpenAIException) {
                _state.update {
                    it.copy(
                        isRecording = false,
                        isTranscribing = false,
                        recordingMillis = 0L,
                        error = friendlyMessage(e),
                    )
                }
                return@launch
            } catch (e: AudioRecorderException) {
                _state.update {
                    it.copy(
                        isRecording = false,
                        isTranscribing = false,
                        recordingMillis = 0L,
                        error = e.message ?: "Could not stop recording.",
                    )
                }
                return@launch
            } catch (e: Throwable) {
                _state.update {
                    it.copy(
                        isRecording = false,
                        isTranscribing = false,
                        recordingMillis = 0L,
                        error = "Something went wrong while processing the audio.",
                    )
                }
                return@launch
            }
            sendUserMessage(historyForRequest, userText)
        }
    }

    fun cancelRecording() {
        val recorder = audioRecorder ?: return
        if (!_state.value.isRecording) return
        recorder.cancel()
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        _state.update { it.copy(isRecording = false, recordingMillis = 0L) }
    }

    private suspend fun sendUserMessage(history: List<ChatMessage>, userText: String) {
        try {
            val reply = chatService.sendMessage(history = history, userMessage = userText)
            val assistant = ChatMessage(id = nextId(), role = ChatRole.Assistant, content = reply)
            _state.update { it.copy(messages = it.messages + assistant, isLoading = false, error = null) }
        } catch (e: OpenAIException) {
            _state.update { it.copy(isLoading = false, error = friendlyMessage(e)) }
        } catch (e: Throwable) {
            _state.update {
                it.copy(
                    isLoading = false,
                    error = "Something went wrong while contacting OpenAI. Please try again.",
                )
            }
        }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    private fun nextId(): String = (++idCounter).toString()

    private fun friendlyMessage(e: OpenAIException): String = when (e) {
        OpenAIException.MissingApiKey ->
            "Missing OpenAI API key. Please configure it before running the demo."
        is OpenAIException.HttpError -> when (e.statusCode) {
            401 -> "OpenAI returned 401 Unauthorized. Check your API key."
            429 -> "OpenAI rate-limited the request. Try again in a moment."
            else -> "OpenAI returned an error (${e.statusCode}). Check your API key or model configuration."
        }
        is OpenAIException.NetworkError ->
            "Something went wrong while contacting OpenAI. Please try again."
        is OpenAIException.ApiError -> e.message ?: "OpenAI returned an error."
        OpenAIException.EmptyResponse -> "OpenAI returned an empty response."
    }
}
