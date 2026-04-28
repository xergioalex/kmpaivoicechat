package com.xergioalex.kmpaivoicechat

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.xergioalex.kmpaivoicechat.chat.OpenAIChatService
import com.xergioalex.kmpaivoicechat.chat.OpenAITranscriptionService
import com.xergioalex.kmpaivoicechat.chat.createHttpClient
import com.xergioalex.kmpaivoicechat.config.BuildConfig
import com.xergioalex.kmpaivoicechat.realtime.RealtimeVoiceClient
import com.xergioalex.kmpaivoicechat.voice.AlwaysGrantedMicrophonePermission
import com.xergioalex.kmpaivoicechat.voice.JvmAudioRecorder
import com.xergioalex.kmpaivoicechat.voice.JvmPcmAudioPlayer
import com.xergioalex.kmpaivoicechat.voice.JvmPcmAudioStream

fun main() {
    val httpClient = createHttpClient()
    val container = AppContainer(
        chatService = OpenAIChatService(
            apiKey = BuildConfig.OPENAI_API_KEY,
            httpClient = httpClient,
        ),
        transcriptionService = OpenAITranscriptionService(
            apiKey = BuildConfig.OPENAI_API_KEY,
            httpClient = httpClient,
        ),
        audioRecorder = JvmAudioRecorder(),
        microphonePermission = AlwaysGrantedMicrophonePermission,
        pcmAudioStream = JvmPcmAudioStream(),
        pcmAudioPlayer = JvmPcmAudioPlayer(),
        realtimeClient = RealtimeVoiceClient(
            apiKey = BuildConfig.OPENAI_API_KEY,
            httpClient = httpClient,
        ),
    )
    application {
        val state = rememberWindowState(size = DpSize(1100.dp, 720.dp))
        Window(
            onCloseRequest = ::exitApplication,
            state = state,
            // FORK-RENAME: window title is user-visible on Desktop. See docs/FORK_CUSTOMIZATION.md.
            title = "KMP AI Voice Chat",
        ) {
            App(container)
        }
    }
}
