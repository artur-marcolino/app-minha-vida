package app.minhavida.nucleo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Collator
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

// Lançamentos, contas fixas e banco. Tradução de categorias.ts, ajudantes.js, dialogos.js, banco.js e pagina-financas.js;
// FinancasTest compara as duas com casos gerados pelo JavaScript (tools/paridade-financas.mjs).

/* ---------- dinheiro ---------- */
/** "R$ 1.234,50", com o meio centavo para cima, como no app web (o formatador do Java arredonda para o par). */
fun dinheiro(v: Double?): String {
    val c = centavos(v ?: 0.0)
    val s = c.abs().toPlainString(); val inteiro = s.substringBefore('.')
    return (if (c.signum() < 0) "-" else "") + "R$\u00a0" + inteiro.reversed().chunked(3).joinToString(".").reversed() + "," + s.substringAfter('.')
}
private fun centavos(v: Double): BigDecimal = (if (v.isFinite()) BigDecimal(v.toString()) else BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)

/** Fração em porcentagem: 0.175 vira "17,5%". */
fun porcento(v: Double, minimo: Int = 0, maximo: Int = 1): String {
    if (!v.isFinite()) return "—"
    var s = BigDecimal((v * 100).toString()).setScale(maximo, RoundingMode.HALF_UP).toPlainString()
    while (s.contains('.') && s.endsWith('0') && s.length - s.indexOf('.') - 1 > minimo) s = s.dropLast(1)
    return s.removeSuffix(".").replace('.', ',') + "%"
}

/** O valor de um item no campo de edição: "45,90". */
fun valorParaEditar(v: Double): String = BigDecimal(v.toString()).let { if (it.scale() <= 2) it.setScale(2) else it }.toPlainString().replace('.', ',')

private val VALOR = Regex("^(?:[1-9][0-9]{0,2}(?:\\.[0-9]{3})+(?:,[0-9]{1,2})?|0*[1-9][0-9]*(?:[.,][0-9]{1,2})?|0+[.,](?:[1-9][0-9]?|0[1-9]))$")
private val VALOR_ZERO = Regex("^(?:0+(?:\\.0{3})*(?:,0{1,2})?|0+(?:[.,]0{1,2})?)$")
class ValorLido(val valor: Double?, val erro: String?)

/** O que foi digitado no campo de valor (parseMoneyInput do original). */
fun lerValor(texto: String, lancamento: Boolean = true): ValorLido {
    val s = texto.aparar()
    fun erro(e: String) = ValorLido(null, e)
    if (s.isEmpty()) return erro("Informe um valor maior que zero, como 45,90 ou 1.234,56.")
    if (s[0] in "-−(" || s.endsWith('-')) return erro(if (lancamento) "Digite um valor positivo. Use Gasto ou Receita para escolher o tipo." else "Digite um valor positivo maior que zero.")
    if (VALOR_ZERO.matches(s)) return erro("Informe um valor maior que zero.")
    if (!VALOR.matches(s)) return erro("Valor inválido. Use números como 45,90, 1.234,56 ou 1234.56.")
    val n = numExtrato(s)
    return if (n > 0) ValorLido(n, null) else erro("Informe um valor maior que zero.")
}

/* ---------- categorias ---------- */
const val TRANSF = "Transferências"
val CATEGORIAS = listOf("Moradia", "Mercado", "Restaurantes", "Transporte", "Saúde", "Lazer", "Compras", "Educação", "Assinaturas", "Contas", "Salário", "Freelance", "Bônus e 13º", TRANSF, "Outros")

// \b do JavaScript só conhece letras sem acento; o do Android conhece todas. Por isso a borda vai escrita.
private fun regra(r: String, cat: String) = Regex(r.replace("<", "(?<![A-Za-z0-9_])").replace(">", "(?![A-Za-z0-9_])"), RegexOption.IGNORE_CASE) to cat
private val REGRAS = listOf(
    regra("pagamento (de )?fatura|pgto\\.? fatura|pag\\.? fatura|aplica[cç][aã]o|resgate|mesma titularidade|entre contas|conta investimento|<cdb>|<lci>|<lca>|tesouro direto|compra de t[ií]tulo", TRANSF),
    regra("keeta|99food|nutricar|rold[aã]o|ifood", "Mercado"),
    regra("uber|99app|99 |cabify|posto|combust|ipiranga|shell|estaciona|metr[oô]|bilhete", "Transporte"),
    regra("restaurante|lanchonete|pizzaria|hamburg|burger|sushi|cafeteria|coffee|sorveteria|<bar>", "Restaurantes"),
    regra("aliexpress|amazon|shopee|mercado ?livre|magalu|magazine luiza|americanas|zara|inditex|renner|riachuelo|shein|kabum|decathlon|centauro|netshoes", "Compras"),
    regra("ifood|rappi|mercado|supermerc|carrefour|assa[ií]|atacad|padaria|hortifr|p[aã]o de a", "Mercado"),
    regra("netflix|spotify|prime|disney|hbo|max\\.com|youtube|apple\\.com|google one|deezer|globoplay|claude|openai|chatgpt", "Assinaturas"),
    regra("farm[aá]c|drog|hospital|cl[ií]nica|laborat|unimed|amil|dentist", "Saúde"),
    regra("aluguel|condom[ií]nio|iptu|imobili", "Moradia"),
    regra("luz|energia|enel|cemig|copel|sabesp|[aá]gua|internet|vivo|claro|tim |oi |net |g[aá]s|<iof>|tarifa|anuidade", "Contas"),
    regra("sal[aá]rio|folha|pagto sal|proventos", "Salário"),
    regra("escola|faculdade|universidade|curso|udemy|alura|livraria", "Educação"),
    regra("cinema|show|ingresso|steam|playstation|viagem|hotel|airbnb", "Lazer"),
)
/** Categoria sugerida pela descrição (autoCat). */
fun categoriaDe(desc: String, tipo: String): String = REGRAS.firstOrNull { it.first.containsMatchIn(desc) }?.second ?: if (tipo == "in") "Freelance" else "Outros"

private val PARCELA = Regex("\\([0-9]+/[0-9]+\\)")
private val NAO_LETRA = Regex("[^a-z]+")
private val ACENTO = Regex("[\\u0300-\\u036f]")
/** A mesma chave que o servidor usa para reconhecer lançamentos parecidos (descKey). */
fun chaveDescricao(d: String): String = Normalizer.normalize(d.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(ACENTO, "").replace(PARCELA, "").replace(NAO_LETRA, "")

/** As quatro categorias mais usadas nos últimos 60 dias, completadas com as de sempre. */
fun categoriasFrequentes(tx: List<JsonObject>, tipo: String, hoje: LocalDate): List<String> {
    val desde = hoje.minusDays(60).iso
    val n = tx.filter { it.txt("type") == tipo && it.txt("date").let { d -> d.isNotEmpty() && d >= desde } }.map { it.txt("cat") }.filter { it in CATEGORIAS && it != TRANSF }.groupingBy { it }.eachCount()
    val ordem = Collator.getInstance(PT)
    val top = n.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy(ordem) { it.key }).map { it.key }.take(4).toMutableList()
    for (c in listOf("Mercado", "Restaurantes", "Transporte", "Contas")) if (top.size < 4 && c !in top) top.add(c)
    return top
}

/* ---------- lançamentos ---------- */
class Somas(val entradas: Double, val saidas: Double) { val saldo get() = entradas - saidas }
val JsonObject.valor: Double get() = num("amount") ?: 0.0
val JsonObject.doBanco: Boolean get() = txt("imp").startsWith("p:")
fun List<JsonObject>.doMes(m: String): List<JsonObject> = filter { it.txt("date").take(7) == m }

/** Entradas e saídas do mês. Transferências entre contas próprias não contam. */
fun somas(tx: List<JsonObject>, m: String): Somas {
    var i = 0.0; var o = 0.0
    for (x in tx.doMes(m)) { if (x.txt("cat") == TRANSF) continue; if (x.txt("type") == "in") i += x.valor else o += x.valor }
    return Somas(i, o)
}
fun gastosPorCategoria(tx: List<JsonObject>, m: String): List<Pair<String, Double>> {
    val r = LinkedHashMap<String, Double>()
    for (x in tx.doMes(m)) if (x.txt("type") == "out" && x.txt("cat") != TRANSF) { val c = x.txt("cat").ifEmpty { "Outros" }; r[c] = (r[c] ?: 0.0) + x.valor }
    return r.entries.sortedByDescending { it.value }.map { it.key to it.value }
}
/** O que a busca do app olha num lançamento: descrição e categoria, sem acento. */
fun textoDeBusca(x: JsonObject): String = norm(x.txt("desc") + " " + x.txt("cat"))

class Edicao(val lista: List<JsonObject>, val parecidos: Map<String, String>)
/**
 * Grava a edição de um lançamento. O que veio de fora (imp) ganha man = 1: o servidor não recategoriza e aprende com ele.
 * Trocar a categoria leva junto os parecidos do banco que ninguém corrigiu à mão; parecidos = id e categoria de antes.
 */
fun salvarLancamento(tx: List<JsonObject>, id: String, campos: Map<String, Any?>): Edicao {
    val antes = tx.firstOrNull { it.id == id } ?: return Edicao(tx, emptyMap())
    val novo = antes.com(*campos.map { it.key to it.value }.toTypedArray(), "ex" to null).let { if (it.sim("imp")) it.com("man" to 1) else it }
    val cat = novo.txt("cat"); val k = chaveDescricao(novo.txt("desc"))
    val sim = if (!novo.sim("imp") || cat.isEmpty() || cat == antes.txt("cat") || k.isEmpty()) emptyMap()
        else tx.filter { it.id != id && it.doBanco && !it.sim("man") && it.txt("cat") != cat && chaveDescricao(it.txt("desc")) == k }.associate { it.id to it.txt("cat") }
    return Edicao(tx.map { if (it.id == id) novo else if (it.id in sim) it.com("cat" to cat) else it }, sim)
}
/** Desfaz a troca nos parecidos: voltam à categoria de antes e ficam marcados como escolha do dono. */
fun voltarParecidos(tx: List<JsonObject>, antes: Map<String, String>): List<JsonObject> = tx.map { x -> antes[x.id]?.let { x.com("cat" to it, "man" to 1) } ?: x }

/* ---------- contas fixas ---------- */
/** Vencimento no mês, sem passar do último dia. */
fun vencimento(conta: JsonObject, m: String): String = "$m-%02d".format(minOf(conta.int("day"), YearMonth.parse(m).lengthOfMonth()))
fun contaPaga(conta: JsonObject, m: String): Boolean = conta["paid"].obj()?.sim(m) == true
fun marcarConta(bills: List<JsonObject>, id: String, m: String, paga: Boolean): List<JsonObject> =
    bills.map { b -> if (b.id != id) b else b.com("paid" to (b["paid"].obj() ?: JsonObject(emptyMap())).com(m to if (paga) true else null)) }
/** Pagar cria o lançamento da conta naquele mês; desfazer tira. A chave bill é "id@AAAA-MM". */
fun lancarConta(tx: List<JsonObject>, conta: JsonObject, m: String, paga: Boolean, hoje: LocalDate, id: String): List<JsonObject> {
    val chave = conta.id + "@" + m
    return if (!paga) tx.filter { it.txt("bill") != chave }
    else tx + objeto("id" to id, "type" to "out", "desc" to conta["name"], "amount" to conta.valor, "cat" to conta["cat"], "date" to if (m == hoje.mes) hoje.iso else vencimento(conta, m), "bill" to chave, "ex" to conta["ex"])
}
/** Lançamentos criados por esta conta: saem junto quando ela é apagada. */
fun daConta(x: JsonObject, id: String): Boolean = x.txt("bill").let { it == id || it.startsWith("$id@") }

/* ---------- banco (escrito pelo servidor) ---------- */
/** Lançamento do banco que foi apagado não pode voltar na próxima busca: a chave dele fica em skip. */
fun pularNoBanco(bank: JsonObject, chaves: List<String>, pular: Boolean): JsonObject {
    val s = LinkedHashSet(bank["skip"].lista().orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content })
    for (k in chaves) if (k.startsWith("p:")) { if (pular) s.add(k) else s.remove(k) }
    return bank.com("skip" to JsonArray(s.toList().takeLast(3000).map(::JsonPrimitive)))
}
fun JsonObject?.objetos(k: String): List<JsonObject> = this?.get(k).lista().orEmpty().filterIsInstance<JsonObject>()

class Patrimonio(val contas: Double, val cartoes: Double, val investido: Double) { val total get() = contas + investido - cartoes }
fun patrimonio(bank: JsonObject?): Patrimonio {
    var c = 0.0; var k = 0.0
    for (a in bank.objetos("items")) { val s = a.num("saldo") ?: continue; if (a.txt("tipo") == "cartao") k += s else c += s }
    return Patrimonio(c, k, bank.objetos("inv").sumOf { it.num("valor") ?: 0.0 })
}
/** Próxima vez que este dia do mês acontece, a partir da última data que o banco informou. */
fun proximoVencimento(s: String, hoje: LocalDate): LocalDate? {
    val base = data(s) ?: return null; var r = base; var i = 0
    while (r < hoje && i < 24) { i++; r = YearMonth.from(base).plusMonths(i.toLong()).atDay(minOf(base.dayOfMonth, 28)) }
    return r
}
/** Quando a Pluggy buscou no banco pela última vez, em ms; 0 se nunca. */
fun bancoAtualizadoEm(bank: JsonObject?): Long =
    bank.objetos("con").maxOfOrNull { c -> runCatching { Instant.parse(c.txt("atualizadoEm")).toEpochMilli() }.getOrDefault(0) }?.takeIf { it > 0 } ?: bank?.longo("at") ?: 0
fun haQuanto(ms: Long, agora: Long): String {
    if (ms <= 0) return ""
    val m = Math.round((agora - ms) / 6e4)
    if (m < 1) return "agora"; if (m < 60) return "há $m min"
    val h = Math.round(m / 60.0); if (h < 24) return "há $h h"
    return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().let { "em %02d/%02d".format(it.dayOfMonth, it.monthValue) }
}
private val CONEXAO_BOA = Regex("^(UPDATED|UPDATING)$")
/** O que está errado com o banco agora; falha = erro do pedido feito neste aparelho. */
fun avisosBanco(bank: JsonObject?, falha: String?): List<String> = buildList {
    val err = bank?.txt("err").orEmpty().take(200)
    if (falha != null) add(falha) else if (err.isNotEmpty()) add("A última busca no banco falhou: $err")
    for (c in bank.objetos("con")) if (c.txt("status").let { it.isNotEmpty() && !CONEXAO_BOA.matches(it) })
        add("A conexão ${c.txt("banco").ifEmpty { "do banco" }} precisa ser renovada na Pluggy${c.txt("erro").let { if (it.isEmpty()) "" else ": $it" }}.")
}
fun faturaPaga(f: JsonObject): Boolean = (f.num("total") ?: 0.0).let { it > 0 && (f.num("pago") ?: 0.0) >= it - 0.01 }
/** "22 dez" ou "22 dez 2027" quando não é deste ano. */
fun comAno(d: LocalDate, hoje: LocalDate): String = curta(d) + if (d.year != hoje.year) " ${d.year}" else ""

/* ---------- texto como o JavaScript vê ---------- */
internal fun Char.branco(): Boolean = this in '\u0009'..'\u000d' || this == ' ' || this == '\u00a0' || this == '\u1680' || this in '\u2000'..'\u200a' || this == '\u2028' || this == '\u2029' || this == '\u202f' || this == '\u205f' || this == '\u3000' || this == '\ufeff'
internal fun String.aparar(): String = trim { it.branco() }
