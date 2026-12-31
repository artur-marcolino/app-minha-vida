package app.minhavida.novo.quadro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.Demorando
import app.minhavida.novo.chat.ditadoNaCaixa
import app.minhavida.nucleo.*
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/* CELULAR. O alto tem a FAIXA: o quadro inteiro em miniatura. Ela diz onde cada robô está, troca de coluna e recebe o robô arrastado. */

private val COLS = ColunaDoQuadro.entries
/** Lê enquanto a tela está à vista, conta quem começou e monta as colunas. */
@Composable internal fun lerQuadro(t: TelaViva, q: QuadroVivo, coluna: () -> ColunaDoQuadro?): QuadroDosAgentes { val ag = q.ag; val vida = LocalLifecycleOwner.current.lifecycle; minutoAgora()
    if (t.naFrente) LaunchedEffect(ag) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { ag.vigiar() } }
    val l = ag.lista; val qd = remember(l, ag.ideias, ag.respondidos.toSet(), System.currentTimeMillis() / 60_000) { montarQuadro(l.orEmpty(), ag.ideias, ag.respondidos.toSet()) }
    // quem ele mandou começar começou de verdade: conta, a não ser que ele já esteja olhando
    LaunchedEffect(l) { for (a in l.orEmpty()) if (a.rodando) q.esperados.remove(ag.chave(a.id))?.let { if (coluna() != ColunaDoQuadro.FAZENDO) t.casca.aviso("“${if (it.length > 30) it.take(28).trim() + "…" else it}” começou", "Ver", acao = { q.ver(ColunaDoQuadro.FAZENDO) }) } }
    return qd
}

@Composable internal fun TelaQuadro(t: TelaViva) {
    val q = rememberQuadro(t); val ag = q.ag; val cs = Conversas.de(LocalContext.current); val c = t.casca; val vibra = vibrador(); val foco = LocalFocusManager.current; val escopo = rememberCoroutineScope(); val agora = System.currentTimeMillis()
    val pager = rememberPagerState(t.txt("coluna").let { p -> COLS.indexOfFirst { it.id == p } }.let { if (it < 0) 2 else it }) { COLS.size }; val qd = lerQuadro(t, q) { COLS[pager.currentPage] }
    // abre em "Precisa de você" se houver alguém; senão, em "Fazendo"
    var abriu by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(t.txt("coluna").isNotEmpty()) }; LaunchedEffect(ag.lista != null) { if (ag.lista != null && !abriu) { abriu = true; if (qd.voce.isNotEmpty()) pager.scrollToPage(3) } }
    fun vai(k: Int) { escopo.launch { pager.animateScrollToPage(k, animationSpec = Mola.folha()) } }; q.ver = { vai(it.ordinal) }
    LaunchedEffect(pager) { var era = pager.settledPage; snapshotFlow { pager.settledPage }.collect { if (it != era) { era = it; c.barras(true) } } }

    val ideias = pager.targetPage == 0; fun envia(x: String) { if (ideias) q.anotar(x) else { q.pedir(x) } }
    val dit = ditadoNaCaixa(t, cs, remember(ideias) { cs.aberta(if (ideias) "quadro-ideia" else "pedido-novo") }, ::envia)
    t.UsaCaixa(Caixa(if (ideias) "Anotar uma ideia" else "Pedir algo novo", { x -> foco.clearFocus(); envia(x); true }, mic = dit.mic, modo = dit.modo))

    val arr = rememberArrasto(); val fila = arr.ordem ?: qd.fila.map { it.id }; val faixa = remember { arrayOfNulls<LayoutCoordinates>(1) }
    arr.vibra = vibra; arr.pode = { !pager.isScrollInProgress && c.folhaAtual == null && !c.menuAberto }; arr.pegou = { c.barras(true); foco.clearFocus() }
    arr.onde = { p, u -> val f = arr.lugar(faixa[0]); if (f != null && p.y < f.bottom + 14 * arr.densidade && p.y > f.top - 30 * arr.densidade) { Destino(COLS[((p.x - f.left) / f.width * COLS.size).toInt().coerceIn(0, COLS.lastIndex)]) } else naFila(arr, u, p, qd.fila.map { it.id }) }
    arr.solta = { u, d -> soltar(q, u, d, arr.ordem, qd.fila.map { it.id }) }

    val topo = topoDaTela(); val alto = topo + 142.dp
    ComRobos { CompositionLocalProvider(LocalArrasto provides arr) { Box(Modifier.fillMaxSize().levaRobos(arr)) {
        HorizontalPager(pager, Modifier.fillMaxSize().naoPuxaMenu().semantics { }, userScrollEnabled = arr.item == null, key = { COLS[it].id }, flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = Mola.folha())) { k -> val col = COLS[k]
            val l = qd.um(col, ag, agora).let { l -> if (col == ColunaDoQuadro.FILA && arr.ordem != null) l.sortedBy { fila.indexOf(it.agente?.id) } else l }; val m = medidaCel(l.size)
            LazyColumn(Modifier.fillMaxSize().imePadding().semantics { contentDescription = col.nome }, contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = alto + 12.dp, bottom = rodape() + 84.dp), verticalArrangement = Arrangement.spacedBy(m.espaco)) {
                if (ag.lista == null && (col != ColunaDoQuadro.IDEIAS || l.isEmpty())) item("espera") { if (ag.erro.isEmpty()) Demorando { Esqueleto(4, Modifier.padding(horizontal = 4.dp), 96.dp) } else Recado(ag.erro) }
                else {
                    if (ag.erro.isNotEmpty()) item("rede") { Recado("Sem falar com o servidor. Isto é o que eu tinha.", apagado = true) }
                    if (col == ColunaDoQuadro.FILA && qd.pesadoEspera) item("pesado") { S("Trabalho pesado vai um por vez.", Modifier.padding(horizontal = 4.dp)) }
                    if (col == ColunaDoQuadro.FAZENDO) item("juntos") { Juntos(ag, qd, Modifier.padding(bottom = (12.dp - m.espaco).coerceAtLeast(0.dp))) }
                    if (l.isEmpty()) item("vazio") { ColunaVazia(col, animado()) }
                    items(l, { it.chave }, { it.coluna }) { u -> CartaoDoQuadro(u, q, fila, m, agora, animado()) { o -> t.ir("chat/agente", "id" to (u.agente?.id ?: return@CartaoDoQuadro), de = o) } }
                }
            }
        }
        Cabecalho(c, pager, qd, ag, arr, agora, faixa) { k -> vibra(Vibra.LEVE); vai(k) }
        RoboNoAr(arr)
    } } }
}
/** Na coluna Fila, para cima e para baixo muda a ordem, e os outros abrem espaço na hora. */
internal fun naFila(arr: Arrasto, u: Um, p: Offset, original: List<String>): Destino? { val id = u.agente?.id ?: return null; if (u.coluna != ColunaDoQuadro.FILA) return null
    val pes = arr.pes(ColunaDoQuadro.FILA); if (pes.isEmpty() || p.y < pes.minOf { it.second } - 400 * arr.densidade) return null; val pos = pes.indexOfFirst { p.y < it.second }.let { if (it < 0) pes.lastIndex else it }
    val atual = arr.ordem ?: original; val nova = reordenar(atual, id, pos); if (nova != null) { arr.ordem = nova; arr.vibra(Vibra.LEVE) }; return Destino(ColunaDoQuadro.FILA, pos) }
internal fun soltar(q: QuadroVivo, u: Um, d: Destino?, ordem: List<String>?, era: List<String>) { when {
    d == null -> Unit
    d.pos >= 0 -> if (ordem != null && ordem != era) q.ordenar(ordem)
    podeIr(u.coluna, u.estado)?.first == d.coluna -> q.mover(u, podeIr(u.coluna, u.estado)!!.second)
    d.coluna != u.coluna -> q.c.aviso(porqueNaoVai(u.estado, d.coluna)) } }

/* ---------- o alto ---------- */
@Composable private fun Cabecalho(c: Casca, pager: PagerState, qd: QuadroDosAgentes, ag: Agentes, arr: Arrasto, agora: Long, lugar: Array<LayoutCoordinates?>, aoTocar: (Int) -> Unit) { val topo = topoDaTela(); val bg = Cor.bg; val vista by animateFloatAsState(if (c.barraAlto) 1f else 0f, muda(), label = "alto"); val estreita = LocalTela.current.largura < 376.dp
    Column(Modifier.fillMaxWidth().graphicsLayer { translationY = (1 - vista) * -56 * density }.drawBehind { val h = 14.dp.toPx(); drawRect(bg, Offset(0f, -60.dp.toPx()), Size(size.width, size.height + 60.dp.toPx())); drawRect(Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0f)), size.height, size.height + h), Offset(0f, size.height), Size(size.width, h)) }.padding(top = topo + 6.dp)) {
        Box(Modifier.height(48.dp).padding(start = if (c.noPc) 24.dp else 76.dp), Alignment.CenterStart) { T("Quadro", Modifier.semantics { heading() }, Letra.al.copy(fontSize = if (estreita) 22.sp else 24.sp, lineHeight = 34.sp), linhas = 1) }
        Faixa(pager, qd, ag, arr, agora, Modifier.padding(top = 8.dp, start = 6.dp, end = 6.dp).onPlaced { lugar[0] = it }, aoTocar)
    } }

private class Viagem(val de: Offset, val casas: Int) { val a = Animatable(0f) }
@Composable private fun Faixa(pager: PagerState, qd: QuadroDosAgentes, ag: Agentes, arr: Arrasto, agora: Long, modifier: Modifier, aoTocar: (Int) -> Unit) {
    val sf = Cor.sf; val leva = arr.item; val recebe = leva?.let { podeIr(it.coluna, it.estado) }; val some by animateFloatAsState(if (leva != null) 0f else 1f, some(), label = "marca"); val forma = remember { RoundedCornerShape(22.dp) }
    val calmo = LocalCalmo.current; val onde = remember { HashMap<String, Int>() }; val lugares = remember { mutableStateMapOf<String, Offset>() }; val viagens = remember { mutableStateMapOf<String, Viagem>() }; val eu = remember { arrayOfNulls<LayoutCoordinates>(1) }; val escopo = rememberCoroutineScope()
    val colunas = COLS.map { qd.um(it, ag, agora) }; val mapa = colunas.flatMapIndexed { k, l -> l.map { it.chave to k } }.toMap()
    // quem muda de coluna atravessa a faixa pulando, de bloco em bloco
    LaunchedEffect(mapa) { val era = HashMap(onde); onde.clear(); onde.putAll(mapa); for ((id, k) in mapa) { val de = era[id] ?: continue; if (de == k || calmo) continue; val p = lugares[id] ?: continue; val v = Viagem(p, abs(k - de)); viagens[id] = v; escopo.launch { v.a.animateTo(1f, tween(420 + abs(k - de) * 150, easing = LinearEasing)); if (viagens[id] === v) viagens.remove(id) } } }
    Box(modifier.fillMaxWidth().height(80.dp).onPlaced { eu[0] = it }) {
        BoxWithConstraints(Modifier.matchParentSize()) { val w = maxWidth / COLS.size; Spacer(Modifier.width(w).fillMaxHeight().graphicsLayer { translationX = (pager.currentPage + pager.currentPageOffsetFraction) * size.width; alpha = some }.solta(forma)) }
        Row(Modifier.fillMaxSize().selectableGroup()) { for ((k, col) in COLS.withIndex()) { val l = colunas[k]; val on = pager.targetPage == k; val pode = recebe?.first == col; val alvo = pode && arr.destino?.let { it.pos < 0 && it.coluna == col } == true; val chama = col == ColunaDoQuadro.VOCE && l.isNotEmpty() && leva == null; val ac = Cor.ac
            val a by animateFloatAsState(if (leva != null && !pode) .34f else 1f, some(), label = "claro"); val s by animateFloatAsState(if (alvo) 1.06f else 1f, some(Tempo.T3), label = "alvo")
            Box(Modifier.weight(1f).fillMaxHeight().graphicsLayer { alpha = a; scaleX = s; scaleY = s; translationY = (s - 1) / .06f * 2 * density }.selectable(on, interactionSource = null, indication = null, role = Role.Tab) { aoTocar(k) }.semantics(true) { contentDescription = "${col.nome}: ${if (l.isEmpty()) "nenhum" else l.size.toString()}" }.onPlaced { arr.alvos[col] = it }) {
                if (pode) Spacer(Modifier.matchParentSize().padding(horizontal = 3.dp).solta(RoundedCornerShape(20.dp)).then(if (alvo) Modifier.drawBehind { val e = 2.5.dp.toPx(); drawRoundRect(ac, Offset(e / 2, e / 2), Size(size.width - e, size.height - e), CornerRadius(20.dp.toPx()), Stroke(e)) } else Modifier))
                Column(Modifier.fillMaxSize().padding(bottom = 8.dp).clearAndSetSemantics { }, Arrangement.spacedBy(5.dp, Alignment.Bottom), Alignment.CenterHorizontally) {
                    Miniaturas(l, ag) { id, m -> m.graphicsLayer { alpha = if (id in viagens) 0f else 1f }.onPlaced { x -> val r = eu[0]; if (r != null && r.isAttached && x.isAttached) lugares[id] = r.localPositionOf(x, Offset.Zero) } }
                    val nome = if (pode) recebe!!.second.verbo else col.curto
                    Box(if (chama) Modifier.background(ac, RoundedCornerShape(11.dp)).padding(horizontal = 9.dp) else Modifier.padding(horizontal = 2.dp)) { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, minOf(d.fontScale, 1.15f))) { T(nome, estilo = if (on || chama || pode) Letra.sForte else Letra.s, cor = if (chama) Cor.on else if (alvo) ac else if (on || pode) Cor.tx else Cor.t2, linhas = 1) } } // letra grande: o nome cresce até onde "Fazendo" ainda cabe num quinto da tela
                }
            } } }
        for ((id, v) in viagens) { val u = colunas.firstNotNullOfOrNull { l -> l.find { it.chave == id } } ?: continue // fora do key: sair de dentro dele gera classe inválida
            key(id) { Box(Modifier.graphicsLayer { val para = lugares[id] ?: v.de; val f = (v.a.value * max(8, v.casas * 7)).toInt() / max(8, v.casas * 7).toFloat(); val g = 1.5f * density; translationX = (entre(v.de.x, para.x, f) / g).roundToInt() * g; translationY = ((entre(v.de.y, para.y, f) - abs(sin(f * Math.PI * v.casas * 2)).toFloat() * 9 * density) / g).roundToInt() * g }.clearAndSetSemantics { }) { Mini(u) } } }
    }
}
@Composable private fun Mini(u: Um, modifier: Modifier = Modifier) = if (u.agente != null) Pequeno(u.agente, u.estado, 21.dp, modifier) else Vulto(u.oficio, 20.dp, Cor.silhueta, modifier)
/** Até seis; mais que isso, cinco e a conta. De baixo para cima, três por linha. */
@Composable private fun Miniaturas(l: List<Um>, ag: Agentes, marca: (String, Modifier) -> Modifier) { val cabe = if (l.size > 6) l.take(5) else l; val linhas = cabe.chunked(3)
    Column(Modifier.width(66.dp).heightIn(min = 20.dp), Arrangement.spacedBy(2.dp, Alignment.Bottom), Alignment.CenterHorizontally) { for (i in linhas.indices.reversed()) Row(verticalAlignment = Alignment.Bottom) { for (u in linhas[i]) key(u.chave) { Mini(u, marca(u.chave, Modifier)) }; if (i == linhas.lastIndex && l.size > 6) S("+${l.size - 5}", Modifier.padding(start = 2.dp), cor = Cor.tx, estilo = Letra.sForte.copy(lineHeight = 18.sp), linhas = 1) } } }
