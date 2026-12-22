package vn.mymoney.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.launch
import vn.mymoney.App
import vn.mymoney.data.Incoming

class BankNotificationListener : NotificationListenerService() {
    private val app get() = application as App

    override fun onListenerConnected() {
        connected = this
        // Ghi bù những thông báo đến trong lúc dịch vụ bị tắt mà vẫn còn trên thanh thông báo.
        app.scope.launch { if (scanVisible() > 0) app.keeper.afterChange() }
    }

    override fun onListenerDisconnected() { connected = null }

    override fun onDestroy() {
        connected = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val items = read(sbn)
        app.scope.launch { if (items.count { app.recorder.record(it) } > 0) app.keeper.afterChange() }
    }

    private suspend fun scanVisible(): Int =
        (runCatching { activeNotifications }.getOrNull() ?: emptyArray())
            .sortedBy { it.postTime }.flatMap(::read).count { app.recorder.record(it) }

    private fun read(sbn: StatusBarNotification): List<Incoming> {
        if (sbn.packageName == packageName) return emptyList()
        val n = sbn.notification ?: return emptyList()
        val extras = n.extras
        val title = (extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: extras.getCharSequence(Notification.EXTRA_TITLE))
            ?.toString().orEmpty().trim()

        // SMS gom nhiều tin vào một thông báo; mỗi tin có giờ riêng nên đọc từng tin.
        val style = runCatching { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) }.getOrNull()
        val messages = style?.messages.orEmpty().filter { !it.text.isNullOrBlank() }
        if (messages.isNotEmpty()) return messages.map {
            Incoming(sbn.packageName, it.person?.name?.toString()?.trim() ?: title, it.text.toString().trim(), it.timestamp.takeIf { t -> t > 0 } ?: sbn.postTime)
        }

        val body = listOf(Notification.EXTRA_BIG_TEXT, Notification.EXTRA_TEXT)
            .mapNotNull { extras.getCharSequence(it)?.toString()?.trim() }.maxByOrNull { it.length }.orEmpty()
        if (body.isNotEmpty()) return listOf(Incoming(sbn.packageName, title, body, sbn.postTime))
        return extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES).orEmpty()
            .map { Incoming(sbn.packageName, title, it.toString().trim(), sbn.postTime) }
    }

    companion object {
        @Volatile private var connected: BankNotificationListener? = null

        fun hasAccess(context: Context) = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

        /** Số giao dịch mới tìm được, hoặc null nếu dịch vụ chưa chạy. */
        suspend fun scan(): Int? = connected?.scanVisible()

        /** HyperOS có thể ngắt dịch vụ; yêu cầu hệ thống nối lại. */
        fun reconnect(context: Context) {
            if (connected == null && hasAccess(context)) {
                runCatching { requestRebind(ComponentName(context, BankNotificationListener::class.java)) }
            }
        }
    }
}
