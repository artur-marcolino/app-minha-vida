package app.minhavida.novo.notas

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlin.math.roundToInt

/* Notas no computador: a lista, a nota no meio e, com lugar, outra ao lado. O que cada gesto faz está em NotasNoPc.kt. Medidas do protótipo (notas/area.css), em dp. */

@Composable internal fun NotasNoComputador(t: TelaViva) {
    val e = rememberCoroutineScope(); val s = remember { NotasNoPc(t, e) }; val c = oCaderno(); s.cad = c; s.larg = t.largura.value; val casca = t.casca; val ln = Cor.ln; val pl = Cor.pl; val dens = LocalDensity.current.density
    if (s.paineis.isEmpty()) { val abre = t.txt("abre"); val nova = t.txt("nova"); s.paineis += PainelPc(abre.ifEmpty { if (nova.isEmpty()) c.vistas.firstOrNull()?.id.orEmpty() else nova }.ifEmpty { null }).also { it.nova = nova.isNotEmpty() && abre.isEmpty(); it.grupo = t.txt("g").ifEmpty { c.grupoNovo }; it.q = t.txt("q") } }
    LaunchedEffect(s.cabe2) { s.aperta() }; LaunchedEffect(Unit) { c.viva.arrumar(); delay(60); if (s.paineis.none { it.nova }) s.foca() }
    // chegou do servidor pela primeira vez, ou a nota aberta deixou de existir por fora
    LaunchedEffect(c.notas) { val p = s.paineis[0]; if (p.id == null && c.notas.isNotEmpty() && s.paineis.size == 1) c.vistas.firstOrNull()?.let { s.abre(it.id) } }
    t.UsaCaixa(null); t.AoVoltar(s.mao != null || s.paineis.any { it.noPapel } || s.buscando || s.paineis.size > 1) { if (s.mao != null) s.larga() else if (s.paineis.any { it.noPapel }) { s.paineis.forEach { it.folha?.ed?.guarda() }; s.foca() } else if (s.buscando) s.fechaBusca() else s.fecha(s.paineis[1]); true }
    val escreve = { s.naBusca || s.paineis.any { it.noPapel || it.naCaixa } }; var eu by remember { mutableStateOf<LayoutCoordinates?>(null) }

    CompositionLocalProvider(LocalTinta provides Cor.tx) { Box(Modifier.fillMaxSize().onPlaced { eu = it }) {
        Row(Modifier.fillMaxSize().onKeyEvent { x -> if (x.type == KeyEventType.KeyDown && !escreve() && casca.folhaAtual == null) s.tecla(x) else false }) {
            Column(Modifier.padding(top = 12.dp, bottom = 24.dp).width(s.larguraDaLista.dp).fillMaxHeight().drawBehind { drawRect(ln, Offset(size.width - density, 0f), Size(density, size.height)) }.focusRequester(s.foco).focusable().levaNota(s) { eu }) { AltoDaLista(s, c); ListaDoPc(s, c, Modifier.weight(1f)) }
            Row(Modifier.weight(1f).fillMaxHeight().onPlaced { s.direita = it }.drawWithContent { drawContent(); if (s.mao?.alvo == NotaNaMao.AO_LADO) drawRect(pl, Offset(density, density), Size(size.width - 2 * density, size.height - 2 * density), style = Stroke(2 * density)) }) {
                s.paineis.forEachIndexed { i, p -> key(p) { Box(Modifier.weight(1f).fillMaxHeight().then(if (i > 0) Modifier.drawBehind { drawRect(ln, Offset.Zero, Size(density, size.height)) } else Modifier).graphicsLayer { val k = p.entra.value; alpha = k; translationX = (1 - k) * 24.dp.toPx() + p.anda.value * density }) { Painel(s, p, i, c) } } }
            }
        }
        s.mao?.let { m -> val o = eu?.takeIf { it.isAttached }?.windowToLocal(m.onde) ?: Offset.Zero; Box(Modifier.offset { IntOffset((o.x + 10 * dens).roundToInt(), (o.y + 8 * dens).roundToInt()) }.widthIn(max = 260.dp).shadow(14.dp, RoundedCornerShape(16.dp)).background(Cor.sf, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 10.dp)) { T(m.titulo, estilo = Letra.forte.copy(lineHeight = 24.sp), linhas = 1) } }
    } }
    t.RecebeArquivos("Solte para pôr na nota", "Imagem", Icone.image) { l -> val f = s.paineis.getOrNull(s.em)?.folha; if (f == null) casca.aviso("Abra uma nota primeiro") else c.viva.mv.escopo.launch { for (u in l) { val b = c.viva.lerUri(u); if (b == null) casca.aviso("Não consegui ler esta imagem.") else f.poeFoto(b) } } }
}

/* ---------- a lista ---------- */
@Composable private fun AltoDaLista(s: NotasNoPc, c: Caderno) = Column(Modifier.padding(start = 28.dp, end = 20.dp, top = 10.dp)) {
    val dono = remember { Origem(22.dp) }
    Row(verticalAlignment = Alignment.CenterVertically) { T("Notas", Modifier.weight(1f).semantics { heading() }, Letra.h, linhas = 1); BotaoPc(Icone.magnifyingGlass, "Buscar nas notas", tecla = "/", tamanho = 20.dp, cor = Cor.t2) { if (s.buscando) s.fechaBusca() else s.abreBusca() }; BotaoPc(Icone.notePencil, "Nova nota", tecla = "N", tamanho = 20.dp, cor = Cor.t2) { s.nova() } }
    if (s.buscando) CampoDeBusca(s) else if (c.grupos.isEmpty()) Spacer(Modifier.height(14.dp)) else Row(Modifier.padding(vertical = 10.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        val rola = rememberScrollState(); Row(Modifier.weight(1f).offset((-4).dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - 26.dp.toPx(), size.width), blendMode = BlendMode.DstIn) }.horizontalScroll(rola).padding(end = 18.dp)) {
            for ((id, nome) in filtrosDe(c)) key(id) { NomeNoPc(s, id, nome, id == c.filtro, c.grupo(id)) } }
        BotaoPc(Icone.dotsThree, "Grupos", Modifier.origem(dono), tamanho = 20.dp, cor = Cor.t2) { s.menuDosGrupos(dono) }
    }
}
@Composable private fun NomeNoPc(s: NotasNoPc, id: String, nome: String, on: Boolean, g: JsonObject?) {
    val alvo = s.mao?.alvo == id && id.isNotEmpty(); val cor by animateColorAsState(if (on || alvo) Cor.tx else Cor.t2, some(), label = "cor"); DisposableEffect(id) { onDispose { s.nomes -= id } }
    Box(Modifier.onPlaced { s.nomes[id] = it }.then(if (alvo) Modifier.background(Cor.bu, Forma.pilula) else Modifier).semantics { selected = on }.then(if (g != null) Modifier.aoBotaoDireito { s.menuDoGrupo(g) } else Modifier).toquePc(nome) { s.viva.filtra(id); s.escopo.launch { s.lista.scrollToItem(0) }; s.foca() }.height(44.dp).padding(horizontal = 10.dp), Alignment.Center) { T(nome, estilo = if (on) Letra.forte else Letra.texto, cor = cor, linhas = 1) }
}
@Composable private fun CampoDeBusca(s: NotasNoPc) = Row(Modifier.padding(vertical = 12.dp).onFocusEvent { s.naBusca = it.hasFocus }.solta(Forma.pilula).height(44.dp).padding(start = 16.dp, end = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    Ic(Icone.magnifyingGlass, 20.dp, Cor.t2)
    BasicTextField(s.busca, Modifier.weight(1f).focusRequester(s.focoDaBusca).semantics { contentDescription = "Procurar nas notas" }.onPreviewKeyEvent { x -> if (x.type != KeyEventType.KeyDown) false else when (x.key) { Key.DirectionDown -> { s.anda(1); true }; Key.DirectionUp -> { s.anda(-1); true }; Key.Enter, Key.NumPadEnter -> { val l = s.ordem(); if (s.sel !in l) l.firstOrNull()?.let { s.abre(it, q = s.q) }; true }; Key.Escape -> { s.fechaBusca(); true }; else -> false } },
        textStyle = Letra.texto.copy(color = Cor.tx), cursorBrush = SolidColor(Cor.ac), lineLimits = TextFieldLineLimits.SingleLine, decorator = { d -> if (s.busca.text.isEmpty()) T("Procurar nas notas", cor = Cor.t2, linhas = 1); d() })
    BotaoPc(Icone.x, "Fechar a busca", tecla = "Esc", tamanho = 18.dp, cor = Cor.t2) { s.fechaBusca() }
}
private class Item(val chave: String, val nota: JsonObject?, val nome: String, val trecho: String = "")
@Composable private fun ListaDoPc(s: NotasNoPc, c: Caderno, modifier: Modifier) {
    val q = s.q; val achadas = remember(c.notas, q) { if (q.isEmpty()) null else procurarNotas(c.notas, q).take(60).map { Item(it.nota.id, it.nota, "", it.trecho) } }; val fixas = remember(c.vistas, q) { if (q.isEmpty()) c.vistas.filter { it.sim("pinned") } else emptyList() }
    val itens = achadas ?: remember(c.vistas, c.hoje) { val r = c.vistas.filter { !it.sim("pinned") }; var u = ""; buildList { for (n in r) { if (r.size > 14) { val x = secaoPorMes(n.longo("updated"), c.hoje); if (x != u) { add(Item("s:$x", null, x)); u = x } }; add(Item(n.id, n, "")) } } }
    val antes = if (fixas.isEmpty()) 0 else 1; SideEffect { s.indices = itens.withIndex().filter { it.value.nota != null }.associate { it.value.chave to it.index + antes } + fixas.associate { it.id to 0 } }
    // trocar de grupo ou procurar só esmaece; as linhas andam quando a própria lista muda
    val chave = c.filtro + "|" + q; var firme by remember { mutableStateOf(chave) }; val some = remember { Animatable(1f) }; LaunchedEffect(chave) { if (chave != firme) { if (!s.seco() && q.isEmpty()) { some.snapTo(0f); some.animateTo(1f, some(140)) }; delay(100); firme = chave } }
    val vivo = firme == chave && !s.seco() && c.notas.size < 60; val cada: @Composable LazyItemScope.() -> Modifier = { if (vivo) animado() else Modifier }
    LazyColumn(modifier.fillMaxWidth().aoBotaoDireito { s.menuDoVazio() }.graphicsLayer { alpha = some.value }, s.lista, PaddingValues(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 40.dp)) {
        if (c.carregando) { item { Esqueleto(6, altura = 62.dp) }; return@LazyColumn }
        if (itens.isEmpty() && fixas.isEmpty()) item("nada") { val (a, b) = if (q.isNotEmpty()) "Nada com “$q”." to "" else textoDeNada(c, true); Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 60.dp)) { T(a, estilo = Letra.t1); if (b.isNotEmpty()) T(b, Modifier.padding(top = 6.dp), cor = Cor.t2) } }
        if (fixas.isNotEmpty()) item("papéis", "papéis") { Papeis(fixas, cada().padding(bottom = 18.dp), 2) { n -> PapelDaNota(n, c, Modifier.linhaDoPc(s, n, 24.dp), s.sel == n.id) } }
        items(itens.size, { itens[it].chave }, { if (itens[it].nota == null) "seção" else "nota" }) { i -> val x = itens[i]; val n = x.nota
            if (n == null) S(x.nome, cada().padding(start = 8.dp, end = 8.dp, top = if (i > 0) 26.dp else 8.dp, bottom = 4.dp).semantics { heading() }, estilo = Letra.sForte)
            else { val on = s.sel == n.id; Box(cada().then(if (on) Modifier.background(Cor.bu, RoundedCornerShape(16.dp)) else Modifier).linhaDoPc(s, n, 16.dp).padding(horizontal = 8.dp)) { LinhaDaNota(n, c, sel = on, q = q, trecho = x.trecho) } } }
    }
}
/** Clicar abre, com Alt ou Ctrl abre ao lado, o botão direito dá as opções. */
@Composable private fun Modifier.linhaDoPc(s: NotasNoPc, n: JsonObject, canto: Dp): Modifier { DisposableEffect(n.id) { onDispose { s.linhas -= n.id } }; val naMao = s.mao?.id == n.id
    return onPlaced { s.linhas[n.id] = it }.graphicsLayer { alpha = if (naMao) .4f else 1f }.semantics { selected = s.sel == n.id }.aoBotaoDireito { s.cad.nota(n.id)?.let { s.menuDaNota(it) } }.toquePc(n.titulo, canto, .985f) { val z = s.c.mesa; s.abre(n.id, z?.comAlt == true || z?.comCtrl == true, s.q); if (!s.naBusca) s.foca() } }
/** Com o botão esquerdo, puxar uma nota mais de 7 a leva até um grupo ou para o lado. */
private fun Modifier.levaNota(s: NotasNoPc, eu: () -> LayoutCoordinates?): Modifier { var aqui: LayoutCoordinates? = null
    return onPlaced { aqui = it }.pointerInput(s) { awaitEachGesture {
        val d = awaitFirstDown(false, PointerEventPass.Initial); if (d.type != PointerType.Mouse || !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
        val janela = { p: Offset -> aqui?.takeIf { it.isAttached }?.localToWindow(p) ?: p }; val id = s.notaEm(janela(d.position)) ?: return@awaitEachGesture; var pegou = false
        while (true) {
            val c = awaitPointerEvent(PointerEventPass.Initial).changes.find { it.id == d.id } ?: break
            if (!c.pressed) { if (pegou) { c.consume(); s.solta() }; break }
            if (!pegou && (c.position - d.position).getDistance() > 7.dp.toPx()) { pegou = true; s.pega(id) }
            if (pegou) { c.consume(); s.leva(janela(c.position)) }
        }
    } }
}

/* ---------- uma nota ---------- */
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun Painel(s: NotasNoPc, p: PainelPc, i: Int, c: Caderno) {
    val id = p.id; if (id == null) { NadaAberto(s, c); return }
    key(id) {
        val f = rememberFolha(s.c, id, p.nova, p.grupo, p.corpo, true); DisposableEffect(f) { p.folha = f; onDispose { if (p.folha === f) p.folha = null } }; val n = c.nota(id); val prop = c.proposta(id); val dens = LocalDensity.current; val ultimo = i == s.paineis.size - 1
        val noTexto by f.doTexto.collectIsFocusedAsState(); TeclasAntesDaCasca(noTexto && s.c.folhaAtual == null, { f.negrito() }) { !f.e.sel.collapsed && run { f.link(); true } }
        val foto = pegaFoto(s.c, c.viva) { b -> c.viva.mv.escopo.launch { f.poeFoto(b) } }; RespostaDoPedido(p.campo, s.c, f) { p.semRede = true }; LaunchedEffect(c.semRede) { if (!c.semRede) p.semRede = false }
        // apagada por fora com ela aberta: o texto continua aqui até ele decidir; sem resposta, vai para a vizinha
        val sumiu = n == null && !f.ed.apagada && (f.ed.existiu || !p.nova) && !c.carregando
        LaunchedEffect(sumiu) { if (sumiu) { if (!f.ed.existiu) { p.id = c.vistas.firstOrNull()?.id } else s.c.aviso("Esta nota foi apagada em outro aparelho", "Manter", 9000, aoSair = { if (p.id == id) { f.ed.apagada = true; if (s.paineis.size > 1) s.fecha(p) else p.id = c.vistas.firstOrNull()?.id } }) { f.ed.mantem(); s.c.aviso("Ela voltou para os dois") } } }
        val a = remember { Animatable(if (s.seco()) 1f else 0f) }; LaunchedEffect(Unit) { a.animateTo(1f, some(120)) }
        LaunchedEffect(Unit) { if (p.nova && !f.ed.existiu) { delay(40); if (p.corpo.isEmpty()) runCatching { f.noTitulo.requestFocus() } else f.foca(true) } else f.ed.conflitos().firstOrNull()?.let { k -> delay(120); val l = f.e.corpo.linhas.indexOfFirst { it.cru == k.a + "\n" + k.b }; if (l >= 0) f.mostraLinha(l) } }; LaunchedEffect(p.q) { if (p.q.isNotEmpty()) f.acha(p.q) }
        f.folgaDeCima = with(dens) { 24.dp.toPx() }; f.folgaDeBaixo = with(dens) { 120.dp.toPx() }; val parado = remember { object : BringIntoViewSpec { override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f } }

        Box(Modifier.fillMaxSize().pointerInput(p) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); if (e.type == PointerEventType.Press) s.paineis.indexOf(p).let { if (it >= 0) s.em = it } } } }) {
            Column(Modifier.fillMaxSize()) {
                BarraDaNota(s, p, f, n, foto, ultimo)
                CompositionLocalProvider(LocalBringIntoViewSpec provides parado) { Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { f.janela = it.height }.verticalScroll(f.rola).graphicsLayer { alpha = a.value }, Alignment.TopCenter) {
                    Box(Modifier.fillMaxWidth().heightIn(min = (s.t.altura - 58.dp).coerceAtLeast(0.dp)).noVazio { if (f.viva.proposta(id) == null) f.foca(true) }.onPlaced { f.pagina = it }.padding(start = 32.dp, end = 32.dp, top = 14.dp, bottom = 130.dp), Alignment.TopCenter) {
                        PapelAberto(f, c, Modifier.widthIn(max = 620.dp).fillMaxWidth().onFocusEvent { p.noPapel = it.hasFocus }) { x -> teclasDaNota(f, x) } } } }
            }
            val modo = when { prop != null -> modoDaProposta(prop, { f.recusa(prop) }) { f.aceita(prop) }; c.viva.pedidos[id] != null -> modoPedindo { c.viva.desiste(id) }; else -> null }
            Box(Modifier.align(Alignment.BottomCenter).padding(start = 32.dp, end = 32.dp, bottom = 24.dp).widthIn(max = 560.dp).fillMaxWidth().onFocusEvent { p.naCaixa = it.hasFocus }) { CaixaPc(s.t, Caixa("Pedir algo sobre a nota", { x -> f.pede(x) { p.semRede = true } }, campo = p.campo, modo = modo, linha = if (p.semRede && c.semRede) LinhaCaixa("Sem conexão. Ela lê quando voltar", "Tentar") { c.viva.mv.sincronizarLogo(0) } else null)) }
        }
    }
}
@Composable private fun BarraDaNota(s: NotasNoPc, p: PainelPc, f: Folha, n: JsonObject?, foto: () -> Unit, ultimo: Boolean) {
    val e = f.e; val t = if (p.noPapel && f.focado) e.tipo else null; val fixa = n?.sim("pinned") == true; val mais = remember { Origem(22.dp) }; val t2 = Cor.t2
    // o clique na barra tira o cursor do texto; quem formata devolve
    Row(Modifier.padding(top = 8.dp).fillMaxWidth().height(50.dp).padding(start = 24.dp, end = if (ultimo) 112.dp else 24.dp), Arrangement.spacedBy(2.dp, Alignment.End), Alignment.CenterVertically) {
        @Composable fun B(i: Ph, nome: String, on: Boolean = false, tecla: String = "", m: Modifier = Modifier, a: () -> Unit) = BotaoPc(i, nome, m, tecla, 20.dp, cor = if (on) Cor.tx else t2, aoTocar = a)
        B(Icone.textH, "Título", t == Tipo.H, "Ctrl+Shift+7") { f.formata(Tipo.H) }; B(Icone.listBullets, "Lista", t == Tipo.LI, "Ctrl+Shift+8") { f.formata(Tipo.LI) }; B(Icone.checkSquare, "Caixa de marcar", t == Tipo.CX, "Ctrl+Shift+9") { f.formata(Tipo.CX) }; B(Icone.listNumbers, "Lista numerada", t == Tipo.OL) { f.formata(Tipo.OL) }
        B(Icone.textB, "Negrito", t != null && e.emNegrito, "Ctrl+B") { f.negrito() }; B(Icone.link, "Link", tecla = "Ctrl+K") { f.link() }; B(Icone.image, "Imagem") { foto() }; Spacer(Modifier.width(14.dp))
        if (n != null) { BotaoPc(Icone.pushPin, if (fixa) "Tirar das fixadas" else "Fixar", tecla = "P", tamanho = 20.dp, marcado = fixa, cor = if (fixa) Cor.tx else t2) { s.viva.fixa(n) }; B(Icone.dotsThree, "Opções da nota", m = Modifier.origem(mais)) { s.menuDaNota(n, true, mais) } }
        if (s.paineis.size > 1) B(Icone.x, "Fechar esta nota", tecla = "Esc") { s.fecha(p) }
    }
}
@Composable private fun NadaAberto(s: NotasNoPc, c: Caderno) { if (c.carregando) { Box(Modifier.fillMaxSize().padding(top = 72.dp, start = 32.dp, end = 32.dp), Alignment.TopCenter) { Esqueleto(4, Modifier.widthIn(max = 620.dp), 60.dp) }; return }
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Bichinho(Humor.DORMINDO, 96.dp); if (c.notas.isNotEmpty()) T("Nenhuma nota aberta", cor = Cor.t2); Botao(if (c.notas.isEmpty()) "Escrever a primeira" else "Nova nota", { s.nova() }) } }

/* ---------- teclado ---------- */
/** Dentro do texto: os formatos de linha. Ctrl B e Ctrl K vêm por TeclasAntesDaCasca; o resto está em TextoDaNota. */
private fun teclasDaNota(f: Folha, x: KeyEvent): Boolean { if (x.type != KeyEventType.KeyDown || !(x.isCtrlPressed || x.isMetaPressed)) return false
    if (x.isShiftPressed || x.isAltPressed) { val t = when (x.key) { Key.Seven -> Tipo.H; Key.Eight -> Tipo.LI; Key.Nine -> Tipo.CX; else -> return false }; f.formata(t); return true }
    return false }
/** Com o cursor fora de qualquer campo. */
private fun NotasNoPc.tecla(x: KeyEvent): Boolean { if (x.isCtrlPressed || x.isMetaPressed) return false; val id = sel; val n = id?.let(cad::nota)
    if (x.key == Key.Enter || x.key == Key.NumPadEnter) { if (x.isAltPressed) { val l = ordem(); l.getOrNull(l.indexOf(id) + 1)?.let { abre(it, true) } } else if (id != null) paineis[em].folha?.foca(true) else nova(); return true }
    if (x.isAltPressed) return false
    when (x.key) { Key.N -> nova(); Key.DirectionDown -> anda(1); Key.DirectionUp -> anda(-1); Key.MoveHome -> anda(-100000); Key.MoveEnd -> anda(100000); Key.P -> if (n != null) viva.fixa(n); Key.G -> if (n != null) c.escolheGrupo(viva, n.id); Key.Delete -> if (n != null) apaga(n.id)
        else -> when (x.utf16CodePoint) { '/'.code -> abreBusca(); '?'.code -> c.atalhosDasNotas(); else -> return if (x.key == Key.Slash) { if (x.isShiftPressed) c.atalhosDasNotas() else abreBusca(); true } else false } }
    return true }
private val ATALHOS = listOf("N" to "Nova nota", "/" to "Buscar nas notas", "↑+↓" to "Andar pela lista", "Enter" to "Escrever na nota", "Alt+Enter" to "Abrir a próxima ao lado", "P" to "Fixar", "G" to "Mudar de grupo", "Del" to "Apagar", "Ctrl+B" to "Negrito", "Ctrl+I" to "Itálico", "Ctrl+K" to "Link no texto marcado", "Ctrl+Shift+7" to "Título", "Ctrl+Shift+8" to "Lista", "Ctrl+Shift+9" to "Caixa de marcar", "Tab" to "Recuar o item da lista", "Ctrl+Z" to "Desfazer", "Esc" to "Sair do texto ou da busca")
internal fun Casca.atalhosDasNotas() { folha("Atalhos das Notas", larguraPc = 460.dp) { T("Atalhos das Notas", Modifier.padding(bottom = 12.dp), Letra.t1); for ((k, x) in ATALHOS) Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(172.dp)) { Teclas(k) }; T(x, linhas = 1) }; S("No texto, “- ” vira lista, “[] ” vira caixa e “# ” vira título.", Modifier.padding(top = 16.dp)) } }
