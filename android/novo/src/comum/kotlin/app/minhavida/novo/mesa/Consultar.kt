package app.minhavida.novo.mesa

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.*
import app.minhavida.novo.quadro.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*
import androidx.compose.foundation.lazy.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.minhavida.novo.pc.*

/* Tudo o que não está no centro da Mesa: agentes, arquivos, agenda e respostas numa tela só, na ordem em que chegaram, com a hora e um título que diz o que é. E a peça aberta. */

private class UmaLinha(val id: String, val em: Long, val p: PecaDaMesa?, val f: FalaDaMesa?, val procura: String)
@Composable internal fun TelaConsultar(t: TelaViva) = ComRobos { val cs = Conversas.de(LocalContext.current); PalcoDaLeitura(t, cs) { est, m -> val lei = est.leitura; val casca = t.casca; val hoje = hojeAgora(); val dens = LocalDensity.current
    VigiaSozinha(est); var tipo by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(t.txt("tipo").ifEmpty { "RESPOSTAS" }) }; val c = Consulta.entries.find { it.name == tipo } ?: Consulta.RESPOSTAS; val busca by remember { derivedStateOf { t.escrito.text.toString().trim() } }
    val a = lei.aviso; t.UsaCaixa(Caixa("Buscar em tudo", simples = true, lupa = true, linha = a?.let { LinhaCaixa(it.texto, if (it.desfaz) "Desfazer" else null) { lei.semAviso(); lei.desfaz() } }, modo = if (est.sel.isNotEmpty()) ModoCaixa("escolhido", 76.dp) { BarraDoEscolhido(m, casca) { x -> if (lei.manda(x, null) { lei.avisa(it) }) voltaAMesa(casca) } } else null))
    val s = est.sel.size; t.UsaAlto(AltoDaTela(esquerda = if (s > 0) BotaoAlto(Icone.x, "Soltar") { est.soltaTudo() } else null, meio = { T(if (s == 0) "Consultar" else if (s == 1) "1 escolhida" else "$s escolhidas", Modifier.weight(1f).align(Alignment.CenterVertically).padding(start = 12.dp).semantics { heading() }, if (s == 0) Letra.al else Letra.forte, linhas = 1) })); t.AoVoltar(s > 0) { est.soltaTudo(); true }
    BarrasAVista(t, est); val pede = lei.pede; t.UsaLinhaPresa(if (pede.isEmpty()) null else ({ LinhaQuePede(lei, pede, !casca.barraCaixa) { folhaDoQueEspera(t, cs, est) { lei.mostraGrande(it); voltaAMesa(casca) } } }))
    fun linhaDe(p: PecaDaMesa) = UmaLinha(p.id, p.em, p, null, listOf(p.diz, p.titulo, p.resumo, lei.frente(p.frente)?.nome.orEmpty(), p.dono?.titulo.orEmpty(), p.conteudo.txt("texto"), consultaDe(p)?.nome.orEmpty()).joinToString(" "))
    fun linhaDe(f: FalaDaMesa) = UmaLinha(f.peca, f.em, null, f, listOf(f.titulo, f.texto, f.resposta, lei.frente(f.frente)?.nome.orEmpty(), f.conversa.titulo, "Respostas").joinToString(" "))
    val pecas = est.rede.pecas; val falas = est.rede.falas; val linhas = remember(pecas, falas, est.rede.frentes, c, busca) { if (busca.isEmpty()) (if (c == Consulta.RESPOSTAS) lei.respostas().map(::linhaDe) else lei.lista(c).map(::linhaDe)) else (Consulta.entries.filter { it != Consulta.RESPOSTAS }.flatMap(lei::lista).map(::linhaDe) + lei.respostas().map(::linhaDe)).filter { achaNaMesa(busca, it.procura) }.sortedByDescending { it.em } }
    val trab = if (busca.isEmpty() && c == Consulta.AGENTES) lei.trabalhando() else emptyList(); val lista = rememberLazyListState(); LaunchedEffect(c, busca) { lista.scrollToItem(0) }; LaunchedEffect(lista) { snapshotFlow { lista.canScrollForward }.collect { if (!it && t.naFrente) casca.barras(true) } }
    if (m.id != null) LaunchedEffect(Unit) { while (true) { withFrameNanos { }; val h = m.raiz?.size?.height ?: 0; val v = if (m.dedo.y < 130 * dens.density) -8f else if (m.dedo.y > h - 170 * dens.density && m.alvo?.o != Solta.BARRA) 8f else 0f; if (v != 0f) { lista.scrollBy(v * dens.density / 2); m.leva(m.dedo) } } }
    val topo = topoDaTela(); val dias = linhas.groupBy { diaDaMesa(it.em, hoje) }
    LazyColumn(Modifier.fillMaxSize().imePadding(), lista, PaddingValues(start = 24.dp, end = 24.dp, top = topo + 66.dp, bottom = rodape() + with(dens) { (casca.caixaPx + casca.presaPx).toDp() } + 40.dp)) {
        item("tipos", "tipos") { val anda = rememberScrollState(); LaunchedEffect(c, anda.maxValue) { if (anda.maxValue in 1 until Int.MAX_VALUE) anda.animateScrollTo(anda.maxValue * c.ordinal / (Consulta.entries.size - 1)) }; Row(Modifier.layout { me, k -> val f = 24.dp.roundToPx(); val p = me.measure(k.copy(minWidth = k.maxWidth + 2 * f, maxWidth = k.maxWidth + 2 * f)); layout(k.maxWidth, p.height) { p.place(-f, 0) } }.naoPuxaMenu().horizontalScroll(anda).padding(horizontal = 24.dp, vertical = 2.dp).semantics { selectableGroup() }, Arrangement.spacedBy(6.dp)) { for (x in Consulta.entries) key(x) { val on = busca.isEmpty() && x == c; Box(Modifier.toque(x.nome) { t.escreve(""); tipo = x.name }.semantics { selected = on }.height(48.dp).background(if (on) Cor.tx else Cor.bu, CircleShape).padding(horizontal = 12.dp), Alignment.Center) { T(x.nome, estilo = (if (on) Letra.forte else Letra.texto).copy(fontSize = 16.sp), cor = if (on) Cor.bg else Cor.tx, linhas = 1) } } } }
        if (trab.isNotEmpty()) { item("trab", "dia") { Dia("${trab.size} trabalhando") }; items(trab, { "t:" + it.id }, { "trab" }) { p -> QuemTrabalha(t, est, p) } }
        if (linhas.isEmpty() && trab.isEmpty()) item("nada", "nada") { S(if (busca.isNotEmpty()) "Nada com “$busca”." else "Nada por aqui ainda.", Modifier.padding(top = 28.dp)) }
        for ((dia, l) in dias) { item("d:$dia", "dia") { Dia(dia) }; items(l, { it.id }, { if (it.f != null) "fala" else "peca" }) { x -> LinhaDaConsulta(est, m, x) { x.f?.let { abreConversaDaMesa(t, it.conversa.id) } ?: t.ir("chat/peca", "id" to x.id) } } }
    }
    val bg = Cor.bg; val vista by animateFloatAsState(if (casca.barraAlto || s > 0) 1f else 0f, some(200), label = "alto"); Spacer(Modifier.fillMaxWidth().height(topo + 70.dp).graphicsLayer { translationY = -(1 - vista) * 70 * density }.drawBehind { drawRect(Brush.verticalGradient(0f to bg, .84f to bg, 1f to bg.copy(alpha = 0f))) })
    NaMao(m) { id, _ -> Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { if (!ehFala(id)) Miniatura(est, est.peca(id)); T(est.nome(id), estilo = Letra.texto.copy(lineHeight = 22.sp), linhas = 3) } }
} }
@Composable private fun Dia(texto: String) = T(texto, Modifier.padding(top = 20.dp, bottom = 2.dp).semantics { heading() }, Letra.t1)
/** Enquanto a Mesa não está montada por baixo, quem pergunta ao servidor é esta tela. */
@Composable private fun VigiaSozinha(est: EstadoDaMesa) { val vida = LocalLifecycleOwner.current.lifecycle; LaunchedEffect(est) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { val v = est.leitura.vigia; v.lock(); try { est.rede.vigiar(est.tela) { est.chegou(it) } } finally { v.unlock() } } } }
@Composable private fun Miniatura(est: EstadoDaMesa, p: PecaDaMesa?) = Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Cor.bu), Alignment.Center) { if (p?.tipo == "agente") RoboPequeno(p.conteudo.txt("cor"), p.conteudo.txt("oficio"), "parado", 30.dp) else if (p != null && p.conteudo.txt("tipo").startsWith("image/")) Foto(est.cs, p.conteudo.txt("arquivo"), "", Modifier.fillMaxSize(), androidx.compose.ui.layout.ContentScale.Crop) else Ic(iconeDaPeca(p), 22.dp, Cor.pl) }
/** O título diz o que é; embaixo, a pergunta dele (nas respostas), a frente e a hora. */
@Composable private fun LinhaDaConsulta(est: EstadoDaMesa, m: Leva, x: UmaLinha, aoTocar: () -> Unit) { val lei = est.leitura; val sel = x.id in est.sel; val alvo = m.alvo?.id == x.id; val nova = x.f?.vista == false || x.p?.vista == false; val f = lei.frente(x.f?.frente ?: x.p?.frente.orEmpty()); val titulo = x.f?.titulo?.ifEmpty { null } ?: x.p?.diz ?: "Resposta"; val hora = horaDaMesa(x.em); val na = m.id == x.id; val ac = Cor.ac; val pl = Cor.pl; val sf = Cor.sf
    Row(Modifier.fillMaxWidth().segura(m, x.id, listOfNotNull(titulo, x.f?.texto?.let { "você perguntou: ${semMarcadores(it).take(120)}" }, f?.nome, hora, if (nova) "nova" else null).joinToString(", "), aoTocar = aoTocar).graphicsLayer { alpha = if (na) .28f else 1f }.drawBehind { if (sel || alvo) { val q = 12.dp.toPx(); val r = CornerRadius(22.dp.toPx()); drawRoundRect(sf, Offset(-q, 0f), Size(size.width + 2 * q, size.height), r); drawRoundRect(if (sel) ac else pl, Offset(-q, 0f), Size(size.width + 2 * q, size.height), r, style = androidx.compose.ui.graphics.drawscope.Stroke(2.5f * density)) } }.heightIn(min = 64.dp).padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        if (x.p != null) Miniatura(est, x.p)
        Column(Modifier.weight(1f)) { T(titulo, estilo = (if (nova) Letra.forte else Letra.texto).copy(lineHeight = 22.sp), linhas = 3); if (x.f != null) S("“${compacta(semMarcadores(x.f.texto)).ifEmpty { "Anexo" }}”", Modifier.padding(top = 1.dp), linhas = 2, estilo = Letra.s.copy(lineHeight = 20.sp))
            Row(Modifier.padding(top = 3.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { if (f != null) { Sinal(f, 20.dp); S(f.nome, Modifier.weight(1f, false), linhas = 1, estilo = Letra.sForte) }; S((if (x.p?.estado == "nao_deu") "Não deu certo, " else "") + hora, linhas = 1) } }
        if (lei.fixada(x.id)) Ic(Icone.pushPinF, 18.dp, Cor.pl)
    } }
@Composable private fun QuemTrabalha(t: TelaViva, est: EstadoDaMesa, p: PecaDaMesa) { val c = p.conteudo; val n = c.longo("de"); val i = c.longo("passo"); val mao = p.tipo == "passo"
    Row(Modifier.fillMaxWidth().then(if (mao) Modifier else Modifier.toqueLinha("${p.diz}, trabalhando") { t.ir("chat/agente", "id" to c.txt("agente")) }).heightIn(min = 80.dp).padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { if (mao) CirculoIcone(Icone.desktop) else RoboPequeno(c.txt("cor"), c.txt("oficio"), "trabalhando", 40.dp)
        Column(Modifier.weight(1f)) { T(p.diz, estilo = Letra.forte.copy(lineHeight = 22.sp), linhas = 3); FrenteEscrita(est.leitura.frente(p.frente), 20.dp, cor = Cor.t2); S((if (n > 1) "Passo $i de $n: " else "") + (if (mao) p.resumo else fraseDoAgente(p)).let { if (n > 1) it.replaceFirstChar { x -> x.lowercase() } else it }, linhas = 2, estilo = Letra.s.copy(lineHeight = 20.sp)) }
        if ("parar" in p.acoes) Botao("Parar", { est.para(p); est.leitura.avisa("Parado: ${p.diz.take(34)}") }, lado = 18.dp) } }

/** Uma coisa aberta: título, de que frente é e o conteúdo inteiro. A caixa já fala com a conversa dela. */
@Composable internal fun TelaDaPeca(t: TelaViva) = ComRobos { val cs = Conversas.de(LocalContext.current); val id = t.txt("id"); PalcoDaLeitura(t, cs) { est, m -> val lei = est.leitura; val casca = t.casca; val dens = LocalDensity.current
    VigiaSozinha(est); val grupo = ehGrupo(id); val p = if (grupo) null else est.peca(id); val l = est.lugares[id]; LaunchedEffect(id, p != null) { lei.viu(id) }
    val f = lei.frenteDeId(id); val dono = lei.donoDe(id); CaixaDaLeitura(t, cs, est, m, dono?.let { f to it }); val fixa = lei.fixada(id); t.UsaAlto(AltoDaTela(if (p == null && !grupo) emptyList() else listOf(BotaoAlto(if (fixa) Icone.pushPinF else Icone.pushPin, if (fixa) "Soltar da mesa" else "Fixar na mesa") { lei.fixar(listOf(id)); if (grupo) t.voltar() })))
    val pede = lei.pede.filter { it.peca != id }; t.UsaLinhaPresa(if (pede.isEmpty()) null else ({ LinhaQuePede(lei, pede, !casca.barraCaixa) { folhaDoQueEspera(t, cs, est) { lei.mostraGrande(it); voltaAMesa(casca) } } }))
    if (p == null && l?.de == null) { if (est.rede.lida) NaoExisteMais("Esta peça"); return@PalcoDaLeitura }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = topoDaTela() + 72.dp, bottom = rodape() + with(dens) { (casca.caixaPx + casca.presaPx).toDp() } + 40.dp)) {
        T(est.nome(id), Modifier.semantics { heading() }, Letra.al.copy(lineHeight = 37.sp))
        if (dono != null && !grupo) Row(Modifier.padding(top = 4.dp, bottom = 12.dp).toque("Abrir a conversa ${f?.nome ?: dono.titulo}", .98f) { abreConversaDaMesa(t, dono.id) }.heightIn(min = 48.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Sinal(f); T(f?.nome ?: dono.titulo, Modifier.weight(1f, false), Letra.sForte, Cor.pl, 1); S(quandoDaMesa(p!!.em, hojeAgora()), linhas = 1); Ic(Icone.caretRight, 14.dp, Cor.t2) } else S("${l?.de?.size ?: 1} coisas", Modifier.padding(top = 8.dp, bottom = 20.dp))
        if (p != null) Conteudo(est, p, Tam.G, false) else Column(verticalArrangement = Arrangement.spacedBy(18.dp)) { val ps = l!!.de!!; if (ps.none(::ehFala)) Juntas(est, l, false, { lei.separa(id); t.voltar() }) else { for (x in ps) key(x) { T(est.nome(x), estilo = Letra.t1); if (ehFala(x)) TextoFormatado(est.rede.falas.find { it.peca == x }?.resposta.orEmpty().let(::semMarcadores)) else est.peca(x)?.let { Conteudo(est, it, Tam.M, false) } }; Botao("Separar", { lei.separa(id); t.voltar() }) } }
    } } }
