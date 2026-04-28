@file:OptIn(ExperimentalForeignApi::class)
package com.xergioalex.kmpaivoicechat.voice

import kotlin.concurrent.Volatile
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioRecorder
import platform.AVFAudio.AVEncoderAudioQualityKey
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.AVFAudio.AVAudioQualityHigh
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.timeIntervalSince1970
import platform.posix.memcpy

class IosAudioRecorder : AudioRecorder {

    private var recorder: AVAudioRecorder? = null
    private var fileUrl: NSURL? = null
    private var startedAtMillis: Long = 0L

    @Volatile
    private var recording: Boolean = false

    override val isRecording: Boolean get() = recording
    override val isAvailable: Boolean = true

    override suspend fun start(): Boolean = withContext(Dispatchers.Default) {
        if (recording) return@withContext true
        configureVoiceAudioSession()

        val tmp = NSTemporaryDirectory() + "kmp-voice-${NSUUID().UUIDString}.m4a"
        val url = NSURL.fileURLWithPath(tmp)
        val settings = mapOf<Any?, Any?>(
            AVFormatIDKey to kAudioFormatMPEG4AAC,
            AVSampleRateKey to 24_000.0,
            AVNumberOfChannelsKey to 1,
            AVEncoderAudioQualityKey to AVAudioQualityHigh,
        )
        val rec = AVAudioRecorder(uRL = url, settings = settings, error = null)
            ?: throw AudioRecorderException("Could not create AVAudioRecorder")
        rec.prepareToRecord()
        if (!rec.record()) throw AudioRecorderException("AVAudioRecorder.record() returned false")
        recorder = rec
        fileUrl = url
        startedAtMillis = currentTimeMillisIos()
        recording = true
        true
    }

    override suspend fun stop(): RecordedAudio = withContext(Dispatchers.Default) {
        val rec = recorder ?: throw AudioRecorderException("Recorder not started")
        val url = fileUrl ?: throw AudioRecorderException("Recorder file missing")
        rec.stop()
        recording = false
        recorder = null
        fileUrl = null

        val data = NSData.dataWithContentsOfURL(url)
            ?: throw AudioRecorderException("Could not read recorded audio file")
        val bytes = data.toKtByteArray()
        runCatching { NSFileManager.defaultManager.removeItemAtURL(url, error = null) }

        RecordedAudio(
            bytes = bytes,
            mimeType = "audio/mp4",
            fileExtension = "m4a",
            durationMillis = currentTimeMillisIos() - startedAtMillis,
        )
    }

    override fun cancel() {
        recording = false
        recorder?.stop()
        recorder = null
        fileUrl?.let { runCatching { NSFileManager.defaultManager.removeItemAtURL(it, error = null) } }
        fileUrl = null
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toKtByteArray(): ByteArray {
    val length = this.length.toInt()
    val out = ByteArray(length)
    if (length == 0) return out
    out.usePinned { pinned ->
        memcpy(pinned.addressOf(0), this.bytes, this.length)
    }
    return out
}

private fun currentTimeMillisIos(): Long =
    (NSDate().timeIntervalSince1970 * 1000.0).toLong()
