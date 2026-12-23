package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.time.LocalDate
import java.util.Base64
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Paridade com o app web (casos de tools/paridade-financas.mjs) e as regras que só existem aqui. */
class FinancasTest {
    private fun JsonObject.objs(k: String) = this[k]!!.jsonArray.map { it.jsonObject }
    private fun JsonObject.txts(k: String) = this[k]!!.jsonArray.map { it.jsonPrimitive.content }
    private fun JsonObject.dia(k: String) = LocalDate.parse(txt(k))
    private fun perto(e: Double, v: Double, m: String) = assertTrue(abs(e - v) <= 1e-9 * max(1.0, abs(e)), "$m: esperado $e, veio $v")
    private val ZERO_NEGATIVO = Regex("-R\\$\u00a00,00")

    @Test fun numero() {
        for (c in casos("fin-num")) {
            val v = c.txt("v"); val d = c["d"]!!.jsonObject; val l = lerValor(v)
            assertEquals(c.num("a"), numExtrato(v) + 0.0, "«$v»"); assertEquals(c.num("o"), numExtrato(v, true) + 0.0, "ofx «$v»")
            assertEquals(d.num("v"), l.valor, "digitado «$v»"); assertEquals(d.txt("e"), l.erro.orEmpty(), "erro «$v»"); assertEquals(c.txt("c"), lerValor(v, false).erro.orEmpty())
        }
    }
    @Test fun dinheiroComoNoNavegador() {
        for (c in casos("fin-dinheiro")) { val v = c.num("v")!!
            assertEquals(c.txt("r").replace(ZERO_NEGATIVO, "R$\u00a00,00"), dinheiro(v), "$v")
            assertEquals(c.txt("p1").removePrefix("-0%").ifEmpty { "0%" }, porcento(v), "$v"); assertEquals(c.txt("p2").replace("-0,00%", "0,00%"), porcento(v, 2, 2), "$v")
        }
        assertEquals("R$\u00a00,00", dinheiro(null)); assertEquals("12345678,90", valorParaEditar(12345678.9)); assertEquals("12,00", valorParaEditar(12.0)); assertEquals("0,125", valorParaEditar(0.125))
    }
    @Test fun categorias() { for (c in casos("fin-categoria")) { assertEquals(c.txt("r"), categoriaDe(c.txt("d"), c.txt("t")), c.txt("d")); assertEquals(c.txt("k"), chaveDescricao(c.txt("d")), c.txt("d")) } }

    @Test fun mes() {
        for (c in casos("fin-mes")) {
            val s = somas(c.objs("tx"), c.txt("m")); val e = c["somas"]!!.jsonObject
            assertEquals(e.num("i"), s.entradas); assertEquals(e.num("o"), s.saidas); assertEquals(e.num("b"), s.saldo)
            assertEquals(c["cats"]!!.jsonArray.map { it.jsonArray[0].jsonPrimitive.content to it.jsonArray[1].jsonPrimitive.double }, gastosPorCategoria(c.objs("tx"), c.txt("m")))
            assertEquals(c.txts("venc"), c.objs("bills").map { vencimento(it, c.txt("m")) })
        }
    }
    @Test fun pagarEDesfazer() {
        for (c in casos("fin-pagar")) {
            val bills = c.objs("bills"); val conta = bills.first { it.id == c.txt("id") }; val m = c.txt("m"); val on = c.sim("on"); val r = c["r"]!!.jsonObject
            assertTrue(igual(r["bills"], JsonArray(marcarConta(bills, conta.id, m, on))), "contas $c")
            assertTrue(igual(r["tx"], JsonArray(lancarConta(c.objs("tx"), conta, m, on, c.dia("h"), "u1"))), "lançamentos $c")
        }
    }
    @Test fun editarEAprender() {
        for (c in casos("fin-editar")) {
            val e = salvarLancamento(c.objs("tx"), c.txt("id"), c["d"]!!.jsonObject)
            assertTrue(igual(c["r"], JsonArray(e.lista)), "$c\nveio ${e.lista}")
            for ((id, cat) in e.parecidos) voltarParecidos(e.lista, e.parecidos).first { it.id == id }.let { assertEquals(cat, it.txt("cat")); assertEquals(1, it.int("man")) }
        }
    }
    @Test fun frequentes() { for (c in casos("fin-frequentes")) for ((k, t) in listOf("i" to "in", "o" to "out")) assertEquals(c.txts(k), categoriasFrequentes(c.objs("tx"), t, c.dia("h"))) }

    @Test fun extrato() {
        var linhas = 0
        for (c in casos("fin-extrato")) {
            val x = lerExtrato(textoDoArquivo(Base64.getDecoder().decode(c.txt("b"))), c.sim("card"), c.txts("tem").map { objeto("imp" to it) })
            assertEquals(!c.sim("semColuna"), x.colunas)
            assertEquals(c.objs("r").map { LinhaExtrato(it.txt("key"), it.txt("type"), it.num("amount")!!, it.txt("desc"), it.txt("date"), it.txt("cat"), it.sim("dup")) }, x.linhas)
            linhas += x.linhas.size
        }
        assertTrue(linhas > 50)
    }
    @Test fun importarNaoDuplica() {
        val csv = "Data;Valor;Descrição\n19/12/2026;-10,00;Pix\n25/13/2026;-5;Data impossível\n20/12/2026;30;Estorno"
        val x = lerExtrato(csv, false, emptyList()); assertEquals(1, x.estranhas); assertEquals(2, x.novas.size)
        val um = importarExtrato(emptyList(), x.novas, listOf("a", "b"))
        assertEquals(listOf("k:2026-12-19|-10|Pix", "k:2026-12-20|30|Estorno"), um.map { it.txt("imp") }); assertEquals(10.0, um[0].num("amount")); assertEquals("out", um[0].txt("type"))
        assertTrue(lerExtrato(csv, false, um).novas.isEmpty())
        // chegou pela sincronização entre a prévia e o toque em Importar
        assertEquals(um, importarExtrato(um, x.novas, listOf("c", "d")))
    }

    @Test fun banco() {
        for (c in casos("fin-banco")) {
            val b = c["b"]!!.jsonObject; val p = patrimonio(b); val t = c["tot"]!!.jsonObject
            perto(t.num("c")!!, p.contas, "contas"); perto(t.num("k")!!, p.cartoes, "cartões"); perto(t.num("i")!!, p.investido, "investido"); perto(t.num("p")!!, p.total, "total")
            assertEquals(c.txt("prox"), proximoVencimento(c.txt("venc"), c.dia("h"))?.iso.orEmpty(), c.txt("venc") + " em " + c.txt("h"))
            val novo = pularNoBanco(b, c.txts("chaves"), c.sim("on"))
            assertEquals(c.txts("skip"), novo.txts("skip")); assertEquals(b["items"], novo["items"])
        }
    }
    @Test fun avisos() {
        assertTrue(avisosBanco(null, null).isEmpty())
        val b = objeto("err" to "fora", "con" to listOf(objeto("status" to "UPDATED"), objeto("status" to "LOGIN_ERROR", "banco" to "XP", "erro" to "senha")))
        assertEquals(listOf("A última busca no banco falhou: fora", "A conexão XP precisa ser renovada na Pluggy: senha."), avisosBanco(b, null)); assertEquals("x", avisosBanco(b, "x")[0])
        assertEquals("agora", haQuanto(1000, 2000)); assertEquals("há 5 min", haQuanto(1, 300_001)); assertEquals("há 2 h", haQuanto(1, 7_200_001)); assertEquals("", haQuanto(0, 5))
        assertTrue(faturaPaga(objeto("total" to 100, "pago" to 99.995))); assertFalse(faturaPaga(objeto("total" to 100, "pago" to 50))); assertNull(proximoVencimento("", LocalDate.of(2026, 1, 1)))
    }

    private fun ponto(e: JsonArray, i: Int, p: Ponto, m: String) {
        fun n(k: Int) = (e[i + k] as JsonPrimitive).doubleOrNull
        assertEquals(e[i].jsonPrimitive.content, p.d.iso, m); perto(n(1)!!, p.liquido, "$m líquido"); perto(n(2)!!, p.bruto, "$m bruto"); perto(n(3)!!, p.ir, "$m IR")
        if (e.size > i + 4) { perto(n(4)!!, p.iof, "$m IOF"); assertEquals(n(5), p.aliquota, "$m alíquota"); assertEquals(n(6) == null, p.ganho == null, m); n(6)?.let { perto(it, p.ganho!!, "$m ganho") }; assertEquals(n(7)?.toInt(), p.dias, "$m dias") }
    }
    @Test fun impostoEPrevisao() {
        var comIof = 0; var comQueda = 0
        for ((i, c) in casos("fin-investimentos").withIndex()) {
            val h = c.dia("h"); val prev = Previsao(Taxas(c["t"]!!.jsonObject), c.sim("foco"), h); val l = c.objs("l").map(::Investimento); val x = l[0]; val m = "caso $i ${c["l"]!!.jsonArray[0]}"
            ponto(c["agora"]!!.jsonArray, 0, x.agora(h), m)
            val d = prev.de(x); assertEquals(c.txt("fim"), d.fim.iso, m); assertEquals(c.int("npts"), d.pontos.size, m)
            c["pts"]!!.jsonArray.forEachIndexed { j, p -> ponto(p.jsonArray, 0, d.pontos[j * 5], "$m ponto ${j * 5}") }
            assertEquals(c["quedas"]!!.jsonArray.map { it.jsonArray[0].jsonPrimitive.content to it.jsonArray[1].jsonPrimitive.double }, d.quedas.map { it.d.iso to it.aliquota }, m)
            val ms = c["ms"]!!.jsonArray; assertEquals(ms.map { it.jsonArray[0].jsonPrimitive.content }, d.marcos.map { it.rotulo }, m)
            ms.forEachIndexed { j, p -> ponto(p.jsonArray, 1, d.marcos[j].p, "$m marco $j") }
            val cart = prev.carteira(l); val ec = c["cart"]!!.jsonArray; assertEquals(ec.size, cart.size, m); ec.forEachIndexed { j, p -> ponto(p.jsonArray, 0, cart[j], "$m carteira $j") }
            perto(c.num("ano")!!, prev.em(x, h.plusDays(365)).liquido, "$m em 1 ano")
            for ((k, per) in listOf("1m" to Periodo.MES, "6m" to Periodo.SEMESTRE, "1a" to Periodo.ANO)) {
                val e = c["evo"]!!.jsonObject[k]!!.jsonArray; val v = prev.evolucao(l, per); assertEquals(e.map { it.jsonArray[0].jsonPrimitive.content }, v.map { it.d.iso }, "$m $k")
                e.forEachIndexed { j, p -> perto(p.jsonArray[1].jsonPrimitive.double, v[j].liquido, "$m $k $j") }
            }
            if (d.pontos.any { it.iof > 0 }) comIof++; if (d.quedas.isNotEmpty()) comQueda++
        }
        assertTrue(comIof > 5 && comQueda > 5, "os casos precisam passar pelo IOF ($comIof) e pela queda do IR ($comQueda)")
    }
}
