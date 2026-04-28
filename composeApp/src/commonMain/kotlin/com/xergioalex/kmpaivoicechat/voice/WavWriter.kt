package com.xergioalex.kmpaivoicechat.voice

/**
 * Wraps a raw PCM16 little-endian buffer with a minimal RIFF/WAVE header so it
 * can be uploaded to the OpenAI transcription endpoint as a single file blob.
 */
internal object WavWriter {

    fun pcm16ToWav(
        pcm: ByteArray,
        sampleRate: Int,
        channels: Int = 1,
    ): ByteArray {
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataSize = pcm.size
        val totalSize = 36 + dataSize
        val out = ByteArray(44 + dataSize)

        // RIFF chunk descriptor
        writeString(out, 0, "RIFF")
        writeIntLe(out, 4, totalSize)
        writeString(out, 8, "WAVE")
        // fmt sub-chunk
        writeString(out, 12, "fmt ")
        writeIntLe(out, 16, 16) // PCM header size
        writeShortLe(out, 20, 1) // audio format = PCM
        writeShortLe(out, 22, channels.toShort())
        writeIntLe(out, 24, sampleRate)
        writeIntLe(out, 28, byteRate)
        writeShortLe(out, 32, blockAlign.toShort())
        writeShortLe(out, 34, bitsPerSample.toShort())
        // data sub-chunk
        writeString(out, 36, "data")
        writeIntLe(out, 40, dataSize)
        pcm.copyInto(out, destinationOffset = 44)
        return out
    }

    private fun writeString(out: ByteArray, offset: Int, s: String) {
        for (i in s.indices) out[offset + i] = s[i].code.toByte()
    }

    private fun writeIntLe(out: ByteArray, offset: Int, value: Int) {
        out[offset] = (value and 0xFF).toByte()
        out[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        out[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        out[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun writeShortLe(out: ByteArray, offset: Int, value: Short) {
        val v = value.toInt() and 0xFFFF
        out[offset] = (v and 0xFF).toByte()
        out[offset + 1] = ((v ushr 8) and 0xFF).toByte()
    }

    private fun writeShortLe(out: ByteArray, offset: Int, value: Int) =
        writeShortLe(out, offset, value.toShort())
}
