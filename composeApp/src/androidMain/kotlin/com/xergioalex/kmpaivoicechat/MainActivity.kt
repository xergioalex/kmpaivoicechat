package com.xergioalex.kmpaivoicechat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.xergioalex.kmpaivoicechat.chat.OpenAIChatService
import com.xergioalex.kmpaivoicechat.chat.OpenAITranscriptionService
import com.xergioalex.kmpaivoicechat.chat.createHttpClient
import com.xergioalex.kmpaivoicechat.config.BuildConfig
import com.xergioalex.kmpaivoicechat.realtime.RealtimeVoiceClient
import com.xergioalex.kmpaivoicechat.voice.AndroidAudioRecorder
import com.xergioalex.kmpaivoicechat.voice.AndroidMicrophonePermission
import com.xergioalex.kmpaivoicechat.voice.AndroidPcmAudioPlayer
import com.xergioalex.kmpaivoicechat.voice.AndroidPcmAudioStream

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        val microphonePermission = AndroidMicrophonePermission(applicationContext)
        microphonePermission.bind(this)
        super.onCreate(savedInstanceState)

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
            audioRecorder = AndroidAudioRecorder(applicationContext),
            microphonePermission = microphonePermission,
            pcmAudioStream = AndroidPcmAudioStream(applicationContext),
            pcmAudioPlayer = AndroidPcmAudioPlayer(),
            realtimeClient = RealtimeVoiceClient(
                apiKey = BuildConfig.OPENAI_API_KEY,
                httpClient = httpClient,
            ),
        )

        setContent { App(container) }
    }
}
