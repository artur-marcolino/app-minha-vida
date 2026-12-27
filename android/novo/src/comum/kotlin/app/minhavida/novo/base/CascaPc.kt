package app.minhavida.novo.base

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.unit.*
import app.minhavida.novo.pc.*

/* O que uma tela do computador usa além do comum. A casca de verdade mora em novo/pc (docs/nativo/CASCA-PC.md). */

/** A coluna da direita, para o detalhe ao lado (400 de largura). Chamar de novo troca o conteúdo. No celular é uma folha. */
fun Casca.painel(titulo: String, largura: Dp = 400.dp, aoFechar: () -> Unit = {}, conteudo: @Composable ColumnScope.(FolhaViva) -> Unit): FolhaViva {
    val m = mesa ?: return folha(titulo, NoPc.LADO, larguraPc = largura, aoFechar = aoFechar, conteudo = conteudo)
    return FolhaViva(titulo, NoPc.LADO, null, true, largura, this, aoFechar, conteudo).also(m::painelDaFolha)
}
/** Botão direito do mouse no computador; toque longo no celular (use aoSegurar do próprio toque quando a peça já se toca). */
@Composable fun Modifier.menuDeOpcoes(titulo: String, opcoes: () -> List<Opcao>): Modifier {
    val c = LocalCasca.current; val o = rememberOrigem(); val f = rememberUpdatedState(opcoes); val m = c.mesa
    return if (m != null) aoBotaoDireito { m.abreMenu(f.value().map { ItemDeMenu(it.icone, it.nome, it.tecla, it.perigo, acao = it.acao) }) }
    else origem(o).pointerInput(c) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) { e.changes.forEach { it.consume() }; c.opcoes(titulo, f.value(), o) } } } }
}
/** Dica que aparece ao parar o mouse em cima, com a tecla de atalho. A casca do computador desenha; no celular não faz nada. */
fun Modifier.dica(texto: String, tecla: String = ""): Modifier = this then DicaElemento(texto, tecla)

@Composable fun CascaPc(c: Casca) = MesaNaTela(c)
