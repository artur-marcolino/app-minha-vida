package app.minhavida.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.minhavida.dados.BarraRolagem

/** contentType de um item que atravessa todas as colunas no computador (abas, busca). */
const val FAIXA_TODA = "faixa"
private class JanelaPc(val chave: Any?, val toda: Boolean, val conteudo: @Composable LazyItemScope.() -> Unit)

/** Junta as janelas que a tela pediu para a lista, para distribuir em colunas. */
private class Juntador : LazyListScope {
    val l = ArrayList<JanelaPc>()
    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) { l += JanelaPc(key, contentType == FAIXA_TODA, content) }
    override fun items(count: Int, key: ((index: Int) -> Any)?, contentType: (index: Int) -> Any?, itemContent: @Composable LazyItemScope.(index: Int) -> Unit) { repeat(count) { i -> l += JanelaPc(key?.invoke(i), false) { itemContent(i) } } }
    override fun stickyHeader(key: Any?, contentType: Any?, content: @Composable LazyItemScope.(Int) -> Unit) { l += JanelaPc(key, true) { content(0) } }
}

/** No computador as janelas de uma área ficam lado a lado, cada uma na coluna mais curta. Lista longa continua lista. */
@Composable fun JanelasPc(lista: LazyListState, itens: LazyListScope.() -> Unit) {
    val j = Juntador().apply(itens).l
    if (j.size > 40) return Box(Modifier.fillMaxSize(), Alignment.TopCenter) { LazyColumn(Modifier.widthIn(max = PAGINA).fillMaxSize(), lista, PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = itens); BarraRolagem(lista, Modifier.align(Alignment.CenterEnd)) }
    val nav = LocalNav.current; val rola = rememberScrollState()
    var visto by remember { mutableIntStateOf(nav.topo) }
    LaunchedEffect(nav.topo) { if (nav.topo != visto) { visto = nav.topo; rola.animateScrollTo(0) } }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().verticalScroll(rola).padding(start = 16.dp, top = 16.dp, end = 20.dp, bottom = 90.dp), Alignment.TopCenter) {
            Colunas(j.map { it.toda }, 390.dp, 620.dp, 16.dp) { j.forEachIndexed { i, x -> key(x.chave ?: i) { Box { x.conteudo(EscopoPc) } } } }
        }
        BarraRolagem(rola, Modifier.align(Alignment.CenterEnd))
    }
}

@Composable private fun Colunas(todas: List<Boolean>, larguraMin: Dp, larguraMax: Dp, vao: Dp, conteudo: @Composable () -> Unit) = Layout(conteudo) { ms, c ->
    val v = vao.roundToPx(); val soltas = todas.count { !it }
    // a quarta só num monitor largo, com cada uma folgada: no comum, três é o que ele conhece
    val n = ((c.maxWidth + v) / (larguraMin.roundToPx() + v)).coerceIn(1, if (c.maxWidth >= 560.dp.roundToPx() * 4 + v * 3) 4 else 3).coerceAtMost(maxOf(1, soltas))
    val l = minOf((c.maxWidth - v * (n - 1)) / n, if (n == 1) PAGINA.roundToPx() else larguraMax.roundToPx()); val total = l * n + v * (n - 1)
    val alt = IntArray(n); val onde = ArrayList<IntArray>()
    val ps = ms.mapIndexed { i, m ->
        val toda = todas.getOrElse(i) { false }; val lg = if (toda) total else l; val p = m.measure(Constraints(minWidth = lg, maxWidth = lg))
        if (toda) { val y = alt.max(); onde += intArrayOf(0, y); if (p.height > 0) alt.fill(y + p.height + v) } else { val k = alt.indices.minBy { alt[it] }; onde += intArrayOf(k * (l + v), alt[k]); if (p.height > 0) alt[k] += p.height + v }
        p
    }
    layout(total, maxOf(0, alt.max() - v)) { ps.forEachIndexed { i, p -> p.place(onde[i][0], onde[i][1]) } }
}

private object EscopoPc : LazyItemScope {
    override fun Modifier.fillParentMaxSize(fraction: Float) = fillMaxWidth(fraction)
    override fun Modifier.fillParentMaxWidth(fraction: Float) = fillMaxWidth(fraction)
    override fun Modifier.fillParentMaxHeight(fraction: Float) = this
    override fun Modifier.animateItem(fadeInSpec: androidx.compose.animation.core.FiniteAnimationSpec<Float>?, placementSpec: androidx.compose.animation.core.FiniteAnimationSpec<androidx.compose.ui.unit.IntOffset>?, fadeOutSpec: androidx.compose.animation.core.FiniteAnimationSpec<Float>?) = this
}
