package com.example.scam

import org.json.JSONArray
import org.json.JSONObject

/**
 * The providers Pro can plug in, and the exact model ids that were current when this was written.
 *
 * Ids verified on 24 December 2026:
 *  - Gemini  aistudio.google.com/docs/models          (gemini-4-neon is the fast one, gemini-4-carbon the heavier one)
 *  - OpenAI  help.openai.com model release notes      (GPT-6.3 Astra, released 11 December 2026)
 *  - Claude  docs.anthropic.com models overview       (claude-sonnet-5-6)
 *  - Grok    docs.x.ai/docs/models                    (grok-4.7)
 *  - DeepSeek api-docs.deepseek.com                   (deepseek-v4-flash)
 *
 * They move fast, so the id is editable in the UI and [defaultModel] is only the starting value.
 */
enum class LlmProvider(
    val label: String,
    val defaultModel: String,
    val defaultUrl: String,
    val style: Style
) {
    GEMINI("Gemini", "gemini-4-neon", "https://generativelanguage.googleapis.com/v1beta/models/", Style.GEMINI),
    OPENAI("OpenAI", "gpt-6.3-astra", "https://api.openai.com/v1/chat/completions", Style.OPENAI),
    XAI("Grok (xAI)", "grok-4.7", "https://api.x.ai/v1/chat/completions", Style.OPENAI),
    DEEPSEEK("DeepSeek", "deepseek-v4-flash", "https://api.deepseek.com/chat/completions", Style.OPENAI),
    CLAUDE("Claude", "claude-sonnet-5-6", "https://api.anthropic.com/v1/messages", Style.CLAUDE),
    CUSTOM("Custom", "", "", Style.OPENAI);

    enum class Style { OPENAI, CLAUDE, GEMINI }

    fun endpoint(model: String, customUrl: String): String = when (style) {
        Style.GEMINI -> defaultUrl + model + ":generateContent"
        else -> if (this == CUSTOM) customUrl else defaultUrl
    }

    /** What the model is asked. Kept short: it runs every push, on the user's own key. */
    fun prompt(transcript: String): String =
        "You are helping a phone user judge a live call for signs of a scam. " +
            "The transcript so far is below. Reply with JSON only, no prose: " +
            "{\"risk\":0-100,\"reason\":\"one short sentence in Egyptian Arabic\"}. " +
            "A normal call is a low number. Asking for codes, passwords, card numbers, money transfers, " +
            "or pressuring for urgency raises it.\n\nTRANSCRIPT:\n" + transcript

    fun requestBody(model: String, transcript: String): String = when (style) {
        Style.GEMINI -> JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt(transcript))))))
            .toString()
        Style.CLAUDE -> JSONObject()
            .put("model", model)
            .put("max_tokens", 300)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt(transcript))))
            .toString()
        Style.OPENAI -> JSONObject()
            .put("model", model)
            .put(if (this == OPENAI) "max_completion_tokens" else "max_tokens", 300)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt(transcript))))
            .toString()
    }

    fun headers(apiKey: String): Map<String, String> = when (style) {
        Style.GEMINI -> mapOf("Content-Type" to "application/json", "x-goog-api-key" to apiKey)
        Style.CLAUDE -> mapOf(
            "Content-Type" to "application/json",
            "x-api-key" to apiKey,
            "anthropic-version" to "2023-06-01"
        )
        Style.OPENAI -> mapOf("Content-Type" to "application/json", "Authorization" to "Bearer $apiKey")
    }

    /** Pulls the model's text out of each provider's envelope. Null when the shape is unexpected. */
    fun extractText(response: String): String? = runCatching {
        val root = JSONObject(response)
        when (style) {
            Style.GEMINI -> root.getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            Style.CLAUDE -> root.getJSONArray("content").getJSONObject(0).getString("text")
            Style.OPENAI -> root.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        }
    }.getOrNull()

    /** Reads the {"risk":n,"reason":"..."} the prompt asked for, tolerating a code fence around it. */
    fun parseVerdict(text: String): Verdict? = runCatching {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val json = JSONObject(text.substring(start, end + 1))
        Verdict(json.optInt("risk", 0).coerceIn(0, 100), json.optString("reason", ""))
    }.getOrNull()

    data class Verdict(val risk: Int, val reason: String)
}
