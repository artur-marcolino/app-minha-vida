package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** O bloco no formato do app web, para comparar com os casos gerados por tools/paridade-rami.mjs. */
private fun js(b: BlocoConversa): JsonObject = when (b) {
    is BlocoConversa.Texto -> objeto("t" to "texto", "texto" to b.texto)
    is BlocoConversa.Pensou -> objeto("t" to "pensou", "id" to b.id, "texto" to b.texto)
    is BlocoConversa.Etapa -> objeto("t" to "etapa", "id" to b.id, "tool" to b.tool, "previa" to b.previa, "comando" to b.comando, "saida" to b.saida, "ini" to b.ini, "fim" to b.fim, "erro" to b.erro, "fundo" to b.fundo)
    is BlocoConversa.Lista -> objeto("t" to "tarefas", "id" to b.id, "itens" to b.itens.map { objeto("texto" to it.texto, "estado" to it.estado) })
    is BlocoConversa.Sub -> objeto("t" to "sub", "id" to b.id, "deleg" to b.deleg, "n" to b.n, "meta" to b.meta, "ini" to b.ini, "fim" to b.fim, "ok" to b.ok, "estado" to b.estado, "texto" to b.texto)
    is BlocoConversa.Trabalho -> objeto("t" to "trabalho", "id" to b.id, "trab" to b.trab, "titulo" to b.titulo, "origem" to b.origem)
    is BlocoConversa.Voce -> objeto("t" to "voce", "texto" to b.texto)
    is BlocoConversa.Aprovar -> objeto("t" to "aprovar", "id" to b.id, "run_id" to b.run, "comando" to b.comando, "motivo" to b.motivo, "estado" to b.estado, "busy" to b.ocupado, "err" to b.erro)
    is BlocoConversa.Nota -> objeto("t" to "nota", "texto" to b.texto)
}
private fun confere(esperado: JsonElement?, veio: List<BlocoConversa>, onde: String) {
    val v = JsonArray(veio.map(::js)); val e = esperado!!.jsonArray
    if (igual(e, v)) return
    val i = e.indices.firstOrNull { !igual(e[it], v.getOrNull(it)) } ?: e.size
    throw AssertionError("$onde, bloco $i\nesperado=${e.getOrNull(i)}\nveio=${v.getOrNull(i)}\ntamanhos ${e.size} e ${v.size}")
}
private fun mensagens(e: JsonElement?) = e!!.jsonArray.mapIndexed { i, m -> mensagemDe(m.jsonObject, i) }

class ConversaTest {
    @Test fun blocosDoHistoricoDoFluxoEDosDoisJuntos() {
        val todos = casos("conversa-blocos"); assertTrue(todos.size > 200)
        for ((i, c) in todos.withIndex()) {
            val g = mensagens(c["ms"]).fold(emptyList<BlocoConversa>()) { b, m -> blocosDeMensagem(b, m) }
            confere(c["g"], g, "histórico $i")
            val evs = c["vivos"]!!.jsonArray.map { it.jsonObject }
            var v = emptyList<BlocoConversa>()
            evs.forEachIndexed { k, e -> v = aplicarEvento(v, e.txt("event"), e)
                if (k == evs.size / 2) when (c.txt("comMais")) { "aprovar" -> v = v + BlocoConversa.Aprovar("ap1", "run_1", "rm x"); "voce" -> v = v + BlocoConversa.Voce("Mais curto, por favor") } }
            confere(c["v"], v, "fluxo $i")
            val f = fundir(g, v)
            confere(c["f"], f, "juntos $i")
            assertEquals(c.txt("texto"), textoDosBlocos(f), "texto $i"); assertEquals(c.txt("agora"), fazendoAgora(f), "agora $i")
            assertEquals(c["grupos"]!!.jsonArray.map { it.jsonArray.map { x -> x.jsonPrimitive.content } }, agrupar(f).map { p -> when (p) { is ParteConversa.Grupo -> listOf(p.id, p.itens.size.toString(), resumoGrupo(p.itens)); is ParteConversa.Um -> listOf(js(p.b).txt("t")) } }, "grupos $i")
            assertEquals(c["nomes"]!!.jsonArray.map { it.jsonObject.txt("nome") to it.jsonObject.txt("detalhe") }, f.filterIsInstance<BlocoConversa.Etapa>().map(::nomeDaEtapa), "nomes $i")
        }
    }
    @Test fun noticiaDeAgenteEMensagemNova() {
        val l = listOf(Mensagem("1", "dono", "e agora?", "rami", em = 1000), Mensagem("2", "hermes", "Falta testar.", "rami", em = 6000), Mensagem("3", "hermes", "Ficou pronto.", "rami", em = 2_254_000, noticia = true))
        val t = juntarTurnos(l)
        assertEquals(listOf("e agora?", "Falta testar.", "Ficou pronto."), t.map { it.texto }); assertEquals(listOf(null, 5000L, null), t.map { it.duracao }); assertTrue(t[2].noticia)
        // o defeito de antes: sem a marca, a notícia virava mais um parágrafo da resposta anterior
        assertEquals(2, juntarTurnos(l.map { it.copy(noticia = false) }).size)
    }
    @Test fun turnos() {
        for ((i, c) in casos("conversa-turnos").withIndex()) {
            val l = mensagens(c["l"]); val e = c["t"]!!.jsonArray.map { it.jsonObject }; val t = juntarTurnos(l)
            assertEquals(e.map { it.txt("id") to it.txt("papel") }, t.map { it.id to it.papel }, "turnos $i")
            for ((x, y) in e.zip(t)) {
                confere(x["blocos"], y.blocos, "turno $i/${y.id}")
                assertEquals(listOf(x.txt("com"), x.txt("texto"), x["ferramentas"]!!.jsonArray.joinToString { it.jsonPrimitive.content }, x.num("em")?.toLong(), x.num("duracao")?.toLong(), x["custo"].obj()?.num("usd")),
                    listOf(y.com.orEmpty(), y.texto, y.ferramentas.joinToString(), y.em, y.duracao, y.custo?.num("usd")), "turno $i/${y.id}")
                if (!y.dono) assertEquals(x.txt("resumo"), resumoPassos(y), "resumo $i/${y.id}")
            }
            val r = c["run"]!!.jsonObject
            assertEquals(c["antes"]!!.jsonArray.map { it.jsonPrimitive.content }, antesDaExecucao(l, r.txt("com").ifEmpty { null }, r.txt("inicio"), r.longo("desde"), r.sim("interno")).map { it.id }, "antes $i")
        }
    }
    @Test fun textos() { for (c in casos("conversa-textos")) { val t = c.txt("t"); assertEquals(c.txt("sem"), semMarcaTitulo(t)); assertEquals(c.txt("fala"), textoParaFala(t)); assertEquals(c["pedacos"]!!.jsonArray.map { it.jsonPrimitive.content }, pedacosDeFala(textoParaFala(t))) } }
    @Test fun numeros() {
        for (c in casos("conversa-numeros")) { val v = c.num("v")
            assertEquals(c.txt("custo"), custo(v), "$v"); assertEquals(c.txt("tokens"), tokens(v), "$v"); assertEquals(c.txt("duracao"), duracao(v?.toLong()), "$v"); assertEquals(c.txt("curta"), duracaoCurta(v?.toLong() ?: 0), "$v")
            if (v == null || v == Math.rint(v)) assertEquals(c.txt("bytes"), tamanho(v?.toLong() ?: 0), "$v")
        }
    }
    @Test fun csv() { for (c in casos("conversa-csv")) assertEquals(c["r"]!!.jsonArray.map { l -> l.jsonArray.map { it.jsonPrimitive.content } }, lerTabela(c.txt("t"), c.sim("tsv")), c.txt("t")) }

    @Test fun trechosSoMudamNoFim() {
        val a = "arq_abcdefghij0123456789"
        assertEquals(listOf(TrechoConversa.Texto("Oi."), TrechoConversa.Texto("- a\n\n- b"), TrechoConversa.ArquivoConversa(a), TrechoConversa.Texto("Fim.")), trechos("Oi.\n\n- a\n\n- b\n\n[[arquivo:$a]]\n\nFim.\n[[titulo: X]]"))
        assertEquals(listOf(TrechoConversa.Texto("```\na\n\nb\n```"), TrechoConversa.Texto("c")), trechos("```\na\n\nb\n```\n\nc"))
        val t = "Um.\n\nDois com **negrito**.\n\n1. x\n\n   y\n\nTrês."
        var antes = emptyList<TrechoConversa>()
        for (i in 1..t.length) { val v = trechos(t.take(i), true); assertEquals(antes.dropLast(1), v.take(maxOf(0, antes.size - 1))); antes = v }
        assertEquals(4, antes.size)
        assertEquals(listOf(TrechoConversa.Texto("Segue:")), trechos("Segue: [[arquivo:arq_ab", true)); assertEquals(listOf(TrechoConversa.Texto("Segue:")), trechos("Segue: [", true))
    }
    @Test fun eventosAoVivoLinhaALinha() {
        val l = LeitorSse(); val fora = "id: 0\nevent: message.delta\ndata: {\"delta\":\"a\"}\n\n: keepalive\n\nid: 7\ndata: {\"event\":\"x\",\ndata: \"b\":1}\n\ndata:sem espaço\n\n".split("\n").mapNotNull(l::linha)
        assertEquals(listOf(EventoVivo(0, "message.delta", "{\"delta\":\"a\"}"), EventoVivo(7, "message", "{\"event\":\"x\",\n\"b\":1}"), EventoVivo(7, "message", "sem espaço")), fora)
        assertNull(LeitorSse().linha(""))
        assertEquals(listOf(2000L, 4000L, 8000L, 16000L, 30000L, 30000L), (1..6).map(::esperaDe))
    }
    @Test fun nadaMudaDevolveAMesmaLista() { val b = listOf<BlocoConversa>(BlocoConversa.Texto("a")); assertSame(b, aplicarEvento(b, "message.delta", objeto("delta" to ""))); assertSame(b, aplicarEvento(b, "tool.completed", objeto("tool_call_id" to "x"))) }
    @Test fun conversasPorDia() {
        val h = LocalDate.of(2026, 12, 22); fun em(d: Int, hora: Int = 9) = h.minusDays(d.toLong()).atTime(hora, 5).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val l = listOf(Conversa("a", "Café", em(0)), Conversa("b", "Bolo", em(1)), Conversa("c", "Plano", em(4)), Conversa("d", "Velha", em(40)), Conversa("e", "Antiga", em(400)))
        assertEquals(listOf("Hoje" to listOf("a"), "Ontem" to listOf("b"), "Esta semana" to listOf("c"), "Mais antigas" to listOf("d", "e")), agruparConversas(l, "", h).map { it.first to it.second.map { c -> c.id } })
        assertEquals(listOf("Café"), agruparConversas(l, "CAFE", h).flatMap { it.second }.map { it.titulo })
        assertEquals(listOf("agora", "09:05", "09:05", "sex", "12/11", "17/11/25"), listOf(quandoConversa(em(0, 10), h, em(0, 10) + 5000), quandoConversa(em(0), h, em(0, 12)), quandoConversa(em(1), h, em(0, 12)), quandoConversa(em(4), h, em(0, 12)), quandoConversa(em(40), h, em(0, 12)), quandoConversa(em(400), h, em(0, 12))))
    }
    @Test fun miudezas() {
        assertEquals("Criou tarefa: Pagar luz", fraseMudanca(objeto("acao" to "criar", "modulo" to "tasks", "tipo" to "tarefa", "titulo" to "Pagar luz")))
        assertEquals("Apagou evento na agenda (desfeita)", fraseMudanca(objeto("acao" to "apagar", "modulo" to "gcal", "desfeita" to true)))
        assertEquals("Oi", semMarcadores("Oi\n\n[[arquivo:arq_abcdefghij0123456789]]\n[[titulo: a]]"))
        assertEquals("0:05", relogio(5000)); assertEquals("1 h 02", relogio(3_720_000))
        assertEquals("PDF", nomeDoTipo("application/pdf", "a.pdf")); assertEquals("DWG", nomeDoTipo("application/octet-stream", "a.dwg"))
    }
    @Test fun conversaAtivaMesmoSoComAgente() {
        fun c(vararg p: Pair<String, Any?>) = conversaDe(objeto("id" to "c", "atualizada" to 5, *p))
        fun ag(r: Int, f: Int) = "agentes" to objeto("rodando" to r, "fila" to f)
        assertEquals(EstadoDaConversa.PARADA, c().estado); assertFalse(c().ativa)
        assertEquals(EstadoDaConversa.RAMI, c("trabalhando" to true, ag(2, 0)).estado)
        assertEquals(EstadoDaConversa.AGENTE, c("trabalhando" to false, ag(1, 1)).estado); assertEquals(EstadoDaConversa.FILA, c(ag(0, 1)).estado)
        // quem espera por ele vem antes de tudo, seja a Rami ou um agente
        assertEquals(EstadoDaConversa.PRECISA, c("trabalhando" to true, "precisa" to true).estado); assertEquals(EstadoDaConversa.PRECISA, c("precisa" to true, ag(1, 0)).estado)
        assertEquals(listOf("precisa de você", "Rami pensando", "1 agente trabalhando", "2 agentes trabalhando", "1 agente na fila", ""),
            listOf(c("precisa" to true), c("trabalhando" to true), c(ag(1, 0)), c(ag(2, 1)), c(ag(0, 1)), c()).map { it.frase })
        // só agente trabalhando não é a conversa ocupada: a próxima mensagem não vai para a fila
        assertFalse(c(ag(1, 0)).trabalhando)
    }
    @Test fun entradaMostraAsRecentesEAsAtivasQueFicaramParaTras() {
        val l = (1..8).map { Conversa("$it", "c$it", 100L - it, agentes = if (it == 6) 1 else 0, precisa = it == 8) }
        assertEquals(listOf("1", "2", "3", "8", "6"), recentesDaEntrada(l).map { it.id }); assertEquals(listOf("1", "2", "3"), recentesDaEntrada(l.take(5)).map { it.id })
    }
    @Test fun oQueABarraDoComputadorDiz() {
        val a = Conversa("a", "Agenda", 3, agentes = 1); val b = Conversa("b", "Backup", 2, trabalhando = true); val p = Conversa("p", "Pasta", 1, agentes = 1, precisa = true); val q = Conversa("q", "Quieta", 9)
        assertEquals(null, resumoDasAtivas(listOf(q), emptySet()))
        assertEquals(ResumoDasAtivas("1 agente trabalhando", EstadoDaConversa.AGENTE, "a"), resumoDasAtivas(listOf(q, a), emptySet()))
        assertEquals(ResumoDasAtivas("2 conversas trabalhando", EstadoDaConversa.RAMI, ""), resumoDasAtivas(listOf(q, a, b), emptySet()))
        // o pedido aparece mesmo entre outras, e leva direto a ele; a conversa que já está à vista não precisa de lembrete
        assertEquals(ResumoDasAtivas("precisa de você", EstadoDaConversa.PRECISA, "p"), resumoDasAtivas(listOf(q, a, b, p), emptySet()))
        assertEquals(ResumoDasAtivas("Rami pensando", EstadoDaConversa.RAMI, "b"), resumoDasAtivas(listOf(a, b, p), setOf("a", "p")))
    }
}
