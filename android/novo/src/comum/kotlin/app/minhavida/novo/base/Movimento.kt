package app.minhavida.novo.base

import androidx.compose.animation.core.*
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import java.text.NumberFormat

/*
 * Os números de prototipo/base/MOVIMENTO.md. O movimento explica o que mudou, obedece ao dedo e pode ser interrompido. Nada se mexe com a tela parada, fora o que mostra trabalho.
 * Regra de custo: leia o valor animado dentro de graphicsLayer { }, drawBehind { } ou offset { }, nunca no corpo da função. No corpo, a tela inteira se refaz a cada quadro.
 */

/** Molas: posição, tamanho e gesto. Mudar o destino no meio guarda a velocidade. */
object Mola {
    /** Tela que abre de dentro do que foi tocado; voltar com prévia. */
    fun <T> tela(): SpringSpec<T> = spring(.95f, 420f)
    /** Folha e menu. */
    fun <T> folha(): SpringSpec<T> = spring(.92f, 380f)
    /** Arrastar item, encaixar no lugar. */
    fun <T> firme(): SpringSpec<T> = spring(1f, 900f)
    /** Só em momento raro: bichinho, conclusão, voz. */
    fun <T> viva(): SpringSpec<T> = spring(.72f, 500f)
    /** Gráfico que cresce, voz que respira. */
    fun <T> lenta(): SpringSpec<T> = spring(1f, 180f)
}
/** Tempos em ms: cor, opacidade, altura pequena. */
object Tempo {
    /** Encostar o dedo. */ const val T1 = 100
    /** Cor, opacidade, soltar o dedo, trocar ícone. */ const val T2 = 160
    /** Altura da caixa, barras que saem e voltam, aba, interruptor. */ const val T3 = 220
    /** O que é grande e raro. */ const val T4 = 320
}
object Curva {
    /** O que entra ou sai. */ val sai = CubicBezierEasing(.23f, 1f, .32f, 1f)
    /** O que muda de lugar ou tamanho. */ val fo = CubicBezierEasing(.32f, .72f, 0f, 1f)
    /** O que atravessa a tela. */ val anda = CubicBezierEasing(.77f, 0f, .175f, 1f)
}
fun <T> some(ms: Int = Tempo.T2): TweenSpec<T> = tween(ms, easing = Curva.sai)
fun <T> muda(ms: Int = Tempo.T3): TweenSpec<T> = tween(ms, easing = Curva.fo)

/** O dono pediu menos movimento no Android. Lá as animações do Compose já saltam sozinhas; use isto só para não ligar o que é enfeite. */
val LocalCalmo = staticCompositionLocalOf { false }

/** Vibração. LEVE: marcar, soltar no lugar, trocar aba, passar do ponto. MEDIO: confirmar. PRONTO: concluir. ERRO: não deu. */
enum class Vibra(internal val tipo: HapticFeedbackType) { LEVE(HapticFeedbackType.SegmentTick), MEDIO(HapticFeedbackType.Confirm), PRONTO(HapticFeedbackType.Confirm), ERRO(HapticFeedbackType.Reject) }
fun HapticFeedback.vibrar(v: Vibra = Vibra.LEVE) = performHapticFeedback(v.tipo)
@Composable fun vibrador(): (Vibra) -> Unit { val h = LocalHapticFeedback.current; return remember(h) { { v: Vibra -> h.vibrar(v) } } }

private val DUAS: NumberFormat = NumberFormat.getNumberInstance(app.minhavida.nucleo.PT).apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }
/** Número que conta até o valor novo (480 ms), só quando muda na frente dele; na primeira vez já aparece pronto. */
@Composable fun NumeroQueConta(valor: Double, modifier: Modifier = Modifier, estilo: TextStyle = Letra.numero, cor: Color = Color.Unspecified, formato: (Double) -> String = { DUAS.format(it) }) {
    val a = remember { Animatable(1f) }; var de by remember { mutableDoubleStateOf(valor) }; var para by remember { mutableDoubleStateOf(valor) }
    LaunchedEffect(valor) { if (valor != para) { de += (para - de) * a.value; para = valor; a.snapTo(0f); a.animateTo(1f, tween(480, easing = CubicBezierEasing(.165f, .84f, .44f, 1f))) } }
    val x = a.value; T(formato(if (x == 1f) para else de + (para - de) * x), modifier, estilo, cor, 1)
}

/** Entre a e b: f de 0 a 1 (pode passar, no balanço da mola). */
fun entre(a: Float, b: Float, f: Float): Float = a + (b - a) * f

/** Item de lista que muda de ordem, entra ou sai: ponha como o primeiro modificador do item, e dê key a cada um. */
fun LazyItemScope.animado(modifier: Modifier = Modifier): Modifier = with(modifier) { animateItem(some(Tempo.T3), muda(260), some(120)) }

/** Entrada em cascata, uma vez, na primeira vez que a tela abre: no máximo 8 itens, 28 ms entre eles. */
@Composable fun Modifier.cascata(i: Int, ligada: Boolean = true): Modifier {
    if (i >= 8 || !ligada || LocalCalmo.current) return this
    val a = remember { Animatable(0f) }; LaunchedEffect(Unit) { a.animateTo(1f, tween(260, i * 28, Curva.sai)) }
    return graphicsLayer { val x = a.value; alpha = x; translationY = (1 - x) * 8.dp.toPx() }
}
/** Peça que surge: sobe 8 dp e aparece. */
@Composable fun Modifier.surge(ms: Int = Tempo.T3, atraso: Int = 0): Modifier {
    val a = remember { Animatable(0f) }; LaunchedEffect(Unit) { a.animateTo(1f, tween(ms, atraso, Curva.sai)) }
    return graphicsLayer { val x = a.value; alpha = x; translationY = (1 - x) * 8.dp.toPx() }
}
