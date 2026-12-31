package app.minhavida.novo.pc

import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import app.minhavida.nucleo.Colagem
import app.minhavida.nucleo.oQueColar
import app.minhavida.pc.Linux
import app.minhavida.pc.Sistema
import kotlinx.coroutines.*
import java.awt.Cursor
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.image.BufferedImage
import java.io.File
import java.net.URI
import javax.imageio.ImageIO

/* O mouse e a área de transferência do computador. O par: novo/src/main/kotlin/.../novo/pc/AparelhoDaMesa.kt. */
val CURSOR_DE_LARGURA: PointerIcon = PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR))

/** O GNOME às vezes entrega só a lista de endereços, em texto. */
private val LISTA = DataFlavor("text/uri-list;class=java.lang.String")
private fun Transferable.arquivos(): List<File> = runCatching { when {
    isDataFlavorSupported(DataFlavor.javaFileListFlavor) -> (getTransferData(DataFlavor.javaFileListFlavor) as List<*>).filterIsInstance<File>()
    isDataFlavorSupported(LISTA) -> (getTransferData(LISTA) as String).lines().map { it.trim() }.filter { it.startsWith("file:") }.mapNotNull { runCatching { File(URI(it)) }.getOrNull() }
    else -> emptyList()
} }.getOrDefault(emptyList()).filter { it.isFile }

@OptIn(ExperimentalComposeUiApi::class) fun temArquivos(e: DragAndDropEvent): Boolean = runCatching { e.awtTransferable.let { it.isDataFlavorSupported(DataFlavor.javaFileListFlavor) || it.isDataFlavorSupported(LISTA) } }.getOrDefault(false)
@OptIn(ExperimentalComposeUiApi::class) fun arquivosDoArrasto(e: DragAndDropEvent): List<Uri> = runCatching { e.awtTransferable.arquivos().map { Uri.fromFile(it) } }.getOrDefault(emptyList())

/** O que está copiado agora. Olhar é na hora; pegar a imagem lê e grava, e fica fora da linha da tela. */
internal class Copiado(private val t: Transferable) {
    private val arquivos = t.arquivos(); private val temImagem = runCatching { t.isDataFlavorSupported(DataFlavor.imageFlavor) }.getOrDefault(false)
    val haAnexo get() = arquivos.isNotEmpty() || temImagem
    /** IMAGEM vale também para arquivo copiado no gerenciador. */
    val como = if (arquivos.isNotEmpty()) Colagem.IMAGEM else oQueColar(temImagem, t.le(DataFlavor.stringFlavor), t.transferDataFlavors.firstOrNull { it.primaryType == "text" && it.subType == "html" && it.representationClass == String::class.java }?.let { t.le(it) })
    /** Os arquivos, ou a imagem num PNG da pasta temporária do programa, apagado ao sair. Vazio: não deu para ler. */
    fun pega(): List<Uri> = runCatching {
        if (arquivos.isNotEmpty()) return arquivos.map { Uri.fromFile(it) }; if (!temImagem) return emptyList()
        val i = runCatching { t.getTransferData(DataFlavor.imageFlavor) as Image }.getOrElse { e -> (if (Sistema.WINDOWS) null else Linux.imagemCopiada()) ?: throw e }
        val b = i as? BufferedImage ?: BufferedImage(i.getWidth(null), i.getHeight(null), BufferedImage.TYPE_INT_ARGB).also { x -> x.createGraphics().run { drawImage(i, 0, 0, null); dispose() } }
        val f = File.createTempFile("imagem colada ", ".png").apply { deleteOnExit() }; check(ImageIO.write(b, "png", f)); listOf(Uri.fromFile(f))
    }.onFailure { System.err.println("W/Colar: não consegui ler a imagem copiada ($it)") }.getOrDefault(emptyList())
    companion object {
        private fun Transferable.le(f: DataFlavor): String? = runCatching { if (isDataFlavorSupported(f)) getTransferData(f) as? String else null }.getOrNull()
        /** Outro programa pode estar com a área de transferência aberta (o histórico do Windows logo depois do print): tenta de novo por um instante. */
        fun agora(de: java.awt.datatransfer.Clipboard = Toolkit.getDefaultToolkit().systemClipboard): Copiado? { repeat(6) { try { return de.getContents(null)?.let(::Copiado) } catch (_: IllegalStateException) { Thread.sleep(40) } }; return null }
    }
}

/**
 * A área de transferência vista pela caixa de escrever: Ctrl V, Shift Insert e o Colar do botão direito passam todos por aqui. Imagem e arquivo vão para quem recebe arquivo na tela; texto segue para o campo.
 * recebe: nulo, a tela não aceita arquivo. Lista vazia: havia imagem e não deu para ler.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable fun pranchetaDaCaixa(recebe: () -> ((List<Uri>) -> Unit)?): Clipboard {
    val de = LocalClipboard.current; val r = rememberUpdatedState(recebe); val e = rememberCoroutineScope()
    return remember(de) { object : Clipboard {
        // o menu do botão direito só acende o Colar quando há texto: com imagem copiada, diz que há
        private val visto = object : java.awt.datatransfer.Clipboard("caixa") {
            private val d get() = de.nativeClipboard as? java.awt.datatransfer.Clipboard
            override fun getContents(q: Any?): Transferable? = d?.getContents(q)
            override fun setContents(c: Transferable?, o: java.awt.datatransfer.ClipboardOwner?) { d?.setContents(c, o) }
            override fun getAvailableDataFlavors(): Array<DataFlavor> = d?.availableDataFlavors ?: emptyArray()
            private fun ha(f: DataFlavor) = runCatching { d?.isDataFlavorAvailable(f) == true }.getOrDefault(false)
            override fun isDataFlavorAvailable(f: DataFlavor) = ha(f) || f == DataFlavor.stringFlavor && r.value() != null && (ha(DataFlavor.imageFlavor) || ha(DataFlavor.javaFileListFlavor) || ha(LISTA))
        }
        override val nativeClipboard: Any get() = visto
        override suspend fun setClipEntry(clipEntry: ClipEntry?) = de.setClipEntry(clipEntry)
        override suspend fun getClipEntry(): ClipEntry? {
            var x: ClipEntry? = null; for (i in 1..6) try { x = de.getClipEntry(); break } catch (_: IllegalStateException) { delay(40) }
            val g = r.value() ?: return x; val c = (x?.nativeClipEntry as? Transferable)?.let(::Copiado) ?: return x
            if (c.como != Colagem.IMAGEM && c.como != Colagem.OS_DOIS) return x
            e.launch { g(withContext(Dispatchers.IO) { c.pega() }) }; return if (c.como == Colagem.IMAGEM) null else x
        }
    } }
}

/** A imagem vai para a área de transferência como imagem, para colar em qualquer programa. */
fun copiarImagem(f: File): Boolean = runCatching { val i = ImageIO.read(f) ?: return false; Toolkit.getDefaultToolkit().systemClipboard.setContents(object : Transferable { override fun getTransferDataFlavors() = arrayOf(DataFlavor.imageFlavor); override fun isDataFlavorSupported(x: DataFlavor) = x == DataFlavor.imageFlavor; override fun getTransferData(x: DataFlavor): Any = i }, null); true }.getOrDefault(false)
