package app.minhavida.novo.notas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import app.minhavida.novo.AgendaExemplo
import app.minhavida.novo.NotasExemplo
import app.minhavida.novo.agenda.*
import app.minhavida.nucleo.*
import kotlin.test.*

/** As Notas no computador: as fotos nas três larguras e o mouse e o teclado, com o dado conferido no módulo por trás da tela. */
@OptIn(ExperimentalTestApi::class)
class NotasPcTest {
    @AfterTest fun solta() { HORA_DE_FOTO = null }
    private fun no(estado: String = "cheio", vararg p: Pair<String, Any?>, escuro: Boolean = false, larg: Int = 1920, alt: Int = 1080, f: MesaDeFoto.() -> Unit) =
        mesaDeFoto("notas/inicio", *p, escuro = escuro, larg = larg, alt = alt, antes = { NotasExemplo.semear(it, it.mv, estado) }, depois = { AgendaExemplo.depois(it, it.mv) }, f = f)
    private val MesaDeFoto.viva get() = NotasViva.de(app.mv, app)
    private fun MesaDeFoto.nota(id: String) = viva.nota(id)
    private fun MesaDeFoto.corpo(id: String) = nota(id)!!.txt("body")
    private fun MesaDeFoto.lugar(nome: String, i: Int = 0) = u.onAllNodesWithContentDescription(nome)[i].fetchSemanticsNode().boundsInRoot
    private fun MesaDeFoto.linha(titulo: String) = u.onAllNodes(hasContentDescriptionExactly(titulo) and hasClickAction())[0].fetchSemanticsNode().boundsInRoot
    private fun MesaDeFoto.tem(x: String) = u.onAllNodesWithContentDescription(x, substring = true).fetchSemanticsNodes().isNotEmpty() || u.onAllNodesWithText(x, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun MesaDeFoto.tecla(k: Key, ctrl: Boolean = false, alt: Boolean = false, shift: Boolean = false) { u.onRoot().performKeyInput { if (ctrl) keyDown(Key.CtrlLeft); if (alt) keyDown(Key.AltLeft); if (shift) keyDown(Key.ShiftLeft); pressKey(k); if (shift) keyUp(Key.ShiftLeft); if (alt) keyUp(Key.AltLeft); if (ctrl) keyUp(Key.CtrlLeft) }; anda(30) }
    private fun MesaDeFoto.clica(p: Offset, direito: Boolean = false) { u.onRoot().performMouseInput { moveTo(p); val b = if (direito) MouseButton.Secondary else MouseButton.Primary; press(b); release(b) }; anda(30) }
    private fun MesaDeFoto.leva(de: Offset, ate: Offset) { u.onRoot().performMouseInput { moveTo(de); press(); moveTo(de + Offset(12f, 4f)); moveTo(de + (ate - de) / 2f); moveTo(ate) }; anda(6) }
    private fun MesaDeFoto.larga() { u.onRoot().performMouseInput { release() }; anda(40) }
    private fun MesaDeFoto.titulos() = u.onAllNodesWithContentDescription("Título da nota")
    private fun MesaDeFoto.tituloAberto(i: Int = 0) = titulos()[i].fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text
    private fun MesaDeFoto.texto(i: Int = 0) = u.onAllNodesWithContentDescription("Texto da nota")[i]
    private fun MesaDeFoto.noAviso(x: String) = clica(u.onAllNodesWithText(x)[0].fetchSemanticsNode().boundsInRoot.center)
    /** O que foi escrito agora leva a hora do relógio: na foto, a nota mudou às 11:00 do dia do exemplo. */
    private fun MesaDeFoto.semHora() { val as11 = java.time.LocalDate.parse(AgendaExemplo.HOJE).atTime(11, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(); val dia = 86_400_000L; val real = System.currentTimeMillis(); app.mv.mudarItens("notes") { l -> l.map { if (kotlin.math.abs(it.longo("updated") - real) < dia) it.com("updated" to as11) else it } }; anda(30) }
    private fun MesaDeFoto.guarda() { repeat(4) { anda(30); Thread.sleep(400) } }

    /* ---------- fotos ---------- */
    @Test fun `foto 1920`() = no { foto("notas-pc-1920") }
    @Test fun `foto 1920 escuro com tabela`() = no("cheio", "abre" to "fecha", escuro = true) { foto("notas-pc-1920-escuro") }
    @Test fun `foto 1100`() = no(larg = 1100, alt = 800) { foto("notas-pc-1100") }
    @Test fun `foto 3440`() = no(larg = 3440, alt = 1440) { foto("notas-pc-3440") }
    @Test fun `foto 1100 escuro`() = no("cheio", "abre" to "reuniao", escuro = true, larg = 1100, alt = 800) { foto("notas-pc-1100-escuro") }
    @Test fun `foto 3440 escuro`() = no("cheio", "abre" to "series", escuro = true, larg = 3440, alt = 1440) { foto("notas-pc-3440-escuro") }
    @Test fun `foto proposta`() = no("proposta") { foto("notas-pc-proposta") }
    @Test fun `foto conflito`() = no("conflito", "abre" to "reuniao") { foto("notas-pc-conflito") }
    @Test fun `foto vazio`() = no("vazio") { assertTrue(ate { tem("Nenhuma nota ainda") }); foto("notas-pc-vazio") }
    @Test fun `foto trezentas`() = no("trezentas") { foto("notas-pc-trezentas") }

    /* ---------- abrir, ao lado, fechar ---------- */
    @Test fun `clicar abre e com alt abre ao lado, esc fecha a segunda`() = no {
        assertEquals("Paraty em fevereiro", tituloAberto()); clica(linha("Bolo de fubá").center); assertEquals("Bolo de fubá", tituloAberto())
        u.onRoot().performKeyInput { keyDown(Key.AltLeft) }; clica(linha("Reunião do projeto").center); u.onRoot().performKeyInput { keyUp(Key.AltLeft) }; anda()
        assertEquals(2, titulos().fetchSemanticsNodes().size); assertEquals("Reunião do projeto", tituloAberto(1)); foto("notas-pc-dupla"); tecla(Key.Escape); assertEquals(1, titulos().fetchSemanticsNodes().size); assertEquals("Bolo de fubá", tituloAberto())
    }
    @Test fun `estreito nao abre duas`() = no(larg = 1100, alt = 800) { tecla(Key.Enter, alt = true); assertEquals(1, titulos().fetchSemanticsNodes().size); assertEquals("Medidas da estante", tituloAberto()) }

    /* ---------- escrever ---------- */
    @Test fun `escrever no fim guarda no modulo, ctrl z volta`() = no("cheio", "abre" to "onibus") {
        val era = corpo("onibus"); tecla(Key.Enter); texto().performTextInput(" Com gancho."); guarda(); assertEquals("$era Com gancho.", corpo("onibus")); tecla(Key.Z, ctrl = true); guarda(); assertEquals(era, corpo("onibus"))
    }
    @Test fun `botoes da barra formatam onde o cursor estava`() = no("cheio", "abre" to "onibus") {
        tecla(Key.Enter); clica(lugar("Caixa de marcar").center); texto().performTextInput(" ok"); guarda(); assertEquals("- [ ] Uma prateleira estreita na entrada, na altura da mão, só para chave e carteira. ok", corpo("onibus"))
        tecla(Key.Eight, ctrl = true, shift = true); guarda(); assertTrue(corpo("onibus").startsWith("- Uma prateleira"), corpo("onibus"))
    }
    @Test fun `marcar a caixa com o mouse grava e nao abre teclado`() = no { val antes = corpo("paraty"); assertTrue("- [ ] Protetor" in antes); val r = lugar("Protetor"); clica(r.center); guarda(); assertTrue("- [x] Protetor" in corpo("paraty"), corpo("paraty")) }
    /** A janela entrega a tecla antes da casca, que usaria o Ctrl B para recolher o menu. */
    private fun MesaDeFoto.naJanela(tecla: Int): Boolean { val v = TeclasDaNota.dispatchKeyEvent(java.awt.event.KeyEvent(object : java.awt.Component() {}, java.awt.event.KeyEvent.KEY_PRESSED, 0, java.awt.event.InputEvent.CTRL_DOWN_MASK, tecla, java.awt.event.KeyEvent.CHAR_UNDEFINED)); anda(); return v }
    @Test fun `ctrl b no texto marcado vira negrito, ctrl k vira link`() = no("cheio", "abre" to "presente") {
        tecla(Key.Enter); assertFalse(naJanela(java.awt.event.KeyEvent.VK_K), "sem nada marcado, Ctrl K é a busca do app"); u.onRoot().performKeyInput { keyDown(Key.ShiftLeft); keyDown(Key.CtrlLeft); repeat(2) { pressKey(Key.DirectionLeft) }; keyUp(Key.CtrlLeft); keyUp(Key.ShiftLeft) }; anda()
        assertTrue(naJanela(java.awt.event.KeyEvent.VK_B)); guarda(); assertTrue(corpo("presente").endsWith("a oficina de **sábado.**"), corpo("presente")); assertTrue(naJanela(java.awt.event.KeyEvent.VK_K)); assertTrue(tem("Endereço")); semHora(); foto("notas-pc-link")
        u.onAllNodesWithContentDescription("Endereço")[0].performTextInput("exemplo.com/x"); tecla(Key.Enter); guarda(); assertTrue("](https://exemplo.com/x)" in corpo("presente"), "Enter no endereço conclui: " + corpo("presente"))
        texto().assertIsFocused(); tecla(Key.Z, ctrl = true); guarda(); assertFalse("](" in corpo("presente"), "o cursor volta para a nota: Ctrl Z desfaz o link")
        tecla(Key.MoveEnd); u.onRoot().performKeyInput { keyDown(Key.ShiftLeft); keyDown(Key.CtrlLeft); repeat(2) { pressKey(Key.DirectionLeft) }; keyUp(Key.CtrlLeft); keyUp(Key.ShiftLeft) }; anda()
        assertTrue(naJanela(java.awt.event.KeyEvent.VK_K)); assertTrue(tem("Endereço")); tecla(Key.Escape); anda(30); texto().assertIsFocused()
        tecla(Key.Escape); assertFalse(naJanela(java.awt.event.KeyEvent.VK_B), "fora da nota, Ctrl B é o menu")
    }
    @Test fun `n cria com o cursor no titulo, enter desce, vazia nao fica`() = no {
        val quantas = viva.mv.sincronia.docs.value["notes"]!!["items"].lista()!!.size; tecla(Key.N); titulos()[0].performTextInput("Ideia nova"); tecla(Key.Enter); texto().performTextInput("- "); texto().performTextInput("um"); tecla(Key.Enter); texto().performTextInput("dois"); guarda()
        val n = viva.mv.sincronia.docs.value["notes"]!!["items"].lista()!!.mapNotNull { it.obj() }.single { it.txt("title") == "Ideia nova" }; assertEquals("- um\n- dois", n.txt("body")); semHora(); foto("notas-pc-nova")
        tecla(Key.Escape); tecla(Key.N); assertEquals("", tituloAberto()); tecla(Key.Escape); clica(linha("Bolo de fubá").center); guarda(); assertEquals(quantas + 1, viva.mv.sincronia.docs.value["notes"]!!["items"].lista()!!.size)
    }
    @Test fun `trocar de nota no meio da frase nao perde nada`() = no("cheio", "abre" to "onibus") { tecla(Key.Enter); texto().performTextInput(" Meia fra"); clica(linha("Bolo de fubá").center); assertTrue(corpo("onibus").endsWith(" Meia fra")) }

    /* ---------- teclado da lista ---------- */
    @Test fun `setas andam, p fixa, del apaga e desfazer traz de volta`() = no {
        tecla(Key.DirectionDown); assertEquals("Medidas da estante", tituloAberto()); tecla(Key.DirectionDown); assertEquals("Reunião do projeto", tituloAberto()); tecla(Key.P); assertTrue(nota("reuniao")!!.sim("pinned")); tecla(Key.P); assertFalse(nota("reuniao")!!.sim("pinned"))
        tecla(Key.Delete); assertNull(nota("reuniao")); assertEquals("Aula de violão", tituloAberto()); assertTrue(tem("Nota apagada")); noAviso("Desfazer"); assertNotNull(nota("reuniao")); assertEquals("Reunião do projeto", tituloAberto())
    }
    @Test fun `letra dentro do texto e da caixa nao vira atalho`() = no { tecla(Key.Enter); tecla(Key.P); tecla(Key.Delete); assertTrue(nota("paraty")!!.sim("pinned")); u.onAllNodesWithContentDescription("Pedir algo sobre a nota")[0].performTextInput("nota"); tecla(Key.N); assertEquals("Paraty em fevereiro", tituloAberto()) }
    @Test fun `barra procura, seta anda no achado e esc volta`() = no {
        tecla(Key.Slash); u.onNodeWithContentDescription("Procurar nas notas").performTextInput("bia"); anda(); assertTrue(tem("Reunião do projeto")); assertFalse(tem("Bolo de fubá")); tecla(Key.Enter); foto("notas-pc-busca"); assertTrue(tituloAberto() in listOf("Reunião do projeto", "Fechamento de dezembro")); tecla(Key.Escape); assertTrue(tem("Bolo de fubá"))
    }
    @Test fun `interrogacao mostra os atalhos`() = no { tecla(Key.Slash, shift = true); assertTrue(tem("Atalhos das Notas")); foto("notas-pc-atalhos") }

    /* ---------- mouse ---------- */
    @Test fun `arrastar ate o nome do grupo muda o grupo e desfazer volta`() = no {
        val de = linha("Presente da Júlia"); val ate = lugar("Casa"); leva(de.center, ate.center); foto("notas-pc-na-mao"); larga(); assertEquals("casa", nota("presente")!!.txt("grp")); assertTrue(tem("Foi para Casa")); assertEquals("Paraty em fevereiro", tituloAberto()); noAviso("Desfazer"); assertEquals("pessoas", nota("presente")!!.txt("grp"))
    }
    @Test fun `arrastar para a direita abre ao lado`() = no { leva(linha("Filmes para ver").center, Offset(1500f, 500f)); larga(); assertEquals(2, titulos().fetchSemanticsNodes().size); assertEquals("Filmes para ver", tituloAberto(1)) }
    @Test fun `esc no meio larga a nota sem mudar`() = no { leva(linha("Presente da Júlia").center, lugar("Casa").center); tecla(Key.Escape); larga(); assertEquals("pessoas", nota("presente")!!.txt("grp")) }
    @Test fun `botao direito da as opcoes e o menu do grupo muda o nome`() = no { clica(linha("Bolo de fubá").center, true); assertTrue(tem("Abrir ao lado")); foto("notas-pc-menu"); tecla(Key.Escape); clica(lugar("Casa").center, true); assertTrue(tem("Apagar o grupo")); tecla(Key.Escape) }

    /* ---------- a Rami, o conflito e o que vem de fora ---------- */
    @Test fun `aceitar muda a nota e desfazer devolve a proposta`() = no("proposta") { assertTrue(tem("Mais 2 em Levar")); u.onAllNodesWithText("Aceitar")[0].performClick(); anda(); assertTrue("- [ ] Protetor solar\n- [ ] Boné" in corpo("paraty")); noAviso("Desfazer"); assertEquals(NotasExemplo.PARATY, corpo("paraty")); assertTrue(tem("Mais 2 em Levar")) }
    @Test fun `escolher uma versao resolve o conflito e desfazer volta`() = no("conflito", "abre" to "reuniao") { assertTrue(tem("Este trecho mudou em dois lugares")); u.onAllNodesWithText("até sexta", substring = true)[0].performClick(); anda(); assertFalse("até quinta" in corpo("reuniao")); assertTrue("até sexta" in corpo("reuniao")); assertFalse(tem("Este trecho mudou")); noAviso("Desfazer"); assertTrue(tem("Este trecho mudou")) }
    @Test fun `apagada em outro aparelho pergunta antes de sumir`() = no { val n = nota("paraty")!!; app.mv.mudarItens("notes") { l -> l.filter { it.id != "paraty" } }; anda(); assertTrue(tem("apagada em outro aparelho")); assertEquals("Paraty em fevereiro", tituloAberto()); noAviso("Manter"); assertEquals(n.txt("body"), corpo("paraty")) }
}
