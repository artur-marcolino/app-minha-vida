package app.minhavida.novo.chat

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.minhavida.dados.Conversas
import app.minhavida.novo.base.*
import app.minhavida.nucleo.semMarcadores
import kotlinx.coroutines.launch

/* O que o computador faz com uma conversa e o celular ainda não tinha. */

/** A conversa inteira como texto, para colar fora do app. */
internal fun copiarConversa(cs: Conversas, ctx: Context, id: String, c: Casca) { cs.mv.escopo.launch {
    val cv = cs.aberta(id); if (!cv.carregada) cs.carregar(cv)
    val t = cv.todos.mapNotNull { x -> semMarcadores(x.texto).trim().takeIf { it.isNotEmpty() }?.let { (if (x.dono) "Você: " else "Rami: ") + it } }.joinToString("\n\n")
    if (t.isEmpty()) c.aviso(cv.erro.ifEmpty { "Esta conversa está vazia." }) else { copiar(ctx, t); c.aviso("Conversa copiada", ms = 1800) }
} }
/** Os arquivos de uma conversa, do mais novo ao mais antigo. */
@Composable internal fun ColumnScope.ArquivosDaConversa(cs: Conversas, id: String) {
    val cv = remember(id) { cs.aberta(id) }; var lidos by remember(id) { mutableStateOf(cv.carregada) }; LaunchedEffect(id) { cs.lerArquivos(cv); lidos = true }
    val l = cv.arquivos.values.sortedByDescending { it.criado }
    if (l.isEmpty()) { if (lidos) Vazio("Nenhum arquivo ainda.", "O que você mandar ou ela fizer nesta conversa aparece aqui.") else Esqueleto(2) } else for (q in l) key(q.id) { Box(Modifier.padding(top = 12.dp)) { UmArquivo(cs, q, cv) } }
}
