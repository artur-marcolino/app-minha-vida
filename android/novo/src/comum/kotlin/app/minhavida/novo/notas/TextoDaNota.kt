package app.minhavida.novo.notas

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import app.minhavida.dados.NO_COMPUTADOR
import app.minhavida.novo.agenda.Menuzinho
import app.minhavida.novo.agenda.Itens
import app.minhavida.novo.agenda.Op
import app.minhavida.novo.agenda.rememberMenuzinho
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.*

/* O texto da nota na tela: um campo só, com cada linha no seu recuo e na sua altura, e por cima dele as bolinhas, as caixas, as imagens e as tabelas. As medidas são as do protótipo (notas/area.css), em dp. */

private const val CABECA = '\u2060'; private const val PE = '\u200B'; private const val VAO = '\u2060'

@Immutable internal class Medidas(val pc: Boolean) {
    fun antes(l: Linha, i: Int) = when (l.tipo) { Tipo.H -> if (i == 0) 4f else if (pc) 26f else 20f; Tipo.CX -> 10f; Tipo.OBJ -> 12f; else -> 3f }
    fun depois(l: Linha) = when (l.tipo) { Tipo.H -> 4f; Tipo.CX -> 9f; Tipo.OBJ -> 12f; else -> 3f }
    fun linha(l: Linha) = if (l.tipo == Tipo.H) 27f else 29f
    fun recuo(l: Linha) = l.nivel * 26f + when (l.tipo) { Tipo.LI, Tipo.CIT -> 24f; Tipo.OL -> 28f; Tipo.CX -> 42f; else -> 0f }
}
internal class Tintas(val tx: Color, val t2: Color, val bu: Color)
@Composable internal fun tintasDaNota() = Tintas(Cor.tx, Cor.t2, Cor.bu)
private fun Linha.estilo(t: Tintas): SpanStyle? = when { tipo == Tipo.H -> SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.005).em); tipo == Tipo.CX && ok || tipo == Tipo.CIT -> SpanStyle(t.t2); tipo == Tipo.OBJ -> SpanStyle(Color.Transparent, 1.sp); else -> null }
private fun Estilo.span(t: Tintas) = when (this) { Estilo.NEGRITO -> SpanStyle(fontWeight = FontWeight.SemiBold); Estilo.RISCADO -> SpanStyle(t.t2, textDecoration = TextDecoration.LineThrough); Estilo.ITALICO -> SpanStyle(fontStyle = FontStyle.Italic); Estilo.CODIGO -> SpanStyle(background = t.bu); Estilo.LINK -> SpanStyle(textDecoration = TextDecoration.Underline) }
/** Da linha de base ao meio da letra, em corpos. */ private const val MEIA = .4f
private val ESTREITAS = "ijltfr.,;:!|'()[]/ I".toSet(); private val LARGAS = "mwMWQOGD@%—".toSet()
/** Largura por alto, para saber se a linha cabe sem quebrar. Na dúvida diz que não cabe: só custa um vão desenhado à parte. */
private fun larguraDe(s: String, a: Int, b: Int, corpo: Float): Float { var w = 0f; for (i in a until b) { val c = s[i]; w += if (c in ESTREITAS) .36f else if (c in LARGAS || c.code > 0x2E7F) 1.05f else if (c.isUpperCase()) .74f else .6f }; return w * corpo }

/** O movimento de uma linha: o passo de lado ao formatar, o espaço que abre ou fecha embaixo de um objeto. */
@Stable internal class MexeLinha { var linhas by mutableStateOf(IntRange.EMPTY); val lado = Animatable(0f); val tinta = Animatable(1f); var em by mutableIntStateOf(-1); val folga = Animatable(0f); var luz by mutableStateOf(emptySet<Int>()); val brilho = Animatable(0f)
    suspend fun formata(r: IntRange, de: Float) { linhas = r; lado.snapTo(de); tinta.snapTo(.3f); coroutineScope { launch { lado.animateTo(0f, some()) }; launch { tinta.animateTo(1f, some()) } }; linhas = IntRange.EMPTY }
    /** px a mais (ou a menos, num objeto que nasce) depois da linha, indo a zero. */
    suspend fun abre(linha: Int, px: Float, ms: Int = 240) { em = linha; folga.snapTo(px); folga.animateTo(0f, tween(ms, easing = Curva.fo)); em = -1 }
    suspend fun acende(l: Set<Int>, ms: Int = 1600, espera: Int = ms * 4 / 10) { luz = l; brilho.snapTo(1f); brilho.animateTo(0f, tween(ms - espera, espera, Curva.sai)); luz = emptySet() } }

/**
 * Põe no texto que o campo desenha as marcas e os estilos de cada linha. Linhas curtas e iguais seguidas ficam num parágrafo só; em nota longa, as compridas também, com 33 de altura em vez de 29 mais o vão.
 * No computador um parágrafo nunca fica mais baixo que a letra padrão do campo: lá ela é 1, e cada parágrafo diz a sua. Isso engorda a linha um tanto fixo (sobra), que se mede uma vez e se desconta.
 */
internal fun TextFieldBuffer.desenha(c: Corpo, m: Medidas, d: Density, larg: Float, t: Tintas, altura: (Linha) -> Float, mexe: MexeLinha, sobra: FloatArray, longa: Boolean = false): Traco = with(d) {
    val n = c.linhas.size; val pe = 17.sp.toPx(); val curta = BooleanArray(n) { i -> val l = c.linhas[i]; l.tipo == Tipo.OBJ || longa && l.tipo != Tipo.H && l.tipo != Tipo.CX || larguraDe(c.texto, c.ini(i), c.fim(i), if (l.tipo == Tipo.H) 20.sp.toPx() else pe) < larg - m.recuo(l).dp.toPx() }; val mex = mexe.linhas; if (NO_COMPUTADOR) for (i in 0 until n) if (c.linhas[i].tipo == Tipo.H) curta[i] = false
    val junta = BooleanArray(n) { i -> i < n - 1 && curta[i] && curta[i + 1] && i != mexe.em && i !in mex && i + 1 !in mex && c.linhas[i].let { a -> val b = c.linhas[i + 1]; a.tipo == b.tipo && a.nivel == b.nivel && a.tipo != Tipo.OBJ && a.tipo != Tipo.H } }
    val vao = FloatArray(n) { i -> if (i == n - 1 || junta[i]) 0f else (if (curta[i]) 0f else m.depois(c.linhas[i]).dp.toPx()) + (if (curta[i + 1]) 0f else m.antes(c.linhas[i + 1], i + 1).dp.toPx()) + (if (mexe.em == i && c.linhas[i].tipo != Tipo.OBJ) mexe.folga.value.coerceAtLeast(0f) else 0f) }
    val vazioNoFim = (n == 1 || !junta[n - 2]) && c.ini(n - 1) == c.fim(n - 1); if (vazioNoFim) append(PE.toString())
    for (i in n - 2 downTo 0) if (!junta[i]) replace(c.fim(i), c.fim(i) + 1, if (vao[i] >= 1f) "$PE$VAO$CABECA" else "$PE$CABECA")
    val saida = IntArray(n); val vaos = HashSet<Int>(); var p = 0; var g = 0; var gi = 0
    for (i in 0 until n) { val solta = i > 0 && !junta[i - 1]; if (solta) { g = p; gi = i; p++ }; saida[i] = p; p += c.fim(i) - c.ini(i); if (junta[i]) { p++; continue }; if (i < n - 1 || vazioNoFim) p++
        val l = c.linhas[i]; val a = m.antes(l, i).dp.toPx(); val z = m.depois(l).dp.toPx(); val h = m.linha(l).sp.toPx(); val lado = if (i in mex) mexe.lado.value.dp.toPx() else 0f; val rec = (m.recuo(l).dp.toPx() + lado).coerceAtLeast(0f).toSp()
        val alto = if (l.tipo == Tipo.OBJ) (a + altura(l) + z + if (mexe.em == i) mexe.folga.value else 0f).coerceAtLeast(1f) else if (longa && l.tipo != Tipo.H && l.tipo != Tipo.CX) 33.sp.toPx() else if (curta[i]) a + h + z else h
        val meio = if (curta[i] && l.tipo == Tipo.H) LineHeightStyle.Alignment(((a + h * .06f) / (a + z + h * .12f)).coerceIn(0f, 1f)) else LineHeightStyle.Alignment.Center
        if (p > g) { if (NO_COMPUTADOR) addStyle(SpanStyle(fontSize = 17.sp), g, p); addStyle(ParagraphStyle(textIndent = TextIndent(rec, rec), lineHeight = (alto - sobra[if (l.tipo == Tipo.H) 1 else 0]).coerceAtLeast(1f).toSp(), lineHeightStyle = LineHeightStyle(meio, LineHeightStyle.Trim.None)), g, p) }
        if (vao[i] >= 1f) { vaos += p; addStyle(ParagraphStyle(lineHeight = vao[i].toSp(), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)), p, p + 1); addStyle(SpanStyle(fontSize = 1.sp), p, p + 1); p++ } }
    for (i in 0 until n) { val a = saida[i]; val z = a + c.fim(i) - c.ini(i); if (z <= a) continue; c.linhas[i].estilo(t)?.let { addStyle(it, a, z) }; if (i in mex) addStyle(SpanStyle(t.tx.copy(alpha = mexe.tinta.value)), a, z); if (c.linhas[i].tipo != Tipo.OBJ) for (r in enderecosEm(c.linha(i))) addStyle(Estilo.LINK.span(t), a + r.first, a + r.last + 1) }
    for (k in c.marcas) { var i = c.linhaDe(k.ini); while (i < n && c.ini(i) < k.fim) { val a = maxOf(k.ini, c.ini(i)); val z = minOf(k.fim, c.fim(i)); if (z > a && c.linhas[i].tipo != Tipo.OBJ) addStyle(k.estilo.span(t), saida[i] + a - c.ini(i), saida[i] + z - c.ini(i)); i++ } }
    Traco(c, saida, vaos)
}
private val EM_TUDO = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
/** Quanto a linha engorda com a letra padrão em 1: texto e título. No celular, zero. */
@Composable private fun sobraDaLinha(): FloatArray { if (!NO_COMPUTADOR) return remember { FloatArray(2) }; val m = rememberTextMeasurer(0); val d = LocalDensity.current; return remember(m, d) { val f = { fs: Int -> m.measure(buildAnnotatedString { append("Ag"); addStyle(SpanStyle(fontSize = fs.sp), 0, 2); addStyle(ParagraphStyle(lineHeight = 60.sp, lineHeightStyle = EM_TUDO), 0, 2) }, LETRA_NOTA.copy(fontSize = 1.sp)).size.height - with(d) { 60.sp.toPx() } }; floatArrayOf(f(17), f(20)) } }
internal val LETRA_NOTA get() = Letra.texto.copy(lineHeight = 35.sp)

/**
 * O texto da nota, para escrever direto nele. objeto: desenha imagem, tabela ou conflito (a linha i). rola: leva a tela até esta faixa (topo e fundo, no texto).
 * aoTocarLink: devolve o que o menu do link oferece.
 */
@Composable internal fun TextoDaNota(e: Escrita, pc: Boolean, modifier: Modifier = Modifier, foco: FocusRequester = remember { FocusRequester() }, inter: MutableInteractionSource = remember { MutableInteractionSource() }, mexe: MexeLinha = remember { MexeLinha() }, vazia: Boolean = e.corpo.texto.isEmpty() && e.corpo.linhas[0].tipo == Tipo.P, travada: Boolean = false, aoMostrar: (Rect) -> Unit = {}, aoLink: (Marca?, String) -> List<Op?> = { _, _ -> emptyList() }, aoColarImagem: ((ByteArray) -> Unit)? = null, teclas: (KeyEvent) -> Boolean = { false }, objeto: @Composable (Int, Linha) -> Unit) {
    val m = remember(pc) { Medidas(pc) }; val d = LocalDensity.current; val t = tintasDaNota(); val focado by inter.collectIsFocusedAsState(); var larg by remember { mutableIntStateOf(0) }; val alturas = remember { HashMap<String, Int>() }; var versao by remember { mutableIntStateOf(0) }; val sobra = sobraDaLinha(); val vibra = vibrador(); val menu = rememberMenuzinho(); var noLink by remember { mutableStateOf<Pair<Marca?, String>?>(null) }
    val saida = remember(e, m, d, t.tx, mexe) { OutputTransformation { val c = e.corpo; versao; if (larg > 0 && c.texto.contentEquals(asCharSequence())) e.traco = desenha(c, m, d, larg.toFloat(), t, { l -> (alturas[l.cru] ?: 0).toFloat() }, mexe, sobra, e.longa) } }
    var janela by remember { mutableStateOf(0..79) }; var lugar by remember { mutableStateOf<LayoutCoordinates?>(null) }; val letras = rememberTextMeasurer(64)
    // o cursor é desenhado aqui: o do campo teria a altura da linha inteira, vão incluído
    var aceso by remember { mutableStateOf(true) }; val sel = e.campo.selection; LaunchedEffect(focado, sel, e.campo.text) { aceso = true; if (focado) while (true) { delay(530); aceso = !aceso } }
    fun doCursor(): Rect? { val r = e.layout() ?: return null; val k = e.traco?.takeIf { it.corpo === e.corpo } ?: return null; val o = k.saidaDe(e.sel.end.coerceIn(0, e.corpo.texto.length)).coerceAtMost(r.layoutInput.text.length); val l = r.getLineForOffset(o); val x = r.getHorizontalPosition(o, true); val b = r.getLineBaseline(l); val f = with(d) { (if (e.tipo == Tipo.H) 20.sp else 17.sp).toPx() }; return Rect(x, b - f * 1.02f, x + with(d) { 2.dp.toPx() }, b + f * .32f) }
    val mostra = rememberUpdatedState(aoMostrar); LaunchedEffect(e) { snapshotFlow { Triple(e.campo.selection, e.campo.text, e.layout()) }.collect { if (focado) doCursor()?.let { mostra.value(it) } } }; LaunchedEffect(focado) { if (focado) { doCursor()?.let { mostra.value(it) }; delay(320); doCursor()?.let { mostra.value(it) } } }
    val linhas = e.corpo.linhas; val prancheta = pranchetaDaNota(e, aoColarImagem); val numeros = remember(e.corpo) { e.corpo.numeros() }; val primeiraAlta = with(d) { larg > 0 && linhas[0].tipo != Tipo.OBJ && larguraDe(e.corpo.texto, 0, e.corpo.fim(0), (if (linhas[0].tipo == Tipo.H) 20.sp else 17.sp).toPx()) >= larg - m.recuo(linhas[0]).dp.toPx() }
    val ac = Cor.ac; val t2 = t.t2; val sf = Cor.bu; val aspas = remember { Letra.h.copy(fontSize = 28.sp, lineHeight = 36.sp) }
    Layout({
        CompositionLocalProvider(LocalClipboard provides prancheta.first) { BasicTextField(e.campo, Modifier.layoutId("campo").then(prancheta.second).focusRequester(foco).semantics { contentDescription = "Texto da nota" }.toques(e, { ma, u, r -> noLink = ma to u; val o = lugar?.positionOnScreen() ?: Offset.Zero; menu.abre(r.translate(o)) }).onPreviewKeyEvent { x -> teclas(x) || teclasDoTexto(e, x) }, readOnly = travada, inputTransformation = e.entra, textStyle = if (NO_COMPUTADOR) LETRA_NOTA.copy(color = t.tx, fontSize = 1.sp) else LETRA_NOTA.copy(color = t.tx),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), interactionSource = inter, cursorBrush = SolidColor(Color.Transparent), onTextLayout = { e.layout = it }, outputTransformation = saida) }
        if (vazia) T("Escreva aqui", Modifier.layoutId("vazio").clearAndSetSemantics { }.graphicsLayer { alpha = .75f }, LETRA_NOTA, t2)
        for (i in linhas.indices) { val l = linhas[i]; if (l.tipo == Tipo.OBJ) key("o", l.cru, linhas.take(i).count { it.cru == l.cru }) { Box(Modifier.layoutId(i)) { objeto(i, l) } } else if (l.tipo == Tipo.CX && i in janela) key("c", i) { val txt = e.corpo.linha(i)
            Box(Modifier.layoutId(i).semantics { toggleableState = if (l.ok) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off; contentDescription = if (txt.isBlank()) "Caixa de marcar" else txt }.toque(papel = Role.Checkbox, escala = .94f) { vibra(Vibra.LEVE); e.marcaCaixa(i) }.size(48.dp), Alignment.Center) { Marca(l.ok, tamanho = 24.dp) } } }
    }, modifier.onGloballyPositioned { x -> lugar = x; val r = e.layout(); val k = e.traco; if (r != null && k != null && k.corpo.linhas.size > 60) { val b = x.boundsInWindow(); val y = x.positionInWindow().y; val a = k.linhaEm(r, b.top - y); val z = k.linhaEm(r, b.bottom - y); val j = (a / 20 * 20 - 20)..(z / 20 * 20 + 40); if (j != janela) janela = j } else if (janela.last < 79) janela = 0..79 }
        .drawWithCache { val bola = 3.dp.toPx(); onDrawWithContent { val r = e.layout(); val k = e.traco; val c = e.corpo; if (r != null && k != null && k.corpo === c) {
            for (z in mexe.luz) if (z in c.linhas.indices) drawRoundRect(sf, Offset(-10.dp.toPx(), k.topo(r, z) + topoDoTexto(primeiraAlta, m, linhas)), Size(size.width + 20.dp.toPx(), k.fundo(r, z) - k.topo(r, z)), CornerRadius(14.dp.toPx()), alpha = mexe.brilho.value)
            for (i in max(0, janela.first)..min(c.linhas.size - 1, janela.last)) { val l = c.linhas[i]; if (l.tipo != Tipo.LI && l.tipo != Tipo.OL && l.tipo != Tipo.CIT) continue; val v = r.getLineForOffset(k.inicio(i)); val y = r.getLineBaseline(v) - MEIA * 17.sp.toPx() + topoDoTexto(primeiraAlta, m, linhas); val x = l.nivel * 26.dp.toPx()
                when (l.tipo) { Tipo.LI -> drawCircle(t2, bola, Offset(x + 7.dp.toPx(), y + .5f.dp.toPx())); Tipo.OL -> { val q = letras.measure("${numeros.getOrElse(i) { 1 }}.", Letra.texto.coluna().copy(color = t2), maxLines = 1); drawText(q, topLeft = Offset(x + 2.dp.toPx(), y - q.size.height / 2)) }; else -> { val q = letras.measure("“", aspas.copy(color = t2)); drawText(q, topLeft = Offset(x + 4.dp.toPx(), y - 15.5f.dp.toPx())) } } } }
            drawContent(); if (focado && aceso && !travada && e.campo.selection.collapsed) doCursor()?.translate(0f, topoDoTexto(primeiraAlta, m, linhas))?.let { drawRoundRect(ac, it.topLeft, it.size, CornerRadius(it.width / 2)) } } }) { med, k ->
        val l = k.maxWidth; if (larg != l) larg = l; val solto = Constraints(0, l); val sobre = ArrayList<Pair<Int, Placeable>>(); var v: Placeable? = null
        for (x in med) when (val id = x.layoutId) { "campo" -> {}; "vazio" -> v = x.measure(solto); is Int -> { val q = x.measure(solto); sobre += id to q; val li = linhas.getOrNull(id); if (li?.tipo == Tipo.OBJ && alturas[li.cru] != q.height) { alturas[li.cru] = q.height; versao++ } } }
        val y0 = topoDoTexto(primeiraAlta, m, linhas).roundToInt(); val p = med.first { it.layoutId == "campo" }.measure(Constraints.fixedWidth(l))
        layout(l, max(k.minHeight, y0 + p.height)) { p.place(0, y0); v?.place(0, y0); val r = e.layout(); val q = e.traco; if (r != null && q != null && q.corpo === e.corpo) for ((i, o) in sobre) { if (i >= q.corpo.linhas.size) continue; val li = linhas[i]; val a = q.inicio(i); val z = r.getLineForOffset(a.coerceAtMost(r.layoutInput.text.length)); if (li.tipo == Tipo.OBJ) o.place(0, y0 + (r.getLineTop(z) + 12.dp.toPx()).roundToInt()) else o.place((li.nivel * 26.dp.toPx() - 12.dp.toPx()).roundToInt(), y0 + (r.getLineBaseline(z) - MEIA * 17.sp.toPx() - o.height / 2f).roundToInt()) } }
    }
    noLink?.let { (ma, u) -> menu.Itens(aoLink(ma, u), "Link") }
}
private fun Density.topoDoTexto(alta: Boolean, m: Medidas, l: List<Linha>) = if (alta) m.antes(l[0], 0).dp.toPx() else 0f

/** Observa os toques sem tomá-los do campo: diz onde foi e abre o menu do link tocado. */
private fun Modifier.toques(e: Escrita, aoLink: (Marca?, String, Rect) -> Unit): Modifier = pointerInput(e) { var antes = 0L; var onde = Offset.Zero; var andou = false; awaitPointerEventScope { while (true) { val x = awaitPointerEvent(PointerEventPass.Initial); val c = x.changes.first()
    // dedo que passa depressa, várias vezes no mesmo ponto, está rolando. O campo contaria dois toques, marcaria texto e abriria o teclado: este toque não é dele (a rolagem aceita mesmo assim)
    if (c.changedToDownIgnoreConsumed() && andou && c.type == PointerType.Touch && c.uptimeMillis - antes < 500) { andou = false; antes = c.uptimeMillis; onde = c.position; e.vezes = 0; c.consume() }
    else if (c.changedToDownIgnoreConsumed()) { andou = false; e.vezes = if (c.uptimeMillis - antes < 320 && (c.position - onde).getDistance() < 24 * density) e.vezes + 1 else 1; antes = c.uptimeMillis; onde = c.position; e.toque = c.position }
    else if (c.changedToUpIgnoreConsumed()) { e.toque = c.position; if (e.vezes == 1 && !x.buttons.isSecondaryPressed && c.uptimeMillis - antes < 350 && (c.position - onde).getDistance() < viewConfiguration.touchSlop) linkEm(e, c.position)?.let { (m, u, r) -> c.consume(); aoLink(m, u, r) } }
    if (c.pressed && !andou && (c.position - onde).getDistance() > viewConfiguration.touchSlop) andou = true } } }
private fun linkEm(e: Escrita, p: Offset): Triple<Marca?, String, Rect>? { val r = e.layout() ?: return null; val k = e.traco ?: return null; val c = e.corpo; if (k.corpo !== c) return null; val i = k.linhaEm(r, p.y); if (c.linhas[i].tipo == Tipo.OBJ || p.y > k.fundo(r, i)) return null; val o = r.getOffsetForPosition(p)
    fun perto(a: Int, z: Int): Rect? { for (q in listOf(o, o - 1)) if (q in k.saidaDe(a) until k.saidaDe(a) + (z - a)) { val b = r.getBoundingBox(q); if (b.inflate(6f).contains(p)) return b }; return null }
    for (m in c.marcas) if (m.estilo == Estilo.LINK && m.ini < c.fim(i) && m.fim > c.ini(i)) perto(maxOf(m.ini, c.ini(i)), minOf(m.fim, c.fim(i)))?.let { return Triple(m, m.url, it) }
    for (x in enderecosEm(c.linha(i))) perto(c.ini(i) + x.first, c.ini(i) + x.last + 1)?.let { return Triple(null, c.linha(i).substring(x), it) }; return null }

/** Teclas que valem em qualquer lugar do texto. As de formatar ficam com quem chama. */
private fun teclasDoTexto(e: Escrita, x: KeyEvent): Boolean { if (x.type != KeyEventType.KeyDown) return false; e.toque = null; val c = x.isCtrlPressed || x.isMetaPressed; val s = x.isShiftPressed
    if (c && !x.isAltPressed) return when (x.key) { Key.Z -> { if (s) e.refaz() else e.desfaz(); true }; Key.Y -> { e.refaz(); true }; Key.B -> { e.negrito(); true }; Key.I -> { e.estilo(Estilo.ITALICO); true }; else -> false }
    if (c || x.isAltPressed) return false
    return when (x.key) { Key.DirectionUp -> e.tecla(-1, 0, s); Key.DirectionDown -> e.tecla(1, 0, s); Key.MoveHome -> e.tecla(0, -1, s); Key.MoveEnd -> e.tecla(0, 1, s); Key.PageUp -> e.tecla(-12, 0, s); Key.PageDown -> e.tecla(12, 0, s); Key.Tab -> e.recua(if (s) -1 else 1); Key.Backspace -> e.apagaNoComeco(); else -> false } }

/* ---------- a mesma linha, só para ler (proposta e conflito) ---------- */
/** Uma linha da nota fora do campo, no mesmo lugar e tamanho em que o campo a desenha. */
@Composable internal fun LinhaLida(c: Corpo, i: Int, pc: Boolean, modifier: Modifier = Modifier, numero: Int = c.numeros()[i], riscada: Boolean = false, primeira: Boolean = i == 0, apertada: Boolean = false, objeto: @Composable (Linha) -> Unit = {}) { val l = c.linhas[i]; val m = remember(pc) { Medidas(pc) }; val t = tintasDaNota(); val a = m.antes(l, if (primeira) 0 else 1).dp; val z = m.depois(l).dp; val x = l.nivel * 26 - if (apertada && l.tipo == Tipo.CX) 9 else 0
    if (l.tipo == Tipo.OBJ) { Box(modifier.fillMaxWidth().padding(vertical = 12.dp).graphicsLayer { alpha = if (riscada) .45f else 1f }) { objeto(l) }; return }
    val texto = remember(c, i, t.tx, riscada) { buildAnnotatedString { append(c.linha(i)); l.estilo(t)?.let { addStyle(it, 0, length) }; for (k in c.marcas) { val p = maxOf(k.ini, c.ini(i)) - c.ini(i); val q = minOf(k.fim, c.fim(i)) - c.ini(i); if (q > p) addStyle(k.estilo.span(t), p, q) }; if (riscada) addStyle(SpanStyle(t.t2, textDecoration = TextDecoration.LineThrough), 0, length) } }
    Box(modifier.fillMaxWidth()) { val meio = with(LocalDensity.current) { a + (m.linha(l).sp.toDp()) / 2 }
        when (l.tipo) { Tipo.LI -> Spacer(Modifier.offset((x + 4).dp, meio - 2.5.dp).size(6.dp).drawWithCache { onDrawBehind { drawCircle(t.t2) } }); Tipo.OL -> T("$numero.", Modifier.offset((x + 2).dp, meio - 13.dp), Letra.texto.coluna(), t.t2, 1); Tipo.CIT -> T("“", Modifier.offset((x + 4).dp, meio - 15.5.dp), Letra.h.copy(fontSize = 28.sp, lineHeight = 36.sp), t.t2, 1); Tipo.CX -> Box(Modifier.offset((x - 12).dp, meio - 24.dp).size(48.dp).semantics { contentDescription = if (l.ok) "marcada" else "por marcar" }, Alignment.Center) { Marca(l.ok, tamanho = 24.dp) }; else -> {} }
        androidx.compose.foundation.text.BasicText(texto, Modifier.padding(start = (m.recuo(l) - if (apertada && l.tipo == Tipo.CX) 18f else 0f).dp, top = a, bottom = z), LETRA_NOTA.copy(color = t.tx, lineHeight = m.linha(l).sp)) }
}
