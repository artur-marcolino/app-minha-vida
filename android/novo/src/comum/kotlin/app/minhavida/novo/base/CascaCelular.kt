package app.minhavida.novo.base

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

val LARGURA_DO_MENU = 322.dp
/** Quanto a caixa e o fim do conteúdo ficam acima da borda de baixo: a barra de gestos do Android, ou os três botões com uma folga. */
@Composable fun rodape(): Dp { val b = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(); return if (b > 32.dp) b + 8.dp else max(12.dp, b - 4.dp) }
@Composable fun topoDaTela(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
@Composable internal fun tecladoPx(): Int = WindowInsets.ime.getBottom(LocalDensity.current)

/** A casca, guardada enquanto o app viver: gira a tela ou volta do segundo plano no mesmo lugar. */
@Composable fun rememberCasca(areas: List<Area>, inicio: String, noPc: Boolean = false): Casca {
    val e = rememberCoroutineScope()
    return rememberSaveable(saver = listSaver({ it.guardar() }, { Casca(areas, Casca.lerGuardado(it), e, noPc) })) { Casca(areas, listOf(inicio to emptyMap()), e, noPc) }
}

@Composable fun CascaCelular(c: Casca, menu: @Composable (Casca) -> Unit) {
    val dens = LocalDensity.current; val foco = LocalFocusManager.current; val vibra = vibrador(); val leitor = leitorDeTelaLigado()
    val guarda = rememberSaveableStateHolder(); c.aoSairDeVez = guarda::removeState
    val menuPx = with(dens) { LARGURA_DO_MENU.toPx() }
    val rolagem = remember(c, leitor) { Rolagem(c, dens.density, leitor) }
    // o gesto de voltar do Android, com prévia
    val prende = c.folhaAtual != null || c.menuAberto || c.pilha.size > 1 || c.topo.temVoltar
    GestoDeVoltar(prende, andando = { f, lado -> when {
        c.folhaAtual != null -> c.folhaAtual?.let { x -> c.escopo.launch { x.abre.snapTo(1f - .12f * f) } }
        c.menuAberto -> c.escopo.launch { c.menuX.snapTo(1f - .12f * f) }
        c.pilha.size > 1 -> { c.topo.lado = lado; c.escopo.launch { c.topo.previa.snapTo(f) } }
    } }, voltou = { foco.clearFocus(); c.voltar() }, desistiu = { val x = c.folhaAtual; c.escopo.launch { if (x != null) x.abre.animateTo(1f, Mola.folha()) else if (c.menuAberto) c.menuX.animateTo(1f, Mola.folha()) else c.topo.previa.animateTo(0f, Mola.tela()) } })
    LaunchedEffect(c.topo.chave) { c.espiando?.let { if (it.chave != c.topo.chave) c.semBichinho() }; if (c.topo.fechando.not()) foco.clearFocus() }

    CompositionLocalProvider(LocalCasca provides c) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Cor.bg)) {
            val larg = maxWidth; val alt = maxHeight
            // o gesto fica fora da camada que se move: dentro dela, a posição do dedo muda junto e a velocidade sai errada
            Box(Modifier.fillMaxSize()
                .pointerInput(c) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial); if (e.type == androidx.compose.ui.input.pointer.PointerEventType.Press) c.gestoPreso = false } } }
                .arrastaDeLado(c, 1, { x -> !c.gestoPreso && c.pilha.size == 1 && c.folhaAtual == null && !c.menuAberto && x >= 28 * dens.density }, { foco.clearFocus(); c.barras(true) }, { d -> c.escopo.launch { c.menuX.snapTo((d / menuPx).coerceIn(0f, 1.02f)) } }) { v -> val abre = v > 350 * dens.density || v > -350 * dens.density && c.menuX.value > .5f; c.menu(abre, v / menuPx); if (abre) vibra(Vibra.LEVE) }.graphicsLayer { translationX = c.menuX.value * menuPx }.nestedScroll(rolagem)
                .then(if (c.menuAberto || c.folhaAtual != null) Modifier.clearAndSetSemantics { } else Modifier)) { // coberta: o leitor de tela só vê o que está na frente
                // a de baixo continua montada, para o voltar ser na hora; as outras guardam só o estado
                val vivas = c.pilha.takeLast(2); val cobre = c.saindo.size
                for ((i, e) in (vivas + c.saindo).withIndex()) key(e.chave) {
                    val deBaixo = (vivas + c.saindo).getOrNull(i + 1)
                    UmaTela(e, deBaixo, larg, alt, guarda, i == vivas.lastIndex && cobre == 0)
                }
            }
            NoPe(c, menuPx); Faixa()
            Veu(c)
            for (f in c.folhas) key(f) { Folha(c, f, alt) }
            Menu(c, menuPx, menu)
            BotoesDoAlto(c, menuPx)
            c.porCima?.let { f -> Box(Modifier.fillMaxSize().clearAndSetSemantics { }) { f() } }
            if (!c.avisoAtras) Avisos(c)
        }
    }
}

/** Uma tela da pilha: abre de dentro do que foi tocado, encolhe com o gesto de voltar, recua quando outra vem por cima. Tudo na fase de desenho: nada se refaz a cada quadro. */
@Composable private fun UmaTela(e: TelaViva, porCima: TelaViva?, larg: Dp, alt: Dp, guarda: SaveableStateHolder, naFrente: Boolean) {
    val dens = LocalDensity.current; val calmo = LocalCalmo.current
    LaunchedEffect(e) { if (!e.assentada && !e.fechando && e.abre.value < 1f && !e.surge) { withFrameNanos { }; e.origem?.let { it.agora(); it.fora = true }; e.abre.animateTo(1f, Mola.tela()); e.origem?.fora = false }; e.assentada = true }
    SideEffect { e.largura = larg; e.altura = alt }
    val veu = Cor.veu; val forma = remember { FormaDaTela() }; val entrada = if (e.surge) animaEntrada() else null
    Box(Modifier.fillMaxSize()
        // coberta de todo: continua montada, mas não se desenha
        .drawWithContent { if (porCima == null || porCima.abre.value < .999f || porCima.previa.value > 0f) drawContent() }
        .graphicsLayer {
            val t = e.abre.value; val p = e.previa.value; val o = e.origem?.visto; val q = 1 - p * .1f; compositingStrategy = CompositingStrategy.ModulateAlpha
            if (porCima != null && !calmo) { val a = porCima.abre.value; val pp = porCima.previa.value; if (porCima.origem?.visto == null) translationX = -a * size.width * .08f * (1 - pp) }
            if (entrada != null) { val x = entrada.value; alpha = x; translationY = (1 - x) * 10 * density }
            else if (calmo) alpha = t.coerceIn(0f, 1f)
            else if (o != null) {
                val u = t.coerceIn(0f, 1f); translationX = o.left * (1 - t) + p * e.lado * 14 * density; translationY = o.top * (1 - t); val s = entre(1f, q, u); scaleX = s; scaleY = s
                forma.direita = max(0f, (size.width - o.width) * (1 - t)); forma.baixo = max(0f, (size.height - o.height) * (1 - t)); forma.raio = entre((e.origem?.canto ?: 20.dp).toPx().coerceAtMost(o.height / 2), p * 36 * density, u)
                clip = t < .999f || p > 0f; shape = forma.nova()
            } else { translationX = (1 - t) * size.width * .26f + p * e.lado * 14 * density; scaleX = q; scaleY = q; alpha = (t / .6f).coerceIn(0f, 1f); if (p > 0f) { forma.direita = 0f; forma.baixo = 0f; forma.raio = p * 36 * density; clip = true; shape = forma.nova() } }
        }.background(Cor.bg)
        .then(if (naFrente) Modifier else Modifier.clearAndSetSemantics { })
        .pointerInput(naFrente) { if (!naFrente) awaitPointerEventScope { while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() } } }) {
        Box(Modifier.fillMaxSize().then(if (e.origem != null) Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = if (calmo) 1f else ((e.abre.value - .12f) / .4f).coerceIn(0f, 1f) } else Modifier)) {
            guarda.SaveableStateProvider(e.chave) { CompositionLocalProvider(LocalTela provides e) { e.GuardaEscrito(); e.def.celular(e) } }
            SideEffect { if (!e.pronta) e.pronta = true }
        }
        // o véu desta tela, quando outra vem por cima
        if (porCima != null) Spacer(Modifier.fillMaxSize().drawBehind { val a = porCima.abre.value.coerceIn(0f, 1f) * (1 - porCima.previa.value) * (if (porCima.origem?.visto != null) .6f else .4f); if (a > 0f) drawRect(veu, alpha = a) })
    }
}
@Composable private fun animaEntrada() = remember { androidx.compose.animation.core.Animatable(0f) }.also { a -> LaunchedEffect(a) { a.animateTo(1f, some(Tempo.T3)) } }
val LocalTela = staticCompositionLocalOf<TelaViva> { error("fora de uma tela") }

/** O recorte da tela que cresce: de um retângulo do tamanho do que foi tocado até a tela inteira. */
private class FormaDaTela { var direita = 0f; var baixo = 0f; var raio = 0f
    fun nova(): Shape { val d = direita; val b = baixo; val r = raio; return GenericaRedonda(d, b, r) }
    private data class GenericaRedonda(val d: Float, val b: Float, val r: Float) : Shape { override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Rounded(RoundRect(0f, 0f, size.width - d, size.height - b, CornerRadius(r))) }
}

/** Descer 8 dp tira os botões e a caixa; subir 8 traz; chegar ao fim traz a caixa. Quem não rola não esconde nada. */
private class Rolagem(val c: Casca, val d: Float, val fixas: Boolean) : NestedScrollConnection {
    private var ac = 0f
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (fixas || c.topo.firme || c.folhaAtual != null) return Offset.Zero
        val y = -consumed.y; if (y != 0f) { ac = if (sign(y) == sign(ac)) ac + y else y; if (ac > 8 * d && c.barraAlto && c.tecladoFechado) c.barras(false) else if (ac < -8 * d && !c.barraAlto) c.barras(true) }
        if (available.y < -.5f && !c.barraCaixa) c.barraCaixa = true // chegou ao fim
        if (available.y > .5f && !c.barraAlto) c.barras(true)
        return Offset.Zero
    }
}

/** Tudo o que mora no pé e anda junto: esmaecido, bichinho, caixa e o aviso que ficou atrás da folha. */
@Composable private fun BoxScope.NoPe(c: Casca, menuPx: Float) {
    val dens = LocalDensity.current; val pe = rodape(); val pePx = with(dens) { pe.toPx() }
    // a tela nova ainda não se desenhou: fica a caixa da anterior
    var ultima by remember { mutableStateOf(c.topo) }; if (c.topo.pronta) ultima = c.topo
    val dona = ultima; val cx = dona.cx
    val vista by animateFloatAsState(if (cx != null && c.barraCaixa) 1f else 0f, muda(), label = "caixa")
    val ime = WindowInsets.ime; val nav = WindowInsets.navigationBars
    fun sobe() = max(0f, ime.getBottom(dens) - pePx + 8 * dens.density).takeIf { ime.getBottom(dens) > nav.getBottom(dens) } ?: 0f
    c.tecladoFechado = ime.getBottom(dens) == 0
    val fundo = Cor.bg
    Box(Modifier.fillMaxSize().graphicsLayer { translationX = c.menuX.value * menuPx }) {
        val presa = dona.linhaPresa; if (presa == null && c.presaPx != 0) SideEffect { c.presaPx = 0 }
        // o texto some por trás da caixa, sem linha
        if (presa != null) Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(pe + 88.dp + with(dens) { c.presaPx.toDp() }).graphicsLayer { translationY = (1 - vista) * 56 * density - if (c.folhaAtual == null) sobe() else 0f }.drawBehind { drawRect(Brush.verticalGradient(0f to fundo.copy(alpha = 0f), .46f to fundo, 1f to fundo)); drawRect(fundo, Offset(0f, size.height), Size(size.width, size.height)) })
        else Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(112.dp).graphicsLayer { alpha = vista; translationY = if (c.folhaAtual == null) -sobe() else 0f }.drawBehind { drawRect(Brush.verticalGradient(0f to fundo.copy(alpha = 0f), .58f to fundo, 1f to fundo)); drawRect(fundo, Offset(0f, size.height), Size(size.width, size.height)) })
        Bichinhos(c, pe) { if (c.folhaAtual == null) sobe() else 0f }
        var guardada by remember { mutableStateOf<Caixa?>(null) }; if (cx != null) guardada = cx
        guardada?.let { g -> Box(Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = pe).onSizeChanged { c.caixaPx = it.height }.graphicsLayer { translationY = (1 - vista) * (size.height + pePx + 12 * density) - if (c.folhaAtual == null) sobe() else 0f }
            .then(if (vista == 0f) Modifier.clearAndSetSemantics { } else Modifier)) { CaixaDeEscrever(dona, g) } }
        if (presa != null) Box(Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = pe).onSizeChanged { c.presaPx = it.height }.graphicsLayer { translationY = -(if (cx != null) (c.caixaPx + 8 * density) * vista else 0f) - if (c.folhaAtual == null) sobe() else 0f }) { presa() }
        if (c.avisoAtras) Avisos(c)
    }
}

/** A barra de cima do Android por cima do texto que passa: a cor do fundo, esmaecendo. */
@Composable private fun Faixa() { val h = topoDaTela(); val b = Cor.bg; if (h > 0.dp) Spacer(Modifier.fillMaxWidth().height(h + 9.dp).drawBehind { drawRect(Brush.verticalGradient(0f to b, .8f to b, 1f to b.copy(alpha = 0f))) }) }

@Composable private fun Veu(c: Casca) {
    val cor = Cor.veu; val pega = c.folhaAtual != null || c.menuAberto
    Spacer(Modifier.fillMaxSize().drawBehind { val f = c.folhas.maxOfOrNull { it.abre.value } ?: 0f; val a = max(f, c.menuX.value).coerceIn(0f, 1f); if (a > 0f) drawRect(cor, alpha = a) }
        .then(if (pega) Modifier.pointerInput(c) { detectTapGestures { c.folhaAtual?.fechar() ?: c.menu(false) } } else Modifier))
}

@Composable private fun Menu(c: Casca, menuPx: Float, conteudo: @Composable (Casca) -> Unit) {
    // montado um instante depois de abrir o app, para o primeiro toque no menu já achar tudo pronto
    var montado by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { kotlinx.coroutines.delay(700); montado = true }
    if (!montado && !c.menuAberto) { val puxando by remember { derivedStateOf { c.menuX.value > 0f } }; if (!puxando) return }
    val aberto by remember { derivedStateOf { c.menuX.value > .001f } }; val f = remember { androidx.compose.foundation.shape.RoundedCornerShape(topEnd = 32.dp, bottomEnd = 32.dp) }
    val d = LocalDensity.current.density; val de = remember { floatArrayOf(1f) }
    // puxar de volta fecha em qualquer ponto, também em cima de uma linha do menu: o gesto fica por fora, parado, e engole o toque quando vira arrasto
    Box(Modifier.fillMaxSize().then(if (c.menuAberto) Modifier.arrastaDeLado(c, -1, { true }, { de[0] = c.menuX.value }, { x -> c.escopo.launch { c.menuX.snapTo((de[0] + x / menuPx).coerceIn(0f, 1f)) } }) { v -> c.menu(!(v < -350 * d || c.menuX.value < .5f && v < 350 * d), v / menuPx) }.pointerInput(c) { detectTapGestures { c.menu(false) } } else Modifier)) {
        Box(Modifier.width(LARGURA_DO_MENU).fillMaxHeight().graphicsLayer { translationX = (c.menuX.value - 1) * menuPx }.drawWithContent { if (c.menuX.value > .001f) drawContent() }.background(Cor.bg, f).then(if (aberto) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier.clearAndSetSemantics { })) { conteudo(c) }
    }
}

@Composable private fun BotoesDoAlto(c: Casca, menuPx: Float) {
    var ultima by remember { mutableStateOf(c.topo) }; if (c.topo.pronta) ultima = c.topo
    val e = ultima; val al = e.al; val topo = topoDaTela(); val sub = c.pilha.size > 1; val fecha = c.folhaAtual != null || c.menuAberto; val foco = LocalFocusManager.current; val fixas = fecha
    val vista by animateFloatAsState(if (c.barraAlto || fixas) 1f else 0f, muda(), label = "alto"); val topoPx = with(LocalDensity.current) { topo.toPx() }
    val icone = when { fecha -> Icone.x; al.esquerda != null -> al.esquerda.icone; sub -> if (e.def.alto == Alto.FECHAR) Icone.x else Icone.arrowLeft; e.def.alto == Alto.VOLTAR -> Icone.arrowLeft; e.def.alto == Alto.FECHAR -> Icone.x; else -> Icone.list }
    val nome = if (!fecha && al.esquerda != null) al.esquerda.nome else when (icone) { Icone.x -> "Fechar"; Icone.arrowLeft -> "Voltar"; else -> "Menu" }
    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = topo + 6.dp).fillMaxWidth().then(if (al.meio != null && !fecha) Modifier.heightIn(min = 52.dp) else Modifier.height(48.dp)).graphicsLayer { translationX = c.menuX.value * menuPx; translationY = (1 - vista) * -(size.height + topoPx + 24 * density) }.then(if (vista == 0f) Modifier.clearAndSetSemantics { } else Modifier)) {
        Box {
            Redondo(icone, nome, 48.dp, giro = 40f) { foco.clearFocus(); when { fecha -> c.folhaAtual?.fechar() ?: c.menu(false); al.esquerda != null -> al.esquerda.acao(); sub || e.def.alto != Alto.MENU -> if (!c.voltar() && e.def.alto != Alto.MENU) c.menu(true); else -> c.menu(true) } }
            Ponto(icone === Icone.list && c.pendentes > 0 && al.ponto, Modifier.align(Alignment.TopEnd).padding(3.dp))
        }
        if (al.meio != null && !fecha) al.meio.invoke(this) else Spacer(Modifier.weight(1f))
        if (!fecha) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (b in al.direita) key(b.nome) { Redondo(b.icone, b.nome, 48.dp, Modifier.surge(180)) { b.acao() } } }
    }
}

@Composable private fun BoxScope.Avisos(c: Casca) {
    val a = c.avisoAtual ?: return; val dens = LocalDensity.current; val pe = rodape(); val ime = WindowInsets.ime; val pePx = with(dens) { pe.toPx() }; val temCaixa = c.topo.cx != null && c.folhaAtual == null
    Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp).padding(bottom = pe).offset { val t = max(0f, ime.getBottom(this) - pePx + 8 * density).takeIf { ime.getBottom(this) > 100 } ?: 0f; IntOffset(0, -(t + if (temCaixa) c.caixaPx + 12 * density + (if (c.presaPx > 0) c.presaPx + 8 * density else 0f) else 0f).toInt()) }) { key(a) { FaixaDeAviso(c, a) } }
}
