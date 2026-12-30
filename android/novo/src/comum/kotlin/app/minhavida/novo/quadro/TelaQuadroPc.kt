package app.minhavida.novo.quadro

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.Demorando
import app.minhavida.novo.pc.BotaoPc
import app.minhavida.novo.pc.aoBotaoDireito
import app.minhavida.novo.pc.mesa
import app.minhavida.nucleo.*

/* COMPUTADOR. As cinco colunas lado a lado, separadas por um fio, com o robô grande. Arrastar com o mouse; o agente aberto fica na coluna da direita. */

@Composable internal fun TelaQuadroPc(t: TelaViva) {
    val mesa = t.casca.mesa; if (mesa == null || t.largura < 760.dp) return TelaQuadro(t) // janela estreita: uma coluna por vez, como no celular
    val q = rememberQuadro(t); val ag = q.ag; val c = t.casca; val vibra = vibrador(); val agora = System.currentTimeMillis(); val qd = lerQuadro(t, q) { ColunaDoQuadro.FAZENDO } // as cinco estão à vista: não precisa contar quem começou
    val on = mesa.painel?.coluna?.tela?.takeIf { it.id == "chat/agente" }?.txt("id").orEmpty()
    fun abrir(id: String) { if (on == id) mesa.fechaPainel() else mesa.telaNoPainel("chat/agente", mapOf("id" to id), if (mesa.larg > 2600f) 560f else 460f) }
    // um aviso, a busca ou a paleta pediram um agente: abre ao lado
    val pedido = t.txt("id"); LaunchedEffect(pedido) { if (pedido.isNotEmpty() && on != pedido) abrir(pedido) }

    var anotando by remember { mutableStateOf(false) }
    t.UsaCaixa(if (anotando) Caixa("Anotar uma ideia", { x -> q.anotar(x); anotando = false; true }, botoes = listOf(BotaoCaixa(Icone.x, "Deixar para depois") { anotando = false })) else Caixa("Pedir algo novo", { x -> q.pedir(x); true }))
    val arr = rememberArrasto(); arr.largura = 160.dp; arr.alto = 8.dp; arr.fim = .8f; arr.vibra = vibra; arr.pode = { !mesa.temCamada }; val fila = arr.ordem ?: qd.fila.map { it.id }
    arr.onde = { p, u -> val k = arr.alvos.entries.find { (_, l) -> arr.lugar(l)?.let { p.x >= it.left && p.x < it.right } == true }?.key; if (k == null) null else if (k == ColunaDoQuadro.FILA && u.coluna == k) naFila(arr, u, p, qd.fila.map { it.id }) else Destino(k) }
    arr.solta = { u, d -> soltar(q, u, d, arr.ordem, qd.fila.map { it.id }) }

    val coluna = (t.largura - 88.dp) / 5 - 40.dp; val m = medidaPc(coluna); val lado = if (coluna < 380.dp) 13.dp else 20.dp; val ln = Cor.ln
    ComRobos { CompositionLocalProvider(LocalArrasto provides arr) { Box(Modifier.fillMaxSize().levaRobos(arr)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            T("Quadro", Modifier.padding(start = 20.dp, top = 22.dp).heightIn(min = 60.dp).semantics { heading() }, Letra.h.copy(fontSize = 44.sp, lineHeight = 54.sp))
            Row(Modifier.fillMaxWidth().weight(1f).padding(top = 22.dp).drawBehind { for (i in 1..4) { val x = size.width / 5 * i; drawLine(ln, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx()) } }) { for ((k, col) in ColunaDoQuadro.entries.withIndex()) {
                val l = qd.um(col, ag, agora).let { l -> if (col == ColunaDoQuadro.FILA && arr.ordem != null) l.sortedBy { fila.indexOf(it.agente?.id) } else l }; val leva = arr.item; val vai = leva?.let { podeIr(it.coluna, it.estado) }?.takeIf { it.first == col }; val alvo = vai != null && arr.destino.let { it != null && it.pos < 0 && it.coluna == col }
                val claro by animateFloatAsState(if (leva != null && vai == null) .55f else 1f, some(), label = "claro")
                Column(Modifier.weight(1f).fillMaxHeight().onPlaced { arr.alvos[col] = it }.padding(horizontal = lado).cascata(k)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { val chama = col == ColunaDoQuadro.VOCE && l.isNotEmpty()
                        T(col.nome, (if (chama) Modifier.offset(x = (-6).dp).background(Cor.ac, RoundedCornerShape(15.dp)).padding(start = 13.dp, end = 13.dp, top = 1.dp, bottom = 2.dp) else Modifier).semantics { heading(); contentDescription = "${col.nome}: ${if (l.isEmpty()) "nenhum" else l.size.toString()}" }, Letra.t1, if (chama) Cor.on else if (l.isEmpty()) Cor.t2 else Cor.tx, 1); Spacer(Modifier.weight(1f))
                        if (col == ColunaDoQuadro.IDEIAS) BotaoPc(Icone.plus, "Anotar uma ideia", Modifier.background(Cor.bu, CircleShape), tamanho = 20.dp) { anotando = true; t.focaCaixa() }
                        if (col == ColunaDoQuadro.FAZENDO) Juntos(ag, qd, curto = m.pilha)
                    }
                    Spacer(Modifier.height(14.dp)); LugarDeSoltar(vai?.second, alvo)
                    LazyColumn(Modifier.weight(1f).fillMaxWidth().graphicsLayer { alpha = claro; clip = false }, contentPadding = PaddingValues(top = 2.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(m.espaco)) {
                        if (ag.lista == null && l.isEmpty()) { if (k == 0 || ag.erro.isEmpty()) item("espera") { if (ag.erro.isEmpty()) Demorando { Esqueleto(3, altura = 96.dp) } else Recado(ag.erro) } }
                        else { if (k == 0 && ag.erro.isNotEmpty()) item("rede") { Recado("Sem falar com o servidor. Isto é o que eu tinha.", apagado = true) }
                            if (col == ColunaDoQuadro.FAZENDO && qd.vazio) item("vazio") { ColunaVazia(col, animado()) } }
                        items(l, { it.chave }, { it.coluna }) { u -> CartaoDoQuadro(u, q, fila, m, agora, animado(Modifier.aoBotaoDireito { q.menu(u, fila) }), marcado = u.agente != null && u.agente.id == on) { u.agente?.let { abrir(it.id) } } }
                    }
                }
            } }
        }
        RoboNoAr(arr)
    } } }
}
/** A coluna que recebe abre um lugar com o verbo, no alto. */
@Composable private fun LugarDeSoltar(m: Mover?, alvo: Boolean) { val h by animateDpAsState(if (m != null) 104.dp else 0.dp, muda(), label = "lugar"); var visto by remember { mutableStateOf(m) }; if (m != null) visto = m; if (h == 0.dp) return; val c = if (alvo) Cor.ac else Cor.tr
    Box(Modifier.fillMaxWidth().height(h).clipToBounds().padding(bottom = 18.dp).then(if (alvo) Modifier.background(Cor.sf, RoundedCornerShape(26.dp)) else Modifier).drawBehind { val e = (if (alvo) 2.5f else 2f).dp.toPx(); if (size.height > e) drawRoundRect(c, Offset(e / 2, e / 2), Size(size.width - e, size.height - e), CornerRadius(26.dp.toPx()), Stroke(e)) }, Alignment.Center) { T("Solte para ${visto?.solte.orEmpty()}", estilo = Letra.forte, cor = if (alvo) Cor.ac else Cor.t2, linhas = 1) } }
