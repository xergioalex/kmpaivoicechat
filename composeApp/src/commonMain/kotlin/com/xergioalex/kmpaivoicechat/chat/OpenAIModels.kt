package com.xergioalex.kmpaivoicechat.chat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class OpenAIRequest(
    val model: String,
    val instructions: String,
    val input: String,
)

@Serializable
internal data class OpenAIResponse(
    val id: String? = null,
    @SerialName("output_text") val outputText: String? = null,
    val output: List<OpenAIOutputItem>? = null,
    val error: OpenAIErrorPayload? = null,
)

@Serializable
internal data class OpenAIOutputItem(
    val type: String? = null,
    val role: String? = null,
    val content: List<OpenAIOutputContent>? = null,
)

@Serializable
internal data class OpenAIOutputContent(
    val type: String? = null,
    val text: String? = null,
)

@Serializable
internal data class OpenAIErrorPayload(
    val message: String? = null,
    val type: String? = null,
    val code: String? = null,
)
