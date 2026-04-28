package com.xergioalex.kmpaivoicechat.voice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.TargetDataLine

private const val SAMPLE_RATE = 16_000

class JvmAudioRecorder : AudioRecorder {

    private val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, 1, true, false)
    private var line: TargetDataLine? = null
    private var captureJob: Job? = null
    private val buffer = ByteArrayOutputStream()
    private var startedAtMillis: Long = 0L

    @Volatile
    private var recording: Boolean = false

    override val isRecording: Boolean get() = recording

    override val isAvailable: Boolean
        get() = AudioSystem.isLineSupported(DataLine.Info(TargetDataLine::class.java, format))

    override suspend fun start(): Boolean {
        if (recording) return true
        if (!isAvailable) throw AudioRecorderException("Microphone is not available on this system")

        val info = DataLine.Info(TargetDataLine::class.java, format)
        val l = AudioSystem.getLine(info) as TargetDataLine
        l.open(format)
        l.start()
        line = l
        buffer.reset()
        startedAtMillis = System.currentTimeMillis()
        recording = true
        captureJob = launchCapture(l)
        return true
    }

    private suspend fun launchCapture(line: TargetDataLine): Job = coroutineScope {
        launch(Dispatchers.IO) {
            val chunk = ByteArray(line.bufferSize / 4)
            while (recording) {
                val read = line.read(chunk, 0, chunk.size)
                if (read > 0) buffer.write(chunk, 0, read)
            }
        }
    }

    override suspend fun stop(): RecordedAudio = withContext(Dispatchers.IO) {
        recording = false
        captureJob?.join()
        captureJob = null
        line?.let {
            try { it.stop() } catch (_: IllegalStateException) {}
            it.drain()
            it.close()
        }
        line = null
        val pcm = buffer.toByteArray()
        buffer.reset()
        val wav = WavWriter.pcm16ToWav(pcm, SAMPLE_RATE)
        RecordedAudio(
            bytes = wav,
            mimeType = "audio/wav",
            fileExtension = "wav",
            durationMillis = System.currentTimeMillis() - startedAtMillis,
        )
    }

    override fun cancel() {
        recording = false
        captureJob?.cancel()
        captureJob = null
        line?.let {
            try { it.stop() } catch (_: IllegalStateException) {}
            it.close()
        }
        line = null
        buffer.reset()
    }
}
