package com.xergioalex.kmpaivoicechat.chat

import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The Responses API exposes a convenience `output_text` field plus a structured
 * `output[].content[].text` fallback. Both shapes must yield the same assistant text.
 */
class OpenAIResponseParsingTest {

    private val service = OpenAIChatService(apiKey = "ignored", httpClient = HttpClient())
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false }

    @Test
    fun parses_output_text_convenience_field() {
        val payload = """{"id":"r1","output_text":"hello there"}"""
        val response = json.decodeFromString(OpenAIResponse.serializer(), payload)
        assertEquals("hello there", service.extractText(response))
    }

    @Test
    fun parses_structured_output_fallback() {
        val payload = """
            {
              "id": "r2",
              "output": [
                {
                  "type": "message",
                  "role": "assistant",
                  "content": [
                    { "type": "output_text", "text": "structured reply" }
                  ]
                }
              ]
            }
        """.trimIndent()
        val response = json.decodeFromString(OpenAIResponse.serializer(), payload)
        assertEquals("structured reply", service.extractText(response))
    }

    @Test
    fun ignores_unknown_top_level_fields() {
        val payload = """{"id":"r3","output_text":"ok","extra_unknown":42}"""
        val response = json.decodeFromString(OpenAIResponse.serializer(), payload)
        assertEquals("ok", service.extractText(response))
    }
}
