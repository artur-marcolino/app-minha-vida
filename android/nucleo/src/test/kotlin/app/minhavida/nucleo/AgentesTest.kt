package app.minhavida.nucleo

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AgentesTest {
    private fun ag(id: String, estado: String, inicio: Long = 0, fim: Long = 0, criado: Long = 0, ultima: Long = 0, pedidos: List<Any> = emptyList(), vararg mais: Pair<String, Any?>) =
        agenteDe(objeto("id" to id, "titulo" to id, "estado" to estado, "criado" to criado, "inicio" to inicio, "fim" to fim, "ultima" to ultima, "conversa" to objeto("id" to "c1", "titulo" to "Ideias"), "pedidos" to pedidos).com(*mais))
    private val pede = listOf(objeto("id" to "p1", "comando" to "servidor/instalar.sh", "motivo" to "Publicar"))

    @Test fun gruposNaOrdemDaMaquete() {
        val l = listOf(ag("fila", "fila", criado = 9), ag("novo", "rodando", inicio = 50), ag("velho", "rodando", inicio = 10), ag("ok2", "rodando", ultima = 8, pedidos = pede), ag("ok1", "rodando", ultima = 3, pedidos = listOf(objeto("id" to "p2"))),
            ag("ontem", "falhou", fim = 5), ag("hoje", "pronto", fim = 20), ag("parado", "parado", fim = 7))
        val g = agruparAgentes(l)
        assertEquals(listOf("ok1", "ok2"), g.precisa.map { it.id })
        assertEquals(listOf("velho", "novo", "fila"), g.trabalhando.map { it.id })
        assertEquals(listOf("hoje", "parado", "ontem"), g.terminados.map { it.id })
        // respondido daqui: volta para "trabalhando" na hora
        val d = agruparAgentes(l, setOf("p1"))
        assertEquals(listOf("ok1"), d.precisa.map { it.id }); assertTrue(d.trabalhando.any { it.id == "ok2" })
        assertTrue(agruparAgentes(emptyList()).vazio)
        // agente parado com pedido que sobrou não pede mais nada
        assertNull(ag("x", "parado", pedidos = pede).pedidoAberto())
    }
    @Test fun frasesDoPedido() {
        val p = ag("a", "rodando", pedidos = pede).pedidoAberto()!!
        assertEquals("quer publicar", querFazer(p)); assertEquals("Quer publicar: servidor/instalar.sh", pedidoNaLista(p))
        assertEquals("Quer mudar um lançamento ou uma conta já registrados.", pedidoNaLista(PedidoDeOk("1", "", "Mudar um lançamento ou uma conta já registrados")))
        assertEquals("pede o seu OK: script execution via heredoc", querFazer(PedidoDeOk("1", "x", "script execution via heredoc")))
        assertEquals("Quer rodar um comando: rm x", pedidoNaLista(PedidoDeOk("1", "\n  rm x\nls", "")))
    }
    @Test fun segundaLinha() {
        assertEquals("Espera uma vaga", linhaDoAgente(ag("a", "fila")))
        // o servidor diz por que ele espera: na fila, ou no meio do trabalho, pausado até chegar a vez do programa pesado
        val motivo = "na fila porque só cabe um trabalho pesado por vez, e agora é a vez de \"App\"; começa sozinho quando der"
        assertEquals(motivo.replaceFirstChar { it.uppercase() }, linhaDoAgente(ag("a", "fila", mais = arrayOf("espera" to motivo))))
        assertEquals("Pausado até chegar a vez dele", linhaDoAgente(ag("a", "rodando", mais = arrayOf("espera" to "pausado até chegar a vez dele", "etapa" to objeto("tool" to "terminal", "previa" to "npm test", "fim" to 0)))))
        assertEquals("Pronto", linhaDoAgente(ag("a", "pronto", mais = arrayOf("espera" to ""))))
        assertEquals("Começando", linhaDoAgente(ag("a", "rodando")))
        assertEquals("Lendo Agenda.kt", linhaDoAgente(ag("a", "rodando", mais = arrayOf("etapa" to objeto("tool" to "read_file", "previa" to "Agenda.kt", "fim" to 0)))))
        assertEquals("Falhou: o site pediu login", linhaDoAgente(ag("a", "falhou", mais = arrayOf("resultado" to "\n**O site pediu login**\n\nDetalhes"))))
        assertEquals("Falhou: PDF vazio", linhaDoAgente(ag("a", "falhou", mais = arrayOf("resultado" to "- PDF vazio"))))
        assertEquals("Falhou", linhaDoAgente(ag("a", "falhou"))); assertEquals("Pronto", linhaDoAgente(ag("a", "pronto"))); assertEquals("Parado por você", linhaDoAgente(ag("a", "parado")))
    }
    @Test fun tempos() {
        assertEquals(listOf("agora", "1 min", "59 min", "1 h", "2 h 05"), listOf(59_999L, 60_000, 3_599_000, 3_600_000, 7_500_000).map(::tempoCorrido))
        assertEquals(listOf("agora", "há 8 s", "há 1 min", "há 3 h", "há 1 dia", "há 2 dias"), listOf(-5L, 8_000, 61_000, 3 * 3_600_000L, 86_400_000, 172_800_000).map(::haQuanto))
        val h = LocalDate.of(2026, 12, 23); fun em(d: Int, m: Int = 12) = LocalDate.of(2026, m, d).atTime(14, 20).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(listOf("14:20", "ontem", "seg", "02/12", ""), listOf(quandoTerminou(em(23), h), quandoTerminou(em(22), h), quandoTerminou(em(21), h), quandoTerminou(em(2), h), quandoTerminou(0, h)))
    }
    @Test fun barraEDetalhes() {
        val m = 60_000L
        assertEquals("TRABALHANDO 12 MIN", estadoDoAgente("rodando", m, 0, false, 13 * m)); assertEquals("TRABALHANDO", estadoDoAgente("rodando", m, 0, false, m + 5)); assertEquals("ESPERANDO VOCÊ", estadoDoAgente("rodando", m, 0, true, 13 * m))
        assertEquals("PRONTO · 3 MIN", estadoDoAgente("pronto", m, 4 * m, false, 99 * m)); assertEquals("NA FILA", estadoDoAgente("fila", 0, 0, false, m)); assertEquals("FALHOU", estadoDoAgente("falhou", m, 2 * m, false, m))
        assertEquals("Opus 5.6, raciocínio alto", modeloDoAgente(ag("a", "rodando", mais = arrayOf("modelo" to "Claude Opus 5.6", "esforco" to "high")))); assertEquals("", modeloDoAgente(ag("a", "fila")))
        val c = agenteDe(objeto("id" to "a", "estado" to "rodando", "pedido" to "faça", "tarefas" to listOf(objeto("texto" to "Ler", "estado" to "completed"))), true)
        assertEquals(listOf(ItemDaConversa("Ler", "completed")), c.tarefas); assertTrue(c.completo && c.pedido == "faça" && c.conversa == "")
    }
}
