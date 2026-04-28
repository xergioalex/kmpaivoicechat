package com.xergioalex.kmpaivoicechat.voice

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

private const val UNSUPPORTED =
    "Voice features are not supported on the Web target in this demo. " +
        "Run the app on Android, iOS or Desktop to use the microphone."

class WebAudioRecorder : AudioRecorder {
    override val isRecording: Boolean = false
    override val isAvailable: Boolean = false
    override suspend fun start(): Boolean = throw AudioRecorderException(UNSUPPORTED)
    override suspend fun stop(): RecordedAudio = throw AudioRecorderException(UNSUPPORTED)
    override fun cancel() {}
}

class WebPcmAudioStream : PcmAudioStream {
    override val sampleRate: Int = 24_000
    override val isStreaming: Boolean = false
    override val isAvailable: Boolean = false
    override suspend fun start(): Flow<ByteArray> { throw AudioRecorderException(UNSUPPORTED) }
    override fun stop() {}
}

class WebPcmAudioPlayer : PcmAudioPlayer {
    override val sampleRate: Int = 24_000
    override val isAvailable: Boolean = false
    override fun start() {}
    override fun enqueue(chunk: ByteArray) {}
    override fun stop() {}
}
