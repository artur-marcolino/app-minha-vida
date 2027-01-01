package app.minhavida.novo.mesa

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.*
import app.minhavida.novo.quadro.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*
import androidx.compose.foundation.lazy.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.minhavida.novo.pc.*
import androidx.compose.foundation.text.input.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.font.FontWeight
import kotlinx.serialization.json.JsonObject

/* A lista da Mesa do computador: quatro ícones, a busca e uma entrada por conversa. Regras: maquete mesa-pc, regras/COLUNA-DA-ESQUERDA.md. */

/** Agentes, Arquivos, Agenda e Respostas. O número é do que ele ainda não abriu; em Agentes, de quem trabalha, e o ponto diz que há pronto novo. mesa: na janela estreita, o quinto abre o que espera por ele e as peças. */
@Composable internal fun IconesNoPc(b: Bancada, modifier: Modifier = Modifier, mesa: Boolean = false) = BoxWithConstraints(modifier.fillMaxWidth()) { val lei = b.lei; val d = LocalDensity.current; val pl = Cor.pl; val ac = Cor.ac; val quantos = if (mesa) 5 else 4; val cabe = maxWidth.value / (quantos * 80f)
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(max(1f, cabe)))) { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        @Composable fun Um(nome: String, icone: Ph, n: Int, ponto: Color, aceso: Boolean, dito: String, aoTocar: () -> Unit) = Column(Modifier.weight(1f).heightIn(min = 62.dp).then(if (aceso) Modifier.background(Cor.bu, RoundedCornerShape(18.dp)) else Modifier).toquePc(dito, 18.dp, cor = Cor.bu, aoTocar = aoTocar).semantics { selected = aceso }.padding(vertical = 6.dp), Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Row(Modifier.height(23.dp).drawBehind { if (ponto != Color.Transparent) drawCircle(ponto, 4.dp.toPx(), Offset(size.width + 6.dp.toPx(), 3.dp.toPx())) }, Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { Ic(icone, 23.dp, pl); if (n > 0) T("$n", estilo = Letra.sForte.copy(lineHeight = 18.sp), cor = pl, linhas = 1) }
            T(nome, estilo = (if (aceso) Letra.sForte else Letra.s).copy(lineHeight = 18.sp), cor = if (aceso) Cor.tx else Cor.t2, linhas = 1) }
        for (c in Consulta.entries) key(c) { val novos = lei.contagem(c); val n = if (c == Consulta.AGENTES) lei.trabalhando().size else novos
            Um(c.nome, when (c) { Consulta.AGENTES -> Icone.robot; Consulta.ARQUIVOS -> Icone.fileText; Consulta.AGENDA -> Icone.calendarBlank; Consulta.RESPOSTAS -> Icone.chatText }, n, if (c == Consulta.AGENTES && novos > 0) pl else Color.Transparent, c in b.listas && b.busca.isEmpty() && (!mesa || b.gaveta), c.nome + (if (c == Consulta.AGENTES && n > 0) ", $n trabalhando" else "") + if (novos > 0) ", $novos ${if (c == Consulta.RESPOSTAS || c == Consulta.AGENDA) (if (novos > 1) "novas" else "nova") else if (novos > 1) "novos" else "novo"}" else "") { b.mostra(c) } }
        if (mesa) { val n = b.pedidos.size + lei.destaques.count { it.espera }; Um("Mesa", Icone.squaresFour, n, if (n > 0) ac else Color.Transparent, b.gaveta && b.listas.isEmpty(), "Abrir a mesa" + if (n > 0) ", $n ${if (n > 1) "esperam" else "espera"} você" else "") { if (b.gaveta && b.listas.isEmpty()) b.gaveta = false else { b.listas.firstOrNull()?.let { c -> b.gaveta = true; b.mostra(c) }; b.gaveta = true } } }
    } } }
@Composable internal fun BuscaNoPc(b: Bancada, modifier: Modifier = Modifier) { val foco = remember { FocusRequester() }; var dentro by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().anel(if (dentro) Cor.pl else Color.Transparent, 22.dp, 2.dp).heightIn(min = 44.dp).background(Cor.bu, CircleShape).pointerInput(Unit) { detectTapGestures { foco.requestFocus() } }.padding(start = 14.dp, end = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ic(Icone.magnifyingGlass, 20.dp, Cor.t2)
        BasicTextField(b.procura, Modifier.weight(1f).focusRequester(foco).onFocusChanged { dentro = it.isFocused }.semantics { contentDescription = "Buscar em tudo" }, textStyle = T16.copy(color = Cor.tx), cursorBrush = SolidColor(Cor.ac), lineLimits = TextFieldLineLimits.SingleLine, decorator = { x -> Box(contentAlignment = Alignment.CenterStart) { if (b.procura.text.isEmpty()) T("Buscar em tudo", estilo = T16, cor = Cor.t2, linhas = 1); x() } })
        if (b.busca.isNotEmpty()) Box(Modifier.toquePc("Limpar", cor = Cor.tr) { b.procura.clearText(); foco.requestFocus() }.size(36.dp), Alignment.Center) { Ic(Icone.x, 17.dp, Cor.t2) } } }

/* ---------- o que está numa lista, já em linhas ---------- */
private sealed interface NaColuna { val chave: String
    class Titulo(val texto: String) : NaColuna { override val chave get() = "h:$texto" }
    class Trabalha(val p: PecaDaMesa) : NaColuna { override val chave get() = "t:${p.id}" }
    class Uma(val id: String, val f: FalaDaMesa?, val p: PecaDaMesa?, val doDia: Boolean, /** as anteriores, quando é a primeira de uma conversa */ val grupo: String = "", val mais: Int = 0, val maisNovas: Int = 0, val pai: String? = null) : NaColuna { override val chave get() = id }
    class Outras(val n: Int, val conversa: String) : NaColuna { override val chave get() = "o:$conversa" }
    class Antes(val n: Int, val c: Consulta, val aberta: Boolean) : NaColuna { override val chave get() = "antes" }
    class Nada(val texto: String) : NaColuna { override val chave get() = "nada" } }
private fun nova(f: FalaDaMesa?, p: PecaDaMesa?) = f?.vista == false || p != null && contaComoNova(p)
private fun linhasDa(b: Bancada, c: Consulta, hoje: java.time.LocalDate): List<NaColuna> { val lei = b.lei; val falas = if (c == Consulta.RESPOSTAS) lei.respostas().associateBy { it.peca } else emptyMap(); val pecas = if (c == Consulta.RESPOSTAS) emptyMap() else lei.lista(c).filter { !it.espera }.associateBy { it.id }; val trab = if (c == Consulta.AGENTES) lei.trabalhando() else emptyList(); val out = ArrayList<NaColuna>()
    if (trab.isNotEmpty()) { out += NaColuna.Titulo("${trab.size} trabalhando"); trab.mapTo(out) { NaColuna.Trabalha(it) } }
    val l = listaDaMesa(falas.values.map { NaLista(it.peca, it.conversa.id, it.em, !it.vista) } + pecas.values.map { NaLista(it.id, if (c == Consulta.AGENDA) it.id else it.dono?.id ?: it.frente.ifEmpty { it.id }, it.em, contaComoNova(it)) }, hoje); if (l.vazia) { if (trab.isEmpty() && b.est.pronta) out += NaColuna.Nada("Nada por aqui ainda."); return out }
    fun entrada(e: Entrada) { val f = falas[e.primeira.id]; val p = pecas[e.primeira.id]; val todas = max(e.resto.size, (f?.aoTodo ?: 0) - 1); val k = "$c ${e.chave}"; val dia = diaDaMesa(e.primeira.em, hoje) == "Hoje"; val pai = f?.frente ?: p?.frente.orEmpty()
        out += NaColuna.Uma(e.primeira.id, f, p, dia, k, todas, e.resto.count { it.nova }); if (k in b.expandidas && todas > 0) { for (x in e.resto.take(ANTERIORES)) out += NaColuna.Uma(x.id, falas[x.id], pecas[x.id], diaDaMesa(x.em, hoje) == "Hoje", pai = pai); val sobra = todas - min(e.resto.size, ANTERIORES); if (sobra > 0) out += NaColuna.Outras(sobra, f?.conversa?.id ?: p?.dono?.id ?: "") } }
    if (l.hoje.isNotEmpty()) { out += NaColuna.Titulo(if (c == Consulta.AGENTES) "Prontos hoje" else "Hoje"); l.hoje.forEach(::entrada) }
    if (l.antes.isNotEmpty()) { val aberta = "antes $c" in b.expandidas || l.hoje.isEmpty(); if (l.hoje.isNotEmpty()) out += NaColuna.Antes(l.quantasAntes, c, aberta); if (aberta) for ((dia, es) in l.antes) { out += NaColuna.Titulo(dia); es.forEach(::entrada) } }
    return out }
private fun achadosDa(b: Bancada): List<NaColuna> { val lei = b.lei; val out = ArrayList<NaColuna>(); val q = b.busca
    for (c in Consulta.entries) { val l = if (c == Consulta.RESPOSTAS) lei.respostas().filter { f -> achaNaMesa(q, listOf(b.assunto(f), f.titulo, f.texto, f.resposta, lei.frente(f.frente)?.nome.orEmpty(), f.conversa.titulo, "resposta").joinToString(" ")) }.map { NaColuna.Uma(it.peca, it, null, false) }
        else lei.lista(c).filter { p -> achaNaMesa(q, listOf(p.diz, p.titulo, p.resumo, lei.frente(p.frente)?.nome.orEmpty(), p.dono?.titulo.orEmpty(), p.conteudo.txt("texto"), tipoDaCoisa(b, p.id), c.nome).joinToString(" ")) }.map { NaColuna.Uma(it.id, null, it, false) }; if (l.isNotEmpty()) { out += NaColuna.Titulo(c.nome); out += l } }
    return out.ifEmpty { listOf(NaColuna.Nada("Nada com “$q”.")) } }

/** c nula: o que a busca achou, em tudo. */
@Composable internal fun ListaNoPc(t: TelaViva, b: Bancada, m: MaoNoPc, c: Consulta?, modifier: Modifier = Modifier, titulo: Boolean = false, alto: Dp = 400.dp) { val hoje = hojeAgora(); val rede = b.est.rede; val falas = rede.falas; val pecas = rede.pecas; val frentes = rede.frentes; val exp = b.expandidas; val busca = b.busca; val pronta = b.est.pronta
    val l = remember(falas, pecas, frentes, exp, busca, c, hoje, pronta) { if (c == null) achadosDa(b) else linhasDa(b, c, hoje) }; val lista = rememberLazyListState(); LaunchedEffect(c, if (c == null) busca else "") { lista.scrollToItem(0) }
    LazyColumn(modifier.fillMaxHeight().somePelasPontas(14.dp, 44.dp).semantics { contentDescription = "Lista de ${c?.nome ?: "achados"}" }, lista, PaddingValues(top = if (titulo) 16.dp else 0.dp, bottom = 40.dp)) {
        if (titulo && c != null) item("titulo") { T(c.nome, Modifier.semantics { heading() }, Letra.al.copy(fontSize = 26.sp, lineHeight = 34.sp)) }
        items(l, { it.chave }, { it::class }) { x -> when (x) {
            is NaColuna.Titulo -> S(x.texto, Modifier.padding(top = 20.dp, bottom = 4.dp).semantics { heading() }, linhas = 1, estilo = S20)
            is NaColuna.Nada -> S(x.texto, Modifier.padding(top = 20.dp))
            is NaColuna.Trabalha -> QuemTrabalhaNoPc(t, b, m, x.p, alto)
            is NaColuna.Uma -> if (b.pequena && b.visita == x.id) NaPropriaLista(t, b, m, x.id, alto) else LinhaNoPc(b, m, x)
            is NaColuna.Outras -> Box(Modifier.padding(start = 32.dp, bottom = 10.dp).toquePc(null, 16.dp, cor = Cor.bu) { if (x.conversa.isNotEmpty()) b.abreConversa(x.conversa) }.heightIn(min = 32.dp).padding(horizontal = 8.dp), Alignment.CenterStart) { S("As outras ${x.n}, na conversa", linhas = 1) }
            is NaColuna.Antes -> Row(Modifier.deFora(8.dp).padding(top = 14.dp).toquePc(null, 16.dp, 1f, cor = Cor.bu) { b.expande("antes ${x.c}") }.semantics { stateDescription = if (x.aberta) "aberto" else "fechado" }.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T("Ontem e antes", Modifier.weight(1f), T16, linhas = 1); S(if (x.c == Consulta.AGENDA) "${x.n}" else "${x.n} ${if (x.n > 1) "conversas" else "conversa"}", linhas = 1); Ic(if (x.aberta) Icone.caretDown else Icone.caretRight, 14.dp, Cor.t2) }
        } } } }
/** O fundo de quem está embaixo do mouse sai 8 para cada lado, e o texto continua na margem. */
private fun Modifier.deFora(f: Dp) = layout { me, k -> val x = f.roundToPx(); val w = k.maxWidth + 2 * x; val p = me.measure(k.copy(minWidth = w, maxWidth = w)); layout(k.maxWidth, p.height) { p.place(-x, 0) } }
@Composable private fun Modifier.linhaDaLista(b: Bancada, m: MaoNoPc, id: String, dito: String, aberta: Boolean, aoClicar: (Offset?) -> Unit): Modifier { val inter = remember { MutableInteractionSource() }; val passa by inter.collectIsHoveredAsState(); val sel = id in b.est.sel; val a = m.alvo?.let { it.o == Larga.JUNTA && it.id == id } == true; val na = m.id == id; DisposableEffect(id) { onDispose { m.onde.remove("l:$id") } }; var comFoco by remember { mutableStateOf(false) }; val teclado = LocalCasca.current.mesa?.porTecla == true
    return deFora(8.dp).onPlaced { m.onde["l:$id"] = it }.anel(if (sel || a || comFoco && teclado) Cor.ac else Color.Transparent, 16.dp).semantics(mergeDescendants = false) { role = Role.Button; contentDescription = dito; selected = sel; onClick { aoClicar(null); true }; customActions = listOf(CustomAccessibilityAction("Falar") { b.fala(id); true }, CustomAccessibilityAction("Fixar") { b.poe(id, 0); true }) }
        .onFocusChanged { comFoco = it.isFocused }.onKeyEvent { e -> if (comFoco && e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.Spacebar)) { if (e.isShiftPressed) b.aponta(id) else aoClicar(null); true } else false }.hoverable(inter).focusable(interactionSource = inter).pegaNoPc(m, id, "l:$id", true, aoClicar = aoClicar).background(if (passa || aberta) Cor.bu else Color.Transparent, RoundedCornerShape(16.dp)).graphicsLayer { alpha = if (na) .3f else 1f } }
/** Três colunas fixas: sinal, texto e hora. O título diz o assunto e nunca é cortado; o resultado vem embaixo, mais leve; a frente e "mais N" ficam discretas. */
@Composable private fun LinhaNoPc(b: Bancada, m: MaoNoPc, x: NaColuna.Uma) { val lei = b.lei; val f = x.f; val p = x.p; val hoje = hojeAgora(); val nv = nova(f, p); val fr = lei.frente(f?.frente ?: p?.frente.orEmpty()); val titulo = f?.let(b::assunto) ?: p!!.diz; val curto = f?.curto?.ifEmpty { f.titulo } ?: resumoDaPeca(p!!); val em = f?.em ?: p!!.em; val dia = diaDaMesa(em, hoje); val hora = if (dia == "Hoje" || !x.doDia && x.grupo.isNotEmpty()) horaDaMesa(em) else dia.lowercase(); val filha = x.pai != null; val nome = fr?.nome ?: f?.conversa?.titulo ?: p?.dono?.titulo.orEmpty(); val naMesa = x.id in b.naMesa
    val dito = listOfNotNull(titulo, curto.takeIf { !filha }, nome.takeIf { it.isNotEmpty() }, hora, if (nv) (if (f != null) "nova" else "novo") else null, if (naMesa) "na mesa" else null).joinToString(", "); val novaMarca = if (f != null) "nova" else "novo"
    Row(Modifier.fillMaxWidth().padding(bottom = if (filha) 0.dp else 6.dp).linhaDaLista(b, m, x.id, dito, b.visita == x.id || naMesa && b.aberta(x.id)) { em2 -> if (f != null) b.abreNoCentro(x.id) else m.clicou(x.id, em2) }.padding(horizontal = 8.dp, vertical = if (filha) 6.dp else 10.dp), Arrangement.spacedBy(12.dp)) {
        Box(Modifier.padding(top = 1.dp).width(28.dp)) { if (!filha) Sinal(fr, 28.dp) }
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Equilibrado(titulo, Modifier.weight(1f), if (nv) F16 else T16, linhas = 3); S(hora, Modifier.widthIn(min = 46.dp), linhas = 1, estilo = Letra.s.copy(fontFeatureSettings = "tnum"), alinhar = TextAlign.End) }
            if (!filha) { if (curto.isNotEmpty()) T(curto, Modifier.padding(top = 2.dp), S20, if (nv) Cor.tx else Cor.t2, 1)
                Row(Modifier.fillMaxWidth().padding(top = 2.dp).heightIn(min = 26.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { S(nome + if (naMesa) ", na mesa" else "", Modifier.weight(1f, false), linhas = 1, estilo = S20); if (nv) T(novaMarca, Modifier.background(Cor.tr, RoundedCornerShape(9.dp)).padding(start = 8.dp, end = 8.dp, bottom = 2.dp), Letra.sForte.copy(lineHeight = 18.sp), linhas = 1) }
                    if (x.mais > 0) { val on = x.grupo in b.expandidas; Row(Modifier.offset(x = 8.dp).then(if (on) Modifier.background(Cor.tr, CircleShape) else Modifier).toquePc("${if (on) "Recolher" else "Mostrar"} as ${x.mais} anteriores de $nome", 13.dp, cor = Cor.tr) { b.expande(x.grupo) }.heightIn(min = 26.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { S("mais ${x.mais}" + if (x.maisNovas > 0) ", ${x.maisNovas} ${if (x.maisNovas > 1) "novas" else "nova"}" else "", linhas = 1, estilo = S20); Ic(if (on) Icone.caretDown else Icone.caretRight, 13.dp, Cor.t2) } } } }
            else if (x.pai != (f?.frente ?: p?.frente.orEmpty()) && nome.isNotEmpty()) S(nome, Modifier.padding(top = 2.dp), linhas = 1, estilo = S20) } } }
/** "Arquivo entregue, 4 kB" não ajuda a escolher: só o tamanho e o tipo ficam. */
private fun resumoDaPeca(p: PecaDaMesa) = p.resumo.removePrefix("Pronto: ").replace(Regex("^Arquivo entregue, "), "").replaceFirstChar { it.uppercase() }
@Composable private fun QuemTrabalhaNoPc(t: TelaViva, b: Bancada, m: MaoNoPc, p: PecaDaMesa, alto: Dp) { if (b.pequena && b.visita == p.id) return NaPropriaLista(t, b, m, p.id, alto); val c = p.conteudo; val n = c.longo("de"); val i = c.longo("passo"); val nome = b.lei.frente(p.frente)?.nome.orEmpty(); val faz = (if (p.tipo == "passo") p.resumo else fraseDoAgente(p)).let { if (n > 1) "Passo $i de $n: ${it.replaceFirstChar { x -> x.lowercase() }}" else it }
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).linhaDaLista(b, m, p.id, listOf(p.diz, faz, nome, "trabalhando").filter { it.isNotEmpty() }.joinToString(", "), b.visita == p.id) { m.clicou(p.id, it) }.padding(horizontal = 8.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp)) {
        Box(Modifier.padding(top = 1.dp).width(28.dp), Alignment.Center) { if (p.tipo == "passo") Ic(if (p.aparelho == "windows") Icone.desktop else Icone.laptop, 24.dp, Cor.pl) else RoboPequeno(c.txt("cor"), c.txt("oficio"), "trabalhando", 28.dp) }
        Column(Modifier.weight(1f)) { Equilibrado(p.diz, estilo = M16, linhas = 3); S(faz, Modifier.padding(top = 2.dp), linhas = 1, estilo = S20); if (nome.isNotEmpty()) S(nome, Modifier.padding(top = 5.dp), linhas = 1, estilo = S20) }
        if ("parar" in p.acoes) Box(Modifier.dica("Parar").toquePc("Parar ${p.diz}", cor = Cor.tr) { b.est.para(p); b.lei.avisa("Parado: ${p.diz.take(38)}") }.size(36.dp).background(Cor.bu, CircleShape), Alignment.Center) { Ic(Icone.stopF, 14.dp, Cor.tx) } } }
/** Na janela pequena a coisa abre no lugar da própria linha. */
@Composable private fun NaPropriaLista(t: TelaViva, b: Bancada, m: MaoNoPc, id: String, alto: Dp) { DisposableEffect(id) { onDispose { m.onde.remove("p:$id") } }; val calmo = LocalCalmo.current; val a = remember { Animatable(if (calmo) 1f else .5f) }; LaunchedEffect(Unit) { a.animateTo(1f, some(200)) }; val nome = listOfNotNull(b.frente(id)?.nome, b.titulo(id)).joinToString(": ")
    Box(Modifier.deFora(8.dp).padding(vertical = 6.dp).onPlaced { m.onde["p:$id"] = it }.graphicsLayer { alpha = a.value }.semantics { isTraversalGroup = true; contentDescription = "Peça $nome"; stateDescription = "aberta" }.anel(if (id in b.est.sel) Cor.ac else Color.Transparent, 24.dp).solta(RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp))) { PecaAberta(t, b, m, id, alto, 300.dp, linha = true) } }
