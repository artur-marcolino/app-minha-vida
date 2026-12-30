package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Custo de vida, fechamento, fazer caber e projeção: o mesmo resultado do protótipo (tools/paridade-prototipo.mjs). */
class FinancasCustoTest {
    private fun JsonElement?.n() = (this as JsonPrimitive).double
    private fun perto(e: Double, v: Double, m: String) = assertTrue(abs(e - v) <= 1e-9 * max(1.0, abs(e)), "$m: esperado $e, veio $v")
    private fun nats(a: JsonArray) = a.map { it.jsonObject }
    private fun mesa(d: JsonObject) = Mesa(d.txt("hoje"), d.txt("inicio"), d.num("renda")!!, nats(d["tx"]!!.jsonArray).map { Gasto(it.id, it.txt("dia"), it.txt("desc"), it.num("valor")!!, it.txt("cat"), Natureza.de(it.txt("nat"))!!) },
        nats(d["fixos"]!!.jsonArray).map { f -> Fixo(f.id, f.txt("nome"), f.txt("cat"), f.num("valor")!!, f.int("dia", 1), f.txt("cada") == "ano", ate = f.txt("ate"), hist = f["hist"].obj()?.mapValues { it.value.n() }.orEmpty()) })

    @Test fun custoFechamentoECaber() {
        var curtos = 0; var longos = 0; val alavancas = HashSet<String>(); var visoes = 0
        for ((i, c) in casos("proto-custo").withIndex()) {
            val m = mesa(c["D"]!!.jsonObject); val e = c["custo"]!!.jsonObject; val v = Custo(m); val q = "caso $i"
            assertEquals(e.sim("pouco"), v.pouco, q); assertEquals(e["meses"]!!.jsonArray.map { it.jsonPrimitive.content }, v.meses, q)
            for ((k, x) in listOf("total" to v.total, "fixo" to v.fixo, "vari" to v.vari, "eventual" to v.eventual, "sobra" to v.sobra)) perto(e.num(k)!!, x, "$q $k")
            e["faixa"]!!.jsonArray.let { perto(it[0].n(), v.menor, "$q menor"); perto(it[1].n(), v.maior, "$q maior") }
            assertEquals(e.txt("parcial").ifEmpty { null }, v.parcial?.mes, q); assertEquals(e.int("semLugar"), v.semLugar.size); assertEquals(e.int("fora"), v.fora.size)
            val cs = e["cats"]!!.jsonArray; assertEquals(cs.map { it.jsonArray[0].jsonPrimitive.content }, v.categorias.map { it.nome }, q)
            cs.forEachIndexed { j, x -> val a = x.jsonArray; val g = v.categorias[j]; listOf(g.fixo, g.vari, g.total, g.menor, g.maior).forEachIndexed { k, y -> perto(a[k + 1].n(), y, "$q ${g.nome} $k") }
                a[6].jsonArray.forEachIndexed { k, p -> assertEquals(p.jsonArray[0].jsonPrimitive.contentOrNull, g.meses[k].first); perto(p.jsonArray[1].n(), g.meses[k].second, "$q ${g.nome} mês $k") } }
            val h = e["hist"]!!.jsonArray; assertEquals(h.size, v.hist.size, q); h.forEachIndexed { j, x -> val a = x.jsonArray; val y = v.hist[j]; assertEquals(a[0].jsonPrimitive.content, y.mes); perto(a[1].n(), y.total, "$q $j"); perto(a[2].n(), y.vari, "$q $j"); perto(a[3].n(), y.eventual, "$q $j") }
            if (v.pouco) curtos++; if (v.hist.size >= 6) longos++

            c["fecha"].obj()?.let { f -> val x = fechamento(m); perto(f.num("baixo")!!, x.baixo, "$q baixo"); perto(f.num("meio")!!, x.meio, "$q meio"); perto(f.num("alto")!!, x.alto, "$q alto"); perto(f.num("falta")!!, x.falta, "$q falta")
                f["feito"]!!.jsonArray.also { assertEquals(it.size, x.feito.size, q) }.forEachIndexed { j, y -> perto(y.n(), x.feito[j], "$q feito $j") }
                f["meioDia"]!!.jsonArray.let { a -> val d = x.faixa[x.faixa.size shr 1]; assertEquals(a[0].n().toInt(), d.dia); perto(a[1].n(), d.baixo, q); perto(a[2].n(), d.meio, q); perto(a[3].n(), d.alto, q) }
                val teto = c["caber"].obj()!!.num("teto")!!; listOf(teto, f.num("meio")!!, f.num("alto")!!).forEachIndexed { j, t -> perto(f["chance"]!!.jsonArray[j].n(), x.chance(t), "$q chance $j") }
                for (o in nats(c["visao"]!!.jsonArray)) { visoes++; val mes = o.txt("mes").ifEmpty { null }; val k = coluna(m, v, x, teto, mes); perto(o.num("total")!!, k.total, "$q coluna $mes"); perto(o.num("ev")!!, k.eventual, "$q coluna $mes")
                    val itens = o["itens"]!!.jsonArray.map { it.jsonArray }; val por = k.pedacos.associateBy { it.cat }
                    for (a in itens) { val p = por.getValue(a[0].jsonPrimitive.content); perto(a[1].n(), p.cheio, "$q coluna $mes ${p.cat}"); perto(a[2].n(), p.claro, "$q coluna $mes ${p.cat}") }
                    listOf("Moradia", "Transporte", "Mercado", "Lazer").forEachIndexed { j, cat -> perto(o["saiu"]!!.jsonArray[j].n(), saiuDe(m, v, x, cat, mes ?: x.mes), "$q saiu $cat $mes") } }
            }
            if (v.meses.size > 1) { val x = oQueMudou(m, v, v.meses[v.meses.size - 2], v.meses.last()); val y = nats(c["mudou"]!!.jsonArray); assertEquals(y.map { Triple(it.txt("cat"), it.num("delta"), it.txt("por")) }, x.map { Triple(it.cat, it.delta, it.por) }, q) }
            val cab = c["caber"]!!.jsonObject; val x = fazerCaber(m, v, cab.num("teto")!!); val y = nats(cab["l"]!!.jsonArray); assertEquals(y.map { it.txt("id") }, x.map { it.id }, q)
            y.forEachIndexed { j, a -> alavancas += x[j].id; perto(a.num("poupa")!!, x[j].poupa, "$q ${x[j].id}"); assertEquals(a["para"]!!.jsonObject.mapValues { it.value.n() }, x[j].para, q); assertEquals(a.txt("mes"), x[j].mes); assertEquals(a["quais"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content }, x[j].quais) }
        }
        assertTrue(curtos > 2 && longos > 5 && visoes > 100 && alavancas == setOf("vr", "mes", "corridas", "assinaturas"), "os casos precisam passar por tudo: $curtos $longos $visoes $alavancas")
    }
    @Test fun mesaDoPrototipoFeitaAMao() {
        val m = mesa(casos("proto-custo")[0]["D"]!!.jsonObject); val c = Custo(m); val f = fechamento(m)
        assertEquals(3834.0, c.total); assertEquals(216.0, c.eventual); assertEquals(500.0, c.sobra)
        assertEquals(mapOf("Moradia" to 1564.5, "Contas" to 292.1, "Assinaturas" to 357.5, "Saúde" to 127.9, "Transporte" to 604.0, "Lazer" to 180.0, "Comida" to 708.0), c.categorias.associate { it.nome to it.total })
        perto(1737.55 + 68.9, f.saiu, "já saiu"); perto(3000 - f.saiu - f.falta, f.restam(3000.0), "restam"); assertEquals(8, c.fora.size)
    }
    @Test fun oQueOPrototipoNaoCobria() {
        // conta anual cancelada não pesa no fechamento; conta que ainda não existia não entra nos meses de antes; parcela acaba sozinha
        val base = Mesa("2027-01-12", "2026-10-01", 5000.0, emptyList(), listOf(Fixo("a", "IPTU", "Moradia", 1200.0, anual = true, ate = "2026-12"), Fixo("b", "Curso", "Educação", 100.0, 10, desde = "2026-12", ate = "2027-02", parcelas = 3)))
        val c = Custo(base); assertEquals(100.0, c.total); assertEquals(0.0, fechamento(base).feito[0]); assertEquals(listOf(100.0, 100.0, 200.0), c.hist.map { it.total })
        assertEquals(2, base.fixos[1].parcela("2027-01")); assertEquals(0, base.fixos[1].parcela("2027-03")); assertEquals(0.0, base.fixos[1].noMes("2027-03"))
        assertEquals(listOf("Curso entrou"), oQueMudou(base, c, "2026-11", "2026-12").map { it.por })
        // dois dias de história: não quebra nem inventa mês
        val nova = Mesa("2027-01-02", "2027-01-01", 5000.0, listOf(Gasto("1", "2027-01-01", "Feira", 30.0, "Mercado", Natureza.VARIA)), emptyList()); assertTrue(Custo(nova).pouco); assertTrue(fechamento(nova).meio.isFinite())
        val vazia = Mesa("2027-01-31", "2027-01-31", 0.0, emptyList(), emptyList()); assertEquals(0.0, Custo(vazia).total); assertEquals(0.0, fechamento(vazia).meio); assertEquals(1.0, fechamento(vazia).chance(0.0))
    }

    @Test fun aCaixa() {
        val c = casos("proto-caixa")[0]; val m = mesa(c["D"]!!.jsonObject); val v = Custo(m); val f = fechamento(m)
        for (g in nats(c["gastos"]!!.jsonArray)) {
            val x = lerGasto(g.txt("t"), m.hoje, g.txt("aba") == "vr"); val e = g["r"].obj(); val q = "«${g.txt("t")}» em ${g.txt("aba")}"; assertEquals(e == null, x == null, q); if (e == null || x == null) continue
            assertEquals(listOf(e.num("valor"), e.txt("desc"), e.txt("dia"), e.txt("nat"), e.sim("vr")), listOf(x.valor, x.desc, x.dia, x.nat.cod, x.vr), q); if (e.txt("cat") != "Outros") assertEquals(e.txt("cat"), x.cat, q)
        }
        for (p in nats(c["perguntas"]!!.jsonArray)) {
            val x = entenderPergunta(p.txt("t"), m, v); val e = p["r"].obj(); val q = "«${p.txt("t")}»"
            val r = when (x) { null -> null; is Pergunta.Meta -> "meta ${x.valor}"; is Pergunta.Mudou -> "mudou ${x.mes}"; Pergunta.Vr -> "vr"; Pergunta.Cabe -> "cabe"; is Pergunta.ESe -> "se ${x.valor}"; is Pergunta.PorAno -> "ano ${x.cats}"; is Pergunta.Soma -> "soma ${x.cats} ${x.meses} ${x.quando}"; Pergunta.CustoDeVida -> "custo" }
            fun l(k: String) = e!![k]!!.jsonArray.map { it.jsonPrimitive.content }
            assertEquals(when (e?.txt("k")) { null -> null; "meta" -> "meta ${e.num("v")}"; "mudou" -> "mudou ${e.txt("m")}"; "se" -> "se ${e.num("v")}"; "ano" -> "ano ${l("cs")}"; "soma" -> "soma ${l("cs")} ${l("per")} ${e.txt("rot")}"; else -> e.txt("k") }, r, q)
            if (x is Pergunta.Soma) somar(x, m, v, f).forEachIndexed { j, y -> perto(p["soma"]!!.jsonArray[j].n(), y.second, "$q $j") }
        }
        assertEquals(false, lerGasto("almoço 32 no cartão", m.hoje)!!.vr); assertEquals(true, lerGasto("padaria 9 no cartão do vr", m.hoje)!!.vr); assertEquals(true, lerGasto("remédio 20", m.hoje, destino = true)!!.vr); assertEquals("Almoço", lerGasto("almoço 32 no cartão", m.hoje)!!.desc)
    }
    @Test fun projecao() {
        var nunca = 0
        for ((i, c) in casos("proto-projecao").withIndex()) {
            val o = c["o"]!!.jsonObject; val t = Taxas(c["taxas"]!!.jsonObject); val h = LocalDate.parse(c.txt("hoje")); val q = "caso $i"; val ap = c.num("ap")!!; val real = c.sim("real")
            val p = Projecao(t, nats(c["inv"]!!.jsonArray).map(::Investimento), h, o.num("juro"), c.num("sd")!!, o.int("ate", PROJECAO_MESES), o.int("caminhos", 200), o["risco"] == null)
            perto(c.num("juro")!!, p.juro, q); perto(c.num("mercado")!!, juroReal(t, h), q); perto(c.num("agora")!!, juroReal(t, h, false), q)
            fun faixa(a: JsonArray, f: FaixaFutura, m: String) = listOf(f.mes, f.p10, f.p25, f.p50, f.p75, f.p90).forEachIndexed { j, v -> perto(a[j].n(), v, "$q $m $j") }
            listOf(0.0, 1.0, 7.0, 36.0, 60.5, 120.0, 419.0).forEachIndexed { j, m -> faixa(c["em"]!!.jsonArray[j].jsonArray, p.em(ap, m, real), "em $m") }
            val tr = p.traco(ap, o.int("ate", 415).toDouble(), real); c["traco"]!!.jsonArray.let { assertEquals(it[0].n().toInt(), tr.size); faixa(it[1].jsonArray, tr[tr.size shr 1], "traço"); faixa(it[2].jsonArray, tr.last(), "traço") }
            val ch = p.chegada(ap, c.num("alvo")!!, real); val e = c["chega"]!!.jsonObject; for ((k, v) in listOf("cedo" to ch.cedo, "meio" to ch.meio, "tarde" to ch.tarde)) { val x = e.num(k); if (x == null) { nunca++; assertNull(v, "$q $k") } else perto(x, v!!, "$q $k") }
            listOf(12, 60, 120).forEachIndexed { j, m -> val d = p.detalhe(ap, m, real); val a = c["det"]!!.jsonArray[j].jsonArray; perto(a[0].n(), d.liquido, "$q detalhe $m"); perto(a[1].n(), d.bruto, "$q detalhe $m") }
        }
        assertTrue(nunca > 3)
    }
    @Test fun previsaoFazSentido() {
        val t = Taxas(lerJson("""{"cdi":10,"ipca":0}""").jsonObject); val h = LocalDate.of(2027, 1, 12); val p = Projecao(t, emptyList(), h, risco = false)
        for (m in listOf(12, 60, 240)) { var v = 0.0; for (k in 0 until m) { val g = 500 * (Math.pow(1.1, (m - k) / 12.0) - 1); v += 500 + g * (1 - aliquotaIr(((m - k) * 30.4375).toInt())) }; assertEquals(v, p.em(500.0, m.toDouble(), false).p50, v * .001) }
        assertTrue(p.chegada(1000.0, 1e5).meio!! < p.chegada(500.0, 1e5).meio!!); perto(100 * p.emDezAnos(1.0), p.emDezAnos(100.0), "linear")
    }
}
