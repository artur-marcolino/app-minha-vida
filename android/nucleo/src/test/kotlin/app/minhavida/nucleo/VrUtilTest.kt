package app.minhavida.nucleo

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.*

/** A recarga no último dia útil do mês: igual ao servidor (tools/paridade-vr.mjs) e certa nos casos conferidos no calendário. */
class VrUtilTest {
    private fun JsonElement.t() = jsonPrimitive.content
    private fun reg(id: String, dia: String, valor: Double) = registroVr(id, valor, dia, "Almoço")
    private fun util(inicio: String, vararg r: JsonObject) = listOf(objeto("id" to "ajustes", "valor" to 1800, "recarga" to "util", "acumula" to true, "inicio" to inicio)) + r
    private fun comida(dia: String, valor: Double) = Gasto("g$dia$valor", dia, "Feira", valor, "Mercado", Natureza.VARIA, doBanco = true)

    @Test fun diasUteisIguaisAosDoServidor() {
        val l = casos("vr-dias"); assertEquals(121, l.size)
        for (c in l) { val ano = c.int("ano"); assertEquals(c["feriados"]!!.jsonArray.map { it.t() }, feriadosNacionais(ano), "$ano"); assertEquals(c["ultimos"]!!.jsonArray.map { it.t() }, (1..12).map { ultimoDiaUtil("%04d-%02d".format(ano, it)) }, "$ano") }
    }
    @Test fun casosConferidosNoCalendario() {
        val certo = listOf(
            "2026-11-30", "2026-12-31", "2027-12-31", "2027-01-29", "2027-05-31", "2027-10-29", // segunda, quinta, sexta, e mês que termina no domingo
            "2022-12-30", "2028-12-29", "2023-12-29", // o ano termina no fim de semana
            "2017-02-24", "2022-02-25", "2028-02-25", "2033-02-25", "2025-02-28", // Carnaval no fim de fevereiro; em 2025 foi em março
            "2018-03-29", "2024-03-28", "2029-03-29", "2027-03-31", // Sexta-feira Santa no fim de março; em 2027 cai dia 26
            "2018-05-30", "2029-05-30", // Corpus Christi em 31 de maio
        )
        for (d in certo) assertEquals(d, ultimoDiaUtil(d.take(7)))
        assertEquals(listOf("2026-04-05", "2027-03-28", "2038-04-25", "2008-03-23"), listOf(2026, 2027, 2038, 2008).map(::pascoa)); assertFalse("2023-11-20" in feriadosNacionais(2023)); assertTrue("2024-11-20" in feriadosNacionais(2024)); assertTrue(ehDiaUtil("2027-02-10")) // Cinzas
        // entre duas recargas há pelo menos 24 dias: é o que garante que as corrigidas não trocam de ordem
        val a = ajustesVr(util("2026-01-01"), "2026-01-01"); val todas = (1990..2110).flatMap { y -> (1..12).map { recargaDaRegra(a, "%04d-%02d".format(y, it)) } }; assertEquals(24, todas.zipWithNext { x, y -> diasEntre(x, y) }.min())
    }
    @Test fun mesmaContaDoServidor() {
        var viradas = 0; var pedidos = 0; var corrigidos = 0
        for ((i, c) in casos("vr-util").withIndex()) {
            val vr = c["vr"]!!.jsonArray.map { it.jsonObject }; val hoje = c.txt("hoje"); val e = c["v"]!!.jsonObject; val v = vale(vr, emptyList(), hoje)!!; val a = ajustesVr(vr, hoje); val q = "caso $i"
            assertEquals(listOf("mes", "de", "ate", "estado").map { e.txt(it) }, listOf(v.mes, v.de, v.ate, v.estado.name.lowercase()), q); assertEquals(e.int("faltam"), v.faltam, q); assertEquals(e.sim("pedirSaldo"), v.pedirSaldo, q)
            for ((k, x) in listOf("credito" to v.credito, "saldo" to v.saldo, "ritmo" to v.ritmo, "chance" to v.chance, "vrMes" to v.vrMes)) assertTrue(abs(e.num(k)!! - x) <= 1e-9 * max(1.0, abs(x)), "$q $k ${e.num(k)} $x")
            assertEquals(e["ciclos"]!!.jsonArray.map { y -> y.jsonArray.let { "${it[0].t()} ${it[1].t()} ${it[2].t()} ${it[3].jsonPrimitive.double} ${it[4].jsonPrimitive.double}" } }, v.ciclos.map { "${it.mes} ${it.de} ${it.ate} ${it.credito} ${it.saldo}" }, q)
            assertEquals(c["recargas"]!!.jsonArray.map { it.t() }, (1..12).map { recargaReal(a, "${hoje.take(4)}-%02d".format(it)) }, q); assertEquals(c.txt("mesDito"), mesDaRecarga(a, c.txt("dito")).orEmpty(), q)
            assertTrue(v.de <= hoje && hoje < v.ate, q); assertTrue(v.ciclos.zipWithNext().all { (x, y) -> x.ate == y.de && x.de < y.de && somaMes(x.mes, 1) == y.mes }, q)
            if (v.de == hoje) viradas++; if (v.pedirSaldo) pedidos++; if (a.datas.any { (m, d) -> recargaReal(a, m) == d }) corrigidos++
        }
        assertTrue(viradas > 15 && pedidos > 15 && corrigidos > 30, "$viradas $pedidos $corrigidos")
    }

    @Test fun oDeDezembroCaiEm30DeNovembro() {
        val l = util("2026-11-30", reg("1", "2026-11-29", 10.0), reg("2", "2026-11-30", 20.0), reg("3", "2026-12-30", 30.0), reg("4", "2026-12-31", 40.0)); fun v(d: String) = vale(l, emptyList(), d)!!
        assertEquals(listOf("2026-11", "2026-12", "2026-12", "2027-01"), listOf("2026-11-29", "2026-11-30", "2026-12-30", "2026-12-31").map { v(it).mes }); assertEquals(listOf("2026-11-30", "2026-12-31"), v("2026-12-15").let { listOf(it.de, it.ate) }); assertEquals(1, v("2026-12-30").faltam)
        assertEquals(1750.0, v("2026-12-30").saldo); assertEquals(1750.0, v("2026-12-31").veio); assertEquals("VR de dezembro", nomeDoVr("2026-12", "2026-12-30")); assertEquals("VR de janeiro de 2027", nomeDoVr("2027-01", "2026-12-31")); assertEquals("no último dia útil do mês", ajustesVr(l, "2026-12-01").texto())
    }
    @Test fun umaRecargaSoCaiuOutroDia() {
        val l = util("2026-11-30", reg("1", "2026-12-30", 30.0)); val c = corrigirRecarga(l, "2026-12-30", "2026-12-30")!!
        assertEquals("""{"2026-12":"2026-12-30"}""", c[0]["datas"].toString()); val v = vale(c, emptyList(), "2026-12-30")!!; assertEquals(listOf("2027-01", "2026-12-30", "2027-01-29"), listOf(v.mes, v.de, v.ate)); assertEquals(1800.0 + 1800.0 - 30.0, v.saldo)
        assertEquals("2026-12", vale(c, emptyList(), "2026-12-29")!!.mes); assertEquals("2026-12-30", vale(c, emptyList(), "2026-12-29")!!.ate) // antes do dia, o app já sabe
        assertEquals(listOf("2027-01-29", "2027-02-26"), listOf("2027-01", "2027-02").map { recargaReal(ajustesVr(c, "2027-01-02"), it) }) // a regra continua
        assertEquals(l, corrigirRecarga(c, "2026-12-31", "2027-01-05")); assertEquals("2026-12", mesDaRecarga(ajustesVr(l, "2027-01-04"), "2027-01-04")); assertNull(corrigirRecarga(l, "2027-01-11", "2027-01-11")); assertNull(corrigirRecarga(l, "2027-02-31", "2027-01-11")); assertNull(corrigirRecarga(listOf(reg("1", "2026-12-30", 1.0)), "2026-12-30", "2026-12-30"))
        // a do dia 1º que caiu no mês anterior
        val fixo = corrigirRecarga(ajustarVr(util("2026-10-01"), "2026-12-01", recarga = 1), "2026-12-31", "2026-12-31")!!; assertEquals("""{"2027-01":"2026-12-31"}""", fixo[0]["datas"].toString()); vale(fixo, emptyList(), "2026-12-31")!!.let { assertEquals(listOf("2027-01", "2026-12-31", "2027-02-01"), listOf(it.mes, it.de, it.ate)) }
    }
    @Test fun trocarDeRegra() {
        var l = ajustarVr(listOf(reg("1", "2026-12-28", 32.0)), "2026-12-28", valor = 1800.0, ultimoDiaUtil = true); assertEquals("util", l.first { it.id == "ajustes" }.txt("recarga")); assertTrue(ajustesVr(l, "2026-12-28").sabeRecarga)
        l = ajustarVr(l, "2026-12-28", recarga = 5); assertEquals(5, ajustesVr(l, "2026-12-28").recarga); assertFalse(ajustesVr(l, "2026-12-28").util); assertEquals("todo dia 5", ajustesVr(l, "2026-12-28").texto()); assertEquals("2026-12", vale(l, emptyList(), "2026-12-28")!!.mes)
        l = ajustarVr(l, "2026-12-28", acumula = false); assertEquals(5, ajustesVr(l, "2026-12-28").recarga)
    }
    /** A regra vai gravada antes de ele abrir o app: o app não pergunta o dia, mas ainda pede o saldo. */
    @Test fun pedeOSaldoNaPrimeiraVez() {
        val l = util("2026-12-28"); val v = vale(l, emptyList(), "2026-12-28")!!; assertTrue(v.pedirSaldo); assertTrue(vale(l, emptyList(), "2027-01-03")!!.pedirSaldo) // só abriu depois da virada: a sobra do ciclo que ele não registrou também é chute
        val c = acertarVr(l, "s", v, 410.0, "2026-12-28"); vale(c, emptyList(), "2026-12-28")!!.let { assertFalse(it.pedirSaldo); assertEquals(410.0, it.saldo) }; val igual = acertarVr(l, "s", v, 1800.0, "2026-12-28"); assertEquals(l.size, igual.size); assertFalse(vale(igual, emptyList(), "2026-12-28")!!.pedirSaldo)
        assertFalse(vale(util("2026-11-30"), emptyList(), "2026-12-02")!!.pedirSaldo) // começou no dia da recarga: começou cheio mesmo
    }
    /** "Passou do VR": um número é do mês do calendário (é o que conta no teto), o outro é do ciclo. Nenhum gasto some nem conta duas vezes. */
    @Test fun passouDoVrNaoMisturaOsPeriodos() {
        val l = util("2026-11-30", reg("1", "2026-12-10", 1800.0)); val g = listOf(comida("2026-11-29", 1.0), comida("2026-11-30", 2.0), comida("2026-12-05", 4.0), comida("2026-12-10", 8.0), comida("2026-12-31", 16.0), comida("2027-01-02", 32.0)); fun v(d: String) = vale(l.filter { it.txt("dia") <= d }, g.filter { it.dia <= d }, d)!!
        assertEquals(listOf(28.0, 32.0), listOf(v("2026-12-31").foraMes, v("2027-01-02").foraMes)); assertEquals(3.0, v("2026-11-30").foraMes); assertEquals(g.sumOf { it.valor }, v("2026-11-30").foraMes + v("2026-12-31").foraMes + v("2027-01-02").foraMes) // meses do calendário: a soma fecha
        assertEquals(listOf(2.0, 6.0, 8.0, 16.0, 48.0), listOf("2026-11-30", "2026-12-05", "2026-12-30", "2026-12-31", "2027-01-02").map { v(it).fora }) // do ciclo: desde a recarga, ou desde que acabou (dia 10)
        assertEquals(listOf("2027-01", 28.0), v("2026-12-31").let { listOf(it.mes, it.foraMes) }) // 31/12: o ciclo já é o de janeiro, a comida do mês ainda é a de dezembro
    }
    /** O custo de vida e o teto não olham o VR: a regra da recarga não pode mudar nada neles. */
    @Test fun custoContinuaPorMesDoCalendario() {
        val tx = (0 until 75).map { objeto("id" to "t$it", "type" to "out", "desc" to "Feira $it", "amount" to 10 + it % 7, "cat" to if (it % 3 == 0) "Lazer" else "Mercado", "date" to somaDias("2026-10-18", it), "imp" to "p:$it") }
        val m = montarMesa(tx, emptyList(), "2026-12-31"); val c = Custo(m); val f = fechamento(m); val dez = tx.filter { it.txt("date").startsWith("2026-12") && it.txt("cat") == "Mercado" }.sumOf { it.num("amount")!! }
        assertEquals(dez, saiuDe(m, c, f, "Mercado", "2026-12")); assertEquals(dez, vale(util("2026-11-30"), m.gastos, "2026-12-31")!!.foraMes); assertEquals(vale(util("2026-11-30"), m.gastos, "2026-12-31")!!.foraMes, vale(ajustarVr(util("2026-11-30"), "2026-12-31", recarga = 5), m.gastos, "2026-12-31")!!.foraMes)
    }
    @Test fun `duas correções sem rede em dois aparelhos ficam as duas`() = runTest {
        val sv = ServidorFalso(); val a = Sincronia(sv, Memoria()); val b = Sincronia(sv, Memoria()); a.mudar("vr") { objeto("items" to util("2026-11-30")) }; a.sincronizar(); b.sincronizar()
        a.mudarItens("vr") { corrigirRecarga(it, "2026-12-30", "2026-12-30")!! }; b.mudarItens("vr") { corrigirRecarga(it, "2027-01-28", "2027-01-28")!! }; a.sincronizar(); b.sincronizar(); a.sincronizar()
        for (s in listOf(a, b)) assertEquals(mapOf("2026-12" to "2026-12-30", "2027-01" to "2027-01-28"), ajustesVr(s.docs.value["vr"]!!["items"]!!.jsonArray.map { it.jsonObject }, "2027-01-28").datas)
    }
}
