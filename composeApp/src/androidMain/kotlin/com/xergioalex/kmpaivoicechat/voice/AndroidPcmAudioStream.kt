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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

private const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT

class AndroidPcmAudioStream(
    private val context: Context,
    override val sampleRate: Int = 24_000,
) : PcmAudioStream {

    private var record: AudioRecord? = null

    @Volatile
    private var streaming: Boolean = false

    override val isStreaming: Boolean get() = streaming

    override val isAvailable: Boolean
        get() = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    override suspend fun start(): Flow<ByteArray> {
        if (!isAvailable) throw AudioRecorderException("Microphone permission not granted")
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, CHANNEL, ENCODING).coerceAtLeast(4096)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            CHANNEL,
            ENCODING,
            minBuf * 2,
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            throw AudioRecorderException("AudioRecord could not be initialized")
        }
        record = rec
        streaming = true
        rec.startRecording()

        return flow {
            val chunk = ByteArray(minBuf)
            while (streaming) {
                val read = rec.read(chunk, 0, chunk.size)
                if (read > 0) emit(chunk.copyOf(read))
            }
        }.flowOn(Dispatchers.IO)
    }

    override fun stop() {
        streaming = false
        record?.let {
            try { it.stop() } catch (_: IllegalStateException) {}
            it.release()
        }
        record = null
    }
}
