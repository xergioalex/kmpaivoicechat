package com.xergioalex.kmpaivoicechat.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private const val SAMPLE_RATE = 16_000
private const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT

class AndroidAudioRecorder(
    private val context: Context,
) : AudioRecorder {

    private var record: AudioRecord? = null
    private var captureJob: Job? = null
    private val buffer = ByteArrayOutputStream()
    private var startedAtMillis: Long = 0L

    @Volatile
    private var recording: Boolean = false

    override val isRecording: Boolean get() = recording

    override val isAvailable: Boolean
        get() = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    override suspend fun start(): Boolean {
        if (recording) return true
        if (!isAvailable) throw AudioRecorderException("Microphone permission not granted")

        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
            .coerceAtLeast(2048)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            CHANNEL,
            ENCODING,
            minBuf * 2,
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            throw AudioRecorderException("AudioRecord could not be initialized")
        }
        record = rec
        buffer.reset()
        startedAtMillis = System.currentTimeMillis()
        recording = true
        rec.startRecording()
        captureJob = launchCapture(rec, minBuf)
        return true
    }

    private suspend fun launchCapture(rec: AudioRecord, bufferSize: Int): Job = coroutineScope {
        launch(Dispatchers.IO) {
            val chunk = ByteArray(bufferSize)
            while (recording) {
                val read = rec.read(chunk, 0, chunk.size)
                if (read > 0) buffer.write(chunk, 0, read)
            }
        }
    }

    override suspend fun stop(): RecordedAudio = withContext(Dispatchers.IO) {
        recording = false
        captureJob?.join()
        captureJob = null
        record?.let {
            try { it.stop() } catch (_: IllegalStateException) {}
            it.release()
        }
        record = null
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
        record?.let {
            try { it.stop() } catch (_: IllegalStateException) {}
            it.release()
        }
        record = null
        buffer.reset()
    }
}
