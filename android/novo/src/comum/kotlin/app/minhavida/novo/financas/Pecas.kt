package app.minhavida.novo.financas

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/* As peças que só Finanças tem. */

/** As misturas da área, todas de ameixa e rosa sobre o fundo. */
@Immutable internal class CoresFin(private val c: Cores) {
    private fun pl(f: Float) = Cor.mistura(c.pl, c.bg, f)
    /** Fixo, ou o que já saiu. */ val cheia = c.pl; /** O que varia. */ val clara = pl(if (c.escuro) .5f else .52f); val ev = pl(.28f); val sobra = pl(.17f)
    /** O pedaço que passa do teto. */ val passa = c.ac; val passaClara = Cor.mistura(c.ac, c.bg, if (c.escuro) .8f else .58f)
    val f8 = pl(.17f); val f5 = pl(.34f); val area = pl(.13f); val previsto = pl(.24f); val tipico = pl(.11f)
}
@Composable internal fun coresFin(): CoresFin { val c = LocalCores.current; return remember(c) { CoresFin(c) } }

internal val LETRA_NUMERO = Letra.numero.copy(lineHeight = 60.sp)
/** O segundo número de uma tela: 28 de corpo. */
internal val LETRA_NUMERO2 = Letra.numero.copy(fontSize = 28.sp, lineHeight = 40.sp, letterSpacing = (-.02).em)
internal val LETRA_LINHA = Letra.texto.copy(lineHeight = 22.sp); internal val LETRA_APOIO = Letra.s.copy(lineHeight = 18.sp)

/* ================= números ================= */

/** Um número grande desenhado: texto() é lido no desenho, então muda a cada quadro sem refazer nada. Se não cabe, encolhe. O leitor de tela lê descricao. */
@Composable internal fun NumeroDesenhado(descricao: String, modifier: Modifier = Modifier, estilo: TextStyle = LETRA_NUMERO, aDireita: Boolean = false, cor: Color = LocalTinta.current, texto: () -> String) {
    val n = rememberAlgarismos(estilo); val alto = with(LocalDensity.current) { estilo.lineHeight.toDp() }
    Spacer(modifier.height(alto).semantics { contentDescription = descricao }.graphicsLayer { }.drawBehind { val t = texto(); val w = n.largura(t); val e = if (w > size.width) size.width / w else 1f; val x = if (aDireita) size.width - w * e else 0f
        with(n) { if (e == 1f) escreve(t, x, (size.height - altura) / 2, cor) else scale(e, e, Offset(x, size.height * .62f)) { escreve(t, x, (size.height - altura) / 2, cor) } } })
}
/** Conta até o valor novo em 420 ms, de onde estiver. direto: é o dedo que muda, então já está lá. */
@Composable internal fun NumeroGrande(valor: Double, modifier: Modifier = Modifier, direto: Boolean = false, estilo: TextStyle = LETRA_NUMERO, aDireita: Boolean = false, escreve: (Double) -> String) {
    val a = remember { Animatable(1f) }; val p = remember { doubleArrayOf(valor, valor) }; val f = rememberUpdatedState(escreve)
    if (direto && p[1] != valor) { p[0] = valor; p[1] = valor }
    LaunchedEffect(valor) { if (valor != p[1]) { p[0] += (p[1] - p[0]) * a.value; p[1] = valor; a.snapTo(0f); a.animateTo(1f, tween(420, easing = CubicBezierEasing(.165f, .84f, .44f, 1f))) } }
    val v = rememberUpdatedState(valor)
    NumeroDesenhado(escreve(valor), modifier, estilo, aDireita, LocalTinta.current) { val x = a.value; v.value; f.value(if (x == 1f) p[1] else p[0] + (p[1] - p[0]) * x) }
}

/* ================= botões ================= */

/** O botão pequeno ao lado da frase: 40 de altura, 48 de toque. */
@Composable internal fun BotaoPequeno(texto: String, modifier: Modifier = Modifier, icone: Ph? = null, ocupado: Boolean = false, fundo: Color = Cor.bu, aoTocar: () -> Unit) =
    Box(modifier.toque(ligado = !ocupado, aoTocar = aoTocar).heightIn(min = 48.dp), Alignment.Center) { Row(Modifier.background(fundo, CircleShape).heightIn(min = 40.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { if (ocupado) Gira(18.dp) else if (icone != null) Ic(icone, 18.dp); T(texto, estilo = Letra.sForte, linhas = 1) } }
/** Pílula de escolher com um número ao lado: "No teto 834". */
@Composable internal fun FichaComValor(texto: String, valor: String, marcada: Boolean, modifier: Modifier = Modifier, papel: Role = Role.Button, aoTocar: () -> Unit) {
    val f by animateColorAsState(if (marcada) Cor.tx else Cor.bu, some(), label = "fundo"); val c by animateColorAsState(if (marcada) Cor.bg else Cor.tx, some(), label = "tinta"); val c2 by animateColorAsState(if (marcada) Cor.mistura(Cor.bg, Cor.tx, .8f) else Cor.t2, some(), label = "valor")
    Row(modifier.toque(papel = papel, aoTocar = aoTocar).semantics { selected = marcada }.heightIn(min = 48.dp).drawBehind { drawRoundRect(f, cornerRadius = CornerRadius(size.height / 2)) }.padding(horizontal = 17.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(texto, estilo = if (marcada) Letra.botao else Letra.texto, cor = c, linhas = 1); if (valor.isNotEmpty()) T(valor, estilo = Letra.texto.coluna(), cor = c2, linhas = 1) }
}
/** Fila que rola de lado e sai das margens da tela. margem: a da página. */
@Composable internal fun Fila(margem: Dp, modifier: Modifier = Modifier, vao: Dp = 8.dp, rola: androidx.compose.foundation.ScrollState = rememberScrollState(), conteudo: @Composable RowScope.() -> Unit) =
    Row(modifier.foraDaMargem(margem).fillMaxWidth().naoPuxaMenu().horizontalScroll(rola).padding(horizontal = margem), Arrangement.spacedBy(vao), Alignment.CenterVertically, conteudo)
internal fun Modifier.foraDaMargem(m: Dp): Modifier = if (m == 0.dp) this else layout { medida, k -> val x = m.roundToPx(); val w = k.maxWidth + 2 * x; val p = medida.measure(k.copy(minWidth = w, maxWidth = w)); layout(k.maxWidth, p.height) { p.place(-x, 0) } }
@Composable internal fun Fichas(l: List<Pair<String, String>>, escolhida: String?, modifier: Modifier = Modifier, aoEscolher: (String) -> Unit) { val v = vibrador(); FlowRow(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { for ((k, t) in l) key(k) { Ficha(t, k == escolhida) { v(Vibra.LEVE); aoEscolher(k) } } } }
@Composable internal fun Bloco(titulo: String, modifier: Modifier = Modifier, apoio: String = "") = Column(modifier.fillMaxWidth()) { T(titulo, Modifier.semantics { heading() }, Letra.t1); if (apoio.isNotEmpty()) S(apoio, Modifier.padding(top = 2.dp)) }

/* ================= o que se arrasta ================= */

/**
 * Pílula presa num gráfico (teto, meta, fim do VR). Toma o gesto depois de 3 dp, antes de a página rolar, e mede o dedo na janela: a pílula anda junto e enganaria a conta.
 * move recebe quanto andou desde que pegou. Um toque sem andar é toque().
 */
@Composable internal fun Modifier.puxaPilula(vertical: Boolean, ligada: Boolean = true, comeca: () -> Unit, move: (Float) -> Unit, fim: () -> Unit, toque: () -> Unit): Modifier {
    val lugar = remember { arrayOfNulls<LayoutCoordinates>(1) }; val c = rememberUpdatedState(comeca); val m = rememberUpdatedState(move); val f = rememberUpdatedState(fim); val t = rememberUpdatedState(toque)
    return onPlaced { lugar[0] = it }.naoPuxaMenu().pointerInput(vertical, ligada) { if (!ligada) return@pointerInput
        awaitEachGesture { val d = awaitFirstDown(); d.consume(); fun onde(p: Offset) = (lugar[0]?.takeIf { it.isAttached }?.localToWindow(p) ?: p).let { if (vertical) it.y else it.x }
            val p0 = onde(d.position); var base = 0f; var on = false
            try { while (true) { val x = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; val dd = onde(x.position) - p0
                if (!x.pressed) { x.consume(); if (!on) t.value(); break }
                if (!on && abs(dd) > 3.dp.toPx()) { on = true; base = dd; c.value() }; if (on && x.positionChanged()) m.value(dd - base); x.consume() } } finally { if (on) f.value() } } }
}
/** Setas do teclado numa peça que se arrasta. */
internal fun Modifier.setas(aoMudar: (Int) -> Unit): Modifier = this.onKeyEvent { e -> val n = when (e.key) { Key.DirectionUp, Key.DirectionRight -> 1; Key.DirectionDown, Key.DirectionLeft -> -1; Key.PageUp -> 5; Key.PageDown -> -5; else -> 0 }; if (n == 0) false else { if (e.type == KeyEventType.KeyDown) aoMudar(n); true } }.focusable()

/** A forma das pílulas presas: 36 de altura dentro de 48 de toque, com o texto desenhado. */
@Composable internal fun BoxScope.CorpoDaPilula(pegou: Boolean, texto: () -> String) { val z by animateFloatAsState(if (pegou) 1.08f else 1f, some(), label = "pega"); val n = rememberAlgarismos(remember { Letra.sForte.coluna() }); val tx = Cor.tx
    Spacer(Modifier.align(Alignment.Center).fillMaxWidth().height(36.dp).graphicsLayer { scaleX = z; scaleY = z }.solta(CircleShape, altura = 7.dp).drawBehind { val t = texto(); with(n) { escreve(t, (size.width - largura(t)) / 2, (size.height - altura) / 2, tx) } }) }

/**
 * Régua: nome, valor e trilho. A bolinha fica debaixo do dedo desde o primeiro movimento; o pouco que faltava até ele se desfaz em mola. marcas prendem de leve, com vibração.
 * curva > 1 dá mais trilho aos valores pequenos. texto(v) pode ter uma parte de apoio (AnnotatedString).
 */
@Composable internal fun ReguaFin(nome: String, valor: Double, min: Double, max: Double, passo: Double, modifier: Modifier = Modifier, curva: Double = 1.0, marcas: List<Double> = emptyList(), texto: (Double) -> AnnotatedString, aoMudar: (Double, Boolean) -> Unit) {
    val e = rememberCoroutineScope(); val v = vibrador(); val am = rememberUpdatedState(aoMudar); val ms = rememberUpdatedState(marcas); val calmo = LocalCalmo.current
    fun pr(x: Double) = ((x - min) / (max - min)).coerceIn(0.0, 1.0).pow(1 / curva).toFloat()
    fun de(f: Float) = min + (max - min) * f.coerceIn(0f, 1f).toDouble().pow(curva)
    val pos = remember { Animatable(pr(valor)) }; val dedo = remember { mutableFloatStateOf(Float.NaN) }; val resto = remember { Animatable(0f) }; var preso by remember { mutableStateOf<Double?>(null) }; val ult = remember { doubleArrayOf(valor) }; val pegou = !dedo.floatValue.isNaN()
    LaunchedEffect(valor, max, pegou) { ult[0] = valor; if (!pegou) { if (calmo) pos.snapTo(pr(valor)) else pos.animateTo(pr(valor), spring(1f, 340f)) } }
    val halo by animateFloatAsState(if (pegou) 1f else 0f, some(), label = "halo")
    fun onde() = dedo.floatValue.let { if (it.isNaN()) pos.value else (it + resto.value).coerceIn(0f, 1f) }
    fun escolhe(f: Float, fim: Boolean) { val b = de(f); val m = ms.value.filter { it in min..max }.minByOrNull { abs(pr(it) - f) }?.takeIf { abs(pr(it) - f) < .022f }; if (m != preso) { preso = m; if (m != null) v(Vibra.LEVE) }; val n = (m ?: ((b / passo).roundToInt() * passo)).coerceIn(min, max); if (n != ult[0] || fim) { ult[0] = n; am.value(n, fim) } }
    val tr = Cor.tr; val pl = Cor.pl; val t2 = Cor.t2; val bola = if (Cor.escuro) Cor.tx else Cor.sf; val t = texto(valor)
    Column(modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { T(nome, Modifier.weight(1f), linhas = 1); T(t, estilo = Letra.forte.coluna(), linhas = 1) }
        Spacer(Modifier.fillMaxWidth().height(40.dp).semantics { contentDescription = nome; stateDescription = t.text; progressBarRangeInfo = ProgressBarRangeInfo(valor.toFloat(), min.toFloat()..max.toFloat()); setProgress { x -> am.value(x.toDouble().coerceIn(min, max), true); true } }
            .setas { n -> am.value(((valor + n * passo) / passo).roundToInt().times(passo).coerceIn(min, max), true) }.naoPuxaMenu()
            .pointerInput(min, max) { val m = 14.dp.toPx(); fun em(x: Float) = ((x - m) / (size.width - 2 * m)).coerceIn(0f, 1f)
                awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); val x = awaitHorizontalTouchSlopOrCancellation(d.id) { c, _ -> c.consume() }
                    if (x == null) { if (currentEvent.changes.all { !it.pressed && !it.isConsumed }) { e.launch { pos.snapTo(onde()) }; escolhe(em(d.position.x), true) }; return@awaitEachGesture }
                    val f = em(x.position.x); e.launch { resto.snapTo(pos.value - f); if (calmo) resto.snapTo(0f) else resto.animateTo(0f, spring(1f, 500f)) }; dedo.floatValue = f; escolhe(f, false)
                    horizontalDrag(x.id) { c -> val g = em(c.position.x); dedo.floatValue = g; escolhe(g, false); c.consume() }
                    val fim = onde(); e.launch { pos.snapTo(fim); dedo.floatValue = Float.NaN }; am.value(ult[0], true) } }
            .drawBehind { val m = 14.dp.toPx(); val w = size.width - 2 * m; val cy = size.height / 2; val h = 6.dp.toPx(); val r = CornerRadius(h / 2); val f = onde(); drawRoundRect(tr, Offset(0f, cy - h / 2), Size(size.width, h), r); drawRoundRect(pl, Offset(0f, cy - h / 2), Size(m + w * f, h), r)
                for (k in marcas) if (k in min..max) drawRoundRect(t2, Offset(m + w * pr(k) - 1.25.dp.toPx(), cy - 7.dp.toPx()), Size(2.5.dp.toPx(), 14.dp.toPx()), CornerRadius(1.5.dp.toPx()))
                bolinha(Offset(m + w * f, cy), m, bola, pl, halo, 9.dp.toPx()) })
    }
}
internal fun DrawScope.bolinha(c: Offset, r: Float, cor: Color, pl: Color, halo: Float, largo: Float) { if (halo > 0f) drawCircle(pl, r + largo * halo, c, alpha = .15f); drawCircle(Color(0x143C0F28), r + 2.dp.toPx(), c + Offset(0f, 1.dp.toPx())); drawCircle(Color(0x2E3C0F28), r + .8.dp.toPx(), c + Offset(0f, .8.dp.toPx())); drawCircle(cor, r, c) }
@Composable internal fun comApoio(apoio: String, valor: String): AnnotatedString { val t2 = Cor.t2; return remember(apoio, valor, t2) { comApoio(apoio, valor, t2) } }
internal fun comApoio(apoio: String, valor: String, t2: Color) = buildAnnotatedString { if (apoio.isNotEmpty()) withStyle(Letra.s.toSpanStyle().copy(color = t2)) { append("$apoio, ") }; append(valor) }

/* ================= escrever valor ================= */

/** O campo grande de valor, com o teclado de números. */
@Composable internal fun CampoValor(estado: TextFieldState, nome: String, modifier: Modifier = Modifier, dica: String = "0,00", focar: Boolean = true, aoTerminar: () -> Unit) {
    val foco = remember { FocusRequester() }; val est = Letra.numero.copy(fontSize = 44.sp, lineHeight = 50.sp, letterSpacing = (-.02).em); if (focar) LaunchedEffect(Unit) { delay(300); runCatching { foco.requestFocus() } }
    BasicTextField(estado, modifier.fillMaxWidth().focusRequester(foco).semantics { contentDescription = nome }, textStyle = est.copy(color = Cor.tx), cursorBrush = SolidColor(Cor.ac), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), onKeyboardAction = { aoTerminar() }, lineLimits = TextFieldLineLimits.SingleLine,
        decorator = { campo -> Box(Modifier.background(Cor.bu, RoundedCornerShape(24.dp)).heightIn(min = 76.dp).padding(horizontal = 18.dp), Alignment.CenterStart) { if (estado.text.isEmpty()) T(dica, estilo = est, cor = Cor.t2, linhas = 1); campo() } })
}
/** Campo com o nome em cima. */
@Composable internal fun CampoComNome(nome: String, estado: TextFieldState, dica: String, modifier: Modifier = Modifier, teclado: KeyboardType = KeyboardType.Text, aoTerminar: (() -> Unit)? = null) = Column(modifier.padding(top = 14.dp)) { S(nome, Modifier.padding(bottom = 4.dp).clearAndSetSemantics { }); Campo(estado, dica, Modifier.semantics { contentDescription = nome }, teclado = teclado, acao = if (aoTerminar != null) ImeAction.Done else ImeAction.Next, aoTerminar = aoTerminar) }
@Composable internal fun Erro(texto: String) { if (texto.isNotEmpty()) S(texto, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, Cor.ac) }
