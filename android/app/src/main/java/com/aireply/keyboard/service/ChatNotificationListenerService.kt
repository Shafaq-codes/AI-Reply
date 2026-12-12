package com.aireply.keyboard.service

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.aireply.keyboard.data.AiReplyApiClient
import com.aireply.keyboard.data.LocalChatStore
import com.aireply.keyboard.data.PrefsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ChatNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var prefs: PrefsManager
    private lateinit var chatStore: LocalChatStore
    private lateinit var apiClient: AiReplyApiClient

    private val whitelistedPackages = setOf(
        "com.instagram.android"
    )

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
        chatStore = LocalChatStore(this)
        apiClient = AiReplyApiClient(prefs)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in whitelistedPackages) return

        val extras = sbn.notification.extras ?: return
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val message = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

        if (message.isBlank() || message.equals(prefs.lastIncomingMessage, ignoreCase = true)) {
            return
        }

        prefs.lastIncomingSender = sender.ifBlank { "Friend" }
        prefs.lastIncomingMessage = message
        prefs.lastIncomingTimestamp = System.currentTimeMillis()

        // Only auto-reply if user explicitly enabled it AND 3-day / 50-pair learning is ready
        if (prefs.autoReplyEnabled && chatStore.isTrainingReady()) {
            val replyAction = findReplyAction(sbn.notification) ?: return
            val remoteInput = replyAction.remoteInputs?.firstOrNull() ?: return

            scope.launch {
                val examples = chatStore.getRecentPairs(limit = 6)
                val result = apiClient.fetchSuggestions(message, examples) ?: return@launch
                val autoReplyText = result.autoReply.trim()
                if (autoReplyText.isBlank()) return@launch

                // Small human-like delay before sending
                delay(1500L)
                sendNotificationReply(replyAction, remoteInput, autoReplyText)
            }
        }
    }

    private fun findReplyAction(notification: Notification): Notification.Action? {
        return notification.actions?.firstOrNull { action ->
            action.remoteInputs?.any { it.allowFreeFormInput } == true
        }
    }

    private fun sendNotificationReply(
        action: Notification.Action,
        remoteInput: RemoteInput,
        replyText: String
    ) {
        val intent = Intent()
        val bundle = Bundle().apply {
            putCharSequence(remoteInput.resultKey, replyText)
        }
        RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, bundle)
        runCatching {
            action.actionIntent.send(this, 0, intent)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
