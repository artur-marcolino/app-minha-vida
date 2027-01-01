package app.minhavida.novo.mesa

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import java.io.File
import kotlin.test.*

/** O que o Artur apontou em 31/12/2026: a imagem de uma peça abre grande e se aproxima. A leitura inteira da resposta está em MesaNoPcTest. */
@OptIn(ExperimentalTestApi::class)
class MesaLeituraPcTest : ProvaDaMesa() {
    /** Duas pranchas altas: 1620 x 3575 e 2019 x 9537, com letra miúda, como as que ele recebeu. MV_PRANCHAS=a.png,b.png usa as de verdade. */
    private fun pranchas() { val l = System.getenv("MV_PRANCHAS")?.split(',')?.map { File(it).readBytes() } ?: listOf(PranchaDeProva.png(1620, 3575), PranchaDeProva.png(2019, 9537)); sv.conteudos["arq_hoje"] = l[0]; sv.conteudos["arq_dep"] = l[1] }
    private fun ComposeUiTest.no(n: String): Rect = onAllNodes(hasContentDescription(n)).onFirst().fetchSemanticsNode().boundsInRoot
    private fun ComposeUiTest.estado(n: String) = onAllNodes(hasContentDescription(n)).onFirst().fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription).orEmpty()
    private fun ComposeUiTest.zoom() = estado("Imagem aberta").substringBefore('%').toIntOrNull() ?: 0

    @Test fun `clicar numa imagem da peca abre aquela, com roda, arrasto, duplo clique, setas e Esc`() { for (w in listOf(1920, 3440)) mesa("resumo", w, antes = ::pranchas) { _ ->
        clicaEm(peca("Fotos da tela").center); clicaEm(nos("Ver Depois").onFirst().fetchSemanticsNode().boundsInRoot.center); ate("abriu a segunda") { ha("Imagem aberta") && ha("2 de 2") }; anda(); ate("leu o tamanho") { zoom() in 1..40 }; val cabe = zoom(); foto("mesa-imagem-cabe-$w")
        val meio = no("Imagem aberta").center; onRoot().performMouseInput { moveTo(meio); repeat(5) { scroll(-1f) } }; anda(); val perto = zoom(); assertTrue(perto > cabe * 1.8, "a roda aproxima: $cabe -> $perto")
        onRoot().performMouseInput { moveTo(meio); repeat(3) { scroll(1f) } }; anda(); assertTrue(zoom() < perto, "e afasta")
        onRoot().performMouseInput { moveTo(meio); repeat(9) { scroll(1f) } }; anda(); assertEquals(cabe, zoom(), "não fica menor do que caber"); onRoot().performMouseInput { moveTo(meio); doubleClick() }; anda(); assertEquals(100, zoom(), "duplo clique: tamanho real"); ate("ficou nítida") { "nítida" in estado("Imagem aberta") }; foto("mesa-imagem-real-$w")
        val antes = estado("Imagem aberta"); onRoot().performMouseInput { moveTo(meio); press(); for (i in 1..10) { moveBy(Offset(0f, -30f)); advanceEventTime(16) }; release() }; anda(); assertNotEquals(antes, estado("Imagem aberta"), "arrastar move"); ate("continua nítida") { "nítida" in estado("Imagem aberta") }
        onRoot().performMouseInput { moveTo(meio); advanceEventTime(600); doubleClick() }; anda(); assertEquals(cabe, zoom(), "duplo clique: cabe de novo")
        tecla(Key.DirectionLeft); ate("a primeira") { ha("1 de 2") }; anda(); tecla(Key.DirectionRight); ate("a segunda") { ha("2 de 2") }; anda(); tecla(Key.Escape); anda(); assertFalse(ha("Imagem aberta")); assertTrue(aberta("Fotos da tela")); } }
}
