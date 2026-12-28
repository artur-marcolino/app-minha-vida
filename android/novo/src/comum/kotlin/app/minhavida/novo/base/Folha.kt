package app.minhavida.novo.base

import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import kotlin.math.ln
import kotlin.math.max

/** A folha de baixo: segue o dedo 1 para 1 ao puxar para baixo, resiste para cima, fecha por velocidade (500 dp/s) ou passando de 38%. */
@Composable internal fun BoxScope.Folha(c: Casca, f: FolhaViva, alt: Dp) {
    val dens = LocalDensity.current; val topo = topoDaTela(); val pe = rodape(); val sf = Cor.sf; val tr = Cor.tr
    LaunchedEffect(f) { withFrameNanos { }; if (!f.fechando) f.abre.animateTo(1f, Mola.folha()) }
    val puxa = remember(f) { PuxaFolha(c, f, dens.density) }
    val ime = WindowInsets.ime; val nav = WindowInsets.navigationBars
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
        .layout { m, k -> val t = max(0, ime.getBottom(this)); val teto = (k.maxHeight - (topo + 60.dp).roundToPx() - t).coerceAtLeast(0); val p = m.measure(k.copy(minHeight = 0, maxHeight = teto)); layout(p.width, p.height + t) { p.place(0, 0) } }
        .onSizeChanged { f.alturaPx = it.height.toFloat() }
        .pointerInput(puxa) { awaitEachGesture { val d = awaitFirstDown(false, PointerEventPass.Initial); puxa.rolou = false; puxa.vt.resetTracking(); puxa.vt.addPointerInputChange(d); do { val e = awaitPointerEvent(PointerEventPass.Initial); e.changes.firstOrNull()?.let { puxa.vt.addPointerInputChange(it) } } while (e.changes.any { it.pressed }) } }
        .nestedScroll(puxa).draggable(rememberDraggableState { d -> puxa.move(d) }, Orientation.Vertical, onDragStopped = { puxa.solta() })
        .graphicsLayer { val x = f.abre.value; val h = f.alturaPx.takeIf { it > 0f } ?: size.height; translationY = if (x > 1f) -(x - 1) * h * .25f else (1 - x) * h }
        // o chão da folha continua para baixo: no balanço da mola e com o teclado, nunca aparece o fundo
        .drawBehind { val r = 32.dp.toPx(); drawRoundRect(sf, Offset.Zero, Size(size.width, size.height + 400 * density), CornerRadius(r)) }
        .pointerInput(Unit) { } .semantics { paneTitle = f.nome; dismiss { f.fechar(); true } }) {
        CompositionLocalProvider(LocalTinta provides Cor.tx) {
            // a altura muda com o conteúdo em 260 ms; o fim da folha fica no lugar
            Column(Modifier.fillMaxWidth().then(if (f.rola) Modifier.animateContentSize(muda(260)).verticalScroll(rememberScrollState()) else Modifier).padding(start = 24.dp, end = 24.dp, top = 34.dp, bottom = pe + 18.dp)) { f.conteudo(this, f) }
        }
        Spacer(Modifier.align(Alignment.TopCenter).padding(top = 12.dp).size(36.dp, 4.dp).background(tr, CircleShape))
    }
}
private class PuxaFolha(val c: Casca, val f: FolhaViva, val d: Float) : NestedScrollConnection {
    private var andou = 0f; private var ativo = false
    /** Velocidade do dedo, medida por fora da folha (ela se move junto com o dedo e enganaria a conta) e com a hora de cada toque. */
    val vt = VelocityTracker()
    /** O gesto já rolou o conteúdo: então ele só rola, e não fecha a folha por acidente quando chega ao topo. */
    var rolou = false
    private fun h() = f.alturaPx.coerceAtLeast(1f)
    fun move(dy: Float) { if (f.fechando) return; if (!ativo) { ativo = true; andou = (1 - f.abre.value).coerceAtLeast(0f) * h() }; andou += dy; val x = if (andou >= 0) 1 - andou / h() else 1 + ln(1 - andou / (40 * d)) * .08f; c.escopo.launch { f.abre.snapTo(x.coerceIn(0f, 1.3f)) } }
    fun solta() { if (!ativo) return; ativo = false; val v = vt.calculateVelocity().y; val x = f.abre.value; val vv = -v / h(); if (v > 500 * d || x < .62f && v > -300 * d) { f.velocidade = vv; f.fechar() } else c.escopo.launch { f.abre.animateTo(1f, Mola.folha(), vv.coerceIn(-6f, 6f)) } }
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset { if (source != NestedScrollSource.UserInput || !ativo) return Offset.Zero; if (available.y < 0 && andou > 0) { val q = max(available.y, -andou); move(q); return Offset(0f, q) }; return Offset.Zero }
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset { if (source != NestedScrollSource.UserInput) return Offset.Zero; if (consumed.y != 0f && !ativo) rolou = true; if (available.y == 0f || !ativo && (rolou || available.y < 0)) return Offset.Zero; if (available.y > 0 || andou > 0) { move(available.y); return Offset(0f, available.y) }; return Offset.Zero }
    override suspend fun onPreFling(available: Velocity): Velocity { if (!ativo || andou <= 0f) { ativo = false; return Velocity.Zero }; solta(); return available }
}

/** Páginas dentro de uma folha (modelo → todos os modelos): a de dentro entra 24 dp do lado e a folha muda de altura junto. fundo = quão fundo está a página, para saber o lado. */
@Composable fun <P> Paginas(pagina: P, fundo: (P) -> Int, modifier: Modifier = Modifier, conteudo: @Composable (P) -> Unit) {
    val passo = with(LocalDensity.current) { 24.dp.roundToPx() }
    AnimatedContent(pagina, modifier.fillMaxWidth(), { val s = if (fundo(targetState) >= fundo(initialState)) 1 else -1; (fadeIn(some(Tempo.T3)) + slideInHorizontally(some(Tempo.T3)) { s * passo }) togetherWith fadeOut(some(90)) using SizeTransform(false) { _, _ -> muda(260) } }, label = "páginas") { p -> Column(Modifier.fillMaxWidth()) { conteudo(p) } }
}

/** Recado com um botão (Desfazer). Puxar 24 dp para baixo tira. */
@Composable internal fun FaixaDeAviso(c: Casca, a: AvisoVivo, modifier: Modifier = Modifier) {
    val x = remember { Animatable(0f) }; val puxa = remember { Animatable(0f) }; val d = LocalDensity.current.density
    LaunchedEffect(a.saindo) { if (a.saindo) x.animateTo(0f, some(Tempo.T3)) else x.animateTo(1f, some(Tempo.T3)) }
    CompositionLocalProvider(LocalTinta provides Cor.bg) {
        Row(modifier.graphicsLayer { val v = x.value; alpha = v; translationY = (1 - v) * 14 * density + puxa.value.let { if (it > 0) it else it * .15f }; val s = .98f + .02f * v; scaleX = s; scaleY = s }
            .fillMaxWidth().heightIn(min = 56.dp).solta(Forma.cartao, Cor.tx)
            .draggable(rememberDraggableState { dy -> c.escopo.launch { puxa.snapTo(puxa.value + dy) } }, Orientation.Vertical, onDragStopped = { if (puxa.value > 24 * d) c.sairAviso(a) else puxa.animateTo(0f, Mola.firme()) })
            .semantics { liveRegion = LiveRegionMode.Polite; dismiss { c.sairAviso(a); true } }.padding(start = 22.dp, end = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            T(a.texto, Modifier.weight(1f).padding(vertical = 14.dp), linhas = 3)
            if (a.botao != null) { val v = vibrador(); Box(Modifier.toque { v(Vibra.LEVE); c.tocarAviso(a) }.height(48.dp).padding(horizontal = 16.dp), Alignment.Center) { T(a.botao, estilo = Letra.forte, linhas = 1) } } else Spacer(Modifier.width(12.dp))
        }
    }
}
