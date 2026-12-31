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

/** 1920: 300, livre e 330, vão de 36, pé de 214. 3440: 440, livre e 480, vão de 56, pé de 270, conteúdo da peça em 1,25. Até 1500: 230, livre e 270. */
@Composable internal fun MesaNoPc(t: TelaViva, cs: Conversas, w: Float, largo: Boolean) {
    val est = EstadoDaMesa.de(cs, if (largo) "largo" else "pc"); val m = t.casca.mesa ?: return; val dens = LocalDensity.current; val e = rememberCoroutineScope(); val vibra = vibrador(); val mao = remember(est) { Mao(est, e, vibra) }; mao.calmo = LocalCalmo.current; mao.densidade = dens.density
    VidaDaMesa(t, cs, est); est.abrirConversa = { abreConversaDaMesa(t, it) }
    val apertada = w < 1430f; val semConversa = w < 1040f; val esq = if (largo) 440.dp else if (apertada) 230.dp else 300.dp; val dir = if (largo) 480.dp else if (apertada) 270.dp else 330.dp; val vao = if (largo) 56.dp else if (apertada) 24.dp else 36.dp
    val zl = if (largo) 1.13f else 1f; var naCaixa by remember { mutableStateOf(false) }; val raiz = remember { arrayOfNulls<LayoutCoordinates>(1) }; val abre = { p: PecaDaMesa -> abridorDaPeca(t, cs, p)?.invoke(); Unit }

    /* ---- teclas: letra em qualquer lugar cai na caixa; o Esc desfaz uma coisa por vez ---- */
    DisposableEffect(t, est) { t.tecla = { k, antes -> tecla(t, est, mao, k, antes, naCaixa) }; onDispose { t.tecla = null; mao.larga(false) } }
    LaunchedEffect(Unit) { repeat(60) { if (t.lugarDoCampo() != null) { t.focaCaixa(); return@LaunchedEffect }; withFrameNanos { } } }

    CompositionLocalProvider(LocalAbrePeca provides abre, LocalAbreImagens provides { l, i -> abreImagens(t, cs, l, i) }) { Box(Modifier.fillMaxSize().onPlaced { raiz[0] = it }) {
        Row(Modifier.fillMaxSize().padding(start = if (largo) 32.dp else if (apertada) 8.dp else 14.dp, end = if (largo) 60.dp else if (apertada) 24.dp else 36.dp, top = if (largo) 40.dp else 26.dp), Arrangement.spacedBy(vao)) {
            if (!semConversa) Ampliada(zl) { Column(Modifier.width(esq / zl).fillMaxHeight().padding(bottom = 26.dp)) { T("Mesa", Modifier.padding(bottom = 14.dp), Letra.h.copy(fontSize = 34.sp, lineHeight = 42.sp)); AConversa(t, est, Modifier.weight(1f)) } }
            Column(Modifier.weight(1f).fillMaxHeight().zIndex(if (mao.id != null) 2f else 0f)) {
                Superficie(est, mao, largo, Modifier.weight(1f).fillMaxWidth().zIndex(if (mao.id != null) 1f else 0f))
                Pe(t, cs, est, m, mao, w, largo) { naCaixa = it }
            }
            Ampliada(zl) { Column(Modifier.width(dir / zl).fillMaxHeight().onPlaced { mao.lista = it }.padding(bottom = 22.dp)) { ALista(est, mao, Modifier.weight(1f)); OsTrabalhos(est) } }
        }
        Selo(mao) { raiz[0] }
    } }
}
@Composable private fun Ampliada(z: Float, conteudo: @Composable () -> Unit) { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides if (z == 1f) d else Density(d.density * z, d.fontScale), content = conteudo) }

private fun tecla(t: TelaViva, est: EstadoDaMesa, mao: Mao, k: KeyEvent, antes: Boolean, naCaixa: Boolean): Boolean {
    if (k.type != KeyEventType.KeyDown) return false; val vazia = t.escrito.text.isEmpty()
    if (antes) return when {
        k.key == Key.Escape -> if (mao.id != null) { mao.larga(false); true } else if (est.editando != null || est.caixa.ditado != null) false else if (est.sel.isNotEmpty() || est.maisUma) { est.soltaTudo(); true } else if (est.lendo && !est.respondendo) { est.recolhe(); true } else est.paraEla()
        // com texto na caixa, ou dentro de um campo, o Ctrl Z é do texto
        k.key == Key.Z && k.isCtrlPressed && !k.isAltPressed && est.editando == null && (vazia || !naCaixa) -> est.desfaz(k.isShiftPressed)
        else -> false
    }
    if (est.editando != null || naCaixa || k.isCtrlPressed || k.isAltPressed || k.isMetaPressed) return false
    val i = mao.foco ?: est.sel.singleOrNull(); if (i != null && est.naMesa(i)) { val l = est.lugares.getValue(i); when (k.key) {
        Key.Delete, Key.Backspace -> { est.guarda(if (i in est.sel) est.sel else listOf(i)); return true }; Key.Plus, Key.Equals, Key.NumPadAdd -> { est.tamanho(i, l.t.maior()); return true }; Key.Minus, Key.NumPadSubtract -> { est.tamanho(i, l.t.menor()); return true }
        Key.DirectionLeft -> { est.move(i, -1, 0); return true }; Key.DirectionRight -> { est.move(i, 1, 0); return true }; Key.DirectionUp -> { est.move(i, 0, -1); return true }; Key.DirectionDown -> { est.move(i, 0, 1); return true }
        Key.Enter, Key.NumPadEnter, Key.Spacebar -> if (mao.foco != null) { est.aponta(i, k.isShiftPressed); return true } } }
    val c = k.utf16CodePoint; if (c > 32 && c != 127 && c < 0xE000) t.focaCaixa() // a letra em si chega depois da tecla e já cai na caixa
    return false
}

/* ---------- a mesa ---------- */
@Composable private fun Superficie(est: EstadoDaMesa, mao: Mao, largo: Boolean, modifier: Modifier) = BoxWithConstraints(modifier.onPlaced { mao.mesa = it }) {
    val z = if (largo) 1.25f else 1f; val d = LocalDensity.current.density; val W = maxWidth.value; val C = colunasDaMesa(W, largo); val R = linhasDaMesa(maxHeight.value, largo); val cw = (W - 16 * z * (C - 1)) / C
    mao.vao = 16 * z * d; mao.passo = Offset((cw + 16 * z) * d, 76 * z * d); LaunchedEffect(est, C, R) { est.mede(C, R) }
    if (!est.pronta || est.grade.C != C || est.grade.R != R) { if (!est.pronta) MesaVazia(est, 36); return@BoxWithConstraints }
    val vis = est.visiveis; val solta = mao.trazida?.takeIf { i -> vis.none { it.id == i } }?.let { LugarNaMesa(it) }; val todas = if (solta != null) vis + solta else vis; val (saem, saiu) = rememberSaindo(todas); val previa = mao.previa; SideEffect { mao.abriu = true }
    // o lugar em que ela vai cair
    val v = mao.id?.let { i -> previa?.out?.get(i) }?.takeIf { mao.junta == null && !mao.guarda }; if (v != null) { val r = mao.caixa(v); val bu = Cor.bu; val tr = Cor.tr; Spacer(Modifier.fillMaxSize().drawBehind { val c = CornerRadius((if (largo) 30.dp else 24.dp).toPx()); drawRoundRect(bu, r.topLeft, r.size, c); drawRoundRect(tr, Offset(r.left + density, r.top + density), Size(r.width - 2 * density, r.height - 2 * density), c, style = androidx.compose.ui.graphics.drawscope.Stroke(2 * density)) }) }
    for (l in saem + todas) key(l.id) { val sai = l in saem; val na = mao.id == l.id; val q = (if (na && mao.pega != Pega.CANTO) null else previa?.out?.get(l.id)) ?: est.grade.ret(l)
        PecaNaTela(est, mao, l, mao.caixa(q), z, sai, previa?.fora?.contains(l.id) == true, { saiu(l.id) }) { soma -> est.aponta(l.id, soma || est.maisUma) } }
    if (todas.isEmpty()) MesaVazia(est, 36)
}

/* ---------- o pé: a forma, o que ela diz e a caixa ---------- */
@Composable private fun Pe(t: TelaViva, cs: Conversas, est: EstadoDaMesa, m: MesaPc, mao: Mao, w: Float, largo: Boolean, aoFoco: (Boolean) -> Unit) { val z = if (largo) 1.18f else 1f; val cx = est.caixa; val casca = t.casca; val mic = microfone(casca); val abrir = seletores(cs, cx); val ctx = LocalContext.current
    val vai = { x: String -> mandaDaCaixa(t, est, x) }; val ditado = cx.ditado
    t.RecebeArquivos("Solte para anexar", "Vai na próxima mensagem", Icone.paperclip) { l -> cs.mv.escopo.launch { cs.anexador.juntar(cx, l) }; t.focaCaixa() }
    val voz = cs.porVoz?.takeIf { it.c === est.atual || it.c.id.isEmpty() }; DisposableEffect(voz) { onDispose { if (voz != null && cs.porVoz === voz && casca.pilha.none { it === t }) voz.sair() } }
    val ouvir = { mic { cs.conversarPorVoz(est.abreVoz()); cs.porVoz?.let { it.aoCriar = est::voltaPara } ?: casca.aviso("Espere a mensagem de antes sair.") } }
    t.AoVoltar(ditado != null || voz != null) { if (voz != null) voz.sair() else cx.ditado?.let { if (it.fase == Ditado.Fase.FALHOU) it.soltar() else it.cancelar() }; true }
    val anexar = { m.abreMenu(listOf(ItemDeMenu(Icone.image, "Fotos e arquivos", acao = abrir.arquivos), ItemDeMenu(Icone.clipboardText, "Colar imagem", "Ctrl+V") { if (!temImagemCopiada(ctx)) casca.aviso("Não há imagem nem arquivo copiado.") else cs.mv.escopo.launch { val l = withContext(Dispatchers.IO) { imagensCopiadas(ctx) }; if (l.isEmpty()) casca.aviso(NAO_LEU_A_COPIADA) else cs.anexador.juntar(cx, l) }; Unit }), m.botao ?: Rect(m.ponteiro, 0f)) }
    val caixa = Caixa(if (est.sel.isEmpty()) "Escreva para a Rami" else "O que fazer com isso?", vai, mais = anexar, mic = { mic { cx.escrever(t.escrito.text.toString()); cs.ditar(cx) } }, voz = ouvir, parar = if (est.atual?.execucao != null && est.atual?.execucao?.parando != true) ({ est.paraEla(); Unit }) else null, linha = linhaDaMesa(t, cs, est),
        extra = if (cx.anexos.isEmpty()) null else ({ AnexosDaCaixa(cs, cx, true) }), pode = cx.anexos.isNotEmpty() && cx.anexos.none { it.estado == Anexo.Estado.ENVIANDO }, modo = if (voz != null) modoVozPc(voz.c, voz) else if (ditado != null) modoDitadoPc(cs, cx, ditado) { if (vai(cx.texto.trim())) t.escreve("") } else null,
        comeco = if (est.sel.isEmpty()) null else ({ Apontadas(est, 210.dp) }), apagaVazia = { est.sel.lastOrNull()?.let { est.solta(it); true } == true })
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = if (largo) 30.dp else 20.dp), Arrangement.spacedBy(if (largo) 38.dp else 26.dp), Alignment.CenterVertically) {
        if (w >= 1430f) Forma(est, if (largo) 190.dp else 140.dp)
        Ampliada(z) { Column(Modifier.weight(1f)) {
            val fala = Modifier.fillMaxWidth().heightIn(min = if (w < 1430f) 62.dp else 72.dp).onPlaced { mao.fala = it }
            if (est.lendo && voz == null) Leitura(est, ((m.alt - 190f) * .8f / z).dp, fala) else Dito(est, Letra.h.copy(fontSize = if (w < 1430f) 23.sp else if (largo) 31.sp else 27.sp, lineHeight = if (w < 1430f) 31.sp else if (largo) 40.sp else 36.sp), 3, fala)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { if (est.comprida && !est.lendo) Sugestao("Ler inteira", 40.dp) { est.leInteira() }; Desfazer(est, 40.dp, 300.dp); for (x in est.sugestoes()) key(x) { Sugestao(x, 40.dp) { vai(x) } } }
                val cv = est.atual ?: cx; val p = planoDaCaixa(cs, cv) { balaoDoPlano(casca, cs, cv, m.botao) }; val o = rememberOrigem(); ControlePc("Modelo, permissão e plano: ${p.texto}", Modifier.origem(o), aoTocar = { m.botao = o.agora(); p.acao() }) { Anel(p.porcento, 20.dp, cor = Cor.tx); S(p.texto, linhas = 1) } }
            Box(Modifier.onFocusChanged { aoFoco(it.hasFocus) }) { CaixaPc(t, caixa) }
        } }
    }
}

/* ---------- a conversa: o que ele disse, o que ela disse e o que ele fez com a mão ---------- */
private sealed interface Linha { val em: Long; class F(val f: FalaDaMesa, val assunto: Boolean) : Linha { override val em get() = f.em }; class A(val a: Ato) : Linha { override val em get() = a.em } }
@Composable private fun AConversa(t: TelaViva, est: EstadoDaMesa, modifier: Modifier) { val falas = est.rede.falas; val atos = est.atos.toList(); val l = remember(falas, atos) { var era = ""; (falas.map { f -> Linha.F(f, f.conversa.id != era).also { era = f.conversa.id } } + atos.map { Linha.A(it) }).sortedByDescending { it.em } }; val bg = Cor.bg; val tr = Cor.tr
    Box(modifier) {
        LazyColumn(Modifier.fillMaxSize().semantics { contentDescription = "Conversa" }, reverseLayout = true, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Bottom), contentPadding = PaddingValues(top = 28.dp)) {
            est.mandando?.let { x -> item("mandando") { Balao(x) } }
            items(l, { if (it is Linha.F) it.f.run else "a${it.em}${(it as Linha.A).a.texto.hashCode()}" }) { x -> when (x) {
                is Linha.F -> Column(Modifier.toque("Abrir a conversa ${x.f.conversa.titulo}", .99f) { abreConversaDaMesa(t, x.f.conversa.id) }, Arrangement.spacedBy(8.dp)) { if (x.assunto) S(x.f.conversa.titulo, linhas = 1, estilo = Letra.sForte); Balao(x.f.texto); val r = remember(x.f.resposta) { falaCurta(x.f.resposta, 160) }; if (r.isNotEmpty()) T(r, estilo = MENOR, cor = Cor.t2, linhas = 5) else if (x.f.andando) S("respondendo", linhas = 1) }
                is Linha.A -> if (x.a.dela) T(x.a.texto, estilo = MENOR, cor = Cor.t2) else S(x.a.texto, Modifier.drawBehind { drawRoundRect(tr, size = Size(3 * density, size.height), cornerRadius = CornerRadius(2 * density)) }.padding(start = 14.dp))
            } }
        }
        Spacer(Modifier.fillMaxWidth().height(28.dp).drawBehind { drawRect(Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0f)))) })
    } }
private val MENOR = Letra.texto.copy(fontSize = 16.sp, lineHeight = 23.sp)
@Composable private fun Balao(x: String) = Box(Modifier.background(Cor.bu, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 10.dp)) { T(semMarcadores(x).trim().ifEmpty { "Anexos" }, estilo = MENOR, linhas = 5) }

/* ---------- à direita: o que espera por ele, o que está guardado, quem trabalha ---------- */
private const val NO_ASSUNTO = 3
@Composable private fun ALista(est: EstadoDaMesa, mao: Mao, modifier: Modifier) { val pede = est.esperam; val assuntos = est.lugaresDaLista; val bg = Cor.bg; val ln = Cor.ln; var abertos by remember { mutableStateOf(emptySet<String>()) }
    Box(modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 26.dp)) {
            if (est.pronta) S(if (pede.isEmpty()) "Nada espera você" else "Espera você", Modifier.padding(bottom = 6.dp)); Column(Modifier.padding(bottom = 18.dp), Arrangement.spacedBy(8.dp)) { for (p in pede) key(p.id) { LinhaDaLista(est, mao, p, true) { } } }
            for ((a, l) in assuntos) if (l.isNotEmpty()) key(a.id) { val todos = a.id in abertos; Column(Modifier.fillMaxWidth().drawBehind { drawLine(ln, Offset.Zero, Offset(size.width, 0f), density) }.padding(top = 7.dp, bottom = 5.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { RoboDoAssunto(est, a, 36.dp); T(a.titulo, Modifier.weight(1f), TITULO_DA_PECA, linhas = 1) }
                for (p in if (todos) l else l.take(NO_ASSUNTO)) key(p.id) { LinhaDaLista(est, mao, p, false) { } }
                if (l.size > NO_ASSUNTO) Box(Modifier.toque { abertos = if (todos) abertos - a.id else abertos + a.id }.height(36.dp).padding(start = 54.dp, end = 12.dp), Alignment.CenterStart) { S(if (todos) "Menos" else "Mais ${l.size - NO_ASSUNTO}", linhas = 1) } } }
        }
        Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(26.dp).drawBehind { drawRect(Brush.verticalGradient(listOf(bg.copy(alpha = 0f), bg))) })
    } }
@Composable internal fun RoboDoAssunto(est: EstadoDaMesa, a: Assunto, largura: Dp) = RoboPequeno(if (a.id.isEmpty()) "ardosia" else Robo.corDoId(a.id), if (a.id.isEmpty()) "chaleira" else Robo.oficioDe(a.titulo), if (est.trabalhando.any { it.dono?.id.orEmpty() == a.id }) "trabalhando" else "parado", largura)
@Composable private fun OsTrabalhos(est: EstadoDaMesa) { val l = est.trabalhando; if (l.isEmpty()) return
    Column(Modifier.padding(top = 14.dp, start = 6.dp, end = 6.dp), Arrangement.spacedBy(10.dp)) { S(if (l.all { it.tipo == "passo" }) "Computadores" else "Trabalhando agora"); for (p in l.take(3)) key(p.id) { Trabalho(est, p, true) }; if (l.size > 3) S("e mais ${l.size - 3}") } }
