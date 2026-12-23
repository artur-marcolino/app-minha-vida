package app.minhavida.nucleo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * Mudanças de Estudos. Uma resposta mexe em quatro módulos (cards, decks, revlog, hist); aqui ela é um conjunto de mudanças com o
 * antes e o depois de cada item. Aplicar é um merge de 3 vias sobre o item que estiver guardado na hora: o que outro aparelho mudou
 * nesse meio-tempo continua, e os contadores somam. Desfazer é a mesma mudança ao contrário.
 */

/** Um item (ou o card o da nota id) antes e depois. null = não existe. onde = lugar na lista, para devolver o que foi apagado. */
data class Mudanca(val mod: String, val id: String, val o: Int?, val antes: JsonObject?, val depois: JsonObject?, val onde: Int? = null) {
    fun inversa() = copy(antes = depois, depois = antes)
    fun texto() = objeto("mod" to mod, "id" to id, "o" to o, "antes" to antes, "depois" to depois, "onde" to onde)
    companion object { fun de(j: JsonObject) = Mudanca(j.txt("mod"), j.txt("id"), j.num("o")?.toInt(), j["antes"].obj(), j["depois"].obj(), j.num("onde")?.toInt()) }
}
typealias Operacao = List<Mudanca>
fun Operacao.inversa(): Operacao = asReversed().map { it.inversa() }

private fun juntarItem(m: Mudanca, atual: JsonObject?): JsonObject? {
    if (atual == null) return if (m.antes == null) m.depois else null // apagado em outro lugar: não ressuscita
    if (igual(atual, m.antes)) return m.depois
    // o resumo do dia soma: outro aparelho pode ter respondido tantos cards quanto este, e o merge comum leria os dois aumentos como um só
    if (m.mod == "revlog") return somarDiferenca(m, atual)
    val depois = m.depois ?: if (m.mod == "hist") m.antes?.com("h" to JsonArray(emptyList())) else null
    return depois?.let { merge3(m.antes, it, atual, null, Contexto(m.mod)).obj() }
}
private fun somarDiferenca(m: Mudanca, atual: JsonObject): JsonObject {
    fun dif(k: String) = k to atual.longo(k) + (m.depois?.longo(k) ?: 0) - (m.antes?.longo(k) ?: 0)
    fun a(e: JsonObject?, i: Int) = (e?.get("a").lista()?.getOrNull(i) as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0
    return atual.com(dif("n"), dif("t"), dif("nw"), dif("rv"), dif("rok"), dif("ry"), dif("ryok"), "a" to (0..3).map { a(atual, it) + a(m.depois, it) - a(m.antes, it) })
}

/** A lista do módulo com as mudanças desta operação. */
fun aplicar(op: Operacao, mod: String, itens: List<JsonObject>): List<JsonObject> {
    val por = op.filter { it.mod == mod }.groupByTo(LinkedHashMap()) { it.id }
    if (por.isEmpty()) return itens
    val out = ArrayList<JsonObject>(itens.size + por.size); val vistos = HashSet<String>()
    for (x in itens) {
        val ms = por[x.id]; if (ms == null) { out += x; continue }
        vistos += x.id; var y: JsonObject? = x
        for (m in ms) y = if (m.o == null) juntarItem(m, y) else y?.let { n -> n.com("c" to JsonArray(n.cards.map { c -> if (c.int("o") == m.o) juntarItem(m, c) ?: c else c })) }
        y?.let(out::add)
    }
    // os devolvidos entram do primeiro lugar ao último, para cada um cair onde estava; os novos vão para o fim
    for (ms in por.filterKeys { it !in vistos }.values.sortedBy { ms -> ms.firstNotNullOfOrNull { it.onde } ?: Int.MAX_VALUE }) {
        val y = ms.fold(null as JsonObject?) { y, m -> if (m.o == null) juntarItem(m, y) else y } ?: continue
        val onde = ms.firstNotNullOfOrNull { it.onde }
        if (onde != null) out.add(onde.coerceIn(0, out.size), y) else out.add(y)
    }
    return out
}

/**
 * O que falta aplicar depois de o app ser morto no meio de uma gravação. diario são as últimas operações, em ordem; ler devolve o item
 * como ficou no disco. Cada item parou em algum ponto da sequência dele: volta a andar dali até o fim. Item que não está em nenhum
 * ponto conhecido foi mudado por outro caminho e fica como está.
 */
fun faltando(diario: List<Operacao>, ler: (Mudanca) -> JsonObject?): Operacao {
    val out = ArrayList<Mudanca>()
    for ((_, ms) in diario.flatten().groupByTo(LinkedHashMap()) { Triple(it.mod, it.id, it.o) }) {
        val pontos = listOf(ms.first().antes) + ms.map { it.depois }; val atual = ler(ms.first())
        val i = pontos.indexOfLast { if (it == null || atual == null) it == null && atual == null else igual(it, atual) }
        if (i >= 0 && !(pontos.last() == null && atual == null) && i < pontos.lastIndex) out += Mudanca(ms.first().mod, ms.first().id, ms.first().o, atual, pontos.last())
    }
    return out
}
