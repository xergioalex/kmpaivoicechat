package com.xergioalex.kmpaivoicechat.chat

import com.xergioalex.kmpaivoicechat.voice.RecordedAudio
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

class OpenAITranscriptionService(
    private val apiKey: String,
    private val httpClient: HttpClient,
    private val model: String = OpenAIConfig.OPENAI_TRANSCRIPTION_MODEL,
) {

    suspend fun transcribe(audio: RecordedAudio, language: String? = null): String {
        if (apiKey.isBlank()) throw OpenAIException.MissingApiKey

        val response: TranscriptionResponse = try {
            httpClient.post(OpenAIConfig.BASE_URL + OpenAIConfig.TRANSCRIPTIONS_PATH) {
                headers { append(HttpHeaders.Authorization, "Bearer $apiKey") }
                setBody(
                    MultiPartFormDataContent(
                        formData {
                            append("model", model)
                            language?.let { append("language", it) }
                            append("response_format", "json")
                            append(
                                key = "file",
                                value = audio.bytes,
                                headers = io.ktor.http.Headers.build {
                                    append(HttpHeaders.ContentType, audio.mimeType)
                                    append(
                                        HttpHeaders.ContentDisposition,
                                        "form-data; name=\"file\"; filename=\"audio.${audio.fileExtension}\"",
                                    )
                                },
                            )
                        },
                    ),
                )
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

        return response.text.trim().ifBlank { throw OpenAIException.EmptyResponse }
    }
}

@Serializable
internal data class TranscriptionResponse(
    @SerialName("text") val text: String = "",
)
