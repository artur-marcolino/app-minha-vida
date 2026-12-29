package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.TreeSet
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// Imposto (IR e IOF) e previsão dos investimentos. Tradução de src/client/app/investimentos.js.
// IR regressivo sobre o rendimento: até 180 dias 22,5%; até 360, 20%; até 720, 17,5%; depois, 15%.
// IOF só nos primeiros 30 dias, cobrado antes do IR. Dias úteis aproximados (252 por ano).

private val IOF = intArrayOf(96, 93, 90, 86, 83, 80, 76, 73, 70, 66, 63, 60, 56, 53, 50, 46, 43, 40, 36, 33, 30, 26, 23, 20, 16, 13, 10, 6, 3)
fun aliquotaIr(dias: Int): Double = if (dias <= 180) .225 else if (dias <= 360) .2 else if (dias <= 720) .175 else .15
fun aliquotaIof(dias: Int): Double = if (dias >= 30) 0.0 else IOF[max(1, dias) - 1] / 100.0
private fun dias(a: LocalDate, b: LocalDate): Int = ChronoUnit.DAYS.between(a, b).toInt()
private val CDI = setOf("CDI", "DI", "SELIC")
private val COM_FGC = setOf("CDB", "LCI", "LCA", "LC", "RDB", "LIG")

/** Investimento do doc bank, como a corretora informou. Campo ausente fica null: não é zero. */
class Investimento(o: JsonObject) {
    val id = o.id; val nome = o.txt("nome"); val tipo = o.txt("tipo"); val sub = o.txt("sub"); val emissor = o.txt("emissor"); val taxa = o.txt("taxa"); val idx = o.txt("idx")
    val valor = o.num("valor") ?: 0.0; val bruto = o.num("bruto"); val aplicado = o.num("aplicado"); val ir = o.num("ir") ?: 0.0; val iof = o.num("iof") ?: 0.0
    val pct = o.num("pct"); val fixa = o.num("fixa"); val isento = o.sim("isento")
    val venc = data(o.txt("venc")); val compra = data(o.txt("compra")); val em = data(o.txt("em")); val liquidez = data(o.txt("liq"))
    val r1 = o.num("r1"); val r6 = o.num("r6"); val r12 = o.num("r12")
    val brutoHoje get() = bruto ?: valor
    val noCdi get() = idx in CDI
    /** Não informa a taxa: a conta supõe 100% do CDI. */
    val taxaEstimada get() = !(idx in CDI || idx == "IPCA" || fixa != null)
    val emissorFora get() = emissor.takeIf { it.isNotEmpty() && !norm(nome).contains(norm(it)) }
    fun rentabilidade(periodo: Periodo): Double? = when (periodo) { Periodo.MES -> r1; Periodo.SEMESTRE -> r6; Periodo.ANO -> r12 }
    fun etiquetas(hoje: LocalDate): List<String> = listOf(sub.ifEmpty { tipo }, taxa, if (isento) "Isento de IR" else "",
        liquidez?.let { if (it <= hoje) "Liquidez diária" else "Resgate a partir de ${comAno(it, hoje)}" }.orEmpty(), if (sub in COM_FGC) "Garantia do FGC" else "").filter { it.isNotEmpty() }
    /** Como está hoje, com o imposto que a corretora calculou. */
    fun agora(hoje: LocalDate): Ponto {
        val d = em ?: hoje; val held = compra?.let { dias(it, d) }
        return Ponto(d, valor, brutoHoje, ir, iof, if (isento) 0.0 else held?.let(::aliquotaIr), aplicado?.let { brutoHoje - it }, held)
    }
}
enum class Periodo(val dias: Int, val rotulo: String, val curto: String) { MES(30, "em 1 mês", "1M"), SEMESTRE(180, "em 6 meses", "6M"), ANO(365, "em 1 ano", "1A") }
class Ponto(val d: LocalDate, val liquido: Double, val bruto: Double, val ir: Double, val iof: Double = 0.0, val aliquota: Double? = null, val ganho: Double? = null, val dias: Int? = null)

/** Resposta de /api/rates. */
class Taxas(o: JsonObject) {
    val cdi = o.num("cdi") ?: 0.0; val cdiEm = data(o.txt("cdiEm")); val ipca = o.num("ipca") ?: 0.0
    private val focus = o["focus"].obj()
    private fun serie(k: String) = focus?.get(k).obj()
    private fun anos(k: String) = serie(k)?.get("anos").obj()?.let { a -> a.keys.sorted().mapNotNull { y -> y.toIntOrNull()?.let { n -> a.num(y)?.let { v -> n to v } } } }.orEmpty()
    val selicFocus = anos("selic"); val ipcaFocus = anos("ipca"); val focusEm = data(serie("selic")?.txt("data")); val temFocus = serie("selic") != null
    val validas get() = cdi > 0 && cdi < 100
}

class Marco(val rotulo: String, val p: Ponto)
class Queda(val d: LocalDate, val aliquota: Double)
class PrevisaoInvestimento(val pontos: List<Ponto>, val fim: LocalDate, val quedas: List<Queda>, val marcos: List<Marco>)

/** mercado = usa a mediana do Boletim Focus em vez de manter o CDI de hoje (CDI ≈ Selic − 0,10). */
class Previsao(private val t: Taxas, private val mercado: Boolean, private val hoje: LocalDate) {
    private val pontosCdi = buildList {
        add(hoje to t.cdi)
        if (mercado) for ((y, v) in t.selicFocus) LocalDate.of(y, 12, 31).let { if (it > hoje) add(it to v - .1) }
    }
    internal fun cdiEm(d: LocalDate): Double {
        if (d <= hoje) return t.cdi
        for (i in 1 until pontosCdi.size) if (d <= pontosCdi[i].first) { val (a, va) = pontosCdi[i - 1]; val (b, vb) = pontosCdi[i]; return va + (vb - va) * dias(a, d) / max(1, dias(a, b)) }
        return pontosCdi.last().second
    }
    internal fun ipcaEm(d: LocalDate): Double {
        val f = t.ipcaFocus; if (!mercado || f.isEmpty()) return t.ipca
        return (f.firstOrNull { it.first == d.year } ?: if (d.year < f[0].first) f[0] else f.last()).second
    }
    /** Rendimento anual (fração) do investimento na data d. */
    fun anual(x: Investimento, d: LocalDate): Double {
        val c = cdiEm(d) / 100; val fixa = x.fixa
        if (x.idx == "IPCA") return (1 + ipcaEm(d) / 100) * (1 + (fixa ?: 0.0) / 100) - 1
        if (x.idx in CDI) return if (x.pct == null && fixa != null) (1 + c) * (1 + fixa / 100) - 1 else (1 + ((1 + c).pow(1.0 / 252) - 1) * (x.pct ?: 100.0) / 100).pow(252) - 1
        return if (fixa != null) fixa / 100 else c
    }
    private fun imposto(x: Investimento, d: LocalDate, bruto: Double): Ponto {
        val held = x.compra?.let { dias(it, d) }
        if (x.aplicado != null) {
            val g = max(0.0, bruto - x.aplicado); val iof = if (x.isento || held == null) 0.0 else g * aliquotaIof(held); val p = if (x.isento) 0.0 else aliquotaIr(held ?: 721); val ir = (g - iof) * p
            return Ponto(d, bruto - iof - ir, bruto, ir, iof, p, g, held)
        }
        // sem o valor aplicado (alguns fundos): parte do líquido de hoje e desconta 15% do que render daqui pra frente
        val p = if (x.isento) 0.0 else .15; val ir = x.ir + max(0.0, bruto - x.brutoHoje) * p
        return Ponto(d, bruto - x.iof - ir, bruto, ir, x.iof, p, null, held)
    }
    /** datas em ordem, todas a partir da data da posição. */
    fun serie(x: Investimento, datas: List<LocalDate>): List<Ponto> {
        var f = 1.0; var cur = x.em ?: hoje
        return datas.map { d ->
            while (cur < d) { val n = min(31, dias(cur, d)); f *= (1 + anual(x, cur.plusDays((n shr 1).toLong()))).pow(n / 365.25); cur = cur.plusDays(n.toLong()) }
            imposto(x, d, x.brutoHoje * f)
        }
    }
    fun em(x: Investimento, quando: LocalDate): Ponto { val d = if (x.venc != null && quando > x.venc) x.venc else quando; return if (d <= (x.em ?: hoje)) x.agora(hoje) else serie(x, listOf(d))[0] }

    fun de(x: Investimento): PrevisaoInvestimento {
        val t0 = x.em ?: hoje; val fim = x.venc?.takeIf { it > t0 } ?: t0.plusDays(730)
        val set = TreeSet<LocalDate>(); fun add(d: LocalDate) { if (d > t0 && d <= fim) set.add(d) }
        val h0 = x.compra?.let { dias(it, t0) } ?: 999
        if (h0 < 30) for (i in 1..30 - h0 step 2) add(t0.plusDays(i.toLong()))
        var d = t0.plusDays(14); while (d < fim) { add(d); d = d.plusDays(14) }
        val quedas = if (x.compra != null && !x.isento && x.aplicado != null) listOf(181L to .2, 361L to .175, 721L to .15).map { (n, p) -> Queda(x.compra.plusDays(n), p) }.filter { it.d > t0 && it.d <= fim } else emptyList()
        for (q in quedas) { add(q.d.minusDays(1)); add(q.d) }; add(fim)
        val agora = x.agora(hoje); val pts = listOf(agora) + serie(x, set.toList()); val em = pts.associateBy { it.d }
        val ms = mutableListOf(Marco("Hoje", agora))
        for (q in quedas) ms.add(Marco("IR cai para ${porcento(q.aliquota)}", em.getValue(q.d)))
        val y1 = hoje.plusDays(365)
        if (y1 < fim && quedas.none { Math.abs(dias(it.d, y1)) < 25 }) ms.add(Marco("Em 1 ano", em(x, y1)))
        ms.add(Marco(if (x.venc != null) "No vencimento" else "Em 2 anos", em.getValue(fim)))
        return PrevisaoInvestimento(pts, fim, quedas, ms.sortedBy { it.p.d })
    }
    private fun somadas(l: List<Investimento>, datas: List<LocalDate>): List<Ponto> {
        val por = l.map { x -> val t0 = x.em ?: hoje; val e = x.venc?.takeIf { it > t0 }; serie(x, datas.map { d -> if (e != null && d > e) e else if (d < t0) t0 else d }) }
        return datas.mapIndexed { i, d -> val liq = por.sumOf { it[i].liquido }; val br = por.sumOf { it[i].bruto }; Ponto(d, liq, br, br - liq) }
    }
    /** A carteira inteira até o último vencimento (no máximo 5 anos). Depois de vencer, o dinheiro fica parado. */
    fun carteira(l: List<Investimento>): List<Ponto> {
        val ultimo = l.mapNotNull { it.venc }.maxOrNull()
        val fim = if (ultimo != null && ultimo > hoje) (if (dias(hoje, ultimo) > 1826) hoje.plusDays(1826) else ultimo) else hoje.plusDays(730)
        val ds = TreeSet<LocalDate>(); var d = hoje.plusDays(15); while (d < fim) { ds.add(d); d = d.plusDays(15) }
        ds.add(fim); l.forEach { x -> x.venc?.let { if (it > hoje && it < fim) ds.add(it) } }
        val liq = l.sumOf { it.valor }; val br = l.sumOf { it.brutoHoje }
        return listOf(Ponto(hoje, liq, br, br - liq)) + somadas(l, ds.toList())
    }
    /** Doze passos do período, para a linha pequena do total. */
    fun evolucao(l: List<Investimento>, p: Periodo): List<Ponto> =
        l.sumOf { it.valor }.let { listOf(Ponto(hoje, it, l.sumOf { x -> x.brutoHoje }, 0.0)) } + somadas(l, (1..12).map { hoje.plusDays(Math.round(p.dias * it / 12.0)) }.distinct())
}
