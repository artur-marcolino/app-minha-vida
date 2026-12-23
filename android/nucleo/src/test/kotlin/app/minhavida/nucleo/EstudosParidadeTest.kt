package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** O FSRS, a fila, a sessão e o resto de Estudos contra o JavaScript original (tools/paridade-estudos.mjs). */
class EstudosParidadeTest {
    /** O mesmo acaso com semente do gerador, no lugar do Math.random. */
    private class Mulberry(private var s: Int) : () -> Double {
        override fun invoke(): Double { s += 0x6D2B79F5; var t = (s xor (s ushr 15)) * (1 or s); t = (t + ((t xor (t ushr 7)) * (61 or t))) xor t; return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL) / 4294967296.0 }
    }
    private fun JsonObject.l(k: String) = this[k]!!.jsonArray.map { it.jsonObject }
    private fun JsonElement.d() = jsonPrimitive.double
    private fun JsonObject.ds(k: String) = this[k]!!.jsonArray.map { it.d() }
    private fun perto(a: Double, b: Double, tol: Double = 1e-9) = abs(a - b) <= tol * max(1.0, abs(b))
    /** Igual, com folga de 1e-9 só nos números quebrados (estabilidade e dificuldade). */
    private fun iguais(a: JsonElement?, b: JsonElement?): Boolean {
        if (a is JsonObject && b is JsonObject) return a.keys == b.keys && a.all { (k, v) -> iguais(v, b[k]) }
        if (a is JsonArray && b is JsonArray) return a.size == b.size && a.indices.all { iguais(a[it], b[it]) }
        val x = (a as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull; val y = (b as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
        return if (x != null && y != null) (if (x == Math.rint(x) && y == Math.rint(y)) x == y else perto(x, y)) else igual(a, b)
    }
    private fun conferir(quer: JsonElement?, veio: JsonElement?, onde: () -> String) = assertTrue(iguais(veio, quer), "${onde()}\nesperado=$quer\nveio=    $veio")

    @Test fun agendamento() {
        var n = 0
        for ((i, c) in casos("estudos-agenda").withIndex()) {
            val zona = ZoneId.of(c.txt("tz")); val o = OpcoesBaralho(c["opt"].obj()); val w = c["w"]?.jsonArray?.map { it.d() }?.toDoubleArray() ?: FSRS_PADRAO
            val acaso = Mulberry(c.int("semente")); var card = objeto("o" to 0, "st" to 0, "due" to 0)
            for ((j, p) in c.l("passos").withIndex()) {
                val t = p.longo("t"); assertEquals(p["prev"]!!.jsonArray.map { it.jsonPrimitive.content }, previsoes(card, t, o, w, zona), "previsão do caso $i passo $j")
                card = agendar(card, p.int("g"), t, o, w, zona, acaso); conferir(p["c"], card) { "caso $i passo $j opt=${c["opt"]}" }; n++
            }
        }
        assertTrue(n > 3000, "$n respostas")
    }

    @Test fun fila() {
        for ((i, c) in casos("estudos-fila").withIndex()) {
            val zona = ZoneId.of(c.txt("tz")); val ids = textosDe(c["ids"]); val r = c["r"]!!.jsonObject
            val f = filaDe(ids, c.l("decks"), c.l("cards"), c.longo("agora"), c.int("ad"), zona, Mulberry(c.int("semente")))
            fun nomes(l: List<ItemFila>) = l.map { "${it.nota.id}.${it.card.int("o")}" }
            assertEquals(textosDe(r["L"]), nomes(f.aprender), "aprendendo $i"); assertEquals(textosDe(r["R"]), nomes(f.revisar), "revisões $i"); assertEquals(textosDe(r["N"]), nomes(f.novos), "novos $i")
            assertEquals(textosDe(r["M"]), nomes(misturar(f.revisar, f.novos)), "mistura $i")
            val q = filaDe(ids, c.l("decks"), c.l("cards"), c.longo("agora"), 0, zona, Mulberry(c.int("semente"))).conta; val e = c["cnt"]!!.jsonObject
            assertEquals(ContaHoje(e.int("nw"), e.int("lr"), e.int("rv")), q)
            val s = c["st"]!!.jsonObject; assertEquals(Situacoes(s.int("nw"), s.int("lr"), s.int("yg"), s.int("mt"), s.int("su")), situacoes(c.l("cards")))
        }
    }

    @Test fun sessao() {
        val mods = listOf("decks", "cards", "revlog", "hist"); var respostas = 0
        for ((i, c) in casos("estudos-sessao").withIndex()) {
            val zona = ZoneId.of(c.txt("tz")); val antes = c["antes"]!!.jsonObject; val docs = mods.associateWithTo(HashMap()) { antes.l(it) }
            val passos = c.l("passos"); val ids = if (c.txt("k") == "all") docs["decks"]!!.map { it.id } else listOf(c.txt("k"))
            val s = SessaoEstudo(ids, docs["decks"]!!, docs["cards"]!!, docs["revlog"]!!, docs["hist"]!!, passos[0].longo("t"), c.int("ad"), zona, Mulberry(c.int("semente")))
            for ((j, p) in passos.withIndex()) {
                val t = p.longo("t")
                val op = when (p.txt("a")) {
                    "abrir" -> { s.proximo(t); emptyList() }
                    "forcar" -> { s.forcar = true; s.proximo(t); emptyList() }
                    "responder" -> { s.virar(); respostas++; s.responder(p.int("g"), t) }
                    "desfazer" -> s.desfazer(t)
                    "adiar" -> s.adiar(t)
                    else -> s.suspender(t)
                }
                for (m in mods) docs[m] = aplicar(op, m, docs[m]!!)
                val v = p["v"]!!.jsonArray.map { it.jsonPrimitive.content }
                assertEquals(v, listOf(s.atual?.let { "${it.nota}.${it.o}" } ?: "", "${s.aprendendo}", "${s.naFila}", "${s.feitas}", "${s.certas}", "${s.ms}"), "caso $i passo $j ${p.txt("a")}")
            }
            for (m in mods) conferir(c["fim"]!!.jsonObject[m], JsonArray(docs[m]!!)) { "caso $i, $m no fim" }
        }
        assertTrue(respostas > 1500, "$respostas respostas")
    }

    @Test fun ajuste() {
        for ((i, c) in casos("estudos-ajuste").withIndex()) {
            val zona = ZoneId.of("America/Sao_Paulo"); val hist = c.l("hist")
            fun mesmo(e: JsonObject, p: HistoricoFsrs) { assertEquals(e.ds("G"), p.g.map { it.toDouble() }); assertEquals(e.ds("T"), p.t.toList()); assertEquals(e.ds("St"), p.ini.map { it.toDouble() }); assertEquals(e.int("ns"), p.ns); assertEquals(e.int("m"), p.m) }
            val p = juntarHistorico(hist, zona = zona); mesmo(c["P"]!!.jsonObject, p); val (tr, te) = separar(p); mesmo(c["tr"]!!.jsonObject, tr); mesmo(c["te"]!!.jsonObject, te)
            val cap = c["cap"]!!.jsonObject; juntarHistorico(hist, p.m / 2, zona, Mulberry(c.int("semente"))).let { assertEquals(cap.int("m"), it.m); assertEquals(cap.int("ns"), it.ns); assertEquals(cap.ds("T"), it.t.toList()) }
            for ((nome, w) in listOf("g0" to FSRS_PADRAO, "g1" to c.ds("W").toDoubleArray())) {
                val e = c[nome]!!.jsonObject; val g = gradiente(w, p); assertTrue(perto(g.perda, e.num("l")!!)); assertTrue(perto(perda(w, p), e.num("l")!!)); e.ds("g").forEachIndexed { k, x -> assertTrue(abs(x - g.g[k]) < 1e-9, "$nome peso $k do caso $i: $x e ${g.g[k]}") }
            }
            val w = ajustar(tr); c.ds("w").forEachIndexed { k, x -> assertTrue(abs(x - w[k]) < 1e-6, "peso $k do caso $i: esperado $x, veio ${w[k]}") }
            for ((nome, a) in listOf("e0" to avaliar(FSRS_PADRAO, te), "e1" to avaliar(w, te))) { val e = c[nome]!!.jsonObject; assertTrue(abs(a.perda - e.num("loss")!!) < 1e-6 && abs(a.erro - e.num("rmse")!!) < 1e-6, nome); assertEquals(e.int("n"), a.n) }
            val cards = aplicar(recalcular(c.l("cards"), hist, w, zona), "cards", c.l("cards"))
            c["rec"]!!.jsonArray.forEachIndexed { k, x -> assertTrue(perto(cards[k].cards[0].num("s")!!, x.jsonArray[0].d()) && perto(cards[k].cards[0].num("d")!!, x.jsonArray[1].d()), "card $k do caso $i") }
        }
    }

    @Test fun textoDosCards() {
        fun html(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;").replace("\n", "<br>")
        fun trocar(s: String, aberta: Boolean) = html(s).replace("$NEG1", "<b>").replace("$NEG0", "</b>").replace("$ITA1", "<i>").replace("$ITA0", "</i>").replace("$COD1", "<code>").replace("$COD0", "</code>").replace("$OMI1", if (aberta) "<span class=\"cz on\">" else "<span class=\"cz\">").replace("$OMI0", "</span>")
        for (c in casos("estudos-texto")) {
            val t = c.txt("t")
            assertEquals(c.txt("fmt"), trocar(marcar(t), false)); assertEquals(c.txt("q1"), trocar(marcar(t, 1), false)); assertEquals(c.txt("a1"), trocar(marcar(t, 1, true), true)); assertEquals(c.txt("q2"), trocar(marcar(t, 2), false))
            assertEquals(c["n"]!!.jsonArray.map { it.jsonPrimitive.int }, omissoes(t)); assertEquals(c.txt("p"), semMarcas(t)); assertEquals(c.txt("c"), encurtarTexto(t, 12))
            assertEquals(c["nc"].toString(), comCards(objeto("t" to "c", "f" to t, "c" to listOf(objeto("o" to 2, "st" to 2, "due" to 5)))).cards.map { listOf(it.int("o"), it.int("st")) }.let(::json).toString())
        }
        assertEquals(listOf(TrechoCard("a ", false, false, false, false), TrechoCard("b", true, false, false, false)), trechosDoCard("a **b**"))
        val r = casos("estudos-rotulos")[0]
        for (x in r["d"]!!.jsonArray) assertEquals(x.jsonArray[1].jsonPrimitive.content, rotuloDias(x.jsonArray[0].d()))
        for (x in r["m"]!!.jsonArray) assertEquals(x.jsonArray[1].jsonPrimitive.content, rotuloMinutos(x.jsonArray[0].d()))
        for (x in r["mins"]!!.jsonArray) assertEquals(x.jsonArray[1].jsonArray.map { it.d() }, lerMinutos(x.jsonArray[0].jsonPrimitive.content), x.toString())
    }

    @Test fun respostaDigitada() {
        val tipos = mapOf("empty" to "vazia", "ok" to "igual", "ok2" to "aceita", "typo" to "quase", "no" to "diferente")
        for (c in casos("estudos-digitar")) { val e = c["r"]!!.jsonObject; assertEquals(Comparacao(tipos.getValue(e.txt("k")), e.txt("alt")), comparar(c.txt("t"), c.txt("e"), c.txt("m")), "«${c.txt("t")}» com «${c.txt("e")}» (${c.txt("m")})") }
        val d = diferenca("wen", "went"); assertEquals(listOf("wen" to true), d.digitado); assertEquals(listOf("wen" to true, "t" to false), d.certo)
    }

    @Test fun importacao() {
        for (c in casos("estudos-importar")) {
            val e = c["r"]!!.jsonObject; val r = lerImportacao(c.txt("t"), c.sim("csv"))
            assertEquals(e.l("items").map { LinhaImportada(it.txt("t"), it.txt("f"), it.txt("b"), textosDe(it["tags"])) }, r.itens, c.txt("t")); assertEquals(e["bad"]!!.jsonArray.map { it.jsonPrimitive.int }, r.ruins, c.txt("t")); assertEquals(e.txt("sep"), r.separador ?: "")
        }
    }

    @Test fun numeros() {
        for ((i, c) in casos("estudos-numeros").withIndex()) {
            val r = numerosDeEstudo(c.l("decks"), c.l("cards"), c.l("revlog"), c.l("hist"), c.txt("per"), c.txt("dk"), c.longo("agora"), ZoneId.of("America/Sao_Paulo"))
            assertEquals(c["figs"]!!.jsonArray.map { it.jsonArray[0].jsonPrimitive.content to it.jsonArray[1].jsonPrimitive.content }, r.quadros + r.idade, "caso $i")
            assertEquals(textosDe(c["dicas"]), (r.porTempo + (if (r.intervalos.sumOf { it.total } > 0) r.intervalos else emptyList()) + (if (r.dificuldade.sumOf { it.total } > 0) r.dificuldade else emptyList()) + r.horas.orEmpty()).map { it.dica }, "caso $i")
            assertEquals(c.txt("fala"), r.fala); assertEquals(textosDe(c["dificeis"]), r.dificeis.map { it.nota }, "difíceis $i")
            c["pontos"].lista()?.let { l -> assertEquals(l.map { it.jsonObject.let { p -> Triple(p.txt("l"), p.int("n"), p.int("ok")) } }, r.pontos.map { Triple(it.rotulo, it.n, it.certas) }) }
            assertEquals(textosDe(c["porBaralho"]).map { it.replace(Regex("\\s+"), " ") }, r.baralhos.map { "${it.nome} ${it.respostas} ${plural(it.respostas, "resposta")} · ${tempoEstudo(it.ms)} ${porcentoEstudo(it.acertos)}" }, "caso $i")
        }
    }
}
