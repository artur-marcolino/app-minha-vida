package app.minhavida.novo.financas

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.dados.Conversas
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.ditadoNaCaixa
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/* Finanças no celular: três abas no mesmo lugar. Ao trocar, um pedaço da coluna se abre e vira o gráfico da outra aba, e a pílula do teto escorrega até a de lá. */

internal fun nomeDaAba(a: Aba) = when (a) { Aba.CUSTO -> "Custo de vida"; Aba.FUTURO -> "Futuro"; Aba.VR -> "VR" }

/** Abas com um risco que desliza. ponto: a que tem um aviso dentro. */
@Composable internal fun AbasFin(nomes: List<String>, escolhida: Int, ponto: Int?, modifier: Modifier = Modifier, vao: Dp = 11.dp, altura: Dp = 48.dp, aoEscolher: (Int) -> Unit) {
    val lugares = remember(nomes) { mutableStateListOf(*Array(nomes.size) { 0f to 0f }) }; val x = remember { Animatable(-1f) }; val w = remember { Animatable(0f) }; val (ax, aw) = lugares.getOrElse(escolhida) { 0f to 0f }; val calmo = LocalCalmo.current; val pl = Cor.pl
    // letra grande do Android não pode empurrar a terceira aba para fora
    val tam = with(LocalDensity.current) { minOf(17.sp.toPx(), 18.5.dp.toPx()).toSp() }
    LaunchedEffect(ax, aw) { if (aw <= 0f) return@LaunchedEffect; if (x.value < 0 || calmo) { x.snapTo(ax); w.snapTo(aw) } else { launch { x.animateTo(ax, muda()) }; w.animateTo(aw, muda()) } }
    Row(modifier.height(altura).semantics { isTraversalGroup = true }.drawBehind { if (x.value >= 0) { val m = vao.toPx() + 1.dp.toPx(); drawRoundRect(pl, Offset(x.value + m, size.height - 9.dp.toPx()), Size(max(0f, w.value - 2 * m), 3.dp.toPx()), CornerRadius(1.5.dp.toPx())) } }, verticalAlignment = Alignment.CenterVertically) {
        nomes.forEachIndexed { i, n -> val on = i == escolhida; val cor by animateColorAsState(if (on) Cor.tx else Cor.t2, some(), label = "aba")
            Box(Modifier.onPlaced { c -> val p = c.positionInParent().x to c.size.width.toFloat(); if (lugares[i] != p) lugares[i] = p }.toque(papel = Role.Tab) { aoEscolher(i) }.semantics { selected = on }.height(altura).padding(horizontal = vao), Alignment.Center) {
                T(n, estilo = (if (on) Letra.forte else Letra.texto).copy(fontSize = tam), cor = cor, linhas = 1); Ponto(ponto == i, Modifier.align(Alignment.TopEnd).offset(x = vao - 3.dp, y = 11.dp), 7.dp) } } }
}

/** De uma aba a outra: 0 é a coluna, 1 é a outra ponta. Voltar no meio só troca o destino da mola. */
@Stable internal class Viagem(private val escopo: CoroutineScope) {
    val a = Animatable(0f); val entra = Animatable(1f); var lado by mutableStateOf<Aba?>(null); private set; var saindo by mutableStateOf<Aba?>(null); private set; /** quanto a que sai já tinha rolado */ var rolou by mutableFloatStateOf(0f); private set
    internal var contorno: Contorno? = null
    /** Já há o que mostrar no lugar das pílulas de verdade: só então elas se escondem. */ internal var pronto by mutableStateOf(false)
    private var job: Job? = null
    fun vai(era: Aba, nova: Aba, rolado: Float, calmo: Boolean) { saindo = era; rolou = rolado
        if (calmo) { fim(); return }
        if (era != Aba.CUSTO && nova != Aba.CUSTO) { fim(); escopo.launch { entra.snapTo(0f); entra.animateTo(1f, some(220)) }; return }
        val l = if (nova == Aba.CUSTO) era else nova; val mesma = lado == l && job?.isActive == true; if (!mesma) { contorno = null; pronto = false }; lado = l; job?.cancel()
        job = escopo.launch { if (!mesma) a.snapTo(if (era == Aba.CUSTO) 0f else 1f); a.animateTo(if (nova == Aba.CUSTO) 0f else 1f, spring(1f, 300f, .002f)); fim() } }
    private fun fim() { lado = null; saindo = null; contorno = null; pronto = false; rolou = 0f; job = null }
}
/** O que se transforma: o pedaço da coluna, o contorno do gráfico de lá e as duas pílulas. */
internal class Contorno(val de: androidx.compose.ui.geometry.Rect, val cima: List<Offset>, val baixo: List<Offset>, val p0: Offset, val p1: Offset?, val t0: String, val t1: String)

@Composable internal fun InicioDoCelular(t: TelaViva) {
    val f = financas(); val c = t.casca; val v = vibrador(); val calmo = LocalCalmo.current; val rola = rememberScrollState(); val escopo = rememberCoroutineScope(); val viagem = remember { Viagem(escopo) }; val q = f.quadro
    remember(t.p) { when (t.txt("aba")) { "vr" -> f.aba = Aba.VR; "futuro" -> f.aba = Aba.FUTURO }; f.cursor = null; 0 }
    DisposableEffect(f) { onDispose { f.pararDeSimular() } }; val simulando by remember { derivedStateOf { f.sim != null } }; val aba = f.aba
    var montadas by remember { mutableStateOf(setOf(aba)) }; if (aba !in montadas) montadas = montadas + aba
    // as outras abas se montam depois, com a tela parada: trocar não espera nada
    LaunchedEffect(t.assentada, q != null) { if (t.assentada && q != null) for (a in Aba.entries) if (a !in montadas) { delay(350); montadas = montadas + a } }
    fun vai(nova: Aba) { val era = f.aba; if (nova == era) return; f.pararDeSimular(); f.destino = null; val y = rola.value.toFloat(); f.aba = nova; montadas = montadas + nova; rola.dispatchRawDelta(-y); viagem.vai(era, nova, y, calmo) }
    val ir = remember(t, f) { Destinos({ k, o -> t.ir("financas/categoria", "cat" to k, de = o) }, { vai(Aba.FUTURO) }, { vai(Aba.VR) }, { t.ir("financas/lancamentos") }, { t.ir("financas/banco") }, { t.ir("financas/repete") }, { id, o -> t.ir("financas/investimento", "id" to id, de = o) }) }
    LaunchedEffect(simulando) { if (simulando) { c.barras(true); if (rola.value > 0) if (calmo) rola.scrollTo(0) else rola.animateScrollTo(0, muda(Tempo.T4)) } }
    val mes = f.mes; t.AoVoltar(simulando || mes != null || aba != Aba.CUSTO) { if (f.sim != null) f.pararDeSimular() else if (f.mes != null) f.mes = null else if (f.aba != Aba.CUSTO) vai(Aba.CUSTO) else return@AoVoltar false; true }
    t.UsaAlto(BotaoAlto(Icone.dotsThree, "Mais em Finanças") { c.folhaMais(f, ir) }); CaixaDeFinancas(t, f, ir, simulando, 150.dp) { BarraDoSimulador(f, false) { vai(Aba.FUTURO) } }

    val estreito = t.largura in 1.dp..368.dp; val margem = if (c.noPc) 28.dp else 24.dp; val fo = remember(estreito, margem) { Formato(false, estreito, margem) }; val m = margensDaTela(true)
    val col = rememberColuna(); val leq = rememberLeque(); val vr = rememberVr(); val med = colunaDoCelular()
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rola).padding(start = margem, end = margem, top = m.calculateTopPadding(), bottom = m.calculateBottomPadding())) {
        AbasFin(Aba.entries.map(::nomeDaAba), aba.ordinal, if (pontoNoVr(q?.vale)) Aba.VR.ordinal else null, Modifier.padding(start = if (c.noPc) 0.dp else if (estreito) 37.dp else 39.dp, top = 6.dp).offset(x = if (c.noPc) (-11).dp else 0.dp), if (estreito) 7.dp else 11.dp) { v(Vibra.LEVE); vai(Aba.entries[it]) }
        if (q == null || q.nunca) { Carregando(); return@Column }
        AvisoDoBanco(f, q, Modifier.padding(top = 10.dp))
        Abas3(aba, viagem, col, leq, vr, f, med, montadas) { a -> Column(Modifier.fillMaxWidth()) { when (a) {
            Aba.CUSTO -> if (q.vazio) SemBanco(f, Modifier.padding(top = 150.dp)) else { ParteCusto(f, q, col, med, fo, ir, t.assentada)
                val apaga by animateFloatAsState(if (simulando) .35f else 1f, muda(), label = "resto")
                Box { Column(Modifier.graphicsLayer { alpha = apaga }) { ParteMes(f, q, Modifier.padding(top = 34.dp)); ParteMudou(f, q, ir, Modifier.padding(top = 34.dp)); PartePe(f, q, ir, Modifier.padding(top = 34.dp)) }; if (simulando) Spacer(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } }) }; if (simulando) Spacer(Modifier.height(80.dp)) }
            Aba.FUTURO -> ParteFuturo(f, q, leq, fo, ir, visivel = aba == Aba.FUTURO)
            Aba.VR -> ParteVr(f, q, vr, fo, ir)
        } } }
    }
}

/** A caixa de escrever da área. No simulador, vira a barra do resultado. */
@Composable internal fun CaixaDeFinancas(t: TelaViva, f: Financas, ir: Destinos, simulando: Boolean, alturaDaBarra: Dp, noVr: Boolean = f.aba == Aba.VR, barra: @Composable () -> Unit) {
    val c = t.casca; val esc = escrita(); val ctx = LocalContext.current; val cs = remember { Conversas.de(ctx) }; val pronta = f.quadro?.nunca == false; val solta = rememberSoltaFoco()
    // no celular o teclado sai da frente: o que mudou na tela, ou a resposta, está atrás dele
    fun manda(x: String) = c.enviarDaCaixa(f, x, noVr, esc, ir).also { if (it && !c.noPc) solta() }
    val dit = ditadoNaCaixa(t, cs, remember { cs.aberta("financas") }) { manda(it) }; val b = rememberUpdatedState(barra); val mic = rememberUpdatedState(dit.mic)
    LaunchedEffect(Unit) { snapshotFlow { t.escrito.text.isEmpty() }.collect { if (it) f.destino = null } }
    t.UsaCaixa(if (!pronta) null else remember(noVr, simulando, alturaDaBarra, esc, f, ir, dit.modo, c) { Caixa(if (noVr) "32 no almoço" else "Pergunte ou anote um gasto", ::manda, previa = { x -> PreviaDaCaixa(f, x, noVr) }, mais = { if (noVr) c.folhaRegistrar(f, null) else c.folhaNovo(f) }, mic = { mic.value() }, modo = if (simulando) ModoCaixa("simular", alturaDaBarra) { b.value() } else dit.modo) })
}

/** As três no mesmo lugar: só a escolhida (e a que está saindo) se vê; as outras ficam medidas e prontas. */
@Composable private fun Abas3(aba: Aba, viagem: Viagem, col: EstadoDaColuna, leq: EstadoDoLeque, vr: EstadoDoVr, f: Financas, med: MedidaDaColuna, montadas: Set<Aba>, conteudo: @Composable (Aba) -> Unit) {
    val lado = viagem.lado; val saindo = viagem.saindo; val cf = coresFin(); val esc = escrita(); val p = remember { Path() }; val aqui = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val esconde = lado != null && viagem.pronto; SideEffect { col.semPilula = esconde; leq.semPilula = esconde; vr.semPilula = esconde }
    fun contorno(): Contorno? { viagem.contorno?.let { return it }; val l = lado ?: return null; val o = aqui[0]?.takeIf { it.isAttached } ?: return null; val cl = col.lugar?.takeIf { it.isAttached } ?: return null; val r = col.retangulo(if (l == Aba.FUTURO) SOBRA else app.minhavida.nucleo.CAT_COMIDA) ?: return null; val dl = (if (l == Aba.FUTURO) leq.lugar else vr.lugar)?.takeIf { it.isAttached } ?: return null; val (cima, baixo) = (if (l == Aba.FUTURO) leq.forma() else vr.forma()) ?: return null
        val c0 = o.localPositionOf(cl, Offset.Zero); val d0 = o.localPositionOf(dl, Offset.Zero); val meia = leq.folga.coerceAtLeast(1f) * 24; val e = f.quadro?.vale
        val p1 = if (l == Aba.FUTURO) Offset(0f, leq.yDaMeta() - meia) else if (e?.fim != null && e.estado != app.minhavida.nucleo.EstadoVr.ACABOU) Offset((vr.x(minOf(vr.m.destino("b"), e.total.toDouble())) - 37 * vr.folga).coerceIn(0f, max(0f, vr.larg - 74 * vr.folga)), vr.pe - 24 * vr.folga) else null
        return Contorno(r.translate(c0), cima.map { it + d0 }, baixo.map { it + d0 }, c0 + Offset(0f, col.yt - 24 * vr.folga.coerceAtLeast(leq.folga)), p1?.plus(d0), esc.r(f.teto), if (l == Aba.FUTURO) esc.k(f.meta) else e?.let { app.minhavida.novo.financas.diaCurto(app.minhavida.nucleo.somaDias(it.de, minOf(it.total, it.passados + (it.fim?.get(1) ?: it.faltam)))) }.orEmpty()).also { viagem.contorno = it; viagem.pronto = true } }
    Box(Modifier.fillMaxWidth().onPlaced { aqui[0] = it }) {
        Layout({ for (a in Aba.entries) Box(Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; val l = viagem.lado; val k = viagem.a.value
            if (l != null) { if (a == Aba.CUSTO) alpha = (1 - k / .42f).coerceIn(0f, 1f) else if (a == l) { alpha = ((k - .4f) / .6f).coerceIn(0f, 1f); if (viagem.contorno == null) translationX = (1 - k) * 16.dp.toPx() } } else if (a == f.aba) { val e = viagem.entra.value; if (e < 1f) { alpha = e; translationX = (1 - e) * 16.dp.toPx() } } }) { if (a in montadas) conteudo(a) } }) { m, k ->
            val l = m.map { it.measure(Constraints.fixedWidth(k.maxWidth)) }; layout(k.maxWidth, max(l[aba.ordinal].height, 560.dp.roundToPx())) { for (a in Aba.entries) { val sai = lado != null && a == saindo && a != aba; if (a == aba || sai || lado != null && (a == Aba.CUSTO || a == lado)) l[a.ordinal].place(0, if (a != aba) -viagem.rolou.roundToInt() else 0) } } }
        if (lado != null) { val cor = if (lado == Aba.FUTURO) cf.f8 else cf.f5
            Spacer(Modifier.matchParentSize().drawBehind { val a = viagem.a.value.coerceIn(0f, 1f); val c = contorno() ?: return@drawBehind; val k = ((a - .03f) / .68f).coerceIn(0f, 1f); val n = c.cima.lastIndex; p.rewind()
                for (i in 0..n) { val fr = i.toFloat() / n; val x = entre(c.de.left + c.de.width * fr, c.cima[i].x, k); val y = entre(c.de.top, c.cima[i].y, k); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; for (i in n downTo 0) { val fr = i.toFloat() / n; p.lineTo(entre(c.de.left + c.de.width * fr, c.baixo[i].x, k), entre(c.de.bottom, c.baixo[i].y, k)) }; p.close(); drawPath(p, cor, alpha = if (a < .72f) 1f else ((.97f - a) / .25f).coerceIn(0f, 1f)) })
            Box(Modifier.offset { val a = viagem.a.value; val c = contorno(); val b = c?.p1; if (c == null || b == null) IntOffset.Zero else { val k = ((a - .03f) / .68f).coerceIn(0f, 1f); IntOffset(entre(c.p0.x, b.x, k).roundToInt(), entre(c.p0.y, b.y, k).roundToInt()) } }
                .graphicsLayer { val a = viagem.a.value; alpha = if (viagem.contorno?.p1 == null) 0f else if (a < .93f) 1f else ((1 - a) / .07f).coerceIn(0f, 1f) }.size(med.pilula + 4.dp, 48.dp).clearAndSetSemantics { }) { CorpoDaPilula(false) { val c = viagem.contorno; if (c == null) "" else if (viagem.a.value < .5f) c.t0 else c.t1 } } }
    }
}
/** A moldura das telas de detalhe no celular. cor: a tela nasce da cor do pedaço tocado, que some em 260 ms. */
@Composable internal fun TelaDeDetalhe(t: TelaViva, cor: Boolean = false, conteudo: @Composable (Financas, Moldura) -> Unit) { val f = financas(); val c = t.casca; val calmo = LocalCalmo.current
    val ir = remember(t, f) { fun volta(a: Aba) { f.aba = a; c.trocar("financas/inicio") }; Destinos({ k, o -> t.ir("financas/categoria", "cat" to k, de = o) }, { volta(Aba.FUTURO) }, { volta(Aba.VR) }, { t.ir("financas/lancamentos") }, { t.ir("financas/banco") }, { t.ir("financas/repete") }, { id, o -> t.ir("financas/investimento", "id" to id, de = o) }) }
    CaixaDeFinancas(t, f, ir, false, 0.dp, noVr = false) { }; val mo = molduraDaTela(); val aceso = cor && t.origem != null && !calmo; val a = remember { Animatable(if (aceso) 1f else 0f) }; LaunchedEffect(Unit) { a.animateTo(0f, some(260)) }; val pl = if (t.txt("cat") == EVENTUAIS) coresFin().ev else coresFin().clara
    Box(Modifier.fillMaxSize()) { conteudo(f, mo); if (aceso) Spacer(Modifier.matchParentSize().drawBehind { if (a.value > 0f) drawRect(pl, alpha = a.value) }) } }
