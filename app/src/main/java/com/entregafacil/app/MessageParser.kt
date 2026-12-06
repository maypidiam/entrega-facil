package com.entregafacil.app

object MessageParser {
    fun parse(text: String): Order? {
        if (text.isBlank()) return null
        fun field(vararg labels: String): String {
            val line = text.lines().firstOrNull { l -> labels.any { l.trim().startsWith(it, true) } } ?: return ""
            return line.substringAfter(":").substringAfter("-").trim()
        }
        val customer = field("Cliente", "Nome")
        val phone = field("Telefone", "Celular", "Fone")
        val address = field("Endereço", "Endereco", "Rua")
        val neighborhood = field("Bairro")
        val details = field("Pedido", "Produto")
        val amount = field("Valor", "Total")
        val date = field("Data")
        if (listOf(customer, phone, address, neighborhood, details, amount).all { it.isBlank() }) return null
        return Order(customer = customer, phone = phone, address = address, neighborhood = neighborhood,
            details = details, amount = amount, date = date)
    }
}
