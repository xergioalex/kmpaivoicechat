package com.xergioalex.kmpaivoicechat.chat

object OpenAIConfig {
    const val BASE_URL = "https://api.openai.com/v1"
    const val RESPONSES_PATH = "/responses"
    const val TRANSCRIPTIONS_PATH = "/audio/transcriptions"

    /** Realtime API uses a separate websocket host. */
    const val REALTIME_WS_URL = "wss://api.openai.com/v1/realtime"

    // Update this constant if your OpenAI account targets a different model.
    // The Responses API accepts any chat-capable model id (e.g. "gpt-4o-mini",
    // "gpt-4.1-mini", "gpt-5-mini"). The string below is sent verbatim.
    const val OPENAI_MODEL = "gpt-5.4-mini"

    /**
     * Speech-to-text model used by the push-to-talk voice messages.
     * `gpt-4o-mini-transcribe` returns plain JSON `{ "text": "..." }`.
     */
    const val OPENAI_TRANSCRIPTION_MODEL = "gpt-4o-mini-transcribe"

    /**
     * Realtime voice model. The realtime endpoint expects the model id as a
     * query parameter when opening the websocket.
     */
    const val OPENAI_REALTIME_MODEL = "gpt-4o-realtime-preview"

    const val DEFAULT_INSTRUCTIONS =
        "You are a helpful assistant inside a Kotlin Multiplatform demo app. Keep answers concise and friendly."

    const val REALTIME_INSTRUCTIONS =
        "You are a friendly voice assistant. Keep answers short, natural and conversational. " +
            "Reply in the same language the user speaks."
}
