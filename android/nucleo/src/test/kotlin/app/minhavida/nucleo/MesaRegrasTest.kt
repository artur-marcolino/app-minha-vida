package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject
import kotlin.random.Random
import kotlin.test.*

/** A grade, a mão dele acima da dela, juntar, a conta da tabela e as ordens que não vão ao Claude. */
class MesaRegrasTest {
    private val g = GradeDaMesa(6, 10) { id, t -> if (t == Tam.P) 2 to 1 else if (ehGrupo(id)) (if (t == Tam.M) 4 to 5 else 6 to 8) else if (t == Tam.M) 2 to 4 else 4 to 8 }
    private fun mesa(vararg l: LugarNaMesa) = l.associateBy { it.id }
    private fun GradeDaMesa.valida(m: Arrumacao) { val on = m.values.filter { it.on }.map { it to ret(it) }; for ((l, r) in on) assertTrue(r.c >= 0 && r.r >= 0 && r.c + r.w <= C && r.r + r.h <= R, "fora da mesa: $l"); for (i in on.indices) for (j in i + 1 until on.size) assertFalse(on[i].second.bate(on[j].second), "${on[i].first} por cima de ${on[j].first}") }
    private fun peca(tipo: String, conteudo: JsonObject = objeto(), edicao: JsonObject? = null) = PecaDaMesa("pc_x", tipo, "X", "", null, "pronta", "", "", conteudo, emptyList(), 1, 1, edicao, false, false)
    private fun tabela(vararg l: List<String>, edicao: JsonObject? = null) = peca("numero", objeto("colunas" to l[0], "linhas" to l.drop(1)), edicao)

    @Test fun `medidas da folha - 6 colunas em 1920 e 9 em 3440`() { assertEquals(6, colunasDaMesa(1920f - 72 - 300 - 330 - 72, false)); assertEquals(9, colunasDaMesa(3440f - 120 - 440 - 480 - 112, true)) }
    @Test fun `a primeira peca nasce no meio e as outras em vao livre`() { var m = g.poe(emptyMap(), "a", Tam.G); assertEquals(1, m["a"]!!.c); m = g.poe(m, "b"); g.valida(m); assertTrue(m["b"]!!.on) }
    @Test fun `mesa estreita - em vez de empilhar no meio, usa os dois lados`() { val e = GradeDaMesa(4, 6) { i, t -> g.dim(i, t) }; var m: Arrumacao = emptyMap(); for (i in 1..5) m = e.poe(m, "n$i"); e.valida(m); assertTrue(m.values.all { it.on }); assertEquals(setOf(0, 2), m.values.map { it.c }.toSet()); assertTrue(m.values.count { it.t == Tam.M } >= 2, m.values.toString())
        val dele = LugarNaMesa("a", c = 1, r = 0, t = Tam.M, seu = true); var k: Arrumacao = mesa(dele); for (i in 1..3) k = e.poe(k, "n$i"); e.valida(k); assertEquals(dele, k["a"], "a dele não anda") }
    @Test fun `ela nao mexe no que e dele, nem para caber`() {
        val seu = LugarNaMesa("a", c = 0, r = 0, t = Tam.G, seu = true); val fixa = LugarNaMesa("b", c = 4, r = 0, t = Tam.M, fix = true); var m: Arrumacao = mesa(seu, fixa)
        for (i in 1..12) m = g.poe(m, "n$i"); g.valida(m); assertEquals(seu, m["a"]); assertEquals(fixa, m["b"]); assertTrue(m["n12"]!!.on)
        assertEquals(Tam.M, g.poe(mesa(LugarNaMesa("a", c = 0, t = Tam.M), LugarNaMesa("b", c = 2, t = Tam.M), LugarNaMesa("c", c = 4, t = Tam.M), LugarNaMesa("d", r = 4, t = Tam.M), LugarNaMesa("e", c = 2, r = 4), LugarNaMesa("f", c = 4, r = 4)), "n", intocaveis = setOf("a"))["a"]!!.t, "a apontada não encolhe")
    }
    @Test fun `quem ele empurra vai ao vao mais perto, encolhe e so entao sai`() {
        val m = mesa(LugarNaMesa("a", c = 0, r = 0), LugarNaMesa("b", c = 2, r = 0)); val n = g.move(m, "a", 2, 0); g.valida(n); assertEquals(2 to 0, n["a"]!!.let { it.c to it.r }); assertTrue(n["b"]!!.on); assertTrue(n["a"]!!.seu); assertFalse(n["b"]!!.seu)
        val f = g.move(m + ("b" to m["b"]!!.copy(fix = true)), "a", 2, 0); g.valida(f); assertEquals(2 to 0, f["b"]!!.let { it.c to it.r }, "a fixada não sai do lugar"); assertNotEquals(2 to 0, f["a"]!!.let { it.c to it.r })
    }
    @Test fun `juntar no maximo tres, e separar devolve todas`() {
        val m = mesa(LugarNaMesa("a", c = 0), LugarNaMesa("b", c = 2), LugarNaMesa("c", c = 4), LugarNaMesa("d", c = 0, r = 4)); var n = g.junta(m, "a", "b", "jt_1")!!; g.valida(n); assertEquals(listOf("b", "a"), n["jt_1"]!!.de); assertFalse(n["a"]!!.on)
        n = g.junta(n, "c", "jt_1", "jt_2")!!; assertNull(n["jt_1"]); assertEquals(3, n["jt_2"]!!.de!!.size); assertNull(g.junta(n, "d", "jt_2", "jt_3")); assertNull(g.junta(m, "a", "a", "jt_3"))
        val s = g.separa(n, "jt_2"); g.valida(s); assertTrue(listOf("a", "b", "c").all { s[it]!!.on }); assertNull(s["jt_2"])
    }
    @Test fun `doze ou mais, as que ele nao tocou viram linhas`() { val m = (0 until 12).map { LugarNaMesa("p$it", t = Tam.M, seu = it == 0) }.associateBy { it.id }; val n = g.aperta(m); assertEquals(Tam.M, n["p0"]!!.t); assertTrue(n.values.drop(1).all { it.t == Tam.P }); g.valida(n); assertEquals(listOf(0 to 4, 0 to 5, 0 to 6), listOf("p1", "p2", "p3").map { n[it]!!.let { l -> l.c to l.r } }, "por colunas, embaixo da dele"); assertEquals(m - "p0", g.aperta(m - "p0"), "onze não aperta") }
    @Test fun `mil gestos ao acaso - nada fica por cima, fixada nao anda e a dele nao muda por causa dela`() {
        val z = Random(7); repeat(40) { var m: Arrumacao = emptyMap(); var n = 0
            repeat(30) { val on = m.values.filter { it.on }; val x = on.randomOrNull(z)?.id; val fixas = on.filter { it.fix }
                when (if (x == null) 0 else z.nextInt(7)) {
                    0 -> { val dele = m.values.filter { it.on && it.seu }; m = g.poe(m, "n${n++}"); for (l in dele) assertEquals(l, m[l.id]) }
                    1 -> { m = g.move(m, x!!, z.nextInt(6), z.nextInt(10)); for (l in fixas) if (l.id != x) assertEquals(l, m[l.id]) }
                    2 -> m = g.cresce(m, x!!, Tam.entries.random(z)); 3 -> m = m + (x!! to m[x]!!.copy(fix = !m[x]!!.fix)); 4 -> m = g.tira(m, x!!)
                    5 -> g.junta(m, x!!, on.random(z).id, "jt_${n++}")?.let { m = it }; 6 -> m = g.separa(m, x!!)
                }; g.valida(m) }
            g.valida(GradeDaMesa(4, 7) { i, t -> g.dim(i, t) }.encaixa(m)) }
    }
    @Test fun `celular - ela poe no alto e recolhe as dela, a dele fica aberta`() { val c = GradeDaMesa(1, 99, true) { _, _ -> 1 to 1 }; var m = c.poe(emptyMap(), "a"); m = m + ("a" to m["a"]!!.copy(seu = true)); m = c.poe(m, "b"); m = c.poe(m, "c"); assertEquals(listOf("c", "b", "a"), m.values.sortedBy { it.o }.map { it.id }); assertEquals(listOf(Tam.M, Tam.P, Tam.M), m.values.sortedBy { it.o }.map { it.t }) }
    @Test fun `a arrumacao vai e volta`() { val l = LugarNaMesa("pc_a", true, 2, 3, Tam.G, 4, fix = true, seu = true); assertEquals(l, lugarDe(l.json())); val j = LugarNaMesa("jt_a", de = listOf("pc_a", "pc_b")); assertEquals(j, lugarDe(j.json())); assertFalse("fix" in LugarNaMesa("pc_a").json()) }

    @Test fun `numeros escritos como aqui`() { for ((t, v) in listOf("R$ 1.290,50" to 1290.5, "1.290" to 1290.0, "5.1" to 5.1, "12%" to 12.0, "-R$ 30" to null, "R$ -30" to -30.0, "3,5 kg" to 3.5, "02/01" to null, "14h30" to null, "Mercado" to null, "" to null)) assertEquals(v, numeroEscrito(t)?.v, t); assertEquals("R$ 1.440,50", numeroEscrito("R$ 1.290,50")!!.escreve(1440.5)); assertEquals("-R$ 30", numeroEscrito("R$ 30")!!.escreve(-30.0)) }
    private val gastos = arrayOf(listOf("Item", "Valor"), listOf("Mercado", "R$ 820,00"), listOf("Luz", "R$ 140,00"), listOf("Total", "R$ 960,00"))
    @Test fun `a conta e do aplicativo - o total nao conta duas vezes, celula mudada e linha tirada entram na hora`() {
        val a = TabelaViva(tabela(*gastos)); assertEquals("R$ 960,00", a.escrita); assertEquals("no total em 2 linhas", a.rotulo)
        val p = tabela(*gastos); val b = TabelaViva(p.copy(edicao = edicaoComCelula(p, 1, 1, "R$ 150,00"))); assertEquals("R$ 970,00", b.escrita); assertEquals("O total foi de R$ 960,00 para R$ 970,00.", reacaoDaTabela(a, b)); assertNull(reacaoDaTabela(a, a))
        val c = p.copy(edicao = edicaoComLinha(p, 0)); assertEquals("R$ 140,00", TabelaViva(c).escrita); assertNull(edicaoComLinha(c, 0), "pôr de volta não deixa edição"); assertNull(edicaoComCelula(p, 1, 1, "R$ 140,00"))
        assertEquals("15,0%", TabelaViva(tabela(listOf("Dia", "Erro"), listOf("a", "10%"), listOf("b", "20%"))).escrita); assertNull(TabelaViva(tabela(listOf("Dia", "Aula"), listOf("seg", "Inferência"))).valor); assertNull(TabelaViva(tabela(listOf("Coisa", "Medida"), listOf("a", "3 kg"), listOf("b", "2 m"))).escrita, "unidade misturada não soma")
    }
    @Test fun `duas tabelas juntas se comparam pelo nome da linha`() { val l = compararTabelas(TabelaViva(tabela(*gastos)), TabelaViva(tabela(listOf("Item", "Valor"), listOf("mercado", "R$ 900,00"), listOf("Luz", "R$ 130,00")))); assertEquals(listOf("+R$ 80,00", "-R$ 10,00"), l.map { it.dif }); assertEquals("O que mais muda é Mercado: +R$ 80,00.", fraseDaComparacao(l)); assertTrue("diferentes" in fraseDaComparacao(emptyList())) }

    @Test fun `dia e hora como ele escreve`() { assertEquals("2027-01-05", diaEscrito("5/1", 2026, "2026-12-30")); assertEquals("2026-12-31", diaEscrito("31/12", 2026, "2026-12-30")); assertNull(diaEscrito("31/02", 2026, "2026-12-30")); assertNull(diaEscrito("amanhã", 2026, "2026-12-30")); assertEquals("14:30", horaEscrita("14h30")); assertEquals("09:00", horaEscrita("9")); assertNull(horaEscrita("25:00")) }
    @Test fun `so a frase inteira e ordem para a mesa`() {
        val nomes = listOf("pc_1" to "Planilha do aluguel", "pc_2" to "Gastos do mês", "pc_3" to "Gastos de novembro"); fun o(t: String, n: Int = 1) = ordemDaMesa(t, n, nomes)?.o
        for ((t, m) in listOf("Desfaz" to Mando.DESFAZ, "guarda isso." to Mando.GUARDA, "Limpa a mesa" to Mando.LIMPA, "fixa essa" to Mando.FIXA, "maior" to Mando.MAIOR, "O que me espera?" to Mando.ESPERA, "separa" to Mando.SEPARA, "para" to Mando.PARA, "traz a planilha do aluguel" to Mando.TRAZ)) assertEquals(m, o(t), t)
        for (t in listOf("guarda isso nas notas", "refaz isso", "desfaz a mudança do servidor", "para de me avisar", "traz os gastos", "traz a previsão do tempo", "compara as duas", "limpa a mesa da sala amanhã", "como está meu dia?")) assertNull(o(t, 2), t)
        assertNull(o("guarda isso", 0)); assertNull(o("junta as duas", 1)); assertEquals(Mando.JUNTA, o("junta as duas", 2)); assertEquals("pc_1", ordemDaMesa("mostra a planilha do aluguel", 0, nomes)!!.id)
    }
    @Test fun `a fala dela e o comeco da resposta, sem tabela nem marcacao`() {
        assertEquals("Aqui está. Luz subiu.", falaCurta("Aqui está.\n\n**Gastos:**\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\nLuz subiu.").replace(" Gastos:", "")); assertTrue(falaCurta("Uma frase de tamanho comum para testar o corte. ".repeat(20)).let { it.length <= 220 && it.endsWith(".") }); for (t in listOf("O mercado pesa mais. Gastos do mês | Item | Valor | |---|---| | Luz | R$ 1 |", "O mercado pesa mais. Gastos do mês: | Item | Valor | |---|---| | Mercado | R$ 820,00 | | Luz | R$ 140,00 |", "O mercado pesa mais. Gastos do mês: | Item | Valor | |---|---| | Mercado | R$ 8")) assertEquals("O mercado pesa mais.", falaCurta(t)); assertEquals("Refiz com a luz.", falaCurta("Refiz com a luz.\n\n**Gastos do mês:**\n\n| Item | Valor |\n|---|---|\n| Luz | R$ 1 |")); assertEquals(listOf("R$ 200,00", "R$ 1.500,00", "R$ 180,50", "US$ 10", "nada", "90%"), listOf("200", "1.500", "180,5", "US$ 10", "nada").map { noJeitoDe("R$ 140,00", it) } + noJeitoDe("80%", "90")); assertEquals("1.234.567,9", NumeroEscrito(0.0, "", "", 1).escreve(1234567.94)); assertEquals("Item um Item dois", falaCurta("- Item um\n- Item dois").replace(Regex("\\s+"), " "))
    }
    @Test fun `resposta curta fica na letra grande, comprida ou com tabela vai para a leitura`() {
        assertTrue(cabeNaFala("Anotei para quinta.", 110)); assertTrue(cabeNaFala("**Pronto.** Ficou para quinta.\n\n[[titulo: Café]]", 110)); assertFalse(cabeNaFala("Uma frase que passa do limite. ".repeat(6), 110))
        assertFalse(cabeNaFala("| a | b |\n|---|---|\n| 1 | 2 |", 110)); assertFalse(cabeNaFala("Falta:\n- pão\n- leite", 110)); assertFalse(cabeNaFala("1. um\n2. dois", 110)); assertTrue(cabeNaFala("São 3 - 2 = 1.", 110)); assertTrue(cabeNaFala("", 110))
    }
    @Test fun `a resposta e o que vem depois do ultimo passo`() {
        val e = BlocoConversa.Nota("passo"); fun t(x: String) = BlocoConversa.Texto(x)
        assertEquals("fim 1\n\nfim 2", respostaDosBlocos(listOf(t("vou olhar"), e, t("fim 1"), t("fim 2")))); assertEquals("só isto", respostaDosBlocos(listOf(t("só isto"), e))); assertEquals("", respostaDosBlocos(listOf(e))); assertEquals("", respostaDosBlocos(emptyList())) }
}
