package app.minhavida.novo.agenda

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.minhavida.novo.base.*
import kotlin.math.max
import kotlin.math.pow

/** A linha de onde uma folha sai: a linha inteira e o título dentro dela. Enquanto a folha está saindo ou voltando, a linha some do lugar. */
@Stable internal class DeOnde(val texto: String, val estilo: TextStyle) {
    var linha: LayoutCoordinates? = null; var titulo: LayoutCoordinates? = null; var fora by mutableStateOf(false)
    private fun r(c: LayoutCoordinates?): Rect? = c?.takeIf { it.isAttached }?.let { val o = it.positionInRoot(); Rect(o.x, o.y, o.x + it.size.width, o.y + it.size.height) }?.takeIf { it.width > 1 && it.height > 1 }
    fun daLinha() = r(linha); fun doTitulo() = r(titulo) ?: r(linha)
}

/**
 * Uma folha que sai de dentro da linha tocada: a janela vai do tamanho da linha até o da folha, e o título anda da linha até o alto e cresce. Fechar no meio volta para a linha; puxada com o dedo, só desce.
 * Usa a folha da casca (véu, fechar, voltar, puxar): só o desenho da entrada e da saída é daqui. Sem linha, ou no computador, é a folha comum.
 * linhaAgora: acha a linha de hoje na volta (a lista pode ter mudado). conteudo recebe o modificador do título.
 */
@Stable internal class FolhaQueSai(private val c: Casca, private val de: DeOnde?, private val linhaAgora: () -> DeOnde?) {
    lateinit var f: FolhaViva; private var modo by mutableStateOf(if (de == null || c.noPc) PARADA else ABRE); private var fim: DeOnde? = de
    /** O que está nela mudou (virou formulário, ou o compromisso foi apagado): na saída, só desce. */
    var semVolta = false
    private var r = Rect.Zero; private var r2 = Rect.Zero; private var tam = IntSize.Zero; private var tela = IntSize.Zero; private var tit: LayoutCoordinates? = null; private var tf = Rect.Zero; private var eu: LayoutCoordinates? = null
    private fun x() = f.abre.value; private fun p() = x().coerceIn(0f, 1f)
    private fun pq() = 1 - (1 - p()).pow(1.5f)
    private val sai get() = modo != PARADA
    /** Escondida bem embaixo enquanto o desenho daqui manda; a conta de baixo desfaz exatamente isto. */
    private val LONGE = 30_000f

    fun fechou() { val alvo = if (semVolta) null else linhaAgora(); val a = alvo?.daLinha()
        if (modo == PARADA && x() > .985f && a != null && a.top < tela.height && a.bottom > 0 && !c.noPc) { fim = alvo; r = a; r2 = alvo.doTitulo()!!; modo = FECHA; alvo.fora = true; f.alturaPx = LONGE }
        else if (modo == ABRE) modo = FECHA else if (modo == PARADA) fim?.fora = false }

    @Composable fun Corpo(conteudo: @Composable ColumnScope.(titulo: Modifier, resto: Modifier) -> Unit) {
        val sf = Cor.sf; val calmo = LocalCalmo.current; val pe = rodape(); val rola = rememberScrollState(); if (calmo && modo == ABRE) modo = PARADA
        remember { if (modo == ABRE) { val a = de?.daLinha(); if (a == null) modo = PARADA else { r = a; r2 = de.doTitulo()!!; de.fora = true } }; 0 }
        DisposableEffect(Unit) { onDispose { de?.fora = false; fim?.fora = false } }
        LaunchedEffect(Unit) { snapshotFlow { f.abre.value >= .9995f && !f.abre.isRunning && !f.fechando }.collect { if (it && modo == ABRE) { modo = PARADA; de?.fora = false; f.alturaPx = tam.height + (34.dp.value + pe.value + 18) * dens } } }
        Layout({
            Column(Modifier.verticalScroll(rola)) { conteudo(
                Modifier.onPlaced { tit = it }.graphicsLayer { if (!sai) return@graphicsLayer; val k = entre(fs(), 1f, pq()); transformOrigin = TransformOrigin(0f, .5f); scaleX = k; scaleY = k; translationX = entre(r2.left - tf.left, 0f, pq()); alpha = ((p() - .04f) / .22f).coerceIn(0f, 1f) },
                Modifier.graphicsLayer { if (sai) alpha = ((p() - .25f) / .45f).coerceIn(0f, 1f) }) }
            // o título da linha, que se desfaz enquanto o da folha surge no mesmo lugar
            if (sai && de != null) Box(Modifier.clearAndSetSemantics { }) { T((fim ?: de).texto, estilo = de.estilo, linhas = 1) }
        }, Modifier.graphicsLayer { if (sai) translationY = (x() - 1) * f.alturaPx * (if (x() > 1) .25f else 1f) + desce() }.drawWithContent {
            if (!sai) { drawContent(); return@drawWithContent }
            val e = 24.dp.toPx(); val cima = 34.dp.toPx(); val q = pq(); val s = topo(); val fora = 12.dp.toPx(); val larg = tela.width.toFloat()
            val top = entre(r.top, s, q) - s - desce() - cima; val bot = entre(r.bottom, tela.height.toFloat(), q) - s - desce() - cima + if (p() > .97f) 200f else 0f
            val esq = entre(max(0f, r.left - fora), 0f, q) - e; val dir = entre((r.right + fora).coerceAtMost(larg), larg, q) - e; val canto = entre(20.dp.toPx(), 32.dp.toPx(), q)
            val op = if (modo == FECHA) (p() / .24f).coerceIn(0f, 1f) else (p() / .06f).coerceIn(0f, 1f); val forma = Path().apply { addRoundRect(RoundRect(Rect(esq, top, dir, max(bot, top + 1)), CornerRadius(canto))) }
            drawPath(forma, sf, op); clipPath(forma) { this@drawWithContent.drawContent() }
        }) { med, k ->
            val a = med[0].measure(k.copy(minWidth = k.maxWidth, minHeight = 0)); val b = med.getOrNull(1)?.measure(k.copy(minWidth = 0, minHeight = 0)); tam = IntSize(a.width, a.height); dens = density
            layout(a.width, a.height) {
                coordinates?.let { eu = it; var raiz = it; while (raiz.parentLayoutCoordinates != null) raiz = raiz.parentLayoutCoordinates!!; tela = raiz.size }
                a.place(0, 0); val t = tit; if (sai && t != null && t.isAttached) { val o = eu!!.localPositionOf(t, Offset.Zero, false); tf = Rect(o.x + 24.dp.toPx(), o.y + 34.dp.toPx(), o.x + 24.dp.toPx() + t.size.width, o.y + 34.dp.toPx() + t.size.height); f.alturaPx = LONGE }
                b?.placeWithLayer(0, 0) { alpha = if (modo == FECHA && p() < .24f) 0f else (1 - p() / .22f).coerceIn(0f, 1f); translationX = entre(r2.left, tf.left, pq()) - 24.dp.toPx(); translationY = tf.center.y - 34.dp.toPx() - b.height / 2f }
            }
        }
        LaunchedEffect(f.fechando) { if (f.fechando && modo == FECHA) snapshotFlow { p() }.collect { if (it < .24f) fim?.fora = false } }
    }
    private var dens = 1f
    private fun fs() = de?.estilo?.fontSize?.let { it.value / 36f } ?: .47f
    /** O alto da folha na tela, no lugar final. */
    private fun GraphicsLayerScope.topo() = tela.height - tam.height - (34.dp.toPx() + peP)
    private fun androidx.compose.ui.graphics.drawscope.DrawScope.topo() = tela.height - tam.height - (34.dp.toPx() + peP)
    var peP = 0f
    /** Quanto o conteúdo desce ou sobe para o título da folha passar por cima do da linha. */
    private fun GraphicsLayerScope.desce() = entre(r2.center.y - (topo() + tf.center.y), 0f, pq())
    private fun androidx.compose.ui.graphics.drawscope.DrawScope.desce() = entre(r2.center.y - (topo() + tf.center.y), 0f, pq())
    companion object { private const val ABRE = 0; private const val PARADA = 1; private const val FECHA = 2 }
}

/** Abre uma folha que sai da linha. conteudo põe o primeiro modificador no texto grande e o segundo em tudo o que vem depois. A FolhaQueSai chega para mudar semVolta e fechar. */
internal fun Casca.folhaQueSai(nome: String, de: DeOnde?, linhaAgora: () -> DeOnde? = { de }, larguraPc: androidx.compose.ui.unit.Dp = 400.dp, aoFechar: () -> Unit = {}, conteudo: @Composable ColumnScope.(FolhaQueSai, Modifier, Modifier) -> Unit): FolhaQueSai {
    val q = FolhaQueSai(this, de?.takeIf { it.daLinha() != null }, linhaAgora)
    if (noPc) { q.f = folha(nome, larguraPc = larguraPc, aoFechar = aoFechar) { conteudo(q, Modifier, Modifier) }; return q }
    q.f = folha(nome, rola = false, larguraPc = larguraPc, aoFechar = { q.fechou(); aoFechar() }) { q.peP = with(androidx.compose.ui.platform.LocalDensity.current) { (rodape() + 18.dp).toPx() }; q.Corpo { a, b -> conteudo(q, a, b) } }
    return q
}
