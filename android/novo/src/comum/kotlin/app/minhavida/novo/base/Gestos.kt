package app.minhavida.novo.base

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.node.*
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize

internal object PrendeGesto : ModifierNodeElement<PrendeGestoNo>() {
    override fun create() = PrendeGestoNo(); override fun update(node: PrendeGestoNo) {}
    override fun InspectorInfo.inspectableProperties() { name = "naoPuxaMenu" }
    override fun equals(other: Any?) = other === this; override fun hashCode() = 77
}
internal class PrendeGestoNo : Modifier.Node(), PointerInputModifierNode, CompositionLocalConsumerModifierNode {
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) { if (pass == PointerEventPass.Initial && pointerEvent.type == PointerEventType.Press) currentValueOf(LocalCasca).gestoPreso = true }
    override fun onCancelPointerInput() {}
}

/**
 * Arrastar de lado, depois que ninguém de dentro quis o gesto. pode(x) decide no primeiro toque; so = +1 só para a direita, -1 só para a esquerda, 0 os dois.
 * Ponha ANTES do graphicsLayer que move a peça: dentro da camada, a posição do dedo anda junto com ela e a velocidade sai errada.
 * move recebe o quanto andou desde que começou; fim, a velocidade em px por segundo.
 */
@Composable internal fun Modifier.arrastaDeLado(chave: Any?, so: Int, pode: (Float) -> Boolean, comeca: () -> Unit, move: (Float) -> Unit, fim: (Float) -> Unit): Modifier {
    val p = rememberUpdatedState(pode); val c = rememberUpdatedState(comeca); val m = rememberUpdatedState(move); val f = rememberUpdatedState(fim)
    return pointerInput(chave, so) {
        awaitEachGesture {
            val d = awaitFirstDown(requireUnconsumed = false); if (!p.value(d.position.x)) return@awaitEachGesture
            val vt = VelocityTracker(); vt.addPointerInputChange(d); var andou = 0f
            val x = awaitHorizontalTouchSlopOrCancellation(d.id) { ch, sobra -> if (so == 0 || sobra * so > 0) { ch.consume(); andou = sobra } } ?: return@awaitEachGesture
            c.value(); m.value(andou)
            val ok = horizontalDrag(x.id) { ch -> andou += ch.positionChange().x; vt.addPointerInputChange(ch); ch.consume(); m.value(andou) }
            f.value(if (ok) vt.calculateVelocity().x else 0f)
        }
    }
}
