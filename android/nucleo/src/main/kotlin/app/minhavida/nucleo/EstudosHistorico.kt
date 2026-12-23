package app.minhavida.nucleo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.time.ZoneId

/*
 * O histórico de cada resposta (módulo hist), como em estudos-historico.js. Um item por card: {id: "nota.o", h: ["tttttt3", ...]}:
 * seis letras com os segundos desde 2024 em base 36 e a nota (1 a 4; 0 = recomeçou do zero). p: 1 = já tinha revisões antes de o
 * histórico existir. O item "_w" guarda os pesos ajustados.
 */
private const val H0 = 1_704_067_200L
fun gravarHora(ts: Long, g: Int): String = maxOf(0L, Math.floorDiv(ts, 1000L) - H0).toString(36).padStart(6, '0') + g
fun horaDaResposta(e: String): Long = (e.take(6).toLong(36) + H0) * 1000
private fun valida(e: String) = e.length == 7 && e.take(6).toLongOrNull(36) != null

/** As respostas válidas de um item, em ordem de tempo. */
fun respostasDe(it: JsonObject): List<String> = it["h"].lista().orEmpty().mapNotNull { e -> (e as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.filter(::valida).sorted()

/** Acrescenta uma resposta ao item do card (ou cria o item). */
fun comResposta(item: JsonObject?, id: String, reps: Int, g: Int, ts: Long): JsonObject {
    val it = item ?: objeto("id" to id, "h" to JsonArray(emptyList()), "p" to if (reps > 0) 1 else null)
    return it.com("h" to JsonArray(it["h"].lista().orEmpty() + JsonPrimitive(gravarHora(ts, g))))
}

/** Os pesos em uso: os ajustados às suas respostas, se houver. */
fun pesosDe(hist: List<JsonObject>): DoubleArray = ajusteDe(hist)?.let { x -> x["w"].lista()!!.map { (it as? JsonPrimitive)?.content?.toDoubleOrNull() ?: Double.NaN }.toDoubleArray().takeIf { w -> w.all { it.isFinite() } } } ?: FSRS_PADRAO
fun ajusteDe(hist: List<JsonObject>): JsonObject? = hist.find { it.id == "_w" }?.takeIf { it["w"].lista()?.size == 19 }

/** Trechos de um card: cada um começa num card novo. completo = false quando faltam as revisões do começo. */
internal class Trajeto(val completo: Boolean, val r: ArrayList<Pair<Int, Long>> = ArrayList())
internal fun trajetos(it: JsonObject): List<Trajeto> {
    val out = ArrayList<Trajeto>(); var cur = Trajeto(!it.sim("p"))
    for (e in respostasDe(it)) {
        val g = e[6] - '0'
        if (g == 0) { if (cur.r.isNotEmpty()) out += cur; cur = Trajeto(true) } else if (g in 1..4) cur.r += g to horaDaResposta(e)
    }
    if (cur.r.isNotEmpty()) out += cur
    return out
}

fun <T> embaralharCom(a: MutableList<T>, acaso: () -> Double): MutableList<T> {
    for (i in a.lastIndex downTo 1) { val j = Math.floor(acaso() * (i + 1)).toInt(); val x = a[i]; a[i] = a[j]; a[j] = x }
    return a
}

/** Junta as sequências completas num formato compacto: nota e dias desde a resposta anterior (0 = mesmo dia de estudo). */
fun juntarHistorico(hist: List<JsonObject>, limite: Int? = null, zona: ZoneId = ZoneId.systemDefault(), acaso: () -> Double = Math::random): HistoricoFsrs {
    var seqs: MutableList<List<IntArray>> = ArrayList()
    for (it in hist) {
        if (it.id.isEmpty() || it.id[0] == '_') continue
        for (t in trajetos(it)) if (t.completo && t.r.size > 1) {
            var antes: LocalDate? = null
            seqs += t.r.map { (g, ts) -> val d = diaEstudo(ts, zona); intArrayOf(g, antes?.let { a -> entreDias(a, d) } ?: 0).also { antes = d } }
        }
    }
    fun conta(r: List<IntArray>): Int { var s = 0; for (i in 1 until r.size) if (r[i][1] >= 1) s++; return s }
    var m = seqs.sumOf(::conta)
    if (limite != null && m > limite) {
        embaralharCom(seqs, acaso); var k = 0; var i = 0
        while (i < seqs.size && k < limite) k += conta(seqs[i++])
        seqs = seqs.subList(0, i); m = k
    }
    val n = seqs.sumOf { it.size }; val g = IntArray(n); val t = DoubleArray(n); val ini = IntArray(seqs.size + 1); var k = 0
    seqs.forEachIndexed { i, r -> ini[i] = k; for (x in r) { g[k] = x[0]; t[k] = x[1].toDouble(); k++ } }
    ini[seqs.size] = k
    return HistoricoFsrs(g, t, ini, seqs.size, m)
}

/** Refaz estabilidade e dificuldade dos cards com histórico completo usando os pesos w, sem mexer nas datas. */
fun recalcular(cards: List<JsonObject>, hist: List<JsonObject>, w: DoubleArray, zona: ZoneId = ZoneId.systemDefault()): List<Mudanca> {
    val por = hist.filter { it.id.isNotEmpty() && it.id[0] != '_' }.associateBy { it.id }; val out = ArrayList<Mudanca>()
    for (n in cards) for (c in n.cards) {
        val it = por[n.id + "." + c.int("o")] ?: continue
        if (c.int("st") == 0) continue
        val u = trajetos(it).lastOrNull() ?: continue
        if (!u.completo || u.r.size != c.int("reps")) continue
        var s = 0.0; var d = 0.0; var antes: LocalDate? = null
        for ((g, ts) in u.r) {
            val dia = diaEstudo(ts, zona); val el = antes?.let { a -> entreDias(a, dia) } ?: 0
            if (antes == null) { s = maxOf(.1, w[g - 1]); d = fCl(fD0(g, w)) }
            else if (el < 1) { s = fSs(s, g, w); d = fDn(d, g, w) }
            else { val r = fR(el.toDouble(), s); s = if (g == 1) fSf(d, s, r, w) else fSr(d, s, r, g, w); d = fDn(d, g, w) }
            s = minOf(36500.0, maxOf(.05, s)); antes = dia
        }
        if (s != 0.0 && d != 0.0) out += Mudanca("cards", n.id, c.int("o"), c, c.com("s" to Math.round(s * 1e4) / 1e4, "d" to Math.round(d * 1e4) / 1e4))
    }
    return out
}

/** O histórico divide o limite de tamanho com os outros dados: se crescer demais, sai primeiro o de cards apagados e depois o mais antigo. */
fun podarHistorico(hist: List<JsonObject>, cards: List<JsonObject>, teto: Int = 1_500_000, meta: Int = 1_300_000): List<JsonObject> {
    val tam = hist.map { it.toString().length + 1 }; var j = tam.sum() + 1
    if (j < teto) return hist
    val vivos = cards.mapTo(HashSet()) { it.id }; val fora = HashSet<Int>()
    val ordem = hist.indices.filter { !hist[it].id.startsWith("_") }.sortedWith(compareBy({ if (hist[it].id.substringBefore('.') in vivos) 1 else 0 }, { respostasDe(hist[it]).lastOrNull() ?: "" }))
    for (i in ordem) { if (j < meta) break; fora += i; j -= tam[i] }
    return hist.filterIndexed { i, _ -> i !in fora }
}
