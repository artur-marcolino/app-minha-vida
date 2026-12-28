package app.minhavida.novo.base

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.Letra.coluna
import kotlin.math.*

/** Quanto o gráfico já cresceu, de 0 a 1: uma vez, na primeira vista (mola lenta). Leia .value só dentro do desenho. */
@Composable fun cresce(chave: Any? = Unit): State<Float> { val a = remember { Animatable(0f) }; LaunchedEffect(chave) { if (a.value < 1f) a.animateTo(1f, Mola.lenta()) }; return a.asState() }

/** O dedo passa pelo gráfico: recebe a posição de 0 a 1 enquanto anda, e null quando solta. Um toque curto vai para aoTocar ou, sem ele, conta como passar e soltar. O menu não se abre com o dedo aqui. */
@Composable fun Modifier.varre(aoTocar: ((Float) -> Unit)? = null, aoPassar: (Float?) -> Unit): Modifier {
    val f = rememberUpdatedState(aoPassar); val tq = rememberUpdatedState(aoTocar)
    return naoPuxaMenu().pointerInput(Unit) { awaitEachGesture {
        val d = awaitFirstDown(requireUnconsumed = false); fun em(x: Float) = (x / size.width).coerceIn(0f, 1f)
        val x = awaitHorizontalTouchSlopOrCancellation(d.id) { c, _ -> c.consume() }
        if (x == null) { val solto = currentEvent.changes.all { !it.pressed && !it.isConsumed }; if (solto) tq.value?.invoke(em(d.position.x)) ?: run { f.value(em(d.position.x)); f.value(null) }; return@awaitEachGesture }
        f.value(em(x.position.x)); horizontalDrag(x.id) { c -> f.value(em(c.position.x)); c.consume() }; f.value(null)
    } }
}

/** Quanto do plano já foi: pizza cheia dentro de um aro. */
@Composable fun Anel(porcento: Int?, tamanho: Dp = 22.dp, modifier: Modifier = Modifier, cor: Color = Cor.pl) = Spacer(modifier.size(tamanho).drawBehind { val u = size.width / 24; drawCircle(cor, 10 * u, style = Stroke(1.9f * u)); if (porcento != null && porcento > 0) drawArc(cor, -90f, 3.6f * porcento.coerceIn(0, 100), true, Offset(5 * u, 5 * u), Size(14 * u, 14 * u)) })

/** Barra de quanto já foi, de 0 a 1. O valor novo escorrega em 320 ms. */
@Composable fun Progresso(valor: Float, modifier: Modifier = Modifier, altura: Dp = 6.dp, cor: Color = Cor.pl, trilho: Color = Cor.tr) {
    val a by animateFloatAsState(valor.coerceIn(0f, 1f), muda(Tempo.T4), label = "progresso")
    Spacer(modifier.fillMaxWidth().height(altura).drawBehind { val r = CornerRadius(size.height / 2); drawRoundRect(trilho, cornerRadius = r); if (a > 0f) drawRoundRect(cor, size = Size(max(size.width * a, size.height), size.height), cornerRadius = r) })
}

/** Uma parte do todo. */
class Parte(val valor: Double, val cor: Color)
/** Uma barra só, dividida em partes, com 3 dp de vão. */
@Composable fun BarraDePartes(partes: List<Parte>, modifier: Modifier = Modifier, altura: Dp = 12.dp) {
    val g = cresce(); val tr = Cor.tr
    Spacer(modifier.fillMaxWidth().height(altura).drawBehind {
        val total = partes.sumOf { it.valor }; val r = CornerRadius(size.height / 2)
        if (total <= 0) return@drawBehind drawRoundRect(tr, cornerRadius = r)
        val vao = 3.dp.toPx(); val util = (size.width - vao * (partes.count { it.valor > 0 } - 1)) * g.value; var x = 0f
        val clip = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width * g.value.coerceAtLeast(.01f), size.height, r)) }
        drawContext.canvas.save(); drawContext.canvas.clipPath(clip); for (p in partes) if (p.valor > 0) { val w = (util * (p.valor / total)).toFloat(); drawRect(p.cor, Offset(x, 0f), Size(w, size.height)); x += w + vao }; drawContext.canvas.restore()
    })
}

/** Uma coluna do gráfico de barras. fraca: previsão ou mês pela metade. */
class Coluna(val rotulo: String, val valor: Double, val texto: String = "", val fraca: Boolean = false)
/**
 * Barras em colunas, com o rótulo embaixo e, se couber, o valor no alto. teto: linha de limite atravessando. Passar o dedo acende uma por vez; tocar na acesa apaga.
 * As barras crescem uma vez; quando o valor muda, vão ao novo tamanho.
 */
@Composable fun Barras(colunas: List<Coluna>, modifier: Modifier = Modifier, altura: Dp = 120.dp, escolhida: Int? = null, teto: Double? = null, mostraValores: Boolean = false, larguraDaBarra: Dp = 46.dp, aoEscolher: ((Int?) -> Unit)? = null) {
    val g = cresce(); val maior = max(colunas.maxOfOrNull { it.valor } ?: 0.0, teto ?: 0.0).coerceAtLeast(1.0) * 1.03; val v = vibrador(); val pl = Cor.pl; val bg = Cor.bg; val tx = Cor.tx; var passando by remember { mutableStateOf<Int?>(null) }; val esc = rememberUpdatedState(escolhida); val ae = rememberUpdatedState(aoEscolher); val n = colunas.size
    val cimaValores = if (mostraValores) 24.dp else 0.dp
    Box(modifier.fillMaxWidth().then(if (aoEscolher != null) Modifier.varre { f -> if (f == null) passando = null else { val i = (f * n).toInt().coerceIn(0, n - 1); if (passando == null && esc.value == i) { ae.value?.invoke(null); passando = i } else if (passando != i) { passando = i; v(Vibra.LEVE); ae.value?.invoke(i) } } } else Modifier)) {
        Row(Modifier.fillMaxWidth()) {
            colunas.forEachIndexed { i, c -> val on = i == escolhida; val h by animateFloatAsState((c.valor / maior).toFloat(), muda(Tempo.T4), label = "coluna")
                val cor by androidx.compose.animation.animateColorAsState(if (c.fraca) Cor.mistura(pl, bg, .28f) else if (on) pl else Cor.mistura(pl, bg, .52f), some(), label = "cor"); val apaga by animateFloatAsState(if (escolhida != null && !on) .6f else 1f, some(), label = "apaga")
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = listOf(c.rotulo, c.texto).filter { it.isNotEmpty() }.joinToString(", "); selected = on; if (aoEscolher != null) onClick { aoEscolher(if (on) null else i); true } }, horizontalAlignment = Alignment.CenterHorizontally) {
                    if (mostraValores) Box(Modifier.height(24.dp).clearAndSetSemantics { }, Alignment.Center) { S(c.texto, linhas = 1, estilo = (if (on) Letra.sForte else Letra.s).coluna(), cor = if (on) tx else Color.Unspecified) }
                    Spacer(Modifier.fillMaxWidth().height(altura).drawBehind { val w = min(larguraDaBarra.toPx(), size.width * .74f); val a = max(size.height * h * g.value, if (c.valor > 0) 2.dp.toPx() else 0f); drawRoundRect(cor, Offset((size.width - w) / 2, size.height - a), Size(w, a), CornerRadius(min(9.dp.toPx(), w / 4)), alpha = apaga) })
                    Box(Modifier.padding(top = 4.dp).clearAndSetSemantics { }) { S(c.rotulo, linhas = 1, estilo = if (on) Letra.sForte else Letra.s, cor = if (on) tx else Color.Unspecified) }
                } }
        }
        if (teto != null) { val y by animateFloatAsState((teto / maior).toFloat(), muda(Tempo.T4), label = "teto"); Spacer(Modifier.padding(top = cimaValores).fillMaxWidth().height(altura).drawBehind { val yy = size.height * (1 - y); drawLine(tx, Offset(0f, yy), Offset(size.width, yy), 1.5.dp.toPx()) }) }
    }
}

/**
 * Linha no tempo, com a área embaixo. pontos: valores igualmente espaçados. faixa: mínimo e máximo de cada ponto a partir de deFaixa (a previsão), em tom claro.
 * teto: linha de limite. Com aoPassar, o dedo mostra um ponto por vez (índice) e null quando solta.
 */
@Composable fun Linha(pontos: List<Double>, modifier: Modifier = Modifier, altura: Dp = 176.dp, faixa: List<ClosedFloatingPointRange<Double>> = emptyList(), teto: Double? = null, descricao: String = "", aoPassar: ((Int?) -> Unit)? = null) {
    val g = cresce(); val pl = Cor.pl; val bg = Cor.bg; val tx = Cor.tx; val ln = Cor.ln; val t2 = Cor.t2; var cur by remember { mutableStateOf<Int?>(null) }; val v = vibrador(); val n = pontos.size + faixa.size; val f = rememberUpdatedState(aoPassar)
    Spacer(modifier.fillMaxWidth().height(altura).semantics { contentDescription = descricao; role = Role.Image }.then(if (aoPassar != null && n > 1) Modifier.varre({ x -> val i = (x * (n - 1)).roundToInt(); cur = if (cur == i) null else i; f.value?.invoke(cur) }) { x -> val i = x?.let { (it * (n - 1)).roundToInt() }; if (i != cur) { cur = i; if (i != null) v(Vibra.LEVE); f.value?.invoke(i) } } else Modifier).drawWithCache {
        val maior = maxOf(pontos.maxOrNull() ?: 0.0, faixa.maxOfOrNull { it.endInclusive } ?: 0.0, teto ?: 0.0).coerceAtLeast(1.0) * 1.06; val alto = size.height - 2.dp.toPx(); val esp = 2.5.dp.toPx()
        fun x(i: Int) = if (n < 2) size.width / 2 else i * size.width / (n - 1)
        fun y(q: Double) = alto - (q / maior).toFloat() * (alto - 8.dp.toPx())
        val lin = Path(); pontos.forEachIndexed { i, q -> if (i == 0) lin.moveTo(x(0), y(q)) else lin.lineTo(x(i), y(q)) }
        val area = Path().apply { addPath(lin); if (pontos.isNotEmpty()) { lineTo(x(pontos.lastIndex), alto); lineTo(x(0), alto); close() } }
        val fx = Path().apply { if (faixa.isNotEmpty() && pontos.isNotEmpty()) { val d = pontos.lastIndex; moveTo(x(d), y(pontos.last())); faixa.forEachIndexed { i, q -> lineTo(x(d + 1 + i), y(q.endInclusive)) }; for (i in faixa.indices.reversed()) lineTo(x(d + 1 + i), y(faixa[i].start)); close() } }
        val cArea = Cor.mistura(pl, bg, .13f); val cFx = Cor.mistura(pl, bg, .17f)
        onDrawBehind {
            drawLine(ln, Offset(0f, alto), Offset(size.width, alto), 1.dp.toPx())
            withTransform({ scale(1f, g.value.coerceAtLeast(.001f), Offset(0f, alto)) }) { drawPath(fx, cFx); drawPath(area, cArea); drawPath(lin, pl, style = Stroke(esp, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
            if (teto != null) drawLine(tx, Offset(0f, y(teto)), Offset(size.width, y(teto)), 1.5.dp.toPx())
            val i = cur; val k = i ?: pontos.lastIndex; if (k >= 0 && n > 0) { val q = if (k < pontos.size) pontos[k] else faixa[k - pontos.size].let { (it.start + it.endInclusive) / 2 }; if (i != null) drawLine(t2, Offset(x(k), 0f), Offset(x(k), alto), 1.25.dp.toPx()); val yy = alto - (alto - y(q)) * g.value; drawCircle(bg, 7.dp.toPx(), Offset(x(k), yy)); drawCircle(pl, 4.75.dp.toPx(), Offset(x(k), yy)) }
        }
    })
}

/** Régua de arrastar: nome, valor e trilho. marcas prendem de leve (com vibração). fim = true quando o dedo solta. */
@Composable fun Regua(nome: String, valor: Float, de: ClosedFloatingPointRange<Float>, passo: Float, texto: String, modifier: Modifier = Modifier, marcas: List<Float> = emptyList(), aoMudar: (Float, Boolean) -> Unit) {
    val v = vibrador(); val am = rememberUpdatedState(aoMudar); val ult = rememberUpdatedState(valor); val bola = if (Cor.escuro) Cor.tx else Cor.sf; val tr = Cor.tr; val pl = Cor.pl; val sf = Cor.sf; val t2 = Cor.t2; var pegou by remember { mutableStateOf(false) }; var preso by remember { mutableStateOf<Float?>(null) }
    val largo = de.endInclusive - de.start; val f by animateFloatAsState(((valor - de.start) / largo).coerceIn(0f, 1f), Mola.firme(), label = "régua"); val halo by animateFloatAsState(if (pegou) 1f else 0f, some(), label = "halo")
    fun escolhe(x: Float, fim: Boolean) { val b = de.start + largo * x.coerceIn(0f, 1f); val m = marcas.minByOrNull { abs(it - b) }?.takeIf { abs(it - b) / largo < .022f }; if (m != preso) { preso = m; if (m != null) v(Vibra.LEVE) }; am.value((m ?: ((b / passo).roundToInt() * passo)).coerceIn(de.start, de.endInclusive), fim) }
    Column(modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row { T(nome, Modifier.weight(1f)); T(texto, estilo = Letra.forte.coluna()) }
        Spacer(Modifier.fillMaxWidth().height(40.dp).semantics { contentDescription = nome; stateDescription = texto; progressBarRangeInfo = ProgressBarRangeInfo(valor, de); setProgress { x -> am.value(x.coerceIn(de.start, de.endInclusive), true); true } }
            .varre { x -> if (x == null) { pegou = false; am.value(ult.value, true) } else { pegou = true; escolhe(x, false) } }
            .drawBehind { val m = 14.dp.toPx(); val w = size.width - 2 * m; val cy = size.height / 2; val e = 6.dp.toPx(); val r = CornerRadius(e / 2); drawRoundRect(tr, Offset(0f, cy - e / 2), Size(size.width, e), r); drawRoundRect(pl, Offset(0f, cy - e / 2), Size(m + w * f, e), r)
                for (k in marcas) if (k in de) drawRoundRect(t2, Offset(m + w * (k - de.start) / largo - 1.25.dp.toPx(), cy - 7.dp.toPx()), Size(2.5.dp.toPx(), 14.dp.toPx()), CornerRadius(1.5.dp.toPx()))
                val c = Offset(m + w * f, cy); if (halo > 0f) drawCircle(pl, m + 9.dp.toPx() * halo, c, alpha = .15f); drawCircle(Color(0x423C0F28), m + 1.dp.toPx(), c + Offset(0f, 1.dp.toPx())); drawCircle(bola, m, c) })
    }
}
