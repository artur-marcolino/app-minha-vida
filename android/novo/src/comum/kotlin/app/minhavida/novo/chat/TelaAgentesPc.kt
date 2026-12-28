package app.minhavida.novo.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.dados.Conversas
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.*

/* Agentes no computador: a lista e o agente aberto, juntos; e a mesma lista na coluna da direita. O detalhe é o do celular, com outra moldura. */

private var ultimoAberto = "" // o que ele olhava volta aberto ao voltar para a tela
private class Lista(val vivos: List<Agente>, val fim: List<Agente>) { val todos = vivos + fim }
@Composable private fun aLista(cs: Conversas): Lista? { val l = cs.agentes.lista ?: return null; val r = cs.agentes.respondidos; return remember(l, r) { val g = agruparAgentes(l, r); val falhou = g.terminados.filter { it.estado == "falhou" && System.currentTimeMillis() - it.fim < 48 * 3600_000L }; Lista(g.precisa + g.trabalhando + falhou, g.terminados - falhou.toSet()) } }

@Composable private fun LinhaDoAgentePc(a: Agente, cs: Conversas, on: Boolean, modifier: Modifier, m: MesaPc, aoTocar: () -> Unit) { val hoje = hojeAgora(); minutoAgora(); val pede = a.pedidoAberto(cs.agentes.respondidos) != null
    Row(modifier.fillMaxWidth().then(if (on) Modifier.drawBehindLinha(Cor.bu) else Modifier).toquePc(canto = 20.dp, fora = 14.dp, aoTocar = aoTocar).semantics { selected = on }.aoBotaoDireito { m.abreMenu(listOfNotNull(
        if (a.conversaId.isNotEmpty()) ItemDeMenu(Icone.chatCircle, "Abrir a conversa") { m.abreConversa(a.conversaId) } else null, if (a.conversaId.isNotEmpty()) ItemDeMenu(Icone.columns, "Conversa ao lado") { m.aoLado("chat/conversa", mapOf("id" to a.conversaId)) } else null,
        if (a.vivo) ItemDeMenu(Icone.stop, "Parar") { cs.agentes.parar(a.id); m.raiz.aviso("Agente parado", desfazer = { cs.agentes.escrever(a.id, "Continue de onde parou."); cs.agentes.corrigir(a.id) }) } else null, if (a.estado == "falhou") ItemDeMenu(Icone.arrowsClockwise, "Tentar de novo") { tentar(cs, a.id) } else null)) }
        .heightIn(min = 62.dp).padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.width(24.dp), Alignment.Center) { when { pede -> Ic(Icone.handPalm, 22.dp, Cor.ac); a.rodando -> Gira(22.dp); a.estado == "fila" -> Ic(Icone.clock, 22.dp, Cor.t2); a.estado == "falhou" -> Ic(Icone.warning, 22.dp, Cor.t2); a.estado == "pronto" -> Marca(true); else -> Ic(Icone.pause, 22.dp, Cor.t2) } }
        Column(Modifier.weight(1f)) { T(a.titulo, linhas = 1); TextoQueTroca(if (pede) "Espera o seu OK" else if (a.vivo || a.estado == "falhou") linhaDoAgente(a) else "terminou ${quandoTerminou(a.fim, hoje)}") }
        if (a.estado == "falhou") Botao("Tentar", { tentar(cs, a.id) }, ligado = !cs.agentes.ocupado(a.id), altura = 44.dp) else if (a.rodando && !pede) S(tempoCorrido(System.currentTimeMillis() - (if (a.inicio > 0) a.inicio else a.criado)), estilo = Letra.s.coluna(), linhas = 1)
    }
}
private fun tentar(cs: Conversas, id: String) { cs.agentes.escrever(id, "Tente de novo, de onde parou."); cs.agentes.corrigir(id) }
/** O fundo da linha marcada passa 14 dos lados, como o de passar o mouse. */
private fun Modifier.drawBehindLinha(c: androidx.compose.ui.graphics.Color) = drawBehind { val f = 14.dp.toPx(); drawRoundRect(c, Offset(-f, 0f), androidx.compose.ui.geometry.Size(size.width + 2 * f, size.height), androidx.compose.ui.geometry.CornerRadius(20.dp.toPx())) }

private fun LazyListScope.linhas(l: Lista, cs: Conversas, m: MesaPc, on: String, abrir: (String) -> Unit) {
    if (l.vivos.isEmpty()) item("ninguem") { T("Ninguém trabalhando agora.", Modifier.padding(top = 8.dp, bottom = 12.dp), cor = Cor.t2) }
    items(l.vivos, { it.id }, { "agente" }) { a -> LinhaDoAgentePc(a, cs, on == a.id, animado(), m) { abrir(a.id) } }
    if (l.fim.isNotEmpty()) item("terminados") { S("Terminados", animado().padding(top = 24.dp, bottom = 6.dp), estilo = Letra.sForte) }
    items(l.fim, { it.id }, { "agente" }) { a -> LinhaDoAgentePc(a, cs, on == a.id, animado(), m) { abrir(a.id) } }
}
private fun LazyListScope.semLista(cs: Conversas) { item("espera") { if (cs.agentes.erro.isEmpty()) Demorando { Esqueleto(4, altura = 62.dp) } else Recado(cs.agentes.erro) } }

/** A tela inteira: lista à esquerda, o agente aberto à direita. */
@Composable internal fun TelaAgentesPc(t: TelaViva) {
    val cs = Conversas.de(LocalContext.current); val m = t.casca.mesa ?: return; val vida = LocalLifecycleOwner.current.lifecycle; LaunchedEffect(cs) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { cs.agentes.vigiar() } }
    val l = aLista(cs); val pedido = t.txt("id"); var escolhido by remember(pedido) { mutableStateOf(pedido.ifEmpty { ultimoAberto }) }; val on = l?.todos?.let { x -> x.find { it.id == escolhido } ?: x.firstOrNull() }?.id ?: escolhido; SideEffect { if (on.isNotEmpty()) ultimoAberto = on }
    fun abrir(id: String) { escolhido = id }; val ln = Cor.ln; val bg = Cor.bg
    Row(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.width(min(480.dp, t.largura * .42f)).fillMaxHeight().drawBehind { drawLine(ln, Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx()) }.focusGroup().onPreviewKeyEvent { e -> val d = if (e.key == Key.DirectionDown) 1 else if (e.key == Key.DirectionUp) -1 else 0; val x = l?.todos
            if (d == 0 || e.type != KeyEventType.KeyDown || x.isNullOrEmpty()) false else { abrir(x[(x.indexOfFirst { it.id == on } + d).coerceIn(x.indices)].id); true } }, contentPadding = PaddingValues(start = 44.dp, end = 36.dp, top = 22.dp, bottom = 40.dp)) {
            item("titulo") { T("Agentes", Modifier.padding(bottom = 18.dp).semantics { heading() }, LETRA_H1) }; if (l == null) semLista(cs) else linhas(l, cs, m, on, ::abrir)
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (l != null && l.todos.isEmpty()) Vazio("Nenhum agente.", "Peça um trabalho longo na conversa. Ele roda sozinho e aparece aqui.", Modifier.align(Alignment.TopCenter).padding(horizontal = 32.dp).padding(top = 30.dp).widthIn(max = 640.dp).fillMaxWidth(), "Pedir na conversa") { m.abreConversa(null) }
            else if (on.isNotEmpty()) key(on) { val a = remember { Animatable(if (m.porTecla || m.calmo) 1f else 0f) }; LaunchedEffect(Unit) { a.animateTo(1f, some(180)) }; var cx by remember { mutableStateOf<Caixa?>(null) }
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 6.dp.toPx() }) {
                    TelaAgente(t, on, { titulo, itens -> LazyColumn(Modifier.fillMaxSize(), rememberLazyListState(), PaddingValues(top = 22.dp, bottom = 130.dp, start = 32.dp, end = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) { item("titulo") { T(titulo, Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(end = if (t.largura < 1300.dp) 60.dp else 0.dp).semantics { heading() }, LETRA_H1.copy(fontSize = 40.sp, lineHeight = 48.sp)) }; NaLargura(this).itens() } }) { SideEffect { cx = it } }
                }
                Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(110.dp).background(Brush.verticalGradient(0f to bg.copy(alpha = 0f), .6f to bg, 1f to bg)))
                cx?.let { Box(Modifier.align(Alignment.BottomCenter).padding(start = 32.dp, end = 32.dp, bottom = 24.dp).widthIn(max = 640.dp).fillMaxWidth()) { CaixaPc(t, it) } }
            }
        }
    }
}
@Composable private fun Estreito(i: LazyItemScope, f: @Composable LazyItemScope.() -> Unit) { Box(Modifier.widthIn(max = 640.dp).fillMaxWidth()) { i.f() } }
/** Cada linha ocupa no máximo 640, no meio, sem que o conteúdo precise saber disso. */
private class NaLargura(private val s: LazyListScope) : LazyListScope by s {
    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) = s.item(key, contentType) { Estreito(this, content) }
    override fun items(count: Int, key: ((index: Int) -> Any)?, contentType: (index: Int) -> Any?, itemContent: @Composable LazyItemScope.(index: Int) -> Unit) = s.items(count, key, contentType) { i -> Estreito(this) { itemContent(i) } }
}

/** Na coluna da direita: só a lista. Tocar abre o agente ali mesmo, com volta. */
@Composable internal fun AgentesAoLado(t: TelaViva) { val cs = Conversas.de(LocalContext.current); val m = t.casca.mesa ?: return; val l = aLista(cs)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 28.dp)) { if (l == null) semLista(cs) else linhas(l, cs, m, "") { t.ir("chat/agente", "id" to it) }
        item("todos") { Box(Modifier.padding(top = 8.dp).fillMaxWidth().toquePc(canto = 20.dp, fora = 14.dp) { m.trocar("chat/agentes") }.heightIn(min = 48.dp), Alignment.CenterStart) { T("Ver todos os agentes", cor = Cor.t2) } } }
}
@Composable internal fun AgenteAoLado(t: TelaViva) = TelaAgente(t, Moldura = { titulo, itens -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 110.dp)) { item("titulo") { T(titulo, Modifier.semantics { heading() }, Letra.t1) }; itens() } })
