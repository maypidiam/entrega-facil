package br.com.entregafacil.app

object MessageParser {
    fun parse(text: String): Order? {
        val t = text.replace('\r', '\n')
        if (t.isBlank()) return null
        fun field(vararg labels: String): String {
            val pattern = Regex("(?im)^\\s*(?:${labels.joinToString("|") { Regex.escape(it) }})\\s*[:\\-]?\\s*(.+?)\\s*$")
            return pattern.find(t)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        }
        val client = field("cliente", "nome")
        val phone = Regex("(?<!\\d)(?:\\+?55\\s*)?\\(?\\d{2}\\)?\\s*9?\\d{4}[- ]?\\d{4}(?!\\d)").find(t)?.value.orEmpty()
        val address = field("endereço", "endereco", "rua", "avenida", "av")
        val neighborhood = field("bairro")
        val product = field("pedido", "produto", "mercadoria")
        val amountLine = field("valor", "preço", "preco")
        val amountSource = if (amountLine.isNotBlank()) amountLine else t.replace(phone, "")
        val amount = Regex("(?i)(?:R\\$\\s*)?\\d{1,3}(?:\\.\\d{3})*(?:,\\d{2})?").find(amountSource)?.value?.trim().orEmpty()
        val payment = when {
            t.contains("pix", true) -> "PIX"
            t.contains("dinheiro", true) -> "Dinheiro"
            t.contains("cartão", true) || t.contains("cartao", true) -> "Cartão"
            else -> ""
        }
        // Evita criar pedidos a partir de notificações triviais. Mensagens incompletas podem ser cadastradas manualmente.
        if (client.isBlank() && address.isBlank() && product.isBlank() && phone.isBlank()) return null
        return Order(
            id = System.currentTimeMillis(), client = client, phone = phone,
            address = address, neighborhood = neighborhood, product = product,
            amount = amount, payment = payment, rawMessage = text
        )
    }
}
