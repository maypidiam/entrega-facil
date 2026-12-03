package br.com.entregafacil.app

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.os.Bundle

class WhatsAppNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // WhatsApp Messenger. WhatsApp Business package: com.whatsapp.w4b
        if (sbn.packageName != "com.whatsapp" && sbn.packageName != "com.whatsapp.w4b") return
        val extras: Bundle = sbn.notification.extras ?: return
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString().orEmpty()
        val big = extras.getCharSequence("android.bigText")?.toString().orEmpty()
        val combined = listOf(title, text, big).filter { it.isNotBlank() }.distinct().joinToString("\n")
        val order = MessageParser.parse(combined) ?: return
        // Keep the notification text so the user can inspect and correct extracted fields.
        OrderStore.save(applicationContext, order.copy(rawMessage = combined))
    }
}
