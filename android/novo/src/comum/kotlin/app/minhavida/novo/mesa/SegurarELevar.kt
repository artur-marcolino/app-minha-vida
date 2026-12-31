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

/* Segurar escolhe; levar junta uma coisa na outra, muda a ordem das fixadas ou solta na barra. Só na Mesa do celular. */

internal enum class Solta { JUNTA, ANTES, DEPOIS, BARRA }
/** O que aconteceria se ele soltasse agora. */
internal class Alvo(val id: String, val o: Solta)
@Stable internal class Leva(val lei: LeituraDaMesa, val est: EstadoDaMesa, val vibra: (Vibra) -> Unit) {
    class Lugar(val c: LayoutCoordinates, val fixa: Boolean, val fala: Boolean)
    val lugares = HashMap<String, Lugar>(); val barra = HashMap<String, LayoutCoordinates>(); var raiz: LayoutCoordinates? = null
    /** O que está na mão, levado ao menos 8 dp. */
    var id by mutableStateOf<String?>(null); private set
    var dedo by mutableStateOf(Offset.Zero); private set
    var alvo by mutableStateOf<Alvo?>(null); private set
    var de = Rect.Zero; private set; private var pegou = Offset.Zero; var fixa = false; private set
    val canto get() = de.topLeft + dedo - pegou
    private fun rect(c: LayoutCoordinates?): Rect? = raiz?.let { r -> if (c?.isAttached == true && r.isAttached) r.localBoundingBoxOf(c) else null }
    fun daRaiz(c: LayoutCoordinates?, p: Offset): Offset? = raiz?.let { r -> if (c?.isAttached == true && r.isAttached) r.localPositionOf(c, p) else null }
    fun segurou(i: String) { vibra(Vibra.MEDIO); if (i !in est.sel) est.aponta(i, true); if (est.sel.size > 3) est.solta(est.sel.first()) }
    fun comeca(i: String, p: Offset) { val l = lugares[i] ?: return; de = rect(l.c) ?: return; fixa = l.fixa; pegou = p; dedo = p; id = i }
    fun leva(p: Offset) { val i = id ?: return; dedo = p; val n = acha(i, p); if (n?.id != alvo?.id || n?.o != alvo?.o) { alvo = n; if (n != null) vibra(Vibra.LEVE) } }
    private fun acha(i: String, p: Offset): Alvo? {
        for ((k, c) in barra) if (k in listOf("falar", "fixar", "guardar") && rect(c)?.contains(p) == true) return Alvo(k, Solta.BARRA)
        for ((x, l) in lugares) { if (x == i || l.fala) continue; val r = rect(l.c) ?: continue; if (!r.contains(p)) continue; val f = (p.x - r.left) / r.width; return if (l.fixa && fixa && (f < .24f || f > .76f)) Alvo(x, if (f < .5f) Solta.ANTES else Solta.DEPOIS) else Alvo(x, Solta.JUNTA) }
        return null }
    /** Devolve o que ficou na mão e onde caiu; quem desenha faz. */
    fun larga(ok: Boolean): Pair<String, Alvo?>? { val i = id ?: return null; val a = alvo; id = null; alvo = null; return if (ok) i to a else null }
    val nome: String? get() { val a = alvo ?: return null; val i = id ?: return null; return when (a.o) { Solta.JUNTA -> lei.nomeDeJuntar(listOf(i, a.id)); Solta.BARRA -> when (a.id) { "falar" -> "Falar"; "guardar" -> "Guardar"; else -> if (lei.fixada(i)) "Soltar" else "Fixar" }; else -> "Mover para cá" } }
    fun solta(ok: Boolean) { val (i, a) = larga(ok) ?: return est.soltaTudo(); if (a == null) return est.soltaTudo(); vibra(Vibra.MEDIO)
        when (a.o) { Solta.JUNTA -> lei.junta(i, a.id); Solta.ANTES -> lei.move(i, a.id, false); Solta.DEPOIS -> lei.move(i, a.id, true); Solta.BARRA -> { val l = est.sel.ifEmpty { listOf(i) }; when (a.id) { "falar" -> lei.fala(l); "guardar" -> lei.guardar(l); else -> lei.fixar(l) } } } }
}
private const val SEGURA = 380L
/** Ponha no que se escolhe: tocar abre (ou soma, se já há algo escolhido), segurar 380 ms escolhe, e segurar e levar arrasta. fala: só escolhe, não se leva. */
@Composable internal fun Modifier.segura(m: Leva, id: String, nome: String, fixa: Boolean = false, fala: Boolean = false, aoTocar: () -> Unit): Modifier {
    var onde by remember { mutableStateOf<LayoutCoordinates?>(null) }; val toca = rememberUpdatedState { if (m.est.sel.isNotEmpty()) { if (id in m.est.sel) m.est.solta(id) else m.segurou(id) } else aoTocar() }; val chave = if (fixa) "$id#" else id
    DisposableEffect(chave) { onDispose { m.lugares.remove(chave.removeSuffix("#")) } }
    return onPlaced { onde = it; m.lugares[id] = Leva.Lugar(it, fixa, fala) }.semantics { if (!fala) { role = Role.Button; contentDescription = nome; onClick { toca.value(); true } }; onLongClick("Escolher") { m.segurou(id); true }; selected = id in m.est.sel }
        .pointerInput(m, id) { awaitEachGesture {
            val d = awaitFirstDown(requireUnconsumed = !fala); if (d.isConsumed && fala) return@awaitEachGesture; val folga = 8.dp.toPx(); var na = false; var leva = false
            while (true) {
                val e = if (na) awaitPointerEvent(PointerEventPass.Initial) else withTimeoutOrNull(max(1L, SEGURA - (currentEvent.changes.first().uptimeMillis - d.uptimeMillis))) { awaitPointerEvent() }
                if (e == null) { na = true; m.segurou(id); continue }
                val c = e.changes.firstOrNull { it.id == d.id } ?: break
                if (!na) { if (c.changedToUp()) { if (!c.isConsumed && (!fala || m.est.sel.isNotEmpty())) { c.consume(); toca.value() }; return@awaitEachGesture }; if (c.isConsumed || (c.position - d.position).getDistance() > folga) return@awaitEachGesture; continue }
                c.consume(); val p = m.daRaiz(onde, c.position)
                if (!c.pressed) { if (leva) { p?.let(m::leva); m.solta(true) }; return@awaitEachGesture }
                if (fala || p == null) continue
                if (!leva && (c.position - d.position).getDistance() > folga) { leva = true; m.comeca(id, m.daRaiz(onde, d.position) ?: p) }
                if (leva) m.leva(p)
            }
            if (leva) m.solta(false)
        } }
}
/** O nome do que acontece se ele soltar, e a coisa que vai com o dedo. */
@Composable internal fun BoxScope.NaMao(m: Leva, conteudo: @Composable (String, Boolean) -> Unit) { val i = m.id ?: return; val d = LocalDensity.current
    Box(Modifier.zIndex(60f).offset { m.canto.round() }.width(with(d) { m.de.width.toDp() }).graphicsLayer { val s = if (m.alvo?.o == Solta.BARRA) .5f else 1.03f; scaleX = s; scaleY = s; alpha = .96f }.solta(RoundedCornerShape(22.dp), altura = 22.dp)) { conteudo(i, m.fixa) }
    val x = m.nome ?: return; Box(Modifier.zIndex(61f).layout { me, k -> val p = me.measure(k.copy(minWidth = 0, minHeight = 0)); layout(0, 0) { val f = 12.dp.roundToPx(); p.place((m.dedo.x.roundToInt() - p.width / 2).coerceIn(f, max(f, k.maxWidth - p.width - f)), (m.dedo.y.roundToInt() - 92.dp.roundToPx()).coerceAtLeast(8.dp.roundToPx())) } }.background(Cor.tx, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp)) { T(x, estilo = TITULO_DA_PECA, cor = Cor.bg, linhas = 1) } }
