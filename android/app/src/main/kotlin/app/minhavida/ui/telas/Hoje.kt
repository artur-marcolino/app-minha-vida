package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.minhavida.dados.NO_COMPUTADOR
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import java.time.LocalTime
import kotlinx.serialization.json.JsonObject

/** O que vem agora: saudação, próximo compromisso, próxima tarefa e a conversa com a Rami. Sem listas nem resumos (pedido do dono). */
@Composable fun TelaHoje() {
    val mv = LocalMv.current; val nav = LocalNav.current
    val h = hojeAgora(); val agora = minutoAgora()
    val prox = eventosDe(h).firstOrNull { !it.diaTodo && (it.fim.ifEmpty { it.hora }) >= agora }
    val tarefa = itens("tasks").filter { !it.sim("done") && it.txt("due").isNotEmpty() && it.txt("due") <= h.iso }.minWithOrNull(compareBy<JsonObject>({ it.txt("due") }, { it.int("prio", 2) }))
    var fala by rememberSaveable { mutableStateOf(mv.prefs.getString("rascunho.hoje", "") ?: "") }
    fun guardar(s: String) { fala = s; mv.prefs.edit().putString("rascunho.hoje", s).apply() }
    fun enviar() { val s = fala.trim(); if (s.isNotEmpty()) { guardar(""); mv.prefs.edit().putString("rami.enviar", s).apply(); nav.ir(Area.RAMI, "nova") } }
    val saudacao = when (LocalTime.now().hour) { in 5..11 -> "Bom dia"; in 12..17 -> "Boa tarde"; else -> "Boa noite" }
    val nome = mv.eu.collectAsState().value?.txt("name").orEmpty().substringBefore(' ')
    Tela(Area.HOJE) {
        item {
            Column(Modifier.fillMaxWidth().padding(end = 5.dp, bottom = 5.dp).sombraDura().pontilhado().relevo(claro = Cor.azulClaro, escuro = Cor.azul).padding(2.dp)) {
                Box(Modifier.fillMaxWidth().background(Cor.azul).padding(horizontal = 10.dp, vertical = 8.dp)) { T("HOJE.EXE", estilo = Letra.barra, cor = androidx.compose.ui.graphics.Color.White) }
                CompositionLocalProvider(LocalCor provides Cor.janela) {
                    Column(Modifier.padding(14.dp), Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Conversar com a Rami") { nav.ir(Area.RAMI) }, Alignment.Center) { RetratoRami(if (NO_COMPUTADOR) 420.dp else 300.dp, detalhado = NO_COMPUTADOR) }
                        T("${SEMANA[h.dow].take(3)} · ${h.dayOfMonth} ${MESES[h.monthValue - 1].take(3)} ${h.year}".uppercase(), estilo = Letra.secao, cor = Cor.ciano)
                        T(if (nome.isEmpty()) "$saudacao." else "$saudacao, $nome.", estilo = Letra.numero)
                        T("A SEGUIR", Modifier.padding(top = 6.dp), Letra.secao, Cor.ciano)
                        Item(Icone.cal, "Próximo compromisso", prox?.titulo ?: "Agenda livre hoje.", prox?.hora) { nav.ir(Area.AGENDA) }
                        Item(Icone.check, "Próxima tarefa", tarefa?.txt("title") ?: "Não há tarefas para hoje.", null, tarefa != null && tarefa.txt("due") < h.iso) { nav.ir(Area.TAREFAS) }
                    }
                }
            }
        }
        item {
            Janela("RAMI.SYS", faixa = Faixa.RAMI) {
                Campo(fala, ::guardar, dica = "Fale com a Rami", linhas = 5, teclado = KeyboardOptions(imeAction = ImeAction.Default), acoes = KeyboardActions.Default)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) {
                    Botao(null, { nav.ir(Area.RAMI, "voz") }, icone = Icone.voice, descricao = "Gravar mensagem de voz")
                    Botao("Enviar", ::enviar, tipo = Tipo.PRINCIPAL, icone = Icone.left, giro = Giro.DIREITA, ligado = fala.isNotBlank())
                }
            }
        }
    }
}

@Composable private fun Item(icone: Icone, rotulo: String, texto: String, hora: String?, atrasada: Boolean = false, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().background(Cor.tela).border(1.dp, Cor.azul).clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Pixel(icone, 24.dp, Cor.ciano)
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { T(rotulo, estilo = Letra.miudo, cor = Cor.lilas); if (atrasada) Etiqueta("atrasada", fundo = Cor.ambar) }
            T(texto, linhas = 2)
        }
        if (hora != null) T(hora, estilo = Letra.terminal.copy(fontSize = Letra.titulo.fontSize), cor = Cor.ciano)
    }
