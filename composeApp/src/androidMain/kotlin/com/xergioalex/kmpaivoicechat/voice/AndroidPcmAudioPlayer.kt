package com.xergioalex.kmpaivoicechat.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack

class AndroidPcmAudioPlayer(
    override val sampleRate: Int = 24_000,
) : PcmAudioPlayer {

    private var track: AudioTrack? = null
    override val isAvailable: Boolean = true

    override fun start() {
        if (track != null) return
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4096)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val t = AudioTrack(
            attrs,
            format,
            minBuf * 4,
            AudioTrack.MODE_STREAM,
            AudioManager.AUDIO_SESSION_ID_GENERATE,
        )
        t.play()
        track = t
    }

    override fun enqueue(chunk: ByteArray) {
        track?.write(chunk, 0, chunk.size)
    }

    override fun stop() {
        track?.let {
            try { it.flush() } catch (_: IllegalStateException) {}
            try { it.stop() } catch (_: IllegalStateException) {}
            it.release()
        }
        track = null
    }
}
