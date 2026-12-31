package app.minhavida.novo.quadro

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Onde o robô cairia agora: numa coluna que o recebe, ou em outro lugar da fila (pos). */
internal data class Destino(val coluna: ColunaDoQuadro, val pos: Int = -1)

/**
 * O dedo pega o ROBÔ, e o cartão fica esperando no lugar. Com o dedo é preciso segurar 240 ms parado: rolar ou encostar nunca leva ninguém. Com o mouse, andar 6 px apertado.
 * Tudo o que ele faz existe também em botão ("Começar", a seta e o "…").
 */
@Stable internal class Arrasto(private val escopo: CoroutineScope, private val d: Float) {
    internal val densidade get() = d
    /** Quem está no ar; nulo: ninguém. */
    var item by mutableStateOf<Um?>(null); private set
    var destino by mutableStateOf<Destino?>(null); private set
    /** A fila como fica se ele soltar agora: os cartões já abrem espaço. */
    var ordem by mutableStateOf<List<String>?>(null)
    private val vai = Animatable(0f); private val cai = Animatable(0f)
    internal var dedo by mutableStateOf(Offset.Zero); private var de = Rect.Zero; private var para = Offset.Zero; internal var largura = 96.dp; internal var alto = 14.dp; internal var fim = .24f
    internal var raiz: LayoutCoordinates? = null
    private val cartoes = LinkedHashMap<String, Pair<Um, LayoutCoordinates>>(); private val robos = HashMap<String, LayoutCoordinates>(); private val livres = HashMap<String, LayoutCoordinates>()
    /** Onde cada coluna recebe: os lugares da faixa no celular, as colunas inteiras no computador. */
    internal val alvos = HashMap<ColunaDoQuadro, LayoutCoordinates>()
    /** Quem é o destino do dedo aqui, e o que fazer. Preenchidos pela tela. */
    internal var onde: (Offset, Um) -> Destino? = { _, _ -> null }
    internal var solta: (Um, Destino?) -> Unit = { _, _ -> }; internal var vibra: (Vibra) -> Unit = {}; internal var pode: () -> Boolean = { true }; internal var pegou: () -> Unit = {}

    internal fun lugar(c: LayoutCoordinates?): Rect? { val r = raiz ?: return null; return if (c == null || !c.isAttached || !r.isAttached) null else r.localBoundingBoxOf(c, false) }
    internal fun poe(u: Um, c: LayoutCoordinates) { cartoes[u.chave] = u to c }
    internal fun poeRobo(k: String, c: LayoutCoordinates) { robos[k] = c }
    internal fun poeLivre(k: String, c: LayoutCoordinates) { livres[k] = c }
    internal fun esquece(k: String) { cartoes.remove(k); robos.remove(k) }; internal fun esqueceLivre(k: String) { livres.remove(k) }
    /** O cartão embaixo do dedo, se o dedo não está num botão dele. Só a parte de cima, onde está o robô. */
    internal fun em(p: Offset): Um? { if (livres.values.any { lugar(it)?.contains(p) == true }) return null
        return cartoes.values.lastOrNull { (u, c) -> val r = lugar(c); val b = lugar(robos[u.chave]); r != null && b != null && p.x in r.left..r.right && p.y in r.top..maxOf(b.bottom, r.top) }?.first }
    /** Os cartões de uma coluna, de cima para baixo, com o pé de cada um. */
    internal fun pes(c: ColunaDoQuadro): List<Pair<String, Float>> = cartoes.values.filter { it.first.coluna == c }.mapNotNull { (u, l) -> lugar(l)?.let { u to it } }.sortedBy { it.second.top }.map { (u, r) -> (u.agente?.id ?: u.chave) to r.bottom }

    internal fun pega(u: Um, p: Offset) { de = lugar(robos[u.chave]) ?: return; dedo = p; destino = null; ordem = null; item = u; vibra(Vibra.MEDIO); pegou(); escopo.launch { cai.snapTo(0f); vai.snapTo(0f); vai.animateTo(1f, Mola.firme()) }; leva(p) }
    internal fun leva(p: Offset) { val u = item ?: return; dedo = p; val x = onde(p, u); if (x != destino) { destino = x; if (x != null) vibra(Vibra.LEVE) } }
    internal fun larga(ok: Boolean) { val u = item ?: return; val x = if (ok) destino else null; val certo = x != null && (x.pos >= 0 || podeIr(u.coluna, u.estado)?.first == x.coluna)
        escopo.launch {
            if (certo && x!!.pos < 0) { val r = lugar(alvos[x.coluna]); if (r != null) { para = Offset(r.center.x, r.top + r.height * .34f); cai.animateTo(1f, muda(180)) } } else vai.animateTo(0f, some(280))
            item = null; destino = null; solta(u, x); ordem = null; vai.snapTo(0f); cai.snapTo(0f)
        } }
    /** Onde desenhar o robô, em px, e o tamanho dele (1 = largura). */
    internal fun quadro(): Triple<Float, Float, Float> { val w = largura.value * d; val h = w * Robo.ALTO / Robo.LARGO; val e0 = de.width / w; val t = vai.value; val fx = dedo.x - w * 13 / 32; val fy = dedo.y - h - alto.value * d
        val x = entre(de.left, fx, t); val y = entre(de.top, fy, t); val e = entre(e0, 1f, t); val k = cai.value; return if (k == 0f) Triple(x, y, e) else Triple(entre(x, para.x - w * fim * 13 / 32, k), entre(y, para.y - h * fim / 2, k), entre(e, fim, k)) }
}
internal val LocalArrasto = staticCompositionLocalOf<Arrasto> { error("fora do quadro") }
@Composable internal fun rememberArrasto(): Arrasto { val e = rememberCoroutineScope(); val d = androidx.compose.ui.platform.LocalDensity.current.density; return remember(d) { Arrasto(e, d) } }

/** Onde está cada cartão e cada robô, para o dedo achar. */
@Composable internal fun Modifier.cartaoNoAr(a: Arrasto, u: Um): Modifier { val g = rememberUpdatedState(u); DisposableEffect(a, u.chave) { onDispose { a.esquece(u.chave) } }; var l by remember { mutableStateOf<LayoutCoordinates?>(null) }; SideEffect { l?.let { a.poe(g.value, it) } }; return onPlaced { l = it; a.poe(g.value, it) } }
@Composable internal fun Modifier.roboNoAr(a: Arrasto, u: Um): Modifier { val fora = a.item?.chave == u.chave; return onPlaced { a.poeRobo(u.chave, it) }.graphicsLayer { alpha = if (fora) 0f else 1f } }
@Composable internal fun Modifier.naoPega(a: Arrasto, k: String): Modifier { DisposableEffect(a, k) { onDispose { a.esqueceLivre(k) } }; return onPlaced { a.poeLivre(k, it) } }

private const val SEGURA = 240L
/** Ponha na raiz da tela: o gesto é visto antes de quem está dentro, e a partir da pega ninguém mais recebe nada (nem a rolagem, nem o toque do cartão). */
internal fun Modifier.levaRobos(a: Arrasto): Modifier = onPlaced { a.raiz = it }.pointerInput(a) {
    awaitEachGesture {
        val d = awaitFirstDown(false, PointerEventPass.Initial); if (a.item != null || !a.pode()) return@awaitEachGesture; val u = a.em(d.position) ?: return@awaitEachGesture
        val mouse = d.type == PointerType.Mouse; if (mouse && currentEvent.buttons.isSecondaryPressed) return@awaitEachGesture; var p = d.position
        if (mouse) { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); val ch = e.changes.firstOrNull { it.id == d.id } ?: return@awaitEachGesture; if (!ch.pressed) return@awaitEachGesture; p = ch.position; if ((p - d.position).getDistance() > 6.dp.toPx()) break } }
        else { val desistiu = withTimeoutOrNull(SEGURA) { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); val ch = e.changes.firstOrNull { it.id == d.id }; if (ch == null || !ch.pressed || e.changes.size > 1 || (ch.position - d.position).getDistance() > 9.dp.toPx()) break }; true }; if (desistiu != null) return@awaitEachGesture }
        a.pega(u, p); var ok = false
        try { while (a.item != null) { val e = awaitPointerEvent(PointerEventPass.Initial); val ch = e.changes.firstOrNull { it.id == d.id }; e.changes.forEach { it.consume() }; if (ch == null) break; if (!ch.pressed) { ok = true; break }; a.leva(ch.position) } } finally { a.larga(ok) }
    }
}

/** O robô no dedo, por cima de tudo. */
@Composable internal fun RoboNoAr(a: Arrasto) { val u = a.item ?: return
    Box(Modifier.graphicsLayer { val (x, y, e) = a.quadro(); transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f); translationX = x.roundToInt().toFloat(); translationY = y.roundToInt().toFloat(); scaleX = e; scaleY = e }.clearAndSetSemantics { }) { UmRobo(u, a.largura) } }
