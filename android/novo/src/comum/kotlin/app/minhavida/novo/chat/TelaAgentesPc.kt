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

/* Agentes na coluna da direita do computador: a lista curta e o agente aberto. A tela inteira é o Quadro (quadro/TelaQuadroPc.kt). */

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

/** Na coluna da direita: só a lista. Tocar abre o agente ali mesmo, com volta. */
@Composable internal fun AgentesAoLado(t: TelaViva) { val cs = Conversas.de(LocalContext.current); val m = t.casca.mesa ?: return; val l = aLista(cs)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 28.dp)) { if (l == null) semLista(cs) else linhas(l, cs, m, "") { t.ir("chat/agente", "id" to it) }
        item("todos") { Box(Modifier.padding(top = 8.dp).fillMaxWidth().toquePc(canto = 20.dp, fora = 14.dp) { m.trocar("chat/agentes") }.heightIn(min = 48.dp), Alignment.CenterStart) { T("Ver todos os agentes", cor = Cor.t2) } } }
}
@Composable internal fun AgenteAoLado(t: TelaViva) = TelaAgente(t, Moldura = { titulo, itens -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 110.dp)) { item("titulo") { T(titulo, Modifier.semantics { heading() }, Letra.t1) }; itens() } })
