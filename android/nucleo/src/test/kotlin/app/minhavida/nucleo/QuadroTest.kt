package app.minhavida.nucleo

import kotlin.test.*

class QuadroTest {
    private val agora = 100 * 3600_000L; private val min = 60_000L; private val h = 60 * min
    private fun ag(id: String, estado: String, vararg mais: Pair<String, Any?>) = agenteDe(objeto(*(mapOf<String, Any?>("id" to id, "titulo" to id, "estado" to estado, "inicio" to agora - h, "ultima" to agora - min) + mais).toList().toTypedArray()))
    private val pede = "pedidos" to listOf(objeto("id" to "p1", "comando" to "x", "motivo" to "Publicar"))
    private fun etapa(tool: String, comando: String = "", fim: Long = 0) = "etapa" to objeto("tool" to tool, "previa" to "", "comando" to comando, "fim" to fim)
    private fun q(vararg l: Agente, respondidos: Set<String> = emptySet()) = montarQuadro(l.toList(), listOf(Ideia("i", "Ideia", "x")), respondidos, agora)
    private fun ids(l: List<Agente>) = l.map { it.id }

    @Test fun cadaUmNaSuaColuna() {
        val x = q(ag("f2", "fila"), ag("f1", "fila"), ag("novo", "rodando", "inicio" to agora - min, etapa("terminal")), ag("velho", "rodando", etapa("terminal")), ag("calado", "rodando", "inicio" to agora - min, "ultima" to agora - 31 * min), ag("ok", "rodando", pede),
            ag("parei", "parado", "fim" to agora - min), ag("quebrou", "falhou", "fim" to agora - h), ag("fim1", "pronto", "fim" to agora - h), ag("fim2", "pronto", "fim" to agora - min))
        assertEquals(listOf("f2", "f1"), ids(x.fila), "a ordem é a do servidor"); assertEquals(listOf("calado", "velho", "novo"), ids(x.fazendo)); assertEquals(listOf("ok", "quebrou", "parei"), ids(x.voce)); assertEquals(listOf("fim2", "fim1"), ids(x.pronto))
        assertEquals(ColunaDoQuadro.VOCE, x.colunaDe("ok")); assertEquals(ColunaDoQuadro.IDEIAS, x.colunaDe("i")); assertNull(x.colunaDe("nada"))
        assertEquals(listOf("ok"), ids(q(ag("ok", "rodando", pede), respondidos = setOf("p1")).fazendo), "respondeu: volta a trabalhar na hora")
    }
    @Test fun oQueSaiDoQuadro() {
        val x = q(ag("fora", "pronto", "fim" to agora - min, "fora" to agora), ag("tirado", "falhou", "fim" to agora - min, "fora" to agora), ag("ontem", "pronto", "fim" to agora - 25 * h), ag("antigo", "parado", "fim" to agora - 49 * h), ag("vale", "parado", "fim" to agora - 47 * h))
        assertEquals(listOf("vale"), ids(x.voce)); assertTrue(x.pronto.isEmpty()); assertEquals(12, montarQuadro(List(40) { ag("p$it", "pronto", "fim" to agora - it * min) }, emptyList(), agora = agora).pronto.size)
        assertTrue(montarQuadro(emptyList(), emptyList()).vazio)
    }
    @Test fun oQueORoboMostra() {
        fun e(vararg m: Pair<String, Any?>) = estadoDoRobo(ag("a", "rodando", *m), emptySet(), agora)
        val aj = "ajudantes" to listOf(objeto("id" to "1", "meta" to "Ler as vagas", "estado" to "trabalhando"))
        assertEquals("pensando", e()); assertEquals("trabalhando", e(etapa("terminal"))); assertEquals("pensando", e(etapa("terminal", fim = 5))); assertEquals("esperando", e(aj, etapa("delegate_task", fim = 5))); assertEquals("trabalhando", e(aj, etapa("read_file")), "ele trabalha enquanto os ajudantes trabalham")
        assertEquals("vez", e("espera" to "pausado")); assertEquals("pede", e(pede, "espera" to "x")); assertEquals("quieto", e("ultima" to agora - 31 * min)); assertEquals("trabalhando", e("ultima" to agora - 29 * min, etapa("terminal"))); assertEquals("esperando", e(aj, "ultima" to agora - 3 * h), "ajudante trabalhando não é silêncio")
        fun ac(t: String, c: String = "") = acaoDoRobo(BlocoConversa.Etapa("", t, "", c))
        assertEquals(listOf("lendo", "escrevendo", "pesquisando", "navegando", "olhando", "testando", "rodando", "chamando", "pensando"), listOf(ac("read_file"), ac("patch"), ac("web_search"), ac("browser_exec"), ac("vision_analyze"), ac("terminal", "npm test"), ac("terminal", "ls"), ac("delegate_task"), acaoDoRobo(null)))
        for (a in listOf("lendo", "escrevendo", "pesquisando", "navegando", "olhando", "testando", "rodando", "chamando", "pensando")) assertTrue(a in Robo.ACOES, a)
    }
    @Test fun frasesDoCartao() {
        fun p(a: Agente) = passoDoRobo(a, estadoDoRobo(a, emptySet(), agora), agora)
        assertEquals("Espera “Emulador”", p(ag("a", "fila", "motivo" to "Espera “Emulador”"))); assertEquals("Na fila porque x", p(ag("a", "fila", "espera" to "na fila porque x")), "servidor antigo"); assertEquals("Sem sinal há 42 min", p(ag("a", "rodando", "ultima" to agora - 42 * min)))
        assertEquals("Achei três hotéis.", p(ag("a", "pronto", "resultado" to "**Achei três hotéis.**\n\nO resto"))); assertEquals("Parou por erro", p(ag("a", "falhou"))); assertEquals("Começando", p(ag("a", "rodando"))); assertEquals("Pensando no próximo passo", p(ag("a", "rodando", etapa("terminal", "ls", 5))))
    }
    @Test fun paraOndeCadaUmPodeIr() {
        val c = ColunaDoQuadro.entries; assertEquals(listOf(Mover.COMECAR, Mover.GUARDAR, Mover.PARAR, null, Mover.DE_NOVO), c.map { podeIr(it, if (it == ColunaDoQuadro.VOCE) "pede" else "x")?.second })
        assertEquals(ColunaDoQuadro.FILA to Mover.TENTAR, podeIr(ColunaDoQuadro.VOCE, "falhou")); assertEquals(ColunaDoQuadro.FILA to Mover.RETOMAR, podeIr(ColunaDoQuadro.VOCE, "parado"))
        assertEquals("Ele está esperando a sua resposta", porqueNaoVai("pede", ColunaDoQuadro.FILA)); assertEquals("Só o próprio agente chega aí", porqueNaoVai("fila", ColunaDoQuadro.PRONTO))
    }
    @Test fun ordemDaFila() {
        val f = listOf("a", "b", "c"); assertEquals(listOf("c", "a", "b"), reordenar(f, "c", 0)); assertEquals(listOf("b", "a", "c"), reordenar(f, "a", 1)); assertNull(reordenar(f, "a", 0)); assertNull(reordenar(f, "a", 3)); assertNull(reordenar(f, "x", 1))
    }
    @Test fun titulos() {
        assertEquals("Comparar o seguro do carro em cinco seguradoras di…", tituloDaIdeia("comparar o seguro do carro em cinco seguradoras diferentes antes de março")); assertEquals("Água  do  mar".replace("  ", " "), tituloDaIdeia(" água \n do  mar "))
    }
    @Test fun servidorAntigoSemRoboGravado() { val a = ag("api_1", "rodando", "titulo" to "Consertar o app"); assertEquals("chave", a.oficio); assertTrue(a.cor in Robo.ORDEM); assertEquals(a.cor, ag("api_1", "pronto").cor); assertFalse(a.segura) }
    @Test fun tituloEmLinhasParecidas() { // cada letra vale 10, e o espaço também
        fun q(t: String, primeira: Int, resto: Int): String? { val p = Regex("\\S+").findAll(t).toList(); val l = equilibra(FloatArray(p.size) { p[it].range.first * 10f }, FloatArray(p.size) { (p[it].range.last + 1) * 10f }, primeira.toFloat(), resto.toFloat()) ?: return null
            return l.indices.joinToString("/") { i -> p.subList(l[i], l.getOrNull(i + 1) ?: p.size).joinToString(" ") { it.value } } }
        assertEquals("Comparar o/seguro do carro", q("Comparar o seguro do carro", 200, 240)); assertEquals("Achar horário/na academia", q("Achar horário na academia", 180, 210)); assertEquals("Luz", q("Luz", 100, 130))
        assertEquals("Uma linha só", q("Uma linha só", 120, 150), "coube na primeira: não quebra"); assertEquals("Uma/linha só", q("Uma linha só", 110, 150), "o botão do canto tira largura só da primeira"); assertNull(q("Otorrinolaringologista", 100, 130)); assertNull(q("Ver otorrinolaringologista", 100, 130)); assertNull(q("", 100, 130))
    }
}
