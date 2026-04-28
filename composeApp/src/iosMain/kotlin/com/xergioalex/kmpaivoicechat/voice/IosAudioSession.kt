@file:OptIn(ExperimentalForeignApi::class)
package com.xergioalex.kmpaivoicechat.voice

import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.setActive

internal fun configureVoiceAudioSession() {
    val session = AVAudioSession.sharedInstance()
    runCatching<Unit> {
        session.setCategory(AVAudioSessionCategoryPlayAndRecord, error = null)
        session.setActive(true, error = null)
    }
}
