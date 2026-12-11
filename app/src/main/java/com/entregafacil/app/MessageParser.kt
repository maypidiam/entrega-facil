package com.entregafacil.app

import java.text.Normalizer
import java.util.Locale

/** Parser tolerante a mensagens de WhatsApp: aceita rótulos variados, linhas quebradas e dados fora de ordem. */
object MessageParser {
    private fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT).trim()

    private val labelAliases = mapOf(
        "customer" to listOf("cliente", "nome", "nome do cliente", "comprador", "destinatario", "recebedor"),
        "phone" to listOf("telefone", "celular", "fone", "whatsapp", "contato", "numero", "numero do cliente", "tel"),
        "address" to listOf("endereco", "rua", "logradouro", "local de entrega", "localizacao", "local", "endereco completo"),
        "neighborhood" to listOf("bairro", "regiao", "localidade", "bairro de entrega"),
        "details" to listOf("pedido", "produto", "descricao", "item", "mercadoria", "cama", "modelo", "produto vendido"),
        "amount" to listOf("valor", "total", "preco", "valor total", "total do pedido", "valor do pedido"),
        "payment" to listOf("pagamento", "forma de pagamento", "tipo de pagamento", "pagou com", "recebimento", "forma pagto"),
        "date" to listOf("data", "data do pedido", "dia"),
        "time" to listOf("horario", "hora", "horario de entrega")
    )

    private fun labelOf(line: String): Pair<String, String>? {
        val m = Regex("^\\s*([^:：=]{2,48})\\s*[:：=]\\s*(.*)$").matchEntire(line) ?: return null
        val key = normalize(m.groupValues[1]).trim()
        val found = labelAliases.entries.firstOrNull { (_, aliases) -> aliases.any { key == normalize(it) } }
        return found?.key?.let { it to m.groupValues[2].trim().trimEnd('-', '–', '|', ';', ',').trim() }
    }

    /** Separa lotes por cabeçalhos claros, números de pedido, divisores ou repetição de telefone. */
    fun parseMany(text: String): List<Order> {
        val source = text.replace("\r", "\n").trim()
        if (source.isBlank()) return emptyList()
        val lines = source.lines().map { raw -> stripWhatsAppPrefix(raw) }.flatMap { expandInlineLabels(it) }.map { it.trim() }
        val blocks = mutableListOf<String>()
        val current = StringBuilder()
        var hasCustomer = false
        var hasPhone = false
        fun flush() { if (current.isNotBlank()) blocks += current.toString().trim(); current.clear(); hasCustomer = false; hasPhone = false }
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isBlank()) {
                if (current.isNotEmpty()) current.appendLine()
                continue
            }
            val normalized = normalize(trimmed)
            val startsClient = labelOf(trimmed)?.first == "customer"
            val startsNumberedOrder = Regex("(?i)^(pedido\\s*(?:#|n[ºo.]?)?\\s*\\d+|ordem\\s*\\d+|[-=_*]{5,})$").containsMatchIn(trimmed)
            val phoneOnLine = Regex("(?<!\\d)(?:\\+?55\\s*)?(?:\\(?\\d{2}\\)?\\s*)?9?\\d{4}[- .]?\\d{4}(?!\\d)").containsMatchIn(trimmed)
            val strongNewBlock = current.isNotEmpty() && (startsNumberedOrder || (startsClient && hasCustomer) || (phoneOnLine && hasPhone && !startsClient))
            if (strongNewBlock) flush()
            if (startsNumberedOrder) continue
            current.appendLine(trimmed)
            if (startsClient) hasCustomer = true
            if (phoneOnLine) hasPhone = true
            // Uma linha de separação encerra o bloco após ser reconhecida.
            if (normalized.matches(Regex("[-=_*]{5,}"))) flush()
        }
        flush()
        val parsed = blocks.mapNotNull { parse(it) }
        // Se o texto inteiro for um pedido único e não houver cabeçalhos de separação, preserva-o.
        return if (parsed.isEmpty()) listOfNotNull(parse(source)) else parsed
    }

    fun parse(text: String): Order? {
        val source = text.trim()
        if (source.isBlank()) return null
        val lines = source.lines().flatMap { expandInlineLabels(it) }.map { it.trim().trimStart('•', '-', '–', '▪', '*').trim() }.filter { it.isNotBlank() }
        val values = mutableMapOf<String, String>()
        var activeKey: String? = null
        for (line in lines) {
            val pair = labelOf(line)
            if (pair != null) {
                val (key, value) = pair
                values[key] = listOf(values[key].orEmpty(), value).filter { it.isNotBlank() }.joinToString(" ").trim()
                activeKey = key
            } else if (isStandaloneDataLine(line)) {
                activeKey = null
            } else if (activeKey != null && !looksLikeNewField(line)) {
                // Campos que continuam na linha seguinte (ex.: endereço quebrado em duas linhas).
                val key = activeKey
                values[key] = listOf(values[key].orEmpty(), line).filter { it.isNotBlank() }.joinToString(" ").trim()
            }
        }
        fun v(key: String) = values[key].orEmpty().trim()
        var customer = v("customer")
        var phone = v("phone")
        var address = v("address")
        var neighborhood = v("neighborhood")
        var details = v("details")
        val amount = v("amount").ifBlank {
            Regex("(?i)(?:R\\$\\s*)\\d{1,3}(?:\\.\\d{3})*(?:,\\d{2})?|R\\$\\s*\\d+(?:,\\d{2})?").find(source)?.value.orEmpty()
        }
        val rawDate = v("date")
        val time = v("time")
        var paymentRaw = v("payment")

        val phoneRegex = Regex("(?<!\\d)(?:\\+?55\\s*)?(?:\\(?\\d{2}\\)?\\s*)?9?\\d{4}[- .]?\\d{4}(?!\\d)")
        if (phone.isBlank()) phone = phoneRegex.find(source)?.value.orEmpty()
        // Se o telefone foi capturado junto com observações, mantém apenas o número.
        phone = phoneRegex.find(phone)?.value ?: phone

        if (customer.isBlank()) {
            val phoneLine=lines.firstOrNull { labelOf(it)==null && phoneRegex.containsMatchIn(it) }
            if(phoneLine!=null) {
                val start=phoneRegex.find(phoneLine)?.range?.first ?: phoneLine.length
                customer=phoneLine.substring(0,start).trim().trim('-', '–', ':', ',', ' ')
                    .removePrefix("Cliente ").removePrefix("cliente ").trim()
            }
        }
        if (customer.isBlank()) {
            customer = lines.firstOrNull { line ->
                val n = normalize(line)
                labelOf(line) == null && !phoneRegex.containsMatchIn(line) &&
                    !Regex("(?i)R\\$|\\d{1,2}\\s*(?:x|vezes|parcelas?)").containsMatchIn(line) &&
                    listOf("cama", "colchao", "pix", "dinheiro", "cartao", "rua", "avenida", "bairro", "pedido").none { n.startsWith(it) } &&
                    line.length in 3..55
            }?.trim().orEmpty()
        }
        if (neighborhood.isBlank()) {
            val neighborhoodMatch = Regex("(?i)\\b(?:bairro|b\\.)\\s*[:：-]?\\s*([\\p{L}][\\p{L} .'-]{2,35})").find(source)
            neighborhood = neighborhoodMatch?.groupValues?.get(1)?.trim()?.trimEnd('.', ',')?.takeWhile { it != '\n' }.orEmpty()
                .ifBlank { NeighborhoodCatalog.matchName(source).orEmpty() }
        }
        if (address.isBlank()) {
            address = lines.firstOrNull { line ->
                val n = normalize(line)
                listOf("rua ", "av ", "avenida ", "travessa ", "alameda ", "rodovia ", "estrada ").any { n.startsWith(it) }
            }.orEmpty()
        }
        if (details.isBlank()) {
            details = lines.firstOrNull { line ->
                val n = normalize(line)
                listOf("cama", "colchao", "box", "solteiro", "casal", "queen", "king").any { n.contains(it) } &&
                    !n.contains("comissao") && !n.contains("valor") && !n.contains("pagamento")
            }.orEmpty()
        }

        val normalizedSource = normalize(source)
        if (paymentRaw.isBlank()) paymentRaw = when {
            Regex("\\bpix\\b").containsMatchIn(normalizedSource) -> "Pix"
            Regex("\\bdinheiro\\b|\\bespecie\\b").containsMatchIn(normalizedSource) -> "Dinheiro"
            Regex("cartao.{0,12}credito|credito.{0,12}cartao|\\bcredito\\b|\\bcartao\\b").containsMatchIn(normalizedSource) && !Regex("\\bdebito\\b").containsMatchIn(normalizedSource) -> "Cartão de crédito"
            Regex("cartao.{0,12}debito|\\bdebito\\b").containsMatchIn(normalizedSource) -> "Cartão de débito"
            Regex("\\bboleto\\b").containsMatchIn(normalizedSource) -> "Boleto"
            Regex("transferencia|ted|doc").containsMatchIn(normalizedSource) -> "Transferência"
            else -> ""
        }
        val paymentNorm = normalize(paymentRaw)
        val payment = when {
            paymentNorm.contains("pix") -> "Pix"
            paymentNorm.contains("dinheiro") || paymentNorm.contains("especie") -> "Dinheiro"
            paymentNorm.contains("credito") || (paymentNorm.contains("cartao") && !paymentNorm.contains("debito")) -> "Cartão de crédito"
            paymentNorm.contains("debito") -> "Cartão de débito"
            paymentNorm.contains("boleto") -> "Boleto"
            paymentNorm.contains("transferencia") -> "Transferência"
            else -> paymentRaw
        }
        val installmentMatch = Regex("(?i)(\\d{1,2})\\s*(?:x|vezes|parcelas?|\\s*parc(?:ela)?s?)").find(source)
            ?: Regex("(?i)(?:em|de)\\s*(\\d{1,2})\\s*(?:vezes|x|parcelas?)").find(source)
        val installments = if (payment == "Cartão de crédito" && installmentMatch != null)
            installmentMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 12) ?: 1 else 1

        val parsedDate = when {
            Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(rawDate) -> rawDate
            Regex("^\\d{1,2}/\\d{1,2}/\\d{2,4}$").matches(rawDate) -> runCatching {
                val parts = rawDate.split('/'); val year = parts[2].toInt().let { if (it < 100) 2000 + it else it }
                "%04d-%02d-%02d".format(Locale.US, year, parts[1].toInt(), parts[0].toInt())
            }.getOrDefault("")
            else -> ""
        }
        val meaningful = listOf(customer, phone, address, neighborhood, details, amount, payment).any { it.isNotBlank() }
        if (!meaningful) return null
        return Order(customer=customer, phone=phone, address=address, neighborhood=neighborhood,
            details=details, amount=amount, date=parsedDate, time=time,
            paymentMethod=payment, paymentInstallments=installments)
    }

    private fun stripWhatsAppPrefix(raw: String): String {
        val dateTime=Regex("^\\s*\\d{1,2}/\\d{1,2}/\\d{2,4},?\\s+\\d{1,2}:\\d{2}\\s+-\\s+[^:]{1,50}:\\s*")
        val timeOnly=Regex("^\\s*\\[?\\d{1,2}:\\d{2}(?:,?\\s*\\d{1,2}/\\d{1,2}/\\d{2,4})?\\]?\\s*[-–]\\s*[^:]{1,50}:\\s*")
        return raw.replace(dateTime, "").replace(timeOnly, "").trim()
    }

    private fun expandInlineLabels(line: String): List<String> = Regex("(?i)\\s+(?=(?:cliente|nome do cliente|comprador|telefone|celular|fone|whatsapp|endereco|endereço|bairro|pedido|produto|descricao|descrição|valor|total|pagamento|forma de pagamento|data|horario|horário)\\s*[:：=])")
        .split(line).map { it.trim() }.filter { it.isNotBlank() }

    private fun isStandaloneDataLine(line: String): Boolean {
        val n = normalize(line)
        return Regex("(?i)(?<!\\d)(?:\\+?55\\s*)?(?:\\(?\\d{2}\\)?\\s*)?9?\\d{4}[- .]?\\d{4}(?!\\d)").containsMatchIn(line) ||
            Regex("(?i)\\b(pix|dinheiro|especie|cartao|credito|debito|boleto|transferencia)\\b").containsMatchIn(n) ||
            Regex("(?i)\\b\\d{1,2}\\s*(?:x|vezes|parcelas?)\\b").containsMatchIn(n) ||
            Regex("(?i)^r\\$?\\s*\\d").containsMatchIn(n) ||
            listOf("rua ", "avenida ", "av ", "travessa ", "bairro ").any { n.startsWith(it) }
    }

    private fun looksLikeNewField(line: String): Boolean = labelOf(line) != null ||
        Regex("(?i)^(?:cliente|nome|telefone|celular|whatsapp|endereco|rua|bairro|pedido|produto|valor|total|pagamento|forma de pagamento|data|hora)\\b").containsMatchIn(line)
}
