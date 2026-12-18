package com.samyukt.replyghost.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class ReplySuggestions(
    val short: String,
    val funny: String,
    val professional: String,
    val decline: String
)

object SmartReplyEngine {

    private val cache = mutableMapOf<String, ReplySuggestions>()

    suspend fun generate(
        conversationKey: String,
        latestMessage: String,
        apiKey: String
    ): ReplySuggestions {
        val cacheKey = "$conversationKey::${latestMessage.trim()}"
        cache[cacheKey]?.let { return it }

        val result = if (apiKey.isNotBlank()) {
            tryGemini(latestMessage, apiKey.trim()) ?: offlineFallback(latestMessage)
        } else {
            offlineFallback(latestMessage)
        }
        cache[cacheKey] = result
        return result
    }

    fun offlineFallback(rawMessage: String): ReplySuggestions {
        val msg = rawMessage.lowercase().trim()
        return when {
            msg.contains("where") || msg.contains("reached") || msg.contains("kaha") ->
                ReplySuggestions(
                    short = "On my way, 10 mins!",
                    funny = "Teleporting… ETA depends on traffic gods 😂",
                    professional = "I am currently en route and will arrive shortly.",
                    decline = "Running behind today, let's push it a bit if okay."
                )

            msg.contains("call") || msg.contains("meeting") || msg.contains("zoom") || msg.contains("meet") ->
                ReplySuggestions(
                    short = "Give me 5 mins, joining!",
                    funny = "Brb fixing my 'totally paying attention' face 😅",
                    professional = "Thank you for checking in. I can join in a few minutes.",
                    decline = "In the middle of something right now—can we call later?"
                )

            msg.contains("free") || msg.contains("plan") || msg.contains("movie") ||
                msg.contains("dinner") || msg.contains("lunch") || msg.contains("coffee") ||
                msg.contains("hangout") ->
                ReplySuggestions(
                    short = "Yes! Tell me the time.",
                    funny = "Depends—are snacks involved? Because then obviously 😂",
                    professional = "Sounds good. Let me know what time works best for you.",
                    decline = "Wish I could, a bit packed today! Rain check?"
                )

            msg.contains("send") || msg.contains("file") || msg.contains("pdf") ||
                msg.contains("notes") || msg.contains("link") ->
                ReplySuggestions(
                    short = "Sending it in a minute!",
                    funny = "Digging through 47 random folders, hold on 😂",
                    professional = "Sure, I will share that with you shortly.",
                    decline = "Not near my files right now—I'll send it as soon as I can."
                )

            msg.contains("sorry") || msg.contains("my bad") || msg.contains("late") ->
                ReplySuggestions(
                    short = "No worries at all!",
                    funny = "Forgiven… for the price of one chai 😎",
                    professional = "No problem at all, thank you for letting me know.",
                    decline = "All good for now—let's sync up properly later."
                )

            msg.contains("thank") || msg.contains("thx") || msg.contains("shukriya") ->
                ReplySuggestions(
                    short = "Anytime! 😊",
                    funny = "Don't mention it, invoice is in the mail 😂",
                    professional = "You're very welcome. Happy to help!",
                    decline = "No problem—ping me only if anything urgent comes up."
                )

            msg.contains("?") ->
                ReplySuggestions(
                    short = "Yes, let me confirm soon!",
                    funny = "Let me consult my two remaining brain cells first 😂",
                    professional = "Good question—let me double-check and get back to you.",
                    decline = "A bit tied up right now, I'll reply properly later."
                )

            msg.contains("hi") || msg.contains("hello") || msg.contains("hey") || msg.contains("yo") ->
                ReplySuggestions(
                    short = "Hey! What's up?",
                    funny = "Hey! You caught me pretending to be productive 😄",
                    professional = "Hi there! How can I help you today?",
                    decline = "Hey! A bit busy right now, will catch up soon."
                )

            else ->
                ReplySuggestions(
                    short = "Got it, thanks!",
                    funny = "Received and emotionally processed 😂",
                    professional = "Noted, thank you for the update.",
                    decline = "Busy right now, I'll get back to you in a bit."
                )
        }
    }

    private suspend fun tryGemini(message: String, apiKey: String): ReplySuggestions? =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val url = URL(
                    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey"
                )
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 6000
                    readTimeout = 8000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }

                val prompt = """
                    Generate 4 ultra-short chat replies (max 10 words each) to this message:
                    "$message"
                    Return ONLY valid JSON with keys: short, funny, professional, decline.
                """.trimIndent()

                val body = JSONObject().apply {
                    put(
                        "contents",
                        JSONArray().put(
                            JSONObject().put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", prompt))
                            )
                        )
                    )
                    put(
                        "generationConfig",
                        JSONObject().put("responseMimeType", "application/json")
                    )
                }

                OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body.toString())
                    writer.flush()
                }

                if (connection.responseCode !in 200..299) return@withContext null

                val responseText = connection.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(responseText)
                val text = root
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")

                val parsed = JSONObject(text)
                ReplySuggestions(
                    short = parsed.optString("short").ifBlank { "Got it, thanks!" },
                    funny = parsed.optString("funny").ifBlank { "Received and noted 😂" },
                    professional = parsed.optString("professional").ifBlank { "Noted, thank you." },
                    decline = parsed.optString("decline").ifBlank { "A bit busy right now, will reply soon." }
                )
            } catch (_: Throwable) {
                null
            } finally {
                connection?.disconnect()
            }
        }
}
