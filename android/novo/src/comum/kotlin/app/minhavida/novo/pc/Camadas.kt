package app.minhavida.novo.pc

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import kotlin.math.roundToInt

/* O que aparece por cima da mesa: janela, balão, menu, busca, imagem, dica e a conversa que ele está levando. */

@Composable internal fun BoxScope.Camadas(m: MesaPc) {
    for (f in m.folhas()) key(f) { CompositionLocalProvider(LocalCasca provides f.casca) { FolhaNaMesa(m, f) } }
    m.menu?.let { x -> key(x) { MenuNaTela(m, x) } }
    m.paleta?.let { x -> key(x) { PaletaNaTela(m, x) } }
    m.porCima?.invoke()
    m.dica?.let { d -> key(d) { Dica(m, d) } }
}

/** Prende uma peça num lugar e a abre para onde há espaço; ela cresce a partir dali. */
@Composable internal fun Preso(em: Rect, abre: () -> Float, conteudo: @Composable () -> Unit) = Layout(conteudo, Modifier.fillMaxSize()) { ms, k ->
    val m = 10.dp.roundToPx(); val vao = if (em.height > 0f) 8.dp.roundToPx() else 0; val p = ms[0].measure(Constraints(0, k.maxWidth - 2 * m, 0, k.maxHeight - 2 * m)); val w = p.width; val h = p.height
    var x = em.left.roundToInt(); var ox = 24.dp.toPx().coerceAtMost(w / 2f); if (x + w > k.maxWidth - m) { x = em.right.roundToInt() - w; ox = w - ox }
    var y = em.bottom.roundToInt() + vao; var oy = 0f; if (y + h > k.maxHeight - m && em.top - h - vao > m) { y = em.top.roundToInt() - h - vao; oy = h.toFloat() }
    x = x.coerceIn(m, maxOf(m, k.maxWidth - w - m)); y = y.coerceIn(m, maxOf(m, k.maxHeight - h - m))
    layout(k.maxWidth, k.maxHeight) { p.placeWithLayer(x, y) { val a = abre(); alpha = a.coerceIn(0f, 1f); val s = .97f + .03f * a; scaleX = s; scaleY = s; transformOrigin = TransformOrigin(ox / w.coerceAtLeast(1), oy / h.coerceAtLeast(1)) } }
}
/** Clique fora fecha, com qualquer botão, e não chega a quem está embaixo. */
@Composable internal fun Fora(veu: (() -> Float)?, fechar: () -> Unit) { val cor = Cor.veu; val f = rememberUpdatedState(fechar)
    Spacer(Modifier.fillMaxSize().then(if (veu != null) Modifier.drawBehind { drawRect(cor, alpha = veu().coerceIn(0f, 1f)) } else Modifier).pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Press) f.value(); e.changes.forEach { it.consume() } } } }.clearAndSetSemantics { }) }
/** O teclado entra na camada e não sai dela com Tab. */
@Composable internal fun Modifier.prendeFoco(): Modifier { val q = remember { FocusRequester() }; LaunchedEffect(Unit) { runCatching { q.requestFocus() } }; return focusRequester(q).focusProperties { onExit = { cancelFocusChange() } }.focusGroup().focusable() }
@Composable private fun entrada(m: MesaPc) = remember { Animatable(if (m.porTecla || m.calmo) 1f else 0f) }.also { a -> LaunchedEffect(a) { a.animateTo(1f, some(Tempo.T2)) } }

@Composable private fun BoxScope.FolhaNaMesa(m: MesaPc, f: FolhaViva) {
    LaunchedEffect(f) { if (!f.fechando) if (m.porTecla || m.calmo) f.abre.snapTo(1f) else f.abre.animateTo(1f, some(Tempo.T2)) }
    val balao = f.noPc == NoPc.BALAO; val em = remember(f) { f.de?.agora() ?: Rect(m.ponteiro, 0f) }; val forma = RoundedCornerShape(if (balao) 24.dp else 32.dp)
    if (!f.fechando) Fora(if (balao) null else ({ f.abre.value })) { f.fechar(); m.devolveFoco() } else if (!balao) { val v = Cor.veu; Spacer(Modifier.fillMaxSize().drawBehind { drawRect(v, alpha = f.abre.value.coerceIn(0f, 1f)) }) }
    val corpo: @Composable () -> Unit = { Box(Modifier.width(f.larguraPc).solta(forma, altura = 24.dp).clip(forma).semantics { paneTitle = f.nome; isTraversalGroup = true }.prendeFoco().pointerInput(Unit) { detectTapGestures { } }) {
        val rolagem = rememberScrollState(); CompositionLocalProvider(LocalTinta provides Cor.tx) { Column((if (f.rola) Modifier.verticalScroll(rolagem) else Modifier).padding(if (balao) PaddingValues(20.dp) else PaddingValues(start = 36.dp, end = 36.dp, top = 34.dp, bottom = 28.dp))) { f.conteudo(this, f) }
            if (!balao) CompositionLocalProvider(LocalTinta provides Cor.t2) { BotaoPc(Icone.x, "Fechar", Modifier.align(Alignment.TopEnd).padding(10.dp), tecla = "Esc", tamanho = 20.dp) { f.fechar(); m.devolveFoco() } } }
    } }
    if (balao) Preso(em, { f.abre.value }, corpo) else NoMeio({ f.abre.value }, conteudo = corpo)
}
/** Janela no meio, um pouco acima do centro. */
@Composable internal fun NoMeio(abre: () -> Float, alto: Float = .44f, conteudo: @Composable () -> Unit) = Layout(conteudo, Modifier.fillMaxSize()) { ms, k -> val b = 32.dp.roundToPx(); val p = ms[0].measure(Constraints(0, k.maxWidth - 48.dp.roundToPx(), 0, k.maxHeight - 2 * b))
    layout(k.maxWidth, k.maxHeight) { p.placeWithLayer((k.maxWidth - p.width) / 2, maxOf(b, ((k.maxHeight - p.height) * alto).roundToInt())) { val a = abre(); alpha = a.coerceIn(0f, 1f); val s = .97f + .03f * a; scaleX = s; scaleY = s } } }

@Composable private fun MenuNaTela(m: MesaPc, x: MenuAberto) {
    val a = entrada(m); var em by remember { mutableIntStateOf(-1) }; val vale = x.itens.indices.filter { !x.itens[it].separa }; fun vai(i: Int) { val f = x.itens[i].acao; m.fechaMenu(); f() }
    Fora(null) { m.fechaMenu() }
    Preso(x.em, { a.value }) { Column(Modifier.solta(RoundedCornerShape(22.dp), altura = 24.dp).prendeFoco().onPreviewKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) {
        Key.DirectionDown, Key.DirectionUp -> { val k = vale.indexOf(em); em = vale[if (e.key == Key.DirectionDown) (k + 1) % vale.size else (if (k <= 0) vale.size else k) - 1]; true }
        Key.Enter, Key.NumPadEnter, Key.Spacebar -> { if (em >= 0) vai(em); true }; else -> false } }.semantics { isTraversalGroup = true }.padding(8.dp).width(IntrinsicSize.Max).widthIn(min = 232.dp, max = 340.dp)) {
        x.itens.forEachIndexed { i, o -> if (o.separa) Spacer(Modifier.height(9.dp)) else Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).then(if (em == i) Modifier.background(Cor.bu, RoundedCornerShape(14.dp)) else Modifier).pointerInput(i) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Move || e.type == PointerEventType.Enter) em = i } } }
            .clickable(null, null, role = Role.Button) { vai(i) }.padding(horizontal = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            if (o.sinal != null) o.sinal.invoke() else if (o.icone != null) Ic(o.icone, 20.dp, if (o.perigo) Cor.ac else Cor.t2); T(o.texto, Modifier.weight(1f), cor = if (o.perigo) Cor.ac else Cor.tx, linhas = 1); if (o.marcado) Ic(Icone.check, 18.dp); if (o.tecla.isNotEmpty()) Teclas(o.tecla, if (em == i) Cor.sf else Cor.bu) }
        } } }
}

@Composable private fun Dica(m: MesaPc, d: DicaViva) { val a = remember { Animatable(0f) }; LaunchedEffect(d) { a.animateTo(1f, some(120)) }
    Layout({ Row(Modifier.background(Cor.tx, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { T(d.texto, estilo = LETRA_TECLA, cor = Cor.bg, linhas = 1); if (d.tecla.isNotEmpty()) Teclas(d.tecla, Cor.mistura(Cor.bg, Cor.tx, .18f), Cor.bg, 24.dp) } }, Modifier.fillMaxSize().clearAndSetSemantics { }) { ms, k ->
        val p = ms[0].measure(Constraints()); val b = 8.dp.roundToPx(); val x = if (d.doMenu) 70.dp.roundToPx() else (d.em.center.x - p.width / 2).roundToInt().coerceIn(b, maxOf(b, k.maxWidth - p.width - b)); val baixo = d.em.bottom.roundToInt() + 6.dp.roundToPx()
        val y = if (d.doMenu) (d.em.center.y - p.height / 2).roundToInt() else if (baixo > k.maxHeight - 44.dp.roundToPx()) d.em.top.roundToInt() - 42.dp.roundToPx() else baixo
        layout(k.maxWidth, k.maxHeight) { p.placeWithLayer(x, y) { alpha = a.value } } }
}

/** A conversa no ar, vinda da lista. */
@Composable internal fun Levada(m: MesaPc) { val l = m.levando ?: return; val alvo = l.alvo; val pl = Cor.pl; val a by animateFloatAsState(if (alvo != null) 1f else 0f, some(Tempo.T1), label = "metade")
    if (alvo != null) { val x by animateFloatAsState(if (l.direita) alvo.x + alvo.w / 2 + 6 else alvo.x + 12, muda(), label = "lado")
        Box(Modifier.offset { IntOffset(x.dp.roundToPx(), 8.dp.roundToPx()) }.width((alvo.w / 2 - 18).dp).fillMaxHeight().padding(bottom = 20.dp).graphicsLayer { alpha = a }.background(Cor.mistura(pl, Cor.bg, .16f), RoundedCornerShape(32.dp)).border(2.dp, pl, RoundedCornerShape(32.dp)), Alignment.Center) { T("Abrir ao lado", estilo = Letra.forte) } }
    Box(Modifier.offset { IntOffset((l.em.x + 12 * density).roundToInt(), (l.em.y - 8 * density).roundToInt()) }.widthIn(max = 260.dp).height(40.dp).solta(Forma.linha, altura = 16.dp).padding(horizontal = 16.dp), Alignment.CenterStart) { T(l.titulo, linhas = 1) }
}
