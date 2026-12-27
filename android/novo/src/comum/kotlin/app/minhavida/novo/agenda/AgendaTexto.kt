package app.minhavida.novo.agenda

import app.minhavida.nucleo.*
import kotlinx.serialization.json.JsonObject

/* Como a Agenda escreve dias, horas e durações, e o que entra na lista de um dia. Sem tela e sem relógio: hoje e agora vêm de fora. */

internal fun minDe(h: String) = h.substring(0, 2).toInt() * 60 + h.substring(3, 5).toInt()
internal fun hm(m: Int) = m.coerceIn(0, 1439).let { "%02d:%02d".format(it / 60, it % 60) }
/** "30 min", "1h10", "2h" */
internal fun dura(m: Int) = if (m < 60) "$m min" else if (m % 60 == 0) "${m / 60}h" else "${m / 60}h%02d".format(m % 60)
internal fun faltaPara(h: String, agora: String) = (minDe(h) - minDe(agora)).let { if (it <= 0) "agora" else "em " + dura(it) }
internal fun diaDe(d: String) = d.substring(8).toInt()
internal fun mesDe(d: String) = d.substring(5, 7).toInt() - 1
internal fun dow(d: String) = data(d)!!.dow
internal fun sem3(d: String) = SEMANA[dow(d)].take(3)
/** "Terça, 12" */
internal fun nomeDoDia(d: String) = "${SEMANA[dow(d)].replaceFirstChar { it.uppercase() }}, ${diaDe(d)}"
/** "ter, 12" ou, em outro mês, "ter, 12 de fev" */
internal fun curtaDe(d: String, hoje: String) = "${sem3(d)}, ${diaDe(d)}" + (if (d.take(7) == hoje.take(7)) "" else " de ${MESES[mesDe(d)].take(3)}") + (if (d.take(4) == hoje.take(4) || kotlin.math.abs(diasEntre(hoje, d)) < 180) "" else " de ${d.take(4)}")
internal fun relDe(d: String, hoje: String) = when (diasEntre(hoje, d)) { 0 -> "hoje"; 1 -> "amanhã"; -1 -> "ontem"; else -> curtaDe(d, hoje) }
/** "na terça, 12", "no sábado, 16" */
internal fun emQue(d: String) = "${if (dow(d) == 0 || dow(d) == 6) "no" else "na"} ${SEMANA[dow(d)]}, ${diaDe(d)}"
internal fun nomeDoMes(d: String, hoje: String) = MESES[mesDe(d)] + if (d.take(4) == hoje.take(4)) "" else " ${d.take(4)}"
internal fun mesMais(d: String, n: Int) = somaMes(d.take(7), n) + "-01"
/** 35 ou 42 dias, começando no domingo. d: qualquer dia do mês. */
internal fun gradeDe(d: String): List<String> = AgendaRegras.grade(java.time.YearMonth.parse(d.take(7))).map { it.iso }
internal fun mesesEntreDias(a: String, b: String) = (b.take(4).toInt() - a.take(4).toInt()) * 12 + mesDe(b) - mesDe(a)

internal val Evento.fimOu: String get() = fim.ifEmpty { if (hora.isEmpty()) "" else AgendaRegras.umaHoraDepois(hora) }
/** Vai no alto do dia: sem hora ou de vários dias. */
internal val Evento.noAlto: Boolean get() = hora.isEmpty() || diaT > 1
/** O fim cai em outro dia (21h às 2h): para as contas do dia, ele vai até a meia-noite. */
internal val Evento.fimMinutos: Int get() = if (diaFim > diaInicio) 1439 else minDe(fimOu)
internal fun textoDoAviso(m: Int?) = when (m) { null -> "Sem aviso"; 0 -> "Na hora"; 1440 -> "1 dia antes"; 10080 -> "1 semana antes"; else -> if (m % 1440 == 0) "${m / 1440} dias antes" else dura(m) + " antes" }
/** "14h", "9h30" */
internal fun horaFalada(h: String) = "${h.take(2).toInt()}h" + h.drop(3).takeIf { it != "00" }.orEmpty()
/** "Aviso às 14h", "Aviso: 1 dia antes". m = minutos antes. */
internal fun avisoFalado(hora: String, m: Int?) = if (m != null && m < 1440 && hora.isNotEmpty() && minDe(hora) - m >= 0) "Aviso às ${horaFalada(hm(minDe(hora) - m))}" else if (m == null) "Sem aviso" else "Aviso: ${textoDoAviso(m).replaceFirstChar { it.lowercase() }}"
internal fun quandoDe(e: Evento, hoje: String): String = when {
    e.hora.isEmpty() -> if (e.diaFim > e.diaInicio) "${curtaDe(e.diaInicio, hoje)} a ${curtaDe(e.diaFim, hoje)}, o dia todo" else "${relDe(e.diaInicio, hoje)}, o dia todo"
    e.diaFim > e.diaInicio -> "${curtaDe(e.diaInicio, hoje)}, ${e.hora}, a ${curtaDe(e.diaFim, hoje)}, ${e.fimOu}"
    else -> "${relDe(e.diaInicio, hoje)}, das ${e.hora} às ${e.fimOu}"
}
internal fun repeteFalado(r: Repeticao?, inicio: String) = r?.texto(inicio) ?: "Não repete"

/** Ao mudar o começo, o fim anda junto e a duração fica; no máximo 23:59. */
internal fun fimJunto(hora: String, fim: String, nova: String) = hm(minDe(nova) + minDe(fim) - minDe(hora))

/* ---------- a lista de um dia ---------- */
internal sealed interface ItemDoDia { val chave: String }
internal data class LinhaEvento(val e: Evento, val proximo: Boolean = false, val junto: String = "") : ItemDoDia { override val chave get() = e.id + "|" + e.dia }
internal data class LinhaLembrete(val l: JsonObject) : ItemDoDia { override val chave get() = "l:" + l.id }
internal data class LinhaConta(val c: JsonObject, val paga: Boolean) : ItemDoDia { override val chave get() = "c:" + c.id }
internal data class LinhaLivre(val v: Livre) : ItemDoDia { override val chave get() = "v:" + v.antes }
/** O que ele está escrevendo na caixa, já no lugar. */
internal data class LinhaNova(val titulo: String, val hora: String, val lembrete: Boolean) : ItemDoDia { override val chave get() = "nova" }
internal data object LinhaAgora : ItemDoDia { override val chave get() = "agora" }
internal data class Respiro(val alto: Int, override val chave: String) : ItemDoDia
internal data class Nada(val passado: Boolean, val temMais: Boolean) : ItemDoDia { override val chave get() = "nada" }
internal data class Feitos(val l: List<JsonObject>) : ItemDoDia { override val chave get() = "feitos" }

/**
 * eventos: os do dia, já em ordem. ficam: lembretes marcados agora mesmo, que só vão para Feitos quando ele sair do dia.
 * soHoras: só os compromissos (a coluna do computador, que mostra o resto por conta própria).
 */
internal fun listaDoDia(d: String, hoje: String, agora: String, eventos: List<Evento>, lembretes: List<JsonObject>, contas: List<Pair<JsonObject, Boolean>>, nova: LinhaNova? = null, ficam: Set<String> = emptySet(), soHoras: Boolean = false): List<ItemDoDia> {
    val alto = eventos.filter { it.noAlto }; val hs = eventos.filter { !it.noAlto }; val aberto = { l: JsonObject -> l["done"] == null || l.id in ficam }
    val proximo = if (d == hoje) AgendaRegras.proximo(hs, agora) else null; val livres = if (nova != null) emptyList() else temposLivres(hs, d, hoje, agora).filter { d != hoje || it.de > minDe(agora) }
    class H(val h: String, val x: ItemDoDia)
    val tudo = (hs.mapIndexed { i, e -> H(e.hora, LinhaEvento(e, e === proximo, cruzam(hs, e).find { it.hora < e.hora || (it.hora == e.hora && hs.indexOf(it) < i) }?.titulo.orEmpty())) } +
        lembretes.filter { aberto(it) && it.txt("time").isNotEmpty() && it.txt("date") == d }.map { H(it.txt("time"), LinhaLembrete(it)) } + listOfNotNull(nova?.takeIf { it.hora.isNotEmpty() }?.let { H(it.hora, it) })).sortedBy { it.h }
    val soltos = if (soHoras) emptyList() else lembretes.filter { aberto(it) && (it.txt("time").isEmpty() || it.txt("date") < d) }; val feitos = if (soHoras) emptyList() else lembretes.filter { !aberto(it) }; val ks = if (soHoras) emptyList() else contas
    return buildList {
        alto.forEach { add(LinhaEvento(it)) }; if (nova != null && nova.hora.isEmpty() && !nova.lembrete) add(nova)
        if (alto.isNotEmpty() && tudo.isNotEmpty()) add(Respiro(10, "r1"))
        if (eventos.isEmpty() && (nova == null || nova.lembrete)) add(Nada(d < hoje, tudo.isNotEmpty() || soltos.isNotEmpty() || ks.isNotEmpty() || feitos.isNotEmpty() || soHoras))
        var falta = d == hoje; for (t in tudo) { if (falta && t.h > agora) { add(LinhaAgora); falta = false }; if (t.x is LinhaEvento) livres.find { it.antes == t.x.e.id }?.let { add(LinhaLivre(it)) }; add(t.x) }; if (falta && tudo.isNotEmpty()) add(LinhaAgora)
        if (soltos.isNotEmpty() || ks.isNotEmpty() || feitos.isNotEmpty() || (nova != null && nova.lembrete && nova.hora.isEmpty())) add(Respiro(14, "r2"))
        soltos.forEach { add(LinhaLembrete(it)) }; if (nova != null && nova.lembrete && nova.hora.isEmpty()) add(nova); ks.forEach { add(LinhaConta(it.first, it.second)) }; if (feitos.isNotEmpty()) add(Feitos(feitos))
    }
}

/** O que a busca do app acha aqui: cada compromisso uma vez, no próximo dia em que acontece; depois os que já passaram, e os lembretes. */
internal fun buscarNaAgenda(texto: String, porDia: Map<String, List<Evento>>, lembretes: List<JsonObject>, hoje: String): Pair<List<Evento>, List<JsonObject>> {
    val k = norm(texto.trim()); if (k.isEmpty()) return emptyList<Evento>() to emptyList(); val vistos = HashSet<String>(); val dias = porDia.keys.sorted()
    val ev = (dias.filter { it >= hoje } + dias.filter { it < hoje }.reversed()).flatMap { porDia[it].orEmpty() }.filter { norm("${it.titulo} ${it.local} ${it.nota}").contains(k) && vistos.add(it.serie.ifEmpty { it.id }) }
    return ev to lembretes.filter { norm(it.txt("title")).contains(k) }.sortedBy { if (it["done"] == null) 0 else 1 }
}
