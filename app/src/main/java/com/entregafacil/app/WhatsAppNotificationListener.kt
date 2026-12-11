package com.entregafacil.app

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Captura notificações completas quando possível; fragmentos isolados não viram pedidos incompletos. */
class WhatsAppNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return
        val extras = sbn.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty().trim()
        val body = extras.getCharSequence("android.bigText")?.toString()
            ?: extras.getCharSequence("android.text")?.toString().orEmpty()
        if (body.isBlank()) return

        val parsed = MessageParser.parse(body) ?: return
        val safeTitle = title.takeIf {
            it.isNotBlank() && it.length <= 45 &&
                !it.contains("grupo", true) && !it.contains("entrega", true) &&
                !it.contains("pedido", true) && !it.contains("whatsapp", true)
        }.orEmpty()
        val customer = parsed.customer.ifBlank { safeTitle }
        // Não cria um cartão só com o nome do grupo ou com um fragmento de texto.
        if (customer.isBlank() || parsed.details.isBlank()) return
        if (parsed.phone.isBlank() && parsed.address.isBlank() && parsed.neighborhood.isBlank()) return

        val beds = OrderStore.loadBeds(this)
        val normalized = Normalizer.normalize(parsed.details, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT)
        val bed = beds.firstOrNull { it.name.isNotBlank() && normalized.contains(
            Normalizer.normalize(it.name, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT)
        ) }
        val date = parsed.date.ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
        val enriched = if (bed != null) parsed.copy(
            customer = customer, date = date, productId = bed.id, productName = bed.name,
            salePrice = bed.price, bedItems = listOf(BedLine(bed.id, bed.name, 1, bed.commission, bed.price)),
            amount = parsed.amount.ifBlank { java.text.NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(bed.price) }
        ) else parsed.copy(customer = customer, date = date)

        val current = OrderStore.loadOrders(this)
        val duplicate = current.any {
            it.phone.filter(Char::isDigit) == enriched.phone.filter(Char::isDigit) &&
                it.customer.equals(enriched.customer, true) && it.date == enriched.date &&
                it.details.equals(enriched.details, true)
        }
        if (!duplicate) {
            current.add(enriched)
            OrderStore.saveOrders(this, current)
        }
    }
}
