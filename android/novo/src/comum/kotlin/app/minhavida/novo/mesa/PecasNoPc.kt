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

internal val T16 = Letra.texto.copy(fontSize = 16.sp, lineHeight = 21.sp); internal val F16 = Letra.forte.copy(fontSize = 16.sp, lineHeight = 21.sp); internal val M16 = T16.copy(fontWeight = FontWeight.Medium); internal val S20 = Letra.s.copy(lineHeight = 20.sp)
private val TITULO_ABERTA = Letra.forte.copy(fontSize = 21.sp, lineHeight = 28.sp); private val TITULO_DESTAQUE = Letra.al.copy(fontSize = 27.sp, lineHeight = 35.sp)
private val CARTAO = RoundedCornerShape(24.dp)

/** Os cantos de cima e de baixo somem no fundo, sem camada transparente do tamanho da tela (docs/nativo/MEMORIA-PC.md). */
@Composable internal fun Modifier.somePelasPontas(alto: Dp, pe: Dp): Modifier { val bg = Cor.bg; return drawWithContent { drawContent(); val a = alto.toPx(); val p = pe.toPx(); if (a > 0) drawRect(Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0f)), 0f, a), Offset.Zero, Size(size.width, a)); if (p > 0) drawRect(Brush.verticalGradient(listOf(bg.copy(alpha = 0f), bg), size.height - p, size.height), Offset(0f, size.height - p), Size(size.width, p)) } }
@Composable internal fun PontoRosa(modifier: Modifier = Modifier) { val ac = Cor.ac; Spacer(modifier.size(10.dp).drawBehind { drawCircle(ac) }) }
@Composable internal fun Modifier.anel(cor: Color, canto: Dp, grosso: Dp = 2.5.dp): Modifier = if (cor == Color.Transparent) this else drawBehind { val f = grosso.toPx(); drawRoundRect(cor, Offset(-f, -f), Size(size.width + 2 * f, size.height + 2 * f), CornerRadius(canto.toPx() + f)) }

/** Figura recortada pelo alto. O Coil encolhe pegando ponto sim, ponto não, e uma prancha de 1620 vira chuvisco em 72: aqui ela vem 2 ou 8 vezes maior e o desenho tira a média. */
@Composable private fun FotoFina(cs: Conversas, id: String, modifier: Modifier, lugar: Alignment = Alignment.TopCenter) = BoxWithConstraints(modifier) { val c = coil3.compose.LocalPlatformContext.current; val w = constraints.maxWidth; val h = constraints.maxHeight; val x = if (w < 200) 8 else 2
    val pede = remember(id, w, h) { coil3.request.ImageRequest.Builder(c).data(cs.anexador.endereco(id)).size(w * x, h * x).scale(coil3.size.Scale.FILL).build() }
    coil3.compose.AsyncImage(pede, null, cs.anexador.imagens, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = lugar, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium) }
/** Total de cada uma e o que a diferença quer dizer: "335 a menos na primeira". */
internal fun totaisJuntos(a: TabelaViva, b: TabelaViva): Triple<String, String, String>? { if (a.media || b.media) return null; val x = a.escrita?.let(::numeroEscrito) ?: return null; val y = b.escrita?.let(::numeroEscrito) ?: return null; if (x.antes.trim() != y.antes.trim() || x.depois.trim() != y.depois.trim()) return null; val d = x.v - y.v; return Triple(a.escrita!!, b.escrita!!, if (d == 0.0) "O total é o mesmo nas duas" else "${x.copy(casas = max(x.casas, y.casas)).escreve(kotlin.math.abs(d))} a ${if (d < 0) "menos" else "mais"} na primeira") }
internal fun iconeNoPc(p: PecaDaMesa?): Ph = p?.conteudo?.txt("tipo").orEmpty().let { t -> if (p?.tipo == "numero") Icone.columns else if (t.startsWith("audio/")) Icone.headphones else iconeDaPeca(p) }
/** A última linha nunca fica com uma palavra sozinha: a caixa estreita uma quebra por vez, sem ganhar linha, até sobrar um terço dela. */
@Composable internal fun Equilibrado(texto: String, modifier: Modifier = Modifier, estilo: TextStyle, cor: Color = Color.Unspecified, linhas: Int = Int.MAX_VALUE) { val med = androidx.compose.ui.text.rememberTextMeasurer(8); val ja = remember(texto, estilo) { IntArray(3) }; val d = LocalDensity.current; val esc = (d.density * d.fontScale * 1000).roundToInt()
    T(texto, modifier.layout { me, k -> val w = k.maxWidth; if (!k.hasBoundedWidth) { val p = me.measure(k); return@layout layout(p.width, p.height) { p.place(0, 0) } }
        if (ja[0] != w || ja[2] != esc) { val mede = { x: Int -> med.measure(texto, estilo, constraints = Constraints(maxWidth = x), density = d) }; var r = mede(w); val n = r.lineCount; var cabe = w
            if (n in 2..4) for (volta in 1..6) { val u = n - 1; if (r.getLineRight(u) - r.getLineLeft(u) >= w * .34f) break; val x = (0 until u).maxOf { r.getLineRight(it) - r.getLineLeft(it) }.toInt() - 2; if (x < w / 3) break; r = mede(x); if (r.lineCount > n) break; cabe = x }
            ja[0] = w; ja[1] = cabe; ja[2] = esc }
        val p = me.measure(k.copy(minWidth = 0, maxWidth = ja[1])); layout(max(p.width, k.minWidth), p.height) { p.place(0, 0) } }, estilo, cor, linhas) }

/** A tabela da resposta: linhas de 46 com fio, colunas que dividem a largura pelo que têm dentro. Abaixo de 600, ou se nem quebrando couber, cada linha vira um bloco. */
@Composable internal fun TabelaNoPc(p: PTabela, modifier: Modifier) = BoxWithConstraints(modifier.fillMaxWidth()) { val n = p.cabeca.size; val ls = remember(p) { p.linhas.map { l -> l.map { it.a.text } } }; val f = LocalDensity.current.fontScale
    if (n > 2 && maxWidth.value <= 604 * f.coerceAtMost(1.1f) || n > 5) return@BoxWithConstraints if (n > 5) TabelaDaFala(p, LER_NO_PC, Modifier) else TabelaEmBlocos(p, ls, T17)
    val ln = Cor.ln; val t2 = Cor.t2; val tx = LocalTinta.current; val filas = p.linhas.size + 1; val num = Letra.forte.copy(fontSize = 17.sp, lineHeight = 23.sp, fontFeatureSettings = "tnum"); val ultima = n == 2 && p.numero[1]; val fios = remember(p) { arrayOf(IntArray(0)) }
    Layout({ for (y in 0 until filas) for (x in 0 until n) androidx.compose.foundation.text.BasicText((if (y == 0) p.cabeca[x] else p.linhas[y - 1].getOrNull(x))?.a ?: androidx.compose.ui.text.AnnotatedString(""), style = (if (y == 0) S20 else if (p.numero[x] || x == 0 && n > 2) num else T17).copy(color = if (y == 0) t2 else tx, textAlign = if (ultima && x == 1) TextAlign.End else TextAlign.Start)) },
        Modifier.fillMaxWidth().drawBehind { for (y in fios[0]) drawLine(ln, Offset(0f, y.toFloat()), Offset(size.width, y.toFloat()), 1.dp.toPx()) }) { m, k -> val vao = 16.dp.roundToPx(); val livre = k.maxWidth - vao * (n - 1); val quer = IntArray(n) { x -> (0 until filas).maxOf { m[it * n + x].maxIntrinsicWidth(Constraints.Infinity) } + 1 }; val piso = IntArray(n) { x -> min(quer[x], (0 until filas).maxOf { m[it * n + x].minIntrinsicWidth(Constraints.Infinity) } + 1) }; val q = quer.sum(); val s = piso.sum()
        val w = IntArray(n) { x -> if (q <= livre) quer[x] + (livre - q) / n else if (s >= livre) livre * piso[x] / s else piso[x] + ((livre - s).toLong() * (quer[x] - piso[x]) / (q - s)).toInt() }; val ps = m.mapIndexed { i, c -> c.measure(Constraints(minWidth = w[i % n], maxWidth = w[i % n])) }
        val h = IntArray(filas) { y -> max((0 until n).maxOf { ps[y * n + it].height } + if (y == 0) 4.dp.roundToPx() else 10.dp.roundToPx(), (if (y == 0) 28.dp else 46.dp).roundToPx()) }
        fios[0] = IntArray(filas - 1).also { a -> var y = 0; for (i in a.indices) { y += h[i]; a[i] = y } }
        layout(k.maxWidth, h.sum()) { var y = 0; for (fila in 0 until filas) { var x = 0; for (c in 0 until n) { val o = ps[fila * n + c]; o.place(x, y + (h[fila] - o.height) / 2); x += w[c] + vao }; y += h[fila] } } }
}
private val T17 = Letra.texto.copy(fontSize = 17.sp, lineHeight = 23.sp)

/* ---------- o que ela diz de si ---------- */
internal fun tipoDaCoisa(b: Bancada, id: String): String { if (ehFala(id)) return "Resposta"; val p = b.est.peca(id) ?: return ""; val n = imagensDaPeca(p).size; val t = p.conteudo.txt("tipo"); return when (p.tipo) { "agente" -> "Agente"; "numero" -> "Tabela"; "texto" -> "Texto"; "tarefa" -> "Tarefa"; "compromisso" -> "Compromisso"; "decisao" -> "Escolha"; "passo" -> if (p.aparelho == "windows") "No Windows" else "No notebook"
    else -> if (n > 1) "$n imagens" else if (t.startsWith("image/")) "Imagem" else if (t.startsWith("audio/")) "Áudio" else if (t.startsWith("video/") || p.tipo == "video") "Vídeo" else "Documento" } }
@Composable private fun apoioDa(b: Bancada, id: String): String { val hoje = hojeAgora(); return if (ehGrupo(id)) "${b.est.folhas(id).size} juntas" else listOf(tipoDaCoisa(b, id), (b.est.rede.falas.find { it.peca == id }?.em ?: b.est.peca(id)?.em)?.let { quandoDaMesa(it, hoje) }.orEmpty()).filter { it.isNotEmpty() }.joinToString(", ") }
private fun tituloDaPeca(b: Bancada, id: String): String { if (!ehGrupo(id)) return b.titulo(id); val ps = b.est.folhas(id).mapNotNull(b.est::peca); return if (ps.size == 2 && ps.all { it.tipo == "numero" }) TabelaViva(ps[0]).let { a -> val o = TabelaViva(ps[1]); totaisJuntos(a, o)?.third ?: fraseDaComparacao(compararTabelas(a, o)).trimEnd('.') } else b.est.folhas(id).joinToString(" e ") { b.titulo(it) } }
/** O quadradinho de 40, à direita: a figura, o robô ou o ícone do que ela é. */
@Composable private fun Rosto(b: Bancada, id: String) { val p = b.est.peca(id); val d = b.est.rede.destaques.find { it.id == id }; val foto = (d?.arquivo ?: p?.let(::imagensDaPeca)?.firstOrNull())?.takeIf { it.txt("tipo").startsWith("image/") }
    if (p?.tipo == "agente") Box(Modifier.padding(top = 3.dp).size(40.dp), Alignment.Center) { RoboPequeno(p.conteudo.txt("cor"), p.conteudo.txt("oficio"), if (p.fazendo) "trabalhando" else if (p.estado == "nao_deu") "falhou" else "parado", 38.dp) }
    else Box(Modifier.padding(top = 3.dp).size(40.dp).clip(RoundedCornerShape(12.dp)).background(Cor.bu), Alignment.Center) { if (foto != null) FotoFina(b.est.cs, foto.txt("arquivo"), Modifier.fillMaxSize(), Alignment.Center) else Ic(if (ehGrupo(id)) Icone.arrowsMerge else if (ehFala(id)) Icone.chatText else if (d != null) Icone.image else iconeNoPc(p), 22.dp, Cor.pl) } }
@Composable internal fun PecaFechada(b: Bancada, id: String, destaque: Boolean = false) = Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 13.dp, bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
    Column(Modifier.weight(1f)) { FrenteEscrita(b.frente(id), 22.dp, cor = Cor.tx); Equilibrado(tituloDaPeca(b, id), Modifier.padding(top = 5.dp), F16); S(if (destaque) "Imagem, " + quandoDaMesa(b.destaque?.em ?: 0, hojeAgora()) else apoioDa(b, id), Modifier.padding(top = 3.dp), linhas = 1, estilo = S20) }
    if (destaque) PontoRosa(Modifier.padding(top = 9.dp)); Rosto(b, id) }

/* ---------- aberta ---------- */
/** alto: até onde vai a conversa aberta; figura: a altura da figura do destaque. */
@Composable internal fun PecaAberta(t: TelaViva, b: Bancada, m: MaoNoPc, id: String, alto: Dp, figura: Dp, chave: String = "p:$id", linha: Boolean = false) { val est = b.est; val d = b.destaque?.takeIf { it.id == id }
    if (d != null) return DestaqueNoPc(t, b, m, d, figura); if (ehConversaAberta(id)) return ConversaNaMesa(t, b, m, id, alto)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().pegaNoPc(m, id, chave, linha) { b.fecha(id) }.padding(start = 22.dp, end = 20.dp, top = 16.dp, bottom = 6.dp), Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) { FrenteEscrita(b.frente(id), 22.dp, cor = Cor.tx); Equilibrado(tituloDaPeca(b, id), Modifier.padding(top = 5.dp).semantics { heading() }, TITULO_ABERTA); S(apoioDa(b, id), Modifier.padding(top = 3.dp), linhas = 1, estilo = S20) }
            if (est.temNova(id)) Botao("Ver a versão nova", { est.verNova(id) }, tom = Tom.TINTA, altura = 38.dp, lado = 14.dp); Rosto(b, id) }
        Column(Modifier.fillMaxWidth().recolheNoClique(m, id).padding(start = 22.dp, end = 22.dp, top = 2.dp, bottom = 14.dp)) { CorpoDaPeca(t, b, m, id) }
        val ctx = LocalContext.current; FlowRow(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), Arrangement.spacedBy(2.dp)) { for (a in acoesDa(b, ctx, id)) key(a.nome) { Row(Modifier.toquePc(null, cor = Cor.bu, aoTocar = a.faz).height(38.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Ic(a.icone, 18.dp, Cor.t2); T(a.nome, estilo = Letra.s.copy(lineHeight = 20.sp, fontWeight = FontWeight.Medium), cor = Cor.t2, linhas = 1) } } }
    } }
@Composable private fun CorpoDaPeca(t: TelaViva, b: Bancada, m: MaoNoPc, id: String) { val est = b.est; val f = est.rede.falas.find { it.peca == id }; val p = est.peca(id); val l = est.lugares[id]
    if (f != null) SelectionContainer { TextoFormatado(remember(f.resposta) { semMarcadores(f.resposta) }) }
    else if (ehGrupo(id) && l?.de != null) { val ps = l.de.orEmpty(); if (ps.size == 2 && ps.all { est.peca(it)?.tipo == "numero" }) Juntas(est, l, false, { b.lei.separa(id) }) else { for (x in ps) key(x) { T(b.titulo(x), Modifier.padding(top = 12.dp, bottom = 6.dp), Letra.t1); CorpoDaPeca(t, b, m, x) }; Botao("Separar", { b.lei.separa(id) }, Modifier.padding(top = 14.dp), altura = 44.dp) } }
    else if (p == null) S("Esta peça não existe mais.")
    else { val fotos = imagensDaPeca(p); val c = p.conteudo; when {
        fotos.isNotEmpty() -> Fotos(t, b, m, id, fotos)
        p.tipo == "agente" && !p.fazendo && !p.espera -> { val texto = c.txt("texto"); SelectionContainer { Column { if (p.resumo.isNotEmpty() && !texto.startsWith(p.resumo)) T(p.resumo, Modifier.padding(bottom = 10.dp)); if (texto.isNotEmpty()) TextoFormatado(texto) } }; AbrirEm(t, b, p, "Abrir o trabalho", Icone.robot) }
        p.tipo == "arquivo" || p.tipo == "video" -> { val varios = c["arquivos"].lista().orEmpty().mapNotNull { it.obj() }; if (varios.size > 1) for (x in varios.take(12)) S(x.txt("nome"), Modifier.padding(vertical = 3.dp), linhas = 1) else if (c.txt("texto").isNotEmpty()) SelectionContainer { TextoFormatado(c.txt("texto")) }; AbrirEm(t, b, p, "Abrir o arquivo", iconeDaPeca(p)) }
        else -> Conteudo(est, p, Tam.G, false) } } }
@Composable private fun AbrirEm(t: TelaViva, b: Bancada, p: PecaDaMesa, nome: String, icone: Ph) { val abre = abridorDaPeca(t, b.est.cs, p) ?: return
    Row(Modifier.padding(top = 4.dp).toquePc(null, 16.dp, fora = 8.dp, cor = Cor.bu, aoTocar = abre).fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ic(icone, 20.dp, Cor.pl); T(nome, Modifier.weight(1f), Letra.texto.copy(fontWeight = FontWeight.Medium), linhas = 1); Ic(Icone.caretRight, 16.dp, Cor.t2) } }
@Composable private fun Lupa(modifier: Modifier) = Box(modifier.padding(10.dp).size(36.dp).solta(CircleShape), Alignment.Center) { Ic(Icone.magnifyingGlassPlus, 19.dp, Cor.tx) }
/** Clicar numa abre aquela, grande, com zoom (chat/ImagemPc.kt). */
@Composable private fun Fotos(t: TelaViva, b: Bancada, m: MaoNoPc, dona: String, l: List<JsonObject>) { val mostra = l.take(if (l.size > 3) 4 else 3)
    for (par in mostra.withIndex().chunked(2)) Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), Arrangement.spacedBy(12.dp)) { for ((i, f) in par) key(f.txt("arquivo")) { val id = f.txt("arquivo"); DisposableEffect(id) { onDispose { m.onde.remove("foto:$dona:$id") } }
        Column(Modifier.weight(1f).onPlaced { m.onde["foto:$dona:$id"] = it }.toque("Ver ${f.txt("nome")} em tamanho grande", .99f) { abreImagens(t, b.est.cs, l, i) }) {
            Box { FotoFina(b.est.cs, id, Modifier.fillMaxWidth().height(300.dp).onGloballyPositioned { ONDE_ESTA[id] = it.boundsInWindow() }.clip(RoundedCornerShape(14.dp)).background(Cor.bu)); Lupa(Modifier.align(Alignment.TopEnd)) }
            S(if (i == mostra.lastIndex && l.size > mostra.size) "e mais ${l.size - mostra.size}" else f.txt("nome").substringBeforeLast('.').replace(Regex("[-_]+"), " "), Modifier.padding(start = 2.dp, top = 7.dp), linhas = 1, estilo = S20) } } } }

/* ---------- o destaque ---------- */
internal fun arquivoDoDestaque(d: Destaque) = d.arquivo?.takeIf { it.txt("tipo").startsWith("image/") }
@Composable private fun DestaqueNoPc(t: TelaViva, b: Bancada, m: MaoNoPc, d: Destaque, figura: Dp) { val est = b.est; val lei = b.lei; val a = arquivoDoDestaque(d); val ln = Cor.ln; val pequena = b.pequena
    fun abre() { if (a != null) abreImagens(t, est.cs, listOf(a), 0) else if (d.alvo.startsWith("pc_")) b.abre(d.alvo) else t.casca.mesa?.let { mp -> if (d.arquivo != null) mp.trocar("chat/arquivo", mapOf("c" to d.conversa, "id" to d.arquivo!!.txt("arquivo"))) else mp.telaNoPainel("chat/agente", mapOf("id" to d.alvo)) } }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().pointerInput(d.id) { detectTapGestures { b.recolheDestaque() } }.padding(start = 22.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)) {
            Column(Modifier.weight(1f).padding(top = 8.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { FrenteEscrita(lei.frente(d.frente), 28.dp, cor = Cor.tx); S(quandoDaMesa(d.em, hojeAgora()), linhas = 1, estilo = S20) }; Equilibrado(d.nome, Modifier.padding(top = 5.dp).semantics { heading() }, if (pequena) TITULO_DESTAQUE.copy(fontSize = 24.sp, lineHeight = 31.sp) else TITULO_DESTAQUE) }
            BotaoPc(Icone.x, "Recolher o destaque", tecla = "Esc", tamanho = 19.dp) { b.recolheDestaque() } }
        Column(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 2.dp, bottom = 14.dp)) { if (d.diz.isNotEmpty()) T(d.diz, Modifier.padding(bottom = 10.dp))
            if (a != null) { val id = a.txt("arquivo"); Box(Modifier.padding(top = 4.dp, bottom = 14.dp).toque("Ver ${d.nome} em tamanho grande", .995f) { abre() }) { FotoFina(est.cs, id, Modifier.fillMaxWidth().height(figura).onGloballyPositioned { ONDE_ESTA[id] = it.boundsInWindow() }.clip(RoundedCornerShape(16.dp)).background(Cor.bu).drawWithContent { drawContent(); drawRoundRect(ln, cornerRadius = CornerRadius(16.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())) }); Lupa(Modifier.align(Alignment.TopEnd)) } } else Botao("Abrir", { abre() }, Modifier.padding(bottom = 12.dp), altura = 44.dp)
            if (d.quer.isNotEmpty()) FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) { Row(Modifier.padding(end = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { PontoRosa(); T(d.quer, estilo = Letra.t1) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Botao("Aprovar", { lei.aprova(d); b.confereDestaque() }, tom = Tom.PRINCIPAL, altura = 44.dp, lado = 20.dp); Botao("Pedir mudança", { est.rede.pede.find { it.id == d.id }?.let { lei.responde(it); b.foca() } }, tom = Tom.TEXTO, altura = 44.dp); Botao("Já falei disso", { b.jaFalei() }, tom = Tom.TEXTO, altura = 44.dp) } } }
        b.naFila.firstOrNull()?.let { p -> Row(Modifier.fillMaxWidth().drawBehind { drawLine(ln, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }.toquePc("Ver grande: ${p.nome}", 0.dp, 1f, cor = Cor.bu) { b.mostraDestaque(p.id) }.heightIn(min = 72.dp).padding(start = 22.dp, end = 14.dp, top = 9.dp, bottom = 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            arquivoDoDestaque(p)?.let { FotoFina(est.cs, it.txt("arquivo"), Modifier.size(72.dp, 52.dp).clip(RoundedCornerShape(10.dp)).background(Cor.bu)) }; Column(Modifier.weight(1f)) { FrenteEscrita(lei.frente(p.frente), cor = Cor.tx); T(p.nome, estilo = M16) }; S("Espera a vez", linhas = 1) } }
    } }

/* ---------- a conversa inteira, na mesa ---------- */
@Composable private fun ConversaNaMesa(t: TelaViva, b: Bancada, m: MaoNoPc, id: String, alto: Dp) { val cs = b.est.cs; val c = remember(id) { cs.aberta(id.drop(3)) }; val vida = LocalLifecycleOwner.current.lifecycle; val hoje = hojeAgora(); val mp = LocalCasca.current.mesa; val ctx = LocalContext.current
    if (c !== b.est.atual) { DisposableEffect(c) { cs.aVista += c; onDispose { cs.sairDaTela(c) } }; LaunchedEffect(c) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { cs.vigiar(c) } } }
    val l = c.todos.filter { it.dono || it.texto.isNotEmpty() || it.blocos.isNotEmpty() }; val lista = remember(id) { androidx.compose.foundation.lazy.LazyListState() }; var posta by remember(id) { mutableStateOf(false) }; LaunchedEffect(l.size, c.carregada) { if (l.isNotEmpty() && (!posta || !lista.canScrollForward)) { lista.scrollToItem(l.indexOfLast { it.dono }.coerceAtLeast(0)); posta = true } }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { FrenteEscrita(b.frente(id), 28.dp, Modifier.weight(1f), cor = Cor.tx); BotaoPc(Icone.x, "Fechar a conversa", tecla = "Esc", tamanho = 19.dp) { b.fecha(id) } }
        if (l.isEmpty()) Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) { if (c.erro.isNotEmpty()) S(c.erro) else if (c.carregada) S("Nada nesta conversa ainda.") else if (b.est.rede.semRede) S("Sem conexão. A conversa aparece quando ela voltar.") else Demorando { S("Abrindo a conversa") } }
        else LazyColumn(Modifier.fillMaxWidth().height(alto).somePelasPontasDe(Cor.sf, 14.dp, 20.dp), lista, PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 20.dp)) { items(l, { it.id }, { if (it.dono) "eu" else "ela" }) { x -> SelectionContainer { Column(Modifier.fillMaxWidth()) {
            if (x.dono) FalaDele(semMarcadores(x.texto), Modifier.padding(top = 10.dp, bottom = 10.dp)) else { val f = b.lei.falas.find { it.conversa.id == c.id && it.resposta.isNotEmpty() && it.resposta == x.texto }; Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) { x.em?.let { S(quandoDaMesa(it, hoje), linhas = 1) }; if (f != null && mp != null) { Spacer(Modifier.weight(1f)); BotaoPc(Icone.dotsThree, "O que fazer com esta resposta", Modifier.offset(x = 6.dp).size(36.dp), cor = Cor.t2) { menuDaCoisa(b, mp, ctx, f.peca) } } }; val texto = remember(x.blocos, x.texto) { semMarcadores(respostaDosBlocos(x.blocos).ifEmpty { x.texto }) }; val (frase, resto) = remember(texto) { principalDe(texto) }
                if (texto.isEmpty()) T("Pensando", cor = Cor.t2) else { if (frase.isNotEmpty()) Equilibrado(frase, Modifier.padding(bottom = 8.dp), if (frase.length <= 100) Letra.al.copy(fontSize = 25.sp, lineHeight = 33.sp) else Letra.t1); if (resto.isNotEmpty()) TextoFormatado(resto) }; Spacer(Modifier.height(30.dp)) } } } } }
    } }
@Composable private fun Modifier.somePelasPontasDe(bg: Color, alto: Dp, pe: Dp): Modifier = drawWithContent { drawContent(); val a = alto.toPx(); val p = pe.toPx(); drawRect(Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0f)), 0f, a), Offset.Zero, Size(size.width, a)); drawRect(Brush.verticalGradient(listOf(bg.copy(alpha = 0f), bg), size.height - p, size.height), Offset(0f, size.height - p), Size(size.width, p)) }
@Composable internal fun FalaDele(texto: String, modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth(), Alignment.CenterEnd) { Layout({ T(texto.trim().ifEmpty { "Anexo" }, Modifier.background(Cor.bu, RoundedCornerShape(22.dp)).padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 11.dp)) }) { ms, k -> val p = ms[0].measure(Constraints(maxWidth = (k.maxWidth * .78f).roundToInt())); layout(p.width, p.height) { p.place(0, 0) } } }

/* ---------- a mesa: colunas de peças, levadas por mola ---------- */
@Composable internal fun AsPecas(t: TelaViva, b: Bancada, m: MaoNoPc, alto: Dp, figura: Dp) = BoxWithConstraints(Modifier.fillMaxWidth().onPlaced { m.onde["pecas"] = it }) { val d = LocalDensity.current; val n = b.modo?.colunas ?: 1; val W = constraints.maxWidth; val vao = with(d) { 14.dp.toPx() }; val cw = (W - vao * (n - 1)) / n
    val ordem = b.ordem(m.previa ?: b.naMesa).filter { b.existe(it) || it == b.destaque?.id }.distinct(); fun chaveDe(i: String, ab: Boolean) = "$i:$ab:${W}:$n:${d.fontScale}"
    val med = ordem.map { i -> val ab = b.aberta(i); PecaPorPor(i, if (ab) min(2, n) else 1, (m.alturas[chaveDe(i, ab)] ?: 0).toFloat(), i == b.destaque?.id || i == m.id) }; val (lug, total) = remember(med.map { listOf(it.id, it.partes, it.alto, it.fixo) }, n, vao) { lugaresNasColunas(med, n, vao) }
    val (saem, saiu) = saindoDaMesa(ordem); SideEffect { m.desenhou = true }
    Box(Modifier.fillMaxWidth().height(with(d) { total.toDp() })) { for (i in saem + ordem) key(i) { val sai = i in saem; val ab = !sai && b.aberta(i); val p = med.find { it.id == i }; val l = lug[i]; val w = if (p == null) m.corpos[i]?.w?.targetValue ?: cw else cw * p.partes + vao * (p.partes - 1); val h = p?.alto ?: m.corpos[i]?.h?.targetValue ?: 0f
        val alvo = if (l == null) m.corpos[i]?.let { Rect(Offset(it.x.targetValue, it.y.targetValue), Size(w, h)) } ?: Rect(0f, 0f, w, 1f) else Rect(Offset(l.c * (cw + vao), l.y), Size(w, h)); UmaPeca(t, b, m, i, alvo, ab, sai, alto, figura, { x -> if (!sai && x > 0) m.alturas[chaveDe(i, ab)] = x }) { saiu(i) } } }
}
/** As que saíram ficam só o tempo de voltar para a linha delas. */
@Composable private fun saindoDaMesa(ids: List<String>): Pair<List<String>, (String) -> Unit> { val saindo = remember { mutableStateListOf<String>() }; val antes = remember { arrayOf(emptyList<String>()) }; val foram = antes[0].filter { it !in ids }
    SideEffect { antes[0] = ids; saindo.removeAll { it in ids }; saindo += foram.filter { it !in saindo } }; return (saindo + foram).filter { it !in ids }.distinct() to { i -> saindo.remove(i) } }
@Composable private fun UmaPeca(t: TelaViva, b: Bancada, m: MaoNoPc, id: String, alvo: Rect, aberta: Boolean, sai: Boolean, alto: Dp, figura: Dp, medida: (Int) -> Unit, aoSair: () -> Unit) { val calmo = LocalCalmo.current; val dens = LocalDensity.current; val est = b.est; val na = m.id == id; val medidaJa = alvo.height > 1f; val destaque = b.destaque?.id == id
    val corpo = remember(id) { val pcs = m.rect("pecas"); val li = if (m.desenhou) m.rect("l:$id") else null; val c = if (!m.desenhou) Corpo(alvo, if (medidaJa) 1f else 0f, 1f) else if (li != null && pcs != null) Corpo(li.translate(-pcs.left, -pcs.top), .4f, 1f) else Corpo(alvo.translate(0f, 14f * dens.density), 0f, 1f); m.corpos[id] = c; c }; val nasceu = remember(id) { m.desenhou }
    DisposableEffect(id) { onDispose { if (m.corpos[id] === corpo) m.corpos.remove(id); m.onde.remove("p:$id") } }
    val destino = if (sai) m.rect("l:$id")?.let { r -> m.rect("pecas")?.let { p -> r.translate(-p.left, -p.top) } } ?: alvo else alvo
    if (medidaJa || sai) LaunchedEffect(destino, sai, na, calmo) { if (!nasceu && corpo.h.value < 2f) { corpo.vai(alvo, 1f, 1f, true) } else corpo.vai(destino, 1f, if (sai) 0f else if (na) .3f else 1f, calmo); if (sai) aoSair() } else if (sai) LaunchedEffect(Unit) { aoSair() }
    val inter = remember { MutableInteractionSource() }; val passa by inter.collectIsHoveredAsState(); val dentro = remember { FocusRequester() }; val teclado = LocalCasca.current.mesa?.porTecla == true; var comFoco by remember { mutableStateOf(false) }; val sel = id in est.sel; val a = m.alvo?.takeIf { it.o == Larga.JUNTA && it.id == id }; val par = m.id != null && !na && m.id?.let { b.lei.nomeDeJuntar(listOf(it, id)) } == "Comparar"
    val cor = if (sel || a != null || comFoco && teclado) Cor.ac else if (par) Cor.pl else Color.Transparent; val sombra by animateDpAsState(if (passa) 14.dp else 7.dp, some(140), label = "sombra"); val nome = listOfNotNull(b.frente(id)?.nome, tituloDaPeca(b, id)).joinToString(": ")
    Box(Modifier.zIndex(if (sai) -1f else if (aberta) 1f else 0f).layout { me, _ -> val w = max(1, corpo.w.value.roundToInt()); val h = max(1, corpo.h.value.roundToInt()); val p = me.measure(Constraints.fixed(w, h)); layout(0, 0) { p.placeWithLayer(0, 0) { translationX = corpo.x.value; translationY = corpo.y.value; alpha = corpo.a.value.coerceIn(0f, 1f) } } }.onPlaced { m.onde["p:$id"] = it }
        .then(if (sai) Modifier.clearAndSetSemantics { } else Modifier.semantics { isTraversalGroup = true; contentDescription = "Peça $nome"; selected = sel; stateDescription = if (aberta) "aberta" else "fechada"; onClick(if (aberta) "Recolher" else "Abrir") { b.alterna(id); true }; customActions = listOf(CustomAccessibilityAction("Falar") { b.fala(id); true }, CustomAccessibilityAction(if (id in b.naMesa) "Guardar" else "Fixar") { if (id in b.naMesa) b.guarda(listOf(id)) else b.poe(id, 0); true }) })
        .anel(cor, 24.dp).solta(CARTAO, altura = sombra).clip(CARTAO).hoverable(inter).focusRequester(dentro).onFocusChanged { comFoco = it.isFocused; if (it.isFocused) m.foco = id else if (m.foco == id) m.foco = null }.focusable(interactionSource = inter)
        .then(if (sai || aberta) Modifier else Modifier.pegaNoPc(m, id, "p:$id", false, !destaque) { em -> runCatching { dentro.requestFocus() }; m.clicou(id, em) })) {
        // o conteúdo é medido na largura final, não a cada quadro da mola
        Box(Modifier.layout { me, k -> val p = me.measure(Constraints(minWidth = alvo.width.roundToInt().coerceAtLeast(1), maxWidth = alvo.width.roundToInt().coerceAtLeast(1))); layout(k.maxWidth, k.maxHeight) { p.place(0, 0) } }.onSizeChanged { medida(it.height) }) { if (aberta) PecaAberta(t, b, m, id, alto, figura) else PecaFechada(b, id, destaque) }
    }
}
