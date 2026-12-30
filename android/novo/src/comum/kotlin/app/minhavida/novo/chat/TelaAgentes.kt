package app.minhavida.novo.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay

/** Quem trabalha sozinho: primeiro quem espera por ele, depois quem anda, e o que já terminou. */
@Composable internal fun TelaAgentes(t: TelaViva) {
    val cs = Conversas.de(LocalContext.current); val ag = cs.agentes; val vida = LocalLifecycleOwner.current.lifecycle; val hoje = hojeAgora(); minutoAgora(); val c = t.casca; val agora = System.currentTimeMillis()
    if (t.naFrente) LaunchedEffect(cs) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { ag.vigiar() } }
    fun novo(x: String) = c.trocar("chat/inicio", "pede" to "Põe um agente nisto: $x")
    val dit = ditadoNaCaixa(t, cs, remember { cs.aberta("pedido-novo") }, ::novo); t.UsaCaixa(Caixa("Pedir algo novo", { x -> novo(x); true }, mic = dit.mic, modo = dit.modo))
    // o que ele acabou de responder ainda encolhe na frente dele, antes de o agente mudar de grupo
    val decididos = remember { mutableStateMapOf<String, Pair<PedidoDeOk, Boolean>>() }; val l = ag.lista
    val g = agruparAgentes(l.orEmpty(), ag.respondidos); val pedem = l.orEmpty().filter { a -> a.id in decididos || g.precisa.any { it.id == a.id } }; val fora = pedem.map { it.id }.toSet()
    val meio = (g.trabalhando + g.terminados.filter { it.estado == "falhou" && agora - it.fim < 48 * 3600_000L }).filter { it.id !in fora }; val fim = (g.terminados - meio.toSet()).filter { it.id !in fora }
    var avisado by remember { mutableStateOf<Set<String>?>(null) }; LaunchedEffect(l) { val p = l.orEmpty().filter { it.estado == "pronto" }.map { it.id }.toSet(); if (l != null) { avisado?.let { a -> if ((p - a).isNotEmpty()) c.espia(Humor.COMEMORANDO, "um agente terminou!") }; avisado = p } }
    Pagina("Agentes") {
        if (l == null) { if (ag.erro.isEmpty()) item("espera") { Demorando { Esqueleto(4, Modifier.padding(top = 22.dp), 70.dp) } } else item("erro") { Recado(ag.erro, null, Modifier.padding(top = 22.dp)) } }
        else if (l.isEmpty()) item("vazio") { Vazio("Nenhum agente.", "Peça um trabalho longo. Ele roda sozinho e você acompanha por aqui.", Modifier.padding(top = 170.dp)) }
        item("cima") { Spacer(Modifier.height(18.dp)) }
        items(pedem, { it.id }, { "pede" }) { a -> val dec = decididos[a.id]; val p = dec?.first ?: a.pedidoAberto(ag.respondidos) ?: return@items
            CartaoDePedido(if (dec == null) BlocoConversa.PENDENTE else if (dec.second) BlocoConversa.APROVADO else BlocoConversa.NEGADO, p.motivo, p.comando, animado().padding(bottom = 18.dp), de = a.titulo, ocupado = ag.respondendo) { sim -> decididos[a.id] = p to sim; ag.responder(a.id, a.run, p.id, sim) { c.aviso(it) } }
            if (dec != null) LaunchedEffect(a.id) { delay(1400); decididos.remove(a.id) } }
        items(meio, { it.id }, { "agente" }) { a -> LinhaDeAgente(a, agora, hoje, animado(), cs) }
        if (fim.isNotEmpty()) item("terminados") { S("Terminados", animado().padding(top = 26.dp, bottom = 6.dp), estilo = Letra.sForte) }
        items(fim, { it.id }, { "agente" }) { a -> LinhaDeAgente(a, agora, hoje, animado(), cs) }
    }
}
@Composable private fun LinhaDeAgente(a: Agente, agora: Long, hoje: java.time.LocalDate, modifier: Modifier, cs: Conversas) = Row(modifier.fillMaxWidth().abre("chat/agente", "id" to a.id).heightIn(min = 70.dp).padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    if (a.rodando) Gira(22.dp) else if (a.estado == "fila") Ic(Icone.clock, 22.dp, Cor.t2)
    Column(Modifier.weight(1f)) { T(a.titulo, linhas = 1); if (a.estado != "pronto") TextoQueTroca(linhaDoAgente(a)) }
    when { a.vivo -> S(tempoCorrido(agora - (if (a.inicio > 0) a.inicio else a.criado)), estilo = Letra.s.coluna(), linhas = 1); a.estado == "falhou" -> Botao("Tentar", { cs.agentes.escrever(a.id, "Tente de novo, de onde parou."); cs.agentes.corrigir(a.id) }, ligado = !cs.agentes.ocupado(a.id)); else -> S(quandoTerminou(a.fim, hoje), linhas = 1) }
}

/** Um agente: o que foi pedido, o que falta, tudo o que ele fez, e a caixa para corrigir. No computador (TelaAgentesPc.kt) muda só a moldura e o lugar da caixa. */
@Composable internal fun TelaAgente(t: TelaViva, id: String = t.txt("id"), Moldura: @Composable (String, androidx.compose.foundation.lazy.LazyListScope.() -> Unit) -> Unit = { titulo, itens -> Pagina(titulo, itens = itens) }, usaCaixa: @Composable (Caixa) -> Unit = { t.UsaCaixa(it) }) {
    val cs = Conversas.de(LocalContext.current); val ag = cs.agentes; val vida = LocalLifecycleOwner.current.lifecycle; val c = t.casca; val foco = LocalFocusManager.current; val vibra = vibrador(); val hist = remember(id) { cs.aberta(id) }
    if (t.naFrente) LaunchedEffect(id) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { ag.vigiar(id) } }
    val a = ag.agente(id); if (id in ag.sumidos) { NaoExisteMais("Este agente"); return }
    // o histórico dele é uma conversa: é de lá que sai tudo o que ele fez
    if (t.naFrente && t.assentada) LaunchedEffect(id, a?.vivo) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { cs.carregar(hist, true); if (ag.agente(id)?.vivo != true) break; delay(5000) } } }
    fun manda(x: String) { ag.escrever(id, x); ag.corrigir(id) }
    var parei by remember(id) { mutableStateOf(false) } // o Desfazer só aparece depois que o servidor confirma que parou
    LaunchedEffect(ag.recado(id)) { ag.recado(id)?.let { r -> ag.esquecerRecado(id); if (parei && !r.erro) c.aviso("Agente parado", desfazer = { manda("Continue de onde parou.") }) else c.aviso(r.texto); parei = false } }
    if (a == null) { Moldura("Agente") { item { if (ag.erro.isEmpty()) Demorando { Esqueleto(4, Modifier.padding(top = 22.dp)) } else Recado(ag.erro, null, Modifier.padding(top = 22.dp)) } }; return }
    val dit = ditadoNaCaixa(t, cs, remember(id) { cs.aberta("pedido-$id") }, ::manda)
    val parar = BotaoCaixa(Icone.stop, "Parar este agente") { vibra(Vibra.MEDIO); parei = true; ag.parar(id) }
    usaCaixa(Caixa(if (a.vivo) "Corrigir este agente" else "Pedir mais a este agente", { x -> manda(x); if (!NO_COMPUTADOR) foco.clearFocus(); true }, mic = dit.mic, modo = dit.modo, botoes = if (a.vivo) listOf(parar) else listOf(BotaoCaixa(Icone.arrowsClockwise, "Rodar de novo") { manda("Faça de novo.") })))
    var tudo by remember { mutableStateOf(false) }; var pedidoInteiro by remember { mutableStateOf(false) }; var dec by remember(a.pedidoAberto(emptySet())?.id) { mutableStateOf<Boolean?>(null) }
    val feitos = remember(hist.turnos) { feitosPor(hist.turnos) }; val vistos = if (tudo) feitos else feitos.takeLast(8)
    Moldura(a.titulo.ifEmpty { "Agente" }) {
        if (a.pedido.isNotEmpty()) item("pedido") { Column(Modifier.toqueLinha(ligado = a.pedido.length > 220) { pedidoInteiro = !pedidoInteiro }) { T(a.pedido, Modifier.padding(top = 14.dp), cor = Cor.t2, linhas = if (pedidoInteiro) 60 else 5) } }
        (a.pedidoAberto(if (dec == null) ag.respondidos else emptySet()))?.let { p -> item("ok") { CartaoDePedido(when (dec) { null -> BlocoConversa.PENDENTE; true -> BlocoConversa.APROVADO; false -> BlocoConversa.NEGADO }, p.motivo, p.comando, Modifier.padding(top = 20.dp), ocupado = ag.respondendo) { sim -> dec = sim; ag.responder(a, p, sim) } } }
        if (a.resultado.isNotBlank()) item("resultado") { Cartao(Modifier.padding(top = 20.dp).surge()) { T(if (a.estado == "falhou") "Parou aqui" else "Resultado", Modifier.padding(bottom = 6.dp), Letra.t1); SelectionContainer { TextoFormatado(semMarcadores(a.resultado)) }; for (q in arquivosDo(a.resultado)) hist.arquivos[q]?.let { Box(Modifier.padding(top = 12.dp)) { UmArquivo(cs, it, hist) } } } }
        if (a.vivo && a.pedidoAberto(ag.respondidos) == null) item("agora") { // esperando o OK, quem fala é o cartão
             Row(Modifier.padding(top = 18.dp).heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { if (a.rodando) Gira(22.dp) else Ic(Icone.clock, 22.dp, Cor.t2); TextoQueTroca(if (ag.parando(id)) "Parando" else agoraDoAgente(a), Modifier.weight(1f), Letra.texto, Cor.tx) } }
        if (a.tarefas.isNotEmpty()) { item("tg") { Spacer(Modifier.height(14.dp)) }; items(a.tarefas.size, { "t$it" }, { "tarefa" }) { UmaTarefa(a.tarefas[it], a.vivo) } }
        if (feitos.isNotEmpty()) { item("fg") { Grupo("O que ele fez") }
            if (vistos.size < feitos.size) item("fm") { Box(Modifier.toqueLinha { tudo = true }.heightIn(min = 48.dp), Alignment.CenterStart) { T("Ver mais ${feitos.size - vistos.size}", estilo = Letra.forte) } }
            items(vistos, { it.k }, { "fez" }) { f -> Row(animado().fillMaxWidth().padding(vertical = 9.dp)) { S(horaDe(f.em), Modifier.width(62.dp).padding(top = 3.dp), estilo = Letra.s.coluna()); Column(Modifier.weight(1f)) { if (f.meu) S("Você corrigiu"); T(f.texto, linhas = 4); if (f.detalhe.isNotEmpty()) S(f.detalhe, linhas = 2) } } } }
        item("pe") { Column(Modifier.padding(top = 20.dp)) {
            if (a.conversaId.isNotEmpty()) LinhaLista("Conversa", modifier = Modifier.abre("chat/conversa", "id" to a.conversaId), fim = { T(a.conversa.ifEmpty { "Apagada" }, Modifier.widthIn(max = 190.dp), cor = Cor.t2, linhas = 1); Ic(Icone.caretRight, 16.dp, Cor.t2) }, aoTocar = null)
            LinhaLista("Tudo o que ele escreveu", modifier = Modifier.abre("chat/conversa", "id" to id), fim = { Ic(Icone.caretRight, 16.dp, Cor.t2) }, aoTocar = null)
            modeloDoAgente(a).let { if (it.isNotEmpty()) LinhaLista("Modelo", fim = { T(it, Modifier.widthIn(max = 230.dp), cor = Cor.t2, linhas = 1) }, aoTocar = null) }
            Permissao.entries.find { it.id == a.modo }?.let { p -> LinhaLista("Permissão", fim = { T("${p.nome}, a da conversa", Modifier.widthIn(max = 230.dp), cor = Cor.t2, linhas = 1) }, aoTocar = null) }
        } }
    }
}
@Immutable private class Fez(val k: String, val em: Long, val texto: String, val detalhe: String, val meu: Boolean)
private fun feitosPor(l: List<Turno>): List<Fez> { val out = ArrayList<Fez>(); var ult = 0L; var primeiro = true
    for (t in l) { if (t.dono) { ult = t.em ?: ult; if (!primeiro) out += Fez("d${out.size}", ult, semMarcadores(t.texto), "", true); primeiro = false; continue }
        for (b in t.blocos) when (b) { is BlocoConversa.Etapa -> { ult = b.ini.takeIf { it > 0 } ?: ult; val (n, d) = nomeDaEtapa(b); out += Fez("e${out.size}", ult, n + if (b.erro) ", e não deu certo" else "", d, false) }; is BlocoConversa.Voce -> out += Fez("v${out.size}", ult, semMarcadores(b.texto), "", true); else -> Unit } }
    return out.filter { it.em > 0 } }
