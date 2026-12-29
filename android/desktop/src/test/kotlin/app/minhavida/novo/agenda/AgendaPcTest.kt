package app.minhavida.novo.agenda

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import app.minhavida.novo.AgendaExemplo
import app.minhavida.nucleo.*
import kotlin.test.*

/** O mouse e o teclado da Agenda no computador, com o dado conferido na agenda por trás da tela. Os lugares saem da própria tela, pelo nome que o leitor de tela diz. */
@OptIn(ExperimentalTestApi::class)
class AgendaPcTest {
    @AfterTest fun solta() { HORA_DE_FOTO = null }
    private fun ag(vararg p: Pair<String, Any?>, larg: Int = 1920, alt: Int = 1080, f: MesaDeFoto.() -> Unit) = mesaDeFoto("agenda/inicio", "d" to AgendaExemplo.HOJE, *p, dados = AgendaExemplo.dados, larg = larg, alt = alt, antes = { java.io.File(it.filesDir, "agenda").deleteRecursively(); AgendaExemplo.antes(it) }, depois = { AgendaExemplo.depois(it, it.mv) }, f = f)
    private val MesaDeFoto.viva get() = AgendaViva.de(app.mv, app)
    private fun MesaDeFoto.ev(id: String) = viva.estado.value.compromissos.find { it.id == id }
    private fun MesaDeFoto.no(nome: String) = u.onAllNodesWithContentDescription(nome, substring = true)[0].fetchSemanticsNode().boundsInRoot
    private fun MesaDeFoto.tem(nome: String) = u.onAllNodesWithContentDescription(nome, substring = true).fetchSemanticsNodes().isNotEmpty() || u.onAllNodesWithText(nome, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun MesaDeFoto.tecla(k: Key, alt: Boolean = false, shift: Boolean = false) { u.onRoot().performKeyInput { if (alt) keyDown(Key.AltLeft); if (shift) keyDown(Key.ShiftLeft); pressKey(k); if (shift) keyUp(Key.ShiftLeft); if (alt) keyUp(Key.AltLeft) }; anda() }
    private fun MesaDeFoto.arrasta(de: Offset, ate: Offset) { u.onRoot().performMouseInput { moveTo(de); press(); moveTo(de + (ate - de) / 3f); moveTo(de + (ate - de) / 1.5f); moveTo(ate) }; anda(4) }
    private fun MesaDeFoto.larga() { u.onRoot().performMouseInput { release() }; anda() }
    /** Quantos px vale uma hora: da reunião que dura uma. */
    private fun MesaDeFoto.hora() = no("Dentista, ").height + 3

    @Test fun `arrastar muda dia e hora e desfazer volta`() = ag {
        val b = no("Dentista, "); val alvo = no("Ensaio do coral, "); val h = hora(); arrasta(b.center, Offset(alvo.center.x, b.center.y + h)); foto("agenda-pc-na-mao"); larga()
        assertEquals("2027-01-13", ev("dentista")!!.txt("dia")); assertEquals("15:30", ev("dentista")!!.txt("hora")); assertEquals("16:30", ev("dentista")!!.txt("fim")); assertEquals("2027-01-13", ev("dentista")!!.txt("diaFim"))
        assertTrue(tem("Foi para")); u.onRoot().performKeyInput { keyDown(Key.CtrlLeft); pressKey(Key.Z); keyUp(Key.CtrlLeft) }; anda(); assertEquals("2027-01-12", ev("dentista")!!.txt("dia")); assertEquals("14:30", ev("dentista")!!.txt("hora"))
    }
    @Test fun `esticar pelo pe muda so o fim`() = ag { val b = no("Dentista, "); arrasta(Offset(b.center.x, b.bottom - 3), Offset(b.center.x, b.bottom - 3 + hora() / 2)); larga(); assertEquals("14:30", ev("dentista")!!.txt("hora")); assertEquals("16:00", ev("dentista")!!.txt("fim")) }
    @Test fun `esc no meio larga sem mudar`() = ag { val b = no("Dentista, "); arrasta(b.center, b.center + Offset(0f, 200f)); tecla(Key.Escape); larga(); assertEquals("14:30", ev("dentista")!!.txt("hora")) }
    @Test fun `quem nao organizou nao arrasta`() = ag("d" to "2027-01-19") { val b = no("Almoço com a equipe, "); arrasta(b.center, b.center + Offset(0f, 200f)); larga(); assertEquals("12:30", ev("c3")!!.txt("hora")) }
    @Test fun `desenhar no vazio abre o formulario com a hora e salva`() = ag {
        val t = no("Terça, 12, hoje"); val r = no("Reunião do projeto, Quarta, 13"); val x = no("Quinta, 14").center.x; assertTrue(t.center.x < x); arrasta(Offset(x, r.top - 1), Offset(x, r.top - 1 + 2 * hora())); larga(); assertTrue(tem("Marcar")); foto("agenda-pc-desenhado")
        u.onNodeWithContentDescription("Título").performTextInput("Barbeiro"); anda(10); u.onAllNodesWithText("Marcar").filterToOne(hasClickAction()).performClick(); anda()
        val n = viva.estado.value.compromissos.single { it.txt("titulo") == "Barbeiro" }; assertEquals("2027-01-14", n.txt("dia")); assertEquals("15:00", n.txt("hora")); assertEquals("17:00", n.txt("fim"))
    }
    @Test fun `teclado anda pelas vistas e pelos dias`() = ag { tecla(Key.M); assertTrue(tem("2027")); foto("agenda-pc-por-tecla"); tecla(Key.D); tecla(Key.DirectionRight); assertTrue(tem("Quarta, 13")); tecla(Key.S); tecla(Key.DirectionRight); assertTrue(tem("Quarta, 20")); tecla(Key.H); assertTrue(tem("Terça, 12")) }
    @Test fun `alt seta anda 15 minutos e del apaga com volta`() = ag { u.onRoot().performMouseInput { moveTo(no("Dentista, ").center); press(); release() }; anda(); assertTrue(tem("Rua das Acácias, 120")); tecla(Key.DirectionDown, alt = true); assertEquals("14:45", ev("dentista")!!.txt("hora")); tecla(Key.DirectionUp, alt = true, shift = true); assertEquals("15:30", ev("dentista")!!.txt("fim")); tecla(Key.Delete); assertNull(ev("dentista")) }
    @Test fun `letra digitada na caixa nao vira atalho`() = ag { u.onAllNodesWithContentDescription("Marcar na terça, 12")[0].performTextInput("mandar dentes"); tecla(Key.M); assertTrue(tem("Terça, 12")); assertFalse(tem("Janeiro")) }
    @Test fun `no mes arrastar leva para outro dia`() = ag("vista" to "mes") { val b = no("Exame de sangue, "); val z = no("Quarta, 13 de janeiro"); arrasta(b.center, Offset(z.center.x + 30, z.center.y + 20)); larga(); assertEquals("2027-01-13", ev("exame")!!.txt("dia")); assertEquals("07:00", ev("exame")!!.txt("hora")) }
    /** Pelo teclado não há animação: a peça tem de ir para o lugar novo na hora. Ela ficava onde estava, por cima da coluna do lado, até alguém mexer nela. */
    @Test fun `ctrl b muda a largura e os compromissos acompanham os dias`() = ag {
        fun torto(ev: String, dia: String) = kotlin.math.abs(no(ev).center.x - no(dia).center.x)
        val largo = no("Terça, 12, hoje").width; assertTrue(torto("Dentista, ", "Terça, 12, hoje") < 12f)
        repeat(3) { u.onRoot().performKeyInput { keyDown(Key.CtrlLeft); pressKey(Key.B); keyUp(Key.CtrlLeft) }; anda(60)
            if (it == 0) assertTrue(kotlin.math.abs(no("Terça, 12, hoje").width - largo) > 4f, "a grade não mudou de largura: o teste não prova nada")
            assertTrue(torto("Dentista, ", "Terça, 12, hoje") < 12f, "o compromisso ficou fora do dia dele: ${torto("Dentista, ", "Terça, 12, hoje")}"); assertTrue(torto("Ensaio do coral, ", "Quarta, 13") < 12f) }
    }
    /** Janela estreita e letra grande: o título cede, os botões não somem. */
    @Test fun `os botoes do alto cabem em qualquer largura`() { val ruins = ArrayList<String>()
        for (letra in listOf(1f, 1.3f)) for (larg in listOf(700, 860, 1000, 1280, 1500, 1920)) for ((vista, d) in listOf("semana" to "2027-01-13", "mes" to "2027-01-13", "semana" to "2028-09-25", "mes" to "2028-09-25")) mesaDeFoto("agenda/inicio", "d" to d, "vista" to vista, dados = AgendaExemplo.dados, larg = larg, alt = 760, antes = { java.io.File(it.filesDir, "agenda").deleteRecursively(); AgendaExemplo.antes(it); it.mv.prefs.edit().putFloat("novo.letra", letra).commit() }, depois = { AgendaExemplo.depois(it, it.mv) }) {
            if (u.onAllNodesWithContentDescription("Mais opções").fetchSemanticsNodes().isEmpty()) return@mesaDeFoto // a coluna estreita usa a tela do celular
            var antes = 0f; for (b in listOf("Anterior", "Voltar para hoje", "Próximo", "Mais opções")) { val r = u.onAllNodes(hasContentDescription(b, substring = true) or hasText("Hoje"))[0].let { _ -> u.onAllNodesWithContentDescription(b, substring = true).fetchSemanticsNodes().ifEmpty { u.onAllNodesWithText("Hoje").fetchSemanticsNodes() }.last().boundsInRoot }
                if (r.width < 24f || r.left < antes - 1 || r.right > larg - 24) ruins += "$larg x$letra $vista: $b em ${r.left.toInt()}..${r.right.toInt()}"; antes = r.right }; if (vista == "semana" && d < "2028" && (larg == 700 && letra == 1f || larg == 1280 && letra > 1f)) foto("agenda-pc-alto-$larg-${(letra * 10).toInt()}") }
        assertEquals(emptyList(), ruins.toList())
    }
    @Test fun `botao direito abre o menu`() = ag { u.onRoot().performMouseInput { moveTo(no("Dentista, ").center); press(MouseButton.Secondary); release(MouseButton.Secondary) }; anda(); assertTrue(tem("Duplicar")); assertTrue(tem("Apagar")); assertTrue(tem("Mudar de agenda")); foto("agenda-pc-menu") }
    @Test fun `sem a coluna do lado o compromisso abre em balao`() = ag(larg = 1100, alt = 760) { u.onRoot().performMouseInput { moveTo(no("Dentista, ").center); press(); release() }; anda(); assertTrue(tem("Rua das Acácias, 120")); foto("agenda-pc-balao") }
}
