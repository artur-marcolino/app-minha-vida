package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Regras da Agenda (src/client/app/agenda-regras.js e os formulários de evento de eventos.js), sem tela. */
object AgendaRegras {
    /**
     * Rotina: o mesmo título começa em duas ou mais datas perto de hoje (academia, aula semanal).
     * Evento de vários dias conta uma vez só. Devolve os títulos normalizados.
     */
    fun rotinas(evs: List<Evento>, hoje: LocalDate, raio: Long = 28): Set<String> {
        val de = hoje.minusDays(raio).iso; val ate = hoje.plusDays(raio).iso
        val datas = HashMap<String, MutableSet<String>>()
        for (e in evs) {
            if (e.dia.isEmpty() || e.dia < de || e.dia > ate) continue
            val k = norm(e.titulo); if (k.isEmpty()) continue
            datas.getOrPut(k) { HashSet() }.add(e.diaInicio.ifEmpty { e.dia })
        }
        return datas.filterValues { it.size >= 2 }.keys
    }

    /** Um compromisso importante e o último dia dele ("" quando é de um dia só). */
    data class Importante(val evento: Evento, val ate: String)

    /** De amanhã até hoje + dias, sem rotina e uma vez por evento. */
    fun importantes(evs: List<Evento>, hoje: LocalDate, dias: Long = 14): List<Importante> {
        val h = hoje.iso; val fim = hoje.plusDays(dias).iso; val rot = rotinas(evs, hoje); val vistos = HashSet<String>()
        return evs.filter { it.dia > h && it.dia <= fim }.sortedWith(compareBy({ it.dia }, { it.hora })).mapNotNull { e ->
            if (norm(e.titulo) in rot || !vistos.add(if (e.gid.isNotEmpty()) "g:" + e.gid else e.id.ifEmpty { e.dia + "|" + e.titulo })) null
            else Importante(e, if (e.google && e.diaTodo && e.diaFim > e.dia) e.diaFim else "")
        }
    }

    /** Quanto falta para um horário de hoje: "em 2h50", "em 25min" ou "agora". */
    fun falta(hora: String, agora: String): String {
        val a = minutos(hora) ?: return ""; val b = minutos(agora) ?: return ""; val d = a - b
        return when { d <= 0 -> "agora"; d < 60 -> "em ${d}min"; d % 60 == 0 -> "em ${d / 60}h"; else -> "em ${d / 60}h%02d".format(d % 60) }
    }

    /** Domingo a sábado da semana de d. */
    fun semana(d: LocalDate): List<LocalDate> = d.minusDays(d.dow.toLong()).let { s -> List(7) { s.plusDays(it.toLong()) } }

    /** 35 ou 42 dias, sempre começando no domingo. */
    fun grade(m: YearMonth): List<LocalDate> {
        val um = m.atDay(1); val s = um.minusDays(um.dow.toLong())
        return List(if (um.dow + m.lengthOfMonth() > 35) 42 else 35) { s.plusDays(it.toLong()) }
    }

    /** Dia em que a conta fixa vence no mês (dia 31 vira o último). */
    fun vencimento(conta: JsonObject, m: YearMonth): LocalDate = m.atDay(conta.int("day", 1).coerceIn(1, m.lengthOfMonth()))
    fun paga(conta: JsonObject, m: YearMonth): Boolean = conta["paid"].obj()?.sim(m.toString()) == true

    /** Dias da grade com algo marcado: compromisso, tarefa aberta ou conta a pagar. */
    fun marcados(evs: List<Evento>, tarefas: List<JsonObject>, contas: List<JsonObject>, dias: List<LocalDate>): Set<String> = buildSet {
        evs.forEach { add(it.dia) }
        tarefas.forEach { if (!it.sim("done") && it.txt("due").isNotEmpty()) add(it.txt("due")) }
        dias.map { YearMonth.from(it) }.distinct().forEach { m -> contas.forEach { if (!paga(it, m)) add(vencimento(it, m).iso) } }
    }

    fun emCurso(e: Evento, agora: String) = e.hora.isNotEmpty() && e.fim.isNotEmpty() && e.hora <= agora && (agora < e.fim || e.diaFim > e.dia)
    /** O compromisso de hoje que está acontecendo ou que vem primeiro. evs só com horário e em ordem. */
    fun proximo(evs: List<Evento>, agora: String): Evento? = evs.firstOrNull { it.hora >= agora || emCurso(it, agora) }

    /** "qui, 24 dez · 10:00 às 11:00", "25 dez a 27 dez · dia todo". */
    fun quando(e: Evento, hoje: LocalDate): String {
        val i = data(e.diaInicio) ?: return e.hora; val f = data(e.diaFim) ?: i
        fun d(x: LocalDate) = "${SEMANA[x.dow].take(3)}, ${curta(x)}" + if (x.year != hoje.year) " ${x.year}" else ""
        return when {
            e.diaTodo -> (if (f > i) "${d(i)} a ${d(f)}" else d(i)) + " · dia todo"
            f > i -> "${d(i)} ${e.hora} a ${d(f)} ${e.fim}"
            e.fim.isNotEmpty() && e.fim != e.hora -> "${d(i)} · ${e.hora} às ${e.fim}"
            else -> "${d(i)} · ${e.hora}"
        }
    }

    /** Ao mudar o início, o fim anda junto e a duração fica. Sem fim, continua sem. */
    fun fimAoMudar(antes: String, fim: String, nova: String): String {
        val a = minutos(antes); val f = minutos(fim); val n = minutos(nova)
        if (n == null || f == null) return ""
        if (a == null || f <= a) return if (f > n) fim else ""
        return (n + f - a).let { if (it > 1439) "23:59" else "%02d:%02d".format(it / 60, it % 60) }
    }

    /** O que a folha de edição de um evento do Google tem na hora de salvar. */
    data class Mudanca(val titulo: String, val dia: LocalDate, val hora: String, val fim: String, val local: String, val nota: String)

    /**
     * Corpo de update_event só com o que mudou (sem mudança, só o eventId), ou null quando o fim não vem depois do início.
     * Assim a descrição formatada fica como está e o evento de vários dias mantém a duração.
     */
    fun paraGoogle(e: Evento, m: Mudanca, avisar: Boolean): JsonObject? {
        val c = LinkedHashMap<String, Any?>(); c["eventId"] = e.gid
        val t = m.titulo.trim()
        if (t.isNotEmpty() && t != e.titulo) c["summary"] = t
        if (m.local.trim() != e.local.trim()) c["location"] = m.local.trim()
        if (m.nota.trim() != e.nota) c["description"] = m.nota.trim()
        val ini = data(e.diaInicio) ?: m.dia; val fimAntes = data(e.diaFim) ?: ini
        if (m.dia != ini || m.hora != e.hora || m.fim != e.fim) {
            val dias = ChronoUnit.DAYS.between(ini, fimAntes).coerceAtLeast(0)
            if (m.hora.isEmpty()) {
                c["allDay"] = true; c["startTime"] = "${m.dia}T00:00:00"; c["endTime"] = "${m.dia.plusDays(if (e.diaTodo) dias + 1 else 1)}T00:00:00"
            } else {
                val f = m.fim.ifEmpty { umaHoraDepois(m.hora) }
                val diaFim = when {
                    e.diaTodo -> m.dia
                    // atravessa a meia-noite (21h às 2h): o fim volta para o mesmo dia se passou a vir depois do início
                    dias == 1L && e.fim <= e.hora -> if (f > m.hora) m.dia else m.dia.plusDays(1)
                    else -> m.dia.plusDays(dias)
                }
                if (diaFim == m.dia && f <= m.hora) return null
                c["startTime"] = "${m.dia}T${m.hora}:00"; c["endTime"] = "${diaFim}T$f:00"
                if (e.diaTodo) c["allDay"] = false
            }
        }
        if (c.size > 1 && e.convidados > 0) c["notificationLevel"] = if (avisar) "ALL" else "NONE"
        return objeto(*c.map { it.key to it.value }.toTypedArray())
    }

    fun umaHoraDepois(hora: String): String { val h = hora.substringBefore(':').toInt(); return if (h >= 23) "23:59" else "%02d:%s".format(h + 1, hora.substringAfter(':')) }

    data class Rascunho(val titulo: String, val dia: LocalDate?, val hora: String)
    private val HORA = Regex("(?:(?<![\\p{L}\\p{N}])(?:às|as|à|a)\\s+)?(?<![\\p{L}\\p{N}:])([01]?\\d|2[0-3])(?:h([0-5]\\d)?|:([0-5]\\d))(?![\\p{L}\\p{N}:])", RegexOption.IGNORE_CASE)
    /** "dentista sexta às 14h" vira título, dia e hora, com a mesma leitura das tarefas. */
    fun lerTexto(texto: String, hoje: LocalDate): Rascunho {
        // a hora sai antes: "sexta às 14h" só é data para a leitura rápida quando o dia fica no fim da frase
        val m = HORA.find(texto); val t = lerTarefaRapida(if (m == null) texto else texto.removeRange(m.range), hoje)
        return Rascunho(t.titulo.ifEmpty { texto.trim() }, data(t.prazo), if (m == null) "" else "%02d:%s".format(m.groupValues[1].toInt(), m.groupValues[2].ifEmpty { m.groupValues[3] }.ifEmpty { "00" }))
    }

    private fun minutos(h: String): Int? { val a = h.substringBefore(':', "").toIntOrNull() ?: return null; val b = h.substringAfter(':', "").toIntOrNull() ?: return null; return a * 60 + b }
}
