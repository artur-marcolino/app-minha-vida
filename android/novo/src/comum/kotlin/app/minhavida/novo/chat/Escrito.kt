package app.minhavida.novo.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import app.minhavida.dados.NO_COMPUTADOR

/* O texto formatado de uma resposta. Quem interpreta é o núcleo (NotasMarkdown.kt); aqui ele vira letra pronta uma vez só, fora da linha da tela. */

/** Um texto de uma linha de leitura só. de: onde ele começa no texto corrido da fala inteira, para a chegada palavra por palavra. */
internal class Rico(val a: AnnotatedString, val de: Int, val codigos: List<IntRange>)
internal sealed interface Pedaco
internal class PTexto(val r: Rico) : Pedaco
internal class PTitulo(val r: Rico, val nivel: Int) : Pedaco
/** marca: vazia = ponto. caixa: nula = não é de marcar. */
internal class PItem(val marca: String, val caixa: Boolean?, val nivel: Int, val r: Rico) : Pedaco
internal class PCodigo(val lingua: String, val texto: String, val de: Int) : Pedaco
internal class PTabela(val cabeca: List<Rico>, val linhas: List<List<Rico>>, val numero: List<Boolean>, val de: Int) : Pedaco
internal class PCitacao(val dentro: List<Pedaco>, val de: Int) : Pedaco
internal class PRisco(val de: Int) : Pedaco
internal class Escrito(val pedacos: List<Pedaco>, val corrido: String)

internal object Escritos {
    private const val MAX = 900
    private val feitos = object : LinkedHashMap<String, Escrito>(256, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Escrito>) = size > MAX }
    fun de(t: String): Escrito { synchronized(feitos) { feitos[t] }?.let { return it }; return fazer(t).also { synchronized(feitos) { feitos[t] = it } } }

    private val NUMERO = Regex("^[-+≈<>~]?\\s*(?:R\\$|US\\$|€)?\\s*[\\d.,]+\\s*(?:%|[a-zA-Zç]{1,4})?$")
    private val LINK = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))
    private fun fazer(t: String): Escrito {
        val corrido = StringBuilder()
        fun rico(l: List<Trecho>, forte: Boolean = false): Rico {
            val de = corrido.length; val cod = ArrayList<IntRange>()
            val a = buildAnnotatedString { for (x in l) {
                val s = SpanStyle(fontWeight = if (x.negrito || forte) FontWeight.SemiBold else null, fontStyle = if (x.italico) FontStyle.Italic else null, textDecoration = if (x.riscado) TextDecoration.LineThrough else null)
                val i = length; val u = x.link; if (u == null) withStyle(s) { append(x.texto) } else withLink(LinkAnnotation.Url(u, LINK)) { withStyle(s) { append(x.texto) } }
                if (x.codigo && length > i) cod += i until length
            } }
            corrido.append(a.text).append('\n'); return Rico(a, de, cod)
        }
        fun blocos(l: List<Bloco>, nivel: Int = 0): List<Pedaco> = l.flatMap { b -> when (b) {
            is Paragrafo -> listOf(PTexto(rico(b.texto)))
            is Titulo -> listOf(PTitulo(rico(b.texto), b.nivel))
            is Codigo -> listOf(PCodigo(b.lingua, b.texto, corrido.length)).also { corrido.append("código\n") }
            is Citacao -> { val de = corrido.length; listOf(PCitacao(blocos(b.blocos), de)) }
            is Tabela -> { val de = corrido.length; val c = b.cabeca.map { rico(it) }; val ls = b.linhas.map { f -> f.map { rico(it) } }
                listOf(PTabela(c, ls, c.indices.map { x -> b.alinhar.getOrNull(x) == Alinhar.DIREITA || ls.isNotEmpty() && ls.all { f -> f.getOrNull(x)?.a?.text?.trim().orEmpty().let { it.isEmpty() || NUMERO.matches(it) } } && ls.any { f -> !f.getOrNull(x)?.a?.text.isNullOrBlank() } }, de)) }
            is Lista -> itens(b, nivel, ::rico)
            is Divisoria -> listOf(PRisco(corrido.length)).also { corrido.append("\n") }
        } }
        val p = blocos(lerMarkdown(t)); return Escrito(p, corrido.toString().trimEnd('\n'))
    }
    private fun itens(l: Lista, nivel: Int, rico: (List<Trecho>) -> Rico): List<Pedaco> = l.itens.flatMapIndexed { n, i -> listOf(PItem(if (l.numerada) "${l.inicio + n}." else "", i.caixa, nivel, rico(i.texto))) + i.filhas.flatMap { itens(it, nivel + 1, rico) } }
}

/** Uma fala da Rami. chega: por onde vai a chegada das palavras; nulo quando a fala já está inteira. */
@Composable internal fun TextoFormatado(texto: String, modifier: Modifier = Modifier, chega: Chegada.De? = null, cor: Color = Color.Unspecified, estilo: TextStyle = Letra.texto) {
    val e = remember(texto) { Escritos.de(texto) }
    CompositionLocalProvider(LocalTinta provides (if (cor == Color.Unspecified) LocalTinta.current else cor)) { Pedacos(e.pedacos, chega, estilo, modifier) }
}
@Composable private fun Pedacos(l: List<Pedaco>, chega: Chegada.De?, estilo: TextStyle, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth()) { l.forEachIndexed { n, p -> UmPedaco(p, l.getOrNull(n - 1), chega, estilo) } }
/** Um parágrafo, título, item, tabela... antes: o que vem logo acima, que decide o respiro. */
@Composable internal fun UmPedaco(p: Pedaco, antes: Pedaco?, chega: Chegada.De? = null, estilo: TextStyle = Letra.texto) { val prim = antes == null
    when (p) {
        is PTexto -> Escreve(p.r, estilo, chega, Modifier.padding(top = if (prim) 0.dp else 14.dp))
        is PTitulo -> Escreve(p.r, if (p.nivel <= 2) Letra.t1 else Letra.forte, chega, Modifier.padding(top = if (prim) 0.dp else 22.dp, bottom = 6.dp).semantics { heading() })
        is PItem -> Item(p, estilo, chega, if (prim) 0.dp else if (antes is PItem) 8.dp else 14.dp)
        is PCodigo -> BlocoDeCodigo(p, Modifier.padding(top = if (prim) 0.dp else 14.dp).chegaInteiro(chega, p.de))
        is PCitacao -> { val tr = Cor.tr; Box(Modifier.padding(top = if (prim) 0.dp else 14.dp).chegaInteiro(chega, p.de).drawBehind { drawRoundRect(tr, size = Size(3.dp.toPx(), size.height), cornerRadius = CornerRadius(2.dp.toPx())) }.padding(start = 16.dp)) { Pedacos(p.dentro, null, estilo) } }
        is PTabela -> LocalTabela.current?.invoke(p, Modifier.padding(top = if (prim) 0.dp else 14.dp, bottom = 4.dp).chegaInteiro(chega, p.de)) ?: TabelaDaFala(p, estilo, Modifier.padding(top = if (prim) 0.dp else 14.dp, bottom = 2.dp).chegaInteiro(chega, p.de))
        is PRisco -> { val ln = Cor.ln; Spacer(Modifier.fillMaxWidth().padding(top = if (prim) 8.dp else 20.dp, bottom = 8.dp).height(1.dp).chegaInteiro(chega, p.de).background(ln)) }
    }
}
@Composable private fun Item(p: PItem, estilo: TextStyle, chega: Chegada.De?, cima: Dp) {
    val pl = Cor.pl; val t2 = Cor.t2; val bg = Cor.bg
    Row(Modifier.fillMaxWidth().padding(start = 20.dp * p.nivel, top = cima).then(if (p.caixa != null) Modifier.semantics(mergeDescendants = true) { stateDescription = if (p.caixa) "feito" else "a fazer" } else Modifier)) {
        if (p.caixa != null) Spacer(Modifier.padding(top = 3.dp, end = 10.dp).size(20.dp).chegaInteiro(chega, p.r.de).drawBehind { if (p.caixa) { drawCircle(pl); val u = size.width / 20; drawLine(bg, Offset(6 * u, 10.4f * u), Offset(9 * u, 13.2f * u), 1.8f * u); drawLine(bg, Offset(9 * u, 13.2f * u), Offset(14.2f * u, 7.2f * u), 1.8f * u) } else drawCircle(t2, size.width / 2 - .9.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.75.dp.toPx())) })
        else if (p.marca.isEmpty()) Spacer(Modifier.width(22.dp).height(26.dp).chegaInteiro(chega, p.r.de).drawBehind { drawCircle(pl, 3.dp.toPx(), Offset(7.dp.toPx(), 13.dp.toPx() * fontScale)) })
        else T(p.marca, Modifier.widthIn(min = 26.dp).padding(end = 6.dp).chegaInteiro(chega, p.r.de), estilo.coluna(), pl, 1)
        Escreve(p.r, estilo, chega, Modifier.weight(1f), if (p.caixa == true) t2 else Color.Unspecified)
    }
}
private class Guarda { var l: TextLayoutResult? = null }
/** Um parágrafo. O texto inteiro já está medido; o que ainda não chegou fica coberto pela cor do fundo, então cada palavra que entra só redesenha. */
@Composable private fun Escreve(r: Rico, estilo: TextStyle, chega: Chegada.De?, modifier: Modifier = Modifier, cor: Color = Color.Unspecified) {
    val c = if (cor == Color.Unspecified) LocalTinta.current else cor; val bu = Cor.bu; val bg = Cor.bg; val g = remember { Guarda() }
    val desenha = if (r.codigos.isEmpty() && chega == null) Modifier else Modifier.drawWithContent {
        val l = g.l
        if (l != null) for (x in r.codigos) fundoDeCodigo(l, x, bu)
        drawContent()
        if (l != null && chega != null) with(chega) { cobre(l, r.de, r.a.length, bg) }
    }
    BasicText(r.a, modifier.then(desenha), estilo.copy(color = c), onTextLayout = { g.l = it })
}
private fun androidx.compose.ui.graphics.drawscope.DrawScope.fundoDeCodigo(l: TextLayoutResult, x: IntRange, cor: Color) {
    if (x.last >= l.layoutInput.text.length) return
    val a = l.getLineForOffset(x.first); val b = l.getLineForOffset(x.last); val m = 3.dp.toPx(); val v = 2.dp.toPx()
    for (n in a..b) { val e = if (n == a) l.getHorizontalPosition(x.first, true) else l.getLineLeft(n); val d = if (n == b) l.getBoundingBox(x.last).right else l.getLineRight(n); drawRoundRect(cor, Offset(e - m, l.getLineTop(n) + v), Size(d - e + 2 * m, l.getLineBottom(n) - l.getLineTop(n) - 2 * v), CornerRadius(6.dp.toPx())) }
}
/** Código e comando que ele pediu para ver: é conteúdo, não interface, e sem letra de largura igual as colunas se perdem. */
@Composable private fun BlocoDeCodigo(p: PCodigo, modifier: Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current; var copiou by remember { mutableStateOf(false) }; LaunchedEffect(copiou) { if (copiou) { kotlinx.coroutines.delay(1400); copiou = false } }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cor.bu)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) { S(p.lingua, Modifier.weight(1f), linhas = 1); Box(Modifier.toque("Copiar o código") { copiar(ctx, p.texto); copiou = true }.size(48.dp), Alignment.Center) { IcTroca(if (copiou) Icone.check else Icone.copy, 20.dp, Cor.t2) } }
        Box(Modifier.fillMaxWidth().naoPuxaMenu().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { BasicText(p.texto.ifEmpty { " " }, style = Letra.s.copy(color = Cor.tx, fontFamily = FontFamily.Monospace, fontSize = 13.5.sp, lineHeight = 20.sp), softWrap = false) }
    }
}
/** No celular, a tabela que não cabe: cada linha é um bloco. A primeira coluna é o título, a coluna curta fica à direita dele e as outras descem com o nome em cima. */
@Composable internal fun TabelaEmBlocos(p: PTabela, ls: List<List<String>>, estilo: TextStyle) { val curta = colunaCurta(ls, p.cabeca.size); val ln = Cor.ln; val tx = LocalTinta.current; val titulo = estilo.copy(fontWeight = FontWeight.SemiBold)
    Column(Modifier.fillMaxWidth().drawBehind { drawLine(ln, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.SpaceBetween) { S(p.cabeca[0].a.text, Modifier.weight(1f)); if (curta > 0) S(p.cabeca[curta].a.text, Modifier.padding(start = 14.dp)) }
        for (l in p.linhas) Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }.drawBehind { drawLine(ln, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }.padding(vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth()) { BasicText(l.getOrNull(0)?.a ?: AnnotatedString(""), Modifier.weight(1f).alignByBaseline(), titulo.copy(color = tx)); if (curta > 0) BasicText(l.getOrNull(curta)?.a ?: AnnotatedString(""), Modifier.padding(start = 14.dp).alignByBaseline(), titulo.coluna().copy(color = tx)) }
            for (j in 1 until p.cabeca.size) { val x = l.getOrNull(j)?.a ?: continue; if (j != curta && x.text.isNotBlank()) { S(p.cabeca[j].a.text, Modifier.padding(top = 8.dp)); BasicText(x, style = estilo.copy(color = tx, fontSize = 17.sp, lineHeight = 23.sp)) } }
        } } }
/** A Mesa do computador desenha a tabela do jeito dela (mesa/PecasNoPc.kt). */
internal val LocalTabela = staticCompositionLocalOf<(@Composable (PTabela, Modifier) -> Unit)?> { null }
/** Como no protótipo: linhas de 40, sem grade; número à direita. O que não cabe rola de lado. */
@Composable internal fun TabelaDaFala(p: PTabela, estilo: TextStyle, modifier: Modifier) {
    val n = p.cabeca.size; val t2 = Cor.t2; val ln = Cor.ln; val tx = LocalTinta.current; val filas = p.linhas.size + 1; val letra = LocalDensity.current.fontScale * estilo.fontSize.value / 17f
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (!NO_COMPUTADOR) { val ls = remember(p) { p.linhas.map { l -> l.map { it.a.text } } }; if (n > 1 && !remember(p, maxWidth, letra) { tabelaCabe(p.cabeca.map { it.a.text }, ls, maxWidth.value / letra) }) return@BoxWithConstraints TabelaEmBlocos(p, ls, estilo) }
        val livre = constraints.maxWidth; val rola = rememberScrollState()
        Layout({
            for (y in 0 until filas) for (x in 0 until n) { val r = if (y == 0) p.cabeca[x] else p.linhas[y - 1].getOrNull(x); val dir = p.numero[x]
                BasicText(r?.a ?: AnnotatedString(""), Modifier.padding(start = if (x == 0) 0.dp else 16.dp, top = if (y == 0) 4.dp else 7.dp, bottom = 7.dp), (if (y == 0) Letra.s else if (x == 0) estilo.copy(fontWeight = FontWeight.SemiBold) else estilo).coluna().copy(color = if (y == 0) t2 else tx, textAlign = if (dir) TextAlign.End else TextAlign.Start)) }
        }, Modifier.then(if (rola.maxValue > 0) Modifier.naoPuxaMenu() else Modifier).horizontalScroll(rola).drawBehind { drawLine(ln, Offset(0f, size.height), Offset(size.width, size.height), 1f) }) { m, _ ->
            val teto = 210.dp.roundToPx(); val piso = 44.dp.roundToPx()
            val larg = IntArray(n) { x -> (0 until filas).maxOf { y -> m[y * n + x].maxIntrinsicWidth(Constraints.Infinity) }.coerceAtLeast(piso) }
            // sobra: vai para a primeira. falta: as de texto cedem até o piso delas; se ainda faltar, rola de lado
            val soma = larg.sum()
            if (soma < livre) larg[0] += livre - soma
            else if (soma > livre) { var falta = soma - livre; for (x in (0 until n).sortedByDescending { larg[it] }) { if (falta <= 0) break; val min = maxOf((0 until filas).maxOf { y -> m[y * n + x].minIntrinsicWidth(Constraints.Infinity) }, minOf(larg[x], livre / maxOf(n, 2))); val tira = minOf(falta, larg[x] - min).coerceAtLeast(0); larg[x] -= tira; falta -= tira }; if (falta > 0) for (x in 0 until n) larg[x] = minOf(larg[x], maxOf(teto, piso)) }
            val alt = IntArray(filas) { y -> maxOf((0 until n).maxOf { x -> m[y * n + x].minIntrinsicHeight(larg[x]) }, if (y == 0) 0 else 40.dp.roundToPx()) }
            val pl = m.mapIndexed { i, q -> q.measure(Constraints(larg[i % n], larg[i % n], 0, alt[i / n])) }
            layout(larg.sum(), alt.sum()) { var y = 0; for (f in 0 until filas) { var x = 0; for (c in 0 until n) { val q = pl[f * n + c]; q.place(x, y + (alt[f] - q.height) / 2); x += larg[c] }; y += alt[f] } }
        }
    }
}
