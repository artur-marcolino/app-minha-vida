package app.minhavida.nucleo

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/*
 * Custo de vida, fechamento do mês, o que mudou e o que faria caber. Tradução de motor.js do protótipo aprovado;
 * FinancasCustoTest compara com casos gerados por ele (tools/paridade-prototipo.mjs).
 */

/** O sorteio do protótipo (mulberry32): a mesma semente dá sempre a mesma faixa. */
internal class Sorteio(semente: Int) {
    private var a = semente
    fun proximo(): Double { a += 0x6D2B79F5; var t = (a xor (a ushr 15)) * (1 or a); t = (t + (t xor (t ushr 7)) * (61 or t)) xor t; return ((t xor (t ushr 14)).toLong() and 0xffffffffL) / 4294967296.0 }
}

/** De baixo para cima: o mais difícil de mudar é o alicerce; a comida fora do VR fica no topo. */
val ORDEM_CUSTO = listOf("Moradia", "Contas", "Assinaturas", "Saúde", "Transporte", "Lazer", "Compras", "Outros", CAT_COMIDA)
private fun lugar(c: String) = (ORDEM_CUSTO.indexOf(c) + 99) % 99

class Parte(var fixo: Double = 0.0, var vari: Double = 0.0, var total: Double = 0.0)
class MesCusto(val mes: String?, val cat: Map<String, Parte>, val eventual: Double, val vari: Double, val total: Double, /** o primeiro da história, que não começou no dia 1 */ val parcial: Boolean)
class CategoriaCusto(val nome: String, val fixo: Double, val vari: Double, val total: Double, val menor: Double, val maior: Double, val meses: List<Pair<String?, Double>>)

/** pouco = menos de um mês inteiro de história: o valor típico é estimado pelos dias que existem. */
class Custo(private val m: Mesa) {
    private val mesHoje = m.hoje.take(7); private val mesInicio = m.inicio.take(7)
    val meses: List<String> = generateSequence(mesInicio) { somaMes(it, 1) }.takeWhile { it < mesHoje }.toList()
    private val inteiros = meses.filter { it != mesInicio || m.inicio.endsWith("-01") }
    private val gastosPorMes = m.gastos.groupBy { it.dia.take(7) }
    val pouco = inteiros.isEmpty()

    fun porMes(mes: String): MesCusto {
        val cat = LinkedHashMap<String, Parte>(); fun p(c: String) = cat.getOrPut(c) { Parte() }
        // antes do primeiro dia da história não há o que contar
        for (f in m.fixos) if (f.ativo(mes) && !(mes == mesInicio && !f.anual && f.dia < m.inicio.takeLast(2).toInt())) p(f.cat).fixo += f.noMes(mes)
        var ev = 0.0
        for (x in gastosPorMes[mes].orEmpty()) if (x.nat == Natureza.VARIA) p(grupoDeCusto(x.cat)).vari += x.valor else if (x.nat == Natureza.EVENTUAL) ev += x.valor
        for (c in cat.values) { c.fixo = cent(c.fixo); c.vari = cent(c.vari); c.total = cent(c.fixo + c.vari) }
        return MesCusto(mes, cat, cent(ev), cent(cat.values.sumOf { it.vari }), cent(cat.values.sumOf { it.total }), mes !in inteiros)
    }
    private val base: List<MesCusto> = if (!pouco) inteiros.map(::porMes) else {
        val cat = LinkedHashMap<String, Parte>(); val dd = max(1, diasEntre(m.inicio, m.hoje)); var v = 0.0
        for (x in m.gastos) if (x.nat == Natureza.VARIA) { val c = cat.getOrPut(grupoDeCusto(x.cat)) { Parte() }; val y = x.valor / dd * 30.4375; c.vari += y; c.total = c.vari; v += y }
        listOf(MesCusto(null, cat, 0.0, v, v, true))
    }
    /** Os meses inteiros. Vazio com história curta. */
    val hist: List<MesCusto> = if (pouco) emptyList() else base
    val parcial: MesCusto? = if (meses.size != inteiros.size && !pouco) porMes(meses[0]) else null
    val categorias: List<CategoriaCusto> = (m.fixos.filter { it.ativo(mesHoje) }.map { it.cat } + m.gastos.filter { it.nat == Natureza.VARIA }.map { grupoDeCusto(it.cat) }).distinct().sortedBy(::lugar).map { nome ->
        val fixo = cent(m.fixos.filter { it.cat == nome && it.ativo(mesHoje) }.sumOf { it.porMes }); val vs = base.map { it.cat[nome]?.vari ?: 0.0 }; val vari = cent(mediana(vs)); val (a, b) = pontas(vs)
        CategoriaCusto(nome, fixo, vari, cent(fixo + vari), cent(fixo + a), cent(fixo + b), base.map { it.mes to (it.cat[nome]?.total ?: 0.0) })
    }
    /** O mês típico: fixos ao preço de hoje e a mediana do que varia. */
    val total = cent(categorias.sumOf { it.total }); val fixo = cent(categorias.sumOf { it.fixo }); val vari = cent(total - fixo)
    private val faixa = pontas(base.map { it.vari })
    val menor = cent(fixo + faixa.first); val maior = cent(fixo + faixa.second)
    /** O que foi uma vez só, em média por mês (a mediana diria zero). Fora do custo de vida, dentro da sobra. */
    val eventual = if (pouco) 0.0 else cent(base.sumOf { it.eventual } / base.size)
    val sobra = cent(m.renda - total - eventual)
    val semLugar = m.gastos.filter { it.nat == Natureza.SEM_LUGAR }; val fora = m.gastos.filter { it.nat == Natureza.FORA }

    fun categoria(nome: String) = categorias.find { it.nome == nome }
    /** Quanto a sobra oscila de um mês para o outro, em reais (desvio-padrão). */
    val oscilacao: Double = hist.map { m.renda - it.total - it.eventual }.let { l -> if (l.size < 2) 250.0 else { val md = l.sum() / l.size; Math.sqrt(l.sumOf { (it - md) * (it - md) } / (l.size - 1)) } }

    companion object {
        /** Menor e maior mês; com 6 meses inteiros ou mais, de p10 a p90. */
        internal fun pontas(vs: List<Double>): Pair<Double, Double> = if (vs.size < 6) vs.min() to vs.max() else vs.sorted().toDoubleArray().let { quantil(it, .1) to quantil(it, .9) }
    }
}

/** faixa: do dia de hoje ao último, com p10, o meio e p90. */
class DiaPrevisto(val dia: Int, val baixo: Double, val meio: Double, val alto: Double)
class Fechamento(val mes: String, val dias: Int, val hoje: Int, /** acumulado de cada dia; feito[0] = a parte do mês das contas anuais */ val feito: DoubleArray, val faixa: List<DiaPrevisto>, /** fixo que ainda vai sair */ val falta: Double, private val fim: DoubleArray?) {
    val baixo get() = faixa.last().baixo; val meio get() = faixa.last().meio; val alto get() = faixa.last().alto; val saiu get() = feito[hoje]
    /** Chance de o mês fechar até este valor. */
    fun chance(teto: Double): Double = fim?.let { l -> l.count { it <= teto } / l.size.toDouble() } ?: if (saiu <= teto) 1.0 else 0.0
    /** O que ainda dá para gastar sem passar do teto. */
    fun restam(teto: Double): Double = cent(teto - saiu - falta)
}
/** O que já saiu + o fixo que falta + o variável sorteado de dias passados iguais da semana. */
fun fechamento(m: Mesa, n: Int = 1200, semente: Int = 7): Fechamento {
    val mes = m.hoje.take(7); val nd = diasDoMes(mes); val h = m.hoje.takeLast(2).toInt()
    fun dow(d: String) = java.time.LocalDate.parse(d).dow
    fun dia(d: Int) = "$mes-%02d".format(d)
    val porDia = HashMap<String, Double>(); for (x in m.gastos) if (x.nat == Natureza.VARIA) porDia.merge(x.dia, x.valor, Double::plus)
    val grupos = List(7) { ArrayList<Double>() }; var d = m.inicio; while (d < m.hoje) { grupos[dow(d)].add(porDia[d] ?: 0.0); d = somaDias(d, 1) }
    val todos = grupos.flatten().ifEmpty { listOf(0.0) } // história de menos de uma semana: qualquer dia serve
    val fix = DoubleArray(nd + 1); for (f in m.fixos) if (!f.anual && f.ativo(mes)) fix[min(f.dia, nd)] += f.valor
    val feito = DoubleArray(h + 1); feito[0] = cent(m.fixos.filter { it.anual && it.ativo(mes) }.sumOf { it.porMes }); for (i in 1..h) feito[i] = cent(feito[i - 1] + fix[i] + (porDia[dia(i)] ?: 0.0))
    val r = Sorteio(semente); val cam = List(nd - h) { DoubleArray(n) }; val gs = (h + 1..nd).map { grupos[dow(dia(it))].ifEmpty { todos } }
    for (i in 0 until n) { var v = feito[h]; for (k in cam.indices) { v += fix[h + 1 + k] + gs[k][floor(r.proximo() * gs[k].size).toInt()]; cam[k][i] = v } }
    val faixa = listOf(DiaPrevisto(h, feito[h], feito[h], feito[h])) + cam.mapIndexed { i, c -> c.sort(); DiaPrevisto(h + 1 + i, quantil(c, .1), quantil(c, .5), quantil(c, .9)) }
    var falta = 0.0; for (i in h + 1..nd) falta += fix[i]
    return Fechamento(mes, nd, h, feito, faixa, cent(falta), cam.lastOrNull())
}

class Mudou(val cat: String, val delta: Double, val por: String)
/** O que mudou do mês a para o mês b, do maior efeito para o menor, com o motivo contável. */
fun oQueMudou(m: Mesa, c: Custo, a: String, b: String): List<Mudou> {
    val x = c.porMes(a); val y = c.porMes(b); fun r(v: Double) = Math.round(v)
    fun vezes(mes: String, cat: String) = m.gastos.filter { it.dia.take(7) == mes && it.nat == Natureza.VARIA && grupoDeCusto(it.cat) == cat }
    return (x.cat.keys + y.cat.keys).map { cat ->
        val d = cent((y.cat[cat]?.total ?: 0.0) - (x.cat[cat]?.total ?: 0.0)); val df = (y.cat[cat]?.fixo ?: 0.0) - (x.cat[cat]?.fixo ?: 0.0); val na = vezes(a, cat).size; val nb = vezes(b, cat).size
        val por = if (abs(df) > abs(d) / 2) {
            val f = m.fixos.filter { it.cat == cat }.maxByOrNull { abs(it.noMes(b) - it.noMes(a)) }
            when { f == null -> ""; !f.ativo(b) -> "${f.nome} saiu"; !f.ativo(a) -> "${f.nome} entrou"; else -> "${f.nome} de ${r(f.noMes(a))} para ${r(f.noMes(b))}" }
        } else if (nb != na) "$nb ${if (nb == 1) "vez" else "vezes"}, antes ${if (na == 1) "uma" else na}"
        else vezes(b, cat).maxByOrNull { it.valor }?.let { "${it.desc}, ${r(it.valor)}" }.orEmpty()
        Mudou(cat, d, por)
    }.filter { abs(it.delta) >= .01 }.sortedByDescending { abs(it.delta) }
}

/** Um jeito de caber, tirado da história dele. para = valor novo de cada categoria. id: vr, mes, corridas ou assinaturas. */
class Alavanca(val id: String, val para: Map<String, Double>, val poupa: Double, val mes: String = "", val quais: List<String> = emptyList())
private val CORRIDA = Regex("corrida|(?<![A-Za-z0-9_])uber|99 ?(app|pop|taxi|t[aá]xi)|cabify|indrive", RegexOption.IGNORE_CASE)
fun fazerCaber(m: Mesa, c: Custo, teto: Double): List<Alavanca> {
    class A(val id: String, val para: Map<String, Double>, val mes: String = "", val quais: List<String> = emptyList()); val r = ArrayList<A>()
    if ((c.categoria(CAT_COMIDA)?.total ?: 0.0) > 1) r += A("vr", mapOf(CAT_COMIDA to 0.0))
    c.hist.filter { it.total <= teto }.sortedBy { it.total }.lastOrNull()?.let { h -> // o mês mais caro que coube
        val para = LinkedHashMap<String, Double>(); for (k in c.categorias) { val v = cent(min(k.total, h.cat[k.nome]?.total ?: k.total)); if (v < k.total) para[k.nome] = v }; r += A("mes", para, mes = h.mes!!) }
    val corridas = mediana(c.hist.map { h -> cent(m.gastos.filter { it.dia.take(7) == h.mes && it.nat == Natureza.VARIA && it.cat == "Transporte" && CORRIDA.containsMatchIn(it.desc) }.sumOf { it.valor }) }); val t = c.categoria("Transporte")
    if (t != null && corridas > 1) r += A("corridas", mapOf("Transporte" to cent(t.total - corridas / 2)))
    val s = c.categoria("Assinaturas"); val duas = m.fixos.filter { it.cat == "Assinaturas" && it.ate.isEmpty() && !it.anual }.sortedBy { it.valor }.filter { it.valor > 20 && it.valor < 60 }.takeLast(2)
    if (s != null && duas.isNotEmpty()) r += A("assinaturas", mapOf("Assinaturas" to cent(s.total - duas.sumOf { it.valor })), quais = duas.map { it.nome })
    return r.map { a -> Alavanca(a.id, a.para, cent(a.para.entries.sumOf { (k, v) -> c.categoria(k)!!.total - v }), a.mes, a.quais) }
}

/* ---------- o que a coluna mostra ---------- */
/** Um pedaço da coluna: cheio (fixo, ou o que já saiu) e claro (o que varia, ou o que falta). */
class Pedaco(val cat: String, val cheio: Double, val claro: Double, val menor: Double = 0.0, val maior: Double = 0.0) { val total get() = cheio + claro }
/** mes = null: o mês típico. saiu = é o mês de hoje, então cheio é o que já saiu e claro o que ainda vem. */
class Coluna(val mes: String?, val pedacos: List<Pedaco>, val total: Double, val eventual: Double, val renda: Double, val teto: Double, val saiu: Boolean, val parcial: Boolean) {
    val sobra get() = renda - total - eventual; val passa get() = total - teto; val escala get() = max(renda, total + eventual)
}
fun coluna(m: Mesa, c: Custo, f: Fechamento, teto: Double, mes: String?): Coluna {
    if (mes == null) return Coluna(null, c.categorias.map { Pedaco(it.nome, it.fixo, it.vari, it.menor, it.maior) }, c.total, c.eventual, m.renda, teto, false, false)
    val p = c.porMes(mes)
    if (mes == f.mes) {
        val r = f.meio - f.saiu - f.falta; val peso = c.categorias.sumOf { it.vari }
        return Coluna(mes, c.categorias.map { k -> val fx = m.fixos.filter { it.cat == k.nome && it.ativo(mes) }
            val ja = fx.filter { !it.anual && it.dia <= f.hoje }.sumOf { it.valor } + fx.filter { it.anual }.sumOf { it.porMes } + (p.cat[k.nome]?.vari ?: 0.0)
            Pedaco(k.nome, ja, fx.filter { !it.anual && it.dia > f.hoje }.sumOf { it.valor } + if (peso > 0) r * k.vari / peso else 0.0) }, f.meio, p.eventual, m.renda, teto, true, false)
    }
    val nomes = (ORDEM_CUSTO + (p.cat.keys + c.categorias.map { it.nome })).distinct().filter { n -> (p.cat[n]?.total ?: 0.0) != 0.0 || c.categorias.any { it.nome == n } }
    return Coluna(mes, nomes.map { Pedaco(it, p.cat[it]?.fixo ?: 0.0, p.cat[it]?.vari ?: 0.0) }, p.total, p.eventual, m.renda, teto, false, mes == c.parcial?.mes)
}
/** O que já saiu de uma categoria no mês; no mês de hoje, só até hoje. Mercado e Restaurantes também podem vir sozinhos. */
fun saiuDe(m: Mesa, c: Custo, f: Fechamento, cat: String, mes: String): Double {
    if (ehComida(cat)) return cent(m.gastos.filter { it.nat == Natureza.VARIA && it.cat == cat && it.dia.take(7) == mes }.sumOf { it.valor })
    val p = c.porMes(mes).cat[cat] ?: return 0.0
    return if (mes != f.mes) p.total else cent(p.vari + m.fixos.filter { it.cat == cat && it.ativo(mes) && (it.anual || it.dia <= f.hoje) }.sumOf { it.porMes })
}
