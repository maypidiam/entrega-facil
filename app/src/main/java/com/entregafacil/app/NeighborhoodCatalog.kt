package com.entregafacil.app

import java.text.Normalizer
import java.util.Locale

/** Catálogo offline inicial de bairros e municípios da Grande Fortaleza. As zonas são referências aproximadas. */
object NeighborhoodCatalog {
    enum class Zone(val label: String) { NORTH("Norte"), SOUTH("Sul"), EAST("Leste"), WEST("Oeste"), CENTRAL("Centro"), METRO("Região Metropolitana"), UNKNOWN("Não identificado") }
    data class Entry(val city: String, val zone: Zone, val name: String)
    private fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT).trim()
    private val entries = buildMap<String, Entry> {
        fun add(city: String, zone: Zone, vararg names: String) { names.forEach { put(norm(it), Entry(city, zone, it)) } }
        // Fortaleza — classificação por quadrante aproximado em relação à área central.
        add("Fortaleza", Zone.CENTRAL, "Centro", "Praia de Iracema", "Farias Brito", "Benfica", "José Bonifácio", "Gentilândia", "Fátima", "Damas", "Jardim América", "Bom Futuro", "Parreão", "Montese", "Vila União", "Joaquim Távora", "Joaquim Tavora", "Dionísio Torres", "São João do Tauape", "Panamericano", "Couto Fernandes", "Aeroporto")
        add("Fortaleza", Zone.EAST, "Meireles", "Mucuripe", "Varjota", "Aldeota", "Cocó", "Papicu", "De Lourdes", "Vicente Pinzon", "Praia do Futuro", "Praia do Futuro I", "Cais do Porto", "Dunas", "Manuel Dias Branco", "Cidade 2000", "Salinas", "Luciano Cavalcante", "Praia do Futuro II", "Sabiaguaba", "Sapiranga", "Edson Queiroz", "Guararapes", "Engenheiro Luciano Cavalcante", "Cidade dos Funcionários", "Cambeba")
        add("Fortaleza", Zone.WEST, "Barra do Ceará", "Vila Velha", "Cristo Redentor", "Pirambu", "Carlito Pamplona", "Jacarecanga", "Monte Castelo", "Quintino Cunha", "Jardim Guanabara", "Jardim Iracema", "Floresta", "Álvaro Weyne", "Vila Ellery", "Ellery", "São Gerardo", "Moura Brasil", "Presidente Kennedy", "Antônio Bezerra", "Padre Andrade", "Autran Nunes", "Dom Lustosa", "Pici", "Bela Vista", "Amadeu Furtado", "Rodolfo Teófilo", "Parquelândia", "Parque Araxá", "Henrique Jorge", "João XXIII", "Bonsucesso", "Olavo Oliveira", "Genibaú", "Conjunto Ceará", "Conjunto Ceará I", "Conjunto Ceará II", "Granja Lisboa", "Granja Portugal", "Bom Jardim", "Siqueira", "Canindezinho", "Parque São José", "Parque Santa Rosa", "Parque Presidente Vargas", "Manoel Sátiro", "Jardim Cearense", "Conjunto Esperança", "Novo Mondubim", "Aracapé", "Vila Pery", "Maraponga")
        add("Fortaleza", Zone.SOUTH, "Messejana", "Jangurussu", "Ancuri", "Pedras", "Paupina", "Coaçu", "Lagoa Redonda", "Curió", "Guajeru", "São Bento", "Palpina", "Passaré", "Planalto Ayrton Senna", "Mondubim", "Prefeito José Walter", "Conjunto Palmeiras", "Barroso", "Cajazeiras", "Alto da Balança", "Aerolândia", "Dias Macedo", "Boa Vista / Castelão", "Boa Vista", "Castelão", "Itaperi", "Serrinha", "Dendê", "Parangaba", "Jóquei Clube", "Demócrito Rocha", "Itaoca", "Jardim das Oliveiras", "Parque Dois Irmãos", "Parque Manibura", "Parque Iracema", "José de Alencar", "Mata Galinha")
        // Municípios da Região Metropolitana, para não classificar bairros homônimos como Fortaleza.
        add("Caucaia", Zone.METRO, "Caucaia", "Jurema", "Parque Potira", "Araturi", "Nova Metrópole", "Icaraí", "Cumbuco", "Tabapuá", "Parque Soledade", "Centro de Caucaia")
        add("Maracanaú", Zone.METRO, "Maracanaú", "Jereissati", "Pajuçara", "Acaracuzinho", "Conjunto Industrial", "Alto Alegre", "Distrito Industrial")
        add("Eusébio", Zone.METRO, "Eusébio", "Centro do Eusébio", "Tamatanduba", "Precabura", "Coité")
        add("Aquiraz", Zone.METRO, "Aquiraz", "Porto das Dunas", "Prainha", "Centro de Aquiraz", "Tapera", "Camará")
        add("Maranguape", Zone.METRO, "Maranguape", "Centro de Maranguape", "Penedo", "Outra Banda")
        add("Pacatuba", Zone.METRO, "Pacatuba", "Jereissati Pacatuba", "Centro de Pacatuba", "Pavuna")
        add("Itaitinga", Zone.METRO, "Itaitinga", "Centro de Itaitinga", "Gereraú")
        add("Guaiúba", Zone.METRO, "Guaiúba")
        add("Horizonte", Zone.METRO, "Horizonte")
        add("Pacajus", Zone.METRO, "Pacajus")
        add("São Gonçalo do Amarante", Zone.METRO, "São Gonçalo do Amarante", "Pecém", "Taíba", "Croatá")
        add("Cascavel", Zone.METRO, "Cascavel")
        add("Chorozinho", Zone.METRO, "Chorozinho")
        add("Paracuru", Zone.METRO, "Paracuru")
        add("Paraipaba", Zone.METRO, "Paraipaba")
        add("Pindoretama", Zone.METRO, "Pindoretama")
        add("Trairi", Zone.METRO, "Trairi")
        add("São Luís do Curu", Zone.METRO, "São Luís do Curu", "Sao Luis do Curu")
    }
    fun find(neighborhood: String, address: String = ""): Entry? {
        val combined = norm("$neighborhood $address")
        return entries.entries.firstOrNull { (key, _) -> key.isNotBlank() && Regex("(^|[^a-z])${Regex.escape(key)}([^a-z]|$)").containsMatchIn(combined) }?.value
    }
    fun matchName(text: String): String? {
        val combined=norm(text)
        return entries.entries.firstOrNull { (key, _) -> key.isNotBlank() && Regex("(^|[^a-z])${Regex.escape(key)}([^a-z]|$)").containsMatchIn(combined) }?.value?.name
    }
    fun zoneLabel(neighborhood: String, address: String = ""): String = find(neighborhood, address)?.let { when(it.zone) { Zone.METRO -> "${it.city} • ${it.zone.label}"; Zone.CENTRAL -> "Centro de Fortaleza"; else -> "${it.zone.label} de Fortaleza" } } ?: Zone.UNKNOWN.label
    fun city(neighborhood: String, address: String = ""): String = find(neighborhood, address)?.city ?: "Fortaleza"
    fun group(orders: List<Order>): Map<String, List<Order>> = orders.groupBy { zoneLabel(it.neighborhood, it.address) }.toSortedMap()
}
