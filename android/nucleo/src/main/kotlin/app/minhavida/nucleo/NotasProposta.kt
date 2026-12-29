package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject

/*
 * A mudança que a Rami propõe para uma nota: ele vê o que entra e o que sai, e só vira texto quando aceita. Vale sem rede, em qualquer aparelho.
 * O servidor é src/notas.js; o item mora no módulo "propostas": { id, nota, base, corpo, titulo?, diz, pedido?, criado }.
 */
class Proposta(val id: String, val nota: String, /** a nota como a Rami leu */ val base: String, /** como ela ficaria */ val corpo: String, /** só quando o título também muda */ val titulo: String?, /** "Mais 2 em Levar" */ val diz: String, val pedido: String, val criado: Long)

/** A proposta aberta de uma nota, a mais nova. */
fun propostaDaNota(propostas: List<JsonObject>, nota: String): Proposta? = propostas.filter { it.txt("nota") == nota }.maxByOrNull { it.longo("criado") }?.let {
    Proposta(it.id, nota, it.txt("base"), it.txt("corpo"), it.txt("titulo").ifEmpty { null }, it.txt("diz"), it.txt("pedido"), it.longo("criado")) }

enum class MarcaDaParte { IGUAL, ENTRA, SAI }
/** Um pedaço da nota: uma linha, ou a tabela e o código inteiros. */
data class ParteMarcada(val texto: String, val marca: MarcaDaParte)

private val CERCA_ = Regex("^\\s*```"); private val LINHA_TABELA = Regex("^\\s*\\|.*\\|\\s*$")
/** A nota em pedaços, um por bloco da tela. Linha em branco não vira pedaço. */
fun partesDaNota(corpo: String): List<String> {
    val l = corpo.split('\n'); val out = ArrayList<String>(); var i = 0
    while (i < l.size) {
        var j = i
        if (CERCA_.containsMatchIn(l[i])) { j++; while (j < l.size && !CERCA_.containsMatchIn(l[j])) j++; j = minOf(j, l.size - 1); out += l.subList(i, j + 1).joinToString("\n") }
        else if (LINHA_TABELA.matches(l[i])) { while (j + 1 < l.size && LINHA_TABELA.matches(l[j + 1])) j++; out += l.subList(i, j + 1).joinToString("\n") }
        else if (l[i].isNotBlank()) out += l[i]
        i = j + 1
    }
    return out
}
/** O que entra e o que sai entre dois textos, na ordem da tela. No mesmo lugar, o que entra vem antes. */
fun marcarMudancas(de: String, para: String): List<ParteMarcada> {
    val a = partesDaNota(de); val b = partesDaNota(para); val t = Array(a.size + 1) { IntArray(b.size + 1) }
    for (i in a.indices.reversed()) for (j in b.indices.reversed()) t[i][j] = if (a[i] == b[j]) t[i + 1][j + 1] + 1 else maxOf(t[i + 1][j], t[i][j + 1])
    val out = ArrayList<ParteMarcada>(); var i = 0; var j = 0
    while (i < a.size || j < b.size) out += if (i < a.size && j < b.size && a[i] == b[j]) { j++; ParteMarcada(a[i++], MarcaDaParte.IGUAL) } else if (j < b.size && (i == a.size || t[i][j + 1] >= t[i + 1][j])) ParteMarcada(b[j++], MarcaDaParte.ENTRA) else ParteMarcada(a[i++], MarcaDaParte.SAI)
    return out
}
/** Como a nota de agora ficaria com a proposta. Se ele mexeu nela depois do pedido, o que ele escreveu fica. */
fun textoComProposta(p: Proposta, corpoAtual: String): String = juntarTexto(p.base, p.corpo, corpoAtual).texto
fun verProposta(p: Proposta, corpoAtual: String): List<ParteMarcada> = marcarMudancas(corpoAtual, textoComProposta(p, corpoAtual))

/**
 * Aceitar: devolve as notas com a mudança. Depois tire a proposta (mv.apagar("propostas", p.id)); recusar é só tirar.
 * Para desfazer, ponha de volta o corpo e o título de antes com gravarNota. Nota apagada: a lista volta igual.
 */
fun aceitarProposta(notas: List<JsonObject>, p: Proposta, agora: Long): List<JsonObject> = notas.map { n ->
    if (n.id != p.nota) n else { val c = textoComProposta(p, n.txt("body")); if (c == n.txt("body") && p.titulo == null) n else n.com("title" to (p.titulo ?: n.txt("title")), "body" to c, "updated" to agora, "ex" to null) } }
