package app.minhavida.novo.notas

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.novo.agenda.*
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.ditadoNaCaixa
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.JsonObject
import kotlin.math.*

/* Notas no celular: a lista e a busca. A nota aberta está em NotaNoCelular.kt. */

/** De onde uma nota saiu: o título da linha ou do papel, para andar até o alto da tela. */
@Stable internal class SaiuDe(val origem: Origem) { var titulo: LayoutCoordinates? = null; val corpo = Letra.texto.fontSize.value }
/** Uma linha ou papel que abre a nota saindo dele. */
@Composable private fun Modifier.abreNota(s: SaiuDe, n: JsonObject, canto: Dp, fora: Dp, aoSegurar: () -> Unit, aoTocar: () -> Unit): Modifier = origem(s.origem).toqueLinha(n.titulo, fora, canto, aoSegurar = aoSegurar, aoTocar = aoTocar)

private class Peca(val chave: String, val tipo: String, val nota: JsonObject? = null, val nome: String = "")
/** O que a lista mostra, na ordem: acima de 14 notas entram os nomes dos períodos. */
private fun pecas(c: Caderno): List<Peca> {
    val r = c.vistas.filter { !it.sim("pinned") }; val sec = r.size > 14; var u = ""
    return buildList { for (n in r) { if (sec) { val s = secaoPorMes(n.longo("updated"), c.hoje); if (s != u) { add(Peca("s:$s", "seção", nome = s)); u = s } }; add(Peca(n.id, "nota", n)) } }
}

@Composable internal fun ListaNoCelular(t: TelaViva) {
    val c = oCaderno(); val viva = c.viva; val casca = t.casca; val e = rememberCoroutineScope(); val vibra = vibrador(); val calmo = LocalCalmo.current; val dens = LocalDensity.current; val lista = rememberLazyListState()
    val itens = remember(c.vistas, c.hoje) { pecas(c) }; val fixas = remember(c.vistas) { c.vistas.filter { it.sim("pinned") } }; val saidas = remember { HashMap<String, SaiuDe>() }; var novas by remember { mutableStateOf(emptySet<String>()) }
    val saida = { id: String, canto: Dp -> saidas.getOrPut(id) { SaiuDe(Origem(canto)) } }
    val abre = { id: String -> val s = saidas[id]; viva.saiuDe = s; casca.ir("notas/nota", "id" to id, de = s?.origem) }
    val nova = { corpo: String -> viva.saiuDe = null; casca.ir("notas/nota", "id" to novoId(), "nova" to 1, "g" to c.grupoNovo.ifEmpty { null }, "md" to corpo.ifEmpty { null }) }
    fun guarda(x: String, falada: Boolean = false): Boolean {
        val (ti, co) = lerAnotacao(x); if (ti.isEmpty()) return false
        val (id, _) = viva.nova(ti, co, c.grupoNovo); novas = setOf(id); vibra(if (falada) Vibra.PRONTO else Vibra.MEDIO); e.launch { lista.scrollToItem(0) }
        casca.aviso(if (falada) "Guardada, com o que você falou" else "Guardada", "Abrir") { abre(id) }; return true
    }
    LaunchedEffect(novas) { if (novas.isNotEmpty()) { delay(1300); novas = emptySet() } }; LaunchedEffect(Unit) { viva.arrumar() }
    LaunchedEffect(t.p) { if (t.txt("nova").isNotEmpty() && viva.umaVez(t)) nova("") }
    val foto = pegaFoto(casca, viva) { b -> e.launch { val l = viva.guardarFoto(b); if (l == null) casca.aviso("Não consegui ler esta imagem.") else nova(l) } }

    /* ---------- grupos ---------- */
    val fs = rememberScrollState(); val larguras = remember { HashMap<String, IntRange>() }; val lado = remember { Animatable(0f) }; var firme by remember { mutableStateOf(c.filtro) }
    fun filtra(g: String) {
        if (g == c.filtro) { casca.barras(true); e.launch { if (calmo) lista.scrollToItem(0) else lista.animateScrollToItem(0) }; return }
        val l = filtrosDe(c).map { it.first }; val depois = l.indexOf(g) > l.indexOf(c.filtro); vibra(Vibra.LEVE); viva.filtra(g)
        larguras[g]?.let { r -> e.launch { fs.animateScrollTo((r.first + r.last) / 2 - with(dens) { t.largura.roundToPx() } / 2, muda(220)) } }
        e.launch { lista.scrollToItem(0) }; if (!calmo) e.launch { lado.snapTo(if (depois) 1f else -1f); lado.animateTo(0f, some(180)) }
    }
    LaunchedEffect(c.filtro) { delay(240); firme = c.filtro }; val anima = firme == c.filtro
    LaunchedEffect(Unit) { if (c.filtro.isNotEmpty()) { withFrameNanos { }; larguras[c.filtro]?.let { fs.scrollTo((it.first - with(dens) { 60.dp.roundToPx() }).coerceAtLeast(0)) } } }
    val mais = rememberMenuzinho(); val doGrupo = rememberMenuzinho(); val tresPontos = rememberMenuzinho(); val daNota = rememberMenuzinho(); var gm by remember { mutableStateOf<JsonObject?>(null) }; var nm by remember { mutableStateOf<String?>(null) }
    val segura = { n: JsonObject, s: SaiuDe -> nm = n.id; s.origem.agora()?.let { r -> daNota.abre(r) }; Unit }
    val novoGrupo = { casca.nomeiaGrupo(viva, null) { viva.filtra(viva.criaGrupo(it)) } }

    val conversas = Conversas.de(LocalContext.current); val rascunho = remember { conversas.aberta("notas-ditado") }; val dit = ditadoNaCaixa(t, conversas, rascunho) { guarda(it, true) }
    t.UsaAlto(BotaoAlto(Icone.magnifyingGlass, "Buscar") { casca.ir("notas/busca") }, BotaoAlto(Icone.notePencil, "Nova nota") { nova("") })
    t.UsaCaixa(Caixa("Anotar", { guarda(it) }, "Guardar", mic = dit.mic, modo = dit.modo, linha = if (c.semRede) LinhaCaixa("Sem conexão. Fica guardado aqui") else null,
        mais = { val r = t.lugarDoCampo(); mais.abre(if (r == null) null else Rect(16 * dens.density, r.center.y - 28 * dens.density, 64 * dens.density, r.center.y + 28 * dens.density)) }))
    t.AoVoltar(c.filtro.isNotEmpty()) { filtra(""); true }
    val vazio = !c.carregando && c.vistas.isEmpty()
    LaunchedEffect(vazio, t.naFrente) { if (!t.naFrente) return@LaunchedEffect; if (vazio) { delay(200); casca.espia(Humor.DORMINDO, fica = true) } else casca.semBichinho() }

    val cadaUm: @Composable LazyItemScope.() -> Modifier = { (if (anima) animado() else Modifier).graphicsLayer { translationX = lado.value * 14.dp.toPx(); alpha = 1f - abs(lado.value) } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), lista, margensDaTela(true)) {
            item("título", "título") { TituloDaArea("Notas", Modifier.padding(end = 104.dp)) }
            if (c.grupos.isEmpty()) item("respiro", "respiro") { Spacer(Modifier.height(16.dp)) }
            else item("grupos", "grupos") {
                Row(Modifier.fuga(24.dp).fillMaxWidth().padding(top = 8.dp, bottom = 12.dp).naoPuxaMenu().horizontalScroll(fs).padding(start = 14.dp, end = 24.dp)) {
                    for ((id, nome) in filtrosDe(c)) key(id) { NomeDoGrupo(nome, id == c.filtro, Modifier.onPlaced { val x = it.positionInParent().x.roundToInt(); larguras[id] = x..(x + it.size.width) }, c.grupo(id)?.let { g -> { gm = g; larguras[id]?.let { r -> doGrupo.abre(lugarDoGrupo(lista, r, fs.value, dens.density)) } } }) { filtra(id) } }
                    BotaoIcone(Icone.dotsThree, "Arrumar os grupos", Modifier.prende(tresPontos), 22.dp, Cor.t2) { tresPontos.abre() }
                }
            }
            if (c.carregando) {
                item("ep", "esqueleto") { Row(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(12.dp)) { repeat(2) { Spacer(Modifier.weight(1f).height(158.dp).background(Cor.bu, Forma.balao)) } } }
                item("es", "esqueleto") { Esqueleto(5, altura = 66.dp) }; return@LazyColumn
            }
            if (vazio) item("nada", "nada") { val (a, b) = textoDeNada(c, false); Column(Modifier.padding(top = 96.dp)) { T(a, estilo = Letra.t1); T(b, Modifier.padding(top = 6.dp), cor = Cor.t2) } }
            if (fixas.isNotEmpty()) item("papéis", "papéis") { Papeis(fixas, cadaUm().padding(bottom = 16.dp)) { n -> val s = saida(n.id, 24.dp); PapelDaNota(n, c, Modifier.abreNota(s, n, 24.dp, 0.dp, { segura(n, s) }) { abre(n.id) }) { s.titulo = it } } }
            items(itens.size, { itens[it].chave }, { itens[it].tipo }) { i ->
                val p = itens[i]; val n = p.nota
                if (n == null) S(p.nome, cadaUm().padding(top = if (i > 0) 26.dp else if (fixas.isEmpty()) 8.dp else 10.dp, bottom = 4.dp).semantics { heading() }, estilo = Letra.sForte)
                else { val s = saida(n.id, 20.dp); LinhaDaNota(n, c, cadaUm().abreNota(s, n, 20.dp, 12.dp, { segura(n, s) }) { abre(n.id) }, luz = n.id in novas) { s.titulo = it } }
            }
        }
        Puxador(lista, itens, 2 + if (fixas.isEmpty()) 0 else 1)
    }

    /* ---------- menus ---------- */
    val arruma = Op(Icone.folderSimple, "Arrumar os grupos") { casca.arrumaGrupos(viva) }
    mais.Itens(listOf(Op(Icone.notePencil, "Nova nota") { nova("") }, Op(Icone.checkSquare, "Nova lista") { nova("- [ ] ") }, Op(Icone.image, "Foto") { foto() }, null, Op(Icone.folderPlus, "Novo grupo") { novoGrupo() }) + if (c.grupos.isEmpty()) emptyList() else listOf(arruma), "Anotar", cima = true, esquerda = true)
    tresPontos.Itens(listOf(Op(Icone.folderPlus, "Novo grupo") { novoGrupo() }, arruma), "Grupos")
    doGrupo.Itens(gm?.let { g -> listOf(Op(Icone.pencilSimple, "Mudar o nome") { casca.renomeiaGrupo(viva, g) }, Op(Icone.dotsSixVertical, "Arrumar a ordem") { casca.arrumaGrupos(viva) }, Op(Icone.trash, "Apagar o grupo") { casca.apagaGrupo(viva, g); vibra(Vibra.MEDIO) }) }.orEmpty(), "Grupo", esquerda = true)
    daNota.Itens(nm?.let(c::nota)?.let { n -> opcoesDaNota(casca, viva, n, vibra) { casca.apagaNota(viva, n.id, vibra) } }.orEmpty(), "Opções da nota")
}

@Composable private fun NomeDoGrupo(nome: String, on: Boolean, modifier: Modifier, aoSegurar: (() -> Unit)?, aoTocar: () -> Unit) {
    val cor by animateColorAsState(if (on) Cor.tx else Cor.t2, some(), label = "cor")
    Box(modifier.semantics { selected = on }.toque(nome, aoSegurar = aoSegurar, aoTocar = aoTocar).heightIn(min = 48.dp).padding(horizontal = 10.dp), Alignment.Center) { T(nome, estilo = if (on) Letra.forte else Letra.texto, cor = cor, linhas = 1) }
}
/** Onde está, na tela, o nome de grupo que ele segurou. */
private fun lugarDoGrupo(l: LazyListState, r: IntRange, rolado: Int, d: Float): Rect { val y = (l.layoutInfo.visibleItemsInfo.find { it.key == "grupos" }?.offset ?: 0) + l.layoutInfo.beforeContentPadding + 8 * d; return Rect((r.first - rolado).toFloat(), y, (r.last - rolado).toFloat(), y + 48 * d) }
/** Sai da margem dos dois lados. */
internal fun Modifier.fuga(m: Dp): Modifier = layout { x, k -> val f = m.roundToPx(); val l = k.maxWidth + 2 * f; val p = x.measure(k.copy(minWidth = l, maxWidth = l)); layout(k.maxWidth, p.height) { p.place(-f, 0) } }

/* ---------- o puxador do lado: só ao rolar uma lista comprida, leva direto ao mês ---------- */
@Composable private fun BoxScope.Puxador(lista: LazyListState, itens: List<Peca>, antes: Int) {
    val d = LocalDensity.current; val vibra = vibrador(); val e = rememberCoroutineScope(); val topo = topoDaTela(); var alto by remember { mutableIntStateOf(0) }; val info = { lista.layoutInfo }
    val comprida by remember(itens) { derivedStateOf { itens.size > 30 && info().visibleItemsInfo.size * 4 < itens.size } }; var na by remember { mutableStateOf(false) }; var y by remember { mutableFloatStateOf(0f) }; var visto by remember { mutableStateOf(false) }; if (!comprida) return
    val secoes = remember(itens) { var s = ""; itens.map { p -> if (p.nota == null) s = p.nome; s } }; val fim = with(d) { (alto - (topo + 276.dp).roundToPx()).coerceAtLeast(1) }.toFloat()
    // a posição em itens, com fração: as linhas têm a mesma altura, e assim o puxador acompanha sem medir a lista toda
    fun onde(): Float { val v = info().visibleItemsInfo; val p = v.firstOrNull() ?: return 0f; val x = lista.firstVisibleItemIndex + lista.firstVisibleItemScrollOffset / p.size.coerceAtLeast(1).toFloat(); return (x / (info().totalItemsCount - v.size + 1).coerceAtLeast(1)).coerceIn(0f, 1f) }
    LaunchedEffect(lista, fim) { snapshotFlow { lista.firstVisibleItemIndex to lista.firstVisibleItemScrollOffset }.collect { if (!na) y = onde() * fim } }
    LaunchedEffect(lista.isScrollInProgress, na) { if (lista.isScrollInProgress || na) visto = true else { delay(1100); visto = false } }
    val a by animateFloatAsState(if (visto) 1f else 0f, muda(220), label = "puxador"); val b by animateFloatAsState(if (na) 1f else 0f, some(), label = "na mão"); val t2 = Cor.t2; val tx = Cor.tx
    val nome by remember(itens) { derivedStateOf { secoes[(lista.firstVisibleItemIndex + 1 - antes).coerceIn(0, itens.size - 1)] } }; LaunchedEffect(nome) { if (na) vibra(Vibra.LEVE) }
    fun leva(q: Float) { y = q; val ate = q / fim * (info().totalItemsCount - info().visibleItemsInfo.size + 1); val i = floor(ate).toInt(); val h = info().visibleItemsInfo.find { it.index == i }?.size ?: with(d) { 66.dp.roundToPx() }; e.launch { lista.scrollToItem(i, ((ate - i) * h).toInt()) } }
    val puxa = Modifier.naoPuxaMenu().pointerInput(itens, fim) { awaitEachGesture {
        val p = awaitFirstDown(); p.consume(); na = true; vibra(Vibra.LEVE); var z = y
        while (true) { val c = awaitPointerEvent().changes.find { it.id == p.id } ?: break; if (!c.pressed) { c.consume(); break }; z += c.positionChange().y; c.consume(); leva(z.coerceIn(0f, fim)) }
        na = false
    } }
    Box(Modifier.matchParentSize().onSizeChanged { alto = it.height }) {
        Box(Modifier.align(Alignment.TopEnd).padding(top = topo + 110.dp).offset { IntOffset(0, y.roundToInt()) }.graphicsLayer { alpha = a }.size(48.dp, 56.dp).then(if (visto) puxa else Modifier).clearAndSetSemantics { }
            .drawBehind { val w = entre(5f, 9f, b).dp.toPx(); drawRoundRect(lerp(t2, tx, b), Offset(size.width - 5.dp.toPx() - w, 6.dp.toPx()), Size(w, 44.dp.toPx()), CornerRadius(w / 2)) }) {
            if (b > 0f) Box(Modifier.layout { m, _ -> val p = m.measure(Constraints()); layout(0, 0) { p.placeWithLayer(18.dp.roundToPx() - p.width, 4.dp.roundToPx()) { alpha = b; translationX = (1 - b) * 8.dp.toPx(); val s = entre(.96f, 1f, b); scaleX = s; scaleY = s; transformOrigin = TransformOrigin(1f, .5f) } } }
                .background(tx, Forma.pilula).height(48.dp).padding(horizontal = 20.dp), Alignment.Center) { T(nome, estilo = Letra.forte, cor = Cor.bg, linhas = 1) }
        }
    }
}

/* ---------- busca: o que achou fica perto do dedo, com o trecho ---------- */
@Composable internal fun BuscaNoCelular(t: TelaViva) {
    val c = oCaderno(); val viva = c.viva; val casca = t.casca; val lista = rememberLazyListState(); t.UsaCaixa(Caixa("Procurar nas notas", simples = true))
    LaunchedEffect(Unit) { snapshotFlow { t.assentada }.collect { if (it && t.escrito.text.isEmpty()) t.focaCaixa() } }
    val q = t.escrito.text.toString().trim(); val r = remember(c.notas, q) { procurarNotas(c.notas, q).take(40) }; val saidas = remember { HashMap<String, SaiuDe>() }; LaunchedEffect(q) { lista.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize().imePadding(), lista, PaddingValues(24.dp, topoDaTela() + 62.dp, 24.dp, rodape() + 84.dp), reverseLayout = true) {
        if (q.isEmpty()) { if (viva.procuradas.isNotEmpty()) item("antes") { Column { S("Procurados há pouco", Modifier.padding(bottom = 4.dp), estilo = Letra.sForte); for (x in viva.procuradas) LinhaCom(x, Icone.clockClockwise) { t.escreve(x) } } } }
        else if (r.isEmpty()) item("nada") { T("Nada com “$q”.", Modifier.padding(bottom = 24.dp).semantics { liveRegion = LiveRegionMode.Polite }, Letra.t1) }
        else items(r.size, { r[it].nota.id }, { "nota" }) { i ->
            val a = r[i]; val s = saidas.getOrPut(a.nota.id) { SaiuDe(Origem(20.dp)) }
            LinhaDaNota(a.nota, c, Modifier.origem(s.origem).toqueLinha(a.nota.titulo) { viva.procurou(q); viva.saiuDe = s; casca.ir("notas/nota", "id" to a.nota.id, "q" to q, de = s.origem) }, q = q, trecho = a.trecho) { s.titulo = it }
        }
    }
}
