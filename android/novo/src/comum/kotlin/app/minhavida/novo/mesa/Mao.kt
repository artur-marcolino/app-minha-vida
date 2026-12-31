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

/** Rigidez 360 e amortecimento 0,92 do crítico, em posição, tamanho, escala e opacidade: interromper no meio não dá salto. */
private val MOLA: SpringSpec<Float> = spring(.92f, 360f)
/** Uma peça desenhada: um elemento só, levado por mola. Em px, a partir do canto da mesa. */
@Stable internal class Corpo(r: Rect, a: Float, s: Float) {
    val x = Animatable(r.left); val y = Animatable(r.top); val w = Animatable(r.width); val h = Animatable(r.height); val s = Animatable(s); val a = Animatable(a)
    suspend fun vai(r: Rect, s: Float, a: Float, calmo: Boolean, /** na mão dele: o lugar é o do dedo */ preso: Boolean = false, /** no canto: o tamanho também */ canto: Boolean = false) = coroutineScope {
        suspend fun Animatable<Float, AnimationVector1D>.ate(v: Float) { if (calmo) snapTo(v) else animateTo(v, MOLA) }
        if (!preso) { launch { this@Corpo.x.ate(r.left) }; launch { this@Corpo.y.ate(r.top) } }; if (!canto) { launch { w.ate(r.width) }; launch { h.ate(r.height) } }
        launch { this@Corpo.s.ate(s) }; launch { this@Corpo.a.ate(a) }; Unit
    }
}
internal enum class Pega { PECA, LINHA, CANTO, DESLIZA }

/** O que está na mão dele agora, e o que aconteceria se ele soltasse. Tudo em px da mesa. Vale para mouse e dedo. */
@Stable internal class Mao(val est: EstadoDaMesa, private val escopo: CoroutineScope, val vibra: (Vibra) -> Unit) {
    var id by mutableStateOf<String?>(null); private set
    var pega by mutableStateOf(Pega.PECA); private set
    var dedo by mutableStateOf(Offset.Zero); private set
    var previa by mutableStateOf<Arranjo?>(null); private set
    var junta by mutableStateOf<String?>(null); private set
    var guarda by mutableStateOf(false); private set
    var tam by mutableStateOf<Tam?>(null); private set
    /** No celular: a ordem como fica se ele soltar agora. */
    var ordem by mutableStateOf<List<String>?>(null); private set
    val corpos = HashMap<String, Corpo>(); val linhas = HashMap<String, LayoutCoordinates>()
    internal var mesa: LayoutCoordinates? = null; internal var lista: LayoutCoordinates? = null; internal var fala: LayoutCoordinates? = null
    /** A tela já se desenhou uma vez: antes disso ninguém nasce andando. */
    internal var abriu = false; internal val alturas = mutableStateMapOf<String, Int>(); /** a peça com o foco do teclado */ internal var foco: String? = null
    internal fun origem(c: Corpo) = TransformOrigin((agarra.x / max(1f, c.w.value)).coerceIn(0f, 1f), (agarra.y / max(1f, c.h.value)).coerceIn(0f, 1f))
    internal var calmo = false; internal var passo = Offset(1f, 1f); internal var vao = 0f
    /** A linha da lista que virou peça na mão dele: ainda não está na mesa de verdade. */
    val trazida get() = id?.takeIf { pega == Pega.LINHA }
    private var agarra = Offset.Zero; private var de = Offset.Zero; private var base: Arrumacao = emptyMap(); private var visto: Any? = null; private var foto = emptyMap<String, Rect>(); private var pressa = 0f

    /** px: colunas e linhas do lugar, no desenho. */
    fun caixa(r: Ret) = Rect(Offset(r.c * passo.x, r.r * passo.y), Size(r.w * passo.x - vao, r.h * passo.y - vao))
    fun daRaiz(c: LayoutCoordinates?, p: Offset): Offset? { val m = mesa ?: return null; return if (c?.isAttached == true && m.isAttached) m.localPositionOf(c, p) else null }
    fun rect(c: LayoutCoordinates?): Rect? { val m = mesa ?: return null; return if (c?.isAttached == true && m.isAttached) m.localBoundingBoxOf(c, false).takeIf { it.width > 1 && it.height > 1 } else null }

    fun comeca(i: String, qual: Pega, em: Offset) {
        val g = est.grade; pega = qual; de = em; dedo = em; visto = null; previa = null; junta = null; guarda = false; tam = null; ordem = null; pressa = 0f; base = est.lugares.filterValues { it.on && it.id != i }
        if (qual == Pega.LINHA) { val r = rect(linhas[i]) ?: Rect(em, 40f); val q = g.dim(i, Tam.M); val alvo = caixa(Ret(0, 0, q.first, q.second)); corpos[i] = Corpo(r, .4f, 1f); agarra = Offset(min(alvo.width / 2, 200f), 28f) }
        else { val c = corpos[i] ?: return; agarra = em - Offset(c.x.value, c.y.value); if (est.cel) foto = est.visiveis.mapNotNull { l -> corpos[l.id]?.let { k -> l.id to Rect(Offset(k.x.targetValue, k.y.targetValue), Size(k.w.value, k.h.targetValue)) } }.toMap() }
        id = i; est.seguraNaMao(i, true); vibra(Vibra.LEVE); leva(em)
    }
    fun leva(p: Offset) {
        val i = id ?: return; val c = corpos[i] ?: return; pressa = .7f * pressa + .3f * (p.x - dedo.x); dedo = p; val g = est.grade
        if (pega == Pega.DESLIZA) { escopo.launch(start = CoroutineStart.UNDISPATCHED) { c.x.snapTo(foto[i]!!.left + p.x - de.x) }; return }
        if (pega == Pega.CANTO) {
            val w = (p.x - c.x.value).coerceIn(passo.x * 1.4f, g.C * passo.x * 1.1f); val h = (p.y - c.y.value).coerceIn(passo.y * .8f, g.R * passo.y); escopo.launch(start = CoroutineStart.UNDISPATCHED) { c.w.snapTo(w); c.h.snapTo(h) }
            val t = Tam.entries.minBy { val (a, b) = g.dim(i, it); val r = caixa(Ret(0, 0, a, b)); hypot(w - r.width, h - r.height) }
            if (t != tam) { tam = t; val l = est.lugares.getValue(i); val (a, b) = g.dim(i, t); g.arruma(base, i, Ret(l.c.coerceIn(0, g.C - a), l.r.coerceIn(0, g.R - b), a, b, t))?.let { previa = it }; vibra(Vibra.LEVE) }; return
        }
        val x = p.x - agarra.x; val y = p.y - agarra.y; escopo.launch(start = CoroutineStart.UNDISPATCHED) { c.x.snapTo(x); c.y.snapTo(y) }
        val sobreLista = rect(lista)?.contains(p) == true; var j: String? = null; var q: Ret? = null; var k: List<String>? = null
        if (!sobreLista) {
            if (est.cel) { val outras = foto.filterKeys { it != i }; if (p.x > 40) j = outras.entries.firstOrNull { (_, r) -> p.y > r.top + r.height * .25f && p.y < r.top + r.height * .75f }?.key
                val ids = est.visiveis.map { it.id }; k = if (j != null) ids else (ids - i).toMutableList().also { l -> l.add(outras.values.count { p.y > it.center.y }, i) } }
            else { for (l in base.values) { val r = caixa(g.ret(l)); if (p.x > r.left + r.width * .24f && p.x < r.right - r.width * .24f && p.y > r.top + r.height * .24f && p.y < r.bottom - r.height * .24f) j = l.id }
                if (j == null) { val t = est.lugares[i]?.takeIf { it.on }?.t ?: Tam.M; val (w, h) = g.dim(i, t); q = Ret((x / passo.x).roundToInt().coerceIn(0, g.C - w), (y / passo.y).roundToInt().coerceIn(0, g.R - h), w, h, t) } }
        }
        val agora = listOf(sobreLista, j, q, k); if (agora == visto) return; visto = agora; guarda = sobreLista && pega != Pega.LINHA; if (j != junta) { junta = j; if (j != null) vibra(Vibra.LEVE) }; ordem = k
        previa = if (q == null) null else g.arruma(base, i, q) ?: previa
    }
    fun larga(ok: Boolean) {
        val i = id ?: return; val a = previa; val j = junta; val g = guarda; val k = ordem; val q = pega; val t = tam; val longe = dedo.x - de.x; val rapido = pressa
        id = null; previa = null; junta = null; guarda = false; tam = null; ordem = null; est.seguraNaMao(i, false); if (!ok) return
        when {
            q == Pega.DESLIZA -> if (abs(longe) > 110 * densidade || abs(rapido) > 14 * densidade) { vibra(Vibra.MEDIO); est.guarda(listOf(i)) }
            q == Pega.CANTO -> if (a != null && t != est.lugares[i]?.t) est.tamanho(i, a)
            g -> { vibra(Vibra.MEDIO); est.guarda(listOf(i)) }
            j != null -> { vibra(Vibra.MEDIO); est.junta(i, j) }
            est.cel -> k?.let { est.moveNaLista(i, it) }
            a != null -> est.move(i, a)
        }
    }
    internal var densidade = 1f
    /** O nome do que acontece se ele soltar agora. */
    val aviso: String? get() { val i = id ?: return null; return junta?.let { est.nomeDeJuntar(i, it) } ?: if (guarda) "Guardar" else null }
}

/** Ponha na peça: arrastar, apontar, segurar para apontar mais uma e, no celular, deslizar para guardar. Botão e campo dentro dela ficam com o próprio toque. */
@Composable internal fun Modifier.pegaPeca(m: Mao, id: String, aoTocar: (soma: Boolean) -> Unit): Modifier {
    var onde by remember { mutableStateOf<LayoutCoordinates?>(null) }; val toca = rememberUpdatedState(aoTocar)
    return onPlaced { onde = it }.pointerInput(m, id) {
        val folga = 6.dp.toPx(); val alca = 52.dp.toPx()
        awaitEachGesture {
            val d = awaitFirstDown(requireUnconsumed = false); if (currentEvent.buttons.isSecondaryPressed) return@awaitEachGesture; val mouse = d.type == PointerType.Mouse
            // o toque é do campo ou do botão de dentro; no celular, deslizar por cima deles ainda guarda a peça
            val tomado = d.isConsumed; if (tomado && (!m.est.cel || mouse)) return@awaitEachGesture; val soma = currentEvent.keyboardModifiers.let { it.isShiftPressed || it.isCtrlPressed }
            val naAlca = !m.est.cel || mouse || !tomado && d.position.x < alca && d.position.y < alca * 1.15f; var segurou = false; var andou = false; var fim = false
            fun p(o: Offset) = m.daRaiz(onde, o)
            if (naAlca && m.est.cel) d.consume()
            while (!fim) {
                val e = if (!andou && !mouse && !segurou && !tomado) withTimeoutOrNull(max(1L, 430 - (currentEvent.changes.first().uptimeMillis - d.uptimeMillis))) { awaitPointerEvent() } else awaitPointerEvent()
                if (e == null) { segurou = true; m.vibra(Vibra.MEDIO); toca.value(true); continue }
                val c = e.changes.firstOrNull { it.id == d.id } ?: break
                if (!andou) {
                    if (c.changedToUp()) { if (!segurou && !tomado && !c.isConsumed) { c.consume(); toca.value(soma) }; return@awaitEachGesture }
                    if (c.isConsumed) return@awaitEachGesture // a rolagem ficou com o dedo
                    val v = c.position - d.position; if (v.getDistance() < folga) continue; if (segurou) continue
                    if (naAlca) m.comeca(id, Pega.PECA, p(d.position) ?: return@awaitEachGesture) else if (abs(v.x) > abs(v.y) * 1.3f) m.comeca(id, Pega.DESLIZA, p(d.position) ?: return@awaitEachGesture) else return@awaitEachGesture
                    andou = true
                }
                c.consume(); if (c.changedToUp() || !c.pressed) { if (m.id != null) { p(c.position)?.let(m::leva); m.larga(true) }; fim = true } else if (m.id == null) fim = true /* o Esc cancelou */ else p(c.position)?.let(m::leva)
            }
            if (!fim) m.larga(false)
        }
    }
}
/** O canto que estica, e a linha da lista que ele arrasta para a mesa. */
@Composable internal fun Modifier.puxa(m: Mao, id: String, qual: Pega): Modifier { var onde by remember { mutableStateOf<LayoutCoordinates?>(null) }
    return onPlaced { onde = it }.pointerInput(m, id) { awaitEachGesture {
        val d = awaitFirstDown(requireUnconsumed = false); if (currentEvent.buttons.isSecondaryPressed) return@awaitEachGesture; if (qual == Pega.CANTO) d.consume(); var andou = false
        while (true) { val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == d.id } ?: break
            if (!andou) { if (!c.pressed) return@awaitEachGesture; if ((c.position - d.position).getDistance() < 6.dp.toPx()) continue; if (qual == Pega.LINHA && d.type != PointerType.Mouse) return@awaitEachGesture; m.comeca(id, qual, m.daRaiz(onde, d.position) ?: return@awaitEachGesture); andou = true }
            c.consume(); m.daRaiz(onde, c.position)?.let(m::leva); if (!c.pressed) { m.larga(true); return@awaitEachGesture }; if (m.id == null) return@awaitEachGesture }
        m.larga(false)
    } }
}
