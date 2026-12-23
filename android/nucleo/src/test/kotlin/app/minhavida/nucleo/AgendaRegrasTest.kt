package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.*

class AgendaRegrasTest {
    private val hoje = LocalDate.parse("2026-12-22")
    private fun local(t: String, d: String, h: String = "") = Evento(t + d, t, d, h)

    @Test fun rotinasEImportantesComoNoWeb() {
        val l = casos("agenda"); assertTrue(l.size == 240)
        for ((i, c) in l.withIndex()) {
            val evs = c["evs"]!!.jsonArray.map { it.jsonObject }.map { e -> Evento(e.id, e.txt("title"), e.txt("date"), e.txt("time"), e.txt("end"), google = e.sim("g"), gid = e.txt("gid"), diaInicio = e.txt("sdate").ifEmpty { e.txt("date") }, diaFim = e.txt("ultimo").ifEmpty { e.txt("date") }) }
            val h = LocalDate.parse(c.txt("hoje"))
            assertEquals(c["rot"]!!.jsonArray.map { it.jsonPrimitive.content }, AgendaRegras.rotinas(evs, h).sorted(), "rotinas $i")
            assertEquals(c["imp"]!!.jsonArray.map { p -> p.jsonArray.map { it.jsonPrimitive.content } }, AgendaRegras.importantes(evs, h, c.int("dias").toLong()).map { listOf(it.evento.id, it.ate) }, "importantes $i")
        }
    }
    @Test fun faltaComoNoWeb() { for (c in casos("agenda-falta")) assertEquals(c.txt("r"), AgendaRegras.falta(c.txt("a"), c.txt("b")), c.toString()) }
    @Test fun gradeESemanaComoNoWeb() {
        for (c in casos("agenda-grade")) {
            assertEquals(c["grade"]!!.jsonArray.map { it.jsonPrimitive.content }, AgendaRegras.grade(YearMonth.parse(c.txt("m"))).map { it.iso })
            assertEquals(c["sem"]!!.jsonArray.map { it.jsonPrimitive.content }, AgendaRegras.semana(LocalDate.parse(c.txt("d"))).map { it.iso })
        }
    }
    @Test fun marcaTarefaAbertaEContaAPagar() {
        val tarefas = listOf(objeto("due" to "2026-12-23"), objeto("due" to "2026-12-24", "done" to true), objeto("due" to ""))
        val contas = listOf(objeto("day" to 31, "paid" to mapOf("2026-12" to true)), objeto("day" to 10))
        assertEquals(setOf("2026-12-20", "2026-12-23", "2026-11-30", "2027-01-31", "2026-11-10", "2026-12-10", "2027-01-10"),
            AgendaRegras.marcados(listOf(local("x", "2026-12-20")), tarefas, contas, AgendaRegras.grade(YearMonth.of(2026, 12))))
    }
    @Test fun proximoContaOQueEstaAcontecendo() {
        val a = Evento("a", "Aula", "2026-12-22", "09:00", "11:00"); val b = local("Almoço", "2026-12-22", "12:00")
        assertEquals(a, AgendaRegras.proximo(listOf(a, b), "10:30")); assertEquals(b, AgendaRegras.proximo(listOf(a, b), "11:00")); assertNull(AgendaRegras.proximo(listOf(a, b), "12:01"))
    }
    @Test fun quandoEmTexto() {
        assertEquals("qui, 24 dez · 10:00 às 11:00", AgendaRegras.quando(Evento("", "", "2026-12-24", "10:00", "11:00"), hoje))
        assertEquals("sex, 25 dez a dom, 27 dez · dia todo", AgendaRegras.quando(Evento("", "", "2026-12-26", diaInicio = "2026-12-25", diaFim = "2026-12-27"), hoje))
        assertEquals("sex, 1 jan 2027 · dia todo", AgendaRegras.quando(local("", "2027-01-01"), hoje))
        assertEquals("qui, 24 dez 21:00 a sex, 25 dez 02:00", AgendaRegras.quando(Evento("", "", "2026-12-24", "21:00", "02:00", diaFim = "2026-12-25"), hoje))
    }
    @Test fun fimAndaJunto() {
        assertEquals("15:30", AgendaRegras.fimAoMudar("10:00", "11:30", "14:00")); assertEquals("23:59", AgendaRegras.fimAoMudar("10:00", "12:00", "23:00"))
        assertEquals("", AgendaRegras.fimAoMudar("10:00", "", "14:00")); assertEquals("", AgendaRegras.fimAoMudar("10:00", "11:00", ""))
    }

    private fun mandar(e: Evento, avisar: Boolean = true, f: (AgendaRegras.Mudanca) -> AgendaRegras.Mudanca) =
        AgendaRegras.paraGoogle(e, f(AgendaRegras.Mudanca(e.titulo, LocalDate.parse(e.diaInicio), e.hora, e.fim, e.local, e.nota)), avisar)?.toString()

    private val aula = Evento("g:a", "Aula", "2026-12-22", "19:00", "21:00", "nota", google = true, gid = "a", local = "IME")
    @Test fun googleSoRecebeOQueMudou() {
        assertEquals("""{"eventId":"a"}""", mandar(aula) { it })
        assertEquals("""{"eventId":"a","summary":"Aula 2"}""", mandar(aula) { it.copy(titulo = " Aula 2 ") })
        assertEquals("""{"eventId":"a","location":""}""", mandar(aula) { it.copy(local = "") })
        assertEquals("""{"eventId":"a","startTime":"2026-12-24T19:00:00","endTime":"2026-12-24T21:00:00"}""", mandar(aula) { it.copy(dia = LocalDate.parse("2026-12-24")) })
        assertEquals("""{"eventId":"a","startTime":"2026-12-22T19:00:00","endTime":"2026-12-22T20:00:00"}""", mandar(aula) { it.copy(fim = "") })
        assertEquals("""{"eventId":"a","allDay":true,"startTime":"2026-12-22T00:00:00","endTime":"2026-12-23T00:00:00"}""", mandar(aula) { it.copy(hora = "", fim = "") })
        assertNull(mandar(aula) { it.copy(fim = "18:00") })
    }
    @Test fun googleAvisaConvidados() {
        val e = aula.copy(convidados = 2)
        assertEquals("""{"eventId":"a","summary":"B","notificationLevel":"ALL"}""", mandar(e) { it.copy(titulo = "B") })
        assertEquals("""{"eventId":"a","summary":"B","notificationLevel":"NONE"}""", mandar(e, false) { it.copy(titulo = "B") })
        assertEquals("""{"eventId":"a"}""", mandar(e) { it })
    }
    @Test fun googleMantemVariosDias() {
        val v = Evento("g:v:2026-12-26", "Viagem", "2026-12-26", google = true, gid = "v", diaInicio = "2026-12-25", diaFim = "2026-12-27")
        assertEquals("""{"eventId":"v","allDay":true,"startTime":"2026-12-28T00:00:00","endTime":"2026-12-31T00:00:00"}""", mandar(v) { it.copy(dia = LocalDate.parse("2026-12-28")) })
        assertEquals("""{"eventId":"v","startTime":"2026-12-25T10:00:00","endTime":"2026-12-25T11:00:00","allDay":false}""", mandar(v) { it.copy(hora = "10:00") })
        val festa = aula.copy(hora = "21:00", fim = "02:00", diaFim = "2026-12-23")
        assertEquals("""{"eventId":"a","startTime":"2026-12-22T22:00:00","endTime":"2026-12-23T02:00:00"}""", mandar(festa) { it.copy(hora = "22:00") })
        assertEquals("""{"eventId":"a","startTime":"2026-12-22T21:00:00","endTime":"2026-12-22T23:00:00"}""", mandar(festa) { it.copy(fim = "23:00") })
    }
    @Test fun compromissoDoTexto() {
        fun l(s: String) = AgendaRegras.lerTexto(s, hoje).let { "${it.titulo}|${it.dia ?: ""}|${it.hora}" }
        assertEquals("dentista|2026-12-25|14:00", l("dentista sexta às 14h")); assertEquals("reunião com a Ana|2026-12-23|09:30", l("reunião 9:30 com a Ana amanhã"))
        assertEquals("ligar para a mãe||07:05", l("ligar para a mãe 7h05")); assertEquals("cinema||", l("cinema")); assertEquals("14h||14:00", l("14h"))
    }
}
