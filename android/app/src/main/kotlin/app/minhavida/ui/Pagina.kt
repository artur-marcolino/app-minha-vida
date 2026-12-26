package app.minhavida.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import app.minhavida.dados.NO_COMPUTADOR

/** Até onde uma linha de texto ou de lista se lê bem. Num monitor largo sobra margem dos lados; a linha não cresce. */
val PAGINA = 860.dp
/** Ponha depois do fundo e da rolagem: o fundo e a roda do mouse valem na largura toda, e o conteúdo fica no meio. No celular não muda nada. */
fun Modifier.naPagina(max: Dp = PAGINA) = if (NO_COMPUTADOR) fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = max).fillMaxWidth() else fillMaxWidth()
/** Para listas que rolam: a margem de cada lado, para entrar no contentPadding. */
@Composable fun ComMargemDePagina(conteudo: @Composable (Dp) -> Unit) = if (NO_COMPUTADOR) BoxWithConstraints { conteudo(((maxWidth - PAGINA) / 2).coerceAtLeast(0.dp)) } else conteudo(0.dp)

/** Onde fica o meio da conversa que abre a folha, em pontos da janela. Num monitor largo a folha aparece em cima dela, e não a dois palmos dali. null = no meio da janela. */
val LocalMeioDaFolha = staticCompositionLocalOf<(() -> Float?)?> { null }

/**
 * O lugar de uma conversa na tela do computador, onde podem ficar várias lado a lado (desktop/Mesa.kt). No celular é sempre uma só, em uso.
 * gaveta guarda o rascunho da conversa que ainda não existe: cada lugar tem a sua.
 */
class LugarDaConversa(
    val gaveta: String = "",
    /** É esta que recebe o teclado, o Esc e o que vem de fora. */ val emUso: () -> Boolean = { true },
    /** Puxa o cursor para a caixa de escrever. No painel ao lado de outra área, não. */ val cheia: () -> Boolean = { true },
    /** Muda quando alguém chama esta conversa: clique nela, aviso, atalho. */ val chamada: () -> Int = { 0 },
    /** Espera o clique terminar; false = o cursor já está em alguma coisa daqui. */ val livre: suspend () -> Boolean = { true },
    val agentesAoLado: () -> Boolean = { false },
    /** null = é a única. */ val fechar: () -> (() -> Unit)? = { null },
    val abrirAoLado: ((String) -> Unit)? = null,
)
val LocalLugar = staticCompositionLocalOf { LugarDaConversa() }
