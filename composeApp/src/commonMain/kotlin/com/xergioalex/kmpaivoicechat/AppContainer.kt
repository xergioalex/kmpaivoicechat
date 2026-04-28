package com.xergioalex.kmpaivoicechat

import com.xergioalex.kmpaivoicechat.chat.OpenAIChatService
import com.xergioalex.kmpaivoicechat.chat.OpenAITranscriptionService
import com.xergioalex.kmpaivoicechat.realtime.RealtimeVoiceClient
import com.xergioalex.kmpaivoicechat.voice.AudioRecorder
import com.xergioalex.kmpaivoicechat.voice.MicrophonePermission
import com.xergioalex.kmpaivoicechat.voice.PcmAudioPlayer
import com.xergioalex.kmpaivoicechat.voice.PcmAudioStream

data class AppContainer(
    val chatService: OpenAIChatService,
    val transcriptionService: OpenAITranscriptionService,
    val audioRecorder: AudioRecorder,
    val microphonePermission: MicrophonePermission,
    val pcmAudioStream: PcmAudioStream,
    val pcmAudioPlayer: PcmAudioPlayer,
    val realtimeClient: RealtimeVoiceClient,
)
