package com.entregafacil.app

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class WhatsAppNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return
        val extras = sbn.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val body = extras.getCharSequence("android.bigText")?.toString()
            ?: extras.getCharSequence("android.text")?.toString().orEmpty()
        val parsed = MessageParser.parse("Cliente: $title\n$body") ?: return
        val current = OrderStore.loadOrders(this)
        if (current.none { it.customer.equals(parsed.customer, true) && it.phone == parsed.phone && it.details == parsed.details }) {
            current.add(parsed)
            OrderStore.saveOrders(this, current)
        }
    }
}
