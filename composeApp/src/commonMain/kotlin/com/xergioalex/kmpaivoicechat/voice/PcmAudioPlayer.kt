package com.xergioalex.kmpaivoicechat.voice

/**
 * Streams raw PCM16 little-endian audio chunks to the speaker as they arrive.
 * Used to play back assistant audio deltas from the realtime session.
 */
interface PcmAudioPlayer {
    val sampleRate: Int
    val isAvailable: Boolean
    fun start()
    fun enqueue(chunk: ByteArray)
    /** Flushes any buffered audio and stops playback. */
    fun stop()
}
