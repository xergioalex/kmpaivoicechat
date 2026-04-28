package com.xergioalex.kmpaivoicechat.voice

import kotlinx.coroutines.flow.Flow

/**
 * Continuous microphone stream used by the realtime voice session.
 * Emits raw PCM16 little-endian audio frames at [sampleRate] Hz, mono.
 *
 * Each emitted [ByteArray] is a chunk ready to be base64-encoded and sent
 * to OpenAI's realtime endpoint as `input_audio_buffer.append`.
 */
interface PcmAudioStream {
    val sampleRate: Int
    val isStreaming: Boolean
    val isAvailable: Boolean
    suspend fun start(): Flow<ByteArray>
    fun stop()
}
