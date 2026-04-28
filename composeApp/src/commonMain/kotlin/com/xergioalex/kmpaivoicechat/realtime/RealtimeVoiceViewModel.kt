package com.xergioalex.kmpaivoicechat.realtime

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xergioalex.kmpaivoicechat.voice.MicrophonePermission
import com.xergioalex.kmpaivoicechat.voice.PcmAudioPlayer
import com.xergioalex.kmpaivoicechat.voice.PcmAudioStream
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class RealtimeStatus {
    Idle, Connecting, Listening, AssistantSpeaking, Error
}

data class RealtimeUiState(
    val status: RealtimeStatus = RealtimeStatus.Idle,
    val transcript: String = "",
    val lastUserUtterance: String = "",
    val errorMessage: String? = null,
)

class RealtimeVoiceViewModel(
    private val client: RealtimeVoiceClient,
    private val microphone: PcmAudioStream,
    private val player: PcmAudioPlayer,
    private val permission: MicrophonePermission,
) : ViewModel() {

    private val _state = MutableStateFlow(RealtimeUiState())
    val state: StateFlow<RealtimeUiState> = _state.asStateFlow()

    val isAvailable: Boolean
        get() = microphone.isAvailable || permission !is com.xergioalex.kmpaivoicechat.voice.AlwaysGrantedMicrophonePermission

    private var eventsJob: Job? = null
    private var captureJob: Job? = null

    fun toggleSession() {
        when (_state.value.status) {
            RealtimeStatus.Idle, RealtimeStatus.Error -> startSession()
            RealtimeStatus.Connecting -> {} // ignore taps mid-handshake
            RealtimeStatus.Listening, RealtimeStatus.AssistantSpeaking -> stopSession()
        }
    }

    private fun startSession() {
        _state.update { it.copy(status = RealtimeStatus.Connecting, transcript = "", errorMessage = null) }
        viewModelScope.launch {
            val granted = permission.isGranted() || permission.request()
            if (!granted) {
                _state.update {
                    it.copy(status = RealtimeStatus.Error, errorMessage = "Microphone permission was not granted.")
                }
                return@launch
            }
            eventsJob = launch { observeEvents() }
            client.connect()
            try {
                player.start()
                val flow = microphone.start()
                _state.update { it.copy(status = RealtimeStatus.Listening) }
                captureJob = launch {
                    flow.collect { chunk -> client.sendAudioChunk(chunk) }
                }
            } catch (e: Throwable) {
                _state.update { it.copy(status = RealtimeStatus.Error, errorMessage = e.message) }
                stopSession()
            }
        }
    }

    private suspend fun observeEvents() {
        client.events.collect { event ->
            when (event) {
                is RealtimeEvent.SessionReady -> {
                    if (_state.value.status == RealtimeStatus.Connecting) {
                        _state.update { it.copy(status = RealtimeStatus.Listening) }
                    }
                }
                is RealtimeEvent.AssistantStartedResponse ->
                    _state.update { it.copy(status = RealtimeStatus.AssistantSpeaking) }
                is RealtimeEvent.AssistantAudioChunk -> player.enqueue(event.pcm)
                is RealtimeEvent.AssistantTranscriptDelta ->
                    _state.update { it.copy(transcript = it.transcript + event.text) }
                is RealtimeEvent.UserTranscript ->
                    _state.update { it.copy(lastUserUtterance = event.text) }
                is RealtimeEvent.AssistantDone ->
                    _state.update {
                        if (it.status == RealtimeStatus.AssistantSpeaking) it.copy(status = RealtimeStatus.Listening)
                        else it
                    }
                is RealtimeEvent.Failure -> _state.update {
                    it.copy(status = RealtimeStatus.Error, errorMessage = event.message)
                }
                is RealtimeEvent.Disconnected -> _state.update {
                    if (it.status == RealtimeStatus.Error) it
                    else it.copy(status = RealtimeStatus.Idle)
                }
                else -> {}
            }
        }
    }

    fun stopSession() {
        viewModelScope.launch {
            captureJob?.cancel()
            captureJob = null
            microphone.stop()
            player.stop()
            client.disconnect()
            eventsJob?.cancel()
            eventsJob = null
            _state.update {
                if (it.status == RealtimeStatus.Error) it
                else it.copy(status = RealtimeStatus.Idle)
            }
        }
    }

    override fun onCleared() {
        captureJob?.cancel()
        microphone.stop()
        player.stop()
        client.shutdown()
    }
}
