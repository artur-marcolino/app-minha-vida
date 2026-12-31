package app.minhavida.novo.pc

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import app.minhavida.dados.*
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.io.File
import java.io.IOException
import javax.imageio.ImageIO
import kotlin.test.*

/** Colar imagem na conversa: os formatos são os que cada programa deixa (medidos no Windows 11 e no Linux; ferramentas/roteiros/copiado.js). A área de transferência é de mentira: a do computador não é tocada. */
@OptIn(ExperimentalTestApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
class ColarNoPcTest : ProvaDoNovoPc() {
    private val HTML = DataFlavor("text/html;class=java.lang.String")
    private class Falha : Throwable()
    private fun copia(vararg p: Pair<DataFlavor, Any>) { val m = p.toMap()
        val t = object : Transferable { override fun getTransferDataFlavors() = m.keys.toTypedArray(); override fun isDataFlavorSupported(f: DataFlavor) = m.keys.any { it.equals(f) }; override fun getTransferData(f: DataFlavor): Any { val v = m.entries.firstOrNull { it.key.equals(f) }?.value ?: throw UnsupportedFlavorException(f); if (v is Falha) throw IOException("system clipboard data unavailable"); return v } }
        val awt = java.awt.datatransfer.Clipboard("prova").apply { setContents(t, null) }; copiado = object : Clipboard { override val nativeClipboard: Any get() = awt; override suspend fun getClipEntry() = ClipEntry(t); override suspend fun setClipEntry(clipEntry: ClipEntry?) {} } }
    private fun imagem(l: Int = 60, a: Int = 40) = BufferedImage(l, a, BufferedImage.TYPE_INT_RGB).apply { createGraphics().run { color = java.awt.Color(200, 30, 90); fillRect(0, 0, l, a); dispose() } }
    private fun ComposeUiTest.caixa() = onAllNodes(hasSetTextAction() and (hasContentDescription("Responder") or hasContentDescription("Fale com a Rami")))[0]
    private fun ComposeUiTest.escrito() = caixa().fetchSemanticsNode().config[SemanticsProperties.EditableText].text
    private fun conversa(id: String = "c3", f: DesktopComposeUiTest.(MesaPc) -> Unit) { cena(); janela { m -> if (id.isNotEmpty()) { ate("lista") { cs.lista?.isNotEmpty() == true }; runOnIdle { m.abreConversa(id) }; ate("aberta") { cs.aberta(id).carregada } }; ate("caixa com o cursor") { runCatching { caixa().fetchSemanticsNode().config[SemanticsProperties.Focused] }.getOrDefault(false) }; anda(); f(m) } }
    private fun ComposeUiTest.cola(id: String, quantos: Int) { tecla(Key.V, ctrl = true); ate("$quantos na caixa") { cs.aberta(id).anexos.size == quantos } }

    @Test fun `print da tela na caixa vazia de uma conversa nova`() { copia(DataFlavor.imageFlavor to imagem()); conversa("") { cola("", 1); assertEquals("image/png", cs.aberta("").anexos[0].tipo); assertEquals("", escrito()) } }
    @Test fun `com texto ja escrito, o texto fica e os dois vao juntos`() { copia(DataFlavor.imageFlavor to imagem()); conversa { caixa().performTextInput("olha isto"); cola("c3", 1); assertEquals("olha isto", escrito())
        ate("subiu") { cs.aberta("c3").anexos.all { it.estado == Anexo.Estado.PRONTO } }; tecla(Key.Enter); ate("chegou") { sv.convs["c3"]!!.recebidas.any { "olha isto" in it && "[[arquivo:" in it } } } }
    @Test fun `o Firefox manda o endereco junto e a imagem entra, sem o endereco`() { copia(DataFlavor.stringFlavor to "https://exemplo.com/gato.png", HTML to "<img src=\"https://exemplo.com/gato.png\" alt=\"Um gato\">", DataFlavor.imageFlavor to imagem()); conversa { cola("c3", 1); assertEquals("", escrito()) } }
    @Test fun `texto com imagem no meio traz os dois`() { copia(DataFlavor.stringFlavor to "Olha este gráfico", HTML to "<p>Olha este gráfico</p><img src=x>", DataFlavor.imageFlavor to imagem()); conversa { cola("c3", 1); ate("o texto também") { escrito() == "Olha este gráfico" } } }
    @Test fun `planilha continua texto`() { copia(DataFlavor.stringFlavor to "Luz\t140", HTML to "<table><tr><td>Luz</td><td>140</td></tr></table>", DataFlavor.imageFlavor to imagem()); conversa { tecla(Key.V, ctrl = true); ate("texto") { escrito() == "Luz\t140" }; anda(); assertTrue(cs.aberta("c3").anexos.isEmpty()) } }
    @Test fun `texto continua texto`() { copia(DataFlavor.stringFlavor to "só texto"); conversa { tecla(Key.V, ctrl = true); ate("texto") { escrito() == "só texto" }; anda(); assertTrue(cs.aberta("c3").anexos.isEmpty()) } }
    @Test fun `varios arquivos copiados no gerenciador`() { val p = File(app.cacheDir, "colar").apply { mkdirs() }; val l = listOf("um.png", "dois.png").map { File(p, it).also { f -> ImageIO.write(imagem(), "png", f) } }; copia(DataFlavor.javaFileListFlavor to l, DataFlavor.stringFlavor to l.joinToString("\n")); conversa { cola("c3", 2); assertEquals(listOf("um.png", "dois.png"), cs.aberta("c3").anexos.map { it.nome }); assertEquals("", escrito()) } }
    @Test fun `imagem que nao se deixa ler avisa em vez de calar`() { copia(DataFlavor.imageFlavor to Falha()); conversa { caixa().performTextInput("fica"); tecla(Key.V, ctrl = true); ate("aviso") { ha("Não consegui ler a imagem copiada") }; assertEquals("fica", escrito()) } }
    @Test fun `print de monitor ultrawide`() { copia(DataFlavor.imageFlavor to imagem(3440, 1440)); conversa { cola("c3", 1); assertTrue(cs.aberta("c3").anexos[0].tamanho in 1..20_000_000) } }
    @Test fun `Shift Insert e o Colar do botao direito tambem`() { copia(DataFlavor.imageFlavor to imagem()); conversa { onRoot().performKeyInput { keyDown(Key.ShiftLeft); pressKey(Key.Insert); keyUp(Key.ShiftLeft) }; ate("um") { cs.aberta("c3").anexos.size == 1 }
        caixa().performMouseInput { rightClick() }; anda(300); foto("colar-direito"); val c = onAllNodes(hasText("Colar") or hasText("Paste")); assertTrue(c.fetchSemanticsNodes().isNotEmpty(), "o menu tem Colar: ${textos()}"); c[0].performClick(); ate("dois") { cs.aberta("c3").anexos.size == 2 } } }
    @Test fun `com o cursor fora da caixa, a imagem vai para ela`() { copia(DataFlavor.imageFlavor to imagem()); conversa { m -> runOnIdle { m.app; }; onAllNodes(hasContentDescription("Recolher o menu") or hasContentDescription("Outra conversa ao lado")).onFirst().requestFocus(); anda(); cola("c3", 1) } }
}
