package com.xergioalex.kmpaivoicechat.voice

/**
 * Requests/inspects the runtime microphone permission. Android requires an
 * explicit runtime grant; iOS shows the OS dialog the first time a recorder
 * starts; Desktop has no concept of a runtime grant; Web reads the browser
 * permission via getUserMedia.
 */
interface MicrophonePermission {
    /** Whether the platform currently has permission to record audio. */
    suspend fun isGranted(): Boolean
    /** Triggers the platform's permission UI and suspends until the user replies. */
    suspend fun request(): Boolean
}

object AlwaysGrantedMicrophonePermission : MicrophonePermission {
    override suspend fun isGranted(): Boolean = true
    override suspend fun request(): Boolean = true
}
