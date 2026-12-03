package br.com.entregafacil.app

data class Order(
    val id: Long,
    val client: String = "",
    val phone: String = "",
    val address: String = "",
    val neighborhood: String = "",
    val product: String = "",
    val amount: String = "",
    val payment: String = "",
    val rawMessage: String = "",
    val delivered: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
