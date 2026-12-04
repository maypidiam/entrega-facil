package com.entregafacil.app
data class Order(
    val id: Long = System.currentTimeMillis(),
    val customer: String = "",
    val phone: String = "",
    val address: String = "",
    val neighborhood: String = "",
    val details: String = "",
    val amount: String = "",
    val date: String = "",
    val delivered: Boolean = false
)
