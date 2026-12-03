package br.com.entregafacil.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object OrderStore {
    private const val PREFS = "entrega_facil_store"
    private const val KEY = "orders"

    @Synchronized fun all(context: Context): List<Order> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val arr = JSONArray(raw)
        return (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.getJSONObject(i)
                Order(
                    id = o.optLong("id"), client = o.optString("client"), phone = o.optString("phone"),
                    address = o.optString("address"), neighborhood = o.optString("neighborhood"),
                    product = o.optString("product"), amount = o.optString("amount"),
                    payment = o.optString("payment"), rawMessage = o.optString("rawMessage"),
                    delivered = o.optBoolean("delivered"), createdAt = o.optLong("createdAt")
                )
            }.getOrNull()
        }.sortedByDescending { it.createdAt }
    }

    @Synchronized fun save(context: Context, order: Order) {
        val items = all(context).filterNot { it.id == order.id } + order
        write(context, items)
    }

    @Synchronized fun update(context: Context, transform: (Order) -> Order) {
        write(context, all(context).map(transform))
    }

    @Synchronized fun delete(context: Context, id: Long) {
        write(context, all(context).filterNot { it.id == id })
    }

    private fun write(context: Context, orders: List<Order>) {
        val arr = JSONArray()
        orders.forEach { order ->
            arr.put(JSONObject().apply {
                put("id", order.id); put("client", order.client); put("phone", order.phone)
                put("address", order.address); put("neighborhood", order.neighborhood)
                put("product", order.product); put("amount", order.amount); put("payment", order.payment)
                put("rawMessage", order.rawMessage); put("delivered", order.delivered); put("createdAt", order.createdAt)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }
}
