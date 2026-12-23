package app.minhavida.nucleo

/*
 * AjusteFsrs do FSRS-5 às suas respostas: tradução de src/shared/fsrs-opt.ts (perda, gradiente exato e Adam em 200 passos).
 * É conta pesada: rode em Dispatchers.Default.
 */
private val WLO = doubleArrayOf(0.01, 0.01, 0.01, 0.01, 1.0, 0.001, 0.001, 0.001, 0.0, 0.0, 0.001, 0.001, 0.001, 0.001, 0.0, 0.0, 1.0, 0.0, 0.0)
private val WHI = doubleArrayOf(100.0, 100.0, 100.0, 100.0, 10.0, 4.0, 4.0, 0.75, 4.5, 0.8, 3.5, 5.0, 0.25, 0.9, 4.0, 1.0, 6.0, 2.0, 2.0)
private val WSD = doubleArrayOf(6.43, 9.66, 17.58, 27.85, 0.57, 0.28, 0.6, 0.12, 0.39, 0.18, 0.33, 0.3, 0.09, 0.16, 0.57, 0.25, 1.03, 0.31, 0.32)
private fun ln(x: Double) = StrictMath.log(x)

/** Sequências em vetores: g nota, t dias desde a anterior, ini onde cada sequência começa; ns sequências, m revisões que contam. */
class HistoricoFsrs(val g: IntArray, val t: DoubleArray, val ini: IntArray, val ns: Int, val m: Int)
class AvaliacaoFsrs(val perda: Double, val erro: Double, val n: Int)
class GradienteFsrs(val perda: Double, val g: DoubleArray)

internal fun perda(w: DoubleArray, p: HistoricoFsrs, cada: ((r: Double, lembrou: Int) -> Unit)? = null): Double {
    val d4 = w[7] * fD0(4, w); val e8 = exp(w[8]); var soma = 0.0; var m = 0
    for (i in 0 until p.ns) {
        val a = p.ini[i]; val b = p.ini[i + 1]; var g = p.g[a]
        var s = minOf(36500.0, maxOf(0.1, w[g - 1])); var d = fCl(fD0(g, w))
        for (k in a + 1 until b) {
            g = p.g[k]; val el = p.t[k]
            if (el < 1) s *= exp(w[17] * (g - 3 + w[18]))
            else {
                val r = pot(1 + (FFAC * el) / s, FDEC); val rc = if (r < 1e-4) 1e-4 else if (r > 0.9999) 0.9999 else r
                soma -= if (g > 1) ln(rc) else ln(1 - rc)
                m++; cada?.invoke(r, if (g > 1) 1 else 0)
                s = if (g == 1) minOf(s, w[11] * pot(d, -w[12]) * (pot(s + 1, w[13]) - 1) * exp(w[14] * (1 - r)))
                else s * (e8 * (11 - d) * pot(s, -w[9]) * (exp(w[10] * (1 - r)) - 1) * (if (g == 2) w[15] else 1.0) * (if (g == 4) w[16] else 1.0) + 1)
            }
            d = fCl(d4 + (1 - w[7]) * (d - (w[6] * (g - 3) * (10 - d)) / 9))
            s = minOf(36500.0, maxOf(0.05, s))
        }
    }
    return if (m > 0) soma / m else 0.0
}

/** A mesma perda com a derivada exata de cada peso, voltando pela sequência de cada card. */
fun gradiente(w: DoubleArray, p: HistoricoFsrs): GradienteFsrs {
    val gw = DoubleArray(19); val e8 = exp(w[8]); val e5 = exp(3 * w[5]); val d4 = w[7] * (w[4] - e5 + 1)
    var mx = 1; for (i in 0 until p.ns) mx = maxOf(mx, p.ini[i + 1] - p.ini[i])
    val ss = DoubleArray(mx); val dd = DoubleArray(mx); val rr = DoubleArray(mx); val qq = DoubleArray(mx); val ff = IntArray(mx)
    var soma = 0.0; var m = 0
    for (i in 0 until p.ns) {
        val a = p.ini[i]; val n = p.ini[i + 1] - a; val g0 = p.g[a]; val w0 = w[g0 - 1]
        var s = minOf(36500.0, maxOf(0.1, w0)); val u0 = w[4] - exp(w[5] * (g0 - 1)) + 1; var d = fCl(u0)
        for (j in 1 until n) {
            val g = p.g[a + j]; val el = p.t[a + j]; ss[j] = s; dd[j] = d
            var fl: Int; val sn: Double
            if (el < 1) { fl = 1; sn = s * exp(w[17] * (g - 3 + w[18])) }
            else {
                fl = 2
                val r = pot(1 + (FFAC * el) / s, FDEC); val rc = if (r < 1e-4) 1e-4 else if (r > 0.9999) 0.9999 else r
                rr[j] = r; soma -= if (g > 1) ln(rc) else ln(1 - rc); m++
                if (g == 1) {
                    val sf = w[11] * pot(d, -w[12]) * (pot(s + 1, w[13]) - 1) * exp(w[14] * (1 - r)); qq[j] = sf
                    if (sf < s) sn = sf else { sn = s; fl = fl or 16 }
                } else {
                    val q = e8 * (11 - d) * pot(s, -w[9]) * (exp(w[10] * (1 - r)) - 1) * (if (g == 2) w[15] else if (g == 4) w[16] else 1.0)
                    qq[j] = q; sn = s * (q + 1)
                }
            }
            val u = d4 + (1 - w[7]) * (d - (w[6] * (g - 3) * (10 - d)) / 9)
            if (u < 1 || u > 10) fl = fl or 8
            d = fCl(u)
            if (sn < 0.05 || sn > 36500) fl = fl or 4
            s = minOf(36500.0, maxOf(0.05, sn)); ff[j] = fl
        }
        var sb = 0.0; var db = 0.0
        for (j in n - 1 downTo 1) {
            val g = p.g[a + j]; val el = p.t[a + j]; val fl = ff[j]; val sp = ss[j]; val dp = dd[j]
            val s1 = if (fl and 4 != 0) 0.0 else sb; val u = if (fl and 8 != 0) 0.0 else db
            gw[7] += u * ((w[4] - e5 + 1) - (dp - (w[6] * (g - 3) * (10 - dp)) / 9))
            gw[6] += u * (1 - w[7]) * (-(g - 3) * (10 - dp) / 9)
            gw[4] += u * w[7]
            gw[5] += u * w[7] * (-3 * e5)
            var si: Double; var di = u * ((1 - w[7]) * (1 + (w[6] * (g - 3)) / 9))
            if (fl and 1 != 0) {
                val e = exp(w[17] * (g - 3 + w[18])); si = s1 * e
                gw[17] += s1 * sp * e * (g - 3 + w[18]); gw[18] += s1 * sp * e * w[17]
            } else {
                val r = rr[j]; var rb = if (r < 1e-4 || r > 0.9999) 0.0 else if (g > 1) -1 / r else 1 / (1 - r)
                val base = 1 + (FFAC * el) / sp; val drds = FDEC * pot(base, FDEC - 1) * (-FFAC * el / (sp * sp))
                if (g == 1) {
                    if (fl and 16 != 0) si = s1
                    else {
                        val sf = qq[j]; val aa = pot(dp, -w[12]); val c = exp(w[14] * (1 - r)); val p13 = pot(sp + 1, w[13])
                        gw[11] += s1 * aa * (p13 - 1) * c
                        gw[12] += s1 * sf * (-ln(dp))
                        gw[13] += s1 * w[11] * aa * c * p13 * ln(sp + 1)
                        gw[14] += s1 * sf * (1 - r)
                        di += s1 * sf * (-w[12] / dp)
                        si = s1 * w[11] * aa * c * w[13] * pot(sp + 1, w[13] - 1)
                        rb += s1 * sf * (-w[14])
                    }
                } else {
                    val q = qq[j]; val hg = if (g == 2) w[15] else if (g == 4) w[16] else 1.0
                    val e10 = exp(w[10] * (1 - r)); val k1 = e8 * (11 - dp) * pot(sp, -w[9]); val k0 = k1 * hg
                    gw[8] += s1 * sp * q
                    gw[9] += s1 * sp * q * (-ln(sp))
                    gw[10] += s1 * sp * k0 * e10 * (1 - r)
                    if (g == 2) gw[15] += s1 * sp * k1 * (e10 - 1) else if (g == 4) gw[16] += s1 * sp * k1 * (e10 - 1)
                    di += s1 * sp * (-q / (11 - dp))
                    si = s1 * (q + 1 - w[9] * q)
                    rb += s1 * sp * k0 * e10 * (-w[10])
                }
                si += rb * drds
            }
            sb = si; db = di
        }
        if (w0 >= 0.1 && w0 <= 36500) gw[g0 - 1] += sb
        if (u0 >= 1 && u0 <= 10) { gw[4] += db; gw[5] += db * (-(g0 - 1) * exp(w[5] * (g0 - 1))) }
    }
    if (m > 0) for (i in 0 until 19) gw[i] /= m.toDouble()
    return GradienteFsrs(if (m > 0) soma / m else 0.0, gw)
}

/** Erro de previsão: agrupa as previsões em faixas e compara com o quanto você acertou de fato. */
fun avaliar(w: DoubleArray, p: HistoricoFsrs): AvaliacaoFsrs {
    val soma = DoubleArray(20); val certo = DoubleArray(20); val c = IntArray(20)
    val l = perda(w, p) { r, y -> val b = minOf(19, Math.floor(r * 20).toInt()); soma[b] += r; certo[b] += y.toDouble(); c[b]++ }
    var se = 0.0; var n = 0
    for (i in 0 until 20) if (c[i] > 0) { val x = (soma[i] - certo[i]) / c[i]; se += c[i] * (x * x); n += c[i] }
    return AvaliacaoFsrs(l, if (n > 0) Math.sqrt(se / n) else 0.0, n)
}

/** Os 19 pesos ajustados, com 4 casas. andamento recebe de 0 a 1. */
fun ajustar(p: HistoricoFsrs, andamento: ((Float) -> Unit)? = null): DoubleArray {
    val k = 19; val n = maxOf(1, p.m); val total = 200; val z = DoubleArray(k); val mo = DoubleArray(k); val v = DoubleArray(k)
    val zlo = DoubleArray(k) { (WLO[it] - FSRS_PADRAO[it]) / WSD[it] }; val zhi = DoubleArray(k) { (WHI[it] - FSRS_PADRAO[it]) / WSD[it] }
    fun pesos() = DoubleArray(k) { minOf(WHI[it], maxOf(WLO[it], FSRS_PADRAO[it] + z[it] * WSD[it])) }
    for (t in 1..total) {
        val r = gradiente(pesos(), p)
        val lr = 0.08 * (0.08 + 0.92 * 0.5 * (1 + StrictMath.cos((Math.PI * t) / total)))
        for (i in 0 until k) {
            val g = r.g[i] * WSD[i] + (2 * z[i]) / n
            mo[i] = 0.9 * mo[i] + 0.1 * g
            v[i] = 0.999 * v[i] + 0.001 * g * g
            z[i] -= (lr * (mo[i] / (1 - pot(0.9, t.toDouble())))) / (Math.sqrt(v[i] / (1 - pot(0.999, t.toDouble()))) + 1e-8)
            z[i] = minOf(zhi[i], maxOf(zlo[i], z[i]))
        }
        andamento?.invoke(t / total.toFloat())
    }
    return pesos().let { w -> DoubleArray(k) { Math.round(w[it] * 1e4) / 1e4 } }
}

/** Separa as sequências em treino (4 de cada 5) e teste. */
fun separar(p: HistoricoFsrs): Pair<HistoricoFsrs, HistoricoFsrs> {
    fun pegar(teste: Boolean): HistoricoFsrs {
        val idx = (0 until p.ns).filter { (it % 5 == 4) == teste }; val n = idx.sumOf { p.ini[it + 1] - p.ini[it] }
        val g = IntArray(n); val t = DoubleArray(n); val ini = IntArray(idx.size + 1); var k = 0; var m = 0
        idx.forEachIndexed { j, i -> ini[j] = k; for (x in p.ini[i] until p.ini[i + 1]) { g[k] = p.g[x]; t[k] = p.t[x]; if (x > p.ini[i] && p.t[x] >= 1) m++; k++ } }
        ini[idx.size] = k
        return HistoricoFsrs(g, t, ini, idx.size, m)
    }
    return pegar(false) to pegar(true)
}

/** O resultado de um ajuste: null quando os pesos padrão já preveem melhor. */
class AjusteFsrs(val w: DoubleArray, val antes: Double, val depois: Double, val n: Int)
fun ajustarHistorico(p: HistoricoFsrs, andamento: ((Float) -> Unit)? = null): AjusteFsrs? {
    val (tr, te) = separar(p); val guarda = te.m >= 60 // com revisões suficientes, compara nas que ficaram de fora do treino
    val w = ajustar(if (guarda) tr else p, andamento); val prova = if (guarda) te else p
    val e0 = avaliar(FSRS_PADRAO, prova); val e1 = avaliar(w, prova)
    return if (e1.perda < e0.perda - 1e-4) AjusteFsrs(w, e0.erro, e1.erro, p.m) else null
}
