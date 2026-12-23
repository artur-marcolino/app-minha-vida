package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.time.ZoneId

/* A fila do dia, com os limites de cada baralho: tradução de estudos-fila.js. */

class ItemFila(val nota: JsonObject, val card: JsonObject) { val ref get() = Ref(nota.id, card.int("o")) }
/** Um card: a nota e o lado (ou o número da omissão). */
data class Ref(val nota: String, val o: Int)

class FilaEstudo(val aprender: List<ItemFila>, val revisar: List<ItemFila>, val novos: List<ItemFila>) {
    val total get() = aprender.size + revisar.size + novos.size
}
/** O que há para hoje, em números. */
data class ContaHoje(val novos: Int, val aprendendo: Int, val revisoes: Int) {
    val total get() = novos + aprendendo + revisoes
    operator fun plus(o: ContaHoje) = ContaHoje(novos + o.novos, aprendendo + o.aprendendo, revisoes + o.revisoes)
}
val FilaEstudo.conta get() = ContaHoje(novos.size, aprender.size, revisar.size)

fun oculto(c: JsonObject, dia: String) = c.sim("susp") || (c.txt("bur").isNotEmpty() && c.txt("bur") >= dia)

/** adiantar > 0: em vez do dia de hoje, as revisões dos próximos dias. */
fun filaDe(ids: List<String>, decks: List<JsonObject>, cards: List<JsonObject>, agora: Long, adiantar: Int = 0, zona: ZoneId = ZoneId.systemDefault(), acaso: () -> Double = Math::random): FilaEstudo {
    val dia = diaEstudo(agora, zona); val hoje = dia.iso; val fim = inicioDoDia(dia.plusDays(1), zona)
    val ate = if (adiantar > 0) inicioDoDia(dia.plusDays(adiantar + 1L), zona) else 0
    val por = cards.groupBy { it.txt("deck") }
    val apr = ArrayList<ItemFila>(); val rev = ArrayList<ItemFila>(); val nov = ArrayList<ItemFila>()
    for (id in ids) {
        val b = decks.find { it.id == id } ?: continue
        val o = opcoesDe(b); val td = b["td"].obj()?.takeIf { it.txt("d") == hoje }
        val rv = ArrayList<ItemFila>(); val nw = ArrayList<ItemFila>(); val vistos = HashSet<String>()
        for (n in por[id].orEmpty()) for (c in n.cards) {
            if (oculto(c, hoje)) continue
            when (c.int("st")) {
                1, 3 -> if (adiantar == 0 && c.longo("due") < fim) { apr += ItemFila(n, c); vistos += n.id }
                2 -> if (if (adiantar > 0) c.longo("due") in fim until ate else c.longo("due") < fim) rv += ItemFila(n, c)
                else -> if (adiantar == 0) nw += ItemFila(n, c)
            }
        }
        rv.sortBy { it.card.longo("due") }
        if (o.aleatorio) embaralharCom(nw, acaso) else nw.sortWith(compareBy({ it.nota.longo("cr") }, { it.card.int("o") }))
        // irmãos: só um card de cada nota por dia
        val um = { x: ItemFila -> !o.separar || vistos.add(x.nota.id) }
        rev += rv.filter(um).take(if (adiantar > 0) 60 else maxOf(0, o.revisoes - (td?.int("r") ?: 0)))
        nov += nw.filter(um).take(maxOf(0, o.novos + (td?.int("xn") ?: 0) - (td?.int("n") ?: 0)))
    }
    return FilaEstudo(apr, rev, nov)
}

/** Espalha os novos por igual entre as revisões. */
fun <T> misturar(r: List<T>, n: List<T>): List<T> {
    val m = ArrayList<T>(r.size + n.size); var i = 0; var j = 0
    while (i < r.size || j < n.size) if (j < n.size && (i >= r.size || j.toDouble() / n.size < i.toDouble() / r.size)) m += n[j++] else m += r[i++]
    return m
}

/** Cards por situação. Jovem volta em menos de 21 dias. */
data class Situacoes(val novos: Int, val aprendendo: Int, val jovens: Int, val maduros: Int, val suspensos: Int) { val total get() = novos + aprendendo + jovens + maduros + suspensos }
fun situacoes(notas: List<JsonObject>): Situacoes {
    var a = 0; var b = 0; var c = 0; var d = 0; var e = 0
    for (n in notas) for (x in n.cards) if (x.sim("susp")) e++ else when (x.int("st")) { 0 -> a++; 2 -> if (x.int("ivl") >= 21) d++ else c++; else -> b++ }
    return Situacoes(a, b, c, d, e)
}

/** Revisões de cards que vencem amanhã. */
fun paraAmanha(ids: Collection<String>, cards: List<JsonObject>, agora: Long, zona: ZoneId = ZoneId.systemDefault()): Int {
    val dia = diaEstudo(agora, zona); val a = inicioDoDia(dia.plusDays(1), zona); val b = inicioDoDia(dia.plusDays(2), zona)
    return cards.sumOf { n -> if (n.txt("deck") in ids) n.cards.count { !it.sim("susp") && it.int("st") == 2 && it.longo("due") in a until b } else 0 }
}

/** Segundos por card nos últimos 30 dias, para estimar o tempo de hoje. */
fun segundosPorCard(revlog: List<JsonObject>, dia: LocalDate): Double {
    val de = dia.minusDays(29).iso; var n = 0; var t = 0.0
    for (e in revlog) if (e.txt("d") >= de) { n += e.int("n"); t += e.num("t") ?: 0.0 }
    return if (n >= 10) minOf(60.0, maxOf(3.0, t / n / 1000)) else 9.0
}

/** O que dá para estudar além do que caiu hoje. */
class EstudarMais(val novos: Int, val tres: Int, val sete: Int)
fun estudarMais(ids: List<String>, decks: List<JsonObject>, cards: List<JsonObject>, agora: Long, zona: ZoneId = ZoneId.systemDefault()): EstudarMais {
    val hoje = diaEstudo(agora, zona).iso
    val resta = cards.sumOf { n -> if (n.txt("deck") in ids) n.cards.count { !oculto(it, hoje) && it.int("st") == 0 } else 0 }
    return EstudarMais(maxOf(0, resta - filaDe(ids, decks, cards, agora, 0, zona).novos.size), filaDe(ids, decks, cards, agora, 3, zona).revisar.size, filaDe(ids, decks, cards, agora, 7, zona).revisar.size)
}
/** O contador do dia guardado no baralho (n novos, r revisões, xn novos a mais), zerado quando o dia vira. */
fun contadorDoDia(baralho: JsonObject, dia: String): JsonObject = baralho["td"].obj()?.takeIf { it.txt("d") == dia } ?: objeto("d" to dia, "n" to 0, "r" to 0, "xn" to 0)
fun comMaisNovos(baralho: JsonObject, quantos: Int, dia: String): JsonObject = contadorDoDia(baralho, dia).let { baralho.com("td" to it.com("xn" to it.int("xn") + quantos)) }

/** Quando o baralho volta a ter o que estudar. */
fun proximaRevisao(notas: List<JsonObject>, hoje: ContaHoje, agora: Long, zona: ZoneId = ZoneId.systemDefault()): String {
    val todos = notas.flatMap { it.cards }
    if (todos.isEmpty()) return "Nenhum card ainda"
    if (hoje.total > 0) return "Próxima revisão hoje"
    val ativos = todos.filter { !it.sim("susp") }
    if (ativos.isEmpty()) return "Todos os cards suspensos"
    val dia = diaEstudo(agora, zona); val fim = inicioDoDia(dia.plusDays(1), zona); var quando = Long.MAX_VALUE
    for (c in ativos) {
        val due = c.longo("due")
        if (oculto(c, dia.iso) || c.int("st") == 0) quando = minOf(quando, fim)
        else if (c.int("st") != 2 && due < fim) return "Próxima revisão mais tarde hoje"
        else quando = minOf(quando, maxOf(fim, due))
    }
    val d = diaEstudo(quando, zona); val k = entreDias(dia, d)
    return when { k <= 0 -> "Próxima revisão hoje"; k == 1 -> "Próxima revisão amanhã"; k < 45 -> "Próxima revisão em $k dias"; else -> "Próxima revisão em ${dataComAno(d, dia)}" }
}

/** "22 dez", com o ano quando não é o deste ano. */
fun dataComAno(d: LocalDate, hoje: LocalDate = hoje()): String = curta(d) + if (d.year != hoje.year) " ${d.year}" else ""

/** Situação da nota numa palavra, para as listas. */
fun situacaoDaNota(n: JsonObject, agora: Long, zona: ZoneId = ZoneId.systemDefault()): String {
    val cs = n.cards.filter { !it.sim("susp") }; if (cs.isEmpty()) return "suspenso"
    if (cs.any { it.int("st") == 1 || it.int("st") == 3 }) return "aprendendo"
    val rv = cs.filter { it.int("st") == 2 }; if (rv.isEmpty()) return "novo"
    val dia = diaEstudo(agora, zona); val d = rv.minOf { it.longo("due") }
    if (d < inicioDoDia(dia.plusDays(1), zona)) return "hoje"
    val q = diaEstudo(d, zona); val k = entreDias(dia, q)
    return if (k == 1) "amanhã" else if (k < 45) "$k dias" else dataComAno(q, dia)
}

/** Detalhes de um card, linha a linha. */
fun detalhesDoCard(c: JsonObject, w: DoubleArray, agora: Long, zona: ZoneId = ZoneId.systemDefault()): List<Pair<String, String>> {
    val st = c.int("st"); val dia = diaEstudo(agora, zona); val due = c.longo("due"); val s = c.num("s") ?: 0.0; val d = c.num("d") ?: 0.0
    val el = if (c.longo("last") != 0L) maxOf(0, entreDias(diaEstudo(c.longo("last"), zona), dia)) else 0
    fun quando(k: String) = c.longo(k).let { if (it == 0L) "—" else dataComAno(java.time.Instant.ofEpochMilli(it).atZone(zona).toLocalDate(), dia) }
    return listOf(
        "Situação" to if (c.sim("susp")) "suspenso" else listOf("novo", "aprendendo", "em revisão", "reaprendendo").getOrElse(st) { "novo" },
        "Próxima vez" to when { st == 0 -> "quando chegar a vez"; st == 2 -> diaEstudo(due, zona).let { q -> val k = entreDias(dia, q); dataComAno(q, dia) + if (k <= 0) " (hoje)" else if (k == 1) " (amanhã)" else " (em $k dias)" }; due <= agora -> "agora"; else -> "em " + rotuloMinutos((due - agora) / MINUTO.toDouble()) },
        "Intervalo" to if (st == 2) rotuloDias(maxOf(1, c.int("ivl")).toDouble()) else "—",
        "Estabilidade" to if (s > 0) rotuloDias(s) else "—",
        "Dificuldade" to if (d > 0) "${Math.round((d - 1) / 9 * 100)}%" else "—",
        "Chance de lembrar agora" to if (s > 0 && st != 0) "${Math.round(fR(el.toDouble(), s) * 100)}%" else "—",
        "Revisões" to "${c.int("reps")}", "Esquecimentos" to "${c.int("lap")}", "Primeira revisão" to quando("fr"), "Última revisão" to quando("last"),
    )
}
fun nomeDoLado(n: JsonObject, o: Int): String = when (n.txt("t")) { "c" -> "Omissão $o"; "r" -> if (o == 1) "Verso, depois frente" else "Frente, depois verso"; else -> "Card" }

/** Volta a nota ao zero: os cards ficam novos e o histórico ganha a marca de recomeço. */
fun recomecar(n: JsonObject, hist: List<JsonObject>, agora: Long): Operacao = n.cards.flatMap { c ->
    val o = c.int("o"); val id = n.id + "." + o; val it = hist.find { h -> h.id == id }
    listOfNotNull(Mudanca("cards", n.id, o, c, objeto("o" to o, "st" to 0, "due" to 0)), if (c.int("reps") > 0 || c.int("st") != 0) Mudanca("hist", id, null, it, comResposta(it, id, c.int("reps"), 0, agora)) else null)
}
