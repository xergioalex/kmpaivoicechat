package com.xergioalex.kmpaivoicechat.voice

data class RecordedAudio(
    val bytes: ByteArray,
    val mimeType: String,
    val fileExtension: String,
    val durationMillis: Long,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RecordedAudio) return false
        return mimeType == other.mimeType &&
            fileExtension == other.fileExtension &&
            durationMillis == other.durationMillis &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + fileExtension.hashCode()
        result = 31 * result + durationMillis.hashCode()
        return result
    }
}
