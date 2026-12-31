package app.minhavida.novo.chat

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.launch

/** De qual assunto é a fala: a dúvida do carteiro e o Trocar são a mesma folha. Um toque resolve. */
internal fun folhaDoAssunto(c: Casca, cs: Conversas, f: FalaDaPorta, aoIr: (String) -> Unit) { c.folha(if (f.duvida) "De qual assunto é?" else "Trocar de assunto") { folha ->
    val e = cs.mv.escopo; LaunchedEffect(Unit) { cs.carregarLista() }
    val outras = cs.lista.orEmpty().filter { it.pai == null }.map { Assunto(it.id, it.titulo) }; val lugares = lugaresDaFala(f, outras)
    fun vai(x: Assunto) { if (cs.porta.ocupada) return; e.launch {
        val n = cs.porta.levar(f, x.id) { c.aviso(it) } ?: return@launch; folha.fechar()
        if (n.espera) c.aviso("Ela já começou a fazer. Mudo quando terminar.") else n.conversa?.let { aoIr(it.id); if (!f.duvida) c.aviso("Levei para ${it.titulo}", ms = 2500) }
    } }
    T(if (f.duvida) "De qual assunto é?" else "Trocar de assunto", Modifier.padding(bottom = 6.dp), Letra.t1)
    S("“${f.texto.replace(Regex("\\s+"), " ").trim()}”", Modifier.padding(bottom = 10.dp), linhas = 3)
    Column(Modifier.fillMaxWidth()) { lugares.forEachIndexed { i, x -> LinhaLista(x.titulo, icone = if (x.id == ASSUNTO_NOVO) Icone.notePencil else Icone.chatCircle, estilo = if (f.duvida && i < 2) Letra.forte else Letra.texto) { vai(x) } } }
    if (!f.duvida) S("A resposta vai junto. O que ela já fez não é feito de novo.", Modifier.padding(top = 12.dp))
} }

/** Os interruptores de Ajustes. Cada um some se o servidor ainda não o conhece. */
@Composable internal fun CaixaUnica(c: Casca, cs: Conversas) {
    if (cs.mesa.existe && cs.una) { val e = cs.mv.escopo; LinhaChave("Mesa", cs.mesa.ligada, apoio = "O app abre nela, com o que está em andamento em peças. Desligada, volta a tela de conversa") { v -> e.launch { val erro = cs.mesa.mudar(v); if (erro != null) c.aviso(erro) } } }
    if (!cs.porta.existe || !cs.una) return; val e = rememberCoroutineScope()
    LinhaChave("Caixa única", cs.porta.ligada, apoio = "O que você escreve ao abrir vai para o assunto certo") { v -> e.launch { cs.porta.mudar(v)?.let { c.aviso(it) } } }
}
