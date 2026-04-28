package com.xergioalex.kmpaivoicechat.voice

/**
 * Records a single voice clip. Used for the push-to-talk message flow that
 * uploads the resulting blob to OpenAI's transcription endpoint.
 *
 * Implementations live in each platform source set and are wired into the
 * [com.xergioalex.kmpaivoicechat.AppContainer] from the platform entry point.
 */
interface AudioRecorder {
    val isRecording: Boolean
    val isAvailable: Boolean
    suspend fun start(): Boolean
    suspend fun stop(): RecordedAudio
    fun cancel()
}

class AudioRecorderException(message: String, cause: Throwable? = null) : Exception(message, cause)
