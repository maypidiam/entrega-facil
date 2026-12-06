package com.entregafacil.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object OrderStore {
    private const val PREF = "entrega_facil_v3"
    private fun prefs(c: Context) = c.getSharedPreferences(PREF, 0)
    fun loadOrders(c: Context): MutableList<Order> {
        val current = prefs(c).getString("orders", null)
        val legacy = if (current == null) c.getSharedPreferences("entrega_facil", 0).getString("orders", "[]") else current
        val loaded = readArray(legacy) { o ->
        val people = o.optJSONArray("deliveryPeople") ?: JSONArray()
        Order(
            id=o.optLong("id", System.currentTimeMillis()), customer=o.optString("customer"), phone=o.optString("phone"),
            address=o.optString("address"), neighborhood=o.optString("neighborhood"), details=o.optString("details"),
            amount=o.optString("amount"), date=o.optString("date"), time=o.optString("time"), delivered=o.optBoolean("delivered"),
            sellerId=o.optLong("sellerId"), sellerName=o.optString("sellerName"), sellerPhoto=o.optString("sellerPhoto"),
            sellerCommission=o.optDouble("sellerCommission"), deliveryPeople=List(people.length()) { i ->
                val p=people.getJSONObject(i); AssignedPerson(p.optLong("id"),p.optString("name"),p.optString("photo"),p.optDouble("fee"))
            }, deliveredAt=o.optLong("deliveredAt"), productId=o.optLong("productId"), productName=o.optString("productName"), salePrice=o.optDouble("salePrice"), bedItems=List((o.optJSONArray("bedItems") ?: JSONArray()).length()) { i -> val b=(o.optJSONArray("bedItems") ?: JSONArray()).getJSONObject(i); BedLine(b.optLong("productId"),b.optString("name"),b.optInt("quantity",1),b.optDouble("unitCommission")) }
        )
        }
        if (current == null && loaded.isNotEmpty()) saveOrders(c, loaded)
        return loaded
    }
    fun saveOrders(c: Context, list: List<Order>) {
        val a=JSONArray(); list.forEach { x ->
            val ps=JSONArray(); x.deliveryPeople.forEach { p -> ps.put(JSONObject().put("id",p.id).put("name",p.name).put("photo",p.photo).put("fee",p.fee)) }
            a.put(JSONObject().put("id",x.id).put("customer",x.customer).put("phone",x.phone).put("address",x.address)
                .put("neighborhood",x.neighborhood).put("details",x.details).put("amount",x.amount).put("date",x.date).put("time",x.time)
                .put("delivered",x.delivered).put("sellerId",x.sellerId).put("sellerName",x.sellerName).put("sellerPhoto",x.sellerPhoto)
                .put("sellerCommission",x.sellerCommission).put("deliveryPeople",ps).put("deliveredAt",x.deliveredAt)
                .put("productId",x.productId).put("productName",x.productName).put("salePrice",x.salePrice).put("bedItems",JSONArray().also { a -> x.bedItems.forEach { b -> a.put(JSONObject().put("productId",b.productId).put("name",b.name).put("quantity",b.quantity).put("unitCommission",b.unitCommission)) } }))
        }; prefs(c).edit().putString("orders",a.toString()).apply()
    }
    fun loadPeople(c: Context)=readArray(prefs(c).getString("people","[]")) { o -> Person(o.optLong("id"),o.optString("name"),o.optString("phone"),o.optString("photo"),o.optBoolean("driver"),o.optBoolean("seller"),o.optDouble("fee")) }
    fun savePeople(c: Context, list: List<Person>) { val a=JSONArray(); list.forEach { a.put(JSONObject().put("id",it.id).put("name",it.name).put("phone",it.phone).put("photo",it.photo).put("driver",it.isDriver).put("seller",it.isSeller).put("fee",it.deliveryFee)) }; prefs(c).edit().putString("people",a.toString()).apply() }
    fun loadBeds(c: Context)=readArray(prefs(c).getString("beds","[]")) { o -> BedProduct(o.optLong("id"),o.optString("name"),o.optDouble("commission")) }
    fun saveBeds(c: Context, list: List<BedProduct>) { val a=JSONArray(); list.forEach { a.put(JSONObject().put("id",it.id).put("name",it.name).put("commission",it.commission)) }; prefs(c).edit().putString("beds",a.toString()).apply() }
    fun loadSales(c: Context)=readArray(prefs(c).getString("sales","[]")) { o -> Sale(o.optLong("id"),o.optString("customer"),o.optString("phone"),o.optLong("productId"),o.optString("productName"),o.optDouble("price"),o.optDouble("commission"),o.optLong("sellerId"),o.optString("sellerName"),o.optString("sellerPhoto"),o.optString("date"),o.optString("notes")) }
    fun saveSales(c: Context, list: List<Sale>) { val a=JSONArray(); list.forEach { s -> a.put(JSONObject().put("id",s.id).put("customer",s.customer).put("phone",s.phone).put("productId",s.productId).put("productName",s.productName).put("price",s.price).put("commission",s.commission).put("sellerId",s.sellerId).put("sellerName",s.sellerName).put("sellerPhoto",s.sellerPhoto).put("date",s.date).put("notes",s.notes)) }; prefs(c).edit().putString("sales",a.toString()).apply() }
    fun darkMode(c: Context)=prefs(c).getBoolean("dark",false)
    fun setDarkMode(c: Context, value: Boolean)=prefs(c).edit().putBoolean("dark",value).apply()
    private fun <T> readArray(raw: String?, map: (JSONObject)->T): MutableList<T> { val a=JSONArray(raw ?: "[]"); return MutableList(a.length()) { i -> map(a.getJSONObject(i)) } }
}
