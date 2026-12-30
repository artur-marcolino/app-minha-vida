package app.minhavida.novo.controle

import app.minhavida.nucleo.*
import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.*

class ModeloTest {
    private val aj = lerJson(AJUSTES_DA_CENA).lista()!!.map { lerAjuste(it.jsonObject) }.associateBy { it.id }
    @Test fun `o valor em palavras e o mesmo que o servidor escreve, em todos os ajustes`() { assertEquals(73, aj.size); for (a in aj.values) { assertEquals(a.texto, a.emPalavras(a.valor), a.id); assertEquals(a.padraoTexto, a.emPalavras(a.padrao), a.id) } }
    @Test fun `mudar espera quando nao vale na hora, e voltar ao de antes tira da espera`() { val r = aj.getValue("rami.raciocinio"); val m = r.com(JsonPrimitive("medium")); assertEquals("Médio", m.texto); assertEquals("Mínimo", m.espera?.deTexto); assertEquals("Vale na próxima mensagem. Até lá, mínimo", apoioDo(m, true)); assertNull(m.com(JsonPrimitive("none")).espera); assertNull(aj.getValue("approvals.timeout").com(JsonPrimitive(6)).espera) }
    @Test fun `contador fala no singular, no plural e em porcento`() { val a = aj.getValue("app.max_agentes"); assertEquals("1 agente", a.emPalavras(JsonPrimitive(1))); assertEquals("4 agentes", a.emPalavras(JsonPrimitive(4))); assertEquals("55%", aj.getValue("compression.threshold").com(JsonPrimitive(55)).naLinha) }
    @Test fun `dia e hora da regra`() { assertEquals(Hora(listOf(0), "23:00"), horaDaRegra("0 23 * * 0")); assertEquals(listOf(1, 2, 3, 4, 5), horaDaRegra("30 7 * * 1-5")!!.dias); assertEquals(7, horaDaRegra("0 9 * * *")!!.dias.size); for (r in listOf("*/5 * * * *", "0 9 5 * *", "every 2h", "", "0 25 * * 1")) assertNull(horaDaRegra(r), r); for (h in listOf(Hora(listOf(1), "08:00"), Hora(listOf(0, 6), "23:30"), Hora((0..6).toList(), "00:05"))) assertEquals(h, horaDaRegra(h.regra)) }
    @Test fun `quando roda, em palavras`() { assertEquals(listOf("domingo, 23h", "dia útil, 7h30", "todo dia, 9h", "seg, qua, 8h05", "fim de semana, 0h"), listOf(Hora(listOf(0), "23:00"), Hora(listOf(1, 2, 3, 4, 5), "07:30"), Hora((0..6).toList(), "09:00"), Hora(listOf(1, 3), "08:05"), Hora(listOf(0, 6), "00:00")).map(::quandoRoda)) }
    @Test fun `a proxima vez pula o que ja passou hoje`() { val dom = LocalDateTime.of(2026, 12, 27, 10, 0); val h = dom.toLocalDate(); assertEquals("hoje, 23h", quandoVai(proximaVez(Hora(listOf(0), "23:00"), dom), h)); assertEquals("dom, 3, 9h", quandoVai(proximaVez(Hora(listOf(0), "09:00"), dom), h)); assertEquals("amanhã, 8h", quandoVai(proximaVez(Hora(listOf(1), "08:00"), dom), h)); assertEquals("23:30", somaMinutos("00:00", -30)); assertEquals("00:00", somaMinutos("23:30", 30)) }
    @Test fun `entende o que ele escreve`() { fun t(s: String) = entende(s).let { listOf(it.dias, it.hora, it.pedido, it.nome) }
        assertEquals(listOf(listOf(0), "23:00", "Revise a memória", "Revise a memória"), t("Todo domingo às 23h, revise a memória")); assertEquals(listOf(listOf(1, 2, 3, 4, 5), "07:30", "Veja o trânsito", "Veja o trânsito"), t("dia útil 7h30 veja o trânsito")); assertEquals(listOf((0..6).toList(), "08:00", "Confira o saldo", "Confira o saldo"), t("todo dia de manhã confira o saldo")); assertEquals(listOf(listOf(1, 4), "18:00", "Pague a conta", "Pague a conta"), t("me lembre de pague a conta segunda e quinta às 18:00"))
        assertEquals(listOf(null, null, "Revise a memória", "Revise a memória"), t("revise a memória")); assertNull(entende("todo dia 5 pague o aluguel").dias, "dia do mês não é todo dia"); assertFalse(entende("domingo às 9h").completo); assertNull(entende("às 27h veja isso").hora) }
    @Test fun `busca pelo nome, pelo sinonimo, pelo nome tecnico e sem acento`() { val b = BuscaDeAjuste(aj.values.toList()); fun f(q: String) = b.acha(q).firstOrNull()?.id
        assertEquals("app.max_agentes", f("quantos agentes")); assertEquals("security.redact_secrets", f("senha")); assertEquals("approvals.timeout", f("approvals.timeout")); assertEquals("fer.memory", b.acha("memória").first { it.id.startsWith("fer.") }.id); assertTrue(b.acha("backup").any { it.id == "copia.fora" }); assertTrue(b.acha("xyzw").isEmpty()); assertTrue(b.acha("de").isEmpty()); assertTrue(b.acha("raciocinio").size >= 3) }
    @Test fun `dias do historico`() { val hoje = LocalDate.of(2026, 12, 27); assertEquals(listOf("Hoje", "Ontem", "Sexta, 25", "Domingo, 29 de novembro"), listOf(hoje, hoje.minusDays(1), hoje.minusDays(2), hoje.minusDays(28)).map { tituloDoDia(it, hoje) }); assertEquals("agora há pouco", haQuanto(1000)); assertEquals("há 3 dias", haQuanto(3 * 86_400_000L + 5)) }
    @Test fun `o que mudou num texto, linha por linha, sem contar o numero da lista`() {
        val antes = "Regras\n1. Três lojas.\n2. Veja o histórico.\nFim."; val agora = "Regras\n1. Três lojas.\n2. Some o frete.\n3. Veja o histórico.\nAcabou."
        assertEquals(listOf(Linha3.IGUAL to "Regras\n1. Três lojas.", Linha3.NOVA to "2. Some o frete.", Linha3.IGUAL to "3. Veja o histórico.", Linha3.SAIU to "Fim.", Linha3.NOVA to "Acabou."), oQueMudou(antes, agora)); assertEquals(listOf(Linha3.IGUAL to antes), oQueMudou(antes, antes)) }
    @Test fun `agendadas em ordem de quem roda primeiro, pausadas no fim`() {
        val o = lerJson("""{"agendadas":[{"id":"a","nome":"Contas","regra":"0 8 * * 1","ligada":true},{"id":"b","nome":"Passagem","regra":"0 9 * * *","ligada":false},{"id":"c","nome":"Revisão","regra":"0 23 * * 0","ligada":true}]}""").obj()
        assertEquals(listOf("c", "a", "b"), lerAgendadas(o, java.time.LocalDateTime.of(2026, 12, 23, 10, 0))!!.map { it.id }, "numa quarta: domingo antes de segunda"); assertEquals(listOf("a", "c", "b"), lerAgendadas(o, java.time.LocalDateTime.of(2026, 12, 27, 23, 30))!!.map { it.id }, "domingo à noite, já rodou: segunda antes") }
}
