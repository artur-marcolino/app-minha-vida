package app.minhavida

import androidx.compose.ui.semantics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.*
import app.minhavida.nucleo.*
import app.minhavida.pc.*
import app.minhavida.ui.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import kotlin.test.*

/** O monitor largo dá espaço para mais coisas, não para linhas mais compridas: ninguém lê nem alcança uma linha de 3 mil pontos. */
@OptIn(ExperimentalTestApi::class)
class LarguraTest : ProvaPc() {
    private val MAX = 900f
    /** Os dados de exemplo são de um dia fixo, e o relógio parado só existe no Linux (fotos/relogio.c). */
    private fun soComRelogio() = assumeTrue(java.time.LocalDate.now().toString() == "2026-12-23", "só com o relógio parado")
    /** Tudo o que passa do limite nesta tela: linha de texto e coisa de tocar. */
    private fun ComposeUiTest.compridos(escala: Float): List<String> = onAllNodes(SemanticsMatcher("tudo") { true }, useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { n ->
        val c = n.config; val nome = (c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: c.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: c.getOrNull(SemanticsActions.OnClick)?.label ?: "?").take(50)
        val l = mutableListOf<TextLayoutResult>(); c.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l)
        val linha = l.firstOrNull()?.let { t -> (0 until t.lineCount).maxOfOrNull { t.getLineRight(it) - t.getLineLeft(it) } }?.div(escala) ?: 0f
        val toque = if (c.contains(SemanticsActions.OnClick) && nome != "Fechar") n.boundsInRoot.width / escala else 0f // o fundo escuro da folha fecha ao tocar
        if (linha > MAX) "linha de ${linha.toInt()}: $nome" else if (toque > MAX) "toque de ${toque.toInt()}: $nome" else null
    }.distinct()

    @Test fun `no ultrawide nada para ler ou tocar estica de ponta a ponta`() { soComRelogio();
        CenaPc.dados(app); CenaPc.conversas(); val ruins = mutableListOf<String>()
        val hab = app.mv.sincronia.docs.value["habits"]?.get("items").lista()?.firstOrNull().obj()?.id.orEmpty()
        val l = 3440; val e = .5f; janela(listOf(Rota(Area.HOJE)), l, 700, e) { nav ->
            for (r in CenaPc.telas) {
                runOnIdle { nav.ir(r.area, if (r.arg == "habito:1") "habito:$hab" else r.arg) }; repeat(3) { mainClock.advanceTimeBy(200, true); waitForIdle(); Thread.sleep(40) }
                if (r.arg == "conversa:c1") ate("a conversa carregou") { ha("três horas livres") }
                compridos(e).forEach { ruins += "${r.area} ${r.arg} ($l@$e): $it" }
            }
        }
        assertEquals(emptyList(), ruins, ruins.joinToString("\n"))
    }
    @Test fun `quatro janelas de uma área ficam lado a lado quando cabem, e no monitor comum continuam três`() { soComRelogio();
        CenaPc.dados(app); val nomes = listOf("CONTA.CFG", "AVISOS.CFG", "BACKUP.DAT", "SOBRE.TXT")
        fun colunas(l: Int): Int { var n = 0; janela(listOf(Rota(Area.HOJE), Rota(Area.AJUSTES)), l, 760) { n = nomes.map { onNodeWithText(it).getBoundsInRoot().left }.distinct().size }; return n }
        assertEquals(4, colunas(3440)); assertEquals(3, colunas(1920))
    }
    @Test fun `a folha aberta pelo painel da conversa aparece em cima dele, não no meio do monitor`() { soComRelogio();
        CenaPc.dados(app); CenaPc.conversas()
        janela(listOf(Rota(Area.HOJE), Rota(Area.TAREFAS)), 3440, 900) {
            ate("painel") { ha("CONVERSAS RECENTES") }; val campo = onNodeWithContentDescription("Fale com a Rami").getBoundsInRoot(); assertTrue(campo.left > 2700.dp, "o painel fica à direita: $campo")
            onNodeWithContentDescription("Anexar arquivo").performClick(); ate("folha") { ha("ANEXAR.MNU") }
            val b = onNodeWithText("ANEXAR.MNU").getBoundsInRoot(); assertTrue(b.left > 2700.dp && b.right <= 3440.dp, "a folha abriu em $b")
        }
        // a de uma área continua no meio da janela, e a do painel não sai pela borda quando a janela é estreita
        janela(listOf(Rota(Area.HOJE), Rota(Area.TAREFAS, "nova")), 3440, 900) { ate("folha") { ha("NOVA TAREFA") }; val b = onNodeWithText("NOVA TAREFA").getBoundsInRoot(); assertTrue(b.left > 1300.dp && b.right < 2100.dp, "$b") }
        janela(listOf(Rota(Area.HOJE), Rota(Area.TAREFAS)), 1200, 900) { ate("painel") { ha("CONVERSAS RECENTES") }; onNodeWithContentDescription("Anexar arquivo").performClick(); ate("folha") { ha("ANEXAR.MNU") }; val x = onAllNodesWithContentDescription("Fechar").onLast().getBoundsInRoot(); assertTrue(x.right <= 1200.dp, "$x") }
    }

    /* ---------- onde a janela abre ---------- */
    private val largo = Lugar(0, 0, 3440, 1400); private val note = Lugar(3440, 200, 1366, 728)
    @Test fun `a janela volta ao lugar em que estava`() = assertEquals(Lugar(300, 80, 2000, 1100), ondeAbrir(Lugar(300, 80, 2000, 1100), listOf(largo, note)))
    @Test fun `o monitor de antes não está mais ligado`() {
        // só o notebook: cabe inteira nele, com a barra de título à vista
        val r = ondeAbrir(Lugar(300, 80, 3000, 1300), listOf(Lugar(0, 0, 1366, 728)))!!; assertEquals(Lugar(0, 0, 1366, 728), r)
        // estava no segundo monitor, que saiu: vem para o meio do que ficou, do mesmo tamanho
        assertEquals(Lugar(1220, 340, 1000, 720), ondeAbrir(Lugar(3500, 220, 1000, 720), listOf(largo)))
    }
    @Test fun `mudou a posição dos monitores`() = assertEquals(Lugar(2440, 0, 1000, 700), ondeAbrir(Lugar(3000, -60, 1000, 700), listOf(largo))) // quase toda de fora: entra
    @Test fun `maximizada, guarda o monitor em que está e o tamanho de antes`() {
        val antes = Lugar(300, 80, 2000, 1100)
        assertEquals(antes, lugarParaGuardar(Lugar(-8, -8, 3456, 1416), antes, true, listOf(largo, note)))
        assertEquals(Lugar(3440, 200, 1366, 728), lugarParaGuardar(Lugar(3432, 192, 1382, 744), antes, true, listOf(largo, note)))
        assertEquals(Lugar(5, 6, 900, 700), lugarParaGuardar(Lugar(5, 6, 900, 700), antes, false, listOf(largo)))
    }
    @Test fun `primeira vez ou sem saber dos monitores`() { assertNull(ondeAbrir(null, listOf(largo))); assertNull(ondeAbrir(Lugar(0, 0, 900, 700), emptyList())) }
}
