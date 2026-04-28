@file:OptIn(ExperimentalForeignApi::class)
package com.xergioalex.kmpaivoicechat.voice

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.get
import kotlinx.cinterop.usePinned
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPCMFormatInt16
import platform.AVFAudio.AVAudioPlayerNode
import platform.posix.memcpy

/**
 * Plays PCM16 LE mono audio chunks from the realtime session through the
 * device speaker. Internally uses an AVAudioEngine + AVAudioPlayerNode so
 * incoming buffers can be scheduled back-to-back without gaps.
 */
class IosPcmAudioPlayer(
    override val sampleRate: Int = 24_000,
) : PcmAudioPlayer {

    private val engine = AVAudioEngine()
    private val player = AVAudioPlayerNode()
    private val format: AVAudioFormat = requireNotNull(
        AVAudioFormat(
            commonFormat = AVAudioPCMFormatInt16,
            sampleRate = sampleRate.toDouble(),
            channels = 1u,
            interleaved = true,
        ),
    ) { "Could not create realtime PCM playback format" }

    private var started: Boolean = false

    override val isAvailable: Boolean = true

    override fun start() {
        if (started) return
        configureVoiceAudioSession()
        engine.attachNode(player)
        engine.connect(player, engine.mainMixerNode, format)
        engine.prepare()
        runCatching { engine.startAndReturnError(null) }
        player.play()
        started = true
    }

    override fun enqueue(chunk: ByteArray) {
        if (!started || chunk.isEmpty()) return
        val frames = (chunk.size / 2).toUInt()
        val buffer = AVAudioPCMBuffer(format, frames) ?: return
        buffer.frameLength = frames
        val channels = buffer.int16ChannelData ?: return
        val firstChannel = channels[0] ?: return
        chunk.usePinned { pinned ->
            memcpy(firstChannel, pinned.addressOf(0), chunk.size.convert())
        }
        player.scheduleBuffer(buffer, completionHandler = null)
    }

    override fun stop() {
        if (!started) return
        runCatching { player.stop() }
        runCatching { engine.stop() }
        runCatching { engine.detachNode(player) }
        started = false
    }
}
