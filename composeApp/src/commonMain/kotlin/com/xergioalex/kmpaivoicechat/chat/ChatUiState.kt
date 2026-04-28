package com.xergioalex.kmpaivoicechat.chat

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val input: String = "",
    val isLoading: Boolean = false,
    val isRecording: Boolean = false,
    val isTranscribing: Boolean = false,
    val recordingMillis: Long = 0L,
    val error: String? = null,
)
