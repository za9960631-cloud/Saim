package com.example.domain

import java.util.UUID

enum class MessageSender {
    USER,
    ASSISTANT
}

enum class SmsCardStatus {
    AWAITING_CONFIRMATION,
    SENDING,
    SENT,
    CANCELLED,
    PERMISSION_DENIED,
    FAILED
}

data class PendingSmsDraft(
    val id: String = UUID.randomUUID().toString(),
    val phoneNumber: String,
    val message: String,
    val status: SmsCardStatus = SmsCardStatus.AWAITING_CONFIRMATION,
    val errorDetail: String? = null
)

data class ToolBadge(
    val toolName: String,
    val summary: String,
    val isSuccess: Boolean,
    val isPending: Boolean = false
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val sender: MessageSender,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val toolBadge: ToolBadge? = null,
    val smsDraft: PendingSmsDraft? = null,
    val isPlaceholderResponse: Boolean = false
)

data class ToolCallRecord(
    val id: String = UUID.randomUUID().toString(),
    val toolName: String,
    val argumentsDisplay: String,
    val outcome: String,
    val isSuccess: Boolean,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

sealed interface ToolResult {
    data class AppOpened(val displayName: String, val packageName: String) : ToolResult
    data class AppNotInstalled(val requestedName: String) : ToolResult
    data class SmsSent(val phoneNumber: String, val message: String) : ToolResult
    data class ConfirmationRequired(val phoneNumber: String, val message: String) : ToolResult
    data class PermissionDenied(val permissionName: String, val humanReason: String) : ToolResult
    data class Error(val message: String) : ToolResult
}

sealed interface AssistantTurnResponse {
    data class SpeakReply(
        val text: String,
        val isPlaceholder: Boolean = true
    ) : AssistantTurnResponse

    data class RequestOpenApp(
        val appName: String,
        val introText: String? = null,
        val isPlaceholder: Boolean = true
    ) : AssistantTurnResponse

    data class RequestSmsConfirmation(
        val phoneNumber: String,
        val message: String,
        val promptText: String,
        val isPlaceholder: Boolean = true
    ) : AssistantTurnResponse

    data class ConfirmPendingSms(
        val isPlaceholder: Boolean = true
    ) : AssistantTurnResponse

    data class CancelPendingSms(
        val isPlaceholder: Boolean = true
    ) : AssistantTurnResponse
}

enum class OrbPhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    CONFIRMING
}

data class AssistantUiState(
    val messages: List<ChatMessage> = emptyList(),
    val toolLogs: List<ToolCallRecord> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val draftInput: String = "",
    val partialTranscript: String = "",
    val isListening: Boolean = false,
    val isThinking: Boolean = false,
    val isSpeaking: Boolean = false,
    val ttsEnabled: Boolean = true,
    val audioRmsLevel: Float = 0f,
    val hasMicPermission: Boolean = false,
    val hasSmsPermission: Boolean = false,
    val isToolsSheetOpen: Boolean = false,
    val isPlaceholderMode: Boolean = true,
    val transientError: String? = null,
    val darkTheme: Boolean = true
) {
    val activePendingSms: PendingSmsDraft?
        get() = messages.asReversed()
            .firstNotNullOfOrNull { msg ->
                msg.smsDraft?.takeIf { it.status == SmsCardStatus.AWAITING_CONFIRMATION }
            }

    val orbPhase: OrbPhase
        get() = when {
            isListening -> OrbPhase.LISTENING
            isThinking -> OrbPhase.THINKING
            activePendingSms != null -> OrbPhase.CONFIRMING
            isSpeaking -> OrbPhase.SPEAKING
            else -> OrbPhase.IDLE
        }
}
