package app.minhavida.novo.financas

import app.minhavida.nucleo.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** O que a tela de Finanças decide sozinha: escrever números e dias, juntar os jeitos de caber, montar a coluna e refazer só o que mudou. */
class FinancasRegrasTest {
    private val cena = CenaDeFinancas(); private val hoje = LocalDate.of(2026, 12, 23)
    private fun docs(vararg m: Pair<String, List<kotlinx.serialization.json.JsonObject>>) = m.associate { (k, l) -> k to objeto("items" to l) }
    private val base = docs("tx" to cena.tx(), "bills" to cena.bills(), "fixos" to cena.anuais(), "vr" to cena.vr(), "ajustes" to emptyList()) + ("bank" to cena.bank())
    private fun quadro(d: Map<String, kotlinx.serialization.json.JsonObject> = base) = montaQuadro(d, hoje, null)

    @Test fun numeros() { assertEquals("1.234,50", br(1234.5, 2)); assertEquals("-12", br(-12.4)); assertEquals("0", br(-.2)); assertEquals("1.000.000", br(1e6)); assertEquals("999,99", br(999.994, 2))
        val e = Escrita(false); assertEquals("103 mil", e.k(103_200.0)); assertEquals("1,24 mi", e.k(1_240_000.0)); assertEquals("12,4 mi", e.k(12_400_000.0)); assertEquals("8.430", e.k(8_428.0)); assertEquals("1,00 mi", e.k(999_900.0)); assertEquals(ESCONDIDO, Escrita(true).r2(12.0)) }
    @Test fun diasEscritos() { assertEquals("2026-12-08", lerDia("8/12", "2026-12-23")); assertEquals("2025-12-30", lerDia("30/12", "2026-12-23")); assertNull(lerDia("30/12/26", "2026-12-23")); assertNull(lerDia("31/02", "2026-12-23")); assertEquals("2026-12-01", lerDia("01/12/2026", "2026-12-23")); assertNull(lerDia("ontem", "2026-12-23"))
        assertEquals("ontem", diaPerto("2026-12-22", "2026-12-23")); assertEquals("9 out", diaPerto("2026-10-09", "2026-12-23")); assertEquals("no dom, 27", noDia("2026-12-27")); assertEquals("na qui, 31", noDia("2026-12-31")) }
    @Test fun prazos() { assertEquals("9 anos e 8 meses", duracao(116.0)); assertEquals("1 ano", duracao(11.7)); assertEquals("1 mês", duracao(1.2)); assertEquals("agora", duracao(.1)); assertEquals("dez de 2036", quandoChega(120.0, "2026-12-23")) }
    @Test fun nomesDoBanco() { assertEquals("Mercado Boa Praca", nomeBonito("MERCADO BOA PRACA")); assertEquals("PIX Imobiliaria da Casa", nomeBonito("PIX IMOBILIARIA DA CASA")); assertEquals("Pag*Jose Silva", nomeBonito("Pag*Jose Silva")); assertEquals("IA", nomeBonito("IA")); assertEquals("Lj G Jogos 0412", nomeBonito("LJ G JOGOS 0412")) }
    @Test fun saldoDoAplicativo() { assertEquals(0.0, lerSaldo("0")!!, 0.0); assertEquals(0.0, lerSaldo("0,00")!!, 0.0); assertEquals(812.4, lerSaldo("812,40")!!, 0.0); assertEquals(1234.0, lerSaldo("1.234")!!, 0.0); assertNull(lerSaldo("")); assertNull(lerSaldo("abc")) }

    @Test fun aColunaFechaComOSalario() { val q = quadro(); for (m in listOf(null) + q.meses.map { it.mes }) { val v = visao(q, m, null); val itens = v.itens.filter { it.tipo == TipoItem.CATEGORIA }.sumOf { it.a + it.b }; assertEquals("mês $m", v.total, itens, .02); assertEquals(v.renda, v.total + v.ev + v.sobra, .02) } }
    @Test fun simularSoMexeNoQueVaria() { val q = quadro(); val s = q.custo.categorias.associate { it.nome to it.total } + ("Transporte" to 300.0); val v = visao(q, null, s); val t = v.itens.first { it.k == "Transporte" }; assertEquals(260.0, t.a, .001); assertEquals(40.0, t.b, .001); assertEquals(q.custo.total - q.custo.categoria("Transporte")!!.total + 300, v.total, .01)
        val z = visao(q, null, s + ("Transporte" to 100.0)).itens.first { it.k == "Transporte" }; assertEquals("abaixo do fixo o fixo encolhe", 100.0, z.a, .001); assertEquals(0.0, z.b, .001) }
    @Test fun semSalarioNaoHaSobra() { val q = quadro(base + docs("tx" to cena.tx().filter { it.txt("type") == "out" })); assertEquals(0.0, q.mesa.renda, 0.0); assertTrue(visao(q, null, null).itens.none { it.tipo == TipoItem.SOBRA }) }
    @Test fun asAlavancasSeSomam() { val c = quadro().custo; val vr = Alavanca("vr", mapOf(CAT_COMIDA to 0.0), 0.0); val mes = Alavanca("mes", mapOf(CAT_COMIDA to 500.0, "Transporte" to 400.0), 0.0); val corridas = Alavanca("corridas", mapOf("Transporte" to c.categoria("Transporte")!!.total - 100), 0.0); val r = comAlavancas(c, listOf(vr, mes, corridas))
        assertEquals("o menor vale", 0.0, r[CAT_COMIDA]!!, .001); assertEquals("quem corta uma parte soma", 300.0, r["Transporte"]!!, .001); assertEquals(c.total, comAlavancas(c, emptyList()).values.sum(), .02) }
    @Test fun aFraseNaoBriga() { val q = quadro(); val v = visao(q, null, null); val e = Escrita(false); assertEquals("Passa ${e.r(v.total - 3000)} do teto", frase(v, 3000.0, q.mesa.inicio, e)); assertTrue(frase(v, 5000.0, q.mesa.inicio, e).startsWith("Cabe, com folga")); assertEquals("Passa do teto", frase(v, 3000.0, q.mesa.inicio, Escrita(true))); assertEquals("Só do dia 10 em diante", frase(visao(q, "2026-09", null), 3000.0, q.mesa.inicio, e)) }
    @Test fun dadoNovoSoRefazOQueToca() { val a = quadro(); val b = montaQuadro(base + docs("vr" to cena.vr() + registroVr("x", 10.0, "2026-12-23", "Café")), hoje, a); assertSame("o VR não refaz o custo", a.custo, b.custo); assertEquals(a.vale!!.saldo - 10, b.vale!!.saldo, .01)
        val c = montaQuadro(base + docs("ajustes" to listOf(objeto("id" to "financas", "teto" to 3000))), hoje, a); assertSame("o teto não refaz o custo", a.custo, c.custo); assertEquals(3000.0, c.ajustes.teto, 0.0); assertSame(a, montaQuadro(base, hoje, a)) }
    @Test fun oPontoDoVr() { assertTrue(pontoNoVr(quadro().vale)); assertFalse("sem regra não há aviso", pontoNoVr(quadro(base + docs("vr" to cena.vr().drop(1))).vale)); val novo = quadro(base + docs("vr" to listOf(cena.ajustesDoVr(arrayOf("saldoEm" to null, "inicio" to "2026-12-23"))))).vale!!; assertTrue(novo.pedirSaldo); assertFalse(pontoNoVr(novo)) }
    @Test fun oVrDizODiaEOsDias() { val v = quadro().vale!!; val (a, b) = fraseDoVr(v, "2026-12-23", null, Escrita(false)); assertTrue(a, a.startsWith("Neste ritmo, acaba n")); assertTrue(b, b.contains("antes da recarga")); assertTrue(fraseDoVr(v, "2026-12-23", v.total, Escrita(false)).first.startsWith("Até a recarga: ")) }
}
