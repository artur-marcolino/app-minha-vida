package app.minhavida.novo.financas

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/* Os gráficos menores: meses contra o teto, o fechamento do mês, o que mudou, uma categoria mês a mês. */

/** Meses contra o teto. cheio: com os valores no alto (computador). O dedo passa e a coluna acompanha; tocar no marcado volta ao mês típico. */
@Composable internal fun Meses(l: List<MesDaVida>, teto: () -> Double, escolhido: String?, esc: Escrita, modifier: Modifier = Modifier, altura: Dp = 54.dp, cheio: Boolean = false, aoEscolher: (String?) -> Unit) {
    val cf = coresFin(); val v = vibrador(); val tx = Cor.tx; val tr = Cor.tr; val n = l.size; if (n == 0) return; val mx by remember(l, teto) { derivedStateOf { max(teto(), l.maxOf { it.valor + it.ev }) * 1.03 } }; val on = rememberUpdatedState(escolhido); val ae = rememberUpdatedState(aoEscolher); val ls = rememberUpdatedState(l); val h by animateFloatAsState(mx.toFloat(), muda(Tempo.T4), label = "escala"); val cima = if (cheio) 24.dp else 0.dp
    fun em(f: Float) = ls.value.let { it[(f * it.size).toInt().coerceIn(0, it.size - 1)].mes }
    Box(modifier.varre({ f -> v(Vibra.LEVE); val m = em(f); ae.value(if (on.value == m) null else m) }) { f -> if (f != null) { val m = em(f); if (m != on.value) { v(Vibra.LEVE); ae.value(m) } } }) {
        Row(Modifier.fillMaxWidth()) { for (m in l) key(m.mes) { val sel = escolhido == m.mes; val fora = escolhido != null && !sel; val coube by remember(m, teto) { derivedStateOf { m.valor <= teto() } }
            val valor by animateFloatAsState(m.valor.toFloat(), muda(Tempo.T4), label = "valor"); val ev by animateFloatAsState((m.valor + m.ev).toFloat(), muda(Tempo.T4), label = "ev"); val ja by animateFloatAsState(m.ja.toFloat(), muda(Tempo.T4), label = "já")
            val cor by animateColorAsState(if (m.previsto) cf.previsto else if (sel) cf.cheia else cf.clara, some(), label = "cor"); val corJa by animateColorAsState(if (sel) cf.cheia else cf.clara, some(), label = "cor já"); val apaga by animateFloatAsState(if (fora) .6f else 1f, some(), label = "apaga")
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { role = Role.Button; selected = sel; contentDescription = "${nomeDoMes(m.mes)}, ${esc.r(m.valor)}" + (if (m.previsto) ", previsão" else if (m.parcial) ", começou no meio" else ""); onClick { ae.value(if (sel) null else m.mes); true } }, horizontalAlignment = Alignment.CenterHorizontally) {
                if (cheio) Box(Modifier.height(cima).clearAndSetSemantics { }, Alignment.TopCenter) { if (!m.parcial) S(esc.r(m.valor), linhas = 1, estilo = (if (sel) Letra.sForte else Letra.s).copy(lineHeight = 20.sp).coluna(), cor = if (sel || coube) tx else Color.Unspecified) }
                Spacer(Modifier.fillMaxWidth().height(altura).drawBehind { val w = if (cheio) min(64.dp.toPx(), size.width * .74f) else 16.dp.toPx(); val r = if (cheio) 9.dp.toPx() else 4.dp.toPx(); val x = (size.width - w) / 2; fun barra(q: Float, c: Color, a: Float = 1f) { val y = q / h * size.height; if (y > .5f) drawRoundRect(c, Offset(x, size.height - y), Size(w, y), CornerRadius(min(r, y / 2)), alpha = a * apaga) }
                    if (m.ev > 0) barra(ev, tr); barra(valor, cor, if (m.parcial) .45f else 1f); if (m.previsto) barra(ja, corJa) })
                Box(Modifier.padding(top = 4.dp).clearAndSetSemantics { }) { S(mesCurto(m.mes), linhas = 1, estilo = (if (sel) Letra.sForte else Letra.s).copy(lineHeight = 20.sp), cor = if (sel) tx else Color.Unspecified) }
            } } }
        Spacer(Modifier.padding(top = cima).fillMaxWidth().height(altura).graphicsLayer { }.drawBehind { val y = size.height * (1 - (teto() / h).toFloat()); drawLine(tx, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), StrokeCap.Round) })
    }
}

/** Como o mês deve fechar: o que já saiu em degraus, a faixa de 8 em 10 e o teto. O dedo lê um dia por vez. */
@Composable internal fun GraficoDoFechamento(f: Fechamento, teto: () -> Double, esc: Escrita, modifier: Modifier = Modifier, altura: Dp = 176.dp, cresce: Boolean = false, aoCrescer: () -> Unit = {}, aoLer: (Int?) -> Unit) {
    val cf = coresFin(); val v = vibrador(); val tx = Cor.tx; val t2 = Cor.t2; val ln = Cor.ln; val bg = Cor.bg; val pl = Cor.pl; var cur by remember(f) { mutableStateOf<Int?>(null) }; val le = rememberUpdatedState(aoLer); val g = remember { Animatable(if (cresce && f.saiu > 0) 0f else 1f) }; val ab = with(androidx.compose.ui.platform.LocalWindowInfo.current) { containerSize.height }
    var vista by remember { mutableStateOf(!cresce) }; LaunchedEffect(vista) { if (vista && g.value < 1f) { aoCrescer(); g.animateTo(1f, Mola.lenta()) } }
    fun poe(d: Int?) { if (d != cur) { if (d != null) v(Vibra.LEVE); cur = d; le.value(d) } }; fun em(x: Float) = (x * f.dias).roundToInt().coerceIn(1, f.dias)
    BoxWithConstraints(modifier.fillMaxWidth().height(altura).then(if (vista) Modifier else Modifier.onGloballyPositioned { if (it.positionInWindow().y < ab * .82f) vista = true })
        .semantics { role = Role.Image; contentDescription = "Até hoje saíram ${esc.r(f.saiu)}. Deve fechar perto de ${esc.r(f.meio)}" }.varre({ x -> val d = em(x); poe(if (cur == d) null else d) }) { x -> poe(x?.let(::em)) }) {
        val mx by remember(f, teto) { derivedStateOf { max(f.alto, teto()) * 1.06 } }; val w = maxWidth
        Spacer(Modifier.fillMaxSize().graphicsLayer { }.drawWithCache {
            val base = size.height - 24.dp.toPx(); val util = base - 16.dp.toPx(); val u = 1.dp.toPx(); fun x(d: Int) = d.toFloat() / f.dias * (size.width - 2 * u) + u
            fun y(q: Double) = base - (q / mx).toFloat() * util
            val lin = Path().apply { moveTo(x(0), y(f.feito[0])); for (d in 1..f.hoje) { lineTo(x(d), y(f.feito[d - 1])); lineTo(x(d), y(f.feito[d])) } }; val area = Path().apply { addPath(lin); lineTo(x(f.hoje), base); lineTo(x(0), base); close() }
            val fx = Path().apply { f.faixa.forEachIndexed { i, q -> if (i == 0) moveTo(x(q.dia), y(q.alto)) else { lineTo(x(q.dia), y(f.faixa[i - 1].alto)); lineTo(x(q.dia), y(q.alto)) } }; for (i in f.faixa.indices.reversed()) { val q = f.faixa[i]; lineTo(x(q.dia), y(q.baixo)); if (i > 0) lineTo(x(f.faixa[i - 1].dia), y(q.baixo)) }; close() }
            val med = Path().apply { f.faixa.forEachIndexed { i, q -> if (i == 0) moveTo(x(q.dia), y(q.meio)) else lineTo(x(q.dia), y(q.meio)) } }; val pontos = PathEffect.dashPathEffect(floatArrayOf(u, 5 * u))
            onDrawBehind { val k = g.value; val yt = y(teto()); drawLine(ln, Offset(0f, base), Offset(size.width, base), u)
                withTransform({ scale(1f, k.coerceAtLeast(.001f), Offset(0f, base)) }) { drawPath(fx, cf.f8); drawPath(med, pl, style = Stroke(2 * u, cap = StrokeCap.Round, pathEffect = pontos)); drawPath(area, cf.area); drawPath(lin, pl, style = Stroke(2.5f * u, join = StrokeJoin.Round, cap = StrokeCap.Round)) }
                drawLine(tx, Offset(0f, yt), Offset(size.width, yt), 1.5f * u); val c = cur; val d = c ?: f.hoje; val q = if (d <= f.hoje) f.feito[d] else f.faixa[d - f.hoje].meio
                if (c != null) { drawLine(t2, Offset(x(c), 16 * u), Offset(x(c), base), 1.25f * u); if (c > f.hoje) f.faixa[c - f.hoje].let { drawLine(pl, Offset(x(c), y(it.alto)), Offset(x(c), y(it.baixo)), 4 * u, StrokeCap.Round) } }
                val yy = base - (base - y(q)) * k; drawCircle(bg, 6.75f * u, Offset(x(d), yy)); drawCircle(pl, 4.25f * u, Offset(x(d), yy)) }
        })
        val est = Letra.s.copy(lineHeight = 20.sp).coluna(); Box(Modifier.matchParentSize().clearAndSetSemantics { }) { val xh = w * (f.hoje.toFloat() / f.dias); val c = cur
            if (xh > 34.dp) S("1", Modifier.align(Alignment.BottomStart), estilo = est); if (xh < w - 40.dp) S("${f.dias}", Modifier.align(Alignment.BottomEnd), estilo = est)
            if (c == null || abs(c - f.hoje) >= 4 || c == f.hoje) S("hoje", Modifier.align(Alignment.BottomStart).offset(x = (xh - 18.dp).coerceIn(0.dp, w - 34.dp)), estilo = est); S("teto", Modifier.offset { IntOffset(0, (altura - 24.dp - (altura - 40.dp) * (teto() / mx).toFloat() + 3.dp).roundToPx()) }, estilo = est) }
    }
}

/** O que mudou de um mês para o outro: barras que saem de um eixo no meio, com o motivo que se conta. */
@Composable internal fun OQueMudouLista(l: List<Mudou>, esc: Escrita, modifier: Modifier = Modifier, maximo: Int = 4, cresce: Boolean = true, aoAbrir: (String, Origem) -> Unit) {
    val cf = coresFin(); val ln = Cor.ln; val visto = l.take(maximo); val mx = max(visto.maxOfOrNull { abs(it.delta) } ?: 1.0, 1.0); val calmo = LocalCalmo.current
    Column(modifier.fillMaxWidth()) { visto.forEachIndexed { i, x -> key(x.cat) { val o = rememberOrigem(); val a = remember { Animatable(if (cresce && !calmo) 0f else 1f) }; LaunchedEffect(Unit) { a.animateTo(1f, tween(320, i * 28, Curva.sai)) }
        Row(Modifier.fillMaxWidth().origem(o).toqueLinha { aoAbrir(x.cat, o) }.heightIn(min = 58.dp).padding(vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(nomeDaCat(x.cat), linhas = 1); val por = x.por.split(", ").joinToString(", ") { nomeBonito(it) }.let { if (esc.oculto) semValor(it) else it }; if (por.isNotEmpty()) S(por, linhas = 1) }
            Spacer(Modifier.size(84.dp, 28.dp).drawBehind { val m = size.width / 2; val u = 1.dp.toPx(); drawLine(ln, Offset(m, 0f), Offset(m, size.height), u); val w = (abs(x.delta) / mx).toFloat() * m * a.value; val r = CornerRadius(min(6 * u, w / 2)); if (w > .5f) drawRoundRect(if (x.delta < 0) cf.clara else cf.cheia, Offset(if (x.delta < 0) m - w else m, 8 * u), Size(w, 12 * u), r) })
            T(if (esc.oculto) ESCONDIDO else (if (x.delta < 0) "−" else "+") + br(abs(x.delta)), Modifier.width(64.dp), estilo = Letra.texto.coluna(), linhas = 1, alinhar = androidx.compose.ui.text.style.TextAlign.End)
        } } } }
}
private val DE_PARA = Regex(" de [0-9.]+ para [0-9.]+"); private val NO_FIM = Regex(", [0-9.]+$")
private fun semValor(s: String) = s.replace(DE_PARA, " mudou de preço").replace(NO_FIM, "")

/** Uma categoria mês a mês, com a faixa e o típico pontilhado. Tocar num mês filtra a lista de baixo. */
@Composable internal fun GraficoDaCategoria(q: Quadro, cat: String, escolhido: String?, esc: Escrita, modifier: Modifier = Modifier, altura: Dp = 170.dp, cresce: Boolean = true, aoEscolher: (String?) -> Unit) {
    val cf = coresFin(); val v = vibrador(); val pl = Cor.pl; val c = q.custo.categoria(cat); val ae = rememberUpdatedState(aoEscolher); val calmo = LocalCalmo.current
    val l = remember(q, cat) { (listOfNotNull(q.custo.parcial?.let { Triple(it.mes!!, it.cat[cat]?.total ?: 0.0, 1) }) + q.custo.hist.map { Triple(it.mes!!, it.cat[cat]?.total ?: 0.0, 0) } + Triple(q.mes, saiuDe(q.mesa, q.custo, q.fecha, cat, q.mes), 2)).takeLast(7) }
    val mx = maxOf(l.maxOf { it.second }, c?.maior ?: 0.0, 1.0) * 1.05; val tem = c != null && !q.custo.pouco
    Box(modifier.fillMaxWidth()) {
        if (tem) Spacer(Modifier.padding(top = 26.dp).fillMaxWidth().height(altura - 50.dp).drawBehind { val y1 = size.height * (1 - (c!!.maior / mx).toFloat()); val h = ((c.maior - c.menor) / mx).toFloat() * size.height; if (h > 1f) drawRoundRect(cf.tipico, Offset(0f, y1), Size(size.width, h), CornerRadius(min(10.dp.toPx(), h / 2))) })
        Row(Modifier.fillMaxWidth().varre({ f -> v(Vibra.LEVE); val m = l[(f * l.size).toInt().coerceIn(0, l.size - 1)].first; ae.value(if (escolhido == m) null else m) }) { f -> if (f != null) { val m = l[(f * l.size).toInt().coerceIn(0, l.size - 1)].first; if (m != escolhido) { v(Vibra.LEVE); ae.value(m) } } }) { l.forEachIndexed { i, (m, x, tipo) -> key(m) { val sel = escolhido == m; val g = remember { Animatable(if (cresce && !calmo) 0f else 1f) }; LaunchedEffect(Unit) { g.animateTo(1f, tween(420, 60 + i * 28, Curva.sai)) }
            val cor by animateColorAsState(if (sel) cf.cheia else if (tipo == 0) cf.clara else cf.ev, some(), label = "cor"); val apaga by animateFloatAsState(if (escolhido != null && !sel) .6f else 1f, some(), label = "apaga"); val h by animateFloatAsState((x / mx).toFloat(), muda(Tempo.T4), label = "altura"); val e = (if (sel) Letra.sForte else Letra.s).copy(lineHeight = 20.sp).coluna(); val ct = if (sel) Cor.tx else Color.Unspecified
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { role = Role.Button; selected = sel; contentDescription = "${nomeDoMes(m)}, ${esc.r(x)}"; onClick { ae.value(if (sel) null else m); true } }, horizontalAlignment = Alignment.CenterHorizontally) {
                S(esc.r(x), Modifier.height(26.dp).clearAndSetSemantics { }, estilo = e, cor = ct, linhas = 1)
                Spacer(Modifier.fillMaxWidth().height(altura - 50.dp).drawBehind { val w = min(46.dp.toPx(), size.width * .62f); val y = max(2.dp.toPx(), size.height * h * g.value); drawRoundRect(cor, Offset((size.width - w) / 2, size.height - y), Size(w, y), CornerRadius(min(8.dp.toPx(), y / 2)), alpha = apaga) })
                S(mesCurto(m), Modifier.padding(top = 4.dp).clearAndSetSemantics { }, estilo = e, cor = ct, linhas = 1)
            } } } }
        if (tem) Spacer(Modifier.padding(top = 26.dp).fillMaxWidth().height(altura - 50.dp).drawBehind { val y = size.height * (1 - (c!!.total / mx).toFloat()); drawLine(pl, Offset(1.dp.toPx(), y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(.1f, 4.dp.toPx()))) })
    }
}

/** Um lançamento na lista. sub: troca o apoio ("ontem, foi uma vez"). */
@Composable internal fun LinhaDoGasto(g: Gasto, hoje: String, esc: Escrita, modifier: Modifier = Modifier, sub: String? = null, aoTocar: () -> Unit) {
    val icone = when (g.nat) { Natureza.SEM_LUGAR -> Icone.question; Natureza.FORA -> Icone.arrowsDownUp; Natureza.ENTRADA -> Icone.arrowDown; else -> iconeDe(g.cat) }
    val apoio = sub ?: listOf(diaPerto(g.dia, hoje), when (g.nat) { Natureza.EVENTUAL -> "foi uma vez"; Natureza.FORA -> "não é gasto"; Natureza.SEM_LUGAR -> "sem lugar"; else -> "" }).filter { it.isNotEmpty() }.joinToString(", ")
    LinhaLista(nomeBonito(g.desc), modifier, apoio, icone, fim = { T((if (g.nat == Natureza.ENTRADA && !esc.oculto) "+" else "") + esc.r2(g.valor), estilo = Letra.texto.coluna(), cor = if (g.nat == Natureza.FORA || g.nat == Natureza.ENTRADA) Cor.t2 else Color.Unspecified, linhas = 1) }, aoTocar = aoTocar)
}
