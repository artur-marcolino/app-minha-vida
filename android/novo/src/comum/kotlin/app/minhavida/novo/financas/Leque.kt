package app.minhavida.novo.financas

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.FaixaFutura
import app.minhavida.nucleo.Projecao
import kotlin.math.*

/* O leque do futuro: a faixa de 8 em 10 caminhos, a de 5 em 10, o caminho do meio, o outro cenário em tracejado e a meta que se arrasta. */

@Immutable internal class AlvoDoLeque(val p: Projecao, /** quanto se guarda por mês */ val ap: Double, /** o outro cenário; nulo não mostra */ val ap2: Double?, val nome2: String, val meses: Double, val meta: Double, val real: Boolean, val cursor: Double?)
private fun lindo(v: Double): Double { val p = 10.0.pow(floor(log10(v))); val m = v / p; return (listOf(1.2, 1.4, 1.6, 1.8, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 8.0).firstOrNull { m <= it } ?: 10.0) * p }
internal fun passoDaMeta(v: Double) = if (v < 5e4) 1e3 else if (v < 2e5) 5e3 else if (v < 1e6) 1e4 else 5e4
internal fun encaixaMeta(v: Double) = max(1e3, Math.round(v / passoDaMeta(v)) * passoDaMeta(v))

@Stable internal class EstadoDoLeque(val m: Molas) {
    var alvo by mutableStateOf<AlvoDoLeque?>(null); private set; var pegou by mutableStateOf(false); var semPilula by mutableStateOf(false); internal var encaixe = 0.0; internal var v0 = 0.0
    var larg = 0f; var alto = 0f; internal var pe = 0f; internal var topo = 0f; internal var folga = 0f; internal var lugar: LayoutCoordinates? = null
    /** ja: o dedo manda; só a escala vai de mola. */
    fun usa(a: AlvoDoLeque, ja: Boolean) { val prim = alvo == null; alvo = a; val f = a.p.em(a.ap, a.meses, a.real); val z = a.ap2?.let { a.p.em(it, a.meses, a.real).p50 } ?: 0.0; val y = lindo(maxOf(f.p90, z, a.meta * 1.12, 1000.0) * 1.02)
        val l = listOf("ap" to a.ap, "ap2" to (a.ap2 ?: a.ap), "alt" to if (a.ap2 != null) 1.0 else 0.0, "meses" to a.meses, "cur" to (a.cursor ?: a.meses), "meta" to a.meta)
        for ((k, x) in l) { val fo = if (k == "alt") .002 else if (k == "meses" || k == "cur") .02 else .5; if (k == "meta" && pegou) continue; if (ja || prim) m.poe(k, x, fo) else m.vai(k, x, fo) }
        if (!pegou) if (prim) m.poe("y", y, .5) else m.vai("y", y, .5); if (prim) m.poe("abre", 0.0, .002) }
    /** Se desenha da esquerda para a direita. */ fun abre() { m.poe("abre", 0.0); m.vai("abre", 1.0) }; fun aberto() = m.poe("abre", 1.0, .002)
    fun x(mes: Double, meses: Double = m["meses"]) = (mes / meses * (larg - 8 * folga) + folga).toFloat()
    fun y(v: Double, teto: Double = m["y"]) = (pe - v / teto * (pe - topo)).toFloat()
    /** O que se lê embaixo do cursor. */
    fun le(): Pair<Double, FaixaFutura>? { val a = alvo ?: return null; val c = min(m["cur"], m["meses"]); return c to a.p.em(m["ap"], c, a.real) }
    /** O contorno da faixa no ponto em que ela vai parar: é nisso que a sobra da coluna se transforma. */
    fun forma(n: Int = 24): Pair<List<Offset>, List<Offset>>? { val a = alvo ?: return null; if (larg < 2) return null; val yy = m.destino("y"); val q = (0..n).map { a.meses * it / n }.map { it to a.p.em(a.ap, it, a.real) }; return q.map { (k, f) -> Offset(x(k, a.meses), y(f.p90, yy)) } to q.map { (k, f) -> Offset(x(k, a.meses), y(f.p10, yy)) } }
    fun yDaMeta() = y(m.destino("meta"), m.destino("y"))
}
@Composable internal fun rememberLeque(): EstadoDoLeque { val m = rememberMolas(240.0); return remember(m) { EstadoDoLeque(m) } }

@Composable internal fun Leque(e: EstadoDoLeque, esc: Escrita, anoZero: Int, modifier: Modifier = Modifier, altura: Dp = 226.dp, aoLer: (Double?) -> Unit, aoMeta: (Double, Boolean) -> Unit, aoTocarMeta: () -> Unit) {
    val m = e.m; val cf = coresFin(); val v = vibrador(); val c = LocalCores.current; val tm = rememberTextMeasurer(48); val est = remember { Letra.s.copy(lineHeight = 20.sp).coluna() }; val ler = rememberUpdatedState(aoLer); val a = e.alvo
    val p8 = remember { Path() }; val p5 = remember { Path() }; val pm = remember { Path() }; val pa = remember { Path() }
    Box(modifier.fillMaxWidth().height(altura).onPlaced { e.lugar = it }) {
        fun mes(x: Float) = (x / e.larg * m["meses"]).coerceIn(1.0, m["meses"])
        Spacer(Modifier.matchParentSize().onSizeChanged { e.larg = it.width.toFloat(); e.alto = it.height.toFloat() }
            .semantics { contentDescription = "Ler o valor em uma data"; role = Role.Image; if (a != null) { val (k, f) = e.le()!!; stateDescription = "Em ${duracao(k)}, ${esc.k(f.p50)}"; progressBarRangeInfo = ProgressBarRangeInfo(k.toFloat(), 1f..a.meses.toFloat()); setProgress { x -> aoLer(x.toDouble().takeIf { it < a.meses }); true } } }
            .setas { n -> val x = (m.destino("cur") + n * 3).coerceIn(1.0, m.destino("meses")); ler.value(x.takeIf { it < m.destino("meses") }) }.naoPuxaMenu()
            .pointerInput(e) { awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); val x = awaitHorizontalTouchSlopOrCancellation(d.id) { q, _ -> q.consume() }
                if (x == null) { if (currentEvent.changes.all { !it.pressed && !it.isConsumed }) { val k = mes(d.position.x); ler.value(k.takeIf { it <= m["meses"] * .95 }) }; return@awaitEachGesture }
                v(Vibra.LEVE); var ult = floor(mes(x.position.x) / 12); m.poe("cur", mes(x.position.x)); horizontalDrag(x.id) { q -> val k = mes(q.position.x); if (floor(k / 12) != ult) { ult = floor(k / 12); v(Vibra.LEVE) }; m.poe("cur", k); q.consume() }; val k = m["cur"]; ler.value(k.takeIf { it <= m["meses"] * .975 }) } }
            .drawBehind { val u = 1.dp.toPx(); e.folga = u; e.pe = size.height - 26 * u; e.topo = 26 * u; val al = e.alvo ?: return@drawBehind; val w = size.width; val base = e.pe; val meses = m["meses"]; val teto = m["y"]; if (meses <= 0 || teto <= 0) return@drawBehind; val meta = m["meta"]
                // eixo: dois ou três valores à esquerda, anos embaixo
                val pot = 10.0.pow(floor(log10(teto))); val mm = teto / pot; val py = (if (mm < 1.7) .5 else if (mm < 3.1) 1.0 else if (mm < 6.1) 2.0 else 4.0) * pot; val yMeta = e.y(meta)
                var k = py; while (k < teto * .99) { val y = e.y(k); drawLine(c.ln, Offset(0f, y), Offset(w, y), u); if (abs(y - yMeta) > 32 * u && y > 20 * u) drawText(tm.measure(esc.k(k), est), c.t2, Offset(0f, y - 21 * u)); k += py }; drawLine(c.ln, Offset(0f, base), Offset(w, base), u)
                val ate = max(12.0, meses); val pts = al.p.traco(m["ap"], ate, al.real); fun Path.linha(l: List<FaixaFutura>, f: (FaixaFutura) -> Double) { l.forEachIndexed { i, q -> val x = e.x(q.mes); val y = e.y(f(q)); if (i == 0) moveTo(x, y) else lineTo(x, y) } }; fun Path.volta(f: (FaixaFutura) -> Double) { for (i in pts.indices.reversed()) lineTo(e.x(pts[i].mes), e.y(f(pts[i]))); close() }
                p8.rewind(); p8.linha(pts) { it.p90 }; p8.volta { it.p10 }; p5.rewind(); p5.linha(pts) { it.p75 }; p5.volta { it.p25 }; pm.rewind(); pm.linha(pts) { it.p50 }; val alt = m["alt"].toFloat().coerceIn(0f, 1f); val abre = m["abre"].toFloat()
                clipRect(left = -4 * u, right = (w + 12 * u) * abre - 4 * u, top = -20 * u, bottom = size.height) { drawPath(p8, cf.f8); drawPath(p5, cf.f5)
                    if (alt > .01f) { val q = al.p.traco(m["ap2"], ate, al.real); pa.rewind(); pa.linha(q) { it.p50 }; drawPath(pa, c.tx, alpha = alt, style = Stroke(2 * u, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5 * u, 5 * u)))) }
                    drawPath(pm, c.pl, style = Stroke(2.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                val anos = meses / 12; val pa2 = if (anos <= 3) 1 else if (anos <= 8) 2 else if (anos <= 16) 4 else if (anos <= 24) 6 else 10; var j = 0; while (j <= anos + .001) { val px = e.x(j * 12.0); val t = tm.measure("${anoZero + j}", est); val fim = px > w - 40 * u; if (!fim || j * 12 >= meses - .5) drawText(t, c.t2, Offset(if (j == 0) 0f else if (fim) w - t.size.width else px - t.size.width / 2, base + 4 * u)); j += pa2 }
                drawLine(c.tx, Offset(0f, yMeta), Offset(w, yMeta), 1.5f * u)
                val cm = min(m["cur"], meses); val q = al.p.em(m["ap"], cm, al.real); val cx = e.x(cm); if (cm < meses - .5) drawLine(c.t2, Offset(cx, 18 * u), Offset(cx, base), 1.25f * u)
                if (abre > .9f) { drawLine(c.pl, Offset(cx, e.y(q.p90)), Offset(cx, e.y(q.p10)), 4 * u, StrokeCap.Round); drawCircle(c.bg, 7.25f * u, Offset(cx, e.y(q.p50))); drawCircle(c.pl, 4.75f * u, Offset(cx, e.y(q.p50))) }
                if (alt > .01f && al.nome2.isNotEmpty()) { val t = tm.measure(al.nome2, est); val yq = e.y(al.p.em(m["ap2"], ate, al.real).p50); val ym = e.y(pts.last().p50); val x = w - t.size.width - 10 * u; val y = if (yq < ym) yq - 25 * u else min(base - 22 * u, yq + 18 * u); drawRoundRect(c.bg, Offset(x - 5 * u, y), Size(t.size.width + 10 * u, t.size.height.toFloat()), CornerRadius(8 * u), alpha = .78f * alt); drawText(t, c.tx, Offset(x, y), alt) }
            })
        if (a != null) Box(Modifier.offset { m["y"]; IntOffset(0, ((altura.toPx() - 26.dp.toPx()) - m["meta"] / m["y"].coerceAtLeast(1.0) * (altura.toPx() - 52.dp.toPx())).roundToInt() - 24.dp.roundToPx()) }.graphicsLayer { alpha = if (e.semPilula) 0f else 1f }
            .puxaPilula(true, comeca = { e.v0 = m["meta"]; e.encaixe = m.destino("meta"); e.pegou = true; v(Vibra.LEVE) }, move = { dy -> val n = (e.v0 - dy / (e.pe - e.topo) * m["y"]).coerceIn(1e3, m["y"] * .985); m.poe("meta", n); val x = encaixaMeta(n); if (x != e.encaixe) { e.encaixe = x; aoMeta(x, false) } }, fim = { e.pegou = false; m.vai("meta", e.encaixe); v(Vibra.LEVE); aoMeta(e.encaixe, true) }, toque = aoTocarMeta)
            .setas { n -> aoMeta(encaixaMeta(a.meta + n * passoDaMeta(a.meta)), true) }.size(78.dp, 48.dp)
            .semantics { role = Role.Button; contentDescription = "Meta"; stateDescription = esc.k(a.meta); onClick("Digitar a meta") { aoTocarMeta(); true }; progressBarRangeInfo = ProgressBarRangeInfo(a.meta.toFloat(), 1000f..max(a.meta, m.destino("y")).toFloat()); setProgress { x -> aoMeta(encaixaMeta(x.toDouble()), true); true } }) { CorpoDaPilula(e.pegou) { esc.k(if (e.pegou) e.encaixe else Math.round(m["meta"] / 1000) * 1000.0) } }
    }
}
