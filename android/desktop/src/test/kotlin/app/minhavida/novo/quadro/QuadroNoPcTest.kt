package app.minhavida.novo.quadro

import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.*
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.*

/** O Quadro no computador: arrastar com o mouse, os botões que fazem o mesmo, o desfazer, a recusa e a falta de rede. As regras do servidor de verdade estão em tools/test/quadro.test.mjs. */
@OptIn(ExperimentalTestApi::class)
class QuadroNoPcTest : ProvaDoNovoPc() {
    private val ideias = CopyOnWriteArrayList<JsonObject>(); private val agentes = CopyOnWriteArrayList<JsonObject>(); private val feitos = CopyOnWriteArrayList<String>(); @Volatile private var recusa: String? = null
    private fun ag(id: String, titulo: String, estado: String, vararg mais: Pair<String, Any?>) = objeto("id" to id, "titulo" to titulo, "estado" to estado, "criado" to 1, "inicio" to System.currentTimeMillis() - 120_000, "ultima" to System.currentTimeMillis(), "fim" to if (estado == "fila" || estado == "rodando") null else System.currentTimeMillis(), "cor" to "coral", "oficio" to "chave", "conversa" to objeto("id" to "c1", "titulo" to "x"), *mais)
    private fun poe(id: String, estado: String, vararg mais: Pair<String, Any?>) { agentes.replaceAll { if (it.id == id) it.com("estado" to estado, *mais) else it } }

    /** Um servidor pequeno, só com o que o Quadro pede. Anota cada pedido que muda algo. */
    private fun montaCena() {
        cena(); ideias += objeto("id" to "seguro", "titulo" to "Comparar o seguro", "texto" to "Comparar o seguro", "de" to "dono", "criada" to 5, "oficio" to "luneta")
        agentes += listOf(ag("f1", "Primeiro da fila", "fila", "motivo" to "Começa já"), ag("f2", "Segundo da fila", "fila", "motivo" to "Começa já"), ag("f3", "Terceiro da fila", "fila", "motivo" to "Começa já"), ag("r1", "Conserto do lembrete", "rodando"), ag("p1", "Planilha do fretado", "pronto", "resultado" to "Planilha pronta."))
        sv.quadro = f@{ m, p, c ->
            if (!p.startsWith("/api/hermes/agentes") && !p.startsWith("/api/hermes/ideias")) return@f null
            if (m != "GET") { feitos += "$m ${p.removePrefix("/api/hermes/")} ${c?.filterKeys { it != "texto" || p.endsWith("ideias") }?.values?.joinToString(",") { it.toString().replace("\"", "") }.orEmpty()}".trim()
                recusa?.let { return@f 409 to objeto("error" to objeto("code" to "agente_ocupado", "message" to it)) } }
            val partes = p.removePrefix("/api/hermes/").split('/')
            fun nasce(i: JsonObject): JsonObject { val a = agentes.find { it.id == "de_${i.id}" } ?: ag("de_${i.id}", tituloDaIdeia(i.txt("texto")), "fila", "segura" to true, "motivo" to "Começa em instantes").also { agentes += it }; ideias.removeIf { it.id == i.id }; return a }
            val r = when {
                m == "GET" && partes.size == 1 -> objeto("agentes" to agentes.toList(), "ideias" to ideias.toList(), "limite" to 5)
                m == "GET" -> objeto("agente" to (agentes.find { it.id == partes[1] } ?: return@f 404 to objeto()))
                p.endsWith("/ordem") -> { val ids = c!!["ids"].lista()!!.map { it.jsonPrimitive.content }; val f = ids.map { id -> agentes.first { it.id == id } }.iterator(); agentes.replaceAll { if (it.txt("estado") == "fila") f.next() else it }; objeto("ok" to true) }
                partes == listOf("ideias") -> { val i = ideias.find { it.id == c!!.id } ?: objeto("id" to c!!.id, "titulo" to tituloDaIdeia(c.txt("texto")), "texto" to c.txt("texto"), "criada" to 9, "de" to "dono"); if (c!!.sim("comecar")) objeto("agente" to nasce(i)) else { ideias.removeIf { it.id == i.id }; ideias += i; objeto("ideia" to i.id) } }
                p.endsWith("/descartar") -> { ideias.removeIf { it.id == partes[1] && !c!!.sim("volta") }; objeto("ok" to true) }
                p.endsWith("/voltar") -> { val a = agentes.first { it.id == partes[1] }; if (a.id.startsWith("de_")) { agentes.remove(a); ideias += objeto("id" to a.id.removePrefix("de_"), "titulo" to a.txt("titulo"), "texto" to a.txt("titulo"), "criada" to 5) } else poe(a.id, if (a.id.startsWith("p")) "pronto" else "fila"); objeto("ok" to true) }
                p.endsWith("/parar") -> { poe(partes[1], "parado", "fim" to System.currentTimeMillis()); objeto("ok" to true) }
                p.endsWith("/corrigir") -> { poe(partes[1], "fila"); objeto("ok" to true) }
                p.endsWith("/tirar") -> { poe(partes[1], "pronto", "fora" to if (c!!.sim("volta")) 0 else 5); objeto("ok" to true) }
                p.endsWith("/guardar") -> { val a = agentes.first { it.id == partes[1] }; agentes.remove(a); ideias += objeto("id" to "i_${a.id}", "titulo" to a.txt("titulo"), "texto" to a.txt("titulo"), "criada" to 9); objeto("ok" to true) }
                else -> return@f 404 to objeto()
            }
            200 to r
        }
    }
    private fun quadro(larg: Int = 1920, alt: Int = 1080, f: DesktopComposeUiTest.(MesaPc) -> Unit) { montaCena(); janela(larg, alt) { m -> runOnIdle { m.trocar("chat/agentes") }; ate("o quadro abriu") { cs.agentes.lista != null && ha("Pedir algo novo") }; anda(900); f(m) } }
    private fun ComposeUiTest.meio(t: String): Offset = onAllNodes(hasContentDescription(t, true) or hasText(t, true), useUnmergedTree = true).onFirst().fetchSemanticsNode().boundsInRoot.center
    /** O robô do cartão: fica à esquerda do título dele. */
    private fun ComposeUiTest.robo(titulo: String): Offset = onAllNodes(hasText(titulo), useUnmergedTree = true).onFirst().fetchSemanticsNode().boundsInRoot.let { Offset(it.left - 50f, it.center.y) }
    private fun ComposeUiTest.leva(de: Offset, ate: Offset, passos: Int = 8) { onRoot().performMouseInput { moveTo(de); press() }; repeat(passos) { i -> onRoot().performMouseInput { moveTo(de + (ate - de) * ((i + 1f) / passos)) }; mainClock.advanceTimeBy(32) }; onRoot().performMouseInput { release() }; anda(500) }
    private fun ComposeUiTest.coluna(nome: String) = Offset(meio("$nome:").x, 700f)

    @Test fun `arrastar a ideia ate a Fila comeca, e o Desfazer devolve a ideia`() = quadro { leva(robo("Comparar o seguro"), coluna("Fila")); ate("pediu para começar") { feitos.any { it.startsWith("POST ideias") && "true" in it } }; assertTrue(ha("vai começar")); ate("na fila") { cs.agentes.lista!!.any { it.id == "de_seguro" } && cs.agentes.ideias.isEmpty() }
        clica("Desfazer"); ate("desfez no servidor") { "POST agentes/de_seguro/voltar" in feitos }; ate("a ideia voltou") { cs.agentes.ideias.any { it.id == "seguro" } && cs.agentes.lista!!.none { it.id == "de_seguro" } } }
    @Test fun `gesto sem querer nao dispara nada`() = quadro { val r = robo("Comparar o seguro"); leva(r, r + Offset(5f, 0f)); leva(r, r + Offset(60f, 40f)); leva(r, coluna("Fazendo")); assertTrue(ha("Só o próprio agente chega aí") || ha("Daqui ele não vai")); leva(r, Offset(r.x, 15f)); onRoot().performMouseInput { moveTo(r); press() }; anda(900); onRoot().performMouseInput { release() }; anda(300)
        assertEquals(emptyList(), feitos.toList(), "nenhum pedido saiu"); assertEquals(listOf("seguro"), cs.agentes.ideias.map { it.id }) }
    @Test fun `clique com a mao tremendo abre o agente em vez de levar o robo`() = quadro { m -> val r = robo("Conserto do lembrete"); onRoot().performMouseInput { moveTo(r); press() }; anda(60); onRoot().performMouseInput { moveTo(r + Offset(with(density) { 3.dp.toPx() }, 0f)) }; anda(60); onRoot().performMouseInput { release() }; ate("abriu") { m.painel?.coluna?.tela?.id == "chat/agente" }; assertEquals(emptyList(), feitos.toList()) }
    @Test fun `todo gesto tem botao que faz o mesmo`() = quadro { clica("Começar Comparar o seguro"); ate("começou") { feitos.any { it.startsWith("POST ideias") } }; clica("Passar Segundo da fila um lugar à frente"); ate("subiu") { feitos.any { it.startsWith("PUT agentes/ordem [f2,f1,f3") } }
        clica("Mover Terceiro da fila"); anda(200); clica("Guardar nas Ideias"); ate("guardou") { "POST agentes/f3/guardar" in feitos }; clica("Mover Conserto do lembrete"); anda(200); clica("Parar"); ate("parou") { "POST agentes/r1/parar" in feitos }; ate("foi para Precisa de você") { cs.agentes.lista!!.first { it.id == "r1" }.estado == "parado" }
        clica("Mover Planilha do fretado"); anda(200); clica("Tirar do quadro"); ate("tirou") { "POST agentes/p1/tirar false" in feitos }; ate("saiu da tela") { !ha("Planilha do fretado") }; clica("Desfazer"); ate("voltou") { ha("Planilha do fretado") } }
    @Test fun `na Fila, arrastar para cima muda a ordem uma vez so`() = quadro { leva(robo("Terceiro da fila"), robo("Primeiro da fila") + Offset(0f, -10f), 14); ate("mandou a ordem") { feitos.any { it.startsWith("PUT agentes/ordem") } }; anda(500); assertEquals(listOf("PUT agentes/ordem [f3,f1,f2]"), feitos.toList()); assertEquals(listOf("f3", "f1", "f2"), cs.agentes.lista!!.filter { it.estado == "fila" }.map { it.id }) }
    @Test fun `o servidor recusou, tudo volta e a tela diz por que`() = quadro { recusa = "Ele acabou de começar."; clica("Mover Primeiro da fila"); anda(200); clica("Guardar nas Ideias"); ate("disse") { ha("Ele acabou de começar.") }; ate("continua na fila") { cs.agentes.lista!!.first().let { it.id == "f1" && it.estado == "fila" } && cs.agentes.ideias.size == 1 }
        recusa = "Limite de mensagens do dia atingido."; clica("Começar Comparar o seguro"); ate("disse") { ha("Limite de mensagens") }; ate("a ideia voltou") { ha("Comparar o seguro") && cs.agentes.ideias.size == 1 && cs.agentes.lista!!.none { it.id == "seguro" } } }
    @Test fun `sem rede nada comeca, e a ideia escrita fica no aparelho ate poder ir`() = quadro { sv.fora = true; clica("Começar Comparar o seguro"); ate("disse", 20) { ha("Nada começou") }; assertEquals(1, cs.agentes.ideias.size)
        clica("Anotar uma ideia"); anda(200); onAllNodes(hasSetTextAction()).onFirst().performTextInput("trocar o filtro da cafeteira"); tecla(Key.Enter); anda(300); assertTrue(ha("Trocar o filtro da cafeteira") && ha("Guardada neste aparelho")); assertTrue("cafeteira" in app.mv.prefs.getString("quadro.ideias", "").orEmpty(), "sobrevive a fechar o app")
        sv.fora = false; ate("foi sozinha", 40) { feitos.any { "cafeteira" in it } && cs.agentes.ideias.none { it.aqui } }; assertEquals(1, feitos.count { "cafeteira" in it }); assertNull(app.mv.prefs.getString("quadro.ideias", null)); assertEquals(1, cs.agentes.ideias.count { "cafeteira" in it.texto }) }
    @Test fun `pedir algo novo vai direto para a Fila`() = quadro { onAllNodes(hasSetTextAction()).onFirst().performTextInput("pesquisar passagem para Recife"); tecla(Key.Enter); ate("pediu") { feitos.any { "Recife" in it && "true" in it } }; ate("na fila") { cs.agentes.lista!!.any { it.titulo.startsWith("Pesquisar passagem") && it.estado == "fila" } }; assertTrue(ha("vai começar") && ha("Desfazer")) }
    @Test fun `pedir algo novo sem rede guarda o texto nas Ideias`() = quadro { sv.fora = true; onAllNodes(hasSetTextAction()).onFirst().performTextInput("pesquisar passagem para Recife"); tecla(Key.Enter); ate("disse", 20) { ha("Nada começou") }; ate("ficou") { cs.agentes.ideias.any { "Recife" in it.texto && it.aqui } }; assertTrue("Recife" in app.mv.prefs.getString("quadro.ideias", "").orEmpty())
        sv.fora = false; ate("foi como ideia", 40) { feitos.any { "Recife" in it } }; assertTrue(feitos.none { "Recife" in it && "true" in it }, "não começa sozinho depois"); assertTrue(cs.agentes.lista!!.none { "Recife" in it.titulo }) }
    @Test fun `tocar no cartao abre o agente a direita, e tocar de novo fecha`() = quadro { m -> clica("Abrir Conserto do lembrete"); ate("abriu") { m.painel?.coluna?.tela?.id == "chat/agente" && ha("Corrigir este agente") }; clica("Abrir Conserto do lembrete"); ate("fechou") { m.painel == null } }
    @Test fun `com um agente aberto ao lado em 1920, os titulos continuam em palavras inteiras`() = quadro { m -> val l = listOf("Comparar o seguro", "Segundo da fila", "Conserto do lembrete", "Planilha do fretado"); clica("Abrir Conserto do lembrete"); ate("abriu") { m.painel != null && ha("Corrigir este agente") }; anda(900)
        for (t in l) { val b = onAllNodes(hasText(t), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.minBy { it.left }; assertTrue(b.height < with(density) { 72.dp.toPx() }, "“$t” quebrou em mais de três linhas: ${b.height}") } }
    @Test fun `janela estreita mostra uma coluna por vez`() = quadro(1000, 760) { assertTrue(ha("Pedir algo novo")); assertTrue(ha("Fila: 3")) }

    /** Só com MV_FOTOS: as irmãs de u-*.png e p-*.png da maquete. */
    @Test fun fotos() { if (System.getenv("MV_FOTOS") == null) return; cena(); for ((l, a) in listOf(1920 to 1080, 3440 to 1440)) for (e in listOf(false, true)) for (c in listOf("plantao", "muitos", "vazio")) { if (e && c != "plantao") continue
        sv.quadro = { m, p, _ -> if (m != "GET" || !p.startsWith("/api/hermes/agentes")) null else if (p.endsWith("/agentes")) 200 to CenaDoQuadro.lista(c) else CenaDoQuadro.ficha(p.substringAfterLast('/'))?.let { 200 to it } }
        val quem = CenaDoQuadro.lista(c)["agentes"].lista()!!.map { it.obj()!!.id }.toSet() // a lista da cena de antes ainda está na memória: sem esperar a desta, a foto saía com a outra
        janela(l, a, e) { m -> runOnIdle { m.trocar("chat/agentes") }; ate("abriu", 40) { cs.agentes.lista?.map { it.id }?.toSet() == quem && ha("Pedir algo novo") }; anda(1500); foto("quadro-$c-$l${if (e) "-escuro" else ""}"); if (c == "plantao" && !e) { clica("Abrir Internet mais barata"); ate("ao lado") { m.painel != null }; anda(1500); foto("quadro-aberto-$l") } } } }
}
