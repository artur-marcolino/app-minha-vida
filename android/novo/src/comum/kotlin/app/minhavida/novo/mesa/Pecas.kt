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
import androidx.compose.foundation.text.selection.*
import androidx.compose.ui.text.font.FontWeight
import coil3.compose.AsyncImage
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal val TITULO_DA_PECA = Letra.forte.copy(fontSize = 16.sp, lineHeight = 20.sp)
internal val LocalAbrePeca = staticCompositionLocalOf<(PecaDaMesa) -> Unit> { { } }
/** Abrir estas imagens grandes, a partir da i. */
internal val LocalAbreImagens = staticCompositionLocalOf<(List<JsonObject>, Int) -> Unit> { { _, _ -> } }
/** O toque é só do toque: arrastar a peça pela foto continua valendo, porque o dedo que desce não é tomado. */
@Composable internal fun Modifier.toqueNaFoto(nome: String, aoTocar: () -> Unit): Modifier { val f = rememberUpdatedState(aoTocar); return semantics { role = Role.Button; contentDescription = nome; onClick { f.value(); true } }.pointerHoverIcon(PointerIcon.Hand)
    .pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); if (d.isConsumed || currentEvent.buttons.isSecondaryPressed || currentEvent.keyboardModifiers.let { it.isShiftPressed || it.isCtrlPressed }) return@awaitEachGesture
        while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if ((c.position - d.position).getDistance() > viewConfiguration.touchSlop || c.isConsumed || c.uptimeMillis - d.uptimeMillis > 430) break; if (c.changedToUp()) { c.consume(); f.value(); break } } } } }

internal fun iconeDaPeca(p: PecaDaMesa?): Ph = when (p?.tipo) { "numero" -> Icone.chartBar; "texto" -> Icone.textT; "decisao" -> Icone.question; "video" -> Icone.filmStrip; "tarefa" -> Icone.checkCircle; "compromisso" -> Icone.calendarBlank; "passo" -> Icone.desktop; "agente" -> Icone.robot; null -> Icone.arrowsMerge
    else -> p.conteudo.txt("tipo").let { if (it.startsWith("image/")) Icone.image else if (it == "application/pdf") Icone.filePdf else if (it.contains("csv") || it.contains("sheet")) Icone.columns else Icone.fileText } }

/** O quadradinho de 36: a foto, o robô ou o ícone do que ela é. */
@Composable internal fun MiniDaPeca(cs: Conversas, p: PecaDaMesa?) = Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(Cor.bu), Alignment.Center) {
    if (p?.tipo == "agente") RoboPequeno(p.conteudo.txt("cor"), p.conteudo.txt("oficio"), if (p.fazendo) "trabalhando" else "parado", 26.dp)
    else if (p != null && p.conteudo.txt("tipo").startsWith("image/")) Foto(cs, p.conteudo.txt("arquivo"), "", Modifier.fillMaxSize(), ContentScale.Crop) else Ic(iconeDaPeca(p), 18.dp, Cor.pl)
}
@Composable internal fun RoboPequeno(cor: String, oficio: String, est: String, largura: Dp, modifier: Modifier = Modifier) { val d = remember(oficio, est) { Robo.mini(oficio.ifEmpty { "chaleira" }, "opus", est) }; Desenhado(d, corDoRobo(cor.ifEmpty { "anil" }), largura, modifier.clearAndSetSemantics { }) }
@Composable internal fun Foto(cs: Conversas, id: String, nome: String, modifier: Modifier, corte: ContentScale = ContentScale.Fit) = AsyncImage(cs.anexador.endereco(id), nome.ifEmpty { null }, cs.anexador.imagens, modifier, contentScale = corte)

@Composable private fun Botaozinho(icone: Ph, nome: String, cel: Boolean, aceso: Boolean, cor: Color = Cor.t2, marcado: Boolean? = null, aoTocar: () -> Unit) { val a by animateFloatAsState(if (aceso) 1f else 0f, some(120), label = "botao")
    Box(Modifier.size(if (cel) 44.dp else 36.dp).graphicsLayer { alpha = a }.clip(CircleShape).toque(nome, .92f, ligado = aceso || !cel, aoTocar = aoTocar).semantics { if (marcado != null) selected = marcado }, Alignment.Center) { Ic(icone, 19.dp, cor) } }

/** A peça inteira por dentro: título e conteúdo. O lugar, a sombra e o gesto são de quem a põe na tela. */
@Composable internal fun PorDentro(est: EstadoDaMesa, l: LugarNaMesa, sobre: Boolean, alto: Boolean) {
    val cel = est.cel; val p = if (l.de == null) est.peca(l.id) else null; val nome = est.nome(l.id); val linha = l.t == Tam.P; val abre = LocalAbrePeca.current; val nova = l.de == null && est.temNova(l.id); val mostra = sobre || l.id in est.sel
    Column(Modifier.fillMaxWidth().then(if (alto) Modifier.fillMaxHeight() else Modifier)) {
        Row(Modifier.fillMaxWidth().height(if (linha) 60.dp else 52.dp).padding(start = 6.dp, end = if (cel) 4.dp else 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Box(Modifier.width(if (cel) 40.dp else 22.dp).height(44.dp), Alignment.Center) { Ic(Icone.dotsSixVertical, 20.dp, if (sobre) Cor.tx else Cor.t2.copy(alpha = .75f)) }
            if (linha) MiniDaPeca(est.cs, p)
            Column(Modifier.weight(1f)) { T(nome, estilo = TITULO_DA_PECA, linhas = 1); if (linha) S(p?.resumo ?: "${l.de?.size ?: 0} peças juntas", linhas = 1, estilo = Letra.s.copy(lineHeight = 18.sp)) }
            if (p != null && p.refeita > 1 && !linha) S("versão ${p.refeita}", linhas = 1)
            if (p?.espera == true && est.respondida(p) == null) { val ac = Cor.ac; Spacer(Modifier.size(10.dp).drawBehind { drawCircle(ac) }.semantics { contentDescription = "Espera você" }) }
            if (nova) Row(Modifier.toque("Ver a versão nova") { est.verNova(l.id) }.height(34.dp).background(Cor.tx, CircleShape).padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Ic(Icone.magicWand, 17.dp, Cor.bg); S("Versão nova pronta. Ver", cor = Cor.bg, linhas = 1) }
            else Row { // na linha estreita os botões só ocupam lugar quando servem
                if (!cel && p != null && "abrir" in p.acoes && (!linha || mostra)) Botaozinho(Icone.arrowsOutSimple, "Abrir $nome", cel, mostra) { abre(p) }
                if (!cel && !linha || mostra || l.fix) Botaozinho(if (l.fix) Icone.pushPinF else Icone.pushPin, if (l.fix) "Soltar $nome" else "Fixar $nome", cel, mostra || l.fix, if (l.fix) Cor.pl else Cor.t2, l.fix) { est.fixa(l.id) }
                if (!linha || mostra) Botaozinho(Icone.x, "Guardar $nome", cel, mostra || cel && !linha) { est.guarda(listOf(l.id)) }
            }
        }
        if (!linha) Box(Modifier.fillMaxWidth().then(if (alto) Modifier.weight(1f) else Modifier).padding(start = if (cel) 18.dp else 20.dp, end = if (cel) 18.dp else 20.dp, bottom = if (cel) 16.dp else 18.dp)) { if (p != null) Conteudo(est, p, l.t, alto) else if (l.de != null) Juntas(est, l, alto) }
    }
}

@Composable internal fun Conteudo(est: EstadoDaMesa, p: PecaDaMesa, t: Tam, alto: Boolean) { when (p.tipo) {
    "numero" -> TabelaNaPeca(est, p, t, alto); "texto" -> TextoNaPeca(est, p, t, alto); "agente" -> AgenteNaPeca(est, p, t, alto); "decisao" -> DecisaoNaPeca(est, p, alto); "tarefa", "compromisso" -> ItemNaPeca(est, p); "passo" -> PassoNaPeca(est, p)
    else -> ArquivoNaPeca(est, p, t, alto)
} }
/** No computador a peça tem altura certa e o que sobra rola dentro dela; no celular ela cresce com o conteúdo. */
@Composable private fun Modifier.rola(alto: Boolean) = if (alto) fillMaxHeight().verticalScroll(rememberScrollState()) else this
@Composable internal fun Pilula(texto: String, modifier: Modifier = Modifier, forte: Boolean = false, icone: Ph? = null, aoTocar: () -> Unit) = Row(modifier.toque(null, aoTocar = aoTocar).height(44.dp).background(if (forte) Cor.tx else Cor.bu, CircleShape).padding(horizontal = 18.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { if (icone != null) Ic(icone, 15.dp, if (forte) Cor.bg else Cor.tx); T(texto, estilo = TITULO_DA_PECA, cor = if (forte) Cor.bg else Cor.tx, linhas = 1) }

/* ---------- editar no lugar: o que se edita parece que se edita ---------- */
/** Um valor que ele muda dentro da peça: fundo tingido e linha embaixo. Enter ou sair guarda, Esc devolve. */
@Composable internal fun CampoNaPeca(valor: String, nome: String, estilo: TextStyle, modifier: Modifier = Modifier, folga: Dp = 1.dp, aoEditar: (Boolean) -> Unit, aoGuardar: (String) -> Unit) {
    var x by remember { mutableStateOf(TextFieldValue(valor)) }; var dentro by remember { mutableStateOf(false) }; val foco = LocalFocusManager.current; if (!dentro && x.text != valor) x = TextFieldValue(valor)
    LaunchedEffect(dentro) { if (dentro) { delay(80); x = x.copy(selection = TextRange(0, x.text.length)) } } // o dedo põe o cursor depois do foco: escrever troca o valor inteiro
    val tr = Cor.tr; val ac = Cor.ac; val guarda = rememberUpdatedState(aoGuardar); val edita = rememberUpdatedState(aoEditar); DisposableEffect(Unit) { onDispose { if (dentro) edita.value(false) } }
    BasicTextField(x, { x = it }, modifier.width(IntrinsicSize.Min).widthIn(min = 32.dp).onFocusChanged { f -> if (f.isFocused && !dentro) { dentro = true; edita.value(true); x = x.copy(selection = TextRange(0, x.text.length)) } else if (!f.isFocused && dentro) { dentro = false; val n = x.text.trim(); if (n.isNotEmpty() && n != valor) guarda.value(n); edita.value(false) } }
        .onPreviewKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.Enter, Key.NumPadEnter -> { foco.clearFocus(); true }; Key.Escape -> { x = TextFieldValue(valor); foco.clearFocus(); true }; else -> false } }
        .drawBehind { drawRoundRect(tr.copy(alpha = .55f), cornerRadius = CornerRadius(8.dp.toPx())); drawLine(if (dentro) ac else tr, Offset(6.dp.toPx(), size.height - 1.dp.toPx()), Offset(size.width - 6.dp.toPx(), size.height - 1.dp.toPx()), 2.dp.toPx()) }.padding(horizontal = if (folga > 1.dp) 12.dp else 7.dp, vertical = folga).semantics { contentDescription = nome },
        textStyle = estilo.copy(color = Cor.tx), singleLine = true, cursorBrush = SolidColor(ac), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { foco.clearFocus() }))
}

/* ---------- número ---------- */
@Composable private fun TabelaNaPeca(est: EstadoDaMesa, p: PecaDaMesa, t: Tam, alto: Boolean) {
    val tab = remember(p.conteudo, p.edicao) { TabelaViva(p) }; val v = tab.valor; val grande = t == Tam.G; val todas = grande && tab.colunas.size > 2; val limite = if (alto) Int.MAX_VALUE else if (grande) 40 else 6
    Column(Modifier.fillMaxWidth().then(if (alto) Modifier.fillMaxHeight() else Modifier)) {
        val pc = est.pc; if (pc && v != null && !todas) Row(Modifier.fillMaxWidth()) { S(tab.colunas.first(), Modifier.weight(1f), linhas = 1); S(tab.colunas[v], linhas = 1) } // no computador o total é a última linha
        if (!pc) tab.escrita?.let { x -> T(x, estilo = Letra.numero.copy(fontSize = if (x.length > 11) 32.sp else 46.sp, lineHeight = if (x.length > 11) 42.sp else 54.sp), linhas = 1); S(tab.rotulo, linhas = 1) }
        if (tab.contam.size >= 8 && tab.escrita != null) Grafico(tab, if (grande && alto) 190.dp else 104.dp) { i -> est.edita(p.id, edicaoComLinha(p, i), if (tab.linhas[i].fora) "pôr um ponto" else "tirar um ponto") }
        if (todas) Row(Modifier.fillMaxWidth().padding(top = 10.dp)) { tab.colunas.forEachIndexed { j, c -> S(c, Modifier.weight(if (j == 0) 1.4f else 1f), linhas = 1, alinhar = if (j == v) TextAlign.End else TextAlign.Start) } }
        Column(Modifier.padding(top = if (todas) 4.dp else 10.dp).then(if (alto) Modifier.weight(1f) else Modifier).rola(alto)) { val ln = Cor.ln; val pl = Cor.pl
            for (l in tab.linhas.take(limite)) key(l.i) { val nome = l.celulas.firstOrNull().orEmpty(); val n = tab.numero(l); val a by animateFloatAsState(if (l.fora) .36f else 1f, some(200), label = "fora"); val conta = n != null && tab.escrita != null
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).drawBehind { drawLine(ln, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()); if (!pc && conta && !l.fora && tab.maximo > 0) drawRoundRect(pl.copy(alpha = .5f), Offset(0f, size.height - 4.dp.toPx()), Size((size.width * .62f * (abs(n!!.v) / tab.maximo)).toFloat(), 3.dp.toPx()), CornerRadius(2.dp.toPx())) }
                    .then(if (conta) Modifier.toque("$nome, ${if (l.fora) "fora da conta" else "na conta"}", 1f) { est.edita(p.id, edicaoComLinha(p, l.i), (if (l.fora) "pôr " else "tirar ") + nome) } else Modifier).graphicsLayer { alpha = a }.padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    val risca = if (l.fora) Letra.texto.copy(textDecoration = TextDecoration.LineThrough) else Letra.texto
                    if (todas) tab.colunas.indices.forEach { j -> Box(Modifier.weight(if (j == 0) 1.4f else 1f), if (j == v) Alignment.CenterEnd else Alignment.CenterStart) { if (j == v && n != null) Valor(est, p, l, j) else T(l.celulas.getOrElse(j) { "" }, estilo = risca, linhas = 2) } }
                    else if (v == null) Column(Modifier.weight(1f)) { T(nome, estilo = Letra.forte, linhas = 2); val resto = l.celulas.drop(1).filter { it.isNotEmpty() }.joinToString(", "); if (resto.isNotEmpty()) S(resto, linhas = 3) }
                    else { T(nome, Modifier.weight(1f), risca, linhas = 2); if (n != null) Valor(est, p, l, v) else T(l.celulas.getOrElse(v) { "" }, linhas = 1) }
                } }
            if (tab.linhas.size > limite) S("e mais ${tab.linhas.size - limite}", Modifier.padding(top = 6.dp))
            if (pc) tab.escrita?.let { x -> Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).drawBehind { drawLine(ln, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }.padding(vertical = 5.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(if (tab.media) "Média" else "Total", Modifier.weight(1f), Letra.forte, linhas = 1); T(x, Modifier.padding(end = 12.dp), Letra.forte.copy(fontFeatureSettings = "tnum"), linhas = 1) } }
        }
    }
}
@Composable private fun Valor(est: EstadoDaMesa, p: PecaDaMesa, l: LinhaDaTabela, j: Int) = CampoNaPeca(l.celulas[j], "${l.celulas[0]}: ${l.celulas[j]}. Editar", if (est.pc) Letra.texto.copy(fontFeatureSettings = "tnum", textAlign = TextAlign.End) else Letra.forte.copy(fontFeatureSettings = "tnum"), if (est.pc) Modifier.width(104.dp) else Modifier, folga = if (est.pc) 6.dp else 1.dp, aoEditar = { if (it) est.comecaEdicao(p.id) else est.acabaEdicao(p.id) }) { v -> est.edita(p.id, edicaoComCelula(p, l.i, j, noJeitoDe(l.celulas[j], v)), "mudar ${l.celulas[0]}") }
/** Os valores na ordem da tabela. Tocar num ponto tira ou põe na conta. */
@Composable private fun Grafico(tab: TabelaViva, altura: Dp, aoTocar: (Int) -> Unit) { val pl = Cor.pl; val sf = Cor.sf; val t2 = Cor.t2; val toca = rememberUpdatedState(aoTocar)
    val ps = remember(tab) { val l = tab.linhas.mapNotNull { l -> tab.numero(l)?.let { l to it.v } }; val a = l.minOf { it.second }; val b = l.maxOf { it.second }; l.mapIndexed { i, (x, v) -> Triple(x, if (l.size == 1) .5f else i / (l.size - 1f), if (b == a) .5f else ((v - a) / (b - a)).toFloat()) } }
    fun lugar(s: Size, d: Float, x: Float, y: Float) = Offset(8 * d + x * (s.width - 16 * d), s.height - 10 * d - y * (s.height - 20 * d))
    Spacer(Modifier.padding(top = 8.dp).fillMaxWidth().height(altura).semantics { contentDescription = "Gráfico com ${ps.size} pontos" }.pointerInput(ps) { detectTapGestures { p -> ps.minByOrNull { (lugar(Size(size.width.toFloat(), size.height.toFloat()), density, it.second, it.third) - p).getDistance() }?.takeIf { (lugar(Size(size.width.toFloat(), size.height.toFloat()), density, it.second, it.third) - p).getDistance() < 24.dp.toPx() }?.let { toca.value(it.first.i) } } }
        .drawBehind { var era: Offset? = null; for ((l, x, y) in ps) { val o = lugar(size, density, x, y); if (!l.fora) { era?.let { drawLine(pl, it, o, 2.4.dp.toPx(), StrokeCap.Round) }; era = o } }
            for ((l, x, y) in ps) { val o = lugar(size, density, x, y); drawCircle(sf, 5.dp.toPx(), o); drawCircle(if (l.fora) t2.copy(alpha = .6f) else pl, 5.dp.toPx(), o, style = androidx.compose.ui.graphics.drawscope.Stroke(2.4.dp.toPx())) } })
}

/* ---------- texto ---------- */
@Composable private fun TextoNaPeca(est: EstadoDaMesa, p: PecaDaMesa, t: Tam, alto: Boolean) {
    val texto = p.edicao?.txt("texto")?.ifEmpty { null } ?: p.conteudo.txt("texto"); var escreve by remember(p.id) { mutableStateOf(false) }
    if (escreve) { var x by remember { mutableStateOf(TextFieldValue(texto)) }; val f = remember { FocusRequester() }; val foco = LocalFocusManager.current; var teve by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { est.comecaEdicao(p.id); f.requestFocus() }; DisposableEffect(Unit) { onDispose { est.acabaEdicao(p.id) } }
        BasicTextField(x, { x = it }, Modifier.fillMaxWidth().then(if (alto) Modifier.fillMaxHeight() else Modifier.heightIn(max = 320.dp)).background(Cor.bu, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp).focusRequester(f).semantics { contentDescription = "Texto de ${p.nome}" }
            .onFocusChanged { if (it.isFocused) teve = true else if (teve) { val n = x.text.trimEnd(); if (n.isNotBlank() && n != texto) est.edita(p.id, edicaoComTexto(p, n)); escreve = false } }.onPreviewKeyEvent { e -> if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) { x = TextFieldValue(texto); foco.clearFocus(); true } else if (e.type == KeyEventType.KeyDown && e.key == Key.Enter && e.isCtrlPressed) { foco.clearFocus(); true } else false },
            textStyle = Letra.texto.copy(color = Cor.tx), cursorBrush = SolidColor(Cor.ac)) }
    else Column(Modifier.fillMaxWidth().then(if (alto) Modifier.fillMaxHeight() else Modifier)) {
        Box(Modifier.fillMaxWidth().then(if (alto) Modifier.weight(1f).verticalScroll(rememberScrollState()) else if (t == Tam.G) Modifier else Modifier.heightIn(max = 280.dp).clipToBounds())) { TextoFormatado(texto) }
        Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { Pilula("Editar", icone = Icone.pencilSimple) { escreve = true }; if (!alto && t != Tam.G) Pilula("Ler tudo") { est.abreAqui(p.id, Tam.G) } }
    }
}

/* ---------- agente, decisão, passo ---------- */
@Composable internal fun Barras(passo: Int, de: Int, vivo: Boolean, modifier: Modifier = Modifier) { if (de < 2) return; val n = de.coerceAtMost(12); val i = if (de <= 12) passo else (passo * 12f / de).roundToInt(); val pl = Cor.pl; val tr = Cor.tr; val ac = Cor.ac
    Row(modifier.fillMaxWidth().semantics { contentDescription = "Passo $passo de $de" }, Arrangement.spacedBy(5.dp)) { for (k in 1..n) Spacer(Modifier.weight(1f).height(5.dp).background(if (k < i || !vivo && k <= i) pl else if (k == i && vivo) ac else tr, CircleShape)) } }
internal fun fraseDoAgente(p: PecaDaMesa): String { val c = p.conteudo; val e = etapaDoAgente(c["etapa"].obj()); return if (p.resumo != "Trabalhando") p.resumo else c.txt("item").ifEmpty { if (e != null) frase(e) else "Começando" } }
@Composable private fun AgenteNaPeca(est: EstadoDaMesa, p: PecaDaMesa, t: Tam, alto: Boolean) { val abre = LocalAbrePeca.current; val c = p.conteudo
    if (p.espera) return DecisaoNaPeca(est, p, alto)
    Column(Modifier.fillMaxWidth().then(if (alto) Modifier.fillMaxHeight() else Modifier)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { RoboPequeno(c.txt("cor"), c.txt("oficio"), if (p.fazendo) "trabalhando" else if (p.estado == "nao_deu") "falhou" else "pronto", 48.dp)
            Column(Modifier.weight(1f)) { T(if (p.fazendo) fraseDoAgente(p) else p.resumo, linhas = if (t == Tam.G) 4 else 3); if (p.fazendo && c.longo("de") > 1) S("Passo ${c.longo("passo")} de ${c.longo("de")}", linhas = 1) } }
        if (p.fazendo) Barras(c.longo("passo").toInt(), c.longo("de").toInt(), true, Modifier.padding(top = 12.dp))
        if (t == Tam.G && c.txt("texto").isNotEmpty()) Box(Modifier.padding(top = 12.dp).then(if (alto) Modifier.weight(1f) else Modifier).rola(alto)) { TextoFormatado(c.txt("texto")) } else if (alto) Spacer(Modifier.weight(1f))
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { if ("parar" in p.acoes) Pilula("Parar", forte = true, icone = Icone.stopF) { est.para(p) }; Pilula(if (p.fazendo) "Ver" else "Abrir") { abre(p) } }
    }
}
@Composable private fun DecisaoNaPeca(est: EstadoDaMesa, p: PecaDaMesa, alto: Boolean) { val c = p.conteudo; val opcoes = c["opcoes"].lista().orEmpty().mapNotNull { it.obj() }; val e = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().rola(alto)) {
        if (opcoes.isNotEmpty()) { T(p.resumo, linhas = 4); val f = est.cs.porta.duvidas.find { it.fala == c.txt("fala") }
            FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { for (o in opcoes) Pilula(o.txt("titulo")) { e.launch { val x = f ?: run { est.cs.porta.ler(); est.cs.porta.duvidas.find { it.fala == c.txt("fala") } }; if (x != null) est.cs.porta.levar(x, o.id) { t -> est.recado?.invoke(t) }?.conversa?.let { est.voltaPara(it.id) }; est.rede.jaMudou() } } } }
        else { val pd = c["pedidos"].lista()?.firstOrNull()?.obj(); val r = est.respondida(p); if (pd != null) CartaoDePedido(if (r == null) BlocoConversa.PENDENTE else if (r) BlocoConversa.APROVADO else BlocoConversa.NEGADO, pd.txt("motivo"), pd.txt("comando"), solto = false) { est.responde(p, it) } }
    }
}
/** Um trabalho das mãos num computador: o aparelho, a frase, o passo e Parar. Nasce de um evento (docs/nativo/MESA.md, "Mãos"). */
@Composable private fun PassoNaPeca(est: EstadoDaMesa, p: PecaDaMesa) { val c = p.conteudo
    Column { S(if (p.aparelho == "windows") "No Windows" else "No notebook"); T(p.resumo, Modifier.padding(top = 4.dp), linhas = 3); Barras(c.longo("passo").toInt(), c.longo("de").toInt(), p.fazendo, Modifier.padding(top = 12.dp)); val m = c.txt("motivo"); if (m.isNotEmpty()) S(m, Modifier.padding(top = 8.dp)); if ("parar" in p.acoes) Pilula("Parar", Modifier.padding(top = 12.dp), true, Icone.stopF) { est.para(p) } }
}

/* ---------- arquivo ---------- */
@Composable private fun ArquivoNaPeca(est: EstadoDaMesa, p: PecaDaMesa, t: Tam, alto: Boolean) { val abre = LocalAbrePeca.current; val c = p.conteudo; val l = (c["arquivos"].lista()?.mapNotNull { it.obj() } ?: listOf(c)); val fotos = l.filter { it.txt("tipo").startsWith("image/") }
    if (fotos.isNotEmpty()) Row(Modifier.fillMaxWidth().then(if (alto) Modifier.fillMaxHeight() else Modifier.height(if (t == Tam.G) 380.dp else 220.dp)), Arrangement.spacedBy(10.dp)) { val n = if (t == Tam.G) 4 else if (est.cel) 2 else 3; val veja = LocalAbreImagens.current; for ((i, f) in fotos.take(n).withIndex()) key(f.txt("arquivo")) { val id = f.txt("arquivo"); Foto(est.cs, id, "", Modifier.weight(1f).fillMaxHeight().then(if (NO_COMPUTADOR) Modifier.onGloballyPositioned { ONDE_ESTA[id] = it.boundsInWindow() } else Modifier).toqueNaFoto("Abrir ${f.txt("nome")}") { veja(fotos, i) }.clip(RoundedCornerShape(14.dp)).background(Cor.bu)) }; if (fotos.size > n) Box(Modifier.fillMaxHeight().widthIn(min = 48.dp).toque("Ver mais ${fotos.size - n}") { veja(fotos, n) }, Alignment.Center) { S("+${fotos.size - n}") } }
    else Column(Modifier.fillMaxWidth().rola(alto)) { for (x in l.take(8)) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { CirculoIcone(iconeDaPeca(p.copy(conteudo = x))); Column(Modifier.weight(1f)) { if (l.size > 1) T(x.txt("nome"), linhas = 1) else S(p.resumo, linhas = 2) }; if (l.size == 1) Pilula("Abrir") { abre(p) } } }
}

/* ---------- tarefa e compromisso: o item de verdade, editado aqui ---------- */
@Composable private fun ItemNaPeca(est: EstadoDaMesa, p: PecaDaMesa) { val c = p.conteudo; val mod = c.txt("mod"); val id = c.txt("item"); val o = if (mod == "gcal") null else itens(mod).find { it.id == id }; val hoje = hojeAgora(); val campo = if (mod == "tasks") "due" else "date"
    fun edita(sim: Boolean) { if (sim) est.comecaEdicao(p.id) else est.acabaEdicao(p.id) }
    if (o == null) return Column { T(p.resumo, linhas = 2); if (mod == "gcal") S("Está na sua agenda do Google.", Modifier.padding(top = 4.dp)) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.Top) {
        if (mod != "events") Box(Modifier.toque(if (o.sim("done")) "Desmarcar ${p.nome}" else "Concluir ${p.nome}") { est.editaItem(p.id, mod, id, if (o.sim("done")) "desmarcar ${p.nome}" else "concluir ${p.nome}") { it.com("done" to !it.sim("done")) } }.size(44.dp), Alignment.Center) { Marca(o.sim("done")) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            CampoNaPeca(o.txt("title"), "Título de ${p.nome}", Letra.texto, aoEditar = ::edita) { v -> est.editaItem(p.id, mod, id, "mudar o título") { it.com("title" to v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { val dia = o.txt(campo); CampoNaPeca(if (dia.length == 10) "${dia.substring(8)}/${dia.substring(5, 7)}" else "sem dia", "Dia de ${p.nome}", Letra.s.copy(color = Cor.tx), aoEditar = ::edita) { v -> diaEscrito(v, hoje.year, hoje.toString())?.let { d -> est.editaItem(p.id, mod, id, "mudar o dia") { it.com(campo to d) } } ?: est.diz("Escreva o dia como 05/01.") }
                if (mod != "tasks" && o.txt("time").isNotEmpty()) CampoNaPeca(o.txt("time"), "Hora de ${p.nome}", Letra.s, aoEditar = ::edita) { v -> horaEscrita(v)?.let { h -> est.editaItem(p.id, mod, id, "mudar a hora") { it.com("time" to h) } } ?: est.diz("Escreva a hora como 14:30.") } }
        }
    }
}

/* ---------- juntas ---------- */
@Composable internal fun Juntas(est: EstadoDaMesa, l: LugarNaMesa, alto: Boolean, aoSeparar: () -> Unit = { est.separa(l.id) }) { val ps = l.de.orEmpty().mapNotNull(est::peca); val duas = if (ps.size == 2 && ps.all { it.tipo == "numero" }) compararTabelas(remember(ps[0]) { TabelaViva(ps[0]) }, remember(ps[1]) { TabelaViva(ps[1]) }) else emptyList()
    Column(Modifier.fillMaxWidth().then(if (alto) Modifier.fillMaxHeight() else Modifier)) {
        if (duas.isNotEmpty()) { val ln = Cor.ln; val cel = est.cel; Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) { if (!cel) Spacer(Modifier.weight(1.3f)); for (p in ps) S(est.nome(p.id), Modifier.weight(1f), linhas = 2, alinhar = if (cel && p === ps[0]) TextAlign.Start else TextAlign.End); S("diferença", Modifier.weight(1f), alinhar = TextAlign.End) }
            Column((if (alto) Modifier.weight(1f) else Modifier).rola(alto)) { val maior = duas.maxOf { it.peso }; for (x in duas) Column(Modifier.fillMaxWidth().drawBehind { drawLine(ln, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }.padding(vertical = if (cel) 8.dp else 0.dp)) { val muda = if (x.peso == maior) Letra.forte else Letra.texto
                if (cel) S(x.nome, linhas = 1); Row(Modifier.fillMaxWidth().heightIn(min = if (cel) 28.dp else 46.dp), verticalAlignment = Alignment.CenterVertically) { if (!cel) T(x.nome, Modifier.weight(1.3f), linhas = 2); T(x.a, Modifier.weight(1f), linhas = 1, alinhar = if (cel) TextAlign.Start else TextAlign.End); T(x.b, Modifier.weight(1f), linhas = 1, alinhar = TextAlign.End); T(x.dif, Modifier.weight(1f), muda, linhas = 1, alinhar = TextAlign.End) } }
                if (est.pc) totaisJuntos(TabelaViva(ps[0]), TabelaViva(ps[1]))?.let { (a, b, _) -> Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).drawBehind { drawLine(ln, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }, verticalAlignment = Alignment.CenterVertically) { T("Total", Modifier.weight(1.3f), Letra.forte); T(a, Modifier.weight(1f), Letra.forte, linhas = 1, alinhar = TextAlign.End); T(b, Modifier.weight(1f), Letra.forte, linhas = 1, alinhar = TextAlign.End); Spacer(Modifier.weight(1f)) } } } }
        else if (alto) Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(22.dp)) { for (p in ps) key(p.id) { Column(Modifier.weight(1f).fillMaxHeight()) { S(est.nome(p.id), Modifier.padding(bottom = 8.dp), cor = Cor.tx, linhas = 1, estilo = Letra.sForte); Box(Modifier.weight(1f)) { Conteudo(est, p, Tam.M, true) } } } }
        else Column(verticalArrangement = Arrangement.spacedBy(18.dp)) { for (p in ps) key(p.id) { Column { S(est.nome(p.id), Modifier.padding(bottom = 6.dp), cor = Cor.tx, linhas = 1, estilo = Letra.sForte); Conteudo(est, p, Tam.M, false) } } }
        Pilula("Separar", Modifier.padding(top = 12.dp), aoTocar = aoSeparar)
    }
}
