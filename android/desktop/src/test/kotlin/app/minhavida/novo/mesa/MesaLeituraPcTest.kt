package app.minhavida.novo.mesa

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import app.minhavida.novo.CenaDaMesa
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.*
import java.io.File
import kotlin.test.*

/** O que o Artur apontou em 31/12/2026: a imagem de uma peça abre grande e se aproxima, e a resposta comprida se lê inteira sem voz. */
@OptIn(ExperimentalTestApi::class)
class MesaLeituraPcTest : ProvaDoNovoPc() {
    private lateinit var s: CenaDaMesa
    private fun mesa(larg: Int = 1920, alt: Int = 1080, escuro: Boolean = false, arruma: () -> Unit = {}, f: DesktopComposeUiTest.(MesaPc) -> Unit) {
        app.mv.prefs.edit().putBoolean("mesa.ligada", true).putBoolean("mesa.existe", true).commit(); cena(); s = CenaDaMesa(System.currentTimeMillis(), 5); arruma(); sv.quadro = s::responder
        janela(larg, alt, escuro, inicio = "chat/mesa") { m -> ate("a mesa abriu") { m.uso.tela.id == "chat/mesa" && ha("Peça ") }; anda(); f(m) }
    }
    /** Duas pranchas altas: 1620 x 3575 e 2019 x 9537, com letra miúda, como as que ele recebeu. MV_PRANCHAS=a.png,b.png usa as de verdade. */
    private fun pranchas() { val pasta = File(app.cacheDir, "conversas").apply { mkdirs() }; val l = (System.getenv("MV_PRANCHAS")?.split(',')?.map { File(it).readBytes() } ?: listOf(PranchaDeProva.png(1620, 3575), PranchaDeProva.png(2019, 9537))).mapIndexed { i, b -> val id = "arq_prancha000000000$i"; File(pasta, "$id.png").writeBytes(b); CenaDaMesa.arquivo(id, "prancha-${i + 1}.png", b.size.toLong()) }; s.imagens(System.currentTimeMillis() - 30_000, l) }
    private fun ComposeUiTest.no(n: String): Rect = onAllNodes(hasContentDescription(n)).onFirst().fetchSemanticsNode().boundsInRoot
    private fun ComposeUiTest.estado(n: String) = onAllNodes(hasContentDescription(n)).onFirst().fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription).orEmpty()
    private fun ComposeUiTest.zoom() = estado("Imagem aberta").substringBefore('%').toIntOrNull() ?: 0

    @Test fun `clicar numa imagem da peca abre aquela, com roda, arrasto, duplo clique, setas e Esc`() { mesa(arruma = ::pranchas) { m ->
        ate("a peça com as duas") { ha("Abrir prancha-2.png") }; clica("Abrir prancha-2.png"); ate("abriu a segunda") { ha("Imagem aberta") && ha("2 de 2") }; anda(); ate("leu o tamanho") { zoom() in 1..30 }; val cabe = zoom(); foto("mesa-imagem-cabe")
        val meio = no("Imagem aberta").center; onRoot().performMouseInput { moveTo(meio); repeat(5) { scroll(-1f) } }; anda(); val perto = zoom(); assertTrue(perto > cabe * 1.8, "a roda aproxima: $cabe -> $perto")
        onRoot().performMouseInput { moveTo(meio); repeat(3) { scroll(1f) } }; anda(); assertTrue(zoom() < perto, "e afasta")
        onRoot().performMouseInput { moveTo(meio); repeat(9) { scroll(1f) } }; anda(); assertEquals(cabe, zoom(), "não fica menor do que caber"); onRoot().performMouseInput { moveTo(meio); doubleClick() }; anda(); assertEquals(100, zoom(), "duplo clique: tamanho real"); ate("ficou nítida") { "nítida" in estado("Imagem aberta") }; foto("mesa-imagem-real")
        val antes = estado("Imagem aberta"); onRoot().performMouseInput { moveTo(meio); press(); for (i in 1..10) { moveBy(Offset(0f, -30f)); advanceEventTime(16) }; release() }; anda(); assertNotEquals(antes, estado("Imagem aberta"), "arrastar move"); ate("continua nítida") { "nítida" in estado("Imagem aberta") }
        onRoot().performMouseInput { moveTo(meio); advanceEventTime(600); doubleClick() }; anda(); assertEquals(cabe, zoom(), "duplo clique: cabe de novo")
        tecla(Key.DirectionLeft); ate("a primeira") { ha("1 de 2") }; anda(); tecla(Key.DirectionRight); ate("a segunda") { ha("2 de 2") }; anda(); tecla(Key.Escape); anda(); assertFalse(ha("Imagem aberta")); assertTrue(ha("Peça ")); assertEquals("chat/mesa", m.uso.tela.id) } }

    private fun comResumo() { s.falas = s.falas + s.fala("r9", objeto("conversa" to "casa", "titulo" to "Casa"), System.currentTimeMillis() - 1000, "resumo das frentes", CenaDaMesa.SEIS_FRENTES) }
    @Test fun `resposta comprida se le inteira, com tabela e lista, e recolhe`() { mesa(arruma = ::comResumo) { _ ->
        ate("a resposta está aberta") { ha("Resposta inteira") }; anda(); foto("mesa-resposta-longa"); val l = no("Resposta inteira"); assertTrue(l.width <= 672 + 80, "a coluna de leitura não passa de 672: $l"); assertTrue(l.height > 300, "altura para ler: $l")
        for (x in listOf("Resumo das frentes.", "Como está", "1. Casa", "Falta: a segunda parte de Compras.", "Quer que eu siga com as seis?")) assertTrue(ha(x), "falta: $x")
        onRoot().performMouseInput { moveTo(l.center); repeat(60) { scroll(3f) } }; anda(); val fim = onAllNodes(hasText("Quer que eu siga com as seis?", true), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }; assertTrue(fim.any { it.height > 0 && it.bottom <= no("Resposta inteira").bottom + 1 }, "o fim aparece rolando: $fim em ${no("Resposta inteira")}"); foto("mesa-resposta-longa-fim")
        clica("Recolher a resposta"); anda(); assertFalse(ha("Resposta inteira")); assertTrue(ha("Ler inteira")); foto("mesa-resposta-recolhida"); clica("Ler inteira"); anda(); assertTrue(ha("Resposta inteira")); tecla(Key.Escape); anda(); assertFalse(ha("Resposta inteira")) } }
    @Test fun `resposta curta nao abre a leitura`() { mesa { _ -> assertFalse(ha("Resposta inteira")); assertFalse(ha("Ler inteira")); assertTrue(ha("O mercado pesa mais. O resto está na peça.")) } }
    @Test fun `resposta comprida no escuro, na larga e na estreita`() { mesa(3440, 1440, true, ::comResumo) { _ -> ate("aberta") { ha("Resposta inteira") }; anda(); foto("mesa-3440-resposta-longa-escuro"); assertTrue(no("Resposta inteira").width <= (672 + 80) * 1.18f + 1) }; mesa(1366, 820, false, ::comResumo) { _ -> ate("aberta") { ha("Resposta inteira") }; anda(); foto("mesa-1366-resposta-longa") } }
}
