package app.minhavida.nucleo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/*
 * Do que está guardado (lançamentos e contas) ao que entra no custo de vida: como cada gasto conta, o que é cópia do que o banco
 * trouxe, qual conta fixa ele paga e o que parece se repetir. Nada aqui grava: só o que ele decide vai para o item.
 */

/* ---------- meses e dias como texto (AAAA-MM e AAAA-MM-DD) ---------- */
fun somaDias(d: String, n: Int): String = LocalDate.parse(d).plusDays(n.toLong()).toString()
fun diasEntre(a: String, b: String): Int = ChronoUnit.DAYS.between(LocalDate.parse(a), LocalDate.parse(b)).toInt()
fun somaMes(m: String, n: Int): String = YearMonth.parse(m).plusMonths(n.toLong()).toString()
fun mesesEntre(a: String, b: String): Int = ChronoUnit.MONTHS.between(YearMonth.parse(a), YearMonth.parse(b)).toInt()
fun diasDoMes(m: String): Int = YearMonth.parse(m).lengthOfMonth()
/** Dia do mês que não existe (31 em fevereiro) cai no último. */
fun diaNoMes(m: String, dia: Int): String = "$m-%02d".format(minOf(dia, diasDoMes(m)))
/** Arredonda ao centavo como o JavaScript (meio para cima). */
fun cent(v: Double): Double = Math.round(v * 100) / 100.0

/* ---------- natureza ---------- */
/** Como um lançamento conta. O código é o que fica no campo nat. */
enum class Natureza(val cod: String) {
    FIXO("f"), VARIA("v"), EVENTUAL("e"), FORA("x"), SEM_LUGAR("?"), ENTRADA("in");
    companion object { fun de(c: String): Natureza? = entries.firstOrNull { it.cod == c } }
}

/** Um lançamento já com o lugar dele. por = motivo de ficar fora; conta = id da conta fixa que ele paga. */
data class Gasto(val id: String, val dia: String, val desc: String, val valor: Double, val cat: String, val nat: Natureza, val por: String = "", val conta: String = "", val doBanco: Boolean = false)

/** O que se repete com valor certo. hist = preço nos meses em que foi outro; desde e ate = primeiro e último mês cobrado ("" = sem limite). */
data class Fixo(
    val id: String, val nome: String, val cat: String, val valor: Double, val dia: Int = 1, val anual: Boolean = false, /** mês da cobrança anual, 1 a 12 */ val quando: Int = 0,
    val desde: String = "", val ate: String = "", val hist: Map<String, Double> = emptyMap(), val parcelas: Int = 0,
) {
    val porMes: Double get() = if (anual) valor / 12 else valor
    fun ativo(m: String) = (ate.isEmpty() || m <= ate) && (desde.isEmpty() || m >= desde)
    fun noMes(m: String): Double = if (!ativo(m)) 0.0 else if (anual) valor / 12 else hist[m] ?: valor
    /** Parcela do mês: "3 de 12". 0 quando não é parcelado. */
    fun parcela(m: String): Int = if (parcelas == 0 || desde.isEmpty() || !ativo(m)) 0 else mesesEntre(desde, m) + 1
}

private val COMIDA = setOf("Mercado", "Restaurantes")
const val CAT_COMIDA = "Comida"
/** A comida que o banco traz é um pedaço só: o que passou do VR. */
fun grupoDeCusto(cat: String): String = if (cat in COMIDA) CAT_COMIDA else cat
fun ehComida(cat: String): Boolean = cat in COMIDA

/* ---------- contas fixas: bills e fixos ---------- */
/**
 * Só a conta mensal sem fim mora em "bills". A anual, a cancelada e a parcelada moram em "fixos": a 1.7.0 e a web mostram tudo
 * o que está em bills como conta a pagar deste mês.
 */
fun moraEmBills(c: JsonObject): Boolean = c.txt("cada") != "ano" && c.txt("ate").isEmpty() && c.int("parcelas") == 0
/** Todas as contas, de onde estiverem. A mesma nos dois lugares (mudança cruzada de dois aparelhos) vale uma vez, a de fixos. */
fun contasFixas(bills: List<JsonObject>, fixos: List<JsonObject>): List<JsonObject> { val la = fixos.map { it.id }.toSet(); return bills.filter { it.id !in la } + fixos }

class Contas(val bills: List<JsonObject>, val fixos: List<JsonObject>)
/** Grava a conta no lugar certo e tira do outro. Campo desconhecido vai junto. */
fun gravarConta(bills: List<JsonObject>, fixos: List<JsonObject>, conta: JsonObject): Contas {
    fun List<JsonObject>.com(c: JsonObject) = if (any { it.id == c.id }) map { if (it.id == c.id) c else it } else this + c
    return if (moraEmBills(conta)) Contas(bills.com(conta), fixos.filter { it.id != conta.id }) else Contas(bills.filter { it.id != conta.id }, fixos.com(conta))
}

fun fixoDe(c: JsonObject): Fixo = Fixo(c.id, c.txt("name"), c.txt("cat").ifEmpty { "Contas" }, c.valor, c.int("day", 1).coerceIn(1, 31), c.txt("cada") == "ano", c.int("quando"),
    c.txt("desde"), c.txt("ate"), c["hist"].obj()?.let { h -> h.keys.mapNotNull { m -> h.num(m)?.let { m to it } }.toMap() }.orEmpty(), c.int("parcelas"))

/** Preço novo a partir deste mês. Os meses que já passaram, desde inicio, guardam o preço velho. */
fun mudarPreco(conta: JsonObject, novo: Double, hoje: String, inicio: String): JsonObject {
    val velho = conta.valor; if (velho == novo) return conta
    val h = LinkedHashMap(conta["hist"].obj().orEmpty()); val m = hoje.take(7)
    if (conta.txt("cada") != "ano") { var x = conta.txt("desde").ifEmpty { inicio.take(7) }; while (x < m) { if (x !in h) h[x] = numero(velho); x = somaMes(x, 1) } }
    return conta.com("amount" to novo, "hist" to if (h.isEmpty()) null else JsonObject(h))
}
/** Sai da conta de hoje e fica nos meses em que foi paga. */
fun cancelarConta(conta: JsonObject, hoje: String): JsonObject = conta.com("ate" to somaMes(hoje.take(7), -1))
fun reativarConta(conta: JsonObject): JsonObject = conta.com("ate" to null)
/** Compra parcelada: a parcela do mês, da primeira à última. */
fun parcelar(conta: JsonObject, primeira: String, parcelas: Int): JsonObject = conta.com("parcelas" to parcelas, "desde" to primeira, "ate" to somaMes(primeira, parcelas - 1))

/** Vence neste mês? A anual só no mês dela. */
fun venceNoMes(conta: JsonObject, m: String): Boolean { val f = fixoDe(conta); return f.ativo(m) && (!f.anual || f.quando == 0 || m.substring(5).toInt() == f.quando) }

/* ---------- o que ele ensina ---------- */
/**
 * Guarda como este lançamento conta. parecidos = vale para os de mesma descrição, os de hoje e os que vierem; senão, só para este.
 * Nenhum outro item é regravado: a regra é lida daqui.
 */
fun ensinarNatureza(x: JsonObject, nat: Natureza, parecidos: Boolean, agora: Long): JsonObject = x.com("nat" to nat.cod, "natem" to agora, "natso" to if (parecidos) null else 1, "ex" to null)
/** Desfaz a correção: os três campos voltam ao que eram. */
fun voltarNatureza(x: JsonObject, antes: JsonObject): JsonObject = x.com("nat" to antes["nat"], "natem" to antes["natem"], "natso" to antes["natso"])
fun quantosParecidos(tx: List<JsonObject>, x: JsonObject): Int { val k = chaveDescricao(x.txt("desc")); return if (k.isEmpty()) 0 else tx.count { it.id != x.id && it.txt("type") == x.txt("type") && chaveDescricao(it.txt("desc")) == k } }

private class Regra(val nat: Natureza, val em: Long)
private fun aprendidas(tx: List<JsonObject>): Map<String, Regra> {
    val r = HashMap<String, Regra>()
    for (x in tx) { if (x.sim("natso")) continue; val n = Natureza.de(x.txt("nat")) ?: continue; val k = chaveDescricao(x.txt("desc")); if (k.isEmpty()) continue
        val em = x.longo("natem"); if ((r[k]?.em ?: -1) <= em) r[k] = Regra(n, em) }
    return r
}

/* ---------- repetido: o mesmo gasto à mão e pelo banco ---------- */
/** Id do lançamento à mão -> id do que o banco trouxe: mesmo valor, até 2 dias de distância, mesma categoria. Cada um do banco cobre um só. */
fun copiasDoBanco(tx: List<JsonObject>): Map<String, String> {
    val banco = tx.filter { it.doBanco && it.txt("type") != "in" && it.txt("date").length == 10 }.groupBy { Math.round(it.valor * 100) }
    val usados = HashSet<String>(); val r = LinkedHashMap<String, String>()
    for (x in tx.filter { !it.sim("imp") && it.txt("type") != "in" && it.txt("date").length == 10 && !it.sim("ex") }.sortedBy { it.txt("date") }) {
        val d = x.txt("date"); val conta = x.txt("bill").isNotEmpty()
        val y = banco[Math.round(x.valor * 100)].orEmpty().filter { it.id !in usados && abs(diasEntre(it.txt("date"), d)) <= 2 && (conta || grupoDeCusto(it.txt("cat")) == grupoDeCusto(x.txt("cat"))) }.minByOrNull { abs(diasEntre(it.txt("date"), d)) } ?: continue
        usados += y.id; r[x.id] = y.id
    }
    return r
}

/* ---------- a mesa: tudo o que as contas precisam ---------- */
/** pagos: conta -> mês -> quanto saiu de verdade. */
class Mesa(val hoje: String, val inicio: String, val renda: Double, val gastos: List<Gasto>, val fixos: List<Fixo>, val pagos: Map<String, Map<String, Double>> = emptyMap())

private val PARCELADA = Regex("\\(([0-9]{1,2})/([0-9]{1,2})\\)")
private fun parcelasDe(desc: String): Pair<Int, Int>? = PARCELADA.find(desc)?.let { m -> val i = m.groupValues[1].toInt(); val n = m.groupValues[2].toInt(); if (n in 2..99 && i in 1..n) i to n else null }
private val PALAVRA = Regex("[^a-z0-9]+")
private fun palavras(s: String) = norm(s).split(PALAVRA).filter { it.length >= 4 }

private class Pagamento(val conta: String, val mes: String)
/** Que conta fixa este gasto do banco paga: pela descrição que ele já confirmou, ou pelo valor e pelo dia perto do vencimento. */
private fun pagamentos(tx: List<JsonObject>, contas: List<JsonObject>, regras: Map<String, Regra>, copias: Map<String, String>): Map<String, Pagamento> {
    val r = HashMap<String, Pagamento>(); val fx = contas.map { it to fixoDe(it) }; val tomado = HashSet<String>()
    fun mesPerto(f: Fixo, d: String): String { val m = d.take(7); return if (f.anual) m else (-1..1).map { somaMes(m, it) }.minBy { abs(diasEntre(diaNoMes(it, f.dia), d)) } }
    for (x in tx) { val b = x.txt("bill"); if (b.isNotEmpty()) { val id = b.substringBeforeLast('@'); if (contas.any { it.id == id }) { val m = b.substringAfterLast('@', x.txt("date").take(7)); r[x.id] = Pagamento(id, m); copias[x.id]?.let { r[it] = Pagamento(id, m) }; tomado += "$id@$m" } } }
    val saidas = tx.filter { it.txt("type") != "in" && it.sim("imp") && it.id !in r && it.txt("date").length == 10 && !it.sim("natso") }
    for (x in saidas) { val k = chaveDescricao(x.txt("desc")); if (k.isEmpty()) continue
        for ((c, f) in fx) { val em = c["chaves"].obj()?.longo(k, -1) ?: -1; if (em < 0 || (regras[k]?.em ?: -1) > em) continue
            if (f.parcelas > 0 && (parcelasDe(x.txt("desc"))?.second != f.parcelas || abs(x.valor - f.valor) > f.valor * .02 + .01)) continue
            val m = mesPerto(f, x.txt("date")); r[x.id] = Pagamento(c.id, m); tomado += "${c.id}@$m"; break } }
    // sem descrição confirmada: um pagamento por conta e mês, o que mais se parece
    class Par(val x: JsonObject, val f: Fixo, val m: String, val nota: Double)
    val pares = ArrayList<Par>()
    for (x in saidas) { if (x.id in r || chaveDescricao(x.txt("desc")) in regras) continue
        val d = x.txt("date"); val w = palavras(x.txt("desc"))
        for ((_, f) in fx) { if (f.parcelas > 0) continue
            val m = mesPerto(f, d); if (!f.ativo(m) || (f.anual && f.quando != 0 && d.substring(5, 7).toInt() != f.quando)) continue
            val longe = if (f.anual) 0 else abs(diasEntre(diaNoMes(m, f.dia), d)); val nome = palavras(f.nome).any { it in w }; val preco = if (f.anual) f.valor else f.noMes(m); val dif = abs(x.valor - preco) / maxOf(preco, .01)
            if (longe <= 5 && (dif <= .1 && (nome || x.txt("cat") == f.cat || x.txt("cat") == TRANSF && dif < 1e-4) || nome && dif <= .5)) pares += Par(x, f, m, dif + longe * .01 - if (nome) 1.0 else 0.0) } }
    for (p in pares.sortedBy { it.nota }) { val k = "${p.f.id}@${p.m}"; if (p.x.id in r || k in tomado) continue; r[p.x.id] = Pagamento(p.f.id, p.m); tomado += k }
    return r
}

private val FATURA = Regex("fatura", RegexOption.IGNORE_CASE)
private val INVESTE = Regex("aplica|resgate|<cdb>|<lci>|<lca>|tesouro|t[ií]tulo|investiment".replace("<", "(?<![A-Za-z0-9_])").replace(">", "(?![A-Za-z0-9_])"), RegexOption.IGNORE_CASE)
private fun porqueFora(desc: String) = if (FATURA.containsMatchIn(desc)) "as compras do cartão já contam uma a uma" else if (INVESTE.containsMatchIn(desc)) "foi para o seu investimento" else "transferência"

/** O lugar de cada lançamento e o preço de cada conta em cada mês. Exemplos (ex) ficam de fora. */
fun montarMesa(tx: List<JsonObject>, contas: List<JsonObject>, hoje: String, renda: Double? = null): Mesa {
    val l = tx.filter { !it.sim("ex") && it.txt("date").length == 10 && it.txt("date") <= hoje }; val cs = contas.filter { !it.sim("ex") }
    val regras = aprendidas(l); val copias = copiasDoBanco(l); val pag = pagamentos(l, cs, regras, copias); val fixos = cs.map(::fixoDe).associateBy { it.id }
    val gastos = l.map { x ->
        val desc = x.txt("desc"); val cat = x.txt("cat").ifEmpty { "Outros" }; val dia = x.txt("date"); val p = pag[x.id]
        fun g(n: Natureza, por: String = "", conta: String = "") = Gasto(x.id, dia, desc, x.valor, cat, n, por, conta, x.doBanco)
        fun ensinada(n: Natureza) = when (n) { Natureza.FORA -> g(n, "você marcou que não é gasto"); Natureza.FIXO, Natureza.ENTRADA -> g(Natureza.VARIA); else -> g(n) }
        val dele = Natureza.de(x.txt("nat")); val aprendida = regras[chaveDescricao(desc)]?.nat
        when {
            x.txt("type") == "in" -> g(if (dele == Natureza.FORA && x.sim("natso") || aprendida == Natureza.FORA || cat == TRANSF) Natureza.FORA else Natureza.ENTRADA)
            x.sim("natso") && dele != null -> ensinada(dele)
            x.id in copias && dele == null -> g(Natureza.FORA, "o banco já trouxe o mesmo gasto")
            p != null -> if (fixos[p.conta]?.ativo(p.mes) == true) g(Natureza.FIXO, conta = p.conta) else g(Natureza.EVENTUAL, "conta que já saiu da lista", p.conta)
            aprendida != null -> ensinada(aprendida)
            cat == TRANSF -> g(Natureza.FORA, porqueFora(desc))
            cat == "Compras" -> g(Natureza.EVENTUAL)
            cat == "Outros" && x.sim("imp") -> g(Natureza.SEM_LUGAR)
            else -> g(Natureza.VARIA)
        }
    }.sortedByDescending { it.dia }
    val pagos = HashMap<String, HashMap<String, Double>>()
    for (x in l) { val p = pag[x.id] ?: continue; if (x.id in copias) continue; pagos.getOrPut(p.conta) { HashMap() }.merge(p.mes, x.valor, Double::plus) }
    // o que saiu de verdade vale mais que o preço escrito; no mês de hoje vale o preço de hoje até a conta ser paga
    val mesa = fixos.values.map { f -> val pg = pagos[f.id]?.filterKeys { it <= hoje.take(7) }.orEmpty(); if (f.anual || pg.isEmpty()) f else f.copy(hist = f.hist + pg.mapValues { cent(it.value) }) }
    val inicio = l.filter { it.doBanco }.minOfOrNull { it.txt("date") } ?: l.minOfOrNull { it.txt("date") } ?: hoje
    return Mesa(hoje, inicio, renda ?: rendaDe(l, hoje), gastos, mesa, pagos)
}
/** Salário de um mês típico: o do meio entre os três últimos meses inteiros em que ele caiu. */
fun rendaDe(tx: List<JsonObject>, hoje: String): Double =
    mediana(tx.filter { it.txt("type") == "in" && it.txt("cat") == "Salário" && it.txt("date").take(7) <= hoje.take(7) }.groupBy { it.txt("date").take(7) }.entries.sortedByDescending { it.key }.take(3).map { m -> cent(m.value.sumOf { it.valor }) })

internal fun mediana(l: List<Double>): Double { if (l.isEmpty()) return 0.0; val s = l.sorted(); val n = s.size; return if (n % 2 == 1) s[n shr 1] else (s[n / 2 - 1] + s[n / 2]) / 2 }
/** Quantil do tipo 7 (o padrão do R), sobre lista em ordem. */
internal fun quantil(s: DoubleArray, p: Double, n: Int = s.size): Double { val h = (n - 1) * p; val i = Math.floor(h).toInt(); return s[i] + (h - i) * ((if (i + 1 < n) s[i + 1] else s[i]) - s[i]) }

/* ---------- o que se repete, como sugestão ---------- */
/** Nunca entra sozinho: vira conta só quando ele confirma (contaDaSugestao) e some quando ele dispensa (a chave vai para os ajustes). */
data class Sugestao(val chave: String, val nome: String, val valor: Double, val dia: Int, val cat: String, val meses: List<String>, val anual: Boolean = false, val parcelas: Int = 0, val primeira: String = "", val ids: List<String> = emptyList())

private val SOBRA = Regex("\\s*\\([0-9]+/[0-9]+\\)|\\s{2,}")
/** Mesma descrição limpa, em 2 meses ou mais, valor com até 10% de diferença, uma vez por mês. Compra parcelada se conhece pelo "(3/12)". */
fun acharRepetidos(tx: List<JsonObject>, contas: List<JsonObject>, dispensadas: Set<String>, hoje: String): List<Sugestao> {
    val mesa = montarMesa(tx, contas, hoje, 0.0); val porId = tx.associateBy { it.id }; val m0 = hoje.take(7); val r = ArrayList<Sugestao>()
    val livres = mesa.gastos.filter { it.nat != Natureza.FIXO && it.nat != Natureza.FORA && it.nat != Natureza.ENTRADA && it.conta.isEmpty() && porId.getValue(it.id).txt("nat").isEmpty() }
    for ((k, l) in livres.groupBy { chaveDescricao(it.desc) }) {
        if (k.isEmpty()) continue
        for ((n, p) in l.filter { parcelasDe(it.desc) != null }.groupBy { parcelasDe(it.desc)!!.second }) {
            val u = p.maxBy { it.dia }; val i = parcelasDe(u.desc)!!.first; val primeira = somaMes(u.dia.take(7), 1 - i); val ch = "$k/$n"
            if (ch !in dispensadas && somaMes(primeira, n - 1) >= m0) r += Sugestao(ch, u.desc.replace(SOBRA, " ").trim(), u.valor, u.dia.takeLast(2).toInt(), u.cat, p.map { it.dia.take(7) }.distinct().sorted(), parcelas = n, primeira = primeira, ids = p.map { it.id })
        }
        if (k in dispensadas) continue
        val s = l.filter { parcelasDe(it.desc) == null }; val u = s.maxByOrNull { it.dia } ?: continue
        val iguais = s.filter { abs(it.valor - u.valor) <= u.valor * .1 + .005 }; val porMes = iguais.groupBy { it.dia.take(7) }; val meses = porMes.keys.sorted()
        if (meses.size < 2 || porMes.values.any { it.size > 1 }) continue // mais de uma vez no mês é costume, não conta
        val passos = meses.zipWithNext { a, b -> mesesEntre(a, b) }; val anual = passos.all { it in 11..13 }
        if (!anual && (meses.last() < somaMes(m0, -1) || passos.max() > 2)) continue // parou de vir, ou vem de vez em quando
        r += Sugestao(k, u.desc.replace(SOBRA, " ").trim(), u.valor, u.dia.takeLast(2).toInt(), u.cat, meses, anual, ids = iguais.map { it.id })
    }
    return r.sortedByDescending { if (it.anual) it.valor / 12 else it.valor }
}
/** A conta que nasce da sugestão. chaves liga a ela os lançamentos com esta descrição, os de hoje e os que vierem. */
fun contaDaSugestao(s: Sugestao, id: String, agora: Long, nome: String = s.nome, cat: String = s.cat): JsonObject {
    val c = objeto("id" to id, "name" to nome, "amount" to s.valor, "day" to s.dia, "cat" to if (cat == "Outros") "Contas" else cat, "paid" to JsonObject(emptyMap()), "chaves" to mapOf(s.chave.substringBefore('/') to agora))
    return if (s.parcelas > 0) parcelar(c, s.primeira, s.parcelas) else if (s.anual) c.com("cada" to "ano", "quando" to s.meses.last().substring(5).toInt()) else c
}
/** Liga os lançamentos com esta descrição a uma conta que já existe. */
fun ligarAConta(conta: JsonObject, desc: String, agora: Long): JsonObject { val k = chaveDescricao(desc); return if (k.isEmpty()) conta else conta.com("chaves" to (conta["chaves"].obj() ?: JsonObject(emptyMap())).com(k to agora)) }

/* ---------- ajustes guardados ---------- */
/** Ponto de partida até ele escolher o dele; só o que ele escolhe é gravado. */
const val TETO_PADRAO = 3000.0
/** plano = o "fazer caber" guardado: valor escolhido por categoria. */
class AjustesFinancas(val teto: Double, val meta: Double, val aporte: Double?, val prazo: Int, val plano: Map<String, Double>?, val renda: Double?, val dispensadas: Set<String>)
fun ajustesFinancas(ajustes: List<JsonObject>): AjustesFinancas {
    val a = ajustes.find { it.id == "financas" } ?: JsonObject(emptyMap())
    return AjustesFinancas(a.num("teto")?.takeIf { it > 0 } ?: TETO_PADRAO, a.num("meta")?.takeIf { it > 0 } ?: 100_000.0, a.num("aporte")?.takeIf { it >= 0 }, a.int("prazo", 10).coerceIn(1, 35),
        a["plano"].obj()?.let { p -> p.keys.mapNotNull { k -> p.num(k)?.let { k to it } }.toMap() }, a.num("renda")?.takeIf { it > 0 }, a["dispensadas"].obj()?.keys.orEmpty())
}
/** Muda campos dos ajustes de uma área ("financas", "agenda"); valor null apaga o campo. Use em mudarItens("ajustes"). */
fun ajustar(ajustes: List<JsonObject>, area: String, vararg campos: Pair<String, Any?>): List<JsonObject> =
    if (ajustes.any { it.id == area }) ajustes.map { if (it.id == area) it.com(*campos) else it } else ajustes + objeto("id" to area).com(*campos)
fun dispensar(ajustes: List<JsonObject>, chave: String, sim: Boolean = true, agora: Long = 1): List<JsonObject> {
    val d = ajustes.find { it.id == "financas" }?.get("dispensadas").obj() ?: JsonObject(emptyMap())
    return ajustar(ajustes, "financas", "dispensadas" to d.com(chave to if (sim) agora else null))
}
