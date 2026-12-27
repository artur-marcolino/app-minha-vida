package app.minhavida.novo.base

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Encolhe enquanto o dedo está em cima: 100 ms para ir, 160 para voltar, e volta de onde estiver. Dentro de lista, espera o dedo decidir se rola. */
private data class Encolhe(val ate: Float) : IndicationNodeFactory { override fun create(interactionSource: InteractionSource): DelegatableNode = No(interactionSource, ate)
    private class No(private val i: InteractionSource, private val ate: Float) : Modifier.Node(), DrawModifierNode {
        private val e = Animatable(1f)
        override fun onAttach() { coroutineScope.launch { var ida: Job? = null; i.interactions.collect { x -> when (x) {
            is PressInteraction.Press -> ida = launch { e.animateTo(ate, some(Tempo.T1)) }
            is PressInteraction.Release, is PressInteraction.Cancel -> { val a = ida; launch { a?.join(); e.animateTo(1f, some(Tempo.T2)) } } // toque curto: termina de encostar antes de soltar
        } } } }
        override fun ContentDrawScope.draw() { val s = e.value; if (s == 1f) drawContent() else scale(s) { this@draw.drawContent() } }
    }
}
/** Linha: acende um fundo de 7% da tinta, 12 dp para fora dos lados. Com mouse, acende de leve ao passar. */
private data class Acende(val cor: Color, val fora: Dp, val canto: Dp) : IndicationNodeFactory { override fun create(interactionSource: InteractionSource): DelegatableNode = No(interactionSource, this)
    private class No(private val i: InteractionSource, private val p: Acende) : Modifier.Node(), DrawModifierNode {
        private val e = Animatable(0f)
        override fun onAttach() { coroutineScope.launch { var ida: Job? = null; var mouse = 0f; i.interactions.collect { x -> when (x) {
            is PressInteraction.Press -> ida = launch { e.animateTo(1f, some(60)) }
            is PressInteraction.Release, is PressInteraction.Cancel -> { val a = ida; launch { a?.join(); e.animateTo(mouse, some(Tempo.T3)) } }
            is HoverInteraction.Enter -> { mouse = .6f; launch { e.animateTo(.6f, some(Tempo.T1)) } }
            is HoverInteraction.Exit -> { mouse = 0f; launch { e.animateTo(0f, some(Tempo.T2)) } }
        } } } }
        override fun ContentDrawScope.draw() { val a = e.value; if (a > 0f) { val f = p.fora.toPx(); drawRoundRect(p.cor.copy(alpha = .07f * a), Offset(-f, 0f), Size(size.width + 2 * f, size.height), CornerRadius(p.canto.toPx().coerceAtMost(size.height / 2))) }; drawContent() }
    }
}

/**
 * Toque de botão: a peça encolhe de leve. Ponha ANTES da sombra e do fundo, para tudo encolher junto.
 * nome: o que o leitor de tela diz (obrigatório quando só há ícone). aoSegurar: toque longo.
 */
@Composable fun Modifier.toque(nome: String? = null, escala: Float = .965f, ligado: Boolean = true, papel: Role = Role.Button, aoSegurar: (() -> Unit)? = null, aoTocar: () -> Unit): Modifier =
    combinedClickable(interactionSource = null, indication = Encolhe(escala), enabled = ligado, role = papel, onLongClick = aoSegurar, onClick = aoTocar).then(if (nome != null) Modifier.semantics { contentDescription = nome } else Modifier)

/** Toque de linha de lista: acende em vez de encolher. fora: quanto o fundo passa dos lados (0 em cartão). */
@Composable fun Modifier.toqueLinha(nome: String? = null, fora: Dp = 12.dp, canto: Dp = 20.dp, ligado: Boolean = true, papel: Role = Role.Button, aoSegurar: (() -> Unit)? = null, aoTocar: () -> Unit): Modifier =
    combinedClickable(interactionSource = null, indication = Acende(Cor.tx, fora, canto), enabled = ligado, role = papel, onLongClick = aoSegurar, onClick = aoTocar).then(if (nome != null) Modifier.semantics { contentDescription = nome } else Modifier)
/** O mesmo, para uma escolha entre várias: o leitor de tela diz qual está marcada. */
@Composable fun Modifier.escolha(marcada: Boolean, fora: Dp = 12.dp, papel: Role = Role.RadioButton, aoTocar: () -> Unit): Modifier = selectable(marcada, interactionSource = null, indication = Acende(Cor.tx, fora, 20.dp), role = papel, onClick = aoTocar)
