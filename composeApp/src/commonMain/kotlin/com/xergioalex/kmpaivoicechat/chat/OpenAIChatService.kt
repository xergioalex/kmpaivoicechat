package com.xergioalex.kmpaivoicechat.chat

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException

class OpenAIChatService(
    private val apiKey: String,
    private val httpClient: HttpClient,
    private val model: String = OpenAIConfig.OPENAI_MODEL,
    private val instructions: String = OpenAIConfig.DEFAULT_INSTRUCTIONS,
) {

    /**
     * Sends [userMessage] (with optional [history] context) and returns the assistant's reply text.
     * Throws an [OpenAIException] subclass on any non-success path.
     */
    suspend fun sendMessage(history: List<ChatMessage>, userMessage: String): String {
        if (apiKey.isBlank()) throw OpenAIException.MissingApiKey

        val composedInput = composeInput(history, userMessage)
        val payload = OpenAIRequest(model = model, instructions = instructions, input = composedInput)

        val response: OpenAIResponse = try {
            httpClient.post("${OpenAIConfig.BASE_URL}${OpenAIConfig.RESPONSES_PATH}") {
                contentType(ContentType.Application.Json)
                headers { append(HttpHeaders.Authorization, "Bearer $apiKey") }
                setBody(payload)
            }.body()
        } catch (e: ResponseException) {
            val status = e.response.status.value
            val body = runCatching { e.response.bodyAsText() }.getOrDefault("")
            throw OpenAIException.HttpError(status, body.ifBlank { e.message.orEmpty() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw OpenAIException.NetworkError(e.message ?: "Network error", e)
        }

        response.error?.let { throw OpenAIException.ApiError(it.message ?: "OpenAI returned an error") }
        val text = extractText(response)
        if (text.isBlank()) throw OpenAIException.EmptyResponse
        return text
    }

    private fun composeInput(history: List<ChatMessage>, userMessage: String): String {
        if (history.isEmpty()) return userMessage
        val transcript = history.joinToString(separator = "\n") { msg ->
            val tag = when (msg.role) {
                ChatRole.User -> "User"
                ChatRole.Assistant -> "Assistant"
                ChatRole.System -> "System"
            }
            "$tag: ${msg.content}"
        }
        return "$transcript\nUser: $userMessage"
    }

    internal fun extractText(response: OpenAIResponse): String {
        response.outputText?.takeIf { it.isNotBlank() }?.let { return it.trim() }
        val pieces = response.output.orEmpty()
            .flatMap { it.content.orEmpty() }
            .mapNotNull { it.text?.takeIf { t -> t.isNotBlank() } }
        return pieces.joinToString(separator = "\n").trim()
    }
}

sealed class OpenAIException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    object MissingApiKey : OpenAIException(
        "Missing OpenAI API key. Set OPENAI_API_KEY in your .env file before running the demo.",
    )
    class NetworkError(message: String, cause: Throwable?) : OpenAIException(message, cause)
    class HttpError(val statusCode: Int, message: String) : OpenAIException("HTTP $statusCode: $message")
    class ApiError(message: String) : OpenAIException(message)
    object EmptyResponse : OpenAIException("OpenAI returned an empty response.")
}
