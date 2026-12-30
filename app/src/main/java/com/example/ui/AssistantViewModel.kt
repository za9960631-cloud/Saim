package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AssistantRepository
import com.example.data.DeviceActionExecutor
import com.example.data.PlaceholderAssistantRepository
import com.example.domain.AssistantTurnResponse
import com.example.domain.AssistantUiState
import com.example.domain.ChatMessage
import com.example.domain.MessageSender
import com.example.domain.PendingSmsDraft
import com.example.domain.SmsCardStatus
import com.example.domain.ToolBadge
import com.example.domain.ToolCallRecord
import com.example.domain.ToolResult
import com.example.voice.SpeechManager
import com.example.voice.TtsManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val deviceExecutor = DeviceActionExecutor(application.applicationContext)
    private val repository: AssistantRepository = PlaceholderAssistantRepository()
    private val speechManager = SpeechManager(application.applicationContext)
    private val ttsManager = TtsManager(application.applicationContext)

    private val _uiState = MutableStateFlow(
        AssistantUiState(
            isPlaceholderMode = repository.isPlaceholderMode,
            hasMicPermission = deviceExecutor.hasMicPermission(),
            hasSmsPermission = deviceExecutor.hasSmsPermission(),
            installedApps = deviceExecutor.getInstalledLaunchableApps()
        )
    )
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    init {
        observeSpeech()
        observeTts()
    }

    private fun observeSpeech() {
        viewModelScope.launch {
            speechManager.state.collect { speech ->
                _uiState.update { state ->
                    state.copy(
                        isListening = speech.isListening,
                        partialTranscript = speech.partialText,
                        audioRmsLevel = speech.rmsNormalized,
                        transientError = speech.errorMessage ?: state.transientError
                    )
                }
                val finalUtterance = speech.finalText
                if (!finalUtterance.isNullOrBlank()) {
                    speechManager.clearFinalResult()
                    submitMessage(finalUtterance)
                }
            }
        }
    }

    private fun observeTts() {
        viewModelScope.launch {
            ttsManager.isSpeaking.collect { speaking ->
                _uiState.update { it.copy(isSpeaking = speaking) }
            }
        }
    }

    fun refreshEnvironmentState() {
        _uiState.update {
            it.copy(
                hasMicPermission = deviceExecutor.hasMicPermission(),
                hasSmsPermission = deviceExecutor.hasSmsPermission(),
                installedApps = deviceExecutor.getInstalledLaunchableApps()
            )
        }
    }

    fun onDraftChanged(text: String) {
        _uiState.update { it.copy(draftInput = text) }
    }

    fun toggleTheme() {
        _uiState.update { it.copy(darkTheme = !it.darkTheme) }
    }

    fun toggleTts() {
        val next = !_uiState.value.ttsEnabled
        if (!next) {
            ttsManager.stop()
        }
        _uiState.update { it.copy(ttsEnabled = next) }
    }

    fun speakMessage(text: String) {
        ttsManager.speak(text)
    }

    fun setToolsSheetOpen(open: Boolean) {
        if (open) {
            refreshEnvironmentState()
        }
        _uiState.update { it.copy(isToolsSheetOpen = open) }
    }

    fun clearTransientError() {
        _uiState.update { it.copy(transientError = null) }
    }

    fun onMicButtonPressed(hasMicPermission: Boolean) {
        _uiState.update { it.copy(hasMicPermission = hasMicPermission) }
        if (!hasMicPermission) {
            val notice = "Mic permission was denied, so I can't listen right now. You can still type to me anytime."
            appendAssistantReply(notice, isPlaceholder = false, speakAloud = false)
            return
        }

        if (_uiState.value.isListening) {
            speechManager.stopListening()
        } else {
            ttsManager.stop()
            _uiState.update { it.copy(transientError = null, partialTranscript = "") }
            speechManager.startListening()
        }
    }

    fun onMicPermissionDenied() {
        _uiState.update {
            it.copy(
                hasMicPermission = false,
                transientError = "Microphone permission denied. Tap the mic to allow it, or type instead."
            )
        }
    }

    fun submitTypedDraft() {
        val text = _uiState.value.draftInput.trim()
        if (text.isEmpty()) return
        _uiState.update { it.copy(draftInput = "") }
        submitMessage(text)
    }

    fun submitMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        ttsManager.stop()
        speechManager.stopListening()

        val userMsg = ChatMessage(sender = MessageSender.USER, text = text)
        val pendingSms = _uiState.value.activePendingSms

        _uiState.update {
            it.copy(
                messages = it.messages + userMsg,
                isThinking = true,
                partialTranscript = "",
                transientError = null
            )
        }

        viewModelScope.launch {
            delay(220L)
            val turn = repository.respond(userMessage = text, pendingSms = pendingSms)
            _uiState.update { it.copy(isThinking = false) }
            handleTurnResponse(turn, pendingSms)
        }
    }

    private fun handleTurnResponse(
        turn: AssistantTurnResponse,
        pendingSms: PendingSmsDraft?
    ) {
        when (turn) {
            is AssistantTurnResponse.SpeakReply -> {
                appendAssistantReply(
                    text = turn.text,
                    isPlaceholder = turn.isPlaceholder,
                    speakAloud = true
                )
            }

            is AssistantTurnResponse.RequestOpenApp -> {
                executeOpenApp(turn.appName, turn.isPlaceholder)
            }

            is AssistantTurnResponse.RequestSmsConfirmation -> {
                val draft = PendingSmsDraft(
                    phoneNumber = turn.phoneNumber,
                    message = turn.message,
                    status = SmsCardStatus.AWAITING_CONFIRMATION
                )
                val badge = ToolBadge(
                    toolName = "send_sms",
                    summary = "Waiting for confirmation (user_confirmed=false)",
                    isSuccess = true,
                    isPending = true
                )
                logToolCall(
                    toolName = "send_sms",
                    args = """phone_number="${turn.phoneNumber}", message="${turn.message}", user_confirmed=false""",
                    outcome = "Paused for explicit user confirmation",
                    isSuccess = true
                )
                appendAssistantReply(
                    text = turn.promptText,
                    badge = badge,
                    smsDraft = draft,
                    isPlaceholder = turn.isPlaceholder,
                    speakAloud = true
                )
            }

            is AssistantTurnResponse.ConfirmPendingSms -> {
                if (pendingSms != null) {
                    confirmAndSendSms(pendingSms.id)
                } else {
                    appendAssistantReply(
                        text = "There's no text waiting to be sent right now.",
                        isPlaceholder = turn.isPlaceholder,
                        speakAloud = true
                    )
                }
            }

            is AssistantTurnResponse.CancelPendingSms -> {
                if (pendingSms != null) {
                    cancelPendingSms(pendingSms.id)
                } else {
                    appendAssistantReply(
                        text = "Nothing to cancel right now.",
                        isPlaceholder = turn.isPlaceholder,
                        speakAloud = true
                    )
                }
            }
        }
    }

    private fun executeOpenApp(appName: String, isPlaceholder: Boolean) {
        when (val result = deviceExecutor.openApp(appName)) {
            is ToolResult.AppOpened -> {
                logToolCall(
                    toolName = "open_app",
                    args = """app_name="$appName"""",
                    outcome = "Opened ${result.displayName}",
                    isSuccess = true
                )
                appendAssistantReply(
                    text = "Opening ${result.displayName} for you now.",
                    badge = ToolBadge(
                        toolName = "open_app",
                        summary = """open_app("${result.displayName}")""",
                        isSuccess = true
                    ),
                    isPlaceholder = isPlaceholder,
                    speakAloud = true
                )
            }

            is ToolResult.AppNotInstalled -> {
                logToolCall(
                    toolName = "open_app",
                    args = """app_name="$appName"""",
                    outcome = "App not installed",
                    isSuccess = false
                )
                appendAssistantReply(
                    text = "I couldn't find ${result.requestedName} on your phone. Looks like it isn't installed.",
                    badge = ToolBadge(
                        toolName = "open_app",
                        summary = """Not installed: "${result.requestedName}"""",
                        isSuccess = false
                    ),
                    isPlaceholder = isPlaceholder,
                    speakAloud = true
                )
            }

            is ToolResult.PermissionDenied -> {
                logToolCall(
                    toolName = "open_app",
                    args = """app_name="$appName"""",
                    outcome = "Permission denied",
                    isSuccess = false
                )
                appendAssistantReply(
                    text = result.humanReason,
                    badge = ToolBadge(
                        toolName = "open_app",
                        summary = "Permission denied",
                        isSuccess = false
                    ),
                    isPlaceholder = isPlaceholder,
                    speakAloud = true
                )
            }

            is ToolResult.Error -> {
                logToolCall(
                    toolName = "open_app",
                    args = """app_name="$appName"""",
                    outcome = result.message,
                    isSuccess = false
                )
                appendAssistantReply(
                    text = result.message,
                    badge = ToolBadge(
                        toolName = "open_app",
                        summary = "Couldn't open app",
                        isSuccess = false
                    ),
                    isPlaceholder = isPlaceholder,
                    speakAloud = true
                )
            }

            else -> Unit
        }
    }

    fun confirmAndSendSms(draftId: String) {
        val draft = findDraft(draftId) ?: return
        if (draft.status == SmsCardStatus.SENT || draft.status == SmsCardStatus.SENDING) return

        updateDraft(draftId) { it.copy(status = SmsCardStatus.SENDING, errorDetail = null) }

        val result = deviceExecutor.sendSms(
            phoneNumber = draft.phoneNumber,
            message = draft.message,
            userConfirmed = true
        )

        when (result) {
            is ToolResult.SmsSent -> {
                updateDraft(draftId) { it.copy(status = SmsCardStatus.SENT, errorDetail = null) }
                updateBadgeForDraft(
                    draftId,
                    ToolBadge(
                        toolName = "send_sms",
                        summary = "Sent with user_confirmed=true",
                        isSuccess = true
                    )
                )
                logToolCall(
                    toolName = "send_sms",
                    args = """phone_number="${draft.phoneNumber}", message="${draft.message}", user_confirmed=true""",
                    outcome = "SMS sent",
                    isSuccess = true
                )
                appendAssistantReply(
                    text = "Done! Your text to ${draft.phoneNumber} has been sent.",
                    isPlaceholder = false,
                    speakAloud = true
                )
            }

            is ToolResult.PermissionDenied -> {
                _uiState.update { it.copy(hasSmsPermission = false) }
                updateDraft(draftId) {
                    it.copy(
                        status = SmsCardStatus.PERMISSION_DENIED,
                        errorDetail = result.humanReason
                    )
                }
                updateBadgeForDraft(
                    draftId,
                    ToolBadge(
                        toolName = "send_sms",
                        summary = "SMS permission denied",
                        isSuccess = false
                    )
                )
                logToolCall(
                    toolName = "send_sms",
                    args = """phone_number="${draft.phoneNumber}", user_confirmed=true""",
                    outcome = "Permission denied (SEND_SMS)",
                    isSuccess = false
                )
                appendAssistantReply(
                    text = "SMS permission was denied, so I couldn't send that automatically. You can grant permission and try again, or tap Open in Messages.",
                    isPlaceholder = false,
                    speakAloud = true
                )
            }

            is ToolResult.ConfirmationRequired -> {
                updateDraft(draftId) {
                    it.copy(status = SmsCardStatus.AWAITING_CONFIRMATION)
                }
            }

            is ToolResult.Error -> {
                updateDraft(draftId) {
                    it.copy(status = SmsCardStatus.FAILED, errorDetail = result.message)
                }
                updateBadgeForDraft(
                    draftId,
                    ToolBadge(
                        toolName = "send_sms",
                        summary = "Send failed",
                        isSuccess = false
                    )
                )
                logToolCall(
                    toolName = "send_sms",
                    args = """phone_number="${draft.phoneNumber}", user_confirmed=true""",
                    outcome = result.message,
                    isSuccess = false
                )
                appendAssistantReply(
                    text = result.message,
                    isPlaceholder = false,
                    speakAloud = true
                )
            }

            else -> Unit
        }
    }

    fun onSmsPermissionResult(granted: Boolean, pendingDraftId: String?) {
        _uiState.update { it.copy(hasSmsPermission = granted) }
        if (pendingDraftId == null) return

        if (granted) {
            confirmAndSendSms(pendingDraftId)
        } else {
            updateDraft(pendingDraftId) {
                it.copy(
                    status = SmsCardStatus.PERMISSION_DENIED,
                    errorDetail = "SMS permission was denied. You can still open this draft in Messages."
                )
            }
            updateBadgeForDraft(
                pendingDraftId,
                ToolBadge(
                    toolName = "send_sms",
                    summary = "SMS permission denied",
                    isSuccess = false
                )
            )
            logToolCall(
                toolName = "send_sms",
                args = "permission=SEND_SMS",
                outcome = "Denied by user",
                isSuccess = false
            )
            appendAssistantReply(
                text = "No problem—SMS permission was denied, so I didn't send it. You can tap Open in Messages if you'd rather send it from there.",
                isPlaceholder = false,
                speakAloud = true
            )
        }
    }

    fun cancelPendingSms(draftId: String) {
        val draft = findDraft(draftId) ?: return
        updateDraft(draftId) { it.copy(status = SmsCardStatus.CANCELLED) }
        updateBadgeForDraft(
            draftId,
            ToolBadge(
                toolName = "send_sms",
                summary = "Cancelled by user",
                isSuccess = false
            )
        )
        logToolCall(
            toolName = "send_sms",
            args = """phone_number="${draft.phoneNumber}", user_confirmed=false""",
            outcome = "Cancelled before sending",
            isSuccess = true
        )
        appendAssistantReply(
            text = "Okay, cancelled. I didn't send that message.",
            isPlaceholder = false,
            speakAloud = true
        )
    }

    fun openDraftInMessagesApp(draftId: String) {
        val draft = findDraft(draftId) ?: return
        when (val result = deviceExecutor.openInMessagesApp(draft.phoneNumber, draft.message)) {
            is ToolResult.AppOpened -> {
                logToolCall(
                    toolName = "open_messages",
                    args = """to="${draft.phoneNumber}"""",
                    outcome = "Opened draft in Messages",
                    isSuccess = true
                )
                appendAssistantReply(
                    text = "I opened your draft in Messages so you can hit send from there.",
                    isPlaceholder = false,
                    speakAloud = true
                )
            }

            is ToolResult.AppNotInstalled -> {
                appendAssistantReply(
                    text = "I couldn't find a Messages app on this phone to open that draft.",
                    isPlaceholder = false,
                    speakAloud = true
                )
            }

            is ToolResult.PermissionDenied -> {
                appendAssistantReply(
                    text = result.humanReason,
                    isPlaceholder = false,
                    speakAloud = true
                )
            }

            is ToolResult.Error -> {
                appendAssistantReply(
                    text = result.message,
                    isPlaceholder = false,
                    speakAloud = true
                )
            }

            else -> Unit
        }
    }

    fun clearConversation() {
        ttsManager.stop()
        speechManager.stopListening()
        _uiState.update {
            it.copy(
                messages = emptyList(),
                draftInput = "",
                partialTranscript = "",
                transientError = null,
                isThinking = false
            )
        }
    }

    private fun appendAssistantReply(
        text: String,
        badge: ToolBadge? = null,
        smsDraft: PendingSmsDraft? = null,
        isPlaceholder: Boolean,
        speakAloud: Boolean
    ) {
        val msg = ChatMessage(
            sender = MessageSender.ASSISTANT,
            text = text,
            toolBadge = badge,
            smsDraft = smsDraft,
            isPlaceholderResponse = isPlaceholder
        )
        _uiState.update { it.copy(messages = it.messages + msg) }
        if (speakAloud && _uiState.value.ttsEnabled) {
            ttsManager.speak(text)
        }
    }

    private fun logToolCall(
        toolName: String,
        args: String,
        outcome: String,
        isSuccess: Boolean
    ) {
        val entry = ToolCallRecord(
            toolName = toolName,
            argumentsDisplay = args,
            outcome = outcome,
            isSuccess = isSuccess
        )
        _uiState.update { it.copy(toolLogs = listOf(entry) + it.toolLogs) }
    }

    private fun findDraft(draftId: String): PendingSmsDraft? =
        _uiState.value.messages.firstNotNullOfOrNull { msg ->
            msg.smsDraft?.takeIf { it.id == draftId }
        }

    private fun updateDraft(
        draftId: String,
        transform: (PendingSmsDraft) -> PendingSmsDraft
    ) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { msg ->
                    if (msg.smsDraft?.id == draftId) {
                        msg.copy(smsDraft = transform(msg.smsDraft))
                    } else {
                        msg
                    }
                }
            )
        }
    }

    private fun updateBadgeForDraft(draftId: String, badge: ToolBadge) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { msg ->
                    if (msg.smsDraft?.id == draftId) {
                        msg.copy(toolBadge = badge)
                    } else {
                        msg
                    }
                }
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        speechManager.destroy()
        ttsManager.shutdown()
    }
}
