package app.minhavida.novo.pc

import android.net.Uri
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.input.pointer.PointerIcon

/* A mesa só existe no computador; o celular compila as mesmas telas e nunca passa por aqui. O par: desktop/.../novo/pc/AparelhoDaMesaPc.kt. */
val CURSOR_DE_LARGURA: PointerIcon = PointerIcon.Default
fun temArquivos(e: DragAndDropEvent) = false
fun arquivosDoArrasto(e: DragAndDropEvent): List<Uri> = emptyList()
fun arquivosCopiados(): List<Uri> = emptyList()
fun copiarImagem(f: java.io.File) = false
