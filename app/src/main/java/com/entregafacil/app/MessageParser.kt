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
            val startsClient = labelOf(trimmed)?.first == "customer" || Regex("(?i)^cliente\\b").containsMatchIn(trimmed)
            val startsNumberedOrder = Regex("(?i)^(pedido\\s*(?:#|n[ºo.]?)?\\s*\\d+|ordem\\s*\\d+|[-=_*]{5,})$").containsMatchIn(trimmed)
            val phoneOnLine = Regex("(?<!\\d)(?:\\+?55\\s*)?(?:\\(?\\d{2}\\)?\\s*)?9?\\d{4}[- .]?\\d{4}(?!\\d)").containsMatchIn(trimmed)
            val secondContact = Regex("(?i)^\\s*(?:contato|telefone)\\s*2\\b").containsMatchIn(trimmed)
            val strongNewBlock = current.isNotEmpty() && (startsNumberedOrder || (startsClient && hasCustomer) || (phoneOnLine && hasPhone && !startsClient && !secondContact))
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
        var active: String? = null
        var addressMode = false
        var paymentMode = false
        var customer = ""; var phone = ""; var contact2 = ""; var address = ""; var neighborhood = ""; var city = ""; var reference = ""
        var details = ""; var paymentRaw = ""; var totalValue = ""; var freightValue = 0.0; var productValue = 0.0
        val phoneRegex = Regex("(?<!\\d)(?:\\+?55\\s*)?(?:\\(?\\d{2}\\)?\\s*)?9?\\d{4}[- .]?\\d{4}(?!\\d)")
        val cityNames = listOf("Fortaleza","Aquiraz","Cascavel","Caucaia","Chorozinho","Eusébio","Guaiúba","Horizonte","Itaitinga","Maracanaú","Maranguape","Pacajus","Pacatuba","Paracuru","Paraipaba","Pindoretama","São Gonçalo do Amarante","São Luís do Curu","Trairi")
        fun normLine(v:String)=normalize(v).replace(Regex("\\s+")," ").trim()
        fun append(old:String, value:String)=listOf(old,value).filter{it.isNotBlank()}.joinToString(", ").trim()
        fun moneyValue(raw:String):Double {
            val cleaned=raw.replace("R$","").replace("$","").replace(" ","").trim()
            val normalized=if(cleaned.contains(',')) cleaned.replace(".","").replace(",",".") else cleaned
            return normalized.toDoubleOrNull() ?: 0.0
        }
        fun currencyMatches(line:String):List<Pair<String,Double>> {
            val re=Regex("(?i)(?:R\\$|\\$)\\s*([0-9]{1,3}(?:\\.[0-9]{3})*(?:,[0-9]{2})?|[0-9]+(?:,[0-9]{2})?)")
            return re.findAll(line).map { it.value to moneyValue(it.groupValues[1]) }.toList()
        }
        for (line in lines) {
            val n=normLine(line)
            val phoneMatch=phoneRegex.find(line)
            // Aceita tanto "Contato: ..." quanto "Contato+55..." e "Cliente  Nome".
            val looseLabel=Regex("(?i)^(cliente|nome do cliente|comprador|contato\\s*2|telefone\\s*2|contato|telefone|celular|fone|whatsapp|endereço|endereco|bairro|cidade|município|municipio|referência|referencia|localidade|pedido|produto|forma de pagamento|pagamento|frete|total)\\s*[:：= -]?\\s*(.*)$").matchEntire(line)
            if (looseLabel!=null) {
                val key=normalize(looseLabel.groupValues[1]); val value=looseLabel.groupValues[2].trim()
                when {
                    key in listOf("cliente","nome do cliente","comprador") -> { customer=value; active="customer"; addressMode=false; paymentMode=false }
                    key.contains("contato 2") || key.contains("telefone 2") -> { contact2=phoneRegex.find(value)?.value ?: value; active=null }
                    key in listOf("contato","telefone","celular","fone","whatsapp") -> { phone=phoneRegex.find(value)?.value ?: value; active=null }
                    key in listOf("endereco") -> { address=value; addressMode=true; paymentMode=false; active="address" }
                    key=="bairro" -> { neighborhood=value; addressMode=false; active="neighborhood" }
                    key in listOf("cidade","municipio") -> { city=value; addressMode=false; active="city" }
                    key in listOf("referencia","localidade") -> { reference=value; addressMode=false; active="reference" }
                    key in listOf("pedido","produto") -> { details=value; active="details"; addressMode=false }
                    key in listOf("forma de pagamento","pagamento") -> { paymentRaw=value; paymentMode=true; addressMode=false; active="payment" }
                    key=="frete" -> { freightValue=currencyMatches(value).lastOrNull()?.second ?: moneyValue(value); active=null }
                    key=="total" -> { totalValue=currencyMatches(value).lastOrNull()?.first ?: value; active=null }
                }
                continue
            }
            if (phoneMatch!=null && (n.startsWith("contato") || n.startsWith("telefone") || n.startsWith("fone"))) {
                phone=phoneMatch.value; continue
            }
            if (n in listOf("endereco","endereço")) { addressMode=true; active="address"; paymentMode=false; continue }
            if (n in listOf("forma de pagamento","pagamento")) { paymentMode=true; addressMode=false; active="payment"; continue }
            if (phoneMatch!=null && phone.isBlank()) {
                phone=phoneMatch.value
                val prefix=line.substring(0,phoneMatch.range.first).trim().trim('-',':',' ')
                if(customer.isBlank() && prefix.length in 3..60 && !normLine(prefix).startsWith("contato")) customer=prefix.removePrefix("Cliente").trim()
                continue
            }
            if (addressMode) {
                if (n.startsWith("bairro")) { neighborhood=line.substringAfter("bairro","").trim(' ',':','-'); addressMode=false; active="neighborhood"; continue }
                if (cityNames.any { normalize(it)==n }) { city=line; addressMode=false; active="city"; continue }
                if (address.isBlank() || n.startsWith("rua ") || n.startsWith("av ") || n.startsWith("avenida ") || n.startsWith("travessa ") || n.startsWith("estrada ") || n.matches(Regex("n[ºo]?\\s*\\d+.*"))) {
                    address=append(address,line); continue
                }
            }
            val foundCity=cityNames.firstOrNull { normalize(it)==n }
            if (foundCity!=null) { city=foundCity; active=null; continue }
            if (n.startsWith("bairro ")) { neighborhood=line.substringAfter(' ').trim(); continue }
            if (n.startsWith("referencia ") || n.startsWith("referência ")) { reference=line.substringAfter(' ').trim(); continue }
            if (paymentMode || Regex("(?i)\\b(pix|dinheiro|esp[eé]cie|cart[aã]o|cr[eé]dito|d[eé]bito|boleto|transfer[eê]ncia)\\b").containsMatchIn(n)) {
                paymentRaw=append(paymentRaw,line); paymentMode=true
            }
            val values=currencyMatches(line)
            if (values.isNotEmpty()) {
                val lineNorm=normLine(line)
                when {
                    lineNorm.startsWith("total") -> totalValue=values.last().first
                    lineNorm.contains("frete") -> {
                        freightValue=values.last().second
                        if((lineNorm.contains("cama") || lineNorm.contains("produto")) && values.size>1) productValue=values.first().second
                    }
                    lineNorm.contains("cama") || lineNorm.contains("produto") -> productValue=values.first().second
                    else -> if(productValue==0.0) productValue=values.first().second
                }
            }
            if (details.isBlank() && Regex("(?i)\\b(cama|colch[aã]o|box|solteiro|casal|queen|king)\\b").containsMatchIn(line)) {
                details=line; continue
            }
            if (customer.isBlank() && n.startsWith("cliente ")) customer=line.substringAfter(' ').trim()
            if (active=="address" && address.isNotBlank()) address=append(address,line)
        }
        if (customer.isBlank()) {
            customer=lines.firstOrNull { line ->
                val n=normLine(line)
                !phoneRegex.containsMatchIn(line) && !n.startsWith("1 cama") && !n.startsWith("cama") &&
                    !n.startsWith("rua ") && !n.startsWith("bairro") && !n.startsWith("pix") &&
                    !cityNames.any{normalize(it)==n} && line.length in 3..60
            }?.removePrefix("Cliente")?.trim().orEmpty()
        }
        if (neighborhood.isBlank()) neighborhood=NeighborhoodCatalog.matchName(source).orEmpty()
        if (city.isBlank()) city=cityNames.firstOrNull { Regex("(?i)\\b${Regex.escape(normalize(it))}\\b").containsMatchIn(normalize(source)) }.orEmpty()
        if (reference.isBlank() && city.isNotBlank()) {
            val cityIndex=lines.indexOfFirst{normalize(it)==normalize(city)}
            if(cityIndex>=0 && cityIndex+1<lines.size) {
                val next=lines[cityIndex+1]
                if(!phoneRegex.containsMatchIn(next) && !Regex("(?i)(?:R\\$|\\$)|\\b(pix|dinheiro|cart[aã]o|cama|colch[aã]o|rua|bairro|total|frete)\\b").containsMatchIn(normalize(next))) reference=next
            }
        }
        val allNorm=normalize(source)
        if(paymentRaw.isBlank()) paymentRaw=when {
            Regex("\\bpix\\b").containsMatchIn(allNorm)->"Pix"
            Regex("\\bdinheiro\\b|\\bespecie\\b").containsMatchIn(allNorm)->"Dinheiro"
            Regex("cartao.{0,12}credito|credito.{0,12}cartao|\\bcredito\\b|\\bcartao\\b").containsMatchIn(allNorm) && !allNorm.contains("debito")->"Cartão de crédito"
            allNorm.contains("debito")->"Cartão de débito"
            allNorm.contains("boleto")->"Boleto"
            else->""
        }
        val paymentNorm=normalize(paymentRaw)
        val payment=when {
            paymentNorm.contains("pix") || allNorm.contains("pix")->"Pix"
            paymentNorm.contains("dinheiro")->"Dinheiro"
            paymentNorm.contains("credito") || (paymentNorm.contains("cartao") && !paymentNorm.contains("debito"))->"Cartão de crédito"
            paymentNorm.contains("debito")->"Cartão de débito"
            paymentNorm.contains("boleto")->"Boleto"
            paymentNorm.contains("transferencia")->"Transferência"
            else->paymentRaw
        }
        val installments=Regex("(?i)(\\d{1,2})\\s*(?:x|vezes|parcelas?)").find(source)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1,12) ?: 1
        if(totalValue.isBlank()) {
            val totalLine=lines.firstOrNull{normalize(it).startsWith("total")}
            totalValue=totalLine?.let{currencyMatches(it).lastOrNull()?.first}.orEmpty()
        }
        val total=currencyMatches(totalValue).lastOrNull()?.second ?: moneyValue(totalValue)
        val finalTotal=if(total>0) total else productValue+freightValue
        val parsedDate=Regex("(?i)(\\d{1,2})/(\\d{1,2})/(\\d{2,4})").find(source)?.let { m ->
            runCatching { val y=m.groupValues[3].toInt().let{if(it<100)2000+it else it}; "%04d-%02d-%02d".format(Locale.US,y,m.groupValues[2].toInt(),m.groupValues[1].toInt()) }.getOrDefault("")
        }.orEmpty()
        if(listOf(customer,phone,address,neighborhood,details).all{it.isBlank()}) return null
        return Order(customer=customer,phone=phone,contact2=contact2,address=address,neighborhood=neighborhood,city=city,reference=reference,
            details=details,amount=if(finalTotal>0) finalTotal.toString() else totalValue,date=parsedDate,
            salePrice=productValue,freight=freightValue,paymentMethod=payment,paymentInstallments=if(payment=="Cartão de crédito")installments else 1)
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
