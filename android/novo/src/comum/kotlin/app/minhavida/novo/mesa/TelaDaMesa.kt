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
import kotlinx.coroutines.sync.withLock
import kotlin.math.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.minhavida.novo.pc.*
import kotlinx.serialization.json.JsonObject

/** A Mesa (docs/nativo/MESA.md). No computador, consultar, a conversa e a mesa (MesaNoPc.kt); no celular, MesaDeLer.kt. */
@Composable internal fun TelaDaMesa(t: TelaViva, pc: Boolean = false) {
    val cs = Conversas.de(LocalContext.current); val casca = t.casca
    // o interruptor de Ajustes: desligada aqui ou em outro aparelho, volta a tela de conversa
    LaunchedEffect(cs) { snapshotFlow { cs.mesa.ligada }.collect { if (!it) casca.trocar("chat/inicio") } }
    if (!pc && !NO_COMPUTADOR) return ComRobos { MesaDeLer(t, cs) }
    DisposableEffect(t) { t.firme = true; onDispose { t.firme = false } }
    if (!pc) return ComRobos { MesaNoCelular(t, cs) }
    BoxWithConstraints(Modifier.fillMaxSize()) { ComRobos { MesaNoPc(t, cs, maxWidth.value) } }
}

/** O que mantém a Mesa viva enquanto está à vista, igual nas duas telas. */
@Composable internal fun VidaDaMesa(t: TelaViva, cs: Conversas, est: EstadoDaMesa) { val vida = LocalLifecycleOwner.current.lifecycle; val casca = t.casca
    est.recado = { if (est.ler) est.leitura.avisa(it) else casca.aviso(it) }
    LaunchedEffect(est) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { launch { while (true) { cs.lerStatus(); delay(120_000) } }; launch { cs.porta.ler() }; launch { cs.lerPref() }; if (est.ler) est.leitura.vigia.withLock { est.rede.vigiar(est.tela) { est.chegou(it) } } else est.rede.vigiar(est.tela) { est.chegou(it) } } }
    LaunchedEffect(est) { snapshotFlow { est.rede.pecas to est.rede.lida }.collect { est.chegou(null); est.lembraAtual() } }
    val cv = est.atual; if (cv != null) { DisposableEffect(cv) { cs.aVista += cv; onDispose { cs.sairDaTela(cv) } }; LaunchedEffect(cv) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { cs.vigiar(cv) } }
        LaunchedEffect(cv) { snapshotFlow { cv.execucao == null }.drop(1).collect { if (it) est.rede.jaMudou() } } // a resposta acabou: a peça dela não espera a próxima volta
        LaunchedEffect(cv.recado) { cv.recado?.let { r -> cv.recado = null; casca.aviso(r.texto) } } }
    val cx = est.caixa; LaunchedEffect(cx.recado) { cx.recado?.let { r -> cx.recado = null; casca.aviso(r.texto) } }
    LaunchedEffect(cx.foiPara) { cx.foiPara?.let { cx.foiPara = null; est.voltaPara(it); est.rede.jaMudou() } }
    // o rascunho sobrevive a fechar o app, como em qualquer conversa; durante o ditado quem escreve é a voz
    LaunchedEffect(cx) { if (t.escrito.text.isEmpty() && cx.texto.isNotEmpty()) t.escreve(cx.texto); snapshotFlow { t.escrito.text.toString() }.collect { if (cx.ditado == null && est.mandando == null) cx.escrever(it) } }
    LaunchedEffect(cx) { var antes = false; snapshotFlow { cx.ditado != null }.collect { if (antes && !it) t.escreve(cx.texto); antes = it } }
    if (cs.porta.ligada && cs.una && !est.ler) LaunchedEffect(cx) { val o = Olhadas(); snapshotFlow { t.escrito.text.toString() }.collectLatest { x -> if (x.isBlank()) o.deve("") else { delay(400); if (est.sel.isEmpty() && o.deve(x)) cs.porta.olhar(x.trim()) } } }
    val lev = est.atual?.let { cs.porta.levadas[it.id] }
    if (lev?.espera == true) LaunchedEffect(lev.fala, est.respondendo) { while (true) { app.minhavida.dados.Ritmo.pausa(1500); val n = cs.porta.conferir(lev) ?: continue; if (!n.espera) { n.conversa?.let { est.voltaPara(it.id) }; break } } }
}
/** Uma fala sai da caixa. Se não deu, o texto volta para ela. */
internal fun mandaDaCaixa(t: TelaViva, est: EstadoDaMesa, texto: String): Boolean { if (est.caixa.anexos.any { it.estado == Anexo.Estado.ENVIANDO }) { t.casca.aviso("Espere os anexos subirem."); return false }
    return est.manda(texto) { m -> t.casca.aviso(m); if (t.escrito.text.isEmpty()) t.escreve(texto) } }
/** A linha de cima da caixa: sem conexão, a dúvida do assunto, ou para onde a fala foi. */
@Composable internal fun linhaDaMesa(t: TelaViva, cs: Conversas, est: EstadoDaMesa): LinhaCaixa? {
    val duvida = if (cs.porta.ligada) cs.porta.duvidas.lastOrNull() else null; val lev = est.atual?.let { cs.porta.levadas[it.id] }; val ir = { id: String -> est.voltaPara(id); est.rede.jaMudou() }
    est.presa?.let { x -> val c = cs.aberta(x.conversa, x.gaveta); val so = x.texto.trim().ifEmpty { "anexos" }
        return if (x.parada) LinhaCaixa("Não enviada: $so", "Tentar", cor = true, fechar = { cs.desistirDoEnvio(c) { if (t.escrito.text.isEmpty()) t.escreve(c.texto) } }) { cs.mandarDeNovo(c) } else LinhaCaixa(if (x.semRede) "Sai quando a rede voltar: $so" else "Enviando: $so", if (x.semRede) "Tentar" else null) { cs.mv.sincronizarLogo(0); cs.mandarDeNovo(c) } }
    return if (est.rede.semRede) LinhaCaixa("Sem conexão", "Tentar") { cs.mv.sincronizarLogo(0); est.rede.jaMudou() } else if (duvida != null) LinhaCaixa(linhaDaPorta(duvida)!!, "Escolher", cor = true) { folhaDoAssunto(t.casca, cs, duvida, ir) } else linhaDaPorta(lev)?.let { LinhaCaixa(it, "Trocar") { folhaDoAssunto(t.casca, cs, lev!!, ir) } }
}
/** Abrir uma peça por inteiro: o agente, o arquivo ou a conversa em que ela nasceu. Nulo: não há aonde ir. */
internal fun abridorDaPeca(t: TelaViva, cs: Conversas, p: PecaDaMesa): (() -> Unit)? { val m = t.casca.mesa; val c = p.conteudo; val dono = p.dono?.id.orEmpty()
    fun vai(id: String, vararg x: Pair<String, String>) { if (m != null) m.telaNoPainel(id, x.toMap()) else t.ir(id, *x) }
    val fotos = imagensDaPeca(p); if (fotos.isNotEmpty()) return { abreImagens(t, cs, fotos, 0) }
    return when { c.txt("agente").isNotEmpty() -> ({ vai("chat/agente", "id" to c.txt("agente")) }); c.txt("arquivo").isNotEmpty() && dono.isNotEmpty() -> ({ if (m != null) desviosDaMesa(m, "chat/arquivo", mapOf("c" to dono, "id" to c.txt("arquivo")), null) else t.ir("chat/arquivo", "c" to dono, "id" to c.txt("arquivo")) })
        p.tipo == "compromisso" -> ({ t.casca.areas.find { it.id == "agenda" }?.let { a -> t.casca.trocar(a.inicio) }; Unit }); dono.isNotEmpty() -> ({ vai("chat/conversa", "id" to dono) }); else -> null } }
internal fun imagensDaPeca(p: PecaDaMesa): List<JsonObject> = if (p.tipo != "arquivo") emptyList() else (p.conteudo["arquivos"].lista()?.mapNotNull { it.obj() } ?: listOf(p.conteudo)).filter { it.txt("tipo").startsWith("image/") }
/** Elas abrem sozinhas, sem a conversa de onde vieram: a peça já traz nome, tipo e tamanho de cada uma. */
internal fun abreImagens(t: TelaViva, cs: Conversas, l: List<JsonObject>, i: Int) { val m = t.casca.mesa; val q = l.map { objeto("id" to it.txt("arquivo"), "nome" to it.txt("nome"), "tipo" to it.txt("tipo"), "tamanho" to it.longo("tamanho")) }; if (m != null) abrirImagens(m, cs, q.map(::arquivoDe), i, true) else t.ir("chat/imagens", "l" to json(q).toString(), "i" to i) }
internal fun abreConversaDaMesa(t: TelaViva, id: String) { val m = t.casca.mesa; if (m != null) m.telaNoPainel("chat/conversa", mapOf("id" to id)) else t.ir("chat/conversa", "id" to id) }

@Composable internal fun RoboDoAssunto(est: EstadoDaMesa, a: Assunto, largura: Dp) = RoboPequeno(if (a.id.isEmpty()) "ardosia" else Robo.corDoId(a.id), if (a.id.isEmpty()) "chaleira" else Robo.oficioDe(a.titulo), if (est.trabalhando.any { it.dono?.id.orEmpty() == a.id }) "trabalhando" else "parado", largura)
/** O que ele provavelmente quer dizer agora. Só vão ao Claude quando ele toca. */
internal fun EstadoDaMesa.sugestoes(): List<String> { val s = sel; val p = s.singleOrNull()?.let(::peca); return when {
    s.size > 1 -> listOf("Compara as duas", "Guarda as duas"); s.size == 1 && lugares[s[0]]?.de != null -> listOf("Separa"); p == null -> if (visiveis.isEmpty()) listOf("Como está meu dia?") else listOf("Como está meu dia?", "O que me espera?")
    p.tipo == "texto" -> listOf("Deixa mais curto", "Refaz isso"); p.tipo == "numero" -> listOf("Refaz isso", "Explica isso"); p.tipo == "agente" && p.fazendo -> listOf("Como está isso?"); p.tipo == "arquivo" -> listOf("Resume isso"); else -> listOf("Guarda isso") } }

/* ---------- partes que as duas telas usam ---------- */
@Composable internal fun Sugestao(texto: String, alto: Dp, aoTocar: () -> Unit) { val tr = Cor.tr; Box(Modifier.toque(null, aoTocar = aoTocar).height(alto).drawBehind { drawRoundRect(tr, Offset(.75f * density, .75f * density), Size(size.width - 1.5f * density, size.height - 1.5f * density), CornerRadius(size.height / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f * density)) }.padding(horizontal = 16.dp), Alignment.Center) { T(texto, estilo = Letra.texto.copy(fontSize = 16.sp), linhas = 1) } }
@Composable internal fun Desfazer(est: EstadoDaMesa, alto: Dp, max: Dp) { val h = est.passado.lastOrNull() ?: return
    Row(Modifier.toque("Desfazer: ${h.rot}") { est.desfaz() }.height(alto).widthIn(max = max).background(Cor.bu, CircleShape).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ic(Icone.arrowUUpLeft, 18.dp); T("Desfazer: ${h.rot}", Modifier.weight(1f, false), Letra.texto.copy(fontSize = 16.sp), linhas = 1) } }
/** O que está apontado, com o x que solta, e o + que aponta mais uma. */
@Composable internal fun Apontadas(est: EstadoDaMesa, max: Dp) { if (est.sel.isEmpty()) return
    Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        for (i in est.sel) key(i) { Row(Modifier.height(40.dp).widthIn(max = max).background(Cor.bu, CircleShape).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) { T(est.nome(i), Modifier.weight(1f, false), TITULO_DA_PECA, linhas = 1, cor = Cor.tx); Box(Modifier.toque("Tirar ${est.nome(i)}") { est.solta(i) }.size(36.dp, 40.dp), Alignment.Center) { Ic(Icone.x, 15.dp, Cor.t2) } } }
        if (est.sel.size == 1 && est.visiveis.size > 1) Box(Modifier.toque("Apontar outra") { est.maisUma = !est.maisUma }.semantics { selected = est.maisUma }.size(40.dp).background(if (est.maisUma) Cor.ac else Cor.bu, CircleShape), Alignment.Center) { Ic(Icone.plus, 17.dp, if (est.maisUma) Cor.on else Cor.tx) }
    } }
/** A forma da voz: respira quando ela pensa e fala, acena quando ela percebe um gesto. É também o lugar da voz, quando ela for ligada. */
@Composable internal fun Forma(est: EstadoDaMesa, lado: Dp) { val f = remember(lado) { val c = if (lado > 150.dp) 6f else 4.8f; FormaDaVoz((lado.value / c).toInt(), (lado.value / (c * 4 / 3)).toInt(), true) } /* letra do tamanho do desenho: miúda demais vira mancha */; val fala = est.respondendo; val ouve = est.caixa.ditado?.fase == Ditado.Fase.OUVINDO; val escreveu = est.dito().isNotEmpty()
    val voz = est.cs.porVoz; val fase = voz?.fase; LaunchedEffect(voz, fase) { if (voz != null && fase == ConversaPorVoz.Fase.OUVINDO) snapshotFlow { voz.volume }.collect { f.volume = it.lastOrNull() ?: 0f } else if (fase == ConversaPorVoz.Fase.FALANDO) { var i = 0; while (true) { f.volume = .3f + .25f * sin(i++ * 1.7f); delay(115) } } else f.volume = 0f }
    SideEffect { f.alvo = if (voz != null) when (fase) { ConversaPorVoz.Fase.OUVINDO -> EstadoDaForma.OUVINDO; ConversaPorVoz.Fase.FALANDO -> EstadoDaForma.FALANDO; ConversaPorVoz.Fase.PENSANDO -> EstadoDaForma.PENSANDO; ConversaPorVoz.Fase.SEM_REDE -> EstadoDaForma.SEM_REDE; else -> EstadoDaForma.PAUSADA } else if (ouve) EstadoDaForma.OUVINDO else if (est.rede.semRede) EstadoDaForma.SEM_REDE else if (fala) (if (escreveu) EstadoDaForma.FALANDO else EstadoDaForma.PENSANDO) else EstadoDaForma.QUIETA }
    LaunchedEffect(est.acenos) { if (est.acenos > 0) { f.volume = .5f; try { delay(160) } finally { f.volume = 0f } } }; DesenhoDaForma(f, lado) }
@Composable internal fun Dito(est: EstadoDaMesa, estilo: TextStyle, linhas: Int, modifier: Modifier = Modifier) { val x = est.dito(); val faz = est.fazendoAgora()
    Column(modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.Bottom) { if (x.isNotEmpty()) T(x, Modifier.then(est.atual?.let { c -> if (est.frase == null && c.id.isNotEmpty()) Modifier.pointerInput(c) { detectTapGestures { est.abrirConversa?.invoke(c.id) } } else Modifier } ?: Modifier), estilo, linhas = linhas); if (faz.isNotEmpty()) S(faz, linhas = 1) } }
/**
 * A resposta comprida, inteira: letra de leitura, coluna de até 672, tabela e lista, e rolagem. Mora no lugar da fala e cresce para cima, por cima da mesa, sem mexer no lugar das peças.
 * alto: até onde pode crescer. Recolher deixa a letra grande de sempre, com "Ler inteira" ao lado.
 */
@Composable internal fun Leitura(est: EstadoDaMesa, alto: Dp, modifier: Modifier = Modifier) { val x = est.resposta(); val c = est.atual; val faz = est.fazendoAgora(); val rola = remember(x.take(80)) { ScrollState(0) }; val sf = Cor.sf; val dono = c?.titulo.orEmpty(); val margem = if (est.cel) 20.dp else 28.dp
    Column(modifier.layout { m, k -> val teto = alto.roundToPx(); val p = m.measure(k.copy(minWidth = 0, minHeight = 0, maxHeight = teto)); val h = k.minHeight.coerceAtLeast(1); layout(p.width, h) { p.place(0, h - p.height) } }.widthIn(max = 672.dp + margem * 2).solta(RoundedCornerShape(28.dp), altura = 20.dp).clip(RoundedCornerShape(28.dp)).pointerInput(Unit) { detectTapGestures { } }) {
        Row(Modifier.fillMaxWidth().padding(start = margem, end = 6.dp, top = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            if (c != null && c.id.isNotEmpty()) Row(Modifier.weight(1f).toque("Abrir a conversa $dono", .98f) { est.abrirConversa?.invoke(c.id) }.height(48.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { S(dono.ifEmpty { "Conversa" }, Modifier.weight(1f, false), linhas = 1, estilo = Letra.sForte); Ic(Icone.caretRight, 15.dp, Cor.t2) } else Spacer(Modifier.weight(1f).height(48.dp))
            Box(Modifier.toque("Recolher a resposta") { est.recolhe() }.size(48.dp), Alignment.Center) { Ic(Icone.caretDown, 20.dp, Cor.t2) } }
        Box(Modifier.weight(1f, false)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rola).semantics { contentDescription = "Resposta inteira" }.padding(start = margem, end = margem, bottom = 24.dp)) { SelectionContainer { TextoFormatado(x) }; if (faz.isNotEmpty()) S(faz, Modifier.padding(top = 12.dp), linhas = 1) }
            if (rola.canScrollForward) Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(36.dp).drawBehind { drawRect(Brush.verticalGradient(listOf(sf.copy(alpha = 0f), sf))) }) }
    } }
/** Quem trabalha agora: nome, passo em palavras, barra por passo e Parar. As mãos entram aqui, com o nome do computador, quando forem ligadas. */
@Composable internal fun Trabalho(est: EstadoDaMesa, p: PecaDaMesa, barras: Boolean) { val c = p.conteudo; val n = c.longo("de").toInt(); val i = c.longo("passo").toInt()
    Column(Modifier.fillMaxWidth().solta(RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = if (barras) 12.dp else 7.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { if (p.tipo == "passo") Box(Modifier.size(36.dp).background(Cor.bu, RoundedCornerShape(11.dp)), Alignment.Center) { Ic(if (p.aparelho == "windows") Icone.desktop else Icone.laptop, 20.dp, Cor.pl) } else RoboPequeno(c.txt("cor"), c.txt("oficio"), "trabalhando", 36.dp)
            Column(Modifier.weight(1f)) { T(if (p.tipo == "passo") (if (p.aparelho == "windows") "Windows" else "Notebook") else p.nome, estilo = TITULO_DA_PECA, linhas = 1); if (!barras) S((if (p.tipo == "passo") p.resumo else fraseDoAgente(p)) + if (n > 1) " · $i de $n" else "", linhas = 1) }
            if ("parar" in p.acoes) Row(Modifier.toque("Parar ${p.nome}") { est.para(p) }.height(40.dp).background(Cor.tx, CircleShape).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ic(Icone.stopF, 14.dp, Cor.bg); T("Parar", estilo = TITULO_DA_PECA, cor = Cor.bg, linhas = 1) } }
        if (barras) { S(if (p.tipo == "passo") p.resumo else fraseDoAgente(p), Modifier.padding(top = 8.dp), linhas = 2); Barras(i, n, true, Modifier.padding(top = 10.dp)) }
    } }

/** Uma linha: o que espera por ele, ou o que está guardado. Clicar traz; no computador, arrastar também. */
@Composable internal fun LinhaDaLista(est: EstadoDaMesa, mao: Mao, p: PecaDaMesa, espera: Boolean, aoTrazer: () -> Unit) { val na = est.naMesa(p.id) || est.lugares.values.any { it.on && it.de?.contains(p.id) == true }; val inter = remember { MutableInteractionSource() }; val passa by inter.collectIsHoveredAsState(); val levada = mao.trazida == p.id
    DisposableEffect(p.id) { onDispose { mao.linhas.remove(p.id) } }
    Row(Modifier.fillMaxWidth().onPlaced { mao.linhas[p.id] = it }.graphicsLayer { alpha = if (levada) .35f else 1f }.height(if (espera) 52.dp else 46.dp).then(if (espera || passa) Modifier.solta(RoundedCornerShape(14.dp)) else Modifier).puxa(mao, p.id, Pega.LINHA).hoverable(inter)
        .toque("${p.nome}. ${if (na) "na mesa" else p.resumo}", .97f) { if (na) (est.lugares.values.find { it.on && (it.id == p.id || it.de?.contains(p.id) == true) })?.let { if (it.id !in est.sel) est.aponta(it.id, false) } else est.traz(listOf(p.id)); aoTrazer() }.padding(start = 8.dp, end = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        MiniDaPeca(est.cs, p); T(p.nome, Modifier.weight(1f), Letra.texto.copy(fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), if (na) Cor.t2 else Cor.tx, 1)
        if (na) S("na mesa", linhas = 1) else if (espera) S("espera você", cor = Cor.ac, linhas = 1) else if (p.estado == "nao_deu") S("falhou", linhas = 1)
    } }

/** O nome do que acontece se ele soltar agora, perto do ponteiro e sempre dentro da tela. */
@Composable internal fun Selo(mao: Mao, raiz: () -> LayoutCoordinates?) { val x = mao.aviso ?: return
    Box(Modifier.zIndex(60f).layout { m, k -> val p = m.measure(k.copy(minWidth = 0, minHeight = 0)); layout(0, 0) { val r = raiz(); val c = mao.mesa; val o = if (r?.isAttached == true && c?.isAttached == true) r.localPositionOf(c, mao.dedo) else mao.dedo; val f = 12.dp.roundToPx()
        p.place((o.x.roundToInt() + 18.dp.roundToPx()).coerceIn(f, max(f, k.maxWidth - p.width - f)), (o.y.roundToInt() - 56.dp.roundToPx()).coerceIn(f, max(f, k.maxHeight - p.height - f))) } }.background(Cor.tx, CircleShape).padding(horizontal = 16.dp, vertical = 7.dp)) { T(x, estilo = TITULO_DA_PECA, cor = Cor.bg, linhas = 1) } }
@Composable internal fun MesaVazia(est: EstadoDaMesa, corpo: Int, modifier: Modifier = Modifier) = Column(modifier.fillMaxSize(), Arrangement.spacedBy(18.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { val n = est.esperam.size
    if (!est.pronta) { if (est.rede.semRede) S("Sem conexão. A mesa aparece quando ela voltar.") else Demorando { S("Abrindo a mesa") } }
    else { T("A mesa está livre.", estilo = Letra.h.copy(fontSize = corpo.sp, lineHeight = (corpo + 8).sp)); if (n == 0) S("Nada espera você.") else Row(Modifier.toque { est.trazEspera() }.solta(CircleShape).height(48.dp).padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { val ac = Cor.ac; Spacer(Modifier.size(10.dp).drawBehind { drawCircle(ac) }); T(if (n == 1) "1 coisa espera você" else "$n coisas esperam você", linhas = 1) } } }

/* ---------- a peça na tela ---------- */
/** Um elemento só, levado por mola. alvo: onde ela deve estar agora. alto: a altura certa; nula no celular, onde manda o conteúdo. */
@Composable internal fun PecaNaTela(est: EstadoDaMesa, mao: Mao, l: LugarNaMesa, alvo: Rect, zoom: Float, sai: Boolean, fora: Boolean, aoSair: () -> Unit, aoTocar: (Boolean) -> Unit) {
    val id = l.id; val cel = est.cel; val calmo = LocalCalmo.current; val dens = LocalDensity.current; val na = mao.id == id; val sel = id in est.sel; val junta = mao.junta == id; val nome = est.nome(id)
    val corpo = remember(id) { mao.corpos[id] ?: run { val de = if (!mao.abriu) null else mao.rect(mao.linhas[id]) ?: if (id in est.nasceDaFala) mao.rect(mao.fala)?.let { Rect(Offset(it.left, it.top), Size(120f, 40f)) } else null
        (if (!mao.abriu) Corpo(alvo, 1f, 1f) else if (de != null) Corpo(Rect(de.topLeft, Size(max(80f, de.width), max(30f, de.height))), .2f, 1f) else Corpo(alvo.translate(0f, 14f * dens.density), 0f, .96f)) }.also { mao.corpos[id] = it } }
    DisposableEffect(id) { onDispose { if (mao.corpos[id] === corpo) mao.corpos.remove(id) } }
    val escala = if (sai) .95f else if (na && mao.pega != Pega.CANTO && mao.pega != Pega.DESLIZA) (if (mao.guarda) .42f else if (mao.junta != null) .94f else 1.025f) else if (junta) 1.02f else 1f
    val destino = if (sai) mao.rect(mao.linhas[id]) ?: alvo else alvo
    LaunchedEffect(destino, escala, sai, fora, na, calmo) { corpo.vai(destino, escala, if (sai) 0f else if (fora) .25f else 1f, calmo, na, na && mao.pega == Pega.CANTO); if (sai) aoSair() }
    val inter = remember { MutableInteractionSource() }; val passa by inter.collectIsHoveredAsState(); val foco by inter.collectIsFocusedAsState(); val dentro = remember { FocusRequester() }; var comFoco by remember { mutableStateOf(false) }
    val canto = if (zoom > 1f) 30.dp else 24.dp; val forma = RoundedCornerShape(canto); val ac = Cor.ac; val pl = Cor.pl; val tr = Cor.tr; val par = mao.id != null && !na && mao.id?.let { est.combina(it, id) } == true
    val anel = if (sel || junta || foco) ac else if (par) pl else if (est.maisUma) tr else Color.Transparent; val sombra by animateDpAsState(if (na) 26.dp else if (passa || sel) 14.dp else 7.dp, some(160), label = "sombra"); val t = mao.previa?.out?.get(id)?.t ?: l.t
    Box(Modifier.zIndex(if (na) 40f else if (sai) -1f else 0f).layout { m, k -> val w = max(1, corpo.w.value.roundToInt()); val h = max(1, corpo.h.value.roundToInt()); val p = m.measure(Constraints.fixed(w, h)); layout(0, 0) { p.placeWithLayer(0, 0) { translationX = corpo.x.value; translationY = corpo.y.value; scaleX = corpo.s.value; scaleY = corpo.s.value; alpha = corpo.a.value.coerceIn(0f, 1f); if (na) mao.origem(corpo).let { transformOrigin = it } } } }
        .then(if (sai) Modifier.clearAndSetSemantics { } else Modifier.semantics { isTraversalGroup = true; contentDescription = "Peça $nome"; selected = sel; stateDescription = listOfNotNull(if (l.fix) "fixada" else null, if (est.peca(id)?.espera == true) "espera você" else null).joinToString(", ")
            customActions = listOfNotNull(CustomAccessibilityAction(if (sel) "Soltar" else "Apontar") { est.aponta(id); true }, if (t != Tam.G) CustomAccessibilityAction("Aumentar") { est.tamanho(id, t.maior()); true } else null, if (t != Tam.P) CustomAccessibilityAction("Diminuir") { est.tamanho(id, t.menor()); true } else null, CustomAccessibilityAction(if (l.fix) "Deixar solta" else "Fixar") { est.fixa(id); true }, CustomAccessibilityAction("Guardar") { est.guarda(listOf(id)); true }) })
        .drawBehind { if (anel != Color.Transparent) { val f = 2.5f * density; drawRoundRect(anel, Offset(-f, -f), Size(size.width + 2 * f, size.height + 2 * f), CornerRadius(canto.toPx() + f)) } }.solta(forma, altura = sombra).clip(forma)
        .hoverable(inter).focusRequester(dentro).onFocusChanged { comFoco = it.isFocused; if (it.isFocused) mao.foco = id else if (mao.foco == id) mao.foco = null }.focusable(interactionSource = inter).pegaPeca(mao, id) { soma -> if (!cel) runCatching { dentro.requestFocus() }; aoTocar(soma) }) {
        CompositionLocalProvider(LocalDensity provides Density(dens.density * zoom, dens.fontScale)) {
            // o conteúdo é medido no tamanho final, não a cada quadro da mola
            Box(Modifier.layout { m, k -> val w = if (na && mao.pega == Pega.CANTO) k.maxWidth else alvo.width.roundToInt(); val p = m.measure(if (cel) Constraints(w, w) else Constraints.fixed(w, if (na && mao.pega == Pega.CANTO) k.maxHeight else alvo.height.roundToInt())); layout(k.maxWidth, k.maxHeight) { p.place(0, 0) } }.then(if (cel) Modifier.onSizeChanged { if (!sai) mao.alturas[id] = it.height } else Modifier)) { PorDentro(est, l.copy(t = t), passa || comFoco, !cel) }
        }
        if (!cel) Box(Modifier.align(Alignment.BottomEnd).size(34.dp).graphicsLayer { alpha = if (passa || sel) 1f else if (t == Tam.P) 0f else .35f }.puxa(mao, id, Pega.CANTO).pointerHoverIcon(PointerIcon.Hand).clearAndSetSemantics { }) { val t2 = Cor.t2; Spacer(Modifier.align(Alignment.BottomEnd).padding(9.dp).size(12.dp).drawBehind { val s = 2.5f * density; drawArc(t2, 0f, 90f, false, Offset(size.width - 16 * density - s / 2, size.height - 16 * density - s / 2), Size(16 * density, 16 * density), style = androidx.compose.ui.graphics.drawscope.Stroke(s, cap = StrokeCap.Round)); drawLine(t2, Offset(size.width - s / 2, 0f), Offset(size.width - s / 2, size.height - 8 * density), s, StrokeCap.Round); drawLine(t2, Offset(0f, size.height - s / 2), Offset(size.width - 8 * density, size.height - s / 2), s, StrokeCap.Round) }) }
    }
}
/** As que saíram ficam só o tempo de voltar para a lista. */
@Composable internal fun rememberSaindo(vis: List<LugarNaMesa>): Pair<List<LugarNaMesa>, (String) -> Unit> { val saindo = remember { mutableStateListOf<LugarNaMesa>() }; val antes = remember { arrayOf(emptyList<LugarNaMesa>()) }; val ids = vis.map { it.id }.toSet(); val foram = antes[0].filter { it.id !in ids }
    SideEffect { antes[0] = vis; if (saindo.any { it.id in ids }) saindo.removeAll { it.id in ids }; val n = foram.filter { f -> saindo.none { it.id == f.id } }; if (n.isNotEmpty()) saindo += n }
    return (saindo + foram).filter { it.id !in ids }.distinctBy { it.id } to { id -> saindo.removeAll { it.id == id } } }
