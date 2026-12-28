package app.minhavida.nucleo

import kotlinx.serialization.json.*
import kotlin.test.*

/** Natureza aprendida, cópias, contas grandes e sugestões. Tudo inventado. */
class FinancasGastosTest {
    private val hoje = "2027-01-12"
    private var n = 0
    private fun tx(dia: String, desc: String, valor: Double, cat: String, banco: Boolean = true, vararg mais: Pair<String, Any?>) = objeto("id" to "t${n++}", "type" to "out", "desc" to desc, "amount" to valor, "cat" to cat, "date" to dia, "imp" to if (banco) "p:$n" else null).com(*mais)
    private fun conta(id: String, nome: String, valor: Double, dia: Int, cat: String = "Contas", vararg mais: Pair<String, Any?>) = objeto("id" to id, "name" to nome, "amount" to valor, "day" to dia, "cat" to cat, "paid" to JsonObject(emptyMap())).com(*mais)
    private fun nat(l: List<JsonObject>, contas: List<JsonObject> = emptyList()) = montarMesa(l, contas, hoje, 0.0).gastos.associate { it.id to it.nat }

    @Test fun oLugarDeCadaUm() {
        val l = listOf(tx("2027-01-02", "Feira", 40.0, "Mercado"), tx("2027-01-02", "Fone", 90.0, "Compras"), tx("2027-01-03", "Pix PAGTUDO", 60.0, "Outros"), tx("2027-01-03", "Chaveiro", 35.0, "Outros", false),
            tx("2027-01-04", "PAGAMENTO DE FATURA", 900.0, TRANSF), tx("2027-01-04", "Aplicação CDB", 500.0, TRANSF), tx("2027-01-05", "Salário", 4000.0, "Salário", true, "type" to "in"))
        val m = montarMesa(l, emptyList(), hoje); val g = m.gastos.associateBy { it.id }
        assertEquals(listOf("v", "e", "?", "v", "x", "x", "in"), l.map { g.getValue(it.id).nat.cod })
        assertEquals("as compras do cartão já contam uma a uma", g.getValue(l[4].id).por); assertEquals("foi para o seu investimento", g.getValue(l[5].id).por); assertEquals(4000.0, m.renda)
    }
    @Test fun corrigirUmEnsinaOsParecidosSemRegravar() {
        val l = listOf(tx("2026-11-18", "Pix PAGTUDO", 64.9, "Outros"), tx("2026-12-21", "PIX Pagtudo", 62.9, "Outros"), tx("2027-01-02", "Feira", 10.0, "Mercado"))
        assertEquals(1, quantosParecidos(l, l[0]))
        val ensinou = l.map { if (it.id == l[0].id) ensinarNatureza(it, Natureza.VARIA, true, 100) else it }
        assertEquals(l[1], ensinou[1]); assertEquals(Natureza.VARIA, nat(ensinou)[l[1].id])
        // chegou outro pelo banco: já vem no lugar
        val novo = tx("2027-01-10", "Pix Pagtudo 77", 70.0, "Outros"); assertEquals(Natureza.VARIA, nat(ensinou + novo)[novo.id])
        // a decisão mais nova vale para todos; "só este" não ensina ninguém e não é mudado pela regra
        val so = ensinarNatureza(ensinou[1], Natureza.EVENTUAL, false, 200); val l2 = listOf(ensinou[0], so, ensinou[2]); assertEquals(listOf("v", "e"), l2.take(2).map { nat(l2).getValue(it.id).cod })
        val l3 = l2.map { if (it.id == l[0].id) ensinarNatureza(it, Natureza.FORA, true, 300) else it }; assertEquals(listOf("x", "e"), l3.take(2).map { nat(l3).getValue(it.id).cod })
        assertEquals(l[0], voltarNatureza(l3[0], l[0]))
    }
    @Test fun copiaAMaoSaiEOBancoFica() {
        val b = tx("2026-12-04", "RESTAURANTE X", 128.0, "Restaurantes"); val mao = tx("2026-12-05", "Confraternização", 128.0, "Restaurantes", false); val longe = tx("2026-12-08", "Confraternização", 128.0, "Restaurantes", false)
        val outraCat = tx("2026-12-04", "Presente", 128.0, "Lazer", false); val segunda = tx("2026-12-04", "Jantar", 128.0, "Mercado", false)
        val r = nat(listOf(b, mao, longe, outraCat)); assertEquals(listOf("v", "x", "v", "v"), listOf(b, mao, longe, outraCat).map { r.getValue(it.id).cod })
        assertEquals("o banco já trouxe o mesmo gasto", montarMesa(listOf(b, mao), emptyList(), hoje).gastos.first { it.id == mao.id }.por)
        assertEquals(1, copiasDoBanco(listOf(b, mao, segunda)).size) // um do banco cobre um só
        val ele = ensinarNatureza(mao, Natureza.VARIA, false, 1); assertEquals(Natureza.VARIA, nat(listOf(b, ele))[mao.id]) // ele disse que são dois gastos
    }
    @Test fun pagamentoDeContaNaoSomaDuasVezes() {
        val luz = conta("b1", "Energia", 142.3, 15); val al = conta("b2", "Aluguel", 1200.0, 5, "Moradia")
        val p1 = tx("2026-12-16", "ENERGIA PAULISTA SA", 151.2, "Contas"); val p2 = tx("2026-12-04", "PIX ENVIADO JOSE", 1200.0, TRANSF); val outro = tx("2026-12-15", "Mercadinho", 142.3, "Mercado")
        val feita = tx("2026-12-15", "Energia", 151.2, "Contas", false, "bill" to "b1@2026-12")
        val m = montarMesa(listOf(p1, p2, outro, feita), listOf(luz, al), hoje); val g = m.gastos.associateBy { it.id }
        assertEquals(listOf("f", "f", "v", "x"), listOf(p1, p2, outro, feita).map { g.getValue(it.id).nat.cod }); assertEquals("b1", g.getValue(p1.id).conta)
        assertEquals(151.2, m.fixos.first { it.id == "b1" }.noMes("2026-12")); assertEquals(142.3, m.fixos.first { it.id == "b1" }.noMes("2027-01"))
        // conta cancelada: o que foi pago depois aparece como eventual, não some
        val tarde = tx("2027-01-05", "ALUGUEL JOSE", 1200.0, "Moradia", true); val c2 = cancelarConta(al.com("chaves" to mapOf(chaveDescricao("ALUGUEL JOSE") to 1)), hoje)
        assertEquals("2026-12", c2.txt("ate")); assertEquals(Natureza.EVENTUAL, nat(listOf(tarde), listOf(c2))[tarde.id])
    }
    @Test fun ondeCadaContaMora() {
        val mensal = conta("a", "Internet", 99.9, 13, mais = arrayOf("futuro" to mapOf("x" to 1))); var c = gravarConta(emptyList(), emptyList(), mensal); assertEquals(listOf(1, 0), listOf(c.bills.size, c.fixos.size))
        c = gravarConta(c.bills, c.fixos, cancelarConta(c.bills[0], hoje)); assertEquals(listOf(0, 1), listOf(c.bills.size, c.fixos.size)); assertNotNull(c.fixos[0]["futuro"])
        c = gravarConta(c.bills, c.fixos, reativarConta(c.fixos[0])); assertEquals(listOf(1, 0), listOf(c.bills.size, c.fixos.size)); assertTrue(igual(mensal, c.bills[0]))
        assertFalse(moraEmBills(conta("i", "IPTU", 468.0, 10, "Moradia", "cada" to "ano", "quando" to 3))); assertFalse(moraEmBills(parcelar(mensal, "2027-01", 3)))
        // dois aparelhos: um cancelou, o outro mudou o preço na lista velha. A conta aparece uma vez, cancelada
        val cruzadas = contasFixas(listOf(mensal.com("amount" to 120)), listOf(cancelarConta(mensal, hoje))); assertEquals(listOf("2026-12"), cruzadas.map { it.txt("ate") })
        val iptu = conta("i", "IPTU", 468.0, 10, "Moradia", "cada" to "ano", "quando" to 3); assertTrue(venceNoMes(iptu, "2027-03")); assertFalse(venceNoMes(iptu, "2027-01")); assertEquals(39.0, fixoDe(iptu).porMes)
    }
    @Test fun precoPorMes() {
        val c = mudarPreco(conta("a", "IA", 99.0, 22, "Assinaturas"), 219.0, "2026-12-10", "2026-09-09"); assertEquals(219.0, c.valor)
        val f = fixoDe(c); assertEquals(listOf(99.0, 99.0, 99.0, 219.0, 219.0), listOf("2026-09", "2026-10", "2026-11", "2026-12", "2027-01").map(f::noMes))
        val d = fixoDe(mudarPreco(c, 250.0, "2027-02-01", "2026-09-09")); assertEquals(listOf(99.0, 219.0, 219.0, 250.0), listOf("2026-11", "2026-12", "2027-01", "2027-02").map(d::noMes)); assertEquals(c, mudarPreco(c, 219.0, hoje, "2026-09-09"))
    }
    @Test fun oQueSeRepete() {
        fun mes(desc: String, vararg v: Pair<String, Double>, cat: String = "Outros") = v.map { tx(it.first, desc, it.second, cat) }
        val l = mes("Pix PAGTUDO", "2026-10-28" to 59.9, "2026-11-18" to 64.9, "2026-12-21" to 62.9) + mes("Café", "2026-11-02" to 17.5, "2026-12-03" to 42.0, cat = "Restaurantes") + // valor varia
            mes("Corrida", "2026-11-02" to 20.0, "2026-11-09" to 20.5, "2026-12-02" to 21.0, cat = "Transporte") + mes("Clube", "2026-09-12" to 79.0, "2026-10-12" to 79.0) + // costume; parou de vir
            mes("Loja (3/10)", "2026-12-20" to 50.0, cat = "Compras") + mes("Loja (2/10)", "2026-11-20" to 50.0, cat = "Compras") + mes("Seguro", "2026-01-10" to 600.0, "2027-01-08" to 640.0)
        val s = acharRepetidos(l, emptyList(), emptySet(), hoje); assertEquals(setOf("pixpagtudo", "loja/10", "seguro"), s.map { it.chave }.toSet())
        val pag = s.first { it.chave == "pixpagtudo" }; assertEquals(62.9, pag.valor); assertEquals(21, pag.dia); assertEquals(3, pag.meses.size)
        val c = contaDaSugestao(pag, "novo", 5, "Jogo", "Lazer"); assertTrue(moraEmBills(c)); assertTrue(acharRepetidos(l, listOf(c), emptySet(), hoje).none { it.chave == "pixpagtudo" })
        assertEquals(setOf("f"), montarMesa(l, listOf(c), hoje).gastos.filter { it.desc == "Pix PAGTUDO" }.map { it.nat.cod }.toSet())
        val p = contaDaSugestao(s.first { it.parcelas == 10 }, "p", 5); assertEquals("2026-10" to "2027-07", p.txt("desde") to p.txt("ate")); assertFalse(moraEmBills(p)); assertEquals(Natureza.FIXO, nat(l, listOf(p))[l.first { it.txt("desc") == "Loja (3/10)" }.id])
        assertTrue(s.first { it.chave == "seguro" }.anual); assertEquals(1, contaDaSugestao(s.first { it.anual }, "s", 5).int("quando"))
        assertTrue(acharRepetidos(l, emptyList(), ajustesFinancas(dispensar(emptyList(), "pixpagtudo")).dispensadas, hoje).none { it.chave == "pixpagtudo" })
        // corrigir para "varia" depois de confirmar solta os lançamentos da conta
        val solto = l.map { if (it.id == l[0].id) ensinarNatureza(it, Natureza.VARIA, true, 9) else it }; assertEquals(Natureza.VARIA, nat(solto, listOf(c))[l[1].id])
    }
    @Test fun ajustes() {
        assertEquals(TETO_PADRAO, ajustesFinancas(emptyList()).teto); var a = ajustar(emptyList(), "agenda", "padrao" to "x"); a = ajustar(a, "financas", "teto" to 3200, "plano" to mapOf("Lazer" to 100.0)); a = ajustar(a, "financas", "meta" to 50000)
        val f = ajustesFinancas(a); assertEquals(listOf(3200.0, 50000.0), listOf(f.teto, f.meta)); assertEquals(mapOf("Lazer" to 100.0), f.plano); assertEquals("x", a.first { it.id == "agenda" }.txt("padrao")); assertNull(ajustesFinancas(ajustar(a, "financas", "plano" to null)).plano)
    }
}
