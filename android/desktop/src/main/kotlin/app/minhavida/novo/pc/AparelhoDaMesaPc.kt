package app.minhavida.novo.pc

import android.net.Uri
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.input.pointer.PointerIcon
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

/** Arquivos copiados no gerenciador, ou uma imagem copiada (vira um PNG na pasta temporária do programa, apagado ao sair). Texto copiado vem vazio: quem cola é o campo. */
fun arquivosCopiados(): List<Uri> = runCatching {
    val t = Toolkit.getDefaultToolkit().systemClipboard.getContents(null) ?: return emptyList(); t.arquivos().takeIf { it.isNotEmpty() }?.let { l -> return l.map { Uri.fromFile(it) } }
    // planilha e editor de texto copiam texto e um retrato dele: aí vale o texto
    if (!t.isDataFlavorSupported(DataFlavor.imageFlavor) || t.isDataFlavorSupported(DataFlavor.stringFlavor)) return emptyList()
    val i = t.getTransferData(DataFlavor.imageFlavor) as Image; val b = i as? BufferedImage ?: BufferedImage(i.getWidth(null), i.getHeight(null), BufferedImage.TYPE_INT_ARGB).also { x -> x.createGraphics().run { drawImage(i, 0, 0, null); dispose() } }
    val f = File.createTempFile("imagem colada ", ".png").apply { deleteOnExit() }; ImageIO.write(b, "png", f); listOf(Uri.fromFile(f))
}.getOrDefault(emptyList())

/** A imagem vai para a área de transferência como imagem, para colar em qualquer programa. */
fun copiarImagem(f: File): Boolean = runCatching { val i = ImageIO.read(f) ?: return false; Toolkit.getDefaultToolkit().systemClipboard.setContents(object : Transferable { override fun getTransferDataFlavors() = arrayOf(DataFlavor.imageFlavor); override fun isDataFlavorSupported(x: DataFlavor) = x == DataFlavor.imageFlavor; override fun getTransferData(x: DataFlavor): Any = i }, null); true }.getOrDefault(false)
