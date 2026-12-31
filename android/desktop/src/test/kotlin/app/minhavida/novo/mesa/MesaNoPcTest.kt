package app.minhavida.novo.mesa

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import app.minhavida.dados.*
import app.minhavida.novo.CenaDaMesa
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.*
import kotlin.math.abs
import kotlin.test.*

/** A Mesa no computador, com mouse e teclado, conferida pelo que chegou ao servidor. Regras: docs/nativo/MESA.md e a folha de passagem da rodada 2. */
@OptIn(ExperimentalTestApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
class MesaNoPcTest : ProvaDoNovoPc() {
    private lateinit var s: CenaDaMesa
    private fun mesa(quais: Int = 5, larg: Int = 1920, alt: Int = 1080, escuro: Boolean = false, f: DesktopComposeUiTest.(MesaPc) -> Unit) {
        app.mv.prefs.edit().putBoolean("mesa.ligada", true).putBoolean("mesa.existe", true).commit() // antes de alguém ler o ajuste
        cena(); s = CenaDaMesa(System.currentTimeMillis(), quais); sv.quadro = s::responder
        app.mv.mudarItens("tasks") { it + objeto("id" to "cafe", "title" to "Comprar café", "due" to "2026-12-24", "done" to false) }
        janela(larg, alt, escuro, inicio = "chat/mesa") { m -> ate("a mesa abriu") { m.uso.tela.id == "chat/mesa" && (if (quais == 0) ha("A mesa está livre.") else ha("Peça ")) }; anda(); f(m) }
    }
    private fun ComposeUiTest.peca(n: String): Rect = onNodeWithContentDescription("Peça $n").fetchSemanticsNode().boundsInRoot
    private fun ComposeUiTest.tem(n: String) = onAllNodes(hasContentDescription("Peça $n")).fetchSemanticsNodes().isNotEmpty()
    /** Pega pelo título e leva; solta só se pedido. */
    private fun ComposeUiTest.leva(de: Offset, para: Offset, solta: Boolean = true) { onRoot().performMouseInput { moveTo(de); press(); for (i in 1..12) { moveTo(de + (para - de) * (i / 12f)); advanceEventTime(16) } }; anda(300); if (solta) { onRoot().performMouseInput { release() }; anda() } }
    private fun Rect.titulo() = Offset(left + 90, top + 26)
    private fun ComposeUiTest.caixa() = onNode(hasSetTextAction() and (hasContentDescription("Escreva para a Rami") or hasContentDescription("O que fazer com isso?")))
    private fun ComposeUiTest.escrito() = caixa().fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    @Test fun `abre com as pecas de verdade, sem uma por cima da outra, e o que espera por ele a direita`() { mesa { _ -> for (n in listOf("Gastos do mês", "Gráfico de gastos", "Publicar a correção", "Resumo da aula", "Comprar café")) assertTrue(tem(n), n); assertTrue(ha("Espera você") && ha("R$ 1.059,90") && ha("Montando o gráfico")); val l = s.pecas.values.map { peca(it.txt("titulo")) }
        for (i in l.indices) for (j in i + 1 until l.size) assertFalse(l[i].deflate(2f).overlaps(l[j].deflate(2f)), "peças $i e $j"); foto("mesa-1920-5") } }
    @org.junit.jupiter.api.RepeatedTest(20) fun `mover guarda o lugar, nao chama ninguem e o Ctrl Z devolve`() { mesa { _ -> val antes = peca("Comprar café"); val n = sv.corpos.size; val alvo = peca("Resumo da aula"); leva(antes.titulo(), alvo.titulo() + Offset(-60f, 0f)); val depois = peca("Comprar café"); assertTrue(abs(depois.left - antes.left) + abs(depois.top - antes.top) > 60, "andou: $antes $depois")
        assertTrue(ha("Desfazer: mover Comprar café")); ate("subiu") { s.lugares.any { (it as? kotlinx.serialization.json.JsonObject)?.let { l -> l.id == "pc_tarefa01" && l.sim("seu") } == true } }; tecla(Key.Z, ctrl = true); anda(); assertEquals(antes.left, peca("Comprar café").left, 2f); assertEquals(antes.top, peca("Comprar café").top, 2f); assertEquals(n, sv.corpos.size, "nenhuma mensagem saiu") } }
    @Test fun `Esc no meio do arrasto devolve a peca`() { mesa { _ -> val a = peca("Comprar café"); leva(a.titulo(), a.titulo() + Offset(500f, 300f), false); tecla(Key.Escape); anda(); onRoot().performMouseInput { release() }; anda(); assertEquals(a.left, peca("Comprar café").left, 2f); assertFalse(ha("Desfazer:")) } }
    @Test fun `juntar duas tabelas compara, e separar devolve as duas`() { mesa(6) { _ -> val a = peca("Gastos do mês"); val b = peca("Gastos de novembro"); leva(b.titulo(), a.center, false); assertTrue(ha("Comparar"), "o nome aparece antes de soltar"); foto("mesa-1920-juntando"); onRoot().performMouseInput { release() }; anda()
        assertTrue(ha("O que mais muda é Mercado: +R$ 60,00.") || ha("O que mais muda é Mercado: -R$ 60,00."), textos().toString()); foto("mesa-1920-comparar"); clica("Separar"); anda(); assertTrue(tem("Gastos do mês") && tem("Gastos de novembro")) } }
    @Test fun `editar o numero refaz a conta na hora, sem mensagem, e desfazer volta`() { mesa { _ -> val n = sv.corpos.size; val v = onNodeWithContentDescription("Luz: R$ 140,00. Editar"); v.performClick(); anda(200); v.performTextReplacement("200"); tecla(Key.Enter); anda(); assertTrue(ha("R$ 1.119,90")); assertTrue(ha("O total foi de R$ 1.059,90 para R$ 1.119,90.")); ate("subiu") { s.pecas.getValue("pc_gastos01")["edicao"] != null }; assertEquals(n, sv.corpos.size)
        clica("Desfazer: mudar Luz"); anda(); assertTrue(ha("R$ 1.059,90")); ate("desfez lá") { s.pecas.getValue("pc_gastos01")["edicao"] == null } } }
    @Test fun `tirar uma linha da conta`() { mesa { _ -> clica("Mercado, na conta"); anda(); assertTrue(ha("R$ 239,90") && ha("Mercado, fora da conta")) } }
    @Test fun `apontar e falar vai a conversa da peca, com o que ele apontou`() { mesa { _ -> sv.conversa("casa", "Casa"); onRoot().performMouseInput { click(peca("Gastos do mês").titulo()) }; anda(); assertTrue(ha("Tirar Gastos do mês")); caixa().performTextInput("explica isso"); tecla(Key.Enter); ate("chegou") { sv.convs["casa"]!!.recebidas.toList() == listOf("explica isso") }
        assertEquals(listOf("pc_gastos01"), sv.corpos.last()["mesa"].obj()!!["apontadas"].lista()!!.map { (it as kotlinx.serialization.json.JsonPrimitive).content }); assertEquals("", escrito()); sv.termina("casa", "O mercado foi mais da metade."); ate("ela diz") { ha("O mercado foi mais da metade.") } } }
    @Test fun `sem apontar nem mexer, a mensagem e a de sempre`() { mesa { _ -> caixa().performTextInput("como está meu dia?"); tecla(Key.Enter); ate("chegou") { sv.corpos.isNotEmpty() }; assertFalse("mesa" in sv.corpos.last()) } }
    @Test fun `ordem para a mesa nao vira mensagem`() { mesa { _ -> onRoot().performMouseInput { click(peca("Resumo da aula").titulo()) }; anda(); caixa().performTextInput("guarda isso"); tecla(Key.Enter); anda(); assertFalse(tem("Resumo da aula")); ate("guardou") { s.pecas.getValue("pc_texto001").longo("guardada") > 0 }; assertTrue(sv.corpos.isEmpty())
        caixa().performTextInput("traz o resumo da aula"); tecla(Key.Enter); anda(); assertTrue(tem("Resumo da aula")) } }
    @Test fun `fixar, guardar pela lista e as teclas da peca`() { mesa { _ -> clica("Fixar Comprar café"); anda(); assertTrue(ha("Soltar Comprar café")); val r = peca("Resumo da aula"); leva(r.titulo(), Offset(1750f, 520f)); assertFalse(tem("Resumo da aula"), "levada à lista"); val g = peca("Gastos do mês"); onRoot().performMouseInput { click(g.titulo()) }; anda(); tecla(Key.Minus); anda(); assertTrue(peca("Gastos do mês").height < g.height); tecla(Key.Delete); anda(); assertFalse(tem("Gastos do mês"))
        repeat(3) { tecla(Key.Z, ctrl = true); anda() }; assertTrue(tem("Gastos do mês") && tem("Resumo da aula")) } }
    @Test fun `esticar pelo canto muda o tamanho`() { mesa(1) { _ -> tecla(Key.Escape); val a = peca("Gastos do mês"); leva(Offset(a.right - 12, a.bottom - 12), Offset(a.left + 330, a.top + 380)); val b = peca("Gastos do mês"); assertTrue(b.width < a.width && b.height < a.height, "$a $b") } }
    @Test fun `letra digitada em qualquer lugar cai na caixa`() { mesa { _ -> onRoot().performMouseInput { click(peca("Comprar café").titulo()) }; anda(); onRoot().performKeyInput { pressKey(Key.O) }; anda(200); assertTrue(caixa().fetchSemanticsNode().config[SemanticsProperties.Focused]) } }
    @org.junit.jupiter.api.RepeatedTest(20) fun `versao nova nao entra por cima do que ele edita`() { mesa { _ -> onNodeWithContentDescription("Luz: R$ 140,00. Editar").performClick(); anda(200); val c = s.pecas.getValue("pc_gastos01")["conteudo"].obj()!!; s.muda("pc_gastos01", "versao" to 5, "conteudo" to kotlinx.serialization.json.JsonObject(c + objeto("v" to 2, "linhas" to listOf(listOf("Mercado", "R$ 1,00"))))); ate("aviso", 20) { ha("Versão nova pronta. Ver") }; assertTrue(ha("R$ 1.059,90"), "QUAL: perdeu o que ele editava"); clica("Ver a versão nova"); anda(); val foi = ha("no total em 1 linha"); val t0 = System.nanoTime(); while (!ha("no total em 1 linha") && System.nanoTime() - t0 < 8e9) { anda(100); Thread.sleep(20) }; assertTrue(foi, "QUAL: a nova não entrou logo; entrou depois de ${(System.nanoTime() - t0) / 1_000_000} ms: ${ha("no total em 1 linha")}") } }
    @Test fun `sem rede o gesto fica e sobe depois`() { mesa { _ -> sv.fora = true; clica("Guardar Comprar café"); anda(1500); assertFalse(tem("Comprar café")); assertEquals(0L, s.pecas.getValue("pc_tarefa01").longo("guardada")); sv.fora = false; ate("subiu", 40) { s.pecas.getValue("pc_tarefa01").longo("guardada") > 0 } } }
    @Test fun `vazia, cheia, desligada e servidor antigo`() { mesa(0) { m -> assertTrue(ha("Nada espera você")); foto("mesa-1920-0"); s.ligada = false; ate("voltou à conversa", 30) { m.uso.tela.id == "chat/inicio" } } }
    private fun vozDeMentira() { val escuta = { object : Escuta { override fun abrir(ouvir: (ByteArray, Int) -> Unit, perdeu: () -> Unit): String? = null; override fun fechar(depois: () -> Unit) = depois() } }; novaEscuta = { escuta() }
        novoAparelhoDeVoz = { object : AparelhoDeVoz { override fun entrar(perdeu: (String) -> Unit): String? = null; override fun sair() {}; override fun microfone() = escuta(); override fun sinal(s: Sinal) {}; override fun verPortugues(e: (PortuguesLocal) -> Unit) = e(PortuguesLocal.NAO_TEM); override fun baixarPortugues(e: (PortuguesLocal) -> Unit) {}; override fun ouvido(mudou: () -> Unit, falhou: (String) -> Unit): Ouvido = error("")
            override fun boca(comecou: (Int) -> Unit, acabou: (Int) -> Unit) = object : Boca { override fun preparar(pronta: (String?) -> Unit) = pronta(null); override fun falar(n: Int, texto: String) {}; override fun calar() {}; override fun fechar() {} } } } }
    @Test fun `conversar por voz na propria mesa`() { vozDeMentira(); mesa { _ -> sv.conversa("casa", "Casa"); onRoot().performMouseInput { click(peca("Gastos do mês").titulo()) }; anda(); onAllNodesWithContentDescription("Conversar por voz")[0].performClick(); ate("voz") { ha("Ouvindo") && ha("Encerrar") }; assertTrue(tem("Gastos do mês")); anda(); foto("mesa-1920-voz"); assertEquals(listOf("pc_gastos01"), cs.porVoz!!.junto!!.invoke()!!["apontadas"].lista()!!.map { (it as kotlinx.serialization.json.JsonPrimitive).content }); assertEquals("casa", cs.porVoz!!.c.id); clica("Encerrar"); ate("acabou") { cs.porVoz == null } } }
    @Test fun `as maos aparecem com o computador, a frase, o passo e Parar`() { mesa(3) { _ -> s.mao(System.currentTimeMillis()); ate("a peça chegou", 20) { tem("Abrir o relatório") }; anda(); assertTrue(ha("Windows") && ha("Abrindo relatorio.pdf no Windows")); foto("mesa-1920-maos"); onAllNodes(hasContentDescription("Parar Abrir o relatório")).onFirst().performClick(); ate("parou") { s.paradas == 1 }; assertTrue(sv.corpos.isEmpty()) } }
    @Test fun `colar imagem na Mesa, pelo teclado e pelo menu, vai na mensagem`() { val f = java.awt.datatransfer.DataFlavor.imageFlavor; val foto = java.awt.image.BufferedImage(60, 40, java.awt.image.BufferedImage.TYPE_INT_RGB)
        val t = object : java.awt.datatransfer.Transferable { override fun getTransferDataFlavors() = arrayOf(f); override fun isDataFlavorSupported(x: java.awt.datatransfer.DataFlavor) = x == f; override fun getTransferData(x: java.awt.datatransfer.DataFlavor): Any = foto }
        val awt = java.awt.datatransfer.Clipboard("prova").apply { setContents(t, null) }; copiado = object : androidx.compose.ui.platform.Clipboard { override val nativeClipboard: Any get() = awt; override suspend fun getClipEntry() = androidx.compose.ui.platform.ClipEntry(t); override suspend fun setClipEntry(clipEntry: androidx.compose.ui.platform.ClipEntry?) {} }
        mesa { _ -> caixa().performTextInput("olha isto"); tecla(Key.V, ctrl = true); ate("a imagem entrou") { onAllNodes(hasContentDescription("Tirar ", true)).fetchSemanticsNodes().size == 1 }; assertEquals("olha isto", escrito()); foto("mesa-1920-colada")
            onAllNodesWithContentDescription("Anexar").onFirst().performClick(); anda(); assertTrue(ha("Colar imagem")); tecla(Key.Escape); anda(); ate("subiu") { EstadoDaMesa.de(cs, "pc").caixa.anexos.let { l -> l.size == 1 && l[0].estado != Anexo.Estado.ENVIANDO } }; caixa().performClick(); anda(); tecla(Key.Enter); ate("a mensagem chegou com a imagem") { sv.convs.values.any { c -> c.recebidas.any { "olha isto" in it && "[[arquivo:" in it } } } } }
    @Test fun cheia() { mesa(14) { _ -> foto("mesa-1920-13") } }
    @Test fun `servidor sem a Mesa abre na conversa`() { app.mv.prefs.edit().putBoolean("mesa.ligada", true).putBoolean("mesa.existe", true).commit(); cena(); sv.quadro = null; janela(inicio = "chat/mesa") { m -> ate("voltou à conversa", 30) { m.uso.tela.id == "chat/inicio" }; assertFalse(cs.mesa.existe) } }
    @Test fun uma() { mesa(1) { _ -> foto("mesa-1920-1") } }
    @Test fun escura() { mesa(escuro = true) { _ -> foto("mesa-1920-5-escuro") } }
    @Test fun ultrawide() { mesa(6, 3440, 1440) { _ -> foto("mesa-3440-5") } }
    @Test fun ultrawideEscura() { mesa(14, 3440, 1440, true) { _ -> foto("mesa-3440-13-escuro") } }
    @Test fun janelaMenor() { mesa(5, 1366, 820) { _ -> foto("mesa-1366-5") } }
}
