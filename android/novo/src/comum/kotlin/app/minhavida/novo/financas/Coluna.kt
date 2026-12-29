package app.minhavida.novo.financas

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.CAT_COMIDA
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * A coluna do salário: o custo de vida empilhado, o teto que se arrasta e o que sobra em cima. Em "Fazer caber" ela vai para o canto e cada linha vira régua.
 * Tudo o que se move é lido no desenho ou na colocação; o corpo só se refaz quando o dado muda.
 */

/** g: calha do teto. c: largura da coluna. l: ligações. linha: altura de cada linha. cs: quanto a coluna estreita no simulador. */
@Immutable internal class MedidaDaColuna(val g: Dp, val c: Dp, val l: Dp, val linha: Dp, val cs: Dp, val pilula: Dp, val icones: Boolean = false, val faixa: Dp = 0.dp)
@Composable internal fun colunaDoCelular(): MedidaDaColuna { val alto = with(LocalDensity.current) { 42.sp.toDp() + 4.dp }; val larg = with(LocalDensity.current) { 42.sp.toDp() + 24.dp }; return remember(alto, larg) { MedidaDaColuna(max(70f, larg.value + 4).dp, 60.dp, 32.dp, max(48f, alto.value).dp, (-20).dp, max(66f, larg.value).dp) } }

internal class Peca(val k: String) { val a = "a$k"; val b = "b$k"; val y = "y$k"; val o = "o$k"; var topo = 0f; var pe = 0f
    var item by mutableStateOf(Item(k, k, TipoItem.CATEGORIA, 0.0, 0.0)); var maximo = 100.0; var base = 0.0; var viva by mutableStateOf(true) }

@Stable internal class EstadoDaColuna(val m: Molas, private val escopo: CoroutineScope) {
    /** De baixo para cima: as de agora e, por cima, as que já saíram e ainda encolhem. */ var ordem by mutableStateOf<List<Peca>>(emptyList()); private set
    private val todas = LinkedHashMap<String, Peca>()
    var visao by mutableStateOf<Visao?>(null); private set; var simulando by mutableStateOf(false); private set
    internal var lugar: LayoutCoordinates? = null
    var pegou by mutableStateOf(false); internal var encaixe = 0.0; internal var tetoDito by mutableDoubleStateOf(0.0)
    /** Na troca de aba, a pílula que se vê é a que viaja. */ var semPilula by mutableStateOf(false)
    internal var acesa by mutableStateOf<String?>(null); internal val luz = Animatable(0f)
    /** O pedaço que virou tela: enquanto ela está saindo dele, ele não aparece duas vezes. */ val origem = Origem(7.dp); internal var aberta: String? = null
    fun peca(k: String) = todas[k]
    fun acende(k: String?) { if (k == acesa && k != null || simulando) return; if (k != null) acesa = k; escopo.launch { luz.animateTo(if (k != null) 1f else 0f, some()); if (k == null && luz.value == 0f) acesa = null } }

    /** ja: sem mola, é o dedo quem manda (ou a primeira vez). */
    fun usa(v: Visao, teto: Double, ja: Boolean) {
        visao = v; tetoDito = teto; val n = v.itens.size; val nova = ArrayList<Peca>(n + 2)
        v.itens.forEachIndexed { i, x -> val novinha = x.k !in todas; val p = todas.getOrPut(x.k) { Peca(x.k) }; p.item = x; p.viva = true; nova += p; val y = (n - 1 - i).toDouble()
            if (ja) { m.poe(p.a, x.a, .4); m.poe(p.b, x.b, .4); m.poe(p.y, y, .002); m.poe(p.o, 1.0, .002) } else { if (novinha) { m.poe(p.a, 0.0, .4); m.poe(p.b, 0.0, .4); m.poe(p.y, y, .002); m.poe(p.o, 0.0, .002) }; m.vai(p.a, x.a); m.vai(p.b, x.b); m.vai(p.y, y); m.vai(p.o, 1.0) } }
        for (p in todas.values) if (v.itens.none { it.k == p.k }) { p.viva = false; nova += p; if (ja) { m.poe(p.a, 0.0); m.poe(p.b, 0.0); m.poe(p.o, 0.0) } else { m.vai(p.a, 0.0); m.vai(p.b, 0.0); m.vai(p.o, 0.0) } }
        if (nova.map { it.k } != ordem.map { it.k }) ordem = nova
        // a escala segura o teto dentro da coluna mesmo sem salário conhecido, e não muda com o dedo nele
        if (!pegou) { val esc = max(max(v.renda, v.total + v.ev), max(teto * 1.02, 100.0)); if (ja) { m.poe("esc", esc, .4); m.poe("teto", teto, .4) } else { m.vai("esc", esc, .4); m.vai("teto", teto, .4) } }
        if (!m.tem("sim")) m.poe("sim", 0.0, .002)
    }
    fun modo(sim: Boolean, bases: Map<String, Double>) { simulando = sim; acesa = null; escopo.launch { luz.snapTo(0f) }
        for (p in todas.values) if (p.item.tipo == TipoItem.CATEGORIA) { p.base = bases[p.k] ?: (p.item.a + p.item.b); p.maximo = max(50.0, ceil(maxOf(p.item.maior, p.base, p.item.a + p.item.b) * 1.12 / 50) * 50) }
        m.vai("sim", if (sim) 1.0 else 0.0) }
    /** Primeira vista: do chão, uma vez. Cresce em m.solta(). */
    fun doChao() { for (p in ordem) { m.parte(p.a, 0.0); m.parte(p.b, 0.0) }; m.parte("teto", m.destino("esc") * 1.04) }
    /** Onde está um pedaço agora, dentro da coluna. */
    fun retangulo(k: String): Rect? { val p = todas[k] ?: return null; return Rect(gx, p.topo, gx + gw, max(p.topo + 4f, p.pe)) }
    internal var gx = 0f; internal var gw = 0f; internal var yt = 0f; internal var t0 = 0.0; internal var noMouse = false
    fun naJanela(k: String): Rect? { val r = retangulo(k) ?: return null; val l = lugar?.takeIf { it.isAttached } ?: return null; val o = l.localToWindow(Offset(r.left, r.top)); return Rect(o, r.size) }
}
@Composable internal fun rememberColuna(): EstadoDaColuna { val m = rememberMolas(260.0, .98); val e = rememberCoroutineScope(); return remember(m) { EstadoDaColuna(m, e) } }

/**
 * aoAbrir(categoria, origem): tocou num pedaço ou numa linha. aoTeto(valor, soltou). aoSimular(categoria, valor, soltou).
 * apoio(item): a segunda linha de cada uma ("no teto, 834").
 */
@Composable internal fun ColunaDoSalario(e: EstadoDaColuna, med: MedidaDaColuna, esc: Escrita, minimo: Dp = 0.dp, apoio: (Item) -> String, aoAbrir: (String, Origem?) -> Unit, aoTeto: (Double, Boolean) -> Unit, aoTocarTeto: () -> Unit, aoSimular: (String, Double, Boolean) -> Unit) {
    val m = e.m; val cf = coresFin(); val v = vibrador(); val nl by remember(e) { derivedStateOf { e.visao?.itens?.size ?: 0 } }; val alto = max((med.linha * nl).value, minimo.value).dp; val tx = Cor.tx; val tr = Cor.tr; val pl = Cor.pl; val ab = rememberUpdatedState(aoAbrir); val lig = remember { Path() }
    val abre = remember(e) { fun(k: String) { val p = e.peca(k); if (p == null || e.simulando) return; val r = e.naJanela(k); if (r != null && k != SOBRA && k != CAT_COMIDA) { e.origem.lugar = null; e.origem.visto = r; e.aberta = k; ab.value(k, e.origem) } else ab.value(k, null); e.acende(null) } }
    Box(Modifier.fillMaxWidth().height(alto).onPlaced { e.lugar = it }
        .pointerInput(e) { fun em(p: Offset): String? = if (p.x < e.gx || p.x > e.gx + e.gw) null else e.ordem.firstOrNull { it.viva && p.y >= it.topo - 1.5f && p.y <= it.pe + 1.5f && it.pe - it.topo > 1 }?.k
            detectTapGestures(onPress = { p -> val k = em(p); if (k != null && !e.simulando) { e.acende(k); tryAwaitRelease(); e.acende(null) } }) { p -> em(p)?.let { abre(it) } } }
        .pointerInput(e) { awaitPointerEventScope { while (true) { val x = awaitPointerEvent(PointerEventPass.Main); val c = x.changes.firstOrNull() ?: continue; if (c.type != PointerType.Mouse) continue
            if (x.type == PointerEventType.Move && c.position.x in e.gx..(e.gx + e.gw)) { val k = e.ordem.firstOrNull { it.viva && c.position.y in it.topo..it.pe }?.k; if (k != e.acesa) e.acende(k); e.noMouse = true } else if (e.noMouse && (x.type == PointerEventType.Exit || x.type == PointerEventType.Move)) { e.noMouse = false; e.acende(null) } } } }) {
        // barras, ligações e a linha do teto
        Spacer(Modifier.matchParentSize().graphicsLayer { }.drawBehind {
            val s = m["sim"].toFloat(); val g = med.g.toPx() * (1 - s); val c = med.c.toPx() + med.cs.toPx() * s; val l = (med.l - 8.dp * s).toPx(); val xr = g + c + l; val px = size.height / m["esc"].coerceAtLeast(1.0); val li = med.linha.toPx(); val dp = 1.dp.toPx(); var y = size.height; e.gx = g; e.gw = c
            for (p in e.ordem) { val h = ((max(0.0, m[p.a]) + max(0.0, m[p.b])) * px).toFloat(); val vao = if (h > 5 * dp) 3 * dp else if (h > dp) dp else 0f; p.topo = y - h + vao; p.pe = y; y -= h }
            e.yt = size.height - (m["teto"] * px).toFloat(); val acesa = e.acesa; val luz = e.luz.value; val fora = if (e.origem.fora) e.aberta else null
            fun a(k: String, menos: Float) = if (acesa == null || acesa == k) 1f else 1 - menos * luz
            for (p in e.ordem) { val o = m[p.o].toFloat().coerceIn(0f, 1f); if (p.pe - p.topo < .5f || o < .02f) continue; val my = (p.topo + p.pe) / 2; val ly = ((m[p.y] + .5) * li).toFloat(); val x0 = g + c + 3 * dp; val x1 = xr - 4 * dp
                lig.rewind(); lig.moveTo(x0, my); lig.cubicTo(x0 + (x1 - x0) * .55f, my, x0 + (x1 - x0) * .45f, ly, x1, ly); drawPath(lig, if (p.k == acesa) lerp(tr, pl, luz) else tr, alpha = o * a(p.k, .5f), style = Stroke(1.5f * dp)) }
            for (p in e.ordem) if (p.k != fora) pedaco(p, m, g, c, cf, false, a(p.k, .65f))
            if (e.yt > 1.5f * dp) clipRect(bottom = e.yt - 1.5f * dp, top = -60 * dp) { for (p in e.ordem) if (p.item.tipo == TipoItem.CATEGORIA && p.topo < e.yt && p.k != fora) pedaco(p, m, g, c, cf, true, a(p.k, .65f)) }
            drawRoundRect(tx, Offset(0f, e.yt - dp), Size(g + c + 6 * dp, 2 * dp), CornerRadius(dp))
        })
        for (p in e.ordem) key(p.k) { Linha(e, p, med, esc, apoio, cf, abre, aoSimular) }
        PilulaDoTeto(e, med, esc, alto, aoTeto, aoTocarTeto)
    }
}
/** O teto: uma pílula na calha, que se arrasta de 50 em 50. */
@Composable private fun PilulaDoTeto(e: EstadoDaColuna, med: MedidaDaColuna, esc: Escrita, alto: Dp, aoTeto: (Double, Boolean) -> Unit, aoTocarTeto: () -> Unit) {
    val m = e.m; val v = vibrador(); val d = LocalDensity.current; val teto = e.tetoDito; fun quer(x: Double) = (Math.round(x / 50) * 50).toDouble()
    Box(Modifier.offset { IntOffset(0, (alto.toPx() * (1 - m["teto"] / m["esc"].coerceAtLeast(1.0)) - 24.dp.toPx()).roundToInt()) }.graphicsLayer { alpha = if (e.semPilula) 0f else 1 - m["sim"].toFloat().coerceIn(0f, 1f) }
        .puxaPilula(true, !e.simulando, comeca = { e.t0 = m["teto"]; e.encaixe = m.destino("teto"); e.pegou = true; m.poe("teto", e.t0); v(Vibra.LEVE) }, move = { dy ->
            val porPx = m["esc"] / with(d) { alto.toPx() }; val mn = 400.0; val mx = m["esc"]; var n = e.t0 - dy * porPx; if (n < mn) n = mn - (mn - n) * .2; if (n > mx) n = mx + (n - mx) * .15; m.poe("teto", n); val q = quer(n.coerceIn(mn, mx)); if (q != e.encaixe) { e.encaixe = q; aoTeto(q, false) } },
            fim = { e.pegou = false; m.vai("teto", e.encaixe); v(Vibra.LEVE); aoTeto(e.encaixe, true) }, toque = aoTocarTeto)
        .setas { n -> if (!e.simulando) aoTeto(quer(teto + n * 50).coerceAtLeast(400.0), true) }.size(med.pilula, 48.dp)
        .then(if (e.simulando) Modifier.clearAndSetSemantics { } else Modifier.semantics { role = Role.Button; contentDescription = "Teto do custo de vida"; stateDescription = esc.r(teto) + " reais"; onClick("Digitar o teto") { aoTocarTeto(); true }; progressBarRangeInfo = ProgressBarRangeInfo(teto.toFloat(), 400f..max(teto, m.destino("esc")).toFloat()); setProgress { x -> aoTeto(quer(x.toDouble()).coerceAtLeast(400.0), true); true } })) {
        CorpoDaPilula(e.pegou) { val x = m["teto"]; esc.r(if (e.pegou) e.encaixe else if (m.andando) x else m.destino("teto")) }
    }
}
private fun DrawScope.pedaco(p: Peca, m: Molas, g: Float, c: Float, cf: CoresFin, acima: Boolean, alfa: Float) {
    val h = p.pe - p.topo; if (h <= 0f) return; val a = max(0.0, m[p.a]); val b = max(0.0, m[p.b]); val ha = if (a + b > 0) (h * a / (a + b)).toFloat() else 0f; val r = 7.dp.toPx()
    val clara = if (acima) cf.passaClara else when (p.item.tipo) { TipoItem.CATEGORIA -> cf.clara; TipoItem.EVENTUAIS -> cf.ev; TipoItem.SOBRA -> cf.sobra }
    if (b > 0) drawRoundRect(clara, Offset(g, p.topo), Size(c, h), CornerRadius(min(r, h / 2)), alpha = alfa); if (ha > .3f) drawRoundRect(if (acima) cf.passa else cf.cheia, Offset(g, p.pe - ha), Size(c, ha), CornerRadius(min(r, ha / 2)), alpha = alfa)
}

/** Uma linha: nome, valor e, no simulador, a régua. O nome anda com a coluna; o valor fica parado na direita. */
@Composable private fun Linha(e: EstadoDaColuna, p: Peca, med: MedidaDaColuna, esc: Escrita, apoio: (Item) -> String, cf: CoresFin, abrir: (String) -> Unit, simular: (String, Double, Boolean) -> Unit) {
    val m = e.m; val x = p.item; val sub by remember(p, apoio) { derivedStateOf { apoio(p.item) } }; val cat = x.tipo == TipoItem.CATEGORIA; val i = remember { MutableInteractionSource() }; val vib = vibrador(); val tx = Cor.tx; val t2 = Cor.t2; val tr = Cor.tr; val pl = Cor.pl; val bola = if (Cor.escuro) Cor.tx else Cor.sf; var pegou by remember { mutableStateOf(false) }
    val num = rememberAlgarismos(remember(x.tipo) { (if (x.tipo == TipoItem.SOBRA) Letra.forte else Letra.texto).copy(lineHeight = 22.sp).coluna() }); val falta by remember(p) { derivedStateOf { if (p.item.tipo == TipoItem.SOBRA) -(e.visao?.sobra ?: 0.0) else 0.0 } }; val negativa = falta > 0
    LaunchedEffect(i) { i.interactions.collect { when (it) { is HoverInteraction.Enter, is PressInteraction.Press -> e.acende(p.k); is HoverInteraction.Exit, is PressInteraction.Release, is PressInteraction.Cancel -> e.acende(null) } } }
    val simula = rememberUpdatedState(simular); var preso by remember { mutableStateOf(-1.0) }; val total = x.a + x.b
    fun poe(n: Double, fim: Boolean) { val q = n.coerceIn(0.0, p.maximo); val cola = if (abs(q - p.base) < p.maximo * .018) p.base else Math.round(q / 5) * 5.0; if (cola != preso) { if (cola == p.base && preso >= 0) vib(Vibra.LEVE); preso = cola }; simula.value(p.k, cola, fim) }
    val trilho = if (med.icones) 50.dp else 0.dp; val valor = if (negativa) falta else total
    Layout({
        Box(Modifier.layoutId("toque").then(if (e.simulando || !p.viva) Modifier else Modifier.clickable(i, null, role = Role.Button) { abrir(p.k) }).semantics(mergeDescendants = true) { contentDescription = "${x.nome}, ${esc.r(valor)}" + if (sub.isNotEmpty()) ", $sub" else ""
            if (e.simulando && cat) { progressBarRangeInfo = ProgressBarRangeInfo(total.toFloat(), 0f..p.maximo.toFloat()); setProgress { n -> poe(n.toDouble(), true); true } } })
        if (med.icones) Box(Modifier.layoutId("icone").clearAndSetSemantics { }.graphicsLayer { alpha = 1 - m["sim"].toFloat().coerceIn(0f, 1f) }) { CirculoIcone(if (cat) iconeDe(x.k) else if (x.tipo == TipoItem.SOBRA) Icone.trendUp else Icone.bag, tamanho = 36.dp) }
        Column(Modifier.layoutId("nome").clearAndSetSemantics { }) { T(x.nome, estilo = if (x.k == CAT_COMIDA) LETRA_LINHA.copy(fontWeight = Letra.forte.fontWeight) else LETRA_LINHA, cor = if (cat) tx else t2, linhas = 1); if (sub.isNotEmpty()) S(sub, if (cat) Modifier.graphicsLayer { alpha = 1 - m["sim"].toFloat().coerceIn(0f, 1f) } else Modifier, estilo = LETRA_APOIO, linhas = 1) }
        if (med.faixa > 0.dp) FaixaTipica(e, x, med.faixa, Modifier.layoutId("faixa").graphicsLayer { alpha = 1 - m["sim"].toFloat().coerceIn(0f, 1f) })
    }, Modifier.fillMaxWidth().height(med.linha).offset { IntOffset(0, (m[p.y] * med.linha.toPx()).roundToInt()) }
        .then(if (e.simulando && cat && p.viva) Modifier.naoPuxaMenu().pointerInput(p) { fun largo() = size.width - (med.c + med.cs + med.l - 8.dp + trilho).toPx()
            fun x0() = size.width - largo()
            awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); val c = awaitHorizontalTouchSlopOrCancellation(d.id) { c, _ -> c.consume() }
                if (c == null) { if (currentEvent.changes.all { !it.pressed && !it.isConsumed } && d.position.x >= x0() - 12.dp.toPx()) poe(((d.position.x - x0()) / largo()).toDouble() * p.maximo, true); return@awaitEachGesture }
                val v0 = p.item.a + p.item.b; val de = c.position.x; pegou = true; horizontalDrag(c.id) { q -> poe(v0 + (q.position.x - de) / largo() * p.maximo, false); q.consume() }; pegou = false; poe(p.item.a + p.item.b, true) } } else Modifier)
        .drawBehind { val o = m[p.o].toFloat().coerceIn(0f, 1f); if (o < .02f) return@drawBehind; val s = m["sim"].toFloat().coerceIn(0f, 1f); val apaga = if (e.acesa == null || e.acesa == p.k) 1f else 1 - .55f * e.luz.value; val q = if (negativa) valor else max(0.0, m[p.a]) + max(0.0, m[p.b])
            with(num) { val y0 = (size.height - altura) / 2; escreveAte(esc.r(q), size.width, if (cat) entre(y0, 4.dp.toPx(), s) else y0, tx, o * apaga) }
            if (cat && s > .01f) { val xr = (med.g * (1 - s) + med.c + med.cs * s + med.l - 8.dp * s + trilho).toPx(); val w = size.width - xr; val cy = size.height - 11.dp.toPx(); val h = 4.dp.toPx(); val f = (q / p.maximo).toFloat().coerceIn(0f, 1f); val r = CornerRadius(h / 2)
                drawRoundRect(tr, Offset(xr, cy - h / 2), Size(w, h), r, alpha = s); drawRoundRect(pl, Offset(xr, cy - h / 2), Size(w * f, h), r, alpha = s); val b = (p.base / p.maximo).toFloat().coerceIn(0f, 1f); drawRoundRect(t2, Offset(xr + w * b - dp1(), cy - 6.dp.toPx()), Size(2 * dp1(), 12.dp.toPx()), CornerRadius(dp1()), alpha = s)
                val cb = Offset(xr + w * f, cy); if (pegou) drawCircle(pl, 17.dp.toPx(), cb, alpha = .16f); drawCircle(Color(0x143C0F28), 11.5.dp.toPx(), cb + Offset(0f, dp1()), alpha = s); drawCircle(Color(0x2E3C0F28), 10.6.dp.toPx(), cb + Offset(0f, .8f * dp1()), alpha = s); drawCircle(bola, 10.dp.toPx(), cb, alpha = s) } }) { med0, k ->
        val w = k.maxWidth; val h = k.maxHeight; fun de(id: String) = med0.firstOrNull { it.layoutId == id }
        val xr0 = (med.g + med.c + med.l).roundToPx(); val fim = num.largura(if (esc.oculto) ESCONDIDO else esc.r(max(valor, p.item.maior))).roundToInt().coerceAtLeast(if (med.icones) 58.dp.roundToPx() else 0) + 10.dp.roundToPx()
        val tq = de("toque")!!.measure(Constraints.fixed(w - xr0, h)); val ic = de("icone")?.measure(Constraints()); val fx = de("faixa")?.measure(Constraints()); val ix = if (ic != null) ic.width + 12.dp.roundToPx() else 0; val nm = de("nome")!!.measure(Constraints(0, (w - xr0 - ix - fim - if (fx != null) fx.width + 12.dp.roundToPx() else 0).coerceAtLeast(0)))
        layout(w, h) { val s = m["sim"].toFloat().coerceIn(0f, 1f); val o = m[p.o].toFloat().coerceIn(0f, 1f); if (o < .02f) return@layout; val xr = (med.g * (1 - s) + med.c + med.cs * s + med.l - 8.dp * s).roundToPx(); val apaga = if (e.acesa == null || e.acesa == p.k) 1f else 1 - .55f * e.luz.value
            tq.place(xr0, 0); ic?.placeWithLayer(xr, (h - ic.height) / 2) { alpha = o * apaga }; fx?.placeWithLayer(w - fim - fx.width, (h - fx.height) / 2) { alpha = o * apaga }
            val y0 = (h - nm.height) / 2f; nm.placeWithLayer(xr + ix, (if (cat) entre(y0, 4.dp.toPx(), s) else y0).roundToInt()) { alpha = o * apaga } }
    }
}
private fun DrawScope.dp1() = 1.dp.toPx()
/** No computador: de quanto a quanto a categoria vai, e onde fica o típico. */
@Composable private fun FaixaTipica(e: EstadoDaColuna, x: Item, larg: Dp, modifier: Modifier) { val cf = coresFin(); val mx = e.visao?.itens?.filter { it.maior - it.menor > 1 }?.maxOfOrNull { it.maior } ?: 1.0; val tem = x.maior - x.menor > 1; val pl = Cor.pl
    Spacer(modifier.size(larg, 14.dp).drawBehind { if (!tem) return@drawBehind; val x0 = (x.menor / mx * size.width).toFloat(); val w = max(6.dp.toPx(), ((x.maior - x.menor) / mx * size.width).toFloat()); drawRoundRect(cf.f5, Offset(x0, 3.dp.toPx()), Size(w, 8.dp.toPx()), CornerRadius(4.dp.toPx())); val t = ((x.a + x.b) / mx * size.width).toFloat(); drawRoundRect(pl, Offset(t - 1.5.dp.toPx(), 0f), Size(3.dp.toPx(), size.height), CornerRadius(1.5.dp.toPx())) }) }

internal fun iconeDe(cat: String): Ph = when (cat) { "Moradia" -> Icone.house; "Contas" -> Icone.lightning; "Assinaturas" -> Icone.monitorPlay; "Saúde" -> Icone.heartbeat; "Transporte" -> Icone.car; "Mercado" -> Icone.shoppingCart; "Restaurantes", CAT_COMIDA -> Icone.forkKnife; "Lazer" -> Icone.gameController; "Compras", EVENTUAIS -> Icone.bag; "Educação" -> Icone.bookOpen; else -> Icone.dotsThree }
