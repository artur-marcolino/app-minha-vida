@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package app.minhavida.novo.notas

import android.content.Context
import android.net.Uri
import androidx.compose.ui.platform.ClipEntry
import app.minhavida.novo.pc.Copiado
import app.minhavida.nucleo.Colagem
import kotlinx.coroutines.*
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.io.File

/* O par de novo/src/main/kotlin/.../notas/AparelhoNotas.kt. */
internal fun ClipEntry.texto(): String? = (nativeClipEntry as? Transferable)?.let { t -> runCatching { if (t.isDataFlavorSupported(DataFlavor.stringFlavor)) t.getTransferData(DataFlavor.stringFlavor) as String else null }.getOrNull() }
private val IMAGENS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
internal fun ClipEntry.imagem(c: Context): ByteArray? = (nativeClipEntry as? Transferable)?.let(::Copiado)?.takeIf { it.como == Colagem.IMAGEM }?.pega().orEmpty().firstNotNullOfOrNull { u -> u.arquivo?.takeIf { it.extension.lowercase() in IMAGENS && it.length() in 1L..30_000_000L }?.readBytes() }

/** A área de transferência vista pela nota: o que ele copia daqui sai como se lê e, colado de volta, traz a formatação. Colar uma imagem põe a foto na nota. */
@androidx.compose.runtime.Composable internal fun pranchetaDaNota(e: Escrita, aoColarImagem: ((ByteArray) -> Unit)?): Pair<androidx.compose.ui.platform.Clipboard, androidx.compose.ui.Modifier> {
    val de = androidx.compose.ui.platform.LocalClipboard.current; val ctx = androidx.compose.ui.platform.LocalContext.current; val f = androidx.compose.runtime.rememberUpdatedState(aoColarImagem); val escopo = androidx.compose.runtime.rememberCoroutineScope()
    return androidx.compose.runtime.remember(e, de) { object : androidx.compose.ui.platform.Clipboard {
        // o menu do botão direito pergunta à do sistema se há o que colar; sem isto, ele derruba o app
        override val nativeClipboard get() = de.nativeClipboard
        override suspend fun setClipEntry(clipEntry: ClipEntry?) { val t = clipEntry?.texto(); de.setClipEntry(if (t == null) clipEntry else ClipEntry(StringSelection(e.copiou(t)))) }
        override suspend fun getClipEntry(): ClipEntry? { val x = de.getClipEntry(); val t = x?.texto(); e.lido = t; val g = f.value; if (x != null && g != null) { val b = withContext(Dispatchers.IO) { x.imagem(ctx) }; if (b != null) { escopo.launch { g(b) }; return null } }; return x }
    } to androidx.compose.ui.Modifier } }

/** Sem lista de apps no computador: o texto vai para a área de transferência, e o arquivo para Downloads, com a pasta aberta. */
internal fun compartilharTexto(c: Context, titulo: String, texto: String): Boolean = runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(texto), null) }.isSuccess
private fun pasta(vararg nomes: String): File { val casa = File(System.getProperty("user.home")); return nomes.map { File(casa, it) }.firstOrNull { it.isDirectory } ?: casa }
private fun livre(p: File, nome: String): File { var f = File(p, nome); var n = 2; while (f.exists()) f = File(p, nome.substringBeforeLast('.') + " ($n)." + nome.substringAfterLast('.')).also { n++ }; return f }
private fun mostra(f: File) { runCatching { if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(f.parentFile) } }
internal fun compartilharArquivo(c: Context, nome: String, texto: String): Boolean = runCatching { livre(pasta("Downloads"), nome).also { it.writeText(texto); mostra(it) } }.isSuccess
internal fun lugarDaFoto(c: Context): Uri? = null
internal fun largaFoto(c: Context, u: Uri) {}
/** Com o computador ligado, as fotos sobem quando a rede volta (NotasViva). */
internal fun fotosSobemDepois(c: Context) {}
internal fun guardarNasFotos(c: Context, b: ByteArray): Boolean = runCatching { livre(pasta("Imagens", "Pictures", "Downloads"), "Nota.jpg").also { it.writeBytes(b); mostra(it) } }.isSuccess
internal const val ONDE_GUARDA = "Guardar no computador"; internal const val GUARDOU = "Guardada na pasta de imagens"

/**
 * Com o cursor na nota, Ctrl B é negrito e Ctrl K com algo marcado é link. A casca do computador pega essas teclas antes de quem tem o foco (menu e busca), e não cede:
 * por isso elas são ouvidas na janela, antes dela. Quando a casca souber ceder uma tecla, isto sai (docs/nativo/RETOMAR-agenda-notas.md).
 */
internal object TeclasDaNota : java.awt.KeyEventDispatcher {
    var negrito: (() -> Unit)? = null; var link: (() -> Boolean)? = null; private var engole = false
    override fun dispatchKeyEvent(e: java.awt.event.KeyEvent): Boolean {
        if (e.id == java.awt.event.KeyEvent.KEY_TYPED) return engole.also { engole = false }
        if (e.id != java.awt.event.KeyEvent.KEY_PRESSED) return false
        val so = (e.isControlDown || e.isMetaDown) && !e.isAltDown && !e.isShiftDown; engole = so && when (e.keyCode) { java.awt.event.KeyEvent.VK_B -> negrito?.let { it(); true } ?: false; java.awt.event.KeyEvent.VK_K -> link?.invoke() ?: false; else -> false }; return engole
    }
}
@androidx.compose.runtime.Composable internal fun TeclasAntesDaCasca(ligado: Boolean, negrito: () -> Unit, link: () -> Boolean) {
    val n = androidx.compose.runtime.rememberUpdatedState(negrito); val l = androidx.compose.runtime.rememberUpdatedState(link)
    androidx.compose.runtime.DisposableEffect(ligado) { if (!ligado) return@DisposableEffect onDispose { }
        val a = { n.value() }; val b = { l.value() }; TeclasDaNota.negrito = a; TeclasDaNota.link = b; val m = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager(); m.addKeyEventDispatcher(TeclasDaNota)
        onDispose { m.removeKeyEventDispatcher(TeclasDaNota); if (TeclasDaNota.negrito === a) { TeclasDaNota.negrito = null; TeclasDaNota.link = null } } }
}
