package app.minhavida.novo.agenda

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlinx.coroutines.CoroutineScope
import java.time.LocalDate
import kotlin.math.*

/**
 * O estado da Agenda no celular: o dia, a semana, a bolinha e o mês são números ligados, e tudo segue o dedo. Os dias são contados a partir de um domingo (dia 0).
 * Arrastar o dia leva a semana e a bolinha junto; num salto longo, cada um vai com a própria mola.
 */
@Stable internal class DiaNoCelular(inicio: String, val escopo: CoroutineScope, calmo: Boolean, private val vibra: (Vibra) -> Unit, val rolagem: androidx.compose.foundation.ScrollState) {
    private val b0 = data(inicio)!!.let { it.toEpochDay() - it.dow }; private val m0 = java.time.YearMonth.from(LocalDate.ofEpochDay(b0))
    fun nd(d: String) = (LocalDate.parse(d).toEpochDay() - b0).toInt(); fun dn(n: Int): String = LocalDate.ofEpochDay(b0 + n).toString(); fun dia(n: Int) = LocalDate.ofEpochDay(b0 + n).dayOfMonth
    fun mi(d: String) = java.time.temporal.ChronoUnit.MONTHS.between(m0, java.time.YearMonth.parse(d.take(7))).toInt(); fun im(n: Int): String = m0.plusMonths(n.toLong()).atDay(1).toString()
    var n by mutableIntStateOf(nd(inicio)); private set; val d: String by derivedStateOf { dn(n) }
    val sem = Movel(floor(n / 7f), escopo); val bola = Movel(n.toFloat(), escopo)
    val pg: Passador = Passador(n, escopo, calmo, ::alvoDoDia, ::passaDia)
    /* mês: 0 semana, 1 mês. As linhas saem de trás da semana de hoje */
    val mes = Movel(0f, escopo); var mesAberto by mutableStateOf(false); private set; var mesVisto by mutableIntStateOf(mi(inicio)); private set
    val mesPg = Passador(mesVisto, escopo, calmo, { mesVisto = it }); val bx = Movel(dow(inicio).toFloat(), escopo); val by = Movel(linhaDe(inicio).toFloat(), escopo)
    /** O dia da semana ou do mês sob o dedo, com um compromisso na mão. */
    var alvoDia by mutableStateOf<Int?>(null); val lugares = LugaresDoDia(); internal var eu: LayoutCoordinates? = null; internal var lista: LayoutCoordinates? = null; internal var larg = 1f; internal var dens = 1f
    private val grades = HashMap<Int, List<String>>(); fun grade(k: Int) = grades.getOrPut(k) { gradeDe(im(k)) }; fun linhas(p: Float): Float { val a = floor(p).toInt(); val f = p - a; val l = { k: Int -> grade(k).size / 7f }; return l(a) * (1 - f) + if (f > 0) l(a + 1) * f else 0f }
    fun linhaDe(d: String) = diasEntre(gradeDe(d)[0], d) / 7
    private fun semPos(p: Float): Float { val a = floor(p + 1e-4f).toInt(); val f = p - a; val w = floor(a / 7f); return if (a.mod(7) == 6 && f > 0) w + f else w }
    private fun passaDia(p: Float) { if (pg.salto != null) return; sem.poe(semPos(p)); bola.poe(p); val a = floor(p + 1e-4f).toInt(); val f = p - a; val x = dn(a); val y = dn(a + 1); if (x.take(7) == y.take(7) && a.mod(7) != 6) { bx.poe(dow(x) + f); by.poe(linhaDe(x).toFloat()) } else { val z = if (f < .5f) x else y; bx.poe(dow(z).toFloat()); by.poe(linhaDe(z).toFloat()) } }
    private fun alvoDoDia(k: Int) { val mudou = k != n; n = k; if (pg.salto != null || abs(k - pg.pos) > 1.9f) { sem.vai(floor(k / 7f)); bola.vai(k.toFloat()); val x = dn(k); if (mi(x) != mesVisto) { mesPg.vai(mi(x)); bx.poe(dow(x).toFloat()); by.poe(linhaDe(x).toFloat()) } else { bx.vai(dow(x).toFloat()); by.vai(linhaDe(x).toFloat()) } } else if (mesAberto && mudou && mi(dn(k)) != mesVisto) mesPg.vai(mi(dn(k))) }
    fun vai(x: String) { if (x == d) { if (mesAberto && mesVisto != mi(d)) mesPg.vai(mi(d)); return }; pg.vai(nd(x)) }
    fun abreMes(sim: Boolean, vel: Float? = null) { if (sim && !mesAberto && mes.x == 0f) mesPg.poe(mi(d)) else if (!sim && mesVisto != mi(d)) mesPg.poe(mi(d)); if (sim != mesAberto) vibra(Vibra.LEVE); mesAberto = sim; mes.vai(if (sim) 1f else 0f, vel, Mola.folha()) }

    /* ---------- medidas, em px ---------- */
    private val lado get() = 16 * dens; val cw get() = (larg - 2 * lado) / 7
    fun alturaPx(): Float { val R = linhas(mesPg.pos); return 22 * dens + entre(42 * dens, (R * RH + 6) * dens, mes.x.coerceAtLeast(0f)) }
    fun colX(i: Float): Float { val a = floor(i).toInt(); val f = i - a; val x0 = { k: Int -> lado + Math.floorDiv(k, 7) * larg + k.mod(7) * cw }; return x0(a) * (1 - f) + x0(a + 1) * f + cw / 2 }
    /** Onde a lista começa com a tela no alto: sem a rolagem. */
    fun topoDaLista(): Float = (lista?.takeIf { it.isAttached }?.positionInRoot()?.y ?: 0f) + rolagem.value
    /** O dia embaixo do dedo, se ele está em cima da semana ou do mês. */
    fun diaEm(p: Offset): Int? { val c = eu?.takeIf { it.isAttached } ?: return null; val q = c.windowToLocal(c.findRootCoordinates().localToWindow(p)); if (q.y < 0 || q.y > alturaPx() || q.x < lado || q.x >= larg - lado) return null; val k = ((q.x - lado) / cw).toInt().coerceIn(0, 6)
        if (mes.x < .5f) return floor(n / 7f).toInt() * 7 + k; val r = ((q.y - 22 * dens) / (RH * dens)).toInt(); return grade(mesVisto).getOrNull(r * 7 + k)?.let(::nd) }
    companion object { const val RH = 48f }
}

/** Título que segue o dedo: o dia que sai e o que entra. Num salto longo, vai direto de um para o outro. */
@Composable internal fun TituloDoDia(s: DiaNoCelular, modifier: Modifier = Modifier) {
    val a by remember(s) { derivedStateOf { floor(s.pg.pos + 1e-4f).toInt() } }; val salto = s.pg.salto; val passo = 26.dp
    Box(modifier.height(48.dp).clipToBounds().semantics(mergeDescendants = true) { heading(); contentDescription = nomeDoDia(s.d); liveRegion = LiveRegionMode.Polite }) {
        for ((k, entra) in if (salto != null) listOf(salto.first to false, salto.second to true) else listOf(a to false, a + 1 to true)) key(k) { T(nomeDoDia(s.dn(k)), Modifier.padding(top = 3.5.dp).clearAndSetSemantics { }.graphicsLayer {
            val f: Float; val lado: Float; val sl = s.pg.salto
            if (sl != null) { f = (1 - abs(sl.second - s.pg.pos)).coerceIn(0f, 1f); lado = sign((sl.second - sl.first).toFloat()) } else { f = (s.pg.pos - a).coerceIn(0f, 1f); lado = 1f }
            alpha = if (entra) (f * 2.2f - 1.2f).coerceIn(0f, 1f) else (1 - f * 2.2f).coerceIn(0f, 1f); translationX = (if (entra) (1 - f) else -f) * lado * passo.toPx()
        }, Letra.al, linhas = 1) }
    }
}

/** O nome do mês, que abre e fecha o mês. */
@Composable internal fun BotaoDoMes(s: DiaNoCelular, hoje: String) { val g by animateFloatAsState(if (s.mesAberto) 180f else 0f, muda(), label = "seta"); val c = if (s.mesAberto) Cor.tx else Cor.t2; val nome = nomeDoMes(if (s.mesAberto) s.im(s.mesVisto) else s.d, hoje)
    Row(Modifier.offset(x = 10.dp).toque((if (s.mesAberto) "Fechar o mês, " else "Abrir o mês, ") + nome) { s.abreMes(!s.mesAberto) }.height(48.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { T(nome, Modifier.clearAndSetSemantics { }, cor = c, linhas = 1); Ic(Icone.caretDown, 16.dp, c, Modifier.graphicsLayer { rotationZ = g }) } }

/** Os números de 1 a 31, medidos uma vez, comuns e em negrito. */
private class Numeros(m: TextMeasurer) { private val comum = List(32) { m.measure("$it", Letra.texto.coluna(), maxLines = 1) }; private val forte = List(32) { m.measure("$it", Letra.forte.coluna(), maxLines = 1) }
    fun DrawScope.poe(n: Int, cx: Float, cy: Float, cor: Color, negrito: Boolean, alpha: Float = 1f) { val l: TextLayoutResult = (if (negrito) forte else comum)[n]; drawText(l, cor, Offset(cx - l.size.width / 2f, cy - l.size.height / 2f), alpha) } }
/** O que o mês mostra em cada dia: até três pontos com a cor da agenda e a faixa do que dura vários dias. */
private class Marcas(val pontos: List<Color>, val faixa: Color?, val comeca: Boolean, val acaba: Boolean)

/** A semana, que cresce e vira o mês no mesmo lugar. De lado troca de semana (ou de mês); para baixo abre; para cima fecha. */
@Composable internal fun SemanaEMes(s: DiaNoCelular, m: Mesa, modifier: Modifier = Modifier) {
    val dens = LocalDensity.current.density; s.dens = dens; val medidor = rememberTextMeasurer(80); val num = remember(medidor) { Numeros(medidor) }; val hoje = s.nd(m.hoje); val escolhido = dow(s.d); val tx = Cor.tx; val t2 = Cor.t2; val tr = Cor.tr; val ac = Cor.ac; val on = Cor.on; val bu = Cor.bu
    val marcas = remember(m) { HashMap<String, Marcas>() }; fun marca(d: String) = marcas.getOrPut(d) { val ev = m.dia(d); val v = ev.find { it.diaT > 1 }; val un = ev.filter { it.diaT < 2 }; val c = un.map { m.cor(it.agenda) }.distinct(); Marcas((if (un.isEmpty() && (m.lembretesDe(d).any { it["done"] == null && it.txt("date") == d } || m.contasDe(d).isNotEmpty())) c + t2 else c).take(3), v?.let { m.cor(it.agenda) }, v?.diaN == 1, v != null && v.diaN == v.diaT) }
    Box(modifier.fillMaxWidth().onSizeChanged { s.larg = it.width.toFloat().coerceAtLeast(1f) }.layout { me, k -> s.larg = k.maxWidth.toFloat().coerceAtLeast(1f); val h = s.alturaPx().roundToInt(); val p = me.measure(k.copy(minHeight = h, maxHeight = h)); layout(p.width, h) { p.place(0, 0) } }.clipToBounds().onPlaced { s.eu = it }.naoPuxaMenu().puxaTopo(s)
        .drawBehind {
            val x0 = 16.dp.toPx(); val cw = s.cw; val r18 = 18.dp.toPx(); val yW = 22.dp.toPx(); val cy = yW + r18; val anel = Stroke(1.75.dp.toPx()); val W = size.width
            fun aro(x: Float, y: Float, al: Float = 1f) = drawCircle(tr, r18 - .875.dp.toPx(), Offset(x, y), al, anel)
            if (s.mes.x <= .001f) {
                val q = s.sem.x; val bxx = s.colX(s.bola.x) - q * W; val alvo = s.alvoDia
                fun semanas(f: (Int, Float) -> Unit) { for (w in floor(q).toInt()..ceil(q).toInt()) for (k in 0..6) f(w * 7 + k, x0 + (w - q) * W + k * cw + cw / 2) }
                semanas { i, x -> if (i == alvo) drawCircle(bu, r18, Offset(x, cy)); if (i == hoje) aro(x, cy); with(num) { poe(s.dia(i), x, cy, tx, i == hoje) } }
                drawCircle(ac, r18, Offset(bxx, cy)); clipPath(Path().apply { addOval(Rect(Offset(bxx, cy), r18)) }) { semanas { i, x -> if (abs(x - bxx) < cw) with(num) { poe(s.dia(i), x, cy, on, true) } } }
            } else {
                val p = s.mesPg.pos; val a = s.mes.x; val rh = 48.dp.toPx(); val linhaSel = s.linhaDe(s.d); val mesSel = s.mi(s.d)
                for (k in floor(p).toInt()..ceil(p).toInt()) { val g = s.grade(k); val ox = (k - p) * W; val meu = k == mesSel; val ym = s.im(k).take(7)
                    val bola = if (meu) Offset(ox + x0 + (s.bx.x + .5f) * cw, yW + s.by.x * rh * a + r18) else null; val selecionado = if (meu) s.d else ""
                    fun celulas(so: Boolean) { for (i in g.indices) { val d = g[i]; val li = i / 7; val al = if (li == linhaSel && meu) 1f else ((a - .12f) / .5f).coerceIn(0f, 1f); if (al <= 0f) continue; val x = ox + x0 + (i % 7 + .5f) * cw; val y = yW + li * rh * max(0f, a); val eHoje = d == m.hoje
                        if (so) { with(num) { poe(d.substring(8).toInt(), x, y + r18, on, true) }; continue }
                        if (s.alvoDia != null && s.dn(s.alvoDia!!) == d) drawCircle(bu, r18, Offset(x, y + r18)); if (eHoje) aro(x, y + r18, al); with(num) { poe(d.substring(8).toInt(), x, y + r18, if (d.take(7) != ym) t2 else tx, eHoje, al) }
                        val c = marca(d); val n = c.pontos.size; c.pontos.forEachIndexed { j, cor -> drawCircle(cor, 2.5.dp.toPx(), Offset(x + (j - (n - 1) / 2f) * 8.dp.toPx(), y + 41.5.dp.toPx()), al * a.coerceIn(0f, 1f)) }
                        if (c.faixa != null) { val e = x - cw / 2 + if (c.comeca) cw * .22f else 0f; val f = x + cw / 2 - if (c.acaba) cw * .22f else 0f; drawRoundRect(c.faixa, Offset(e, y + 43.dp.toPx()), Size(f - e, 3.dp.toPx()), CornerRadius(if (c.comeca || c.acaba) 2.dp.toPx() else 0f), alpha = al * a.coerceIn(0f, 1f)) } } }
                    celulas(false); if (bola != null) { drawCircle(ac, r18, bola); clipPath(Path().apply { addOval(Rect(bola, r18)) }) { celulas(true) } } }
            }
        }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(18.dp).clearAndSetSemantics { }) { for (i in 0..6) { val c by animateColorAsState(if (i == escolhido) Cor.tx else Cor.t2, some(), label = "dia"); S(SEMANA[i].take(3), Modifier.weight(1f).wrapContentHeight(unbounded = true), c, 1, Letra.s.copy(lineHeight = 18.sp), TextAlign.Center) } }
        // os alvos do toque e do leitor de tela, por cima do desenho
        if (!s.mesAberto) { val w = floor(s.n / 7f).toInt(); Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).height(48.dp)) { for (k in 0..6) AlvoDeDia(s, m, w * 7 + k, Modifier.weight(1f).fillMaxHeight()) } }
        else Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp).wrapContentHeight(Alignment.Top, true)) { for (l in s.grade(s.mesVisto).chunked(7)) Row(Modifier.height(48.dp)) { for (d in l) AlvoDeDia(s, m, s.nd(d), Modifier.weight(1f).fillMaxHeight()) } }
    }
}
@Composable private fun AlvoDeDia(s: DiaNoCelular, m: Mesa, i: Int, modifier: Modifier) { val d = s.dn(i); Box(modifier.semantics { contentDescription = nomeDoDia(d) + (if (d == m.hoje) ", hoje" else "") + (if (s.mesAberto && !m.livre(d)) ", com algo marcado" else ""); selected = i == s.n; role = Role.Button; onClick { s.vai(d); true } }.pointerInput(i) { awaitEachGesture { val p = awaitFirstDown(false); val u = waitForUpOrCancellationX(p.id); if (u) s.vai(s.dn(i)) } }) }
private suspend fun AwaitPointerEventScope.waitForUpOrCancellationX(id: PointerId): Boolean { while (true) { val e = awaitPointerEvent(PointerEventPass.Final); val c = e.changes.find { it.id == id } ?: return false; if (c.isConsumed || c.isOutOfBounds(size, extendedTouchPadding)) return false; if (!c.pressed) return true } }

private fun Modifier.puxaTopo(s: DiaNoCelular): Modifier = pointerInput(s) { awaitEachGesture {
    val d = awaitFirstDown(false); val folga = viewConfiguration.touchSlop; var ini = Offset.Zero; var eixo = 0; val vt = VelocityTracker(); vt.addPointerInputChange(d); var i0 = 0f; val rh = DiaNoCelular.RH * density
    while (true) { val e = awaitPointerEvent(); val c = e.changes.find { it.id == d.id } ?: return@awaitEachGesture; vt.addPointerInputChange(c)
        if (!c.pressed) { if (eixo == 0) return@awaitEachGesture; c.consume(); val v = vt.calculateVelocity(); val p = c.position - ini
            when (eixo) {
                1 -> { val w = floor(s.n / 7f).toInt(); val k = (if (abs(v.x) > 250 * density) w - sign(v.x).toInt() else s.sem.x.roundToInt()).coerceIn(w - 1, w + 1); if (k == w) s.sem.vai(w.toFloat(), -v.x / size.width) else s.pg.vai(s.n + (k - w) * 7) }
                2 -> s.abreMes(if (abs(v.y) > 300 * density) v.y > 0 else s.mes.x > .5f, v.y / (5 * rh))
                3 -> { val b = i0.roundToInt(); val k = if (abs(v.x) > 250 * density) (if (v.x < 0) floor(s.mesPg.pos).toInt() + 1 else ceil(s.mesPg.pos).toInt() - 1) else s.mesPg.pos.roundToInt(); s.mesPg.vai(k.coerceIn(b - 1, b + 1), -v.x / size.width, true) }
            }; return@awaitEachGesture }
        if (eixo == 0) { val q = c.position - d.position; if (q.getDistance() < folga || c.isConsumed) { if (c.isConsumed) return@awaitEachGesture; continue }
            eixo = if (abs(q.x) > abs(q.y)) (if (s.mes.x > .5f) 3 else 1) else 2; ini = c.position; c.consume(); when (eixo) { 1 -> { s.sem.para(); i0 = s.sem.x }; 2 -> { if (!s.mesAberto && s.mes.x == 0f) s.mesPg.poe(s.mi(s.d)); s.mes.para(); i0 = s.mes.x }; 3 -> { s.mesPg.para(); i0 = s.mesPg.pos } }; continue }
        c.consume(); val q = c.position - ini
        when (eixo) { 1 -> s.sem.poe(i0 - q.x / size.width); 3 -> s.mesPg.segue(i0 - q.x / size.width); 2 -> { val R = s.linhas(s.mesPg.pos); var x = i0 + q.y / ((R - 1) * rh); if (x > 1) x = 1 + ln(1 + (x - 1) * 3) * .06f; s.mes.poe(max(0f, x)) } }
    }
} }
