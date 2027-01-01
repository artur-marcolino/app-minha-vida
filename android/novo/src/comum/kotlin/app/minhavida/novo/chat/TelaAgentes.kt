package app.minhavida.novo.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.novo.quadro.RoboAberto
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay

/** Um agente: o que foi pedido, o que falta, tudo o que ele fez, e a caixa para corrigir. No computador (TelaAgentesPc.kt) muda só a moldura e o lugar da caixa. */
@Composable internal fun TelaAgente(t: TelaViva, id: String = t.txt("id"), Moldura: @Composable (String, androidx.compose.foundation.lazy.LazyListScope.() -> Unit) -> Unit = { titulo, itens -> Pagina(titulo, itens = itens) }, usaCaixa: @Composable (Caixa) -> Unit = { t.UsaCaixa(it) }) {
    val cs = Conversas.de(LocalContext.current); val ag = cs.agentes; val vida = LocalLifecycleOwner.current.lifecycle; val c = t.casca; val foco = LocalFocusManager.current; val vibra = vibrador(); val hist = remember(id) { cs.aberta(id) }
    if (t.naFrente) LaunchedEffect(id) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { ag.vigiar(id) } }
    val a = ag.agente(id); if (id in ag.sumidos) { NaoExisteMais("Este agente"); return }
    // o histórico dele é uma conversa: é de lá que sai tudo o que ele fez
    if (t.naFrente && t.assentada) LaunchedEffect(id, a?.vivo) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { cs.carregar(hist, true); if (ag.agente(id)?.vivo != true) break; app.minhavida.dados.Ritmo.pausa(5000) } } }
    fun manda(x: String) { ag.escrever(id, x); ag.corrigir(id) }
    var parei by remember(id) { mutableStateOf(false) } // o Desfazer só aparece depois que o servidor confirma que parou
    LaunchedEffect(ag.recado(id)) { ag.recado(id)?.let { r -> ag.esquecerRecado(id); if (parei && !r.erro) c.aviso("Agente parado", desfazer = { manda("Continue de onde parou.") }) else c.aviso(r.texto); parei = false } }
    if (a == null) { Moldura("Agente") { item { if (ag.erro.isEmpty()) Demorando { Esqueleto(4, Modifier.padding(top = 22.dp)) } else Recado(ag.erro, null, Modifier.padding(top = 22.dp)) } }; return }
    val dit = ditadoNaCaixa(t, cs, remember(id) { cs.aberta("pedido-$id") }, ::manda)
    usaCaixa(Caixa(if (a.vivo) "Corrigir este agente" else "Pedir mais a este agente", { x -> manda(x); if (!NO_COMPUTADOR) foco.clearFocus(); true }, mic = dit.mic, modo = dit.modo))
    var tudo by remember { mutableStateOf(false) }; var pedidoInteiro by remember { mutableStateOf(false) }; var dec by remember(a.pedidoAberto(emptySet())?.id) { mutableStateOf<Boolean?>(null) }
    val feitos = remember(hist.turnos) { feitosPor(hist.turnos) }; val vistos = if (tudo) feitos else feitos.takeLast(8)
    Moldura(a.titulo.ifEmpty { "Agente" }) {
        item("robo") { minutoAgora(); val agora = System.currentTimeMillis(); val est = estadoDoRobo(a, ag.respondidos, agora); val p = a.pedidoAberto(if (dec == null) ag.respondidos else emptySet())
            RoboAberto(a, ag, agora, if (ag.parando(id)) "Parando" else if (est == "pronto") "Terminou" else if (est == "falhou") "Parou por erro" else passoDoRobo(a, est, agora), Modifier.padding(top = 14.dp),
                if (p == null) null else ({ CartaoDePedido(when (dec) { null -> BlocoConversa.PENDENTE; true -> BlocoConversa.APROVADO; false -> BlocoConversa.NEGADO }, p.motivo, p.comando, ocupado = ag.respondendo, solto = false) { sim -> dec = sim; ag.responder(a, p, sim) } })) }
        item("fazer") { FlowRow(Modifier.padding(top = 18.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { val livre = !ag.ocupado(id)
            if (a.vivo) Botao(if (a.rodando) "Parar" else "Tirar da fila", { vibra(Vibra.MEDIO); parei = true; ag.parar(id) }, Modifier.semantics { contentDescription = "Parar este agente" }, icone = if (a.rodando) Icone.stop else Icone.x, ligado = livre, lado = 18.dp)
            else { val (nome, frase) = when (a.estado) { "falhou" -> "Tentar de novo" to "Tente de novo, de onde parou."; "parado" -> "Continuar" to "Continue de onde parou."; else -> "Pedir de novo" to "Faça de novo." }
                Botao(nome, { vibra(Vibra.MEDIO); manda(frase) }, tom = if (a.estado == "pronto") Tom.NEUTRO else Tom.PRINCIPAL, icone = if (a.estado == "parado") Icone.play else Icone.arrowsClockwise, ligado = livre, lado = 18.dp) }
            if (a.conversaId.isNotEmpty()) Botao("Ver a conversa", { t.ir("chat/conversa", "id" to a.conversaId) }, icone = Icone.chatCircle, lado = 18.dp) } }
        if (a.resultado.isNotBlank()) item("resultado") { Cartao(Modifier.padding(top = 20.dp).surge()) { T(if (a.estado == "falhou") "Parou aqui" else "Resultado", Modifier.padding(bottom = 6.dp), Letra.t1); SelectionContainer { TextoFormatado(semMarcadores(a.resultado)) }; for (q in arquivosDo(a.resultado)) hist.arquivos[q]?.let { Box(Modifier.padding(top = 12.dp)) { UmArquivo(cs, it, hist) } } } }
        if (a.tarefas.isNotEmpty()) { item("tg") { Grupo("Etapas") }; items(a.tarefas.size, { "t$it" }, { "tarefa" }) { UmaTarefa(a.tarefas[it], a.vivo) } }
        if (feitos.isNotEmpty()) { item("fg") { Grupo("O que ele fez") }
            if (vistos.size < feitos.size) item("fm") { Box(Modifier.toqueLinha { tudo = true }.heightIn(min = 48.dp), Alignment.CenterStart) { T("Ver mais ${feitos.size - vistos.size}", estilo = Letra.forte) } }
            items(vistos, { it.k }, { "fez" }) { f -> Row(animado().fillMaxWidth().padding(vertical = 9.dp)) { S(horaDe(f.em), Modifier.width(62.dp).padding(top = 3.dp), estilo = Letra.s.coluna()); Column(Modifier.weight(1f)) { if (f.meu) S("Você corrigiu"); T(f.texto, linhas = 4); if (f.detalhe.isNotEmpty()) S(f.detalhe, linhas = 2) } } } }
        if (a.pedido.isNotEmpty()) item("pedido") { Grupo("Pedido"); Column(Modifier.toqueLinha(ligado = a.pedido.length > 220) { pedidoInteiro = !pedidoInteiro }) { T(a.pedido, linhas = if (pedidoInteiro) 60 else 5) } }
        item("pe") { Column { Grupo("Quem é ele"); @Composable fun linha(nome: String, valor: String) = LinhaLista(nome, fim = { T(valor, Modifier.widthIn(max = 260.dp), cor = Cor.t2, linhas = 1) }, aoTocar = null)
            Robo.oficio(a.oficio).let { linha(it.nome, it.faz) }; modeloDoAgente(a).let { if (it.isNotEmpty()) linha("Modelo", it) }; Permissao.entries.find { it.id == a.modo }?.let { linha("Permissão", "${it.nome}, a da conversa") }
            LinhaLista("Tudo o que ele escreveu", modifier = Modifier.abre("chat/conversa", "id" to id), fim = { Ic(Icone.caretRight, 16.dp, Cor.t2) }, aoTocar = null)
        } }
    }
}
@Immutable private class Fez(val k: String, val em: Long, val texto: String, val detalhe: String, val meu: Boolean)
private fun feitosPor(l: List<Turno>): List<Fez> { val out = ArrayList<Fez>(); var ult = 0L; var primeiro = true
    for (t in l) { if (t.dono) { ult = t.em ?: ult; if (!primeiro) out += Fez("d${out.size}", ult, semMarcadores(t.texto), "", true); primeiro = false; continue }
        for (b in t.blocos) when (b) { is BlocoConversa.Etapa -> { ult = b.ini.takeIf { it > 0 } ?: ult; val (n, d) = nomeDaEtapa(b); out += Fez("e${out.size}", ult, n + if (b.erro) ", e não deu certo" else "", d, false) }; is BlocoConversa.Voce -> out += Fez("v${out.size}", ult, semMarcadores(b.texto), "", true); else -> Unit } }
    return out.filter { it.em > 0 } }
