package app.minhavida.nucleo

import kotlinx.serialization.json.*
import kotlin.test.*

/** Dias, exceções, lado a lado, tempo livre e a leitura do texto: iguais ao protótipo (tools/paridade-prototipo.mjs). */
class CompromissosTest {
    private fun JsonElement.t() = jsonPrimitive.content
    private fun JsonElement.i() = jsonPrimitive.int
    /** Do protótipo para o item de "events". */
    private fun item(e: JsonObject): JsonObject { val nome = mapOf("t" to "title", "h" to "time", "f" to "fim", "d" to "date")
        return objeto("id" to e.id, "title" to e.txt("t"), "date" to e.txt("d"), "time" to e.txt("h"), "note" to "", "fim" to e.txt("f").ifEmpty { null }, "diaFim" to e.txt("df").ifEmpty { null }, "repete" to e["rep"],
            "exc" to e["exc"].obj()?.let { x -> JsonObject(x.mapValues { (_, v) -> v.obj()?.let { JsonObject(it.mapKeys { (k, _) -> nome.getValue(k) }) } ?: objeto("fora" to 1) }) }) }

    @Test fun osDiasSaoOsDoPrototipo() {
        var n = 0; var lados = 0; var vaos = 0
        for ((i, c) in casos("proto-agenda").withIndex()) { val itens = c["evs"]!!.jsonArray.map { item(it.jsonObject) }
            for (x in c["dias"]!!.jsonArray.map { it.jsonObject }) {
                val d = x.txt("d"); val q = "caso $i, $d"; val l = eventos(compromissosDoApp(itens, d, d)).filter { it.dia == d }.sortedWith(compareBy<Evento> { it.hora }.thenByDescending { it.fim }.thenBy { it.titulo })
                // no protótipo, dia de repetição levado para outro dia aparece com o id do dia de origem, igual aqui
                assertEquals(x["l"]!!.jsonArray.map { a -> a.jsonArray.let { "${it[0].t()} ${it[1].t()} ${it[2].t()} ${it[3].t()} ${it[5].i()}/${it[6].i()}" } }.sorted(), l.map { "${it.serie.ifEmpty { it.id }} ${it.original} ${it.titulo} ${it.hora} ${it.diaN}/${it.diaT}" }.sorted(), q); n += l.size
                val ordem = x["l"]!!.jsonArray.map { it.jsonArray }.map { a -> l.first { it.serie.ifEmpty { it.id } == a[0].t() && it.original == a[1].t() } }
                val lado = ladoALado(ordem); for (a in x["col"]!!.jsonArray.map { it.jsonArray }) { val g = lado.getValue(a[0].t()); assertEquals(listOf(a[1].i(), a[2].i(), a[3].i()), listOf(g.coluna, g.de, g.largura), "$q ${a[0]}"); if (g.de > 1) lados++ }
                assertEquals(x["vaos"]!!.jsonArray.map { it.jsonArray.let { v -> Triple(v[0].i(), v[1].i(), v[2].t()) } }, temposLivres(ordem, d, c.txt("hoje"), c.txt("agora"), 60).map { Triple(it.de, it.ate, it.antes) }, q); vaos += x["vaos"]!!.jsonArray.size
            } }
        assertTrue(n > 250 && lados > 20 && vaos > 20, "$n $lados $vaos")
    }
    @Test fun tempoLivreDe45() {
        fun e(id: String, h: String, f: String) = Evento(id, id, "2027-01-19", h, f)
        val l = listOf(e("a", "10:00", "11:00"), e("b", "11:45", "12:00"), e("c", "12:40", "13:00"))
        assertEquals(listOf(Livre(660, 705, "b")), temposLivres(l, "2027-01-19", "2027-01-12", "11:20")); assertEquals(emptyList(), temposLivres(l, "2027-01-11", "2027-01-12", "11:20")); assertEquals(listOf("b"), cruzam(l, e("x", "11:50", "12:10")).map { it.id }) }

    @Test fun leComoOPrototipo() {
        for (c in casos("proto-ler")) {
            val t = c.txt("t"); val e = c["r"]!!.jsonObject; val r = lerCompromisso(t, c.txt("base"), c.txt("base"))
            // o que aqui é melhor que no protótipo: dia que o mês não tem, "5/1" que já passou vai para o ano que vem
            assertEquals(listOf(e.txt("t"), e.txt("h"), e.txt("f"), e.txt("local"), e.num("aviso")?.toInt(), e.sim("inteiro"), e.sim("lembrete")), listOf(r.titulo, r.hora, r.fim, r.local, r.aviso, r.diaInteiro, r.lembrete), "«$t»")
            assertEquals(e.txt("d"), r.dia, "«$t»"); assertEquals(Repeticao.de(e["rep"].obj()), r.repete, "«$t»"); assertEquals(c["partes"]!!.jsonArray.map { it.jsonArray.let { p -> Triple(p[0].i(), p[1].i(), p[2].t()) } }, r.partes, "«$t»")
        }
        assertEquals("2027-02-28", lerCompromisso("prova dia 28", "2027-01-31", "2027-01-31").dia); assertEquals("2028-02-29", lerCompromisso("festa 29/2", "2027-03-01", "2027-03-01").dia); assertEquals("2028-01-05", lerCompromisso("dentista 5/1", "2027-01-12", "2027-01-12").dia)
    }

    private val hoje = "2027-01-12"
    private fun ver(l: List<JsonObject>, de: String = "2027-01-01", ate: String = "2027-02-28") = eventos(compromissosDoApp(l, de, ate)).sortedWith(compareBy({ it.dia }, { it.hora })).map { "${it.dia.drop(5)} ${it.hora} ${it.titulo}".trim() }
    private fun ev(l: List<JsonObject>, dia: String) = eventos(compromissosDoApp(l, dia, dia)).first { it.dia == dia }
    @Test fun repeticaoSoNoApp() {
        var l = criarNoApp(emptyList(), "s", objeto("titulo" to "Aula", "dia" to "2027-01-04", "hora" to "19:00", "fim" to "20:40", "diaFim" to "2027-01-04", "repete" to Repeticao("semana", listOf(1, 3), ate = "2027-01-27").json(), "avisos" to listOf(30)))
        assertEquals(listOf("01-04", "01-06", "01-11", "01-13", "01-18", "01-20", "01-25", "01-27").map { "$it 19:00 Aula" }, ver(l)); assertEquals(listOf("id", "title", "date", "time", "note"), l[0].keys.take(5).toList()) // os cinco de sempre, para a 1.7.0
        l = mudarNoApp(l, ev(l, "2027-01-06"), objeto("dia" to "2027-01-07", "hora" to "08:00", "fim" to "09:00", "diaFim" to "2027-01-07"), Alcance.ESTE, "x"); l = apagarNoApp(l, ev(l, "2027-01-20"), Alcance.ESTE); l = mudarNoApp(l, ev(l, "2027-01-11"), objeto("local" to "", "titulo" to "Prova"), Alcance.ESTE, "x")
        assertEquals("2027-01-06", ev(l, "2027-01-07").original); assertEquals(listOf("01-04 19:00 Aula", "01-07 08:00 Aula", "01-11 19:00 Prova", "01-13 19:00 Aula", "01-18 19:00 Aula", "01-25 19:00 Aula", "01-27 19:00 Aula"), ver(l))
        // os próximos a partir de 13: quarta vira quinta; segunda fica; a quarta apagada (20) continua apagada, agora na quinta (21)
        l = mudarNoApp(l, ev(l, "2027-01-13"), objeto("dia" to "2027-01-14", "hora" to "20:00", "fim" to "21:00", "diaFim" to "2027-01-14"), Alcance.SEGUINTES, "s2")
        assertEquals(listOf("01-04 19:00 Aula", "01-07 08:00 Aula", "01-11 19:00 Prova", "01-14 20:00 Aula", "01-18 20:00 Aula", "01-25 20:00 Aula"), ver(l)); assertEquals("s2", ev(l, "2027-01-18").serie)
        l = apagarNoApp(l, ev(l, "2027-01-18"), Alcance.SEGUINTES); l = mudarNoApp(l, ev(l, "2027-01-11"), objeto("titulo" to "Curso"), Alcance.TODOS, "x"); assertEquals(listOf("01-04 19:00 Curso", "01-07 08:00 Curso", "01-11 19:00 Curso", "01-14 20:00 Aula"), ver(l)) // todas é todas: a hora que era só do dia 7 fica
        l = mudarNoApp(l, ev(l, "2027-01-04"), objeto("repete" to JsonNull), Alcance.TODOS, "x"); assertEquals(listOf("01-04 19:00 Curso", "01-14 20:00 Aula"), ver(l)); assertEquals(1, apagarNoApp(l, ev(l, "2027-01-14"), Alcance.TODOS).size)
    }
    @Test fun osProximosNaoPerdemODiaDoMeio() {
        val l = criarNoApp(emptyList(), "s", objeto("titulo" to "Natação", "dia" to "2027-01-04", "hora" to "07:20", "repete" to Repeticao("semana", listOf(1, 2, 5), ate = "2027-01-22").json()))
        assertEquals(listOf("01-04", "01-05", "01-08", "01-12", "01-13", "01-15", "01-19", "01-20", "01-22"), ver(mudarNoApp(l, ev(l, "2027-01-11"), objeto("dia" to "2027-01-13", "hora" to "09:00", "fim" to "10:00", "diaFim" to "2027-01-13"), Alcance.SEGUINTES, "s2")).map { it.take(5) })
    }
    @Test fun oItemVelhoNaoMudaDeForma() {
        val velho = objeto("id" to "a", "title" to "Dentista", "date" to hoje, "time" to "14:30", "note" to "levar exame", "futuro" to 1); val e = ev(listOf(velho), hoje); assertEquals(listOf("14:30", "15:30", "levar exame", "app"), listOf(e.hora, e.fim, e.nota, e.agenda))
        assertEquals(velho.com("title" to "Médico"), mudarNoApp(listOf(velho), e, objeto("titulo" to "Médico"), Alcance.ESTE, "x")[0]); val m = mudarNoApp(listOf(velho), e, camposDe(e), Alcance.ESTE, "x")[0]; assertEquals(velho.com("fim" to "15:30"), m.com("avisos" to null))
        // a 1.7.0 levou a hora para depois do fim que ela não conhece, e o dia para depois do último
        val m17 = velho.com("fim" to "15:30", "time" to "20:00", "diaFim" to "2027-01-10"); ev(listOf(m17), hoje).let { assertEquals(listOf("21:00", hoje), listOf(it.fim, it.diaFim)) }
        val v = ver(criarNoApp(emptyList(), "v", objeto("titulo" to "Viagem", "dia" to "2027-02-11", "diaFim" to "2027-02-13")), "2027-02-12", "2027-02-12"); assertEquals(3, v.size)
    }
    @Test fun lembretes() {
        val l = listOf(novoLembrete("1", "velho", "2027-01-10", agora = 1), novoLembrete("2", "hoje", hoje, "18:00", 1), novoLembrete("3", "sem hora", hoje, agora = 1), marcarLembrete(novoLembrete("4", "velho feito", "2027-01-10", agora = 1), true, 5), novoLembrete("5", "amanhã", "2027-01-13", agora = 1))
        assertEquals(listOf("1", "3", "2"), lembretesDoDia(l, hoje, hoje).map { it.id }); assertEquals(listOf("1", "4"), lembretesDoDia(l, "2027-01-10", hoje).map { it.id }); assertNull(marcarLembrete(l[3], false, 9)["done"]); assertEquals(5L, l[3].longo("done"))
    }
    @Test fun textoETom() {
        assertEquals(listOf("Toda seg e sex", "A cada 2 semanas, dom, ter e qui", "Todo dia 12", "Todo ano", "Todo dia, até 3 de março"), listOf(Repeticao("semana", listOf(1, 5)), Repeticao("semana", listOf(0, 2, 4), 2), Repeticao("mes"), Repeticao("ano"), Repeticao("dia", ate = "2027-03-03")).map { it.texto(hoje) })
        val tons = listOf("#6E4C60", "#2F5F94", "#6B4BB0", "#A8442F", "#7A6672"); assertEquals(listOf(1, 2, 3, 4), listOf("#4285f4", "#a479e2", "#d06b64", "#cccccc").map { tomMaisProximo(it, tons) })
    }
}
