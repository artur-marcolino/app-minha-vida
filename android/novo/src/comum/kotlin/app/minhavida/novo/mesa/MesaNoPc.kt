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

/*
 * A Mesa do computador desde a 2.6: consultar à esquerda, a conversa no centro, o que espera por ele e a mesa à direita.
 * Desenho aprovado em 31/12/2026 (maquete mesa-pc); medidas em nucleo/Bancada.kt, regras em docs/nativo/MESA.md, "A Mesa do computador". A lista está em ConsultarNoPc.kt, as peças em PecasNoPc.kt, o mouse em MaoNoPc.kt.
 */
private const val TRILHO_DO_MENU = 72f
@Composable internal fun MesaNoPc(t: TelaViva, cs: Conversas, w: Float) { val mp = t.casca.mesa ?: return; val est = EstadoDaMesa.de(cs, "bancada"); val b = est.bancada; val lei = est.leitura; val m = remember(b) { MaoNoPc(b) }; val dens = LocalDensity.current
    val modo = ModoDaMesa.de(w + TRILHO_DO_MENU); remember(b, modo) { b.mede(modo); modo }; val z = Density(dens.density * modo.zoom, dens.fontScale); m.densidade = z.density
    est.abrirConversa = b::abreConversa; LaunchedEffect(est) { est.mede(1, 99) }; VidaDaMesa(t, cs, est); DisposableEffect(est) { onDispose { lei.saiu(); est.soltaTudo(); m.larga(false) } }
    b.foca = { t.focaCaixa() }; LaunchedEffect(b) { snapshotFlow { Triple(b.destaque?.id, b.mexendo, lei.destaques.map { it.id }) }.collect { b.confereDestaque() } }
    LaunchedEffect(lei.abreFolha) { if (lei.abreFolha > 0) { lei.abreFolha = 0; b.todos = true } }; LaunchedEffect(lei.abrePeca) { lei.abrePeca?.let { lei.abrePeca = null; b.abre(it) } }; LaunchedEffect(lei.focar) { if (lei.focar > 0 && lei.alvo != null) t.focaCaixa() }
    var naCaixa by remember { mutableStateOf(false) }; val fio = rememberLazyListState(); val e = rememberCoroutineScope(); val lido = remember { mutableIntStateOf(0) }
    val pagina = { d: Int -> e.launch { val h = fio.layoutInfo.viewportSize.height * .85f * d; lido.intValue++; if (mp.calmo) fio.scrollBy(h) else fio.animateScrollBy(h, muda(220)) }; Unit }
    DisposableEffect(t, b) { t.tecla = { k, antes -> tecla(t, b, m, k, antes, naCaixa, pagina) }; onDispose { t.tecla = null } }
    LaunchedEffect(Unit) { repeat(60) { if (t.lugarDoCampo() != null) { t.focaCaixa(); return@LaunchedEffect }; withFrameNanos { } } }

    CompositionLocalProvider(LocalDensity provides z, LocalAbrePeca provides { p: PecaDaMesa -> abridorDaPeca(t, cs, p)?.invoke(); Unit }, LocalAbreImagens provides { l, i -> abreImagens(t, cs, l, i) }, LocalTabela provides { p, x -> TabelaNoPc(p, x) }) { Box(Modifier.fillMaxSize().onPlaced { m.raiz = it }) { val alt = mp.alt / modo.zoom
        val vao = modo.vao.dp; val fim = when (modo) { ModoDaMesa.LARGA -> 44.dp; ModoDaMesa.MEDIA -> 36.dp; ModoDaMesa.PEQUENA -> 22.dp; ModoDaMesa.GAVETA -> 12.dp }; val inicio = when (modo) { ModoDaMesa.LARGA -> 24.dp; ModoDaMesa.MEDIA -> 8.dp; else -> 12.dp }
        SideEffect { m.fantasma = 330f }
        Row(Modifier.fillMaxSize().padding(start = inicio + if (b.pequena) 0.dp else 20.dp, end = fim), Arrangement.spacedBy(vao)) {
            if (!b.pequena) Column(Modifier.width(modo.lista.dp).fillMaxHeight().onPlaced { m.onde["lista"] = it }.recolheNoSegundo(m).padding(top = 20.dp)) { IconesNoPc(b, Modifier.deFora8()); BuscaNoPc(b, Modifier.padding(top = 12.dp)); Listas(t, b, m, Modifier.weight(1f).padding(top = 4.dp), alt.dp) }
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) { if (modo == ModoDaMesa.GAVETA) IconesNoPc(b, Modifier.widthIn(max = 560.dp).padding(top = 12.dp), true); Centro(t, cs, b, m, mp, fio, lido, Modifier.weight(1f).fillMaxWidth()); Pe(t, cs, b, m, mp, fio, lido) { naCaixa = it } }
            if (modo != ModoDaMesa.GAVETA) Direita(t, b, m, alt, Modifier.width(modo.mesa.dp).fillMaxHeight())
        }
        if (modo == ModoDaMesa.GAVETA) Gaveta(t, b, m, alt)
        NaMaoDoPc(m)
    } }
}
private fun Modifier.deFora8() = layout { me, k -> val x = 8.dp.roundToPx(); val w = k.maxWidth + 2 * x; val p = me.measure(k.copy(minWidth = w, maxWidth = w)); layout(k.maxWidth, p.height) { p.place(-x, 0) } }

private fun tecla(t: TelaViva, b: Bancada, m: MaoNoPc, k: KeyEvent, antes: Boolean, naCaixa: Boolean, pagina: (Int) -> Unit): Boolean { if (k.type != KeyEventType.KeyDown) return false; val est = b.est; val escrito = t.escrito.text.isNotEmpty()
    if (antes) return when { k.key == Key.PageDown -> { pagina(1); true }; k.key == Key.PageUp -> { pagina(-1); true }
        k.key == Key.Escape -> if (m.id != null) { m.larga(false); true } else if (est.editando != null || est.caixa.ditado != null || est.cs.porVoz != null) false else b.escapa()
        // com texto na caixa, ou dentro de um campo, o Ctrl Z é do texto
        k.key == Key.Z && k.isCtrlPressed && !k.isAltPressed && est.editando == null && (!escrito || !naCaixa) && b.busca.isEmpty() -> est.desfaz(k.isShiftPressed)
        else -> false }
    if (est.editando != null || naCaixa || k.isCtrlPressed || k.isAltPressed || k.isMetaPressed) return false
    val i = m.foco; if (i != null) { when (k.key) { Key.Enter, Key.NumPadEnter, Key.Spacebar -> { if (k.isShiftPressed) b.aponta(i) else b.alterna(i); return true }; else -> { } }
        if (i in b.naMesa) when (k.key) { Key.Delete, Key.Backspace -> { b.guarda(listOf(i)); return true }; Key.DirectionLeft, Key.DirectionUp -> { b.move(i, -1); return true }; Key.DirectionRight, Key.DirectionDown -> { b.move(i, 1); return true }; else -> { } } }
    val c = k.utf16CodePoint; if (c > 32 && c != 127 && c < 0xE000) t.focaCaixa() // a letra em si chega depois da tecla e já cai na caixa
    return false }

/* ---------- consultar ---------- */
@Composable private fun Listas(t: TelaViva, b: Bancada, m: MaoNoPc, modifier: Modifier, alto: Dp) { val tr = Cor.tr; val larga = b.modo == ModoDaMesa.LARGA; val busca = b.busca.isNotEmpty(); val duas = !busca && b.listas.size > 1
    Row(modifier.fillMaxWidth().then(if (duas) Modifier.drawBehind { drawLine(tr, Offset(size.width / 2, 24.dp.toPx()), Offset(size.width / 2, size.height - 24.dp.toPx()), 1.dp.toPx()) } else Modifier), Arrangement.spacedBy(if (larga) 64.dp else 28.dp)) { if (busca) ListaNoPc(t, b, m, null, Modifier.weight(1f), alto = alto) else for (c in b.listas) key(c) { ListaNoPc(t, b, m, c, Modifier.weight(1f), larga, alto) } } }

/* ---------- a conversa, no centro ---------- */
private sealed interface NoFio { val chave: String; class Dia(val texto: String) : NoFio { override val chave get() = "dia:$texto" }; class Uma(val f: FalaDaMesa) : NoFio { override val chave get() = f.peca }; class Saiu(val x: Enviada) : NoFio { override val chave get() = "saiu:${x.em}" } }
private fun noFio(falas: List<FalaDaMesa>, e: Enviada?, hoje: java.time.LocalDate): List<NoFio> { val out = ArrayList<NoFio>(); var era = ""; for (f in falas) { val d = diaDaMesa(f.em, hoje); if (d != era) { out += NoFio.Dia(d); era = d }; out += NoFio.Uma(f) }; if (e != null) { if (era != "Hoje") out += NoFio.Dia("Hoje"); out += NoFio.Saiu(e) }; return out }
/** Letra grande só na frase principal, até 100 letras; o resto em 18/29. */
private val FRASE_NO_CENTRO = Letra.h.copy(fontSize = 31.sp, lineHeight = 40.sp); internal val LER_NO_PC = Letra.texto.copy(fontSize = 18.sp, lineHeight = 29.sp)
@Composable private fun Centro(t: TelaViva, cs: Conversas, b: Bancada, m: MaoNoPc, mp: MesaPc, fio: LazyListState, lido: MutableIntState, modifier: Modifier) { val est = b.est; val lei = b.lei; val hoje = hojeAgora(); val falas = lei.falas; val linhas = remember(falas, lei.enviada, hoje) { noFio(falas, lei.enviada, hoje) }; val ultima = falas.lastOrNull()?.peca; val dens = LocalDensity.current; val vida = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(est.rede.falas, est.presa) { lei.enviadaChegou() }
    if (linhas.isEmpty()) return Column(modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        if (!est.pronta) { if (est.rede.semRede) { T("Sem conexão", estilo = FRASE_NO_CENTRO); S("A mesa aparece quando ela voltar.") } else Demorando { S("Abrindo a mesa") } }
        else { T("A mesa está livre.", estilo = Letra.h.copy(fontSize = 38.sp, lineHeight = 46.sp), alinhar = TextAlign.Center); S((if (b.pedidos.isEmpty() && b.destaque == null) "Nada espera você. " else "") + "Pergunte, e a resposta aparece aqui.", alinhar = TextAlign.Center) } }
    // abre no começo da primeira nova; sem nova, no fim. A que ele mandou sobe para o alto e fica lá até ele tocar
    var posta by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }; var segue by remember { mutableStateOf(false) }; val sobe = with(dens) { 16.dp.roundToPx() } // a de cima sai inteira de vista
    // com a cópia da última vez na tela, vale de novo quando chega o de agora, se ele ainda não mexeu em nada
    var firme by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val fresca = est.rede.fresca // lida junto com as linhas: dentro do efeito ela já poderia ser a seguinte
    LaunchedEffect(est.pronta, fresca) { if (est.pronta && (!posta || !firme && lido.intValue == 0 && !segue)) { val i = linhas.indexOfFirst { it is NoFio.Uma && !it.f.vista && !it.f.andando }; if (i >= 0) fio.scrollToItem(i, sobe) else if (!posta || linhas.lastOrNull()?.chave != fio.layoutInfo.visibleItemsInfo.lastOrNull()?.key) fio.scrollToItem(linhas.lastIndex, 100_000); posta = true }; if (fresca) firme = true }
    LaunchedEffect(lei.enviada) { if (lei.enviada != null) segue = true }; LaunchedEffect(segue, linhas.size, est.resposta().length / 60) { if (segue && posta) fio.scrollToItem(linhas.lastIndex, sobe) }
    LaunchedEffect(b.irPara, linhas) { val id = b.irPara ?: return@LaunchedEffect; val i = linhas.indexOfFirst { it.chave == id }; if (i >= 0) { segue = false; delay(30); if (mp.calmo) fio.scrollToItem(i, sobe) else fio.animateScrollToItem(i, sobe); lido.intValue++ }; b.irPara = null }
    // lida: ele rolou, clicou ou usou Page Down, e o fim dela está à vista, parado. O programa aberto e esquecido não marca nada
    LaunchedEffect(fio, est) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { snapshotFlow { lido.intValue to fio.isScrollInProgress }.collectLatest { (n, anda) -> if (n == 0 || anda || !posta || !t.naFrente) return@collectLatest; delay(260); val i = fio.layoutInfo; lei.leu(i.visibleItemsInfo.filter { it.offset + it.size - 30 * dens.density <= i.viewportEndOffset }.map { it.key.toString() }.filter { k -> ehFala(k) && lei.falas.any { it.peca == k && !it.andando } }) } } }
    val largo = if (b.modo == ModoDaMesa.LARGA) 760.dp else if (b.modo == ModoDaMesa.MEDIA) 720.dp else 724.dp; val lado = if (b.modo == ModoDaMesa.LARGA) 44.dp else if (b.modo == ModoDaMesa.MEDIA) 24.dp else 26.dp
    Box(modifier, Alignment.TopCenter) { LazyColumn(Modifier.widthIn(max = largo).fillMaxSize().somePelasPontas(26.dp, 36.dp).graphicsLayer { alpha = if (posta) 1f else 0f }.pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); if (e.type == PointerEventType.Scroll || e.type == PointerEventType.Press) { lido.intValue++; segue = false } } } }.semantics { contentDescription = "Conversa" }, fio, PaddingValues(start = lado, end = lado, top = 26.dp, bottom = 40.dp)) {
        items(linhas, { it.chave }, { it::class }) { x -> when (x) { is NoFio.Dia -> S(x.texto, Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), linhas = 1, alinhar = TextAlign.Center); is NoFio.Uma -> UmaNoCentro(t, b, mp, x.f, x.f.peca == ultima && lei.enviada == null)
            is NoFio.Saiu -> Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 34.dp)) { FalaDele(semMarcadores(x.x.texto)); T(est.fazendoAgora().ifEmpty { "Pensando" }, Modifier.padding(top = 18.dp).semantics { liveRegion = LiveRegionMode.Polite }, LER_NO_PC, Cor.t2) } } } } } }
/** Nova e última: inteiras. Das outras, a frase principal, e um clique abre ali mesmo. */
@Composable private fun UmaNoCentro(t: TelaViva, b: Bancada, mp: MesaPc, f: FalaDaMesa, ultima: Boolean) { val est = b.est; val lei = b.lei; val hoje = hojeAgora(); val ctx = LocalContext.current; val nova = !f.vista && !f.andando; val lida = lei.eramNovas[f.peca] == true; val aberta = f.peca in b.inteiras; val inteira = nova || lida || ultima || f.andando || aberta; val viva = est.atual?.id == f.conversa.id && f.andando; val texto = if (viva) est.resposta() else f.resposta; val (frase, resto) = remember(texto) { principalDe(texto) }; val sel = f.peca in est.sel; val fr = lei.frente(f.frente)
    val sf = Cor.sf; val inter = remember { MutableInteractionSource() }; val passa by inter.collectIsHoveredAsState(); val curta = !inteira && texto.isNotEmpty(); val bu = Cor.bu
    val fora = Modifier.layout { me, k -> val x = 16.dp.roundToPx(); val p = me.measure(k.copy(minWidth = k.maxWidth + 2 * x, maxWidth = k.maxWidth + 2 * x)); layout(k.maxWidth, p.height) { p.place(-x, 0) } }
    Column(fora.anel(if (sel) Cor.ac else Color.Transparent, 22.dp).then(if (curta) Modifier.hoverable(inter).drawBehind { if (passa) drawRoundRect(bu, cornerRadius = CornerRadius(20.dp.toPx())) }.clickable(inter, null, onClickLabel = "Ler inteira") { b.inteira(f.peca, true) } else Modifier).padding(start = 16.dp, end = 16.dp, top = if (curta) 12.dp else 10.dp, bottom = if (curta) 14.dp else 34.dp)) {
        if (!f.noticia) { val dele = semMarcadores(f.texto); if (curta) Box(Modifier.fillMaxWidth(), Alignment.CenterEnd) { T(dele.trim().ifEmpty { "Anexo" }, Modifier.widthIn(max = 520.dp).background(if (passa) sf else bu, RoundedCornerShape(22.dp)).padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 11.dp), linhas = 3) } else SelectionContainer { FalaDele(dele) } }
        Row(Modifier.fillMaxWidth().padding(top = if (curta) 4.dp else 6.dp, bottom = if (curta) 0.dp else 2.dp).heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) { Row(Modifier.weight(1f), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Row(Modifier.weight(1f, false).offset(x = (-5).dp).toquePc("Abrir a conversa ${fr?.nome ?: f.conversa.titulo}", 18.dp, cor = Cor.tr) { b.abreConversa(f.conversa.id) }.heightIn(min = 36.dp).padding(start = 5.dp, end = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Sinal(fr); T(fr?.nome ?: f.conversa.titulo, Modifier.weight(1f, false), Letra.sForte, Cor.tx, 1); S(horaDaMesa(f.em), linhas = 1); Ic(Icone.caretRight, 14.dp, Cor.t2) }
            if (nova) T("nova", Modifier.background(Cor.bu, RoundedCornerShape(10.dp)).padding(start = 9.dp, end = 9.dp, top = 1.dp, bottom = 2.dp), Letra.sForte, linhas = 1) }
            if (texto.isNotEmpty() && !f.andando) { BotaoPc(Icone.dotsThree, "O que fazer com esta resposta", Modifier.offset(x = 6.dp), cor = Cor.t2) { menuDaCoisa(b, mp, ctx, f.peca) } } }
        if (texto.isEmpty()) { if (f.andando) T((if (viva) est.fazendoAgora() else "").ifEmpty { "Pensando" }, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, LER_NO_PC, Cor.t2) else Column { T("Esta resposta parou antes de ter texto.", estilo = LER_NO_PC, cor = Cor.t2); if (!f.noticia && ultima) Botao("Escrever de novo", { if (t.escrito.text.isEmpty()) t.escreve(semMarcadores(f.texto)); t.focaCaixa() }, Modifier.padding(top = 10.dp), altura = 44.dp) } }
        else if (curta) Equilibrado(frase.ifEmpty { b.assunto(f) }, estilo = Letra.t1, linhas = 4)
        else SelectionContainer { Column(if (aberta && !nova && !lida && !ultima) Modifier.recolheResposta { b.inteira(f.peca, false) } else Modifier) {
            if (frase.isNotEmpty()) { val grande = frase.length <= 100; Equilibrado(frase, Modifier.padding(bottom = if (resto.isEmpty()) 0.dp else if (grande) 14.dp else 6.dp).semantics { heading() }, if (grande && (nova || lida || ultima)) FRASE_NO_CENTRO else Letra.t1) }
            if (resto.isNotEmpty()) RestoNoPc(resto, lei); if (viva) est.fazendoAgora().let { if (it.isNotEmpty() && it != "Pensando") S(it, Modifier.padding(top = 12.dp), linhas = 1) } } } } }
/** O corpo. Parte que começa com o nome de uma frente ganha o sinal dela; a pergunta do fim fica em destaque. */
@Composable private fun RestoNoPc(resto: String, lei: LeituraDaMesa) { val frentes = lei.frentes; val partes = remember(resto, frentes) { partesPorFrente(resto, frentes) }; Column { for ((i, p) in partes.withIndex()) { val (f, x) = p; if (f != null) FrenteEscrita(f, 26.dp, Modifier.padding(top = if (i == 0) 0.dp else 26.dp, bottom = 8.dp), Letra.forte.copy(lineHeight = 24.sp), Cor.tx)
    if (x.isNotEmpty()) { val u = x.substringAfterLast("\n\n"); val pergunta = i == partes.lastIndex && u.trimEnd().endsWith("?") && "\n" !in u.trim() && u.length < 200 && !u.trimStart().startsWith("|"); val corpo = if (pergunta) x.dropLast(u.length).trimEnd() else x; if (corpo.isNotEmpty()) TextoFormatado(corpo, estilo = LER_NO_PC); if (pergunta) TextoFormatado(u.trim(), Modifier.padding(top = if (corpo.isEmpty()) 0.dp else 14.dp), estilo = LER_NO_PC.copy(fontWeight = FontWeight.SemiBold)) } } } }
private fun Modifier.recolheResposta(f: () -> Unit) = pointerInput(Unit) { var marcou = false; awaitEachGesture { val d = awaitFirstDown(false, PointerEventPass.Final); if (currentEvent.buttons.isSecondaryPressed) return@awaitEachGesture; var andou = false
    while (true) { val c = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == d.id } ?: break; if ((c.position - d.position).getDistance() > 6.dp.toPx()) andou = true; if (!c.pressed) { if (andou) marcou = true else if (marcou) marcou = false else if (!c.isConsumed) f(); break } } } }

/* ---------- o pé: desfazer, as novas que estão abaixo, o plano e a caixa ---------- */
@Composable private fun Pe(t: TelaViva, cs: Conversas, b: Bancada, m: MaoNoPc, mp: MesaPc, fio: LazyListState, lido: MutableIntState, aoFoco: (Boolean) -> Unit) { val est = b.est; val lei = b.lei; val cx = est.caixa; val casca = t.casca; val mic = microfone(casca); val abrir = seletores(cs, cx); val ctx = LocalContext.current; val ditado = cx.ditado; val e = rememberCoroutineScope()
    val vai = vai@{ x: String -> if (cx.anexos.any { it.estado == Anexo.Estado.ENVIANDO }) { lei.avisa("Espere os anexos subirem."); return@vai false }; val u = b.isso(x); if (u != null) { if (cx.anexos.isEmpty() && b.obedece(x, listOf(u))) return@vai true; lei.fala(listOf(u)) }
        val aqui = est.sel.firstOrNull()?.let(lei::donoDe)?.id ?: b.conversa; val ok = lei.manda(x, aqui) { r -> lei.avisa(r); if (t.escrito.text.isEmpty()) t.escreve(x) }; if (ok) { est.soltaTudo(); b.semIsso = false; lido.intValue++ } else if (u != null) lei.tira(); ok }
    b.manda = vai; val colar: (List<android.net.Uri>) -> Unit = { l -> if (l.isEmpty()) lei.avisa(NAO_LEU_A_COPIADA) else { cs.mv.escopo.launch { cs.anexador.juntar(cx, l) }; t.focaCaixa() } }
    t.RecebeArquivos("Solte para anexar", "Vai na próxima mensagem", Icone.paperclip, colar)
    val voz = cs.porVoz?.takeIf { it.c === est.atual || it.c.id.isEmpty() }; DisposableEffect(voz) { onDispose { if (voz != null && cs.porVoz === voz && casca.pilha.none { it === t }) voz.sair() } }
    val ouvir = { mic { cs.conversarPorVoz(est.abreVoz()); cs.porVoz?.let { it.aoCriar = est::voltaPara } ?: lei.avisa("Espere a mensagem de antes sair.") } }
    t.AoVoltar(ditado != null || voz != null) { if (voz != null) voz.sair() else cx.ditado?.let { if (it.fase == Ditado.Fase.FALHOU) it.soltar() else it.cancelar() }; true }
    val anexar = { mp.abreMenu(listOf(ItemDeMenu(Icone.image, "Fotos e arquivos", acao = abrir.arquivos), ItemDeMenu(Icone.clipboardText, "Colar imagem", "Ctrl+V") { if (!temImagemCopiada(ctx)) lei.avisa("Não há imagem nem arquivo copiado.") else cs.mv.escopo.launch { colar(withContext(Dispatchers.IO) { imagensCopiadas(ctx) }) }; Unit }), mp.botao ?: Rect(mp.ponteiro, 0f)) }

    // para onde vai: o que o carteiro já descobre enquanto ele escreve, e "isso" com uma peça aberta
    val vazio by remember { derivedStateOf { t.escrito.text.isBlank() } }; LaunchedEffect(vazio) { if (vazio) { lei.escolheu = null; lei.achou = null; b.semIsso = false } }
    val conversa = b.conversa; val fixo = lei.alvo != null || est.sel.isNotEmpty() || conversa != null
    if (cs.porta.ligada && cs.una && !fixo) LaunchedEffect(t) { val o = Olhadas(); snapshotFlow { t.escrito.text.toString() }.collectLatest { x -> if (x.isBlank()) o.deve("") else { delay(400); if (lei.escolheu == null && b.isso(x) == null && o.deve(x)) cs.porta.paraOnde(x.trim())?.let { lei.achou = it } } } }
    val isso by remember(b) { derivedStateOf { b.isso(t.escrito.text.toString()) } }; val d = lei.escolheu ?: lei.achou; val a = lei.aviso
    val trocar = { mp.abreMenu(est.rede.frentes.values.filter { it.id == it.conversa }.map { f -> ItemDeMenu(null, f.nome, sinal = { Sinal(f) }) { lei.escolheu = Assunto(f.conversa, f.nome); b.semIsso = true; t.focaCaixa() } } + ItemDeMenu(Icone.notePencil, "Assunto novo") { lei.escolheu = Assunto(ASSUNTO_NOVO, "Assunto novo"); b.semIsso = true; t.focaCaixa() }, t.lugarDoCampo() ?: Rect(mp.ponteiro, 0f)) }
    fun frenteDoAssunto(x: Assunto) = lei.frente(x.id) ?: Frente(x.id, x.id, x.titulo, "", "#6F7D9E", x.titulo.take(2).uppercase())
    val escrita = F16; val sobre = isso
    val linha = if (a != null && !(a.desfaz && est.passado.isNotEmpty())) LinhaCaixa(a.texto, if (a.desfaz) "Desfazer" else null) { lei.semAviso(); lei.desfaz() } else if (est.presa != null) linhaDaMesa(t, cs, est)
        else if (lei.resp != null) LinhaCaixa("Respondendo em", fechar = { lei.tira() }, sinal = { FrenteEscrita(lei.alvo?.first, estilo = escrita, cor = Cor.tx) })
        else if (sobre != null) LinhaCaixa("Sobre", "Não é", sinal = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { FrenteEscrita(b.frente(sobre), estilo = escrita, cor = Cor.tx); S(b.titulo(sobre), linhas = 1) } }) { b.semIsso = true }
        else if (!vazio && !fixo && d != null) (if (d.id == ASSUNTO_NOVO) LinhaCaixa("Começa um assunto novo", "Trocar") { trocar() } else LinhaCaixa("Vai para", "Trocar", sinal = { FrenteEscrita(frenteDoAssunto(d), estilo = escrita, cor = Cor.tx) }) { trocar() })
        else if (!vazio && conversa != null && est.sel.isEmpty()) LinhaCaixa("Vai para", sinal = { FrenteEscrita(b.frente("cv_$conversa"), estilo = escrita, cor = Cor.tx) })
        else linhaDaMesa(t, cs, est)
    val dica = if (lei.resp != null) "Responder" else if (est.sel.isNotEmpty()) "O que fazer com isso?" else if (conversa != null) "Falar em ${b.titulo("cv_$conversa")}" else "Fale com a Rami"
    val caixa = Caixa(dica, vai, mais = anexar, mic = { mic { cx.escrever(t.escrito.text.toString()); cs.ditar(cx) } }, voz = ouvir, parar = if (est.atual?.execucao != null && est.atual?.execucao?.parando != true) ({ est.paraEla(); Unit }) else null, linha = linha, cola = colar,
        extra = if (cx.anexos.isEmpty()) null else ({ AnexosDaCaixa(cs, cx, true) }), pode = cx.anexos.isNotEmpty() && cx.anexos.none { it.estado == Anexo.Estado.ENVIANDO }, modo = if (voz != null) modoVozPc(voz.c, voz) else if (ditado != null) modoDitadoPc(cs, cx, ditado) { if (vai(cx.texto.trim())) t.escreve("") } else null,
        comeco = if (est.sel.isEmpty()) null else ({ Escolhidas(b) }), apagaVazia = { est.sel.lastOrNull()?.let { est.solta(it); true } == true })
    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(bottom = 24.dp)) {
        if (voz != null) Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), Alignment.Center) { Forma(est, 132.dp) } // a bolinha de letras só aparece na conversa por voz
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 4.dp).heightIn(min = 40.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { est.passado.lastOrNull()?.let { h -> val rot = h.rot.replaceFirstChar { it.lowercase() }; Row(Modifier.dica("Desfazer", "Ctrl+Z").toquePc("Desfazer: $rot", 18.dp, cor = Cor.bu) { lei.desfaz() }.heightIn(min = 36.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ic(Icone.arrowUUpLeft, 18.dp, Cor.t2); S("Desfazer: $rot", Modifier.weight(1f, false), linhas = 1) } } }
            NovasAbaixo(b, fio) { id -> b.irPara = id }
            val cv = est.atual ?: cx; val p = planoDaCaixa(cs, cv) { balaoDoPlano(casca, cs, cv, mp.botao) }; val o = rememberOrigem(); ControlePc("Modelo, permissão e plano: ${p.texto}", Modifier.origem(o), aoTocar = { mp.botao = o.agora(); p.acao() }) { Anel(p.porcento, 20.dp); S(p.texto, linhas = 1) } }
        Box(Modifier.onPlaced { m.onde["caixa"] = it }.anel(if (m.alvo?.o == Larga.FALAR) Cor.ac else Color.Transparent, 28.dp, 3.dp).onFocusChanged { aoFoco(it.hasFocus) }) { CaixaPc(t, caixa) }
    } }
/** O que ele apontou, dentro da caixa. */
@Composable private fun Escolhidas(b: Bancada) = Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { val s = b.est.sel; for (i in s) key(i) { Row(Modifier.height(38.dp).widthIn(max = if (s.size == 1) 230.dp else if (s.size == 2) 170.dp else 128.dp).background(Cor.bu, CircleShape).padding(start = 8.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Sinal(b.frente(i), 22.dp); T(b.titulo(i), Modifier.weight(1f, false), Letra.sForte.copy(lineHeight = 20.sp), Cor.tx, 1); Box(Modifier.toque("Tirar ${b.titulo(i)}") { b.est.solta(i) }.size(34.dp, 38.dp), Alignment.Center) { Ic(Icone.x, 15.dp, Cor.t2) } } } }
/** Há resposta nova mais abaixo: quantas, de que frentes, e um clique leva até lá. */
@Composable private fun NovasAbaixo(b: Bancada, fio: LazyListState, vai: (String) -> Unit) { val lei = b.lei; val dens = LocalDensity.current; val novas = lei.novas; val abaixo by remember(novas, fio) { derivedStateOf { val i = fio.layoutInfo; val ultimo = i.visibleItemsInfo.lastOrNull()?.key?.toString(); val vis = i.visibleItemsInfo.associate { it.key.toString() to it.offset }; val ord = lei.falas.map { it.peca }; val u = ord.indexOf(ultimo).let { if (it < 0) i.visibleItemsInfo.mapNotNull { v -> ord.indexOf(v.key.toString()).takeIf { x -> x >= 0 } }.maxOrNull() ?: ord.size else it }; novas.filter { n -> vis[n.peca]?.let { it > i.viewportEndOffset - 60 * dens.density } ?: (ord.indexOf(n.peca) > u) } } }
    if (abaixo.isEmpty()) return; val n = abaixo.size; val quais = abaixo.map { it.frente }.distinct().mapNotNull(lei::frente)
    Row(Modifier.toque("Mais $n abaixo: ${quais.joinToString(", ") { it.nome }}", .97f) { vai(abaixo[0].peca) }.height(38.dp).solta(CircleShape).padding(start = 12.dp, end = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ic(Icone.arrowDown, 19.dp, Cor.tx); T("$n ${if (n > 1) "novas" else "nova"}", estilo = Letra.sForte.copy(lineHeight = 20.sp), cor = Cor.tx, linhas = 1); Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (f in quais.take(4)) Sinal(f, 22.dp) } } }

/* ---------- à direita: o que espera por ele, o que chegou e a mesa ---------- */
@Composable private fun Direita(t: TelaViva, b: Bancada, m: MaoNoPc, alt: Float, modifier: Modifier) = Box(modifier.onPlaced { m.onde["mesa"] = it }.recolheNoSegundo(m)) { val lista = b.pequena && (b.listas.isNotEmpty() || b.busca.isNotEmpty()); val rola = m.rola; val e = rememberCoroutineScope(); val dens = LocalDensity.current; var sobra by remember { mutableFloatStateOf(alt) }; val calmo = LocalCalmo.current
    DisposableEffect(Unit) { onDispose { m.onde.remove("mesa"); m.onde.remove("rola") } }
    Column(Modifier.fillMaxSize().padding(top = 20.dp)) {
        Pedidos(t, b, Modifier.heightIn(max = (alt * .6f).dp).verticalScroll(rememberScrollState()).padding(start = 4.dp, end = 4.dp, bottom = 10.dp))
        val chegou = b.naFila.firstOrNull(); if (chegou != null && !(b.destaque != null && b.aberta(b.destaque!!.id))) Row(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp).fillMaxWidth().heightIn(min = 48.dp).background(Cor.bu, CircleShape).padding(start = 14.dp, end = 5.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { PontoRosa(); Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T("Chegou:", estilo = T16, linhas = 1); FrenteEscrita(b.lei.frente(chegou.frente), cor = Cor.tx) }; Botao("Ver", { b.mostraDestaque(chegou.id) }, tom = Tom.SOLTO, altura = 38.dp, lado = 16.dp) }
        if (b.modo == ModoDaMesa.PEQUENA || b.modo == ModoDaMesa.GAVETA) { IconesNoPc(b, Modifier.padding(top = 2.dp, bottom = 4.dp)); if (lista) BuscaNoPc(b, Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp)) }
        val alto = max(360f, sobra - 90f).dp
        if (lista) ListaNoPc(t, b, m, if (b.busca.isNotEmpty()) null else b.listas[0], Modifier.weight(1f).padding(horizontal = 12.dp), alto = alto)
        else { val figura = (sobra - 325f).coerceIn(120f, if (b.modo == ModoDaMesa.LARGA) 470f else 400f).dp
            Column(Modifier.weight(1f).fillMaxWidth().onSizeChanged { sobra = it.height / dens.density }.onPlaced { m.onde["rola"] = it }.somePelasPontas(8.dp, 30.dp).verticalScroll(rola).padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 60.dp)) { AsPecas(t, b, m, alto, figura)
                if (b.est.pronta && b.ordem().isEmpty()) Box(Modifier.fillMaxWidth().tracado().padding(horizontal = 12.dp, vertical = 14.dp), Alignment.Center) { S("O que você abrir ou arrastar da lista fica aqui.", alinhar = TextAlign.Center) } }
            // a que ele abriu aparece inteira; ao recolher, a mesa volta para onde estava
            val aberta = b.visita ?: b.abertas.lastOrNull(); var era by remember { mutableIntStateOf(-1) }; LaunchedEffect(aberta) { if (aberta == null) { if (era >= 0) { val y = era; era = -1; e.launch { if (calmo) rola.scrollTo(y) else rola.animateScrollTo(y, muda(260)) } }; return@LaunchedEffect }; delay(60); val c = m.corpos[aberta] ?: return@LaunchedEffect; val y = c.y.targetValue; val h = c.h.targetValue; if (y + h > rola.value + rola.viewportSize - 30 * dens.density || y < rola.value) { if (era < 0) era = rola.value; rola.animateScrollTo(max(0f, min(y, y + h - rola.viewportSize + 50 * dens.density)).roundToInt(), muda(260)) } } }
    }
    if (m.id != null && m.daLista && lista) { val a = m.alvo?.o == Larga.POR; val cor = if (a) Cor.ac else Cor.pl; Box(Modifier.align(Alignment.BottomCenter).padding(start = 4.dp, end = 4.dp, bottom = 18.dp).fillMaxWidth().height(84.dp).onPlaced { m.onde["solta"] = it }.solta(RoundedCornerShape(24.dp), if (a) Cor.bu else Cor.bg, 14.dp).drawBehind { val s = (if (a) 3 else 2).dp.toPx(); drawRoundRect(cor, Offset(s / 2, s / 2), Size(size.width - s, size.height - s), CornerRadius(24.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(s)) }, Alignment.Center) { DisposableEffect(Unit) { onDispose { m.onde.remove("solta") } }; T("Solte aqui para deixar na mesa", estilo = F16, linhas = 1) } }
}
@Composable private fun Modifier.tracado(): Modifier { val tr = Cor.tr; return drawBehind { val s = 1.5.dp.toPx(); drawRoundRect(tr, Offset(s / 2, s / 2), Size(size.width - s, size.height - s), CornerRadius(20.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(s)) } }
/** Janela com menos de 1100: a mesa e as listas abrem por cima da conversa, pela direita. Esc ou um clique fora fecham. */
@Composable private fun Gaveta(t: TelaViva, b: Bancada, m: MaoNoPc, alt: Float) { val calmo = LocalCalmo.current; val a by animateFloatAsState(if (b.gaveta) 1f else 0f, if (calmo) snap() else muda(220), label = "gaveta"); if (a == 0f && !b.gaveta) return
    if (b.gaveta) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { b.gaveta = false } })
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.CenterEnd) { Direita(t, b, m, alt, Modifier.width(min(520f, maxWidth.value - 24f).dp).fillMaxHeight().graphicsLayer { translationX = (1 - a) * size.width }.solta(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp), Cor.bg, 24.dp).pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 14.dp)) } }

@OptIn(ExperimentalLayoutApi::class) @Composable private fun Pedidos(t: TelaViva, b: Bancada, modifier: Modifier) { val l = b.pedidos; if (l.isEmpty()) { if (b.est.pronta && b.destaque == null && b.naFila.isEmpty()) S("Nada espera você", modifier.padding(top = 2.dp), linhas = 1, estilo = S20); return }
    val modo = b.modo ?: return; val lim = if (b.pequena && b.destaque != null && b.aberta(b.destaque!!.id)) 2 else modo.pedidos; val vis = if (b.todos || l.size <= lim + (if (lim > 2) 1 else 0)) l else l.take(lim)
    Column(modifier) { Row(Modifier.padding(top = 2.dp, bottom = 8.dp).semantics { heading() }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { PontoRosa(); T("Espera você", estilo = Letra.sForte.copy(lineHeight = 20.sp), linhas = 1) }
        if (modo == ModoDaMesa.LARGA) for (par in vis.chunked(2)) Row(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(14.dp)) { for (p in par) key(p.id) { Pedido(t, b, p, Modifier.weight(1f)) }; if (par.size == 1) Spacer(Modifier.weight(1f)) } else for (p in vis) key(p.id) { Pedido(t, b, p, Modifier.padding(bottom = 8.dp)) }
        if (vis.size < l.size || b.todos && l.size > lim) Box(Modifier.toquePc(null, 16.dp, cor = Cor.bu) { b.todos = !b.todos }.heightIn(min = 32.dp).padding(horizontal = 8.dp), Alignment.CenterStart) { S(if (b.todos) "Menos" else "Mais ${l.size - vis.size}: ${l.drop(vis.size).mapNotNull { b.lei.frente(it.frente)?.nome }.distinct().joinToString(", ")}", linhas = 1) } } }
/** Uma linha com o que ela pergunta e o botão de responder ali mesmo; clicar abre o resto. */
@OptIn(ExperimentalLayoutApi::class) @Composable private fun Pedido(t: TelaViva, b: Bancada, p: EsperaEle, modifier: Modifier) { val est = b.est; val lei = b.lei; val cs = est.cs; val f = lei.frente(p.frente); val pd = est.peca(p.peca)?.takeIf { p.tipo == "ok" }; val x = pd?.conteudo?.get("pedidos").lista()?.firstOrNull()?.obj(); val v = remember(x) { x?.let { Verbos(it.txt("motivo"), it.txt("comando")) } }; val pergunta = v?.titulo ?: p.pergunta; val aberto = b.pedido == p.id; val inter = remember { MutableInteractionSource() }; val passa by inter.collectIsHoveredAsState(); val sombra by animateDpAsState(if (passa) 13.dp else 7.dp, some(140), label = "sombra")
    fun ok(sim: Boolean) { b.pedido = null; if (pd == null || v == null) return; est.responde(pd, sim); lei.avisa("${f?.nome ?: "Pedido"}: ${(if (sim) v.feito else v.negado).replaceFirstChar { it.lowercase() }}") }
    fun responder() { b.pedido = null; lei.semAviso(); lei.responde(p); t.focaCaixa() }
    fun escolher() { val fala = est.peca(p.peca)?.conteudo?.txt("fala"); cs.mv.escopo.launch { val d = cs.porta.duvidas.find { it.fala == fala } ?: run { cs.porta.ler(); cs.porta.duvidas.find { it.fala == fala } }; if (d == null) est.rede.jaMudou() else folhaDoAssunto(t.casca, cs, d) { id -> est.voltaPara(id); est.rede.jaMudou() } } }
    Box(modifier.fillMaxWidth().solta(RoundedCornerShape(20.dp), altura = sombra).clip(RoundedCornerShape(20.dp)).hoverable(inter).clickable(inter, null, onClickLabel = if (aberto) "Recolher" else "Ver o resto") { if (p.tipo == "destaque") b.mostraDestaque(p.id) else b.pedido = if (aberto) null else p.id }) {
        if (!aberto) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 9.dp, top = if (b.pequena) 7.dp else 9.dp, bottom = if (b.pequena) 7.dp else 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { FrenteEscrita(f, 20.dp, cor = Cor.tx); T(pergunta, Modifier.padding(top = 4.dp), M16) }
            when (p.tipo) { "destaque" -> Botao("Ver", { b.mostraDestaque(p.id) }, altura = 44.dp, lado = 20.dp); "ok" -> if (v != null) Botao(v.sim, { ok(true) }, altura = 44.dp, lado = 20.dp); "duvida" -> Botao("Escolher", { escolher() }, altura = 44.dp, lado = 20.dp); else -> Botao("Responder", { responder() }, altura = 44.dp, lado = 20.dp) } }
        else Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp)) { FrenteEscrita(f, cor = Cor.tx); T(pergunta, Modifier.padding(vertical = 4.dp), Letra.t1); if (p.texto.isNotEmpty()) T(p.texto); if (v?.apoio?.isNotEmpty() == true) S(v.apoio, Modifier.padding(top = 4.dp)); val comando = x?.txt("comando").orEmpty(); if (comando.isNotEmpty()) S(comando, Modifier.padding(top = 6.dp), linhas = 6)
            FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) { when (p.tipo) { "ok" -> if (v != null) { Botao(v.sim, { ok(true) }, tom = Tom.PRINCIPAL, altura = 44.dp, lado = 20.dp); Botao(v.nao, { ok(false) }, tom = Tom.TEXTO, altura = 44.dp) }; "duvida" -> Botao("Escolher", { escolher() }, tom = Tom.PRINCIPAL, altura = 44.dp); else -> { Botao("Responder", { responder() }, tom = Tom.PRINCIPAL, altura = 44.dp, lado = 20.dp); Botao("Não precisa", { b.pedido = null; lei.dispensa(p) }, tom = Tom.TEXTO, altura = 44.dp) } } } } } }
