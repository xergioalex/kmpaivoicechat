@file:OptIn(ExperimentalForeignApi::class)
package com.xergioalex.kmpaivoicechat.voice

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.get
import kotlinx.cinterop.pointed
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import platform.AVFAudio.AVAudioConverter
import platform.AVFAudio.AVAudioConverterInputStatus_HaveData
import platform.AVFAudio.AVAudioConverterInputStatus_NoDataNow
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPCMFormatInt16
import platform.posix.memcpy
import kotlin.concurrent.Volatile
import kotlin.math.ceil

/**
 * Microphone stream for the realtime session. Taps the AVAudioEngine input
 * node, runs an AVAudioConverter to downsample/format-convert to PCM16 LE
 * mono at [sampleRate] Hz, and pushes each converted chunk through a
 * SharedFlow that the realtime client collects.
 */
class IosPcmAudioStream(
    override val sampleRate: Int = 24_000,
) : PcmAudioStream {

    private val engine = AVAudioEngine()
    private val flow = MutableSharedFlow<ByteArray>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val targetFormat: AVAudioFormat = requireNotNull(
        AVAudioFormat(
            commonFormat = AVAudioPCMFormatInt16,
            sampleRate = sampleRate.toDouble(),
            channels = 1u,
            interleaved = true,
        ),
    ) { "Could not create realtime PCM target format" }

    private var converter: AVAudioConverter? = null

    @Volatile
    private var streaming: Boolean = false

    override val isStreaming: Boolean get() = streaming
    override val isAvailable: Boolean = true

    override suspend fun start(): Flow<ByteArray> {
        if (streaming) return flow.asSharedFlow()
        configureVoiceAudioSession()

        val input = engine.inputNode
        val inputFormat = input.outputFormatForBus(0u)
        converter = AVAudioConverter(fromFormat = inputFormat, toFormat = targetFormat)

        streaming = true
        input.installTapOnBus(
            bus = 0u,
            bufferSize = 4096u,
            format = inputFormat,
        ) { buffer, _ ->
            buffer ?: return@installTapOnBus
            convertAndEmit(buffer, inputFormat)
        }

        engine.prepare()
        runCatching { engine.startAndReturnError(null) }
            .onFailure {
                streaming = false
                throw AudioRecorderException("AVAudioEngine input failed to start", it)
            }
        return flow.asSharedFlow()
    }

    private fun convertAndEmit(source: AVAudioPCMBuffer, sourceFormat: AVAudioFormat) {
        val conv = converter ?: return
        val ratio = targetFormat.sampleRate / sourceFormat.sampleRate
        val capacity = ceil(source.frameLength.toDouble() * ratio).toInt().coerceAtLeast(1).toUInt()
        val out = AVAudioPCMBuffer(targetFormat, capacity) ?: return

        var consumed = false
        conv.convertToBuffer(out, error = null) { _, status ->
            val statusPtr = status?.reinterpret<LongVar>()
            if (consumed) {
                statusPtr?.pointed?.let { it.value = AVAudioConverterInputStatus_NoDataNow.toLong() }
                null
            } else {
                consumed = true
                statusPtr?.pointed?.let { it.value = AVAudioConverterInputStatus_HaveData.toLong() }
                source
            }
        }

        val frames = out.frameLength.toInt()
        if (frames <= 0) return
        val data = out.int16ChannelData ?: return
        val firstChannel = data[0] ?: return
        val byteCount = frames * 2
        val bytes = ByteArray(byteCount)
        bytes.usePinned { pinned ->
            memcpy(pinned.addressOf(0), firstChannel, byteCount.convert())
        }
        flow.tryEmit(bytes)
    }

    override fun stop() {
        if (!streaming) return
        streaming = false
        runCatching { engine.inputNode.removeTapOnBus(0u) }
        runCatching { engine.stop() }
        converter = null
    }
}
