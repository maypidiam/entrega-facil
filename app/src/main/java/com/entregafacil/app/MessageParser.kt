package com.entregafacil.app

import java.text.Normalizer

/** Importa pedidos colados do WhatsApp mesmo quando os rótulos variam um pouco. */
object MessageParser {
    fun parse(text: String): Order? {
        val source = text.trim()
        if (source.isBlank()) return null

        fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .trim()

        val lines = source.lines().map { it.trim().trimStart('•', '-', '–', '▪').trim() }
            .filter { it.isNotBlank() }

        fun valueFor(vararg labels: String): String {
            val normalizedLabels = labels.map(::normalize)
            for (line in lines) {
                val split = Regex("^([^:：=\\-]{2,35})\\s*[:：=\\-]\\s*(.*)$").matchEntire(line)
                if (split != null && normalize(split.groupValues[1]) in normalizedLabels) {
                    val value = split.groupValues[2].trim()
                    if (value.isNotBlank()) return value
                }
            }
            // Também aceita formatos como "Cliente Maria" ou "Bairro Parangaba".
            for (line in lines) {
                val normalizedLine = normalize(line)
                val label = normalizedLabels.firstOrNull { normalizedLine.startsWith("$it ") }
                if (label != null) return line.dropWhile { !it.isWhitespace() }.trim()
            }
            return ""
        }

        val customer = valueFor("cliente", "nome", "nome do cliente", "comprador")
        val phone = valueFor("telefone", "celular", "fone", "whatsapp", "contato")
        val address = valueFor("endereco", "rua", "logradouro", "local de entrega")
        val neighborhood = valueFor("bairro", "regiao", "localidade")
        val details = valueFor("pedido", "produto", "descricao", "item", "mercadoria")
        val amount = valueFor("valor", "total", "preco", "valor total", "total do pedido")
        val rawDate = valueFor("data", "data do pedido", "dia")
        val time = valueFor("horario", "hora")

        val parsedDate = when {
            Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(rawDate) -> rawDate
            Regex("^\\d{1,2}/\\d{1,2}/\\d{2,4}$").matches(rawDate) -> runCatching {
                val parts = rawDate.split('/')
                val year = parts[2].toInt().let { if (it < 100) 2000 + it else it }
                "%04d-%02d-%02d".format(java.util.Locale.US, year, parts[1].toInt(), parts[0].toInt())
            }.getOrDefault("")
            else -> ""
        }

        // Se a mensagem não tiver campos padronizados, ainda importa o texto integral
        // como observação para que o usuário não perca o pedido e possa completar os campos.
        val hasStructuredFields = listOf(customer, phone, address, neighborhood, details, amount).any { it.isNotBlank() }
        val fallbackDetails = if (hasStructuredFields) details.ifBlank { source } else source

        return Order(
            customer = customer,
            phone = phone,
            address = address,
            neighborhood = neighborhood,
            details = fallbackDetails,
            amount = amount,
            date = parsedDate,
            time = time
        )
    }
}
