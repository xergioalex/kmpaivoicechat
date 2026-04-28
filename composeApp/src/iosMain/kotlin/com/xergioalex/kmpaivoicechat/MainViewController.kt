package com.xergioalex.kmpaivoicechat

import androidx.compose.ui.window.ComposeUIViewController
import com.xergioalex.kmpaivoicechat.chat.OpenAIChatService
import com.xergioalex.kmpaivoicechat.chat.OpenAITranscriptionService
import com.xergioalex.kmpaivoicechat.chat.createHttpClient
import com.xergioalex.kmpaivoicechat.config.BuildConfig
import com.xergioalex.kmpaivoicechat.realtime.RealtimeVoiceClient
import com.xergioalex.kmpaivoicechat.voice.IosAudioRecorder
import com.xergioalex.kmpaivoicechat.voice.IosMicrophonePermission
import com.xergioalex.kmpaivoicechat.voice.IosPcmAudioPlayer
import com.xergioalex.kmpaivoicechat.voice.IosPcmAudioStream

private val container by lazy {
    val httpClient = createHttpClient()
    AppContainer(
        chatService = OpenAIChatService(
            apiKey = BuildConfig.OPENAI_API_KEY,
            httpClient = httpClient,
        ),
        transcriptionService = OpenAITranscriptionService(
            apiKey = BuildConfig.OPENAI_API_KEY,
            httpClient = httpClient,
        ),
        audioRecorder = IosAudioRecorder(),
        microphonePermission = IosMicrophonePermission(),
        pcmAudioStream = IosPcmAudioStream(),
        pcmAudioPlayer = IosPcmAudioPlayer(),
        realtimeClient = RealtimeVoiceClient(
            apiKey = BuildConfig.OPENAI_API_KEY,
            httpClient = httpClient,
        ),
    )
}

fun MainViewController() = ComposeUIViewController { App(container) }
