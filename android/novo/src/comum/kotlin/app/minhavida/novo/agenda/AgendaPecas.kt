package app.minhavida.novo.agenda

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Roda de horas: 24 horas e minutos de 5 em 5. Rola e encaixa; tocar num número leva a ele. */
@Composable internal fun RodaDeHoras(hora: String, modifier: Modifier = Modifier, aoMudar: (String) -> Unit) {
    val h = rememberLazyListState(hora.take(2).toInt()); val m = rememberLazyListState(((hora.drop(3).toInt() + 2) / 5) % 12); val v = vibrador(); val f = rememberUpdatedState(aoMudar); val bu = Cor.bu
    fun agora() = "%02d:%02d".format(h.maisPerto(), m.maisPerto() * 5)
    LaunchedEffect(Unit) { snapshotFlow { agora() }.distinctUntilChanged().drop(1).collect { v(Vibra.LEVE); f.value(it) } }
    // mudou por fora (o fim que anda junto com o começo)
    LaunchedEffect(hora) { if (hora != agora() && !h.isScrollInProgress && !m.isScrollInProgress && hora.drop(3).toInt() % 5 == 0) { h.scrollToItem(hora.take(2).toInt()); m.scrollToItem(hora.drop(3).toInt() / 5) } }
    Box(modifier.fillMaxWidth().height(200.dp).drawBehind { val w = 168.dp.toPx(); drawRoundRect(bu, Offset((size.width - w) / 2, 76.dp.toPx()), Size(w, 48.dp.toPx()), CornerRadius(24.dp.toPx())) }, Alignment.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { Tambor("Hora", h, List(24) { "%02d".format(it) }); Tambor("Minuto", m, List(12) { "%02d".format(it * 5) }) }; T(":", Modifier.clearAndSetSemantics { }.padding(bottom = 2.dp), Letra.texto.copy(fontSize = 22.sp))
    }
}
private fun androidx.compose.foundation.lazy.LazyListState.maisPerto(): Int = (firstVisibleItemIndex + if (firstVisibleItemScrollOffset > (layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1) / 2) 1 else 0).coerceIn(0, maxOf(0, layoutInfo.totalItemsCount - 1))
@Composable private fun Tambor(nome: String, l: androidx.compose.foundation.lazy.LazyListState, itens: List<String>) {
    val e = rememberCoroutineScope(); val i by remember(l) { derivedStateOf { l.maisPerto() } }
    LazyColumn(Modifier.size(76.dp, 200.dp).semantics { contentDescription = nome; stateDescription = itens[i.coerceIn(itens.indices)]; setProgress { p -> e.launch { l.animateScrollToItem(p.toInt().coerceIn(itens.indices)) }; true } }.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0f to Color.Transparent, .34f to Color.Black, .66f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn) }, l, PaddingValues(vertical = 76.dp), flingBehavior = rememberSnapFlingBehavior(l)) {
        items(itens.size) { n -> Box(Modifier.fillMaxWidth().height(48.dp).toque(escala = 1f) { e.launch { l.animateScrollToItem(n) } }, Alignment.Center) { T(itens[n], estilo = Letra.texto.coluna().copy(fontSize = 22.sp), linhas = 1) } }
    }
}

/** Mês pequeno: setas, sete colunas e o dia escolhido. aoMes: ele passou de mês sem escolher. */
@Composable internal fun MesPequeno(d: String, hoje: String, modifier: Modifier = Modifier, aoMes: (String) -> Unit = {}, escolher: (String) -> Unit) {
    var m by remember { mutableStateOf(d.take(8) + "01") }; var antes by remember { mutableStateOf(d) }; if (antes != d) { antes = d; m = d.take(8) + "01" }; val pc = LocalCasca.current.noPc; val alto = if (pc) 36.dp else 44.dp; val bola = if (pc) 34.dp else 38.dp; val passo = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.roundToPx() }
    Column(modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(if (pc) 40.dp else 48.dp), verticalAlignment = Alignment.CenterVertically) { T(MESES[mesDe(m)] + if (m.take(4) == hoje.take(4)) "" else " de ${m.take(4)}", Modifier.weight(1f).padding(start = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }, Letra.forte, linhas = 1); BotaoIcone(Icone.caretLeft, "Mês anterior", tamanho = 20.dp) { m = mesMais(m, -1); aoMes(m) }; BotaoIcone(Icone.caretRight, "Próximo mês", tamanho = 20.dp) { m = mesMais(m, 1); aoMes(m) } }
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) { for (s in SEMANA) S(s.take(1), Modifier.weight(1f), linhas = 1, alinhar = TextAlign.Center) }
        AnimatedContent(m, Modifier.fillMaxWidth(), { val s = if (targetState > initialState) 1 else -1; (fadeIn(some(180)) + slideInHorizontally(some(180)) { s * passo }) togetherWith fadeOut(some(60)) using SizeTransform(false) { _, _ -> muda(180) } }, label = "mês") { mm ->
            Column { for (sem in gradeDe(mm).chunked(7)) Row(Modifier.fillMaxWidth()) { for (x in sem) { val on = x == d; val hj = x == hoje
                Box(Modifier.weight(1f).height(alto).toque("${nomeDoDia(x)} de ${MESES[mesDe(x)]}${if (hj) ", hoje" else ""}", .94f) { escolher(x) }.semantics { selected = on }, Alignment.Center) { Box(Modifier.size(bola).then(if (on) Modifier.background(Cor.tx, CircleShape) else if (hj) Modifier.border(1.75.dp, Cor.tr, CircleShape) else Modifier), Alignment.Center) {
                    T(diaDe(x).toString(), Modifier.clearAndSetSemantics { }, (if (on || hj) Letra.forte else Letra.texto).coluna().let { if (pc) it.copy(fontSize = 15.sp) else it }, if (on) Cor.bg else if (x.take(7) != mm.take(7)) Cor.t2 else Color.Unspecified, 1) } } } } }
        }
    }
}

/** Botão em pílula, neutro: data, hora, agenda. fraco: o que ainda falta. marcado: aberto agora. */
@Composable internal fun Pilula(texto: String, modifier: Modifier = Modifier, icone: Ph? = null, ponto: Color? = null, fraco: Boolean = false, marcada: Boolean = false, nome: String? = null, aoTocar: (() -> Unit)?) {
    val f by animateColorAsState(if (marcada) Cor.tx else if (fraco) Color.Transparent else Cor.bu, some(), label = "fundo"); val c = if (marcada) Cor.bg else if (fraco) Cor.t2 else Cor.tx; val ln = Cor.ln; val alto = if (LocalCasca.current.noPc) 40.dp else 48.dp
    CompositionLocalProvider(LocalTinta provides c) {
        Row(modifier.then(if (aoTocar != null) Modifier.toque(nome, aoTocar = aoTocar) else Modifier).heightIn(min = alto).drawBehind { val r = CornerRadius(size.height / 2); drawRoundRect(f, cornerRadius = r); if (fraco) drawRoundRect(ln, Offset(.75.dp.toPx(), .75.dp.toPx()), Size(size.width - 1.5.dp.toPx(), size.height - 1.5.dp.toPx()), r, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx())) }.padding(horizontal = if (alto < 48.dp) 14.dp else 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (ponto != null) PontoDeCor(ponto); if (icone != null) Ic(icone, 20.dp); T(texto, estilo = if (marcada) Letra.forte.coluna() else Letra.texto.coluna(), linhas = 1)
        }
    }
}
@Composable internal fun PontoDeCor(cor: Color, tamanho: Dp = 10.dp, modifier: Modifier = Modifier) = Spacer(modifier.size(tamanho).background(cor, CircleShape))
