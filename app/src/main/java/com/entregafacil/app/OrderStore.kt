package com.entregafacil.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object OrderStore {
    private const val PREF = "entrega_facil"
    fun load(context: Context): MutableList<Order> {
        val raw = context.getSharedPreferences(PREF, 0).getString("orders", "[]") ?: "[]"
        val arr = JSONArray(raw)
        return MutableList(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Order(o.optLong("id"), o.optString("customer"), o.optString("phone"),
                o.optString("address"), o.optString("neighborhood"), o.optString("details"),
                o.optString("amount"), o.optString("date"), o.optBoolean("delivered"))
        }
    }
    fun save(context: Context, orders: List<Order>) {
        val arr = JSONArray()
        orders.forEach { x ->
            arr.put(JSONObject().put("id", x.id).put("customer", x.customer).put("phone", x.phone)
                .put("address", x.address).put("neighborhood", x.neighborhood).put("details", x.details)
                .put("amount", x.amount).put("date", x.date).put("delivered", x.delivered))
        }
        context.getSharedPreferences(PREF, 0).edit().putString("orders", arr.toString()).apply()
    }
}
