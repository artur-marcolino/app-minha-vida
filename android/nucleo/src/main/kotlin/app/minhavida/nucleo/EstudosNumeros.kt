package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/* As estatísticas de estudo: tradução das contas de sStats (estudos-estatisticas.js). É conta pesada: rode fora da thread da tela. */

val PERIODOS_ESTUDO = listOf("7" to "7 dias", "30" to "30 dias", "90" to "3 meses", "365" to "1 ano", "0" to "Tudo")

/** Uma barra: as partes empilhadas e o que aparece ao tocar. */
class BarraEstudo(val partes: List<Int>, val dica: String) { val total get() = partes.sum() }
class PontoAcertos(val rotulo: String, val v: Double, val n: Int, val certas: Int)
class LinhaBaralho(val id: String, val nome: String, val respostas: Int, val ms: Double, val acertos: Double?, val meta: Double)
class CardDificil(val nota: String, val o: Int, val frente: String, val verso: String, val esquecido: Int, val dificuldade: Int)
class NumerosEstudo(
    val respostas: Int, val acertos: Double?, val acertosRevisao: Double?, val meta: Double, val quadros: List<Pair<String, String>>, val fala: String,
    val unidade: String, val eixo: List<String>, val porTempo: List<BarraEstudo>, val pontos: List<PontoAcertos>, val botoes: List<Int>,
    val intervalos: List<BarraEstudo>, val dificuldade: List<BarraEstudo>, val baralhos: List<LinhaBaralho>, val idade: List<Pair<String, String>>,
    val horas: List<BarraEstudo>?, val melhorHora: String?, val dificeis: List<CardDificil>,
)

fun porcentoEstudo(v: Double?): String = if (v == null) "—" else "${Math.round(v * 100)}%"
fun tempoEstudo(ms: Double): String { val m = Math.round(ms / 6e4); return if (ms < 6e4) "<1 min" else if (m < 60) "$m min" else "${m / 60} h" + if (m % 60 != 0L) " ${m % 60} min" else "" }

private class SomaRevlog { var n = 0; var t = 0.0; val a = IntArray(4); var nw = 0; var rv = 0; var rok = 0; var ry = 0; var ryok = 0; val dias = HashMap<LocalDate, IntArray>() }
private fun somarRevlog(revlog: List<JsonObject>, de: String, ate: String, baralho: String) = SomaRevlog().apply {
    for (e in revlog) {
        val d = e.txt("d"); if (d < de || d >= ate || (baralho.isNotEmpty() && e.txt("k") != baralho)) continue
        val en = e.int("n"); val enw = e.int("nw"); val erv = e.int("rv"); val erok = e.int("rok")
        n += en; t += e.num("t") ?: 0.0; nw += enw; rv += erv; rok += erok; ry += e.int("ry"); ryok += e.int("ryok")
        e["a"].lista()?.forEachIndexed { i, v -> if (i < 4) a[i] += (v as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt() ?: 0 }
        data(d)?.let { x -> dias.getOrPut(x) { IntArray(4) }.let { it[0] += en; it[1] += enw; it[2] += erv; it[3] += erok } }
    }
}

private class FaixaTempo(val a: LocalDate, val b: LocalDate, val rotulo: String, val u: Char)
/** Por dia até um mês, por semana até um ano, por mês depois disso. */
private fun faixas(de: LocalDate, ate: LocalDate, hoje: LocalDate): List<FaixaTempo> {
    val span = entreDias(de, ate) + 1; val out = ArrayList<FaixaTempo>()
    if (span <= 31) { var d = de; while (d <= ate) { out += FaixaTempo(d, d, if (d == ate) "Hoje" else dataComAno(d, hoje), 'd'); d = d.plusDays(1) } }
    else if (span <= 400) { var w = de.minusDays(de.dow.toLong()); while (w <= ate) { val a = maxOf(w, de); out += FaixaTempo(a, minOf(w.plusDays(6), ate), "Semana de " + dataComAno(a, hoje), 'w'); w = w.plusDays(7) } }
    else { var m = YearMonth.from(de); while (m <= YearMonth.from(ate)) { out += FaixaTempo(maxOf(m.atDay(1), de), minOf(m.atEndOfMonth(), ate), "${MESES[m.monthValue - 1]} de ${m.year}", 'm'); m = m.plusMonths(1) } }
    return out
}
private val INTERVALOS = listOf(Triple(1, 1, "1 dia"), Triple(2, 2, "2 dias"), Triple(3, 6, "3 a 6 dias"), Triple(7, 13, "1 a 2 semanas"), Triple(14, 29, "2 a 4 semanas"), Triple(30, 89, "1 a 3 meses"), Triple(90, 179, "3 a 6 meses"), Triple(180, 364, "6 meses a 1 ano"), Triple(365, Int.MAX_VALUE, "mais de 1 ano"))

fun numerosDeEstudo(decks: List<JsonObject>, cards: List<JsonObject>, revlog: List<JsonObject>, hist: List<JsonObject>, periodo: String, baralho: String, agora: Long, zona: ZoneId = ZoneId.systemDefault()): NumerosEstudo {
    val t = diaEstudo(agora, zona); val hoje = Instant.ofEpochMilli(agora).atZone(zona).toLocalDate(); val k = baralho
    val primeiro = revlog.filter { k.isEmpty() || it.txt("k") == k }.mapNotNull { data(it.txt("d")) }.minOrNull()?.let { minOf(it, t) } ?: t
    val de = if (periodo == "0") primeiro else t.minusDays(periodo.toLong() - 1); val span = entreDias(de, t) + 1; val fim = t.plusDays(1).iso
    val s = somarRevlog(revlog, de.iso, fim, k); val ant = if (periodo == "0") null else somarRevlog(revlog, de.minusDays(span.toLong()).iso, de.iso, k)
    val ret = if (s.rv > 0) s.rok.toDouble() / s.rv else null; val pret = ant?.takeIf { it.rv >= 10 }?.let { it.rok.toDouble() / it.rv }
    val tudo = if (s.n > 0) (s.n - s.a[0]).toDouble() / s.n else null
    val metas = decks.filter { k.isEmpty() || it.id == k }.map { opcoesDe(it).retencao }.distinct(); val meta = metas.singleOrNull() ?: .9

    // sequência de dias, contando todos os baralhos
    val porDia = HashMap<LocalDate, Int>(); for (e in revlog) data(e.txt("d"))?.let { porDia[it] = (porDia[it] ?: 0) + e.int("n") }
    fun estudou(d: LocalDate) = (porDia[d] ?: 0) != 0
    var d = if (estudou(t)) t else t.minusDays(1); var seguidos = 0; while (estudou(d)) { seguidos++; d = d.minusDays(1) }
    var recorde = 0; var corrida = 0; d = porDia.keys.minOrNull() ?: t; while (d <= t) { if (estudou(d)) { corrida++; recorde = maxOf(recorde, corrida) } else corrida = 0; d = d.plusDays(1) }

    val dif = if (pret != null && ret != null) Math.round((ret - pret) * 100) else null
    val quadros = listOf(
        "Acertos em tudo" to porcentoEstudo(tudo), "Respostas" to "${s.n}", "Tempo estudando" to if (s.n > 0) tempoEstudo(s.t) else "—", "Por card" to if (s.n > 0) "${Math.round(s.t / s.n / 1000)} s" else "—",
        "Cards novos" to "${s.nw}", "Dias estudados" to "${s.dias.values.count { it[0] > 0 }} de $span", "Comparado a antes" to if (pret == null) "—" else (if ((dif ?: 0) > 0) "+" else "") + "$dif p.p.", "Sequência" to "$seguidos · recorde $recorde",
    )
    val fala = when {
        s.n == 0 -> if (periodo == "0") "Ainda não há respostas por aqui. Estude alguns cards e os números aparecem." else "Nenhuma resposta neste período."
        ret == null -> "Você respondeu ${s.n} ${plural(s.n, "vez", "vezes")} e acertou ${porcentoEstudo(tudo)}. A taxa de acertos nas revisões aparece quando os cards começarem a voltar depois de alguns dias."
        else -> { val g = Math.round(meta * 100); val x = ret - meta; "Você lembrou de ${porcentoEstudo(ret)} dos cards que voltaram para revisão. " + when {
            x >= .04 -> "Acima da meta de $g%: os cards estão fáceis para você. Se quiser estudar menos vezes, diminua os acertos desejados nas opções do baralho."
            x >= -.02 -> "Dentro da meta de $g%. É assim que o app equilibra lembrar bem e revisar pouco."
            x >= -.08 -> "Um pouco abaixo da meta de $g%. É comum no começo; se continuar, vale simplificar os cards que você mais erra."
            else -> "Bem abaixo da meta de $g%. Veja os cards mais difíceis aqui embaixo e tente dividi-los ou reescrevê-los." } }
    }

    val fx = faixas(de, t, hoje)
    val ag = fx.map { f -> val o = IntArray(4); var x = f.a; while (x <= f.b) { s.dias[x]?.let { v -> for (i in 0..3) o[i] += v[i] }; x = x.plusDays(1) }; o }
    val pontos = fx.indices.filter { ag[it][2] > 0 }.map { PontoAcertos(fx[it].rotulo, ag[it][3].toDouble() / ag[it][2], ag[it][2], ag[it][3]) }
    val porTempo = fx.mapIndexed { i, f -> val (n, nw, rv, rok) = ag[i]; val lr = maxOf(0, n - nw - rv)
        BarraEstudo(listOf(nw, lr, rv), "${f.rotulo}: $n ${plural(n, "resposta")}" + if (n > 0) " ($nw ${plural(nw, "novo")}, $lr aprendendo, $rv ${plural(rv, "revisão", "revisões")}${if (rv > 0) ", ${porcentoEstudo(rok.toDouble() / rv)} de acertos" else ""})" else "") }
    val u = fx.firstOrNull()?.u ?: 'd'; val agoraU = when (u) { 'd' -> "hoje"; 'w' -> "esta semana"; else -> "este mês" }
    fun marca(f: FaixaTempo) = if (f.u == 'm') MESES[f.a.monthValue - 1].take(3) else curta(f.a)
    val eixo = if (fx.size < 3) listOf(agoraU) else listOf(marca(fx[0]), marca(fx[fx.size / 2]), agoraU)

    val porBaralho = if (k.isNotEmpty() || decks.size < 2) emptyList() else decks.map { b -> val o = somarRevlog(revlog, de.iso, fim, b.id); LinhaBaralho(b.id, b.txt("name"), o.n, o.t, if (o.rv > 0) o.rok.toDouble() / o.rv else null, opcoesDe(b).retencao) }.filter { it.respostas > 0 }.sortedByDescending { it.respostas }

    // situação dos cards agora: não depende do período
    val iv = IntArray(INTERVALOS.size); val df = IntArray(10); var soma = 0.0; var qt = 0; val dif2 = ArrayList<Pair<JsonObject, JsonObject>>()
    for (n in cards) if (k.isEmpty() || n.txt("deck") == k) for (c in n.cards) {
        if (c.sim("susp") || c.int("st") == 0) continue
        val dd = c.num("d") ?: 0.0; val lap = c.int("lap")
        if (dd != 0.0) df[Math.floor((dd - 1) / 9 * 10).toInt().coerceIn(0, 9)]++
        if (c.int("st") == 2) {
            val x = maxOf(1, c.int("ivl")); iv[INTERVALOS.indexOfFirst { x >= it.first && x <= it.second }]++
            val est = c.num("s") ?: 0.0; if (est != 0.0 && c.longo("last") != 0L) { soma += fR(maxOf(0, entreDias(diaEstudo(c.longo("last"), zona), t)).toDouble(), est); qt++ }
        }
        if (lap > 0 || dd >= 8.5) dif2 += n to c
    }
    val ivt = iv.sum()
    val dificeis = dif2.sortedWith(compareByDescending<Pair<JsonObject, JsonObject>> { it.second.int("lap") }.thenByDescending { it.second.num("d") ?: 0.0 }).take(8).map { (n, c) ->
        val volta = n.txt("t") == "r" && c.int("o") == 1
        CardDificil(n.id, c.int("o"), encurtarTexto(semMarcas(n.txt(if (volta) "b" else "f"))), encurtarTexto(semMarcas(n.txt(if (volta) "f" else "b"))), c.int("lap"), Math.round(((c.num("d") ?: 1.0) - 1) / 9 * 100).toInt())
    }
    val yg = if (s.ry > 0) s.ryok.toDouble() / s.ry else null; val mt = if (s.rv - s.ry != 0) (s.rok - s.ryok).toDouble() / (s.rv - s.ry) else null

    // horário: vem do histórico de cada resposta
    val hr = Array(24) { IntArray(3) }; var hn = 0; val dono = cards.associate { it.id to it.txt("deck") }; val ts0 = inicioDoDia(de, zona)
    for (it in hist) {
        if (it.id.isEmpty() || it.id[0] == '_' || (k.isNotEmpty() && dono[it.id.substringBefore('.')] != k)) continue
        var antes: LocalDate? = null
        for (e in respostasDe(it)) {
            val g = e[6] - '0'; if (g == 0) { antes = null; continue }
            val ts = horaDaResposta(e); val dd = diaEstudo(ts, zona)
            if (ts >= ts0) { val x = hr[Instant.ofEpochMilli(ts).atZone(zona).hour]; x[0]++; hn++; if (antes != null && antes < dd) { x[1]++; if (g > 1) x[2]++ } }
            antes = dd
        }
    }
    val horas = if (hn < 20) null else hr.mapIndexed { h, x -> BarraEstudo(listOf(x[0]), "${h}h: ${x[0]} ${plural(x[0], "resposta")}" + if (x[1] > 0) " · ${porcentoEstudo(x[2].toDouble() / x[1])} de acertos em ${x[1]} ${plural(x[1], "revisão", "revisões")}" else "") }
    var melhor: Pair<Int, Double>? = null
    for (h in 0 until 24 step 3) { val n = (h until h + 3).sumOf { hr[it][1] }; val ok = (h until h + 3).sumOf { hr[it][2] }; if (n >= 15 && (melhor == null || ok.toDouble() / n > melhor.second)) melhor = h to ok.toDouble() / n }

    return NumerosEstudo(
        s.n, tudo, ret, meta, quadros, fala, when (u) { 'd' -> "dia"; 'w' -> "semana"; else -> "mês" }, eixo, porTempo, pontos, s.a.toList(),
        iv.mapIndexed { i, v -> BarraEstudo(listOf(v), INTERVALOS[i].third.replaceFirstChar { it.uppercase() } + ": $v ${plural(v, "card")}" + if (ivt > 0) " (${Math.round(v.toDouble() / ivt * 100)}%)" else "") },
        df.mapIndexed { i, v -> BarraEstudo(listOf(v), "Dificuldade ${i * 10} a ${i * 10 + 10}%: $v ${plural(v, "card")}") },
        porBaralho, listOf("Cards jovens" to porcentoEstudo(yg), "Cards maduros" to porcentoEstudo(mt), "Memória agora" to if (qt > 0) porcentoEstudo(soma / qt) else "—"),
        horas, if (horas == null) null else melhor?.let { (h, v) -> "Você acerta mais entre ${h}h e ${h + 3}h (${porcentoEstudo(v)} das revisões)." }, dificeis,
    )
}
