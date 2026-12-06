package dev.caraalink.hub.messages.live

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.preference.PreferenceManager
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.MessageSource
import dev.caraalink.hub.core.Msg
import dev.caraalink.hub.messages.DrivingInbox
import dev.caraalink.hub.messages.DrivingWindow
import dev.caraalink.hub.messages.MessageApp
import dev.caraalink.hub.messages.MessageParser
import dev.caraalink.hub.messages.NotificationSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Driving mode (FEATURES-v3 F12): WhatsApp, SMS and Telegram messages and missed calls that arrive while
 * driving, from WS3's notification listener ([onPosted]). Replies go through the notification's own "Reply"
 * action, the same way a smartwatch replies, so nothing needs a WhatsApp account or API. Keeps nothing on disk.
 */
object LiveMessageSource : MessageSource {

    private val box = DrivingInbox()
    private val replyActions = HashMap<String, Notification.Action>()

    private val _inbox = MutableStateFlow<List<Msg>>(emptyList())
    override val inbox: StateFlow<List<Msg>> = _inbox.asStateFlow()

    private val _arrived = MutableStateFlow<Msg?>(null)
    /** The newest message for the car's banner; null once dismissed, silenced or not driving. */
    val arrived: StateFlow<Msg?> = _arrived.asStateFlow()

    private val _silenced = MutableStateFlow(false)
    /** «اسكت الكل»: no banner until the car parks. Messages are still kept and auto-replied. */
    val silenced: StateFlow<Boolean> = _silenced.asStateFlow()

    @Volatile private var appContext: Context? = null
    private val logger by lazy { appContext?.let { DiagnosticLogger(it, "hub-msg") } }

    fun silenceUntilParked() {
        _silenced.value = true
        _arrived.value = null
    }

    fun dismissBanner() { _arrived.value = null }

    @Synchronized
    override fun clear() {
        box.clear()
        replyActions.clear()
        _inbox.value = emptyList()
        _arrived.value = null
    }

    override suspend fun reply(key: String, text: String): Boolean {
        val ctx = appContext ?: return false
        val action = synchronized(this) { replyActions[key] } ?: return false
        return send(ctx, action, text).also { logger?.log("reply ${if (it) "sent" else "failed"}") }
    }

    /** From [dev.caraalink.hub.media.HubNotificationListener]; cheap for every other app's notification. */
    fun onPosted(context: Context, sbn: StatusBarNotification) {
        if (MessageApp.of(sbn.packageName) == null) return
        appContext = context.applicationContext
        val n = sbn.notification
        val action = replyActionOf(n)
        val msg = MessageParser.parse(snapshotOf(sbn, action != null)) ?: return
        val now = System.currentTimeMillis()
        val driving = HubServices.installed && DrivingWindow.isDriving(HubServices.drive.state.value, now)
        if (!driving) _silenced.value = false
        val settings = HubSettings.read(PreferenceManager.getDefaultSharedPreferences(context))
        val decision = synchronized(this) {
            if (action != null) replyActions[msg.key] = action
            box.onMessage(msg, driving, now, DrivingInbox.Settings(settings.autoReplyOn, settings.autoReplyText, settings.autoReplyAllow))
                .also { publish() }
        }
        if (!decision.keep) return
        if (!_silenced.value) _arrived.value = _inbox.value.firstOrNull { it.key == msg.key }
        val autoReply = decision.autoReply ?: return
        val sent = action != null && send(context, action, autoReply)
        logger?.log("auto-reply to ${msg.app}: ${if (sent) "sent" else "failed"}")
        if (!sent) synchronized(this) { box.replyFailed(msg); publish() }
    }

    /** The notification is gone (read on the phone): keep the message, but it can no longer be answered. */
    fun onRemoved(sbn: StatusBarNotification) {
        if (MessageApp.of(sbn.packageName) == null) return
        synchronized(this) {
            if (replyActions.remove(sbn.key) == null) return
            _inbox.value = _inbox.value.map { if (it.key == sbn.key) it.copy(canReply = false) else it }
        }
    }

    private fun publish() { _inbox.value = box.inbox }

    private fun snapshotOf(sbn: StatusBarNotification, canReply: Boolean): NotificationSnapshot {
        val n = sbn.notification
        val x = n.extras
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val me = style?.user?.name?.toString()
        val lines = style?.messages.orEmpty().mapNotNull { m ->
            val text = m.text?.toString() ?: return@mapNotNull null
            val who = m.person?.name?.toString()?.takeIf { it != me }
            who to text
        }
        return NotificationSnapshot(
            key = sbn.key,
            packageName = sbn.packageName,
            postedAtMs = sbn.postTime,
            category = n.category,
            isGroupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            title = x.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = x.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            conversationTitle = style?.conversationTitle?.toString() ?: x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
            isGroupConversation = style?.isGroupConversation ?: x.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION),
            lines = lines,
            hasReplyAction = canReply,
        )
    }

    /** The action a watch would use to reply: free-form text input, the "reply" one first. */
    private fun replyActionOf(n: Notification): Notification.Action? {
        val all = n.actions.orEmpty().toList() + Notification.WearableExtender(n).actions
        val typed = all.filter { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        return typed.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY } ?: typed.firstOrNull()
    }

    private fun send(context: Context, action: Notification.Action, text: String): Boolean {
        val inputs = action.remoteInputs ?: return false
        val results = Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } }
        val fill = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        RemoteInput.addResultsToIntent(inputs, fill, results)
        RemoteInput.setResultsSource(fill, RemoteInput.SOURCE_FREE_FORM_INPUT)
        return try {
            action.actionIntent.send(context, 0, fill)
            true
        } catch (_: PendingIntent.CanceledException) {
            false
        }
    }
}
