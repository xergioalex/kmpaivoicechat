package com.xergioalex.kmpaivoicechat.voice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.TargetDataLine

class JvmPcmAudioStream(
    override val sampleRate: Int = 24_000,
) : PcmAudioStream {

    private val format = AudioFormat(sampleRate.toFloat(), 16, 1, true, false)
    private var line: TargetDataLine? = null

    @Volatile
    private var streaming: Boolean = false

    override val isStreaming: Boolean get() = streaming

    override val isAvailable: Boolean
        get() = AudioSystem.isLineSupported(DataLine.Info(TargetDataLine::class.java, format))

    override suspend fun start(): Flow<ByteArray> {
        if (!isAvailable) throw AudioRecorderException("Microphone is not available on this system")
        val info = DataLine.Info(TargetDataLine::class.java, format)
        val l = AudioSystem.getLine(info) as TargetDataLine
        l.open(format)
        l.start()
        line = l
        streaming = true

        val bufferSize = (sampleRate / 10) * 2 // ~100ms of PCM16
        return flow {
            val chunk = ByteArray(bufferSize)
            while (streaming) {
                val read = l.read(chunk, 0, chunk.size)
                if (read > 0) emit(chunk.copyOf(read))
            }
        }.flowOn(Dispatchers.IO)
    }

    override fun stop() {
        streaming = false
        line?.let {
            try { it.stop() } catch (_: IllegalStateException) {}
            it.close()
        }
        line = null
    }
}
