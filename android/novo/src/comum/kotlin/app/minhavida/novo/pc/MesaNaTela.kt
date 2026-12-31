package app.minhavida.novo.pc

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

/** A mesa inteira. raiz: a casca que recebe os pedidos de fora (avisos, atalhos, recados dos dados). */
@Composable fun MesaNaTela(raiz: Casca) {
    val prefs = LocalMv.current.prefs; val app = androidx.compose.ui.platform.LocalContext.current; val e = rememberCoroutineScope(); val holder = rememberSaveableStateHolder(); val foco = LocalFocusManager.current
    val m = remember(raiz) { MesaPc(raiz, app, prefs, e) }; m.calmo = LocalCalmo.current; m.esquecer = { holder.removeState(it) }; raiz.bichinhoLigado.let { b -> SideEffect { m.cascas().forEach { it.bichinhoLigado = b } } }
    LaunchedEffect(m) { snapshotFlow { raiz.topo }.collect { m.vemDeFora() } }
    LaunchedEffect(m) { snapshotFlow { m.guardada() }.collectLatest { delay(400); m.guardar(it) } }
    for (c in m.todas()) key(c) { LaunchedEffect(c) { snapshotFlow { c.avisoAtual }.collect { if (it != null && !it.saindo) m.adota(c, it) } }
        LaunchedEffect(c) { snapshotFlow { c.folhas.lastOrNull { it.noPc == NoPc.LADO && !it.fechando } }.collect { if (it != null) { c.folhas -= it; m.painelDaFolha(it) } } } }
    for (c in m.colunas + listOfNotNull(m.painel?.coluna)) key(c.n) { LaunchedEffect(c) { snapshotFlow { c.casca.topo to c.casca.pilha.size }.collect { m.conferir(c) } } }
    DisposableEffect(m) { TecladoDaMesa.mesa = m; onDispose { if (TecladoDaMesa.mesa === m) TecladoDaMesa.mesa = null } }
    LaunchedEffect(m) { withFrameNanos { }; if (m.uso.conversa) m.foca() }
    LaunchedEffect(m) { snapshotFlow { m.semFoco }.collect { if (it) { withFrameNanos { }; if (m.semFoco) runCatching { m.foco.requestFocus() } } } }

    CompositionLocalProvider(LocalCasca provides raiz) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Cor.bg).onPreviewKeyEvent { m.teclaAntes(it) }.onKeyEvent { m.teclaDepois(it) }.onFocusChanged { m.semFoco = !it.hasFocus }.focusRequester(m.foco).focusable()
            .pointerInput(m) { awaitPointerEventScope { while (true) { val x = awaitPointerEvent(PointerEventPass.Initial); if (x.type == PointerEventType.Press || x.type == PointerEventType.Scroll || x.changes.any { it.position != m.ponteiro }) m.porTecla = false /* parado não conta: o sistema repete a posição quando a tela muda debaixo do mouse */; m.comAlt = x.keyboardModifiers.isAltPressed; m.comCtrl = x.keyboardModifiers.isCtrlPressed; x.changes.firstOrNull()?.let { m.ponteiro = it.position }
                if (x.type == PointerEventType.Press && x.buttons.isBackPressed) { x.changes.forEach { it.consume() }; foco.clearFocus(); m.voltar() } } } }) {
            m.mede(maxWidth.value, maxHeight.value)
            MenuPc(m)
            val abas = m.vistas.size < m.colunas.size
            for (c in m.saindo + m.vistas) key(c.n) { UmaColuna(m, c, holder, if (abas) 44.dp else 0.dp, c in m.saindo) }
            if (abas) Abas(m)
            m.painelSaindo?.let { p -> key(p) { ColunaDaDireita(m, p, holder) } }; m.painel?.let { p -> key(p) { ColunaDaDireita(m, p, holder) } }
            for (i in 1 until m.vistas.size) key(i) { Divisoria(m, i) }; m.painel?.let { if (!it.solto) Divisoria(m, 0) }
            Camadas(m); AvisoNaTela(m); Levada(m)
        }
    }
}

@Composable private fun UmaColuna(m: MesaPc, c: Coluna, holder: SaveableStateHolder, topo: Dp, sai: Boolean) {
    Box(Modifier.offset { IntOffset(c.x.dp.roundToPx(), 0) }.padding(top = topo).width(c.w.dp).fillMaxHeight().graphicsLayer { val a = c.nasce.value; alpha = a; translationX = if (sai) 0f else (1 - a) * 28.dp.toPx(); clip = true }.background(Cor.bg)
        .then(if (sai) Modifier.clearAndSetSemantics { } else Modifier.semantics { isTraversalGroup = true; paneTitle = m.nomeDe(c.tela.id) })
        .pointerInput(c) { awaitPointerEventScope { while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) m.usar(c) } }.onFocusChanged { if (it.hasFocus) m.usar(c) }.recebeSolto(c)) {
        ConteudoDaColuna(m, c, holder); SoltarAqui(c)
    }
}
@Composable private fun BoxScope.ConteudoDaColuna(m: MesaPc, c: Coluna, holder: SaveableStateHolder) {
    val e = c.tela; val w = c.w; val entra = remember(e.chave) { Animatable(if (m.porTecla || m.calmo) 1f else 0f) }; LaunchedEffect(e.chave) { entra.animateTo(1f, tween(140, easing = FastOutSlowInEasing)) }
    val pc = e.def.pc?.takeIf { c.conversa || w >= ESTREITA || e.def.larguraMin >= ESTREITA } // quem pede 600 ou mais já sabe se arrumar numa coluna apertada
    key(e.chave) { holder.SaveableStateProvider("${c.n}|${e.chave}") { CompositionLocalProvider(LocalCasca provides c.casca, LocalTela provides e, LocalColuna provides c) {
        e.GuardaEscrito(); c.casca.saindo.forEach { it.origem?.fora = false }
        SideEffect { e.largura = (if (pc != null) w else minOf(w, 660f)).dp; e.altura = m.alt.dp; e.assentada = true; e.pronta = true }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = entra.value; translationX = c.fora(Ancora.ESQ).dp.toPx() }) {
            if (pc != null) pc(e) else Box(Modifier.fillMaxSize().ancora(Ancora.CENTRO), Alignment.TopCenter) { Box(Modifier.widthIn(max = 660.dp).fillMaxHeight()) { e.def.celular(e) } }
            if (!c.conversa) { if (e.id != "chat/mesa" || m.colunas.size > 1) Canto(m, c, e, pc != null); NoPeDaColuna(e) }
        }
    } } }
}
/** O canto de cima, à direita: 100 x 50 são da casca. Antes deles, os botões que a tela pôs com UsaAlto. */
@Composable private fun BoxScope.Canto(m: MesaPc, c: Coluna, e: TelaViva, pc: Boolean) = CompositionLocalProvider(LocalTinta provides Cor.t2) {
    Row(Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = 6.dp).ancora(Ancora.DIR)) {
        for (b in e.al.direita) key(b.nome) { BotaoPc(b.icone, b.nome, aoTocar = b.acao) }
        if (c.casca.pilha.size > 1) BotaoPc(Icone.arrowLeft, "Voltar", tecla = "Esc") { m.usar(c); m.voltar() }
        if (m.colunas.none { it !== c && it.conversa } && m.painel?.coluna?.conversa != true && m.raiz.existe("chat/inicio")) BotaoPc(Icone.chatCircle, "Conversa ao lado") { m.conversaAoLado(m.ultimaConversa) }
        if (m.colunas.size > 1) BotaoPc(Icone.x, "Tirar da tela", tamanho = 20.dp) { m.fecha(c) }
    }
}
/** A caixa de escrever das áreas: uma linha, 560, no meio. O conteúdo passa por baixo e some antes da borda. */
@Composable internal fun BoxScope.NoPeDaColuna(e: TelaViva) { val x = e.cx ?: return; val bg = Cor.bg; val casca = e.casca
    Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(110.dp).background(Brush.verticalGradient(0f to bg.copy(alpha = 0f), .6f to bg, 1f to bg)))
    Box(Modifier.align(Alignment.BottomCenter).padding(start = 24.dp, end = 24.dp, bottom = 24.dp).ancora(Ancora.CENTRO).widthIn(max = 560.dp).fillMaxWidth()) {
        BichinhoDoPc(casca)
        CaixaPc(e, x)
    }
}

/* ---------- arquivo no ar, por cima de uma coluna ---------- */
private class NoAr { var on by mutableStateOf(false) }
private val NO_AR = java.util.WeakHashMap<Coluna, NoAr>()
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun Modifier.recebeSolto(c: Coluna): Modifier { val n = remember(c) { NO_AR.getOrPut(c) { NoAr() } }
    val alvo = remember(c) { object : DragAndDropTarget {
        override fun onEntered(event: DragAndDropEvent) { n.on = true }; override fun onExited(event: DragAndDropEvent) { n.on = false }; override fun onEnded(event: DragAndDropEvent) { n.on = false }
        override fun onDrop(event: DragAndDropEvent): Boolean { n.on = false; val r = c.recebe[c.tela.chave] ?: return false; val l = arquivosDoArrasto(event); if (l.isEmpty()) return false; c.casca.mesa?.usar(c); r.fn(l); return true }
    } }
    return dragAndDropTarget({ temArquivos(it) }, alvo) }
@Composable private fun BoxScope.SoltarAqui(c: Coluna) { val n = remember(c) { NO_AR.getOrPut(c) { NoAr() } }; val a by animateFloatAsState(if (n.on) 1f else 0f, some(Tempo.T1), label = "solta"); if (a == 0f) return
    val r = c.recebe[c.tela.chave]; val cor = if (r != null) Cor.ac else Cor.tr
    Column(Modifier.matchParentSize().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp).graphicsLayer { alpha = a }.background(Cor.mistura(if (r != null) Cor.ac else Cor.tx, Cor.bg, if (r != null) .12f else .08f), RoundedCornerShape(32.dp)).border(2.dp, cor, RoundedCornerShape(32.dp)).padding(horizontal = 40.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        if (r != null) { Ic(r.icone, 34.dp, Cor.ac); T(r.texto, estilo = Letra.t1); if (r.apoio.isNotEmpty()) T(r.apoio, cor = Cor.t2) } else { T("Aqui não recebe arquivo", estilo = Letra.t1); T("Solte numa conversa.", cor = Cor.t2) }
    }
}

/* ---------- abas: as colunas que não couberam continuam a um clique ---------- */
@Composable private fun Abas(m: MesaPc) = Row(Modifier.offset { IntOffset(m.menuW.dp.roundToPx(), 0) }.height(44.dp).padding(horizontal = 20.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
    for (c in m.colunas) key(c.n) { val on = c in m.vistas; val o = rememberOrigem()
        Row(Modifier.origem(o).widthIn(max = 240.dp).height(40.dp).then(if (on) Modifier.background(Cor.bu, Forma.linha) else Modifier).toquePc(canto = 20.dp, papel = Role.Tab) { m.muda { m.usar(c) }; if (c.conversa) m.foca(c) }.semantics { selected = on }
            .aoBotaoDireito { m.abreMenu(listOf(ItemDeMenu(Icone.x, "Tirar da tela") { m.fecha(c) })) }.padding(horizontal = 16.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            MarcaDaColuna(c); T(nomeDaColuna(m, c), estilo = if (on) Letra.forte else Letra.texto, cor = if (on) Cor.tx else Cor.t2, linhas = 1) }
    }
}
/** Botão direito do mouse em cima desta peça. */
@Composable fun Modifier.aoBotaoDireito(f: () -> Unit): Modifier { val g = rememberUpdatedState(f); return pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed && e.changes.none { it.isConsumed }) { e.changes.forEach { it.consume() }; g.value() } } } } }

/* ---------- divisória: 17 de largura para pegar, 1 à vista ---------- */
@Composable private fun Divisoria(m: MesaPc, i: Int) {
    val d = LocalDensity.current.density; val inter = remember { MutableInteractionSource() }; val passa by inter.collectIsHoveredAsState(); val foco by inter.collectIsFocusedAsState(); var puxa by remember { mutableStateOf(false) }
    val a by animateFloatAsState(if (passa || puxa || foco) 1f else 0f, some(120), label = "fio"); val ln = Cor.ln; val pl = Cor.pl
    Box(Modifier.offset { val x = if (i == 0) m.larg - (m.painel?.w ?: 0f) + (m.painel?.let { (1 - it.abre.value) * it.w } ?: 0f) else m.vistas.getOrNull(i)?.let { it.x + it.fora(Ancora.ESQ) } ?: 0f; IntOffset((x.dp - 8.dp).roundToPx(), 0) }.width(17.dp).fillMaxHeight()
        .hoverable(inter).pointerHoverIcon(CURSOR_DE_LARGURA).pointerInput(i) { detectTapGestures(onDoubleTap = { m.iguala(i) }) }
        .pointerInput(i, d) { var de = emptyList<Float>(); var andou = 0f; detectHorizontalDragGestures({ de = m.larguraDe(i); andou = 0f; puxa = true }, { puxa = false; m.soltou() }, { puxa = false; m.soltou() }) { e, dx -> e.consume(); andou += dx / d; m.puxa(i, de, andou) } }
        .onKeyEvent { e -> val dx = when (e.key) { Key.DirectionLeft -> -24f; Key.DirectionRight -> 24f; else -> 0f }; if (dx == 0f || e.type != KeyEventType.KeyDown || e.isAltPressed) false else { m.puxa(i, m.larguraDe(i), dx); m.soltou(); true } }.focusable(interactionSource = inter)
        .semantics { contentDescription = "Mudar a largura" }
        .drawBehind { val l = (1 + 2 * a) * density; drawRect(androidx.compose.ui.graphics.lerp(ln, pl, a), Offset(size.width / 2 - l / 2, 12.dp.toPx()), Size(l, size.height - 36.dp.toPx())) })
}

/* ---------- coluna da direita ---------- */
@Composable private fun BoxScope.ColunaDaDireita(m: MesaPc, p: Painel, holder: SaveableStateHolder) {
    val sai = p !== m.painel; val solto = p.solto; val forma = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)
    val f = p.folha; if (f != null) LaunchedEffect(p) { snapshotFlow { f.fechando }.first { it }; if (m.painel === p) m.fechaPainel() }
    Column(Modifier.align(Alignment.TopEnd).width(p.w.dp).fillMaxHeight().graphicsLayer { translationX = (1 - p.abre.value) * (size.width + if (solto) 20.dp.toPx() else 0f) }.then(if (solto) Modifier.solta(forma, Cor.bg, 24.dp).clip(forma) else Modifier.background(Cor.bg))
        .then(if (sai) Modifier.clearAndSetSemantics { } else Modifier.semantics { isTraversalGroup = true; paneTitle = p.titulo }).seguraAperto()) {
        val conversa = p.coluna?.conversa == true
        Row(Modifier.height(56.dp).padding(start = 28.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            val c = p.coluna; if (c != null && c.casca.pilha.size > 1) CompositionLocalProvider(LocalTinta provides Cor.t2) { BotaoPc(Icone.arrowLeft, "Voltar", Modifier.offset(x = (-12).dp)) { c.casca.voltar(); m.conferir(c) } }
            if (c == null) T(p.titulo, Modifier.weight(1f), Letra.forte, linhas = 1)
            else { val o = rememberOrigem(); Row(Modifier.origem(o).offset(x = (-12).dp).height(40.dp).toquePc("${p.titulo}, trocar o que aparece aqui", 20.dp) { m.abreMenu(m.paineis(), o.agora() ?: Rect(m.ponteiro, 0f)) }.padding(horizontal = 12.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { T(if (conversa) nomeDaColuna(m, c) else p.titulo, Modifier.weight(1f, false), Letra.forte, linhas = 1); Ic(Icone.caretDown, 16.dp, Cor.t2) }; Spacer(Modifier.weight(1f)) }
            CompositionLocalProvider(LocalTinta provides Cor.t2) { BotaoPc(Icone.x, "Fechar", tecla = "Esc", tamanho = 20.dp) { m.fechaPainel() } }
        }
        if (f != null) CompositionLocalProvider(LocalCasca provides p.dono) { Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 28.dp)) { f.conteudo(this, f) } }
        else p.coluna?.let { c -> Box(Modifier.weight(1f).fillMaxWidth().recebeSolto(c)) { val e = c.tela; key(e.chave) { holder.SaveableStateProvider("${c.n}|${e.chave}") { CompositionLocalProvider(LocalCasca provides c.casca, LocalTela provides e, LocalColuna provides c) {
            e.GuardaEscrito(); SideEffect { e.largura = p.w.dp; e.altura = m.alt.dp - 56.dp; e.assentada = true; e.pronta = true }; c.casca.saindo.forEach { it.origem?.fora = false }
            if (conversa && e.def.pc != null) e.def.pc!!.invoke(e) else { (e.def.lado ?: e.def.celular)(e); NoPeDaColuna(e) }
        } } }; if (conversa) SoltarAqui(c) } }
    }
}

/** O aviso: no meio da coluna em uso, sempre acima da caixa de escrever. */
@Composable private fun BoxScope.AvisoNaTela(m: MesaPc) { val v = m.aviso ?: return; val dens = LocalDensity.current
    val c = m.uso.takeIf { it in m.vistas }; val meio = if (c != null) c.x + c.w / 2 else (m.larg + m.menuW) / 2; val alto = with(dens) { c?.altoDaCaixa?.toDp()?.value }; val pe = if (alto != null && alto > m.alt * .6f) m.alt - alto + 14f else 28f
    key(v) { val x = remember { Animatable(if (m.porTecla) 1f else 0f) }; LaunchedEffect(v.saindo) { if (v.saindo) x.animateTo(0f, some(Tempo.T3)) else x.animateTo(1f, some(Tempo.T3)) }
        val inter = remember { MutableInteractionSource() }; val passa by inter.collectIsHoveredAsState(); LaunchedEffect(passa) { if (!v.saindo) if (passa) m.segura() else m.conta() }
        Box(Modifier.align(Alignment.BottomStart).padding(start = (meio - 320f).coerceIn(10f, maxOf(10f, m.larg - 650f)).dp, bottom = pe.dp).width(640.dp), Alignment.BottomCenter) {
            CompositionLocalProvider(LocalTinta provides Cor.bg) { Row(Modifier.graphicsLayer { val a = x.value; alpha = a; translationY = (1 - a) * 12.dp.toPx() }.hoverable(inter).heightIn(min = 52.dp).widthIn(max = 620.dp).solta(RoundedCornerShape(26.dp), Cor.tx).semantics { liveRegion = LiveRegionMode.Polite }.padding(start = 22.dp, end = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                T(v.a.texto, Modifier.weight(1f, false).padding(vertical = 13.dp), linhas = 3); if (v.a.botao != null) Box(Modifier.toquePc(cor = Cor.mistura(Cor.bg, Cor.tx, .14f)) { m.toca(v) }.height(44.dp).padding(horizontal = 16.dp), Alignment.Center) { T(v.a.botao, estilo = Letra.botao, linhas = 1) } else Spacer(Modifier.width(12.dp))
            } }
        } }
}
