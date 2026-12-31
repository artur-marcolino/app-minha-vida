package app.minhavida.novo.base

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.placeCursorBeforeCharAt
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.minhavida.nucleo.Colagem
import app.minhavida.nucleo.oQueColar

/* Imagem e arquivo colados na caixa de escrever. O par do computador: desktop/.../novo/base/ColarNaCaixaPc.kt. */

/**
 * O que é anexo no que foi copiado. Só endereço content://, que o Android libera para quem cola: um file:// ou o fornecedor do próprio app faria o app ler um arquivo dele mesmo a pedido de outro.
 */
private fun anexaveis(c: Context, d: ClipData): List<Uri> = (0 until d.itemCount).mapNotNull { d.getItemAt(it).uri }.filter { u ->
    u.scheme == ContentResolver.SCHEME_CONTENT && u.authority?.substringAfterLast('@')?.startsWith(c.packageName) == false && !(runCatching { c.contentResolver.getType(u) }.getOrNull() ?: d.description.let { x -> (0 until x.mimeTypeCount).map(x::getMimeType).firstOrNull { !it.startsWith("text/") } ?: "text/plain" }).startsWith("text/")
}.distinct()
private fun ClipData.escrito() = (0 until itemCount).mapNotNull { getItemAt(it).text }.joinToString("\n")

/** Colar pelo toque longo e pela prévia do teclado: imagem e arquivo vão para f; texto continua texto. */
@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun Modifier.recebeColado(campo: TextFieldState, f: ((List<Uri>) -> Unit)?): Modifier {
    if (f == null) return this
    val c = LocalContext.current; val g = rememberUpdatedState(f); val onde = rememberUpdatedState(campo)
    val ouve = remember { object : ReceiveContentListener {
        private var ultimo: Any? = null // a licença da imagem do teclado morre com o objeto que a trouxe: segura até a próxima, para a cópia terminar
        override fun onReceive(transferableContent: androidx.compose.foundation.content.TransferableContent): androidx.compose.foundation.content.TransferableContent? {
            val x = transferableContent; val d = x.clipEntry.clipData; val l = anexaveis(c, d); if (l.isEmpty()) return x
            ultimo = x; g.value(l); val t = d.escrito()
            // o texto que veio junto entra por aqui: devolvido ao campo, às vezes se perdia (medido na primeira colagem depois de sair de uma conversa)
            if (oQueColar(true, t) != Colagem.IMAGEM) onde.value.edit { val a = selection.min; replace(a, selection.max, t); placeCursorBeforeCharAt(a + t.length) }
            return null
        }
    } }
    return contentReceiver(ouve)
}
/** Há imagem copiada? Pergunta só o tipo: ler o conteúdo faz o Android avisar que o app olhou. */
fun temImagemCopiada(c: Context): Boolean = c.getSystemService(ClipboardManager::class.java).primaryClipDescription?.hasMimeType("image/*") == true
/** O que "Colar imagem" do menu pega. */
fun imagensCopiadas(c: Context): List<Uri> = runCatching { c.getSystemService(ClipboardManager::class.java).primaryClip?.let { anexaveis(c, it) } }.getOrNull().orEmpty()
