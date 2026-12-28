package app.minhavida.novo.notas

import androidx.compose.animation.core.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.minhavida.novo.agenda.*
import app.minhavida.novo.base.*
import app.minhavida.novo.pc.mesa
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlin.math.*

/* A nota aberta, sem a moldura: o título, a linha de estado, o texto, a proposta da Rami e o conflito. Serve ao celular e ao computador. */

/** O que as duas telas fazem com a nota: focar, formatar, pôr foto e link, aceitar, recusar e resolver. */
@Stable internal class Folha(val ed: NotaAberta, val casca: Casca, val pc: Boolean, private val escopo: CoroutineScope, private val vibra: (Vibra) -> Unit, private val seco: () -> Boolean) {
    val viva get() = ed.viva; val e get() = ed.e; val noTexto = FocusRequester(); val noTitulo = FocusRequester(); val doTexto = MutableInteractionSource(); val doTitulo = MutableInteractionSource(); val mexe = MexeLinha(); val rola = ScrollState(0)
    var pagina: LayoutCoordinates? = null; var texto: LayoutCoordinates? = null; var janela = 0; var folgaDeCima = 0f; var folgaDeBaixo = 0f; var dens = 1f; var focado by mutableStateOf(false)

    /** Leva a tela até esta faixa do texto (px, dentro do campo), sem ficar atrás do alto nem da caixa. */
    fun mostra(r: Rect) { val p = pagina?.takeIf { it.isAttached } ?: return; val q = texto?.takeIf { it.isAttached } ?: return; val y = p.localPositionOf(q, Offset.Zero, false).y; mostraNaPagina(y + r.top, y + r.bottom) }
    fun mostraNaPagina(a: Float, b: Float) {
        val s = rola.value; val teto = s + folgaDeCima; val piso = s + janela - folgaDeBaixo; val cabe = b - a < piso - teto
        val alvo = (if (b > piso && cabe) s + b - piso else if (a < teto || b > piso) s + a - teto else return).roundToInt().coerceAtLeast(0)
        escopo.launch { if (seco()) rola.scrollTo(alvo) else rola.animateScrollTo(alvo, some(180)) }
    }
    private fun faixa(i: Int): Rect? { val r = e.layout() ?: return null; val k = e.traco?.takeIf { it.corpo === e.corpo && i in e.corpo.linhas.indices } ?: return null; return Rect(0f, k.topo(r, i), 1f, k.fundo(r, i)) }
    fun mostraLinha(i: Int) { faixa(i)?.let(::mostra) }
    /** Leva ao trecho achado e o acende por um instante. */
    suspend fun acha(q: String) { delay(120); val k = norm(q); val c = e.corpo; val i = c.linhas.indices.firstOrNull { k in norm(if (c.linhas[it].tipo == Tipo.OBJ) textoPuro(c.linhas[it].cru) else c.linha(it)) } ?: return; mostraLinha(i); mexe.acende(setOf(i)) }

    fun foca(noFim: Boolean) { if (noFim) e.noFim(); runCatching { noTexto.requestFocus() } }
    /** O cursor esteve no texto por último: um clique na barra o tira de lá, e formatar o devolve no mesmo lugar. Vindo do título, formata a última linha. */
    var textoPorUltimo = false
    private fun vemProTexto() { if (!focado) foca(!textoPorUltimo) }
    fun formata(t: Tipo) {
        vemProTexto(); val m = Medidas(pc); val s = e.sel; val ls = e.corpo.linhaDe(s.min)..e.corpo.linhaDe(s.max); val era = m.recuo(e.corpo.linhas[ls.first]); e.formata(t); vibra(Vibra.LEVE)
        if (!pc && !seco()) escopo.launch { mexe.formata(ls, if (era > m.recuo(e.corpo.linhas[ls.first])) 6f else -6f) }
    }
    fun negrito() { vemProTexto(); e.negrito(); vibra(Vibra.LEVE) }
    fun recua(d: Int) { if (e.recua(d)) vibra(Vibra.LEVE) }
    fun desfaz() { e.desfaz(); vibra(Vibra.LEVE) }
    fun refaz() { e.refaz(); vibra(Vibra.LEVE) }

    /* ---------- link ---------- */
    fun link(m: Marca? = null) {
        // pondo ou desistindo, ele continua a escrever de onde estava. No computador a folha prende o foco até terminar de sair: insisto até ele vir
        val volta: () -> Unit = if (pc || focado) ({ escopo.launch { repeat(90) { withFrameNanos { }; if (focado) return@launch; foca(false) } } }) else ({})
        if (m != null) { casca.pedeLink(m.url, e.corpo.texto.substring(m.ini, m.fim), volta) { u, t -> e.corpo.marcas.find { it == m }?.let { e.poeLink(it.ini, it.fim, t, u) } }; return }
        vemProTexto(); val s = e.sel; val i = e.corpo.linhaDe(s.min); if (e.corpo.linhas[i].tipo == Tipo.OBJ) return; val b = min(s.max, e.corpo.fim(i))
        casca.pedeLink("", e.corpo.texto.substring(s.min, b), volta) { u, t -> val n = e.corpo.texto.length; e.poeLink(s.min.coerceAtMost(n), b.coerceAtMost(n), t, u) }
    }
    fun opcoesDoLink(m: Marca?, url: String): List<Op?> = listOf(Op(Icone.arrowSquareOut, "Abrir o link") { if (!linkSeguro(url) || !abrirFora(viva.ctx, url)) casca.aviso("Não consegui abrir este link.") }, Op(Icone.copy, "Copiar o endereço") { copiar(viva.ctx, url); casca.aviso("Endereço copiado") }) +
        if (m == null) emptyList() else listOf(Op(Icone.pencilSimple, "Mudar") { link(m) }, Op(Icone.x, "Tirar o link") { e.corpo.marcas.find { it == m }?.let(e::tiraLink) })

    /* ---------- imagem, tabela e código ---------- */
    suspend fun poeFoto(b: ByteArray) {
        val l = viva.guardarFoto(b); if (l == null) { casca.aviso("Não consegui ler esta imagem."); return }
        val i = e.poeObjeto(l); ed.guarda(); val im = imagemDaLinha(l); val w = texto?.size?.width ?: 0; val h = if (im != null && im.largura > 0) w * im.altura.toFloat() / im.largura else 200 * dens
        if (!seco()) escopo.launch { mexe.abre(i, -min(h, 340 * dens)) }; delay(60); mostraLinha(i)
    }
    fun tiraImagem(i: Int, cru: String) { val j = e.corpo.linhas.indices.filter { e.corpo.linhas[it].cru == cru }.minByOrNull { abs(it - i) } ?: return; e.trocaObjeto(j, ""); ed.guarda(); casca.aviso("Imagem tirada", desfazer = { e.desfaz(); ed.guarda() }) }
    fun mudaTabela(i: Int, cru: String) = casca.mudaCru(cru) { n -> if (n != cru && e.corpo.linhas.getOrNull(i)?.cru == cru) { e.trocaObjeto(i, n); ed.guarda() } }
    fun guardaFora(cru: String) { viva.mv.escopo.launch { val b = imagemDaLinha(cru)?.let { i -> withContext(Dispatchers.IO) { runCatching { viva.imagens.ler(i.id) }.getOrNull() } }; val ok = b != null && withContext(Dispatchers.IO) { guardarNasFotos(viva.ctx, b) }; casca.aviso(if (ok) GUARDOU else "Não consegui guardar a imagem") } }

    /* ---------- a Rami e o conflito ---------- */
    fun aceita(p: Proposta) {
        ed.guarda(); val n = viva.nota(ed.id) ?: return; val novas = verProposta(p, n.txt("body")).filter { it.marca == MarcaDaParte.ENTRA }.map { it.texto }.toSet(); val volta = viva.aceita(p); ed.chegou(viva.nota(ed.id), true); vibra(Vibra.MEDIO)
        val ls = e.corpo.linhas.indices.filter { i -> e.corpo.md(i, i) in novas }.toSet(); if (!seco()) escopo.launch { mexe.acende(ls, 1000, 0) }; casca.aviso("Nota mudada", desfazer = { volta(); ed.chegou(viva.nota(ed.id), true) })
    }
    fun recusa(p: Proposta, avisa: Boolean = false) { val volta = viva.recusaComVolta(p); vibra(Vibra.LEVE); if (avisa) casca.aviso("Proposta recusada", desfazer = volta) }
    fun resolve(i: Int, c: ConflitoNota, q: Escolha) {
        val antes = faixa(i)?.height ?: 0f; ed.guarda(); val f = viva.resolve(ed.id, c, q); ed.chegou(viva.nota(ed.id), true); vibra(Vibra.LEVE); casca.aviso("Resolvido", desfazer = { f.volta(); ed.chegou(viva.nota(ed.id), true) })
        val fica = when (q) { Escolha.A -> c.a; Escolha.B -> c.b; Escolha.OS_DOIS -> c.a + "\n" + c.b }.count { it == '\n' } + 1
        if (!seco() && antes > 0) escopo.launch { mexe.abre((i + fica - 1).coerceAtMost(e.corpo.linhas.size - 1), (antes - fica * 40 * dens).coerceAtLeast(0f), 260) }
    }
    /** Manda o pedido. Devolve false para o texto ficar na caixa. */
    fun pede(x: String, semRede: () -> Unit): Boolean { if (viva.semRede) { vibra(Vibra.ERRO); semRede(); return false }; ed.guarda(); viva.pedir(ed.id, ed.titulo.text.toString().trim(), e.corpo.md(), x); return true }
}

@Composable internal fun rememberFolha(casca: Casca, id: String, nova: Boolean, grupo: String, corpo: String, pc: Boolean): Folha {
    val mv = LocalMv.current; val viva = NotasViva.de(mv, LocalContext.current); val e = rememberCoroutineScope(); val v = vibrador(); val calmo = rememberUpdatedState(LocalCalmo.current)
    val f = remember(id) { Folha(NotaAberta(viva, id, nova, grupo, corpo, e), casca, pc, e, v) { calmo.value || casca.mesa?.porTecla == true } }; f.dens = LocalDensity.current.density
    val n = itens("notes").find { it.id == id }; LaunchedEffect(f, n) { f.ed.chegou(n) }; LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { f.ed.guarda() }; DisposableEffect(f) { onDispose { f.ed.sai() } }
    LaunchedEffect(f) { snapshotFlow { f.ed.titulo.text.toString() }.collect { f.ed.tituloMudou() } }
    val a by f.doTexto.collectIsFocusedAsState(); val b by f.doTitulo.collectIsFocusedAsState(); SideEffect { f.focado = a; if (a) f.textoPorUltimo = true else if (b) f.textoPorUltimo = false }; LaunchedEffect(f, a) { if (!a) f.ed.guarda() }
    return f
}
/** O que ela respondeu quando não virou proposta, e o que falhou: aí o pedido volta para a caixa. */
@Composable internal fun RespostaDoPedido(campo: TextFieldState, casca: Casca, f: Folha, semRede: () -> Unit) {
    val r = f.viva.respostas[f.ed.id]; val v = vibrador()
    LaunchedEffect(r) {
        if (r == null) return@LaunchedEffect; f.viva.respostas.remove(f.ed.id); val x = r.resposta; if ((x == null || x.falhou) && campo.text.isEmpty()) campo.setTextAndPlaceCursorAtEnd(r.pedido)
        if (x == null) { v(Vibra.ERRO); semRede() } else { v(if (x.falhou) Vibra.ERRO else Vibra.LEVE); if (!x.proposta) casca.aviso(x.diz.ifEmpty { "Não achei o que mudar" }, ms = 7000) }
    }
}

/** Tocar embaixo do texto continua a nota. Não é clickable: ele juntaria a nota inteira num item só para o leitor de tela. */
internal fun Modifier.noVazio(f: () -> Unit): Modifier = pointerInput(Unit) { detectTapGestures { f() } }

/* ================= o desenho ================= */
/** A letra é mais alta que a linha: puxada para cima, sobra lugar para a perna do j e do p, que o campo cortaria. */
private val TITULO_PC = Letra.h.copy(fontSize = 46.sp, lineHeight = 54.sp, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment(.75f), LineHeightStyle.Trim.None))
/** alto: o que vai no título, vindo de quem chama (a animação da linha até aqui). teclas: as que só o computador tem. */
@Composable internal fun PapelAberto(f: Folha, c: Caderno, modifier: Modifier = Modifier, alto: Modifier = Modifier, teclas: (KeyEvent) -> Boolean = { false }) {
    val ed = f.ed; val e = ed.e; val n = c.nota(ed.id); val p = c.proposta(ed.id); val pc = f.pc; val estilo = if (pc) TITULO_PC else Letra.al; val t2 = Cor.t2
    Column(modifier) {
        Box(alto.padding(start = if (pc) 0.dp else 52.dp).fillMaxWidth().heightIn(min = 48.dp).padding(top = if (pc) 6.5.dp else 3.5.dp, bottom = if (pc) 0.dp else 3.dp)) {
            val novo = p?.titulo?.takeIf { it != ed.titulo.text.toString() }; if (novo != null) T(novo, Modifier.entra(Cor.bu, Cor.ac), estilo) else Titulo(f, estilo.copy(color = Cor.tx), p != null, teclas)
        }
        LinhaDeEstado(ed, c, Modifier.padding(top = if (pc) 2.dp else 8.dp, bottom = if (pc) 26.dp else 16.dp))
        if (p != null && n != null) { Mudancas(f, p, n.txt("body"), pc); return@Column }
        val conf = remember(n?.get("conf"), e.corpo) { ed.conflitos() }
        TextoDaNota(e, pc, Modifier.fillMaxWidth().heightIn(min = 180.dp).onPlaced { f.texto = it }, f.noTexto, f.doTexto, f.mexe, aoMostrar = { f.mostra(it) }, aoLink = f::opcoesDoLink, aoColarImagem = { b -> f.viva.mv.escopo.launch { f.poeFoto(b) } }, teclas = teclas) { i, l ->
            val k = conf.find { it.a + "\n" + it.b == l.cru }
            if (k != null) Conflito(k, c, pc) { q -> f.resolve(i, k, q) } else if (l.cru.trimStart().startsWith("![")) ImagemAberta(f, i, l.cru) else CruDaNota(l.cru) { f.mudaTabela(i, l.cru) }
        }
    }
}
@Composable private fun Titulo(f: Folha, estilo: androidx.compose.ui.text.TextStyle, travado: Boolean, teclas: (KeyEvent) -> Boolean) {
    val pc = f.pc; val desce = { f.e.seleciona(TextRange(0)); f.foca(false) }
    BasicTextField(f.ed.titulo, Modifier.fillMaxWidth().focusRequester(f.noTitulo).semantics { contentDescription = "Título da nota" }.onPreviewKeyEvent { x -> if (x.type == KeyEventType.KeyDown && (x.key == Key.Enter || x.key == Key.NumPadEnter)) { desce(); true } else teclas(x) }, readOnly = travado, textStyle = estilo, cursorBrush = SolidColor(Cor.ac), interactionSource = f.doTitulo,
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), onKeyboardAction = { desce() },
        // o título é uma linha só de sentido: o que vier colado com quebras vira espaço
        inputTransformation = { if ('\n' in asCharSequence()) { val x = asCharSequence().toString().replace(Regex("\\s*\\n\\s*"), " "); replace(0, length, x); placeCursorBeforeCharAt(length) } },
        decorator = { dentro -> if (f.ed.titulo.text.isEmpty()) T("Título", Modifier.graphicsLayer { alpha = .75f }.clearAndSetSemantics { }, estilo, Cor.t2, 1); dentro() })
}
@Composable private fun LinhaDeEstado(ed: NotaAberta, c: Caderno, modifier: Modifier) {
    val n = c.nota(ed.id); val gr = n?.let(c::nomeDoGrupo).orEmpty(); val calmo = LocalCalmo.current
    val estado = when { ed.estado == "escrevendo" -> ed.estado; n == null -> ""; ed.id in c.soAqui && c.semRede -> "guardada só aqui, sobe quando a rede voltar"; ed.estado.isNotEmpty() -> ed.estado; else -> quandoCompleto(n.longo("updated"), c.hoje) }
    val linha = listOf(gr, estado).filter { it.isNotEmpty() }.joinToString(", ").replaceFirstChar { it.uppercase() }; val a = remember { Animatable(1f) }; val vez = remember { intArrayOf(0) }
    LaunchedEffect(linha) { if (vez[0]++ > 0 && !calmo) { a.snapTo(0f); a.animateTo(1f, some(160)) } }
    S(linha, modifier.heightIn(min = 21.dp).graphicsLayer { alpha = a.value })
}
@Composable private fun ImagemAberta(f: Folha, i: Int, cru: String) {
    val menu = rememberMenuzinho(); val ver = { f.casca.folha("Imagem", larguraPc = 900.dp) { h ->
        ImagemDaNota(cru, f.viva, true, Modifier.padding(bottom = 14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Botao(ONDE_GUARDA, { h.fechar(); f.guardaFora(cru) }, Modifier.weight(1f)); Box(Modifier.background(Cor.bu, Forma.pilula)) { BotaoIcone(Icone.trash, "Tirar da nota") { h.fechar(); f.tiraImagem(i, cru) } } }
    }; Unit }
    ImagemDaNota(cru, f.viva, f.pc, Modifier.prende(menu)) { if (f.pc) menu.abre() else ver() }
    if (f.pc) menu.Itens(listOf(Op(Icone.arrowsOutSimple, "Ver maior") { ver() }, Op(Icone.downloadSimple, ONDE_GUARDA) { f.guardaFora(cru) }, Op(Icone.trash, "Tirar da nota") { f.tiraImagem(i, cru) }), "Imagem")
}

/* ---------- a mudança que a Rami propõe: o que entra tem fundo, o que sai vem riscado ---------- */
private fun Modifier.entra(fundo: Color, risco: Color) = drawBehind {
    val f = 10.dp.toPx(); drawRoundRect(fundo, Offset(-f, 0f), Size(size.width + 2 * f, size.height), CornerRadius(14.dp.toPx())); drawRoundRect(risco, Offset(-f, 6.dp.toPx()), Size(3.dp.toPx(), (size.height - 12.dp.toPx()).coerceAtLeast(4.dp.toPx())), CornerRadius(2.dp.toPx()))
}
@Composable private fun Mudancas(f: Folha, p: Proposta, corpo: String, pc: Boolean) {
    val partes = remember(p.id, corpo) { verProposta(p, corpo) }; val cs = remember(partes) { partes.map { lerCorpo(it.texto) } }; val nums = remember(cs) { numerosDaProposta(partes, cs) }; val primeira = partes.indexOfFirst { it.marca != MarcaDaParte.IGUAL }
    Column(Modifier.fillMaxWidth().semantics { paneTitle = "Mudança proposta" }) { for (i in partes.indices) key(p.id, i) { Parte(f, partes[i].marca, cs[i], nums[i], i, partes.take(i).count { it.marca == MarcaDaParte.ENTRA }, i == primeira, pc) } }
}
/** A conta da lista numerada segue pelas partes que ficam. */
private fun numerosDaProposta(partes: List<ParteMarcada>, cs: List<Corpo>): IntArray { val r = IntArray(cs.size); var k = 0; for (i in cs.indices) { val l = cs[i].linhas[0]; if (l.tipo == Tipo.OL && l.nivel == 0) { if (partes[i].marca != MarcaDaParte.SAI) k++; r[i] = k.coerceAtLeast(1) } else { if (l.nivel == 0) k = 0; r[i] = cs[i].numeros()[0] } }; return r }
@Composable private fun Parte(f: Folha, marca: MarcaDaParte, x: Corpo, numero: Int, i: Int, vez: Int, leva: Boolean, pc: Boolean) {
    val entra = marca == MarcaDaParte.ENTRA; val calmo = LocalCalmo.current; val a = remember { Animatable(if (entra && !calmo) 0f else 1f) }; val bu = Cor.bu; val ac = Cor.ac; var onde by remember { mutableStateOf<LayoutCoordinates?>(null) }
    if (entra) LaunchedEffect(Unit) { a.animateTo(1f, tween(240, vez * 40, Curva.fo)) }
    if (leva) LaunchedEffect(Unit) { delay(260); val q = f.pagina?.takeIf { it.isAttached }; val z = onde?.takeIf { it.isAttached }; if (q != null && z != null) { val y = q.localPositionOf(z, Offset.Zero, false).y; f.mostraNaPagina(y, y + z.size.height + 60 * f.dens) } }
    val abre = Modifier.onPlaced { onde = it }.layout { m, k -> val z = m.measure(k); layout(z.width, (z.height * a.value).roundToInt()) { z.placeWithLayer(0, 0) { alpha = a.value } } }
    Column(abre.then(if (entra) Modifier.entra(bu, ac) else Modifier).semantics(true) { stateDescription = if (entra) "Entra" else if (marca == MarcaDaParte.SAI) "Sai" else "" }) {
        for (j in x.linhas.indices) LinhaLida(x, j, pc, numero = if (j == 0) numero else 1, riscada = marca == MarcaDaParte.SAI, primeira = i == 0 && j == 0) { l -> if (l.cru.startsWith("![")) ImagemDaNota(l.cru, f.viva, pc) else CruDaNota(l.cru) }
    }
}
/** Dentro da caixa: o que ela mudou, e o sim ou não. */
internal fun modoDaProposta(p: Proposta, nao: () -> Unit, sim: () -> Unit) = ModoCaixa("proposta:${p.id}", 56.dp) {
    val pc = LocalCasca.current.noPc
    Row(Modifier.fillMaxSize().padding(start = 20.dp, end = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        T(p.diz, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, linhas = 1)
        if (pc) Box(Modifier.toque(aoTocar = nao).height(48.dp).padding(horizontal = 16.dp), Alignment.Center) { T("Não quero", cor = Cor.t2, linhas = 1) } else BotaoIcone(Icone.x, "Não quero", tamanho = 22.dp, aoTocar = nao); Botao("Aceitar", sim, tom = Tom.PRINCIPAL)
    }
}
internal fun modoPedindo(parar: () -> Unit) = ModoCaixa("pedindo", 56.dp) { Row(Modifier.fillMaxSize().padding(start = 20.dp, end = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Gira(22.dp); T("Mexendo na nota", Modifier.weight(1f), cor = Cor.t2, linhas = 1); BotaoIcone(Icone.x, "Parar", tamanho = 22.dp, aoTocar = parar) } }

/* ---------- o mesmo trecho mudou em dois aparelhos ---------- */
@Composable private fun Conflito(k: ConflitoNota, c: Caderno, pc: Boolean, escolhe: (Escolha) -> Unit) {
    val eu = if (pc) "computador" else "celular"; val outro = if (pc) "celular" else "computador"; val hora = { ms: Long -> if (ms > 0) ", " + quandoCompleto(ms, c.hoje) else "" }; val sabe = k.aparelhoA.isNotEmpty(); val meu = k.aparelhoA == eu
    val a = (if (!sabe) "Uma versão" else if (meu) "Neste $eu" else "No $outro") + hora(k.quandoA); val b = (if (!sabe) "Outra versão" else if (meu) "No $outro" else "Neste $eu") + hora(k.em)
    Column(Modifier.fuga(8.dp).fillMaxWidth().solta().padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 12.dp)) {
        T("Este trecho mudou em dois lugares", Modifier.padding(horizontal = 4.dp), Letra.t1); Versao(a, k.a, pc) { escolhe(Escolha.A) }; Versao(b, k.b, pc) { escolhe(Escolha.B) }
        Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp).toque { escolhe(Escolha.OS_DOIS) }.heightIn(min = 48.dp).padding(horizontal = 18.dp), Alignment.Center) { T("Ficar com os dois", estilo = Letra.botao) }
    }
}
@Composable private fun Versao(nome: String, md: String, pc: Boolean, aoTocar: () -> Unit) { val x = remember(md) { lerCorpo(md) }; Column(Modifier.padding(top = 10.dp).fillMaxWidth().toque(escala = .98f, aoTocar = aoTocar).background(if (Cor.escuro) Cor.bu else Cor.bg, Forma.linha).padding(horizontal = 16.dp, vertical = 12.dp)) { S(nome); for (i in x.linhas.indices) LinhaLida(x, i, pc, apertada = true) { l -> CruDaNota(l.cru) } } }
