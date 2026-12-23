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

/** Junta as janelas que a tela pediu para a lista, para distribuir em colunas. */
private class Juntador : LazyListScope {
    val l = ArrayList<Pair<Any?, @Composable LazyItemScope.() -> Unit>>()
    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) { l += key to content }
    override fun items(count: Int, key: ((index: Int) -> Any)?, contentType: (index: Int) -> Any?, itemContent: @Composable LazyItemScope.(index: Int) -> Unit) { repeat(count) { i -> l += key?.invoke(i) to { itemContent(i) } } }
    override fun stickyHeader(key: Any?, contentType: Any?, content: @Composable LazyItemScope.(Int) -> Unit) { l += key to { content(0) } }
}

/** No computador as janelas de uma área ficam lado a lado, cada uma na coluna mais curta. Lista longa continua lista. */
@Composable fun JanelasPc(lista: LazyListState, itens: LazyListScope.() -> Unit) {
    val j = Juntador().apply(itens).l
    if (j.size > 40) return Box(Modifier.fillMaxSize(), Alignment.TopCenter) { LazyColumn(Modifier.widthIn(max = 860.dp).fillMaxSize(), lista, PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = itens); BarraRolagem(lista, Modifier.align(Alignment.CenterEnd)) }
    val nav = LocalNav.current; val rola = rememberScrollState()
    var visto by remember { mutableIntStateOf(nav.topo) }
    LaunchedEffect(nav.topo) { if (nav.topo != visto) { visto = nav.topo; rola.animateScrollTo(0) } }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().verticalScroll(rola).padding(start = 16.dp, top = 16.dp, end = 20.dp, bottom = 90.dp), Alignment.TopCenter) {
            Colunas(if (j.size == 1) 1 else 3, 400.dp, 620.dp, 16.dp) { j.forEachIndexed { i, (k, c) -> key(k ?: i) { Box { EscopoPc.c() } } } }
        }
        BarraRolagem(rola, Modifier.align(Alignment.CenterEnd))
    }
}

@Composable private fun Colunas(maximo: Int, larguraMin: Dp, larguraMax: Dp, vao: Dp, conteudo: @Composable () -> Unit) = Layout(conteudo) { ms, c ->
    val v = vao.roundToPx(); val n = ((c.maxWidth + v) / (larguraMin.roundToPx() + v)).coerceIn(1, maximo).coerceAtMost(maxOf(1, ms.size))
    val l = minOf((c.maxWidth - v * (n - 1)) / n, if (n == 1) 860.dp.roundToPx() else larguraMax.roundToPx())
    val ps = ms.map { it.measure(Constraints(minWidth = l, maxWidth = l)) }; val alt = IntArray(n); val onde = ps.map { p -> val k = alt.indices.minBy { alt[it] }; (k to alt[k]).also { if (p.height > 0) alt[k] += p.height + v } }
    layout(l * n + v * (n - 1), maxOf(0, alt.max() - v)) { ps.forEachIndexed { i, p -> p.place(onde[i].first * (l + v), onde[i].second) } }
}

private object EscopoPc : LazyItemScope {
    override fun Modifier.fillParentMaxSize(fraction: Float) = fillMaxWidth(fraction)
    override fun Modifier.fillParentMaxWidth(fraction: Float) = fillMaxWidth(fraction)
    override fun Modifier.fillParentMaxHeight(fraction: Float) = this
    override fun Modifier.animateItem(fadeInSpec: androidx.compose.animation.core.FiniteAnimationSpec<Float>?, placementSpec: androidx.compose.animation.core.FiniteAnimationSpec<androidx.compose.ui.unit.IntOffset>?, fadeOutSpec: androidx.compose.animation.core.FiniteAnimationSpec<Float>?) = this
}
