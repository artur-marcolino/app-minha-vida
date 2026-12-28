package app.minhavida

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import app.minhavida.avisos.Avisos
import app.minhavida.dados.*
import app.minhavida.ui.*
import kotlinx.coroutines.launch
import java.io.File
import kotlin.test.*

/** Várias conversas na mesma janela, cada uma usável por inteiro, sem nada de uma cair na outra. */
@OptIn(ExperimentalTestApi::class)
class LadoALadoTest : ProvaPc() {
    private val CAIXA = "Fale com a Rami"
    private fun conversas() { app.mv.prefs.edit().clear().commit(); cs.mv.prefs.edit().clear().commit(); Cena.guardar(app); for (i in listOf("a", "b", "c")) cs.aberta(i).escrever(""); for (g in 0..5) cs.aberta("", if (g == 0) "" else "@$g").apply { escrever(""); anexos = emptyList() }
        sv.conversa("a", "Alfa", 3, "oi alfa", "Resposta de alfa."); sv.conversa("b", "Beta", 5, "oi beta", "Resposta de beta."); sv.conversa("c", "Gama", 7, "oi gama", "Resposta de gama.") }
    private fun ComposeUiTest.caixas() = onAllNodesWithContentDescription(CAIXA).fetchSemanticsNodes().size
    /** O que está escrito em cada caixa, da esquerda para a direita. */
    private fun ComposeUiTest.escrito() = onAllNodesWithContentDescription(CAIXA).fetchSemanticsNodes().map { it.config[SemanticsProperties.EditableText].text }
    private fun ComposeUiTest.caixa(i: Int) = onAllNodesWithContentDescription(CAIXA)[i]
    private fun ComposeUiTest.comFoco() = onAllNodesWithContentDescription(CAIXA).fetchSemanticsNodes().indexOfFirst { it.config[SemanticsProperties.Focused] }
    private fun ComposeUiTest.aoLado(titulo: String) { val n = caixas(); onNodeWithContentDescription("Abrir mais uma conversa ao lado").performClick(); ate("mais uma conversa na tela") { caixas() == n + 1 && ha("CONVERSAS RECENTES") }
        // a coluna nova ainda se ajeita quando a lista aparece: o clique tem de achar a linha parada, senão aperta numa e solta fora (falhava 1 vez em 8)
        val linha = onNode(hasText(titulo) and hasText(">")); var antes: androidx.compose.ui.unit.DpRect? = null; var quieta = 0; ate("a linha parou") { val r = linha.getBoundsInRoot(); if (r == antes) quieta++ else { if (antes != null) System.err.println("a linha andou: $antes -> $r"); quieta = 0 }; antes = r; quieta >= 3 }; linha.performClick() }
    private fun DesktopComposeUiTest.duas(nav: Navegador) { ate("Alfa") { ha("Resposta de alfa") }; aoLado("Beta"); ate("Beta ao lado") { ha("Resposta de alfa") && ha("Resposta de beta") } }
    private val ALFA = listOf(Rota(Area.HOJE), Rota(Area.RAMI, "conversa:a"))

    @Test fun `duas conversas respondem ao mesmo tempo, cada uma na sua`() {
        conversas()
        janela(ALFA, 1920) { nav -> duas(nav)
            caixa(0).performTextInput("para alfa"); caixa(1).performTextInput("para beta"); assertEquals(listOf("para alfa", "para beta"), escrito())
            onAllNodesWithContentDescription("Enviar mensagem")[0].performClick(); ate("alfa recebeu") { sv.convs["a"]!!.recebidas.toList() == listOf("para alfa") }; assertEquals(listOf("", "para beta"), escrito()); assertTrue(sv.convs["b"]!!.recebidas.isEmpty())
            caixa(1).performClick(); caixa(1).performKeyInput { pressKey(Key.Enter) }; ate("beta recebeu") { sv.convs["b"]!!.recebidas.toList() == listOf("para beta") }
            ate("as duas pensando") { onAllNodesWithContentDescription("Parar resposta").fetchSemanticsNodes().size == 2 }
            sv.diz("a", "Alfa chegando"); sv.diz("b", "Beta chegando"); ate("as duas chegando") { ha("Alfa chegando") && ha("Beta chegando") }
            val x = onNodeWithText("Alfa chegando", true).getBoundsInRoot(); val y = onNodeWithText("Beta chegando", true).getBoundsInRoot(); assertTrue(x.right < y.left, "cada resposta na sua coluna: $x $y")
            sv.termina("b", "Beta pronta."); ate("só beta terminou") { ha("Beta pronta.") && onAllNodesWithContentDescription("Parar resposta").fetchSemanticsNodes().size == 1 }; sv.termina("a", "Alfa pronta."); ate("alfa terminou") { ha("Alfa pronta.") && !ha("Parar resposta") }
            // aviso não chega para o que está à vista, nem que não seja a que está em uso
            assertTrue(Avisos.vendo(app, "a") && Avisos.vendo(app, "b")); assertFalse(Avisos.vendo(app, "c"))
        }
    }
    @Test fun `rascunho e anexo não trocam de conversa, nem entre duas novas`() {
        conversas()
        janela(listOf(Rota(Area.HOJE), Rota(Area.RAMI)), 1920) { ate("entrada") { ha("CONVERSAS RECENTES") }
            onNodeWithContentDescription("Abrir mais uma conversa ao lado").performClick(); ate("duas novas") { caixas() == 2 }
            caixa(0).performTextInput("primeira nova"); caixa(1).performTextInput("segunda nova"); assertEquals(listOf("primeira nova", "segunda nova"), escrito())
            onAllNodesWithContentDescription("Enviar mensagem")[1].performClick(); ate("só a segunda foi") { sv.convs.values.any { it.recebidas.toList() == listOf("segunda nova") } }
            ate("a primeira ficou como estava") { escrito() == listOf("primeira nova", "") }; assertTrue(sv.convs.values.none { "primeira nova" in it.recebidas })
            // anexo numa: aparece nela e vai com ela
            caixa(0).performClick(); runOnIdle { val c = cs.aVista.first { it.id.isEmpty() }; cs.anexador.por(c, Anexo("x1", "planilha.txt", "text/plain", 3, File(app.filesDir, "anexos/x1.txt").apply { parentFile.mkdirs(); writeText("abc") })) }
            ate("um anexo só") { onAllNodesWithText("planilha.txt").fetchSemanticsNodes().size == 1 }; assertTrue(onNodeWithText("planilha.txt").getBoundsInRoot().right < caixa(1).getBoundsInRoot().left, "o anexo está na coluna errada")
            onAllNodesWithContentDescription("Enviar mensagem")[0].performClick(); ate("foi com a primeira") { sv.convs.values.any { c -> c.recebidas.any { it.startsWith("primeira nova") && "[[arquivo:" in it } } }; assertEquals(1, sv.convs.values.count { it.arquivos.isNotEmpty() })
        }
    }
    @Test fun `o microfone é de uma por vez`() {
        conversas(); val mics = java.util.concurrent.CopyOnWriteArrayList<BooleanArray>()
        novaEscuta = { object : Escuta { val aberto = booleanArrayOf(false).also(mics::add); override fun abrir(ouvir: (ByteArray, Int) -> Unit, perdeu: () -> Unit): String? { aberto[0] = true; return null }; override fun fechar(depois: () -> Unit) { aberto[0] = false; depois() } } }
        janela(ALFA, 1920) { nav -> duas(nav)
            onAllNodesWithContentDescription("Ditar")[0].performClick(); ate("alfa ouvindo") { mics.count { it[0] } == 1 && cs.aberta("a").ditado?.fase == Ditado.Fase.OUVINDO }; assertNull(cs.aberta("b").ditado)
            onAllNodesWithContentDescription("Ditar").onLast().performClick(); ate("beta ouvindo, alfa solta") { cs.aberta("b").ditado?.fase == Ditado.Fase.OUVINDO && cs.aberta("a").ditado?.fase != Ditado.Fase.OUVINDO }; assertEquals(1, mics.count { it[0] })
            // quem solta o microfone não rouba o cursor de quem começou
            ate("cursor em beta") { comFoco() == 1 }
        }
    }
    @Test fun `o teclado vai para a conversa em que ele clicou, e o Esc também`() {
        conversas()
        janela(ALFA, 1920, 900) { nav -> duas(nav); ate("o cursor vem para a que abriu") { comFoco() == 1 }
            onNodeWithText("Resposta de alfa.").performMouseInput { click() }; ate("clicar no meio de alfa traz o cursor") { comFoco() == 0 }
            onNodeWithText("Resposta de beta.").performMouseInput { click() }; ate("e volta") { comFoco() == 1 }
            runOnIdle { androidx.activity.compose.Voltar.voltar() }; ate("só beta voltou") { !ha("Resposta de beta") && ha("Resposta de alfa") && ha("CONVERSAS RECENTES") }
            // uma conversa pedida de fora abre na que está em uso
            runOnIdle { nav.ir(Area.RAMI, "conversa:c") }; ate("Gama no lugar de beta") { ha("Resposta de gama") && ha("Resposta de alfa") && caixas() == 2 }
            onAllNodesWithContentDescription("Anexar arquivo")[1].performClick(); ate("folha") { ha("ANEXAR.MNU") }
            val f = onNodeWithText("ANEXAR.MNU").getBoundsInRoot(); val c = caixa(1).getBoundsInRoot(); assertTrue(f.left > c.left - 80.dp, "a folha abre em cima da conversa dela: $f, caixa em $c")
        }
    }
    @Test fun `a mesma conversa não abre duas vezes`() {
        conversas()
        janela(ALFA, 1920) { nav -> duas(nav)
            aoLado("Alfa"); ate("foi para a que já estava aberta") { comFoco() == 0 }; assertEquals(1, onAllNodesWithText("Resposta de alfa.").fetchSemanticsNodes().size); assertEquals(3, caixas())
            runOnIdle { nav.ir(Area.RAMI, "conversa:b") }; ate("Beta em uso, sem repetir") { comFoco() == 1 }; assertEquals(1, onAllNodesWithText("Resposta de beta.").fetchSemanticsNodes().size)
        }
    }
    @Test fun `tirar da tela não apaga nem para, e a arrumação volta ao reabrir`() {
        conversas()
        janela(ALFA, 1920) { nav -> duas(nav); caixa(1).performTextInput("fica guardado"); caixa(0).performTextInput("manda"); caixa(0).performClick(); caixa(0).performKeyInput { pressKey(Key.Enter) }; ate("alfa trabalhando") { ha("Parar resposta") } }
        // fechou o programa e abriu de novo, pela página inicial
        janela(listOf(Rota(Area.HOJE)), 1920) { nav -> onAllNodesWithText("Rami")[0].performClick(); ate("as duas voltaram") { ha("Resposta de alfa") && ha("Resposta de beta") && caixas() == 2 }; assertEquals(listOf("", "fica guardado"), escrito()); ate("a em uso é a mesma") { comFoco() == 0 }
            onAllNodesWithContentDescription("Tirar esta conversa da tela")[0].performClick(); ate("ficou beta") { caixas() == 1 && !ha("Resposta de alfa") && ha("Resposta de beta") }; assertFalse(ha("Tirar esta conversa da tela"), "a última não tem de onde sair")
            assertTrue(sv.pedidos.none { it.startsWith("DELETE") || it.endsWith("/parar") }); sv.termina("a", "Alfa terminou fora da tela."); ate("a resposta chegou mesmo assim") { cs.aberta("a").turnos.any { "fora da tela" in it.texto } }; assertNotNull(cs.lista!!.find { it.id == "a" })
        }
    }
    @Test fun `janela estreita mostra a que está em uso, com as outras a um clique`() {
        conversas(); janela(ALFA, 1920) { duas(it) }
        janela(listOf(Rota(Area.HOJE), Rota(Area.RAMI)), 900) { ate("só a em uso") { ha("Resposta de beta") && !ha("Resposta de alfa") && caixas() == 1 }; onNodeWithText("Alfa").performClick(); ate("trocou") { ha("Resposta de alfa") && !ha("Resposta de beta") } }
        // ao lado de outra área, o painel mostra a em uso
        janela(listOf(Rota(Area.HOJE), Rota(Area.TAREFAS)), 1366) { ate("painel com a em uso") { ha("Resposta de alfa") && caixas() == 1 } }
    }
    @Test fun `abre só com uma e continua como sempre foi`() {
        conversas(); janela(listOf(Rota(Area.HOJE), Rota(Area.RAMI)), 1366) { ate("entrada") { ha("CONVERSAS RECENTES") && caixas() == 1 }; assertFalse(ha("Tirar esta conversa da tela")); ate("agentes ao lado") { ha("Nenhum agente") } }
        assertNull(app.mv.prefs.getString("pc.conversas", null))
    }
    @Test fun `apagada numa, sai da outra`() {
        conversas(); janela(ALFA, 1920) { nav -> duas(nav); runOnIdle { app.mv.escopo.launch { cs.apagar("a") } }; ate("alfa saiu") { !ha("Resposta de alfa") && ha("Resposta de beta") && ha("CONVERSAS RECENTES") } }
    }

    /* ---------- as contas ---------- */
    @Test fun `quantas cabem em cada monitor`() {
        // largura da janela menos os ícones: 1366, 1920, 2560 e 3440
        assertEquals(Arrumacao(1, true), arrumar(1274f, 1)); assertEquals(Arrumacao(2, false), arrumar(1274f, 2)); assertEquals(Arrumacao(2, false), arrumar(1274f, 3))
        assertEquals(Arrumacao(3, true), arrumar(1828f, 3)); assertEquals(Arrumacao(4, true), arrumar(2468f, 4)); assertEquals(Arrumacao(6, true), arrumar(3348f, 6)); assertEquals(Arrumacao(1, false), arrumar(668f, 4))
    }
    @Test fun `ninguém fica estreita demais, e puxar mexe só nas duas`() {
        assertEquals(listOf(900f, 900f), larguras(1800f, listOf(1f, 1f))); assertEquals(listOf(440f, 1360f), larguras(1800f, listOf(.1f, 1f))); larguras(2000f, listOf(.1f, .1f, 5f)).let { l -> assertEquals(2000f, l.sum(), .1f); assertTrue(l.all { it >= 440f }) }
        assertEquals(listOf(700f, 500f, 600f), puxar(listOf(600f, 600f, 600f), 0, 100f)); assertEquals(listOf(760f, 440f, 600f), puxar(listOf(600f, 600f, 600f), 0, 900f)); assertEquals(listOf(440f, 760f, 600f), puxar(listOf(600f, 600f, 600f), 0, -900f))
    }
}
