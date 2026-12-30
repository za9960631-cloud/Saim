package com.example.data

import com.example.domain.AssistantTurnResponse
import com.example.domain.PendingSmsDraft

/**
 * Single AI gateway interface for Vox.
 * Because Firebase setup was declined, this is backed by [PlaceholderAssistantRepository]
 * returning clearly labeled sample responses. When Firebase is enabled later, a Gemini
 * Firebase AI Logic implementation can drop straight behind this interface.
 */
interface AssistantRepository {
    val isPlaceholderMode: Boolean

    suspend fun respond(
        userMessage: String,
        pendingSms: PendingSmsDraft?
    ): AssistantTurnResponse
}

class PlaceholderAssistantRepository : AssistantRepository {
    override val isPlaceholderMode: Boolean = true

    override suspend fun respond(
        userMessage: String,
        pendingSms: PendingSmsDraft?
    ): AssistantTurnResponse {
        val text = userMessage.trim()
        val lower = text.lowercase()

        // 1. Handle explicit voice/text confirmation or cancellation when an SMS draft is pending
        if (pendingSms != null) {
            if (isAffirmative(lower)) {
                return AssistantTurnResponse.ConfirmPendingSms(isPlaceholder = true)
            }
            if (isNegative(lower)) {
                return AssistantTurnResponse.CancelPendingSms(isPlaceholder = true)
            }
        }

        // 2. Detect open_app intent
        openAppRegex.find(text)?.let { match ->
            val rawApp = match.groupValues[1]
                .trim()
                .trimEnd('.', '!', '?', ',')
                .removePrefix("the ")
                .removeSuffix(" app")
                .trim()
            if (rawApp.isNotBlank()) {
                return AssistantTurnResponse.RequestOpenApp(
                    appName = rawApp,
                    isPlaceholder = true
                )
            }
        }

        // 3. Detect send_sms intent
        if (looksLikeSmsIntent(lower)) {
            val phoneMatch = phoneNumberRegex.find(text)
            if (phoneMatch == null) {
                return AssistantTurnResponse.SpeakReply(
                    text = "Sure, I can draft that text. What phone number should I send it to?",
                    isPlaceholder = true
                )
            }
            val phone = phoneMatch.value.trim().replace(Regex("\\s+"), " ")
            val extractedBody = extractMessageBody(text, phoneMatch.range)

            if (extractedBody.isBlank()) {
                return AssistantTurnResponse.SpeakReply(
                    text = "Got the number $phone. What do you want the message to say?",
                    isPlaceholder = true
                )
            }

            val spokenPrompt =
                "Just to be sure, do you want me to text $phone saying: \"$extractedBody\"?"

            return AssistantTurnResponse.RequestSmsConfirmation(
                phoneNumber = phone,
                message = extractedBody,
                promptText = spokenPrompt,
                isPlaceholder = true
            )
        }

        // 4. Casual conversational replies (sample mode)
        val reply = when {
            lower in setOf("hi", "hello", "hey", "hey vox", "hi vox", "yo") ->
                "Hey! Good to hear from you. Want me to open an app or send a quick text?"

            "what can you do" in lower || "help" in lower ->
                "I can open apps on your phone and send text messages after checking with you first. Try saying open Camera, or text 555-0199 I'm on my way."

            "thank" in lower ->
                "Anytime! Just let me know if you need anything else."

            "who are you" in lower || "your name" in lower ->
                "I'm Vox, your quick hands-free helper. I'm in sample mode right now since Firebase AI isn't connected yet."

            else ->
                "I'm running in sample mode right now, so I can't chat freely until Firebase AI is connected. I can still open apps for you or draft a text with your confirmation."
        }

        return AssistantTurnResponse.SpeakReply(
            text = reply,
            isPlaceholder = true
        )
    }

    private fun isAffirmative(lower: String): Boolean {
        val cleaned = lower.trimEnd('.', '!', '?').trim()
        return cleaned in setOf(
            "yes", "yeah", "yep", "yup", "sure", "ok", "okay", "confirm",
            "send", "send it", "yes send it", "go ahead", "do it", "please send"
        ) || cleaned.startsWith("yes, send") || cleaned.startsWith("yes send")
    }

    private fun isNegative(lower: String): Boolean {
        val cleaned = lower.trimEnd('.', '!', '?').trim()
        return cleaned in setOf(
            "no", "nope", "nah", "cancel", "stop", "don't send",
            "do not send", "never mind", "nevermind", "abort", "skip"
        ) || cleaned.startsWith("no,") || cleaned.startsWith("cancel")
    }

    private fun looksLikeSmsIntent(lower: String): Boolean {
        return lower.startsWith("text ") ||
            lower.startsWith("sms ") ||
            lower.startsWith("send sms") ||
            lower.startsWith("send a text") ||
            lower.startsWith("send text") ||
            lower.startsWith("send a message") ||
            lower.startsWith("message ") ||
            "text to " in lower ||
            "sms to " in lower
    }

    private fun extractMessageBody(fullText: String, phoneRange: IntRange): String {
        val afterPhone = fullText.substring((phoneRange.last + 1).coerceAtMost(fullText.length)).trim()
        if (afterPhone.isBlank()) return ""

        val stripped = afterPhone
            .removePrefix(":")
            .removePrefix(",")
            .removePrefix("-")
            .trim()
            .replace(Regex("^(?:that says|saying|with message|message|with text|text)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
            .trim('"', '\'', '“', '”')
            .trim()
        return stripped
    }

    companion object {
        private val openAppRegex = Regex(
            pattern = """^(?:hey vox,?\s+|please\s+|can you\s+|could you\s+)?(?:open|launch|start|run)\s+(.+)$""",
            option = RegexOption.IGNORE_CASE
        )

        // Matches international or local phone numbers like +1 555-0199, (555) 123-4567, 5550199
        private val phoneNumberRegex = Regex(
            pattern = """\+?\d[\d\s\-().]{5,}\d"""
        )
    }
}
