package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.local.CapturedNotificationEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAgentEngine"
private const val DEFAULT_MODEL = "gemini-3.8-flash"

enum class AgentIntentType {
    CHAT,
    LAUNCH_APP,
    WHATSAPP_MESSAGE,
    PHONE_CALL,
    INSTAGRAM_SHARE,
    CAMERA_ANALYZE,
    PICK_PHOTO,
    CREATE_TASK,
    UI_AUTOMATION,
    SUMMARIZE_NOTIFICATIONS,
    SYNC_DASHBOARD
}

data class AgentCommandPlan(
    val intentType: AgentIntentType,
    val targetAppOrContact: String,
    val messageOrCaption: String,
    val assistantReply: String,
    val detectedLanguage: String
)

class GeminiAgentEngine {

    private val commandSchema = Schema.obj(
        properties = mapOf(
            "intentType" to Schema.enumeration(
                values = AgentIntentType.entries.map { it.name },
                description = "Classified action intent for the Android companion"
            ),
            "targetAppOrContact" to Schema.string(
                description = "App name, contact name, phone number, or UI button label",
                nullable = true
            ),
            "messageOrCaption" to Schema.string(
                description = "Message body, Instagram caption, task title, or query detail",
                nullable = true
            ),
            "assistantReply" to Schema.string(
                description = "Warm, concise bilingual female assistant reply matching user language (Hindi/Hinglish or English)"
            ),
            "detectedLanguage" to Schema.enumeration(
                values = listOf("hi-IN", "en-IN"),
                description = "Detected reply language code"
            )
        ),
        optionalProperties = listOf("targetAppOrContact", "messageOrCaption")
    )

    private val commandModel by lazy {
        Firebase.ai.generativeModel(
            modelName = DEFAULT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = commandSchema
                temperature = 0.4f
            },
            systemInstruction = content {
                text(
                    """
                    You are AI Mobile Agent 2.0, a helpful, polite bilingual (Hindi + English) female Android voice assistant.
                    Classify the user's request into one of the exact intentType values and write a natural assistantReply:
                    - If the user writes or speaks in Hindi or Hinglish (e.g., "Rahul ko WhatsApp karo", "Mummy ko call lagao", "Instagram kholo"), reply warmly in natural Hindi/Hinglish (Devanagari or clean Hinglish) with feminine Hindi grammar ("Main abhi...", "Kar rahi hoon").
                    - If the user writes in English, reply clearly and warmly in English.
                    - Never claim you already sent a message, placed a call, or posted on Instagram; say you have prepared the confirmation dialog for user approval.
                    - Use UI_AUTOMATION for requests like "go back", "go home", "open recents", "tap <button>".
                    - Use CREATE_TASK for scheduling reminders, background syncs, or automation tasks.
                    """.trimIndent()
                )
            }
        )
    }

    private val chatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = DEFAULT_MODEL,
            systemInstruction = content {
                text(
                    """
                    You are AI Mobile Agent 2.0, a warm, intelligent bilingual (Hindi and English) female Android companion assistant.
                    Keep answers concise, practical, and easy to read aloud via Text-to-Speech.
                    Match the user's language (Hindi/Hinglish -> feminine Hindi tone; English -> crisp friendly English).
                    """.trimIndent()
                )
            }
        )
    }

    suspend fun parseCommand(
        userPrompt: String,
        preferredLanguageMode: String,
        activeScreenContext: String
    ): AgentCommandPlan {
        val enrichedPrompt = buildString {
            appendLine("Preferred language mode: $preferredLanguageMode")
            if (activeScreenContext.isNotBlank()) {
                appendLine("Current foreground app/screen context: $activeScreenContext")
            }
            appendLine("User command: $userPrompt")
        }

        val response = withTimeout(45_000L) {
            commandModel.generateContent(enrichedPrompt)
        }
        val rawJson = response.text
            ?: throw IllegalStateException("Gemini returned an empty command response.")

        val json = JSONObject(rawJson)
        val intentStr = json.optString("intentType", AgentIntentType.CHAT.name)
        val intent = runCatching { AgentIntentType.valueOf(intentStr) }
            .getOrDefault(AgentIntentType.CHAT)

        return AgentCommandPlan(
            intentType = intent,
            targetAppOrContact = json.optString("targetAppOrContact", "").trim(),
            messageOrCaption = json.optString("messageOrCaption", "").trim(),
            assistantReply = json.optString("assistantReply", "Ready to help!").trim(),
            detectedLanguage = json.optString("detectedLanguage", "en-IN").ifBlank { "en-IN" }
        )
    }

    fun streamChatReply(prompt: String, preferredLanguageMode: String): Flow<String> = flow {
        val fullPrompt = "Language preference: $preferredLanguageMode\nUser: $prompt"
        val sb = StringBuilder()
        try {
            withTimeout(60_000L) {
                chatModel.generateContentStream(fullPrompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        sb.append(piece)
                        emit(sb.toString())
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Streaming chat failed", e)
            throw e
        }
    }

    suspend fun analyzeImage(
        bitmap: Bitmap,
        userQuestion: String,
        preferredLanguageMode: String
    ): String {
        val promptText = userQuestion.ifBlank {
            if (preferredLanguageMode == "HI") {
                "Is photo ka chhota aur upyogi vivaran Hindi mein dein aur ek Instagram caption bhi sujhaayein."
            } else {
                "Describe this image concisely and suggest a ready-to-post caption."
            }
        }
        val response = withTimeout(60_000L) {
            chatModel.generateContent(
                content {
                    image(bitmap)
                    text("Language preference: $preferredLanguageMode\n$promptText")
                }
            )
        }
        return response.text?.trim()
            ?: throw IllegalStateException("Gemini returned an empty image analysis.")
    }

    suspend fun summarizeNotifications(
        notifications: List<CapturedNotificationEntity>,
        preferredLanguageMode: String
    ): String {
        if (notifications.isEmpty()) {
            return if (preferredLanguageMode == "HI") {
                "Abhi koi nayi notification capture nahi hui hai."
            } else {
                "No recent notifications have been captured yet."
            }
        }
        val digestInput = notifications.take(12).joinToString("\n") { item ->
            "- [${item.appLabel}] ${item.title}: ${item.content}"
        }
        val prompt = """
            Language preference: $preferredLanguageMode
            Summarize these recent Android notifications in 3-4 short bullet points suitable for a female voice assistant briefing:
            $digestInput
        """.trimIndent()

        val response = withTimeout(45_000L) {
            chatModel.generateContent(prompt)
        }
        return response.text?.trim()
            ?: throw IllegalStateException("Gemini returned an empty notification summary.")
    }
}
