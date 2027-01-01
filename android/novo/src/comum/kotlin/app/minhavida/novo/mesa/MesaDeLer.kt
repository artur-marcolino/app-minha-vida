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

/**
 * A Mesa do celular desde a 2.6: a resposta no centro, do tamanho de ler; o resto em quatro ícones; o que precisa dele preso no pé.
 * Desenho aprovado em 31/12/2026; medidas e regras em docs/nativo/MESA.md, "A Mesa do celular". O computador, inclusive a janela estreita, continua em MesaNoPc.kt e MesaNoCelular.kt.
 */
private sealed interface NaLinha { val chave: String }
private class UmaFala(val f: FalaDaMesa) : NaLinha { override val chave get() = f.peca }
private class UmDestaque(val d: Destaque) : NaLinha { override val chave get() = d.id }
private class QueSaiu(val e: Enviada) : NaLinha { override val chave get() = "saiu:${e.em}" }
/** As falas em ordem, com cada destaque logo depois da resposta que o trouxe. */
private fun emLinha(falas: List<FalaDaMesa>, ds: List<Destaque>, e: Enviada?): List<NaLinha> { val out = ArrayList<NaLinha>(); val porFala = ds.groupBy { it.fala }; val runs = falas.map { it.run }.toSet(); val soltos = ds.filter { it.fala !in runs }.sortedBy { it.em }.toMutableList()
    for (f in falas) { while (soltos.isNotEmpty() && soltos[0].em < f.em) out += UmDestaque(soltos.removeAt(0)); out += UmaFala(f); porFala[f.run]?.sortedBy { it.em }?.forEach { out += UmDestaque(it) } }
    soltos.forEach { out += UmDestaque(it) }; if (e != null) out += QueSaiu(e); return out }

/** Com algo escolhido, ou com um Desfazer à espera, a caixa não se recolhe: é nela que estão as ações. */
@Composable internal fun BarrasAVista(t: TelaViva, est: EstadoDaMesa) { val quer = t.naFrente && (est.sel.isNotEmpty() || est.leitura.aviso != null || est.leitura.alvo != null); val c = t.casca; LaunchedEffect(quer) { if (quer) snapshotFlow { c.barraCaixa && c.barraAlto }.collect { if (!it) c.barras(true) } } }

/** O que as três telas da Mesa do celular têm em comum. */
@Composable internal fun PalcoDaLeitura(t: TelaViva, cs: Conversas, conteudo: @Composable BoxScope.(EstadoDaMesa, Leva) -> Unit) { val est = EstadoDaMesa.de(cs, "leitura"); val vibra = vibrador(); val m = remember(est) { Leva(est.leitura, est, vibra) }
    est.abrirConversa = { abreConversaDaMesa(t, it) }; LaunchedEffect(est) { est.mede(1, 99) }; val abre = { p: PecaDaMesa -> abridorDaPeca(t, cs, p)?.invoke(); Unit }
    CompositionLocalProvider(LocalAbrePeca provides abre, LocalAbreImagens provides { l, i -> abreImagens(t, cs, l, i) }) { Box(Modifier.fillMaxSize().onPlaced { m.raiz = it }) { conteudo(est, m) } } }

@Composable internal fun MesaDeLer(t: TelaViva, cs: Conversas) = PalcoDaLeitura(t, cs) { est, m ->
    val casca = t.casca; val lei = est.leitura; val dens = LocalDensity.current; val e = rememberCoroutineScope(); val calmo = LocalCalmo.current; val foco = LocalFocusManager.current
    VidaDaMesa(t, cs, est); DisposableEffect(est) { onDispose { lei.saiu(); est.soltaTudo() } }
    CaixaDaLeitura(t, cs, est, m); BarrasAVista(t, est); t.AoVoltar(est.sel.isNotEmpty() || lei.alvo != null) { if (est.sel.isNotEmpty()) est.soltaTudo() else lei.tira(); true }
    val lista = rememberLazyListState(); val topo = topoDaTela(); val pe = rodape(); val fixas = est.visiveis; val teclado = alvoDoTeclado(); val sobe = with(dens) { if (teclado > 0) maxOf(0.dp, teclado.toDp() - pe + 8.dp) else 0.dp }
    val falas = lei.falas; val ds = est.rede.destaques; val linhas = remember(falas, ds, lei.enviada) { emLinha(falas, ds, lei.enviada) }; val grande = lei.grande; val ultima = falas.lastOrNull()?.peca; val baixo = pe + with(dens) { (casca.caixaPx + casca.presaPx).toDp() } + (if (casca.presaPx > 0) 8.dp else 0.dp)
    LaunchedEffect(est.rede.falas, est.presa) { lei.enviadaChegou() }

    /* o alto */
    val s = est.sel.size; t.UsaAlto(AltoDaTela(ponto = false, esquerda = if (s > 0) BotaoAlto(Icone.x, "Soltar") { est.soltaTudo() } else null, meio = { if (s > 0) T(if (s == 1) "1 escolhida" else "$s escolhidas", Modifier.weight(1f).align(Alignment.CenterVertically).padding(start = 12.dp), Letra.forte.copy(lineHeight = 22.sp), linhas = 1) else QuatroIcones(lei) { q -> t.ir("chat/consultar", "tipo" to q.name) } }))
    /* o pé */
    var ancora by remember { mutableStateOf<String?>(null) } // onde a tela abriu: a chave da linha, ou vazia para o fim. Nula: ele, ou algo que chegou, já a levou para outro lugar
    val vistos by remember(lista) { derivedStateOf { val i = lista.layoutInfo; i.visibleItemsInfo.filter { it.offset < i.viewportEndOffset - 200 * dens.density && it.offset + it.size > 150 * dens.density - i.beforeContentPadding }.map { it.key }.toSet() } }
    val pede = lei.pede.filter { it.tipo != "destaque" || it.id !in vistos }; val verGrande = { id: String -> voltaAMesa(casca); ancora = null; lei.mostraGrande(id); e.launch { delay(60); val i = linhas.indexOfFirst { it.chave == id }; if (i >= 0) if (calmo) lista.scrollToItem(i) else lista.animateScrollToItem(i) }; Unit }
    val abreFolha = { foco.clearFocus(); folhaDoQueEspera(t, cs, est, verGrande) }; val lendo = !casca.barraCaixa; t.UsaLinhaPresa(if (pede.isEmpty()) null else ({ LinhaQuePede(lei, pede, lendo, abreFolha) }))
    LaunchedEffect(lei.focar) { if (lei.focar > 0 && lei.alvo != null) { casca.barras(true); delay(80); t.focaCaixa() } }
    LaunchedEffect(lei.abreFolha) { if (lei.abreFolha > 0) { lei.abreFolha = 0; abreFolha() } }; LaunchedEffect(lei.abrePeca) { lei.abrePeca?.let { lei.abrePeca = null; t.ir("chat/peca", "id" to it) } }

    /* a rolagem: abre na primeira resposta nova; sem nova, no destaque que espera por ele, inteiro; sem ele, no fim */
    var posta by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }; var tocou by remember { mutableLongStateOf(0L) }
    LaunchedEffect(est.pronta && linhas.isNotEmpty()) { if (est.pronta && linhas.isNotEmpty() && !posta) { val nova = linhas.firstOrNull { it is UmaFala && !it.f.vista && !it.f.andando } ?: linhas.firstOrNull { it is UmDestaque && it.d.id == lei.grande?.id && it.d.espera }; ancora = nova?.chave.orEmpty(); val i = linhas.indexOfFirst { it.chave == ancora }; if (i >= 0) lista.scrollToItem(i) else lista.scrollToItem(linhas.lastIndex, 100_000); posta = true } }
    // a caixa, a linha do pé e as fixadas são medidas depois da primeira conta: até ele tocar, a posição se refaz, ou o fim fica atrás da caixa
    LaunchedEffect(posta, baixo, fixas.isEmpty()) { val a = ancora; if (posta && a != null && tocou == 0L && lei.enviada == null) { withFrameNanos { }; val i = linhas.indexOfFirst { it.chave == a }; if (i >= 0) lista.scrollToItem(i) else if (a.isEmpty()) lista.scrollToItem(linhas.lastIndex, 100_000) } }
    // a que ele mandou sobe para perto do alto e fica lá enquanto a resposta cresce, até ele tocar
    var segue by remember { mutableStateOf(false) }; LaunchedEffect(lei.enviada) { if (lei.enviada != null) { segue = true; tocou = 0L; ancora = null } }; LaunchedEffect(segue, linhas.size, est.resposta().length / 60) { if (segue && posta && linhas.isNotEmpty()) { val i = linhas.indexOfLast { it is QueSaiu || it is UmaFala }; if (i >= 0) lista.scrollToItem(i) } }
    // destaque que chega: a tela só anda até ele se ele não estiver lendo nem mexendo
    var tinha by remember { mutableStateOf<Set<String>?>(null) }; LaunchedEffect(ds.map { it.id + it.em }) { val era = tinha; tinha = ds.map { it.id + it.em }.toSet(); val d = ds.lastOrNull { era != null && it.id + it.em !in era } ?: return@LaunchedEffect
        val ocupado = !t.naFrente || casca.folhaAtual != null || est.sel.isNotEmpty() || t.escrito.text.isNotBlank() || teclado > 0 || System.currentTimeMillis() - tocou < 10_000 || falas.any { !it.vista && it.peca in vistos }; if (!ocupado && lei.grande?.id == d.id) { ancora = null; delay(80); val i = linhas.indexOfFirst { it.chave == d.id }; if (i >= 0) if (calmo) lista.scrollToItem(i) else lista.animateScrollToItem(i) } }
    // chegou ao fim: os ícones e a caixa voltam
    LaunchedEffect(lista) { snapshotFlow { lista.canScrollForward }.collect { if (!it && t.naFrente) casca.barras(true) } }
    // lida: o fim dela passou por cima do pé
    val vida = LocalLifecycleOwner.current.lifecycle; LaunchedEffect(lista, est) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { snapshotFlow { if (!posta || !t.naFrente || casca.folhaAtual != null || casca.menuAberto) emptyList() else { val i = lista.layoutInfo; val fim = i.viewportEndOffset - i.afterContentPadding + 40 * dens.density; i.visibleItemsInfo.filter { it.offset + it.size - 30 * dens.density <= fim }.map { it.key.toString() } } }.collectLatest { l -> if (l.isNotEmpty()) { delay(350); lei.leu(l.filter { k -> ehFala(k) && lei.falas.any { it.peca == k && !it.andando && it.resposta.isNotEmpty() } }) } } } }

    if (linhas.isEmpty()) Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, bottom = 20.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
        if (!est.pronta) { if (est.rede.semRede) S("Sem conexão. A mesa aparece quando ela voltar.") else Demorando { S("Abrindo a mesa") } } else { T("A mesa está livre.", estilo = Letra.h.copy(lineHeight = 44.sp)); S("${if (pede.isEmpty()) "Nada espera você. " else ""}Pergunte, e a resposta aparece aqui.") } }
    else LazyColumn(Modifier.fillMaxSize().graphicsLayer { alpha = if (posta) 1f else 0f }.pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); tocou = System.currentTimeMillis(); segue = false } } }, lista, PaddingValues(start = 24.dp, end = 24.dp, top = topo + 66.dp + if (fixas.isEmpty()) 0.dp else 54.dp, bottom = baixo + 48.dp + sobe)) {
        items(linhas, { it.chave }, { it::class }) { x -> when (x) {
            is UmaFala -> UmaResposta(t, est, m, x.f, x.f.peca == ultima && lei.enviada == null, s > 0)
            is UmDestaque -> if (grande?.id == x.d.id) DestaqueGrande(t, est, x.d) { verGrande(x.d.id) } else DestaqueRecolhido(est, x.d) { verGrande(x.d.id) }
            is QueSaiu -> Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 30.dp)) { FalaDele(x.e.texto); T(est.fazendoAgora().ifEmpty { "Pensando" }, Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, LETRA_DE_LER, Cor.t2) }
        } } }

    /* o texto some por trás dos ícones; as fixadas moram embaixo deles e saem junto */
    val vista by animateFloatAsState(if (casca.barraAlto || s > 0) 1f else 0f, some(200), label = "alto"); val bg = Cor.bg; val altoPx = topo + if (fixas.isEmpty()) 74.dp else 138.dp; val solido = if (fixas.isEmpty()) .84f else .9f
    Spacer(Modifier.fillMaxWidth().height(altoPx).graphicsLayer { translationY = -(1 - vista) * (size.height - topo.toPx()) }.drawBehind { drawRect(Brush.verticalGradient(0f to bg, solido to bg, 1f to bg.copy(alpha = 0f))) })
    if (fixas.isNotEmpty()) Row(Modifier.padding(top = topo + 62.dp).graphicsLayer { translationY = -(1 - vista) * 190 * density }.then(if (vista == 0f) Modifier.clearAndSetSemantics { } else Modifier).fillMaxWidth().naoPuxaMenu().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp), Arrangement.spacedBy(8.dp)) { for (l in fixas) key(l.id) { Pastilha(est, m, l.id) { if (ehFala(l.id)) lei.donoDe(l.id)?.let { abreConversaDaMesa(t, it.id) } else t.ir("chat/peca", "id" to l.id) } } }
    NaMao(m) { id, _ -> DentroDaPastilha(est, id, Modifier.fillMaxWidth()) }
}

internal val LETRA_DE_LER = Letra.texto.copy(fontSize = 18.sp, lineHeight = 28.sp)
private val FRASE_GRANDE = Letra.h.copy(fontSize = 27.sp, lineHeight = 35.sp)

/** Agentes, Arquivos, Agenda e Respostas, com nome. O número é só do que ele ainda não abriu; em Agentes, de quem trabalha. */
@Composable private fun RowScope.QuatroIcones(lei: LeituraDaMesa, aoTocar: (Consulta) -> Unit) { val d = LocalDensity.current; val pl = Cor.pl
    BoxWithConstraints(Modifier.weight(1f).padding(start = 10.dp)) { val cabe = maxWidth.value / 262f; CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(max(1f, cabe)))) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { for (c in Consulta.entries) key(c) { val novos = lei.contagem(c); val n = if (c == Consulta.AGENTES) lei.trabalhando().size else novos
        val nome = c.nome + (if (c == Consulta.AGENTES && n > 0) ", $n trabalhando" else "") + if (novos > 0) ", $novos ${if (c == Consulta.AGENDA || c == Consulta.RESPOSTAS) (if (novos > 1) "novas" else "nova") else if (novos > 1) "novos" else "novo"}" else ""
        Column(Modifier.toque(nome, .94f) { aoTocar(c) }.heightIn(min = 52.dp).widthIn(min = 48.dp), Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Row(Modifier.height(22.dp).drawBehind { if (c == Consulta.AGENTES && novos > 0) drawCircle(pl, 4.dp.toPx(), Offset(size.width + 5.dp.toPx(), 3.dp.toPx())) }, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { Ic(when (c) { Consulta.AGENTES -> Icone.robot; Consulta.ARQUIVOS -> Icone.fileText; Consulta.AGENDA -> Icone.calendarBlank; Consulta.RESPOSTAS -> Icone.chatText }, 22.dp, pl); if (n > 0) T("$n", estilo = Letra.sForte.copy(lineHeight = 18.sp), cor = pl, linhas = 1) }
            S(c.nome, linhas = 1, estilo = Letra.s.copy(lineHeight = 18.sp)) } } } } } }

@Composable private fun ColumnScope.FalaDele(texto: String) = T(semMarcadores(texto).trim().ifEmpty { "Anexo" }, Modifier.align(Alignment.End).widthIn(max = 300.dp).background(Cor.bu, RoundedCornerShape(24.dp)).padding(start = 18.dp, end = 18.dp, top = 11.dp, bottom = 12.dp), linhas = 4)

/** Uma pergunta dele e a resposta. Inteira na nova e na última; das já lidas, a frase principal e "Ler inteira", que abre aqui mesmo. */
@Composable private fun UmaResposta(t: TelaViva, est: EstadoDaMesa, m: Leva, f: FalaDaMesa, ultima: Boolean, escolhendo: Boolean) { val lei = est.leitura; val sel = f.peca in est.sel; val nova = !f.vista && !f.andando || lei.eramNovas[f.peca] == true; val ac = Cor.ac; val sf = Cor.sf; val hoje = hojeAgora(); val frente = lei.frente(f.frente)
    val viva = est.atual?.id == f.conversa.id && f.andando; val texto = if (viva) est.resposta() else f.resposta; val (frase, resto) = remember(texto) { principalDe(texto) }; val inteira = nova || ultima || f.andando || lei.abertas[f.peca] == true; val a by animateFloatAsState(if (escolhendo && !sel) .35f else 1f, some(160), label = "escolhida")
    Column(Modifier.graphicsLayer { alpha = a }.drawBehind { if (sel) { val q = 12.dp.toPx(); val r = Size(size.width + 2 * q, size.height + 2 * q - 12.dp.toPx()); drawRoundRect(sf, Offset(-q, -q), r, CornerRadius(34.dp.toPx())); drawRoundRect(ac, Offset(-q, -q), r, CornerRadius(34.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5f * density)) } }.fillMaxWidth().segura(m, f.peca, f.titulo, fala = true) { }.padding(top = 8.dp, bottom = 30.dp)) {
        FalaDele(f.texto)
        Row(Modifier.padding(top = 4.dp).toque("Abrir a conversa ${frente?.nome ?: f.conversa.titulo}", .98f) { if (escolhendo) m.est.let { if (sel) it.solta(f.peca) else m.segurou(f.peca) } else abreConversaDaMesa(t, f.conversa.id) }.heightIn(min = 48.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Sinal(frente); T(frente?.nome ?: f.conversa.titulo, Modifier.weight(1f, false), Letra.sForte, Cor.pl, 1); S(quandoDaMesa(f.em, hoje), linhas = 1); if (nova) T("nova", Modifier.background(Cor.bu, RoundedCornerShape(10.dp)).padding(start = 9.dp, end = 9.dp, top = 1.dp, bottom = 2.dp), Letra.sForte, linhas = 1); Ic(Icone.caretRight, 14.dp, Cor.t2) }
        if (texto.isEmpty()) T(if (viva) est.fazendoAgora().ifEmpty { "Pensando" } else if (f.andando) "Pensando" else "Sem texto nesta resposta.", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, LETRA_DE_LER, Cor.t2)
        else { if (frase.isNotEmpty()) T(frase, Modifier.semantics { heading() }, if ((nova || ultima || f.andando) && frase.length <= 100) FRASE_GRANDE else Letra.t1)
            if (inteira) { if (resto.isNotEmpty()) RestoDaResposta(resto, Modifier.padding(top = if (frase.isEmpty()) 0.dp else 12.dp)); if (viva) est.fazendoAgora().let { if (it.isNotEmpty() && it != "Pensando") S(it, Modifier.padding(top = 12.dp), linhas = 1) } }
            else if (resto.isNotEmpty()) Row(Modifier.toque("Ler inteira: ${f.titulo}", .98f) { lei.abertas[f.peca] = true }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { T("Ler inteira", estilo = Letra.forte.copy(fontSize = 16.sp, lineHeight = 22.sp), linhas = 1) } }
    } }
/** O corpo, com a pergunta do fim em destaque: é ela que espera por ele. */
@Composable internal fun RestoDaResposta(resto: String, modifier: Modifier = Modifier) { val (corpo, pergunta) = remember(resto) { val u = resto.substringAfterLast("\n\n"); if (u.trimEnd().endsWith("?") && "\n" !in u.trim() && u.length < 200 && !u.trimStart().startsWith("|")) resto.dropLast(u.length).trimEnd() to u.trim() else resto to "" }
    Column(modifier) { if (corpo.isNotEmpty()) TextoFormatado(corpo, estilo = LETRA_DE_LER); if (pergunta.isNotEmpty()) TextoFormatado(pergunta, Modifier.padding(top = if (corpo.isEmpty()) 0.dp else 14.dp), estilo = LETRA_DE_LER.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)) } }

/* ---------- o destaque ---------- */
@Composable private fun Figura(est: EstadoDaMesa, d: Destaque, modifier: Modifier) { val a = d.arquivo; if (a != null && a.txt("tipo").startsWith("image/")) coil3.compose.AsyncImage(est.cs.anexador.endereco(a.txt("arquivo")), null, est.cs.anexador.imagens, modifier.background(Cor.sf), contentScale = androidx.compose.ui.layout.ContentScale.Crop, alignment = Alignment.TopCenter) else Box(modifier.background(Cor.bu), Alignment.Center) { Ic(if (d.alvo.startsWith("arq_")) Icone.fileText else Icone.robot, 28.dp, Cor.pl) } }
private fun abreFigura(t: TelaViva, est: EstadoDaMesa, d: Destaque) { val a = d.arquivo; if (a != null && a.txt("tipo").startsWith("image/")) abreImagens(t, est.cs, listOf(a), 0) else if (a != null) t.ir("chat/arquivo", "c" to d.conversa, "id" to a.txt("arquivo")) else if (d.alvo.startsWith("pc_")) t.ir("chat/peca", "id" to d.alvo) else t.ir("chat/agente", "id" to d.alvo) }
private fun respostaDele(d: Destaque) = when (d.estado) { "aprovado" -> "Aprovada"; "mudar" -> "Mudança pedida"; else -> "" }
@Composable private fun DestaqueGrande(t: TelaViva, est: EstadoDaMesa, d: Destaque, aoDesfazer: () -> Unit) { val lei = est.leitura; val ln = Cor.ln; val imagem = d.arquivo?.txt("tipo").orEmpty().startsWith("image/")
    Column(Modifier.layout { me, k -> val f = 8.dp.roundToPx(); val p = me.measure(k.copy(minWidth = k.maxWidth + 2 * f, maxWidth = k.maxWidth + 2 * f)); layout(k.maxWidth, p.height) { p.place(-f, 0) } }.padding(top = 6.dp, bottom = 20.dp).solta(Forma.cartao).padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = if (d.espera) 6.dp else 18.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 2.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Row(Modifier.weight(1f), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { FrenteEscrita(lei.frente(d.frente), 28.dp, Modifier.weight(1f, false), Letra.forte, Cor.tx); S(quandoDaMesa(d.em, hojeAgora()), linhas = 1) }; BotaoIcone(Icone.x, "Recolher ${d.nome}", Modifier.offset(x = 8.dp), 20.dp) { lei.recolheDestaque(d) } }
        if (imagem) Figura(est, d, Modifier.toque("Ver a figura inteira: ${d.nome}", .985f) { abreFigura(t, est, d) }.fillMaxWidth().height(214.dp).clip(RoundedCornerShape(18.dp)).drawWithContent { drawContent(); drawRoundRect(ln, cornerRadius = CornerRadius(18.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())) })
        T(d.nome, Modifier.padding(top = 14.dp, bottom = 3.dp), Letra.t1); if (d.diz.isNotEmpty()) T(d.diz); if (!imagem) Botao("Abrir", { abreFigura(t, est, d) }, Modifier.padding(top = 12.dp))
        val r = respostaDele(d); if (r.isNotEmpty()) S(r, Modifier.padding(top = 6.dp)) else if (d.quer.isNotEmpty()) { T(d.quer, Modifier.padding(top = 6.dp), Letra.forte); FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(6.dp)) { Botao("Aprovar", { lei.aprova(d) }, tom = Tom.PRINCIPAL); Botao("Pedir mudança", { est.rede.pede.find { it.id == d.id }?.let(lei::responde) }, tom = Tom.TEXTO) }; Botao("Já falei disso", { lei.jaFalei(d, aoDesfazer) }, Modifier.offset(x = (-14).dp), Tom.TEXTO) }
    } }
@Composable private fun DestaqueRecolhido(est: EstadoDaMesa, d: Destaque, aoTocar: () -> Unit) { val f = est.leitura.frente(d.frente); Row(Modifier.layout { me, k -> val g = 8.dp.roundToPx(); val p = me.measure(k.copy(minWidth = k.maxWidth + 2 * g, maxWidth = k.maxWidth + 2 * g)); layout(k.maxWidth, p.height) { p.place(-g, 0) } }.padding(bottom = 18.dp).toque("Ver grande: ${d.nome}, ${f?.nome.orEmpty()}", .985f, aoTocar = aoTocar).heightIn(min = 84.dp).background(Cor.bu, RoundedCornerShape(22.dp)).padding(10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Figura(est, d, Modifier.size(64.dp).clip(RoundedCornerShape(14.dp))); Column(Modifier.weight(1f)) { FrenteEscrita(f, cor = Cor.t2, estilo = Letra.sForte); T(d.nome, Modifier.padding(top = 3.dp), Letra.forte.copy(fontSize = 16.sp, lineHeight = 21.sp), linhas = 2); respostaDele(d).let { if (it.isNotEmpty()) S(it, linhas = 1) } }
    Box(Modifier.height(44.dp).background(Cor.sf, CircleShape).padding(horizontal = 16.dp), Alignment.Center) { T("Ver", estilo = Letra.forte.copy(fontSize = 16.sp), linhas = 1) } } }

/* ---------- as fixadas ---------- */
@Composable private fun Pastilha(est: EstadoDaMesa, m: Leva, id: String, aoTocar: () -> Unit) { val sel = id in est.sel; val a = m.alvo?.takeIf { it.id == id }; val ac = Cor.ac; val pl = Cor.pl; val na = m.id == id
    DentroDaPastilha(est, id, Modifier.segura(m, id, "Fixada: ${est.nome(id)}", fixa = true, aoTocar = aoTocar).widthIn(max = 168.dp).graphicsLayer { alpha = if (na) .28f else 1f }.drawBehind { val g = 2.5f * density; if (sel || a?.o == Solta.JUNTA) drawRoundRect(if (sel) ac else pl, Offset(-g, -g), Size(size.width + 2 * g, size.height + 2 * g), CornerRadius(size.height)); val x = when (a?.o) { Solta.ANTES -> -6 * density; Solta.DEPOIS -> size.width + 3 * density; else -> null }; if (x != null) drawRoundRect(ac, Offset(x, 8 * density), Size(3 * density, size.height - 16 * density), CornerRadius(2 * density)) }.solta(CircleShape)) }
@Composable private fun DentroDaPastilha(est: EstadoDaMesa, id: String, modifier: Modifier) = Row(modifier.heightIn(min = 48.dp).padding(start = 11.dp, end = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (ehGrupo(id)) Ic(Icone.arrowsMerge, 22.dp, Cor.pl) else Sinal(est.leitura.frenteDeId(id), 22.dp); T(est.nome(id), Modifier.weight(1f, false), Letra.s.copy(lineHeight = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), Cor.tx, 2) }
