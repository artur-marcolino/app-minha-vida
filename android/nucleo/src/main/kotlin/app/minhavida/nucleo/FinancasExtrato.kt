package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.charset.Charset

// Importação de extrato OFX e CSV. Tradução de dialogos.js (num, parseDate, parseOFX, splitCSV, parseCSV, previewImport).
// A chave imp de cada linha tem de sair idêntica à do app web: é ela que impede importar duas vezes.

private val PREFIXO_NUMERO = Regex("^[+-]?(?:[0-9]+\\.?[0-9]*|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?")
private val SO_MILHAR = Regex("^-?[0-9]{1,3}(?:\\.[0-9]{3})+$")

/**
 * Valor de extrato: com ponto e vírgula, o último é o decimal; só vírgula é decimal, a não ser que se repita;
 * só ponto fica como está, menos quando é claramente milhar (fora do OFX). Negativo contábil: (30,00) e 30,00-.
 */
fun numExtrato(v: String, ofx: Boolean = false): Double {
    var t = v.aparar().filterNot { it == 'R' || it == '$' || it.branco() }
    var neg = false
    if (t.length >= 2 && t.startsWith('(') && t.endsWith(')')) { neg = true; t = t.substring(1, t.length - 1) }
    if (t.endsWith('-')) { neg = true; t = t.dropLast(1) }
    val lc = t.lastIndexOf(','); val ld = t.lastIndexOf('.')
    if (lc >= 0 && ld >= 0) t = if (lc > ld) t.replace(".", "").replaceFirst(',', '.') else t.replace(",", "")
    else if (lc >= 0) t = if (t.count { it == ',' } > 1) t.replace(",", "") else t.replace(',', '.')
    else if (!ofx && SO_MILHAR.matches(t)) t = t.replace(".", "")
    val x = PREFIXO_NUMERO.find(t)?.value?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
    val n = (x * 100).let { if (Math.abs(it) < 4e15) Math.round(it).toDouble() else it } / 100
    return if (neg) -Math.abs(n) else n
}

/** Número escrito como o JavaScript escreve num texto: -12.5, 12, 1234.56. */
private fun textoNumero(v: Double) = BigDecimal(v.toString()).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

private val DATA_ISO = Regex("^([0-9]{4})-?([0-9]{2})-?([0-9]{2})")
private val DATA_BR = Regex("^([0-9]{1,2})[/.-]([0-9]{1,2})[/.-]([0-9]{2,4})")
internal fun dataExtrato(s: String): String {
    val t = s.aparar()
    DATA_ISO.find(t)?.let { val (a, m, d) = it.destructured; return "$a-$m-$d" }
    DATA_BR.find(t)?.let { val (d, m, a) = it.destructured; return "${if (a.length == 2) "20$a" else a}-${m.padStart(2, '0')}-${d.padStart(2, '0')}" }
    return ""
}

data class LinhaLida(val data: String, val valor: Double, val desc: String, val fit: String)

private val STMT = Regex("<STMTTRN>", RegexOption.IGNORE_CASE)
private val EH_OFX = Regex("<OFX>|<STMTTRN>", RegexOption.IGNORE_CASE)
private fun campoOfx(t: String) = Regex("<$t>([^<\\r\\n]*)", RegexOption.IGNORE_CASE)
private val C_VALOR = campoOfx("TRNAMT"); private val C_DATA = campoOfx("DTPOSTED"); private val C_MEMO = campoOfx("MEMO"); private val C_NOME = campoOfx("NAME"); private val C_FIT = campoOfx("FITID")
fun lerOfx(texto: String): List<LinhaLida> = texto.split(STMT).drop(1).map { b ->
    fun g(r: Regex) = r.find(b)?.groupValues?.get(1)?.aparar().orEmpty()
    LinhaLida(dataExtrato(g(C_DATA)), numExtrato(g(C_VALOR), true), g(C_MEMO).ifEmpty { g(C_NOME) }.ifEmpty { "Sem descrição" }, g(C_FIT))
}.filter { it.data.isNotEmpty() && it.valor != 0.0 }

/** Campo entre aspas pode ter o separador e aspas escapadas ("" vira "). */
fun separarCsv(linha: String, sep: Char): List<String> {
    val out = ArrayList<String>(); val cur = StringBuilder(); var q = false; var i = 0
    while (i < linha.length) {
        val c = linha[i]
        if (c == '"') { if (q && linha.getOrNull(i + 1) == '"') { cur.append('"'); i++ } else q = !q }
        else if (c == sep && !q) { out.add(cur.toString()); cur.clear() } else cur.append(c)
        i++
    }
    out.add(cur.toString())
    return out.map { it.aparar() }
}

private val QUEBRA = Regex("\\r?\\n")
/** null = não tem coluna de data e de valor. */
fun lerCsv(texto: String, cartao: Boolean): List<LinhaLida>? {
    val linhas = texto.split(QUEBRA).filter { it.aparar().isNotEmpty() }
    if (linhas.size < 2) return emptyList()
    val sep = if (linhas[0].count { it == ';' } > linhas[0].count { it == ',' }) ';' else ','
    val h = separarCsv(linhas[0], sep).map(::norm)
    fun coluna(vararg nomes: String) = h.indexOfFirst { c -> nomes.any { it in c } }
    val di = h.indexOfFirst { it.startsWith("data") || "date" in it }
    val vi = coluna("valor", "amount", "quantia", "montante")
    val ti = coluna("descri", "title", "historico", "estabelecimento", "lancamento", "memo")
    val ii = h.indexOfFirst { "identificador" in it || it.endsWith("id") }
    if (di < 0 || vi < 0) return null
    return linhas.drop(1).map { l ->
        val c = separarCsv(l, sep); val a = numExtrato(c.getOrNull(vi).orEmpty())
        LinhaLida(dataExtrato(c.getOrNull(di).orEmpty()), if (cartao) -a else a, c.getOrNull(ti).orEmpty().ifEmpty { "Sem descrição" }, c.getOrNull(ii).orEmpty())
    }.filter { it.data.isNotEmpty() && it.valor != 0.0 }
}

data class LinhaExtrato(val chave: String, val tipo: String, val valor: Double, val desc: String, val data: String, val cat: String, val repetida: Boolean)
/** colunas = false quando o CSV não tem data e valor; estranhas = linhas com data impossível, que ficam de fora. */
class Extrato(val linhas: List<LinhaExtrato>, val colunas: Boolean = true, val estranhas: Int = 0) { val novas get() = linhas.filter { !it.repetida } }

private fun umEspaco(s: String): String { val b = StringBuilder(); var antes = false; for (c in s) { val e = c.branco(); if (!e) b.append(c) else if (!antes) b.append(' '); antes = e }; return b.toString() }

fun lerExtrato(texto: String, cartao: Boolean, tx: List<JsonObject>): Extrato {
    val lidas = (if (EH_OFX.containsMatchIn(texto)) lerOfx(texto).let { l -> if (cartao) l.map { it.copy(valor = -it.valor) } else l } else lerCsv(texto, cartao)) ?: return Extrato(emptyList(), colunas = false)
    val tem = tx.mapNotNull { it.txt("imp").ifEmpty { null } }.toSet()
    val todas = lidas.map { r ->
        val k = if (r.fit.isNotEmpty()) "f:" + r.fit else "k:${r.data}|${textoNumero(r.valor)}|${r.desc}"
        val tipo = if (r.valor < 0) "out" else "in"
        LinhaExtrato(k, tipo, Math.abs(r.valor), umEspaco(r.desc).take(80), r.data, categoriaDe(r.desc, tipo), k in tem)
    }
    // data que não existe (mês 25) nunca apareceria em mês nenhum: não entra
    val boas = todas.filter { data(it.data) != null }
    return Extrato(boas, estranhas = todas.size - boas.size)
}

/** Bancos antigos salvam em windows-1252: lido como UTF-8, o acento vira o caractere de troca. */
fun textoDoArquivo(b: ByteArray): String {
    val u = String(b, Charsets.UTF_8)
    return (if ('\uFFFD' in u) String(b, Charset.forName("windows-1252")) else u).removePrefix("\uFEFF")
}

/** Os lançamentos a criar. Confere de novo com a lista do momento da gravação. */
fun importarExtrato(tx: List<JsonObject>, linhas: List<LinhaExtrato>, ids: List<String>): List<JsonObject> {
    val tem = tx.mapNotNull { it.txt("imp").ifEmpty { null } }.toSet()
    return tx + linhas.zip(ids).filter { it.first.chave !in tem }.map { (r, id) -> objeto("id" to id, "type" to r.tipo, "desc" to r.desc, "amount" to r.valor, "cat" to r.cat, "date" to r.data, "imp" to r.chave) }
}
