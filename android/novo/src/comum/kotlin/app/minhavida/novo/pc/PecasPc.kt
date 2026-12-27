package app.minhavida.novo.pc

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.node.*
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* As peças que só o computador tem: o que acende ao passar o mouse, a dica, a tecla desenhada, a borda que uma parte segue, o arquivo solto. */

/** Fundo de quem está embaixo do mouse. Marcado é Cor.bu. */
val Cor.passa: Color @Composable @ReadOnlyComposable get() = mistura(bu, bg, if (escuro) .5f else .55f)
/** O título de uma área no computador. */
val LETRA_H1 = Letra.h.copy(fontSize = 46.sp, lineHeight = 54.sp)
val LETRA_TECLA = Letra.s.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, lineHeight = 20.sp)

/** A coluna em que esta tela está; nulo na coluna da direita e no celular. */
val LocalColuna = staticCompositionLocalOf<Coluna?> { null }

/** Acende ao passar o mouse e encolhe de leve ao apertar. */
private data class Passa(val cor: Color, val canto: Dp, val escala: Float, val fora: Dp) : IndicationNodeFactory { override fun create(interactionSource: InteractionSource): DelegatableNode = No(interactionSource, this)
    private class No(private val i: InteractionSource, private val p: Passa) : Modifier.Node(), DrawModifierNode {
        private val luz = Animatable(0f); private val aperta = Animatable(0f)
        override fun onAttach() { coroutineScope.launch { i.interactions.collect { x -> when (x) {
            is HoverInteraction.Enter -> launch { luz.animateTo(1f, some(Tempo.T1)) }; is HoverInteraction.Exit -> launch { luz.animateTo(0f, some(Tempo.T1)) }
            is PressInteraction.Press -> launch { aperta.animateTo(1f, some(Tempo.T1)) }; is PressInteraction.Release, is PressInteraction.Cancel -> launch { aperta.animateTo(0f, some(Tempo.T2)) }
        } } } }
        override fun ContentDrawScope.draw() {
            val a = luz.value; val s = 1 - (1 - p.escala) * aperta.value; val f = p.fora.toPx()
            scale(s) { if (a > 0f) drawRoundRect(p.cor.copy(alpha = p.cor.alpha * a), Offset(-f, 0f), Size(size.width + 2 * f, size.height), CornerRadius(p.canto.toPx().coerceAtMost(size.height / 2))); this@draw.drawContent() }
        }
    }
}
@Composable fun Modifier.toquePc(nome: String? = null, canto: Dp = 22.dp, escala: Float = .97f, fora: Dp = 0.dp, ligado: Boolean = true, cor: Color = Cor.passa, papel: Role = Role.Button, aoTocar: () -> Unit): Modifier =
    clickable(null, Passa(cor, canto, escala, fora), ligado, role = papel, onClick = aoTocar).then(if (nome != null) Modifier.semantics { contentDescription = nome } else Modifier)

/** Botão de ícone, 44 de lado, com a dica. ligado: marcado, fica aceso. */
@Composable fun BotaoPc(icone: Ph, nome: String, modifier: Modifier = Modifier, tecla: String = "", tamanho: Dp = 22.dp, marcado: Boolean = false, cor: Color = Color.Unspecified, aoTocar: () -> Unit) =
    Box(modifier.dica(nome, tecla).size(44.dp).then(if (marcado) Modifier.background(Cor.bu, Forma.pilula) else Modifier).toquePc(nome, escala = .94f, aoTocar = aoTocar), Alignment.Center) { Ic(icone, tamanho, cor) }

/** Uma tecla desenhada, ou várias: "Ctrl+K". */
@Composable fun Teclas(t: String, fundo: Color = Cor.bu, cor: Color = Cor.tx, alto: Dp = 28.dp) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
    for (k in t.split('+')) Box(Modifier.background(fundo, RoundedCornerShape(8.dp)).defaultMinSize(minWidth = alto).height(alto).padding(horizontal = 8.dp), Alignment.Center) { T(k, estilo = LETRA_TECLA, cor = cor, linhas = 1) }
}

/** Título de área, com o que vai à direita dele. */
@Composable fun TituloPc(texto: String, modifier: Modifier = Modifier, apoio: String = "", direita: (@Composable RowScope.() -> Unit)? = null) = Row(modifier.fillMaxWidth().heightIn(min = 54.dp).padding(end = 56.dp), Arrangement.spacedBy(16.dp)) {
    Column(Modifier.weight(1f)) { T(texto, Modifier.semantics { heading() }, LETRA_H1); if (apoio.isNotEmpty()) T(apoio, Modifier.padding(top = 4.dp), cor = Cor.t2) }
    direita?.invoke(this)
}

/**
 * A borda que esta parte segue quando o menu recolhe ou a coluna da direita abre: bloco no meio segue o CENTRO, o que encosta à direita segue DIR.
 * Sem isto, a parte segue a borda esquerda da coluna.
 */
@Composable fun Modifier.ancora(a: Ancora): Modifier { val c = LocalColuna.current ?: return this; return if (a == Ancora.ESQ) this else graphicsLayer { translationX = (c.fora(a) - c.fora(Ancora.ESQ)).dp.toPx() } }

/** Recebe arquivo solto em cima desta tela (no celular, nada). A coluna acende e mostra o texto enquanto o arquivo está no ar. */
@Composable fun TelaViva.RecebeArquivos(texto: String, apoio: String = "", icone: Ph = Icone.paperclip, aoSoltar: (List<android.net.Uri>) -> Unit) {
    val c = LocalColuna.current ?: return; val f = rememberUpdatedState(aoSoltar); val r = remember(texto, apoio) { Recebe(texto, apoio, icone) { f.value(it) } }
    DisposableEffect(c, r) { c.recebe[chave] = r; onDispose { if (c.recebe[chave] === r) c.recebe -= chave } }
}

/** O bichinho espia por trás da caixa de escrever. Passou o mouse: ele pula 9 e fica feliz por 1,2 s, uma vez por visita. Ponha antes da caixa, no mesmo Box. */
@Composable internal fun BoxScope.BichinhoDoPc(c: Casca) { val quer = c.espiando?.takeIf { it.chave == c.topo.chave && c.topo.cx != null && c.topo.cx?.linha == null && c.topo.cx?.modo == null }; var e by remember { mutableStateOf(quer) }; if (quer != null) e = quer
    val x by animateFloatAsState(if (quer != null) 1f else 0f, if (quer != null) Mola.viva() else muda(), label = "espia"); var fala by remember(e) { mutableStateOf(false) }
    LaunchedEffect(quer) { if (quer != null) { delay(400); fala = quer.fala != null; if (quer.fala != null) { delay(5000); fala = false; if (!quer.fica) { delay(400); if (c.espiando === quer) c.semBichinho() } } } }
    val f by animateFloatAsState(if (fala && quer != null) 1f else 0f, some(Tempo.T3), label = "fala"); val quem = e ?: return; if (x == 0f && quer == null) return
    val i = remember { MutableInteractionSource() }; val passa by i.collectIsHoveredAsState(); val pulo = remember { Animatable(0f) }; var feliz by remember(e) { mutableStateOf(false) }; val calmo = LocalCalmo.current
    LaunchedEffect(passa) { if (passa && !feliz && !calmo && c.espiando != null) c.escopo.launch { feliz = true; pulo.animateTo(1f, some(150)); pulo.animateTo(0f, some(270)); delay(780); feliz = false } }
    Box(Modifier.align(Alignment.TopEnd).padding(end = 70.dp).offset(y = (-33).dp).hoverable(i).graphicsLayer { translationY = (1 - x) * 38 * density - pulo.value * 9 * density; alpha = x.coerceIn(0f, 1f) }) { Bichinho(if (feliz) Humor.FELIZ else quem.humor) }
    if (quem.fala != null) Box(Modifier.align(Alignment.TopEnd).padding(end = 132.dp).offset(y = (-52).dp).graphicsLayer { alpha = f; val s = .94f + .06f * f; scaleX = s; scaleY = s; translationY = (1 - f) * 4 * density; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 1f) }.solta(RoundedCornerShape(20.dp)).padding(start = 15.dp, end = 15.dp, top = 9.dp, bottom = 10.dp)) { S(quem.fala, cor = Cor.tx, linhas = 1) }
}

/* ---------- a dica, como nó: Modifier.dica não é composição, e nada se refaz ao passar o mouse ---------- */
internal data class DicaElemento(val texto: String, val tecla: String, val doMenu: Boolean = false) : ModifierNodeElement<DicaNo>() {
    override fun create() = DicaNo(this); override fun update(node: DicaNo) { node.d = this }; override fun InspectorInfo.inspectableProperties() { name = "dica" }
}
internal class DicaNo(var d: DicaElemento) : Modifier.Node(), PointerInputModifierNode, GlobalPositionAwareModifierNode, CompositionLocalConsumerModifierNode {
    private var onde: LayoutCoordinates? = null; private var dentro = false; private var mudo = false
    private val mesa get() = currentValueOf(LocalCasca).mesa
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) { onde = coordinates }
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pass != PointerEventPass.Main) return
        when (pointerEvent.type) {
            PointerEventType.Enter -> { dentro = true; val o = onde; if (!mudo && o != null && o.isAttached && pointerEvent.changes.firstOrNull()?.type == PointerType.Mouse) mesa?.dicaEntra(DicaViva(d.texto, d.tecla, o.boundsInWindow(), d.doMenu)) }
            PointerEventType.Exit -> { dentro = false; mudo = false; mesa?.dicaSai() }
            PointerEventType.Press -> { mudo = true; mesa?.dicaSai() }
        }
    }
    override fun onCancelPointerInput() { if (dentro) mesa?.dicaSai(); dentro = false }
    override fun onDetach() { if (dentro) runCatching { mesa?.dicaSai() }; dentro = false }
}

/** Uma camada por cima não deixa o aperto passar para o que está atrás. Só o aperto: segurar também o caminho do mouse faria o Compose cancelar o clique de quem mexe a mão um pouco entre apertar e soltar. */
internal fun Modifier.seguraAperto() = pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Press) e.changes.forEach { it.consume() } } } }
