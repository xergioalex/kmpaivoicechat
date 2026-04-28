package com.xergioalex.kmpaivoicechat.chat

enum class ChatRole {
    User,
    Assistant,
    System,
}

data class ChatMessage(
    val id: String,
    val role: ChatRole,
    val content: String,
)
