@file:OptIn(ExperimentalForeignApi::class)
package com.xergioalex.kmpaivoicechat.voice

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionRecordPermissionGranted
import kotlin.coroutines.resume

class IosMicrophonePermission : MicrophonePermission {

    override suspend fun isGranted(): Boolean =
        AVAudioSession.sharedInstance().recordPermission == AVAudioSessionRecordPermissionGranted

    override suspend fun request(): Boolean = suspendCancellableCoroutine { cont ->
        AVAudioSession.sharedInstance().requestRecordPermission { granted ->
            if (cont.isActive) cont.resume(granted)
        }
    }
}
