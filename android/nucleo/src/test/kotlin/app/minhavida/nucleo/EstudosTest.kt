package app.minhavida.nucleo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** O que não existe no app web: gravação das quatro partes juntas, retomada depois de o app morrer, junção com outro aparelho. */
class EstudosTest {
    private val zona = ZoneId.of("America/Sao_Paulo"); private val agora = 1_797_940_800_000L // 22 dez 2026, 9h
    private val mods = listOf("cards", "decks", "revlog", "hist")
    private fun nota(id: String, t: String = "b", f: String = id) = comCards(objeto("id" to id, "deck" to "d", "t" to t, "f" to f, "b" to "verso", "tags" to listOf<String>(), "cr" to 1))
    private fun conta() = mapOf("decks" to listOf(objeto("id" to "d", "name" to "D")), "cards" to listOf(nota("a"), nota("b", "r"), nota("c")), "revlog" to emptyList(), "hist" to emptyList<JsonObject>())
    private fun sessao(m: Map<String, List<JsonObject>>) = SessaoEstudo(listOf("d"), m["decks"]!!, m["cards"]!!, m["revlog"]!!, m["hist"]!!, agora, 0, zona) { .5 }.also { it.proximo(agora) }
    private fun Map<String, List<JsonObject>>.com(op: Operacao) = mapValues { (k, v) -> aplicar(op, k, v) }
    private fun Map<String, List<JsonObject>>.ler(m: Mudanca) = this[m.mod]!!.find { it.id == m.id }?.let { if (m.o == null) it else it.card(m.o!!) }

    @Test fun morrerNoMeioDaGravacao() {
        // três respostas e um desfazer; o disco parou em qualquer ponto de cada módulo
        val m0 = conta(); val s = sessao(m0); val ops = ArrayList<Operacao>(); val estados = arrayListOf(m0)
        for ((i, g) in listOf(3, 1, 4).withIndex()) { ops += s.responder(g, agora + i * 5000); estados += estados.last().com(ops.last()) }
        ops += s.desfazer(agora + 20_000); estados += estados.last().com(ops.last()); ops += s.responder(2, agora + 25_000); estados += estados.last().com(ops.last())
        val fim = estados.last(); var n = 0
        for (a in estados) for (b in estados) for (c in estados) for (d in estados) {
            val disco = mapOf("cards" to a["cards"]!!, "decks" to b["decks"]!!, "revlog" to c["revlog"]!!, "hist" to d["hist"]!!)
            val r = disco.com(faltando(ops) { disco.ler(it) })
            for (k in mods) assertEquals(fim[k]!!.sortedBy { it.id }, r[k]!!.sortedBy { it.id }, k); n++
        }
        assertTrue(n == 1296)
        assertTrue(faltando(ops) { fim.ler(it) }.isEmpty(), "nada a refazer quando tudo foi gravado")
    }
    @Test fun diarioVaiEVolta() { val s = sessao(conta()); val op = s.responder(3, agora); assertEquals(op, lerJson(json(op.map { it.texto() }).toString()).lista()!!.map { Mudanca.de(it.obj()!!) }) }

    @Test fun outroAparelhoAoMesmoTempo() {
        val m = conta(); val a = sessao(m).responder(3, agora); val s2 = sessao(m); s2.adiar(agora); val b = s2.responder(4, agora + 1000)
        val j = m.com(a).com(b); val log = j["revlog"]!!.single()
        assertEquals(2, log.int("n")); assertEquals("[0,0,1,1]", log["a"].toString()); assertEquals(2, j["hist"]!!.size)
        // desfazer uma delas deixa a outra
        val d = j.com(a.inversa()); assertEquals(1, d["revlog"]!!.single().int("n")); assertEquals(1, d["hist"]!!.size); assertEquals(0, d["cards"]!![0].card(0)!!.int("st"))
    }
    @Test fun campoDesconhecidoFica() {
        val m = conta().toMutableMap(); val op = sessao(m).responder(3, agora)
        m["cards"] = m["cards"]!!.map { it.com("novo" to "x", "f" to "editado em outro lugar") }
        val r = aplicar(op, "cards", m["cards"]!!)[0]; assertEquals("x", r.txt("novo")); assertEquals("editado em outro lugar", r.txt("f")); assertEquals(1, r.card(0)!!.int("st"))
    }
    @Test fun apagarEDevolver() {
        val m = conta(); val n = m["cards"]!![1]; val op = listOf(Mudanca("cards", n.id, null, n, null, 1))
        val sem = aplicar(op, "cards", m["cards"]!!); assertEquals(listOf("a", "c"), sem.map { it.id }); assertEquals(m["cards"], aplicar(op.inversa(), "cards", sem))
        assertEquals(sem, aplicar(sessao(m).also { it.adiar(agora) }.let { listOf(Mudanca("cards", "b", 0, n.card(0), n.card(0)!!.com("bur" to "2026-12-22"))) }, "cards", sem), "não ressuscita card apagado")
    }
    @Test fun recomecarMarcaOHistorico() {
        val m = conta(); val s = sessao(m); val r = m.com(s.responder(3, agora)); val op = recomecar(r["cards"]!![0], r["hist"]!!, agora + 60_000); val z = r.com(op)
        assertEquals(objeto("o" to 0, "st" to 0, "due" to 0), z["cards"]!![0].card(0)); assertEquals(listOf('3', '0'), respostasDe(z["hist"]!!.single()).map { it[6] })
        assertEquals(r, z.com(op.inversa())); assertTrue(recomecar(nota("z"), emptyList(), agora).none { it.mod == "hist" })
    }
    @Test fun passosEncurtadosNaoPerdemOCard() {
        val c = objeto("o" to 0, "st" to 1, "step" to 2, "s" to 3.0, "d" to 5.0, "due" to agora, "reps" to 2, "last" to agora - 60_000)
        assertEquals(agora + 5 * MINUTO, agendar(c, 2, agora, OpcoesBaralho(objeto("st" to "20 5")), zona = zona).longo("due"))
    }
    @Test fun desfazerComOMesmoCardNaTela() {
        val m = conta().mapValues { (k, v) -> if (k == "cards") v.take(1) else v }; val s = sessao(m); s.virar(); s.responder(1, agora + 5000)
        assertEquals(Ref("a", 0), s.atual); s.desfazer(agora + 9000); assertEquals(Ref("a", 0), s.atual); assertEquals(0, s.naFila + s.aprendendo)
    }
    @Test fun formatoDoHistorico() { val e = gravarHora(agora, 3); assertEquals(7, e.length); assertEquals(agora / 1000 * 1000, horaDaResposta(e)); assertEquals("0000001", gravarHora(0, 1)) }
    @Test fun devolverVariosNoLugar() {
        val l = (0..9).map { nota("n$it") }; val op = listOf(2, 5, 6, 9).map { Mudanca("cards", "n$it", null, l[it], null, it) }
        assertEquals(l, aplicar(op.inversa(), "cards", aplicar(op, "cards", l)))
    }
    @Test fun esconderTrecho() {
        assertEquals("O {{c1::gato}} viu" to 14, esconder("O gato viu", 2, 6, false)); assertEquals("{{c1::a}} {{c2::b}}" to 19, esconder("{{c1::a}} b", 10, 11, false))
        assertEquals("{{c1::a}} {{c1::b}}", esconder("{{c1::a}} b", 11, 10, true).first); assertEquals("x{{c1::}}" to 7, esconder("x", 1, 1, false))
        assertEquals("I  …  working since 2020", textoDaVoz(objeto("t" to "c", "f" to "I {{c1::have been}} working {{c2::since}} 2020"), 1, false)); assertEquals("going", textoDaVoz(objeto("t" to "b", "f" to "**going**"), 0, false))
    }
    @Test fun tirarDaVezEVoltar() {
        for (qual in listOf("adiar", "suspender", "apagar")) {
            val m = conta(); val s = sessao(m); val r = s.atual!!; val fila = s.naFila; val t = agora + 1000
            val op = when (qual) { "adiar" -> s.adiar(t); "suspender" -> s.suspender(t); else -> s.apagar(t, 0) }
            val d = m.com(op); assertTrue(s.atual != r, qual); val volta = op.inversa(); s.voltarPara(r, volta, t + 1000)
            assertEquals(r, s.atual, qual); assertEquals(fila, s.naFila, qual); assertEquals(m["cards"], d.com(volta)["cards"], qual)
            assertTrue(s.responder(3, t + 2000).isNotEmpty(), qual)
        }
    }
    @Test fun trocarOsPesosEVoltar() {
        val m = conta(); val s = sessao(m); val r = m.com(s.responder(3, agora)); val w = DoubleArray(19) { FSRS_PADRAO[it] * 1.1 }; val item = objeto("id" to "_w", "w" to w.toList(), "at" to agora)
        val op = listOf(Mudanca("hist", "_w", null, null, item, 0)) + recalcular(r["cards"]!!, r["hist"]!!, w, zona); val d = r.com(op)
        assertEquals("_w", d["hist"]!![0].id); assertEquals(w.toList(), pesosDe(d["hist"]!!).toList()); assertEquals(3.4903, d["cards"]!![0].card(0)!!.num("s")!!, 1e-9)
        assertEquals(r, d.com(op.inversa()))
    }
    @Test fun poda() {
        val h = (0 until 40).map { objeto("id" to "n$it.0", "h" to listOf(gravarHora(agora + it * 1000L, 3))) } + objeto("id" to "_w", "w" to List(19) { 1 }); val cards = (10 until 40).map { nota("n$it") }
        assertEquals(h, podarHistorico(h, cards, 1_000_000, 900_000)); val r = podarHistorico(h, cards, 1000, 900); assertTrue(r.any { it.id == "_w" }); assertTrue(r.none { it.id == "n3.0" }); assertTrue(r.any { it.id == "n39.0" }); assertNull(r.find { it.id == "n10.0" })
    }
    @Test fun exportaEImportaDeVolta() {
        val cards = listOf(nota("a", f = "com \"aspas\"").com("b" to "duas\nlinhas", "tags" to listOf("x", "y")), nota("b", f = "simples"))
        val r = lerImportacao(exportarBaralho("d", cards)); assertEquals(cards.map { LinhaImportada("", it.txt("f"), it.txt("b"), textosDe(it["tags"])) }, r.itens)
        val p = planejarImportacao(r, "r", "d", cards, agora); assertEquals(0, p.notas.size); assertEquals(2, p.repetidas); assertEquals(4, planejarImportacao(r, "r", "outro", cards, agora).cards)
    }
    @Test fun htmlDoAnki() { assertEquals("a & b\nção é “ok” ç", textoDoHtml("<div>a &amp; b</div>c&ccedil;&atilde;o &eacute; &ldquo;ok&rdquo; &#231;".replace("cç", "ç").replace("c&ccedil;", "&ccedil;"))) }
}
