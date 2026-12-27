package app.minhavida.nucleo

import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/*
 * A sobra vira quanto. Mês a mês, em dinheiro da época; o valor de hoje divide pelos preços do próprio caminho. Cada aporte é um lote, com a idade
 * e o IR dele, e sobe com a inflação. O líquido é linear no aporte: guarda-se o de R$ 1 por mês e o do que já existe, então mexer no aporte
 * só soma. Mexer no juro refaz os caminhos: faça fora da tela. Tradução de motor.js; a faixa mede juro, inflação e sobra, nada mais.
 */
private const val CAMINHOS = 200
const val PROJECAO_MESES = 420
const val PROJECAO_PASSO = 3
private const val MES = 30.4375
/** IR do lote pela idade em meses cheios, até dois anos. */
private val IDADE = DoubleArray(24) { if (it < 6) .225 else if (it < 12) .2 else .175 }

private class Choques { // os mesmos sorteios sempre: a faixa se mexe com a escolha, não com o acaso
    val juro = DoubleArray(CAMINHOS * PROJECAO_MESES); val preco = DoubleArray(CAMINHOS * PROJECAO_MESES); val sobra = DoubleArray(CAMINHOS * PROJECAO_MESES)
    init {
        val r = Sorteio(20270112)
        fun g() = sqrt(-2 * ln(1 - r.proximo())) * cos(2 * PI * r.proximo())
        val f = .98; val e = sqrt(1 - f * f)
        for (i in 0 until CAMINHOS step 2) { var a = 0.0; var b = 0.0
            for (m in 0 until PROJECAO_MESES) { a = f * a + e * g(); b = f * b + e * g(); val z = g(); val k = i * PROJECAO_MESES + m; val k2 = k + PROJECAO_MESES // pares opostos: a mediana fica no caminho do meio
                juro[k] = a; juro[k2] = -a; preco[k] = b; preco[k2] = -b; sobra[k] = z; sobra[k2] = -z } }
    }
}
private val CHOQUES by lazy { Choques() }

/** Juro acima da inflação que o mercado projeta para o longo prazo; hoje = o de agora, parado. */
fun juroReal(t: Taxas, hoje: LocalDate, doMercado: Boolean = true): Double {
    if (!doMercado) return (1 + t.cdi / 100) / (1 + t.ipca / 100) - 1
    val p = Previsao(t, true, hoje); val y = LocalDate.of(2060, 6, 15); return (1 + p.cdiEm(y) / 100) / (1 + p.ipcaEm(y) / 100) - 1
}

/** Um trimestre da faixa: metade dos caminhos entre p25 e p75, oito em dez entre p10 e p90. */
class FaixaFutura(val mes: Double, val p10: Double, val p25: Double, val p50: Double, val p75: Double, val p90: Double)
class Chegada(/** em meses; null = não chega em 35 anos */ val cedo: Double?, val meio: Double?, val tarde: Double?)
class DetalheFuturo(val liquido: Double, val bruto: Double) { val ir get() = bruto - liquido }

/**
 * juro = juro real ao ano, em fração; null = o que o mercado espera. sobraOscila = Custo.oscilacao. Para o dedo na régua do juro, use caminhos = 60 e
 * ate = o prazo em meses; ao soltar, o padrão. risco = false dá só o caminho do meio.
 */
class Projecao(t: Taxas, inv: List<Investimento>, hoje: LocalDate, juro: Double? = null, private val sobraOscila: Double = 0.0, ate: Int = PROJECAO_MESES, caminhos: Int = CAMINHOS, risco: Boolean = true, juroOscila: Double = .025, precoOscila: Double = .01) {
    private val doMercado = juroReal(t, hoje); val juro = juro ?: doMercado
    private val n = if (risco) min(caminhos, CAMINHOS) else 1; private val fim = min(PROJECAO_MESES, ceil(ate / PROJECAO_PASSO.toDouble()).toInt() * PROJECAO_PASSO); private val np = fim / PROJECAO_PASSO + 1
    private val u = DoubleArray(n * np); private val w = DoubleArray(n * np); private val e = DoubleArray(n * np); private val ip = DoubleArray(n * np); private val ub = DoubleArray(n * np); private val eb = DoubleArray(n * np)

    init {
        val c = CHOQUES; val dj = this.juro - doMercado; val pv = Previsao(t, true, hoje); val ni = inv.size
        fun dia(m: Int) = hoje.plusDays(Math.round((m + .5) * MES))
        val ipca0 = DoubleArray(fim) { pv.ipcaEm(dia(it)) / 100 }; val real0 = DoubleArray(fim) { (1 + pv.cdiEm(dia(it)) / 100) / (1 + ipca0[it]) - 1 }
        val venc = IntArray(ni) { i -> inv[i].venc?.let { max(0, Math.round(java.time.temporal.ChronoUnit.DAYS.between(hoje, it) / MES).toInt()) } ?: (PROJECAO_MESES + 1) }
        val tipo = IntArray(ni) { val x = inv[it]; if (x.idx == "IPCA") 2 else if (x.noCdi || x.fixa == null) 1 else 3 }; val pct = DoubleArray(ni) { (inv[it].pct ?: 100.0) / 100 }; val lf = DoubleArray(ni) { ln1p((inv[it].fixa ?: 0.0) / 100) }
        val lote = DoubleArray(PROJECAO_MESES); val g = DoubleArray(PROJECAO_MESES + 1); val b = DoubleArray(ni); val ap = DoubleArray(ni); val id = DoubleArray(ni)
        for (k in 0 until n) {
            var preco = 1.0; var s = 0.0; var apl = 0.0; var sw = 0.0; g[0] = 1.0
            for (i in 0 until ni) { b[i] = inv[i].brutoHoje; ap[i] = inv[i].aplicado ?: inv[i].valor; id[i] = inv[i].compra?.let { java.time.temporal.ChronoUnit.DAYS.between(it, hoje).toDouble() } ?: 721.0 }
            fun grava(m: Int) {
                val q = k * np + m / PROJECAO_PASSO; val gm = g[m]; val bruto = gm * s; var imp = .15 * max(0.0, bruto - apl)
                for (z in max(0, m - 24) until m) imp += (IDADE[m - z - 1] - .15) * max(0.0, lote[z] * (gm / g[z] - 1))
                u[q] = bruto - imp; ub[q] = bruto; w[q] = gm * sw; ip[q] = preco
                var l = 0.0; var t0 = 0.0; for (i in 0 until ni) { l += b[i] - (if (inv[i].isento) 0.0 else ir(id[i]) * max(0.0, b[i] - ap[i])); t0 += b[i] }; e[q] = l; eb[q] = t0
            }
            grava(0)
            for (m in 0 until fim) {
                val z = k * PROJECAO_MESES + m; val inf = max(-.02, ipca0[m] + if (risco) precoOscila * c.preco[z] else 0.0); val real = real0[m] + dj + if (risco) juroOscila * c.juro[z] else 0.0
                val lp = ln1p(inf); val lc = max(0.0, ln1p(real) + lp); val gc = exp(lc / 12)
                lote[m] = preco; s += preco / g[m]; apl += preco; if (risco) sw += c.sobra[z] * preco / g[m] // o aporte entra no começo do mês, em dinheiro da época
                g[m + 1] = g[m] * gc
                for (i in 0 until ni) {
                    b[i] *= if (m >= venc[i]) gc else if (tipo[i] == 1) (if (pct[i] == 1.0) gc else exp(lc * pct[i] / 12)) else if (tipo[i] == 2) exp((lp + lf[i]) / 12) else exp(lf[i] / 12); id[i] += MES
                    if (m + 1 == venc[i]) { b[i] -= if (inv[i].isento) 0.0 else ir(id[i]) * max(0.0, b[i] - ap[i]); ap[i] = b[i]; id[i] = 0.0 } // venceu: paga o IR e continua no CDI
                }
                preco *= exp(lp / 12); if ((m + 1) % PROJECAO_PASSO == 0) grava(m + 1)
            }
        }
    }
    private fun ir(d: Double) = if (d <= 180) .225 else if (d <= 360) .2 else if (d <= 720) .175 else .15
    private val guarda = object : LinkedHashMap<String, Array<FaixaFutura?>>(16, .75f, true) { override fun removeEldestEntry(m: MutableMap.MutableEntry<String, Array<FaixaFutura?>>?) = size > 12 }
    private fun oscila(aporte: Double) = min(sobraOscila, 1.2 * aporte)

    /** O trimestre k. hoje = em dinheiro de hoje. */
    private fun quantis(aporte: Double, emHoje: Boolean, k: Int): FaixaFutura = synchronized(guarda) {
        val ap = Math.round(aporte).toDouble(); val g = guarda.getOrPut("$ap$emHoje") { arrayOfNulls(np) }; g[k]?.let { return it }
        val s = oscila(ap); val v = DoubleArray(n) { c -> val i = c * np + k; max(0.0, ap * u[i] + s * w[i] + e[i]) / if (emHoje) ip[i] else 1.0 }; v.sort()
        FaixaFutura((k * PROJECAO_PASSO).toDouble(), quantil(v, .1), quantil(v, .25), quantil(v, .5), quantil(v, .75), quantil(v, .9)).also { g[k] = it }
    }
    /** A faixa em qualquer mês. */
    fun em(aporte: Double, mes: Double, emHoje: Boolean = true): FaixaFutura {
        val k = min(np - 1.0, max(0.0, mes / PROJECAO_PASSO)); val i = floor(k).toInt(); val t = k - i; val a = quantis(aporte, emHoje, i); if (t < 1e-9 || i + 1 >= np) return a
        val b = quantis(aporte, emHoje, i + 1)
        fun x(p: Double, q: Double) = p + (q - p) * t
        return FaixaFutura(x(a.mes, b.mes), x(a.p10, b.p10), x(a.p25, b.p25), x(a.p50, b.p50), x(a.p75, b.p75), x(a.p90, b.p90))
    }
    /** Pontos para desenhar até o mês: uns 40 no máximo, o resto não se vê. */
    fun traco(aporte: Double, mes: Double, emHoje: Boolean = true): List<FaixaFutura> {
        val q = min(np - 1, floor((mes - .01) / PROJECAO_PASSO).toInt()); val p = max(1, Math.round(q / 40.0).toInt()); val u = em(aporte, mes, emHoje)
        return (0..q step p).map { quantis(aporte, emHoje, it) } + FaixaFutura(mes, u.p10, u.p25, u.p50, u.p75, u.p90)
    }
    /** Em quantos meses se chega ao valor. */
    fun chegada(aporte: Double, alvo: Double, emHoje: Boolean = true): Chegada {
        val s = oscila(aporte); val t = DoubleArray(n) { c -> var a = -1.0; var r = Double.POSITIVE_INFINITY
            for (k in 0 until np) { val i = c * np + k; val v = (aporte * u[i] + s * w[i] + e[i]) / if (emHoje) ip[i] else 1.0; if (v >= alvo) { r = if (k > 0) (k - 1 + (alvo - a) / (v - a)) * PROJECAO_PASSO else 0.0; break }; a = v }; r }
        t.sort()
        fun f(p: Double) = t[Math.round((n - 1) * p).toInt()].takeIf { it.isFinite() }
        return Chegada(f(.1), f(.5), f(.9))
    }
    /** Imposto e bruto na média dos caminhos, para a linha de detalhe. */
    fun detalhe(aporte: Double, mes: Int, emHoje: Boolean = true): DetalheFuturo {
        val k = min(np - 1, Math.round(mes / PROJECAO_PASSO.toDouble()).toInt()); var l = 0.0; var b = 0.0
        for (c in 0 until n) { val i = c * np + k; val d = if (emHoje) ip[i] else 1.0; l += (aporte * u[i] + e[i]) / d; b += (aporte * ub[i] + eb[i]) / d }; return DetalheFuturo(l / n, b / n)
    }
    /** Quanto a mais em 10 anos por guardar tanto a mais por mês: de hoje, líquido. */
    fun emDezAnos(aMais: Double): Double { val k = min(np - 1, 120 / PROJECAO_PASSO); return aMais * mediana(List(n) { val i = it * np + k; u[i] / ip[i] }) }
}
