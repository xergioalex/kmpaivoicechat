package com.xergioalex.kmpaivoicechat

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.xergioalex.kmpaivoicechat.chat.OpenAIChatService
import com.xergioalex.kmpaivoicechat.chat.OpenAITranscriptionService
import com.xergioalex.kmpaivoicechat.chat.createHttpClient
import com.xergioalex.kmpaivoicechat.config.BuildConfig
import com.xergioalex.kmpaivoicechat.realtime.RealtimeVoiceClient
import com.xergioalex.kmpaivoicechat.voice.AlwaysGrantedMicrophonePermission
import com.xergioalex.kmpaivoicechat.voice.WebAudioRecorder
import com.xergioalex.kmpaivoicechat.voice.WebPcmAudioPlayer
import com.xergioalex.kmpaivoicechat.voice.WebPcmAudioStream

@OptIn(ExperimentalComposeUiApi::class)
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
        audioRecorder = WebAudioRecorder(),
        microphonePermission = AlwaysGrantedMicrophonePermission,
        pcmAudioStream = WebPcmAudioStream(),
        pcmAudioPlayer = WebPcmAudioPlayer(),
        realtimeClient = RealtimeVoiceClient(
            apiKey = BuildConfig.OPENAI_API_KEY,
            httpClient = httpClient,
        ),
    )
    ComposeViewport { App(container) }
}
