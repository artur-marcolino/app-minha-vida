package app.minhavida.novo.agenda

import app.minhavida.novo.AgendaExemplo
import app.minhavida.nucleo.*
import org.junit.Assert.*
import org.junit.Test

/** O que a Agenda escreve e o que entra na lista de um dia. O esperado vem do ESPEC.md e das telas do protótipo. */
class AgendaTextoTest {
    private val H = AgendaExemplo.HOJE; private val evs = eventos(AgendaExemplo.eventos()); private fun dia(d: String) = evs.filter { it.dia == d }.sortedWith(compareBy({ !it.noAlto }, { it.hora })); private fun lem(vararg l: Triple<String, String, String>) = l.map { novoLembrete(it.first, it.first, it.second, it.third, 1) }
    private fun nomes(l: List<ItemDoDia>) = l.map { x -> when (x) { is LinhaEvento -> x.e.titulo; is LinhaLivre -> "livre " + dura(x.v.minutos); is LinhaLembrete -> "[" + x.l.txt("title") + "]"; LinhaAgora -> "--"; is Nada -> "nada"; is Feitos -> "feitos ${x.l.size}"; is LinhaNova -> "nova"; is LinhaConta -> "conta"; is Respiro -> "" } }.filter { it.isNotEmpty() }

    @Test fun `o dia do prototipo, com o agora e o tempo livre no lugar`() = assertEquals(listOf("Natação", "Reunião do projeto", "--", "Almoço com o Rafa", "livre 1h10", "Dentista", "livre 1h30", "Ligar para o curso", "livre 1h30", "Jantar com a Júlia", "[a]"), nomes(listaDoDia(H, H, "11:20", dia(H), lem(Triple("a", H, "")), emptyList())))
    @Test fun `o proximo e so um`() = assertEquals(listOf("rafa"), listaDoDia(H, H, "11:20", dia(H), emptyList(), emptyList()).filterIsInstance<LinhaEvento>().filter { it.proximo }.map { it.e.id })
    @Test fun `quem se cruza diz com quem`() { val l = listaDoDia("2027-01-19", H, "11:20", dia("2027-01-19"), emptyList(), emptyList()).filterIsInstance<LinhaEvento>().associate { it.e.id to it.junto }; assertEquals("Revisar o relatório", l["c2"]); assertEquals("", l["c1"]); assertTrue(l["c6"]!!.isNotEmpty()) }
    @Test fun `lembrete feito vai para Feitos, menos o marcado agora`() { val l = lem(Triple("a", H, ""), Triple("b", H, "")).map { marcarLembrete(it, true, 5) }; assertEquals(listOf("nada", "[a]", "feitos 1"), nomes(listaDoDia(H, H, "11:20", emptyList(), l, emptyList(), ficam = setOf("a")))) }
    @Test fun `mudar o comeco leva o fim junto`() { assertEquals("16:15", fimJunto("14:30", "15:30", "15:15")); assertEquals("23:59", fimJunto("14:30", "15:30", "23:30")) }
    @Test fun `duracao e quanto falta`() { assertEquals("1h10", dura(70)); assertEquals("45 min", dura(45)); assertEquals("2h", dura(120)); assertEquals("em 1h10", faltaPara("12:30", "11:20")); assertEquals("agora", faltaPara("11:20", "11:20")) }
    @Test fun `datas como se fala`() { assertEquals("Terça, 12", nomeDoDia(H)); assertEquals("amanhã", relDe("2027-01-13", H)); assertEquals("qui, 14", relDe("2027-01-14", H)); assertEquals("ter, 9 de fev", relDe("2027-02-09", H)); assertEquals("no sábado, 16", emQue("2027-01-16")); assertEquals("na terça, 12", emQue(H)) }
    @Test fun `quando de um compromisso`() { assertEquals("hoje, das 14:30 às 15:30", quandoDe(evs.first { it.id == "dentista" }, H)); assertEquals("sex, 22 a dom, 24, o dia todo", quandoDe(evs.first { it.id == "tios" }, H)) }
    @Test fun `aviso com a hora em que toca`() { assertEquals("Aviso às 14h", avisoFalado("14:30", 30)); assertEquals("Aviso às 9h30", avisoFalado("10:00", 30)); assertEquals("Sem aviso", avisoFalado("10:00", null)); assertEquals("Aviso: 1 dia antes", avisoFalado("10:00", 1440)) }
    @Test fun `o mes comeca no domingo e tem semanas inteiras`() { val g = gradeDe(H); assertEquals("2026-12-27", g.first()); assertEquals(42, g.size); assertEquals(0, gradeDe("2026-02-10").size % 7) }
    @Test fun `busca acha uma vez cada serie, no proximo dia`() { val (e, l) = buscarNaAgenda("reuniao", evs.groupBy { it.dia }, lem(Triple("Marcar reunião", H, "")), H); assertEquals(listOf("projter", "projqua", "projseg"), e.map { it.serie }); assertEquals(H, e.first().dia); assertEquals(1, l.size) }
}
