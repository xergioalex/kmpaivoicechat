package com.xergioalex.kmpaivoicechat.voice

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine

class JvmPcmAudioPlayer(
    override val sampleRate: Int = 24_000,
) : PcmAudioPlayer {

    private val format = AudioFormat(sampleRate.toFloat(), 16, 1, true, false)
    private var line: SourceDataLine? = null

    override val isAvailable: Boolean
        get() = AudioSystem.isLineSupported(DataLine.Info(SourceDataLine::class.java, format))

    override fun start() {
        if (line != null) return
        val info = DataLine.Info(SourceDataLine::class.java, format)
        val l = AudioSystem.getLine(info) as SourceDataLine
        l.open(format, sampleRate * 2 * 2) // ~2 seconds of PCM16 mono
        l.start()
        line = l
    }

    override fun enqueue(chunk: ByteArray) {
        line?.write(chunk, 0, chunk.size)
    }

    override fun stop() {
        line?.let {
            try { it.drain() } catch (_: IllegalStateException) {}
            try { it.stop() } catch (_: IllegalStateException) {}
            it.close()
        }
        line = null
    }
}
