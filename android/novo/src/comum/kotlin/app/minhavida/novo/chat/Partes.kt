package app.minhavida.novo.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import java.io.File

/** O que as linhas da conversa sabem fazer. Um só por tela, para nenhuma linha se redesenhar por causa dele. */
@Stable internal class Acoes(val cs: Conversas, val cv: ConversaAberta, val t: TelaViva, val fio: EstadoDoFio, val deNovo: () -> Unit, val editar: (String) -> Unit) { val casca get() = t.casca }
internal val LocalAcoes = staticCompositionLocalOf<Acoes> { error("fora da conversa") }
internal fun copiar(ctx: Context, t: String) = ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("conversa", t))

@Composable internal fun LinhaDaConversa(x: Item, chega: Chegada.De?) {
    when (x) {
        is Eu -> MinhaFala(x)
        is Fala -> FalaDela(x, chega)
        is Passos -> LinhaDosPassos(x)
        is Anexado -> Box(Modifier.padding(top = 12.dp, bottom = 2.dp)) { ArquivoDaConversa(x.id) }
        is DeAgente -> CartaoDoAgente(x)
        is DeSub -> LinhaDoSub(x.b)
        is Pede -> PedidoDaRami(x.b)
        is NoMeio -> Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.End) { Balao(x.texto) }
        is Nota -> S(x.texto, Modifier.padding(vertical = 10.dp))
        is Espera -> Esperando(x)
        is Mudou -> Feito(x.texto, true, Modifier.padding(top = 6.dp))
        is Pe -> PeDaResposta(x)
    }
}

/* ---------- o que ele disse ---------- */
private val ENDERECO = Regex("https?://[^\\s<>\"']*[^\\s<>\"'.,;:!?)]")
private fun comLinks(t: String) = if (!t.contains("http")) AnnotatedString(t) else buildAnnotatedString { var de = 0; for (m in ENDERECO.findAll(t)) { append(t.substring(de, m.range.first)); withLink(LinkAnnotation.Url(m.value, TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline)))) { append(m.value) }; de = m.range.last + 1 }; append(t.substring(de)) }
/** fundo: de 0 a 1, para a mensagem que ainda voa da caixa até aqui. */
@Composable internal fun Balao(texto: String, modifier: Modifier = Modifier, fundo: () -> Float = { 1f }) { val bu = Cor.bu
    Box(modifier.widthIn(max = 292.dp).drawBehind { drawRoundRect(bu, cornerRadius = CornerRadius(24.dp.toPx()), alpha = fundo()) }.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 13.dp)) { T(remember(texto) { comLinks(texto) }) }
}
@Composable private fun MinhaFala(x: Eu) {
    val a = LocalAcoes.current; val voo = a.fio.voo?.takeIf { it.k == x.k }; val presa = a.cv.saindo?.takeIf { it.aparece && a.fio.presa == x.k }; var ultima by remember { mutableStateOf(presa) }; if (presa != null) ultima = presa // o estado fecha com o texto que tinha
    Column(Modifier.fillMaxWidth().padding(bottom = 22.dp), horizontalAlignment = Alignment.End) {
        for (id in x.arquivos) Box(Modifier.padding(bottom = 8.dp)) { ArquivoDaConversa(id, dele = true) }
        if (x.texto.isNotEmpty()) SelectionContainer { Balao(x.texto, if (voo != null) Modifier.onPlaced { voo.balao = it }.graphicsLayer { alpha = 0f } else Modifier) }
        AbreEFecha(presa != null) { ultima?.let { EstadoDoEnvio(it, a) } }
    }
}
/** A mensagem que ainda não saiu do aparelho: o que falta e, se ela parou, o que ele pode fazer. */
@Composable private fun EstadoDoEnvio(x: Envio, a: Acoes) = Column(horizontalAlignment = Alignment.End) {
    val falta = x.anexos.filter { it.id == null }; if (falta.isNotEmpty() && x.texto.isNotBlank()) S("com " + falta.joinToString(", ") { if (it.voz) "mensagem de voz" else it.nome }, Modifier.padding(top = 6.dp, end = 6.dp), linhas = 2)
    Row(Modifier.padding(top = 6.dp, end = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Ic(if (x.parada) Icone.warningCircle else Icone.clock, 16.dp, if (x.parada) Cor.tx else Cor.t2); if (x.parada) T("não enviada", estilo = Letra.s) else S(x.estado) }
    if (x.parada) { if (x.motivo.isNotEmpty()) S(x.motivo, Modifier.padding(top = 2.dp, end = 6.dp), linhas = 3)
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { Botao("Tirar", { a.cs.desistirDoEnvio(a.cv) }, tom = Tom.TEXTO); Botao("Tentar de novo", { a.cs.mandarDeNovo(a.cv) }) } }
}

/* ---------- o que ela disse ---------- */
@Composable private fun FalaDela(x: Fala, chega: Chegada.De?) {
    val a = LocalAcoes.current; val l = a.cs.leitor; val lendo = l.lendo == x.turno
    // ouvindo: o parágrafo lido fica em tinta, o resto recua
    val cor = if (!lendo) Cor.tx else { val f = l.falando; val meu = remember(x.texto, f) { f.isEmpty() || textoParaFala(x.texto).let { t -> t.contains(f.take(40)) || f.contains(t.take(40)) } }; if (meu) Cor.tx else Cor.t2 }
    val c by animateColorAsState(cor, some(Tempo.T3), label = "lida"); val titulo = remember(x.texto) { Escritos.de(x.texto).pedacos.firstOrNull() is PTitulo }
    SelectionContainer(Modifier.fillMaxWidth().padding(top = (if (x.cima == 14 && titulo) 22 else x.cima).dp)) { TextoFormatado(x.texto, chega = chega, cor = c) }
}
@Composable private fun Esperando(x: Espera) {
    val run = LocalAcoes.current.cv.execucao; var mostra by remember(x.passou, x.depois) { mutableStateOf(!x.depois) }; LaunchedEffect(x.passou, x.depois) { if (x.depois) { delay(2500); mostra = true } }
    if (mostra || run?.reconectando == true || run?.parando == true) Row(Modifier.fillMaxWidth().padding(top = if (x.depois) 8.dp else 0.dp).heightIn(min = 48.dp).surge(200), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Gira(18.dp); TextoQueTroca(if (run?.parando == true) "Parando" else if (run?.reconectando == true) SEM_REDE else "Pensando") }
}
private const val SEM_REDE = "Sem conexão. Continuo quando voltar"

/** O texto velho sai 9 dp para cima, o novo entra de baixo. */
@Composable internal fun TextoQueTroca(texto: String, modifier: Modifier = Modifier, estilo: TextStyle = Letra.s, cor: Color = Cor.t2, linhas: Int = 1) {
    val d = with(LocalDensity.current) { 9.dp.roundToPx() }
    AnimatedContent(texto, modifier, { (slideInVertically(some(Tempo.T3)) { d } + fadeIn(some())) togetherWith (slideOutVertically(some(Tempo.T3)) { -d } + fadeOut(some())) using SizeTransform(false) { _, _ -> snap() } }, Alignment.CenterStart, "troca") { T(it, estilo = estilo, cor = cor, linhas = linhas) }
}
/** Abre e fecha em altura, 220 ms. */
@Composable internal fun AbreEFecha(aberto: Boolean, modifier: Modifier = Modifier, conteudo: @Composable () -> Unit) = AnimatedVisibility(aberto, modifier, expandVertically(muda(), Alignment.Top) + fadeIn(some()), shrinkVertically(muda(), Alignment.Top) + fadeOut(some())) { conteudo() }
@Composable internal fun Seta(aberta: Boolean, tamanho: Dp = 16.dp) { val g by animateFloatAsState(if (aberta) 180f else 0f, muda(), label = "seta"); Ic(Icone.caretDown, tamanho, Cor.t2, Modifier.graphicsLayer { rotationZ = g }) }

/* ---------- passos ---------- */
private const val A_VISTA = 8
@Composable private fun LinhaDosPassos(x: Passos) {
    val cv = LocalAcoes.current.cv; val fio = LocalAcoes.current.fio; val run = cv.execucao; val k = "g:" + x.k; val aberto = cv.abertos[k] == true
    val texto = if (!x.vivo) resumo(x) else if (run?.parando == true) "Parando" else if (run?.reconectando == true) SEM_REDE else if (x.itens.isEmpty()) "Pensando" else fazendoAgora(x.itens)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().toqueLinha { fio.mexe(); cv.abertos[k] = !aberto }.heightIn(min = 48.dp).semantics { stateDescription = if (aberto) "aberto" else "fechado" }, verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(x.vivo, enter = expandHorizontally(muda()) + fadeIn(some()), exit = shrinkHorizontally(muda()) + fadeOut(some())) { Gira(18.dp, Modifier.padding(end = 8.dp)) }
            TextoQueTroca(texto, Modifier.weight(1f, false)); Spacer(Modifier.width(6.dp)); Seta(aberto)
        }
        AbreEFecha(aberto) { Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            val sobra = if (cv.abertos["t:" + x.k] == true) 0 else x.itens.size - A_VISTA
            if (sobra > 0) Box(Modifier.toqueLinha { cv.abertos["t:" + x.k] = true }.heightIn(min = 44.dp), Alignment.CenterStart) { S("ver mais $sobra", estilo = Letra.sForte, cor = Cor.tx) }
            for (b in if (sobra > 0) x.itens.drop(sobra) else x.itens) UmPasso(b, cv)
            if (x.lista.isNotEmpty()) { if (x.itens.isNotEmpty()) S("Tarefas, ${x.lista.count { it.estado == "completed" }} de ${x.lista.size}", Modifier.padding(top = 10.dp, bottom = 2.dp), estilo = Letra.sForte); for (t in x.lista) UmaTarefa(t, x.vivo || cv.execucao != null) }
        } }
    }
}
private fun resumo(x: Passos): String { val e = x.itens.singleOrNull(); return if (x.itens.isEmpty()) "Tarefas, ${x.lista.count { it.estado == "completed" }} de ${x.lista.size}" else if (e is BlocoConversa.Etapa && !e.erro) nomeDaEtapa(e).let { (n, d) -> if (d.isEmpty() || e.comando.contains("minha_vida.py")) n else "$n $d" } else if (x.itens.none { it is BlocoConversa.Etapa }) "Pensou antes de responder" else resumoGrupo(x.itens) }
internal enum class Sinal { FEITO, VAI, FALTA, ERRO }
/** O mesmo círculo para passo, tarefa e pedido respondido. */
@Composable internal fun Circulo(s: Sinal, modifier: Modifier = Modifier, tamanho: Dp = 22.dp) = Box(modifier.size(tamanho), Alignment.Center) { when (s) {
    Sinal.FEITO -> Marca(true, tamanho = tamanho); Sinal.VAI -> Gira(tamanho); Sinal.FALTA -> Marca(false, tamanho = tamanho)
    Sinal.ERRO -> { Marca(false, tamanho = tamanho); Ic(Icone.x, 13.dp, Cor.tx) }
} }
@Composable internal fun UmaTarefa(t: ItemDaConversa, vivo: Boolean) = Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 7.dp).semantics(mergeDescendants = true) { stateDescription = when (t.estado) { "completed" -> "feita"; "in_progress" -> "fazendo agora"; "cancelled" -> "cancelada"; else -> "a fazer" } }, Arrangement.spacedBy(12.dp)) {
    Circulo(when (t.estado) { "completed" -> Sinal.FEITO; "in_progress" -> if (vivo) Sinal.VAI else Sinal.FALTA; "cancelled" -> Sinal.ERRO; else -> Sinal.FALTA }, Modifier.padding(top = 2.dp)); T(t.texto, Modifier.weight(1f), cor = if (t.estado == "cancelled" || t.estado == "pending") Cor.t2 else Cor.tx)
}
@Composable internal fun UmPasso(b: BlocoConversa, cv: ConversaAberta?) {
    val e = b as? BlocoConversa.Etapa; val k = if (e != null) "e:" + e.id else "p:" + (b as BlocoConversa.Pensou).id; var meu by remember { mutableStateOf(false) }; val aberto = cv?.abertos?.get(k) ?: meu
    val (nome, detalhe) = if (e != null) nomeDaEtapa(e) else "Pensou" to ""
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().toqueLinha { if (cv != null) cv.abertos[k] = !aberto else meu = !aberto }.heightIn(min = 44.dp).padding(vertical = 7.dp).semantics { stateDescription = if (aberto) "aberto" else "fechado" }, Arrangement.spacedBy(12.dp)) {
            Circulo(if (e == null) Sinal.FEITO else if (e.erro) Sinal.ERRO else if (e.fim != 0L) Sinal.FEITO else Sinal.VAI, Modifier.padding(top = 2.dp))
            val t2 = Cor.t2; T(remember(nome, detalhe, t2) { buildAnnotatedString { append(nome); if (detalhe.isNotEmpty()) withStyle(SpanStyle(t2, Letra.s.fontSize)) { append("  $detalhe") } } }, Modifier.weight(1f), linhas = if (aberto) 6 else 2)
            if (e != null && e.fim != 0L && e.ini != 0L) duracaoCurta(e.fim - e.ini).let { if (it.isNotEmpty()) S(it, Modifier.padding(top = 3.dp), estilo = Letra.s.coluna()) }
        }
        AbreEFecha(aberto) { val texto = if (e == null) (b as BlocoConversa.Pensou).texto else listOf(e.comando.ifEmpty { e.previa }, e.saida.ifEmpty { if (e.fim != 0L) "Sem texto de resultado." else "Ainda em andamento." }).filter { it.isNotEmpty() }.joinToString("\n\n")
            CaixaDeTexto(texto, Modifier.padding(start = 34.dp, bottom = 8.dp)) }
    }
}
@Composable internal fun CaixaDeTexto(texto: String, modifier: Modifier = Modifier, maximo: Dp = 260.dp) = Box(modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(Cor.bu).heightIn(max = maximo).verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 11.dp)) { SelectionContainer { S(texto.take(12_000), cor = Cor.tx) } }

/** A linha das folhas: ícone solto, sem círculo. */
@Composable internal fun LinhaIc(titulo: String, icone: Ph, fim: (@Composable RowScope.() -> Unit)? = null, aoTocar: () -> Unit) = LinhaLista(titulo, comeco = { Ic(icone, 22.dp) }, fim = fim, aoTocar = aoTocar)

/* ---------- arquivos ---------- */
internal fun iconeDoArquivo(q: ArquivoConversa) = when { q.imagem -> Icone.image; q.audio -> Icone.waveform; q.pagina -> Icone.browser; q.tipo == "application/pdf" -> Icone.filePdf; q.tipo.startsWith("video/") -> Icone.filmStrip; q.tipo == "text/csv" || q.tipo.contains("spreadsheet") || q.tipo.contains("tab-separated") -> Icone.columns; else -> Icone.fileText }
@Composable private fun ArquivoDaConversa(id: String, dele: Boolean = false) {
    val a = LocalAcoes.current; val q = a.cv.arquivos[id]
    if (q == null) { LaunchedEffect(id) { a.cs.lerArquivos(a.cv) }; S(if (a.cv.carregada && a.cv.execucao == null) "Este arquivo não está mais disponível." else "O arquivo está chegando.", Modifier.padding(vertical = 8.dp)); return }
    UmArquivo(a.cs, q, a.cv, dele)
}
@Composable internal fun UmArquivo(cs: Conversas, q: ArquivoConversa, cv: ConversaAberta, dele: Boolean = false) {
    when {
        q.imagem -> { var falhou by remember(q.id) { mutableStateOf(false) }; val bu = Cor.bu
            if (falhou) CartaoDeArquivo(q, "Não consegui carregar a imagem.", Modifier.abre("chat/arquivo", "c" to cv.id, "id" to q.id, canto = 24.dp, fora = 0.dp))
            // tamanho fixo: a imagem que termina de carregar não empurra o que está sendo lido
            else AsyncImage(cs.anexador.endereco(q.id), q.nome, cs.anexador.imagens, Modifier.abre("chat/arquivo", "c" to cv.id, "id" to q.id, canto = 24.dp, fora = 0.dp, nome = "Abrir ${q.nome}").then(if (NO_COMPUTADOR) Modifier.onGloballyPositioned { ONDE_ESTA[q.id] = it.boundsInWindow() } else Modifier).size(208.dp, 148.dp).clip(Forma.balao).background(bu), contentScale = ContentScale.Crop, onError = { falhou = true }) }
        q.audio -> CartaoDeAudio(cs, q, cv)
        else -> CartaoDeArquivo(q, "${nomeDoTipo(q.tipo, q.nome)}, ${tamanho(q.tamanho)}", Modifier.abre("chat/arquivo", "c" to cv.id, "id" to q.id, canto = 24.dp, fora = 0.dp))
    }
}
@Composable private fun CartaoDeArquivo(q: ArquivoConversa, apoio: String, modifier: Modifier) = Row(modifier.fillMaxWidth().solta(Forma.balao).heightIn(min = 68.dp).padding(start = 14.dp, end = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { CirculoIcone(iconeDoArquivo(q)); Column(Modifier.weight(1f).padding(vertical = 10.dp)) { T(q.nome, linhas = 1); S(apoio, linhas = 1) }; Ic(Icone.caretRight, 18.dp, Cor.t2) }
@Composable private fun CartaoDeAudio(cs: Conversas, q: ArquivoConversa, cv: ConversaAberta) {
    val k = "t:" + q.id; val aberta = cv.abertos[k] == true
    Column(Modifier.width(292.dp).clip(Forma.balao).background(Cor.bu)) {
        TocaAudio(cs, q.id, 0, { cs.anexador.baixar(q) }, Modifier.padding(start = 6.dp, end = 18.dp)) { cv.recado = Recado(it) }
        if (q.transcricao.isNotEmpty()) { Row(Modifier.fillMaxWidth().toqueLinha(fora = 0.dp) { cv.abertos[k] = !aberta }.heightIn(min = 48.dp).padding(horizontal = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { S("Transcrição"); Seta(aberta) }
            AbreEFecha(aberta) { SelectionContainer { S(q.transcricao, Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp), cor = Cor.tx) } } }
    }
}
private fun semente(s: Int, i: Int): Float { val x = kotlin.math.sin((i + 1) * 12.9898 + s * 78.233) * 43758.5453; return (x - kotlin.math.floor(x)).toFloat() }
/** Tocar, pausar, tocar na barra para pular. As barras têm uma forma só do áudio; as que já passaram ficam em rosa. */
@Composable internal fun TocaAudio(cs: Conversas, chave: String, dur: Long, abrir: suspend () -> File, modifier: Modifier = Modifier, barras: Int = 26, aoFalhar: (String) -> Unit) {
    val t = cs.tocador; val on = t.tocando == chave; val s = remember(chave) { chave.hashCode().mod(97) + 1 }; val ac = Cor.ac; val t2 = Cor.t2; val total = t.duracoes[chave] ?: dur
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.toque(if (on) "Pausar áudio" else "Ouvir áudio") { t.alternar(chave, abrir, aoFalhar) }.size(48.dp), Alignment.Center) { IcTroca(if (on) Icone.pause else Icone.play, 20.dp) }
        Spacer(Modifier.weight(1f).height(48.dp).pointerInput(chave) { detectTapGestures { p -> if (t.aberto == chave) t.irPara(chave, (p.x / size.width).coerceIn(0f, 1f)) else t.alternar(chave, abrir, aoFalhar) } }.semantics { contentDescription = "Progresso do áudio"; progressBarRangeInfo = ProgressBarRangeInfo(if (t.aberto == chave) t.parte else 0f, 0f..1f) }.drawBehind {
            val ja = if (t.aberto == chave) (t.parte * barras).toInt() else 0; val w = 3.dp.toPx(); val passo = (size.width - w) / (barras - 1); val h = 28.dp.toPx()
            for (i in 0 until barras) { val a = h * (.2f + .8f * semente(s, i) * (.45f + .55f * kotlin.math.sin(Math.PI * (i + .5) / barras).toFloat())); drawRoundRect(if (i < ja) ac else t2, Offset(i * passo, (size.height - a) / 2), Size(w, a), CornerRadius(w / 2), alpha = if (i < ja) 1f else .55f) } })
        if (total > 0) S(relogio(if (t.aberto == chave) (total * t.parte).toLong() else total), estilo = Letra.s.coluna())
    }
}

/* ---------- agentes na conversa ---------- */
@Composable private fun CartaoDoAgente(x: DeAgente) {
    val a = LocalAcoes.current; val t = a.cv.trabalhos[x.trab]; val e = t?.txt("estado").orEmpty(); val pede = t != null && e == "rodando" && pedidosDeOk(t).any { it.id !in a.cs.agentes.respondidos }
    val linha = when { pede -> "espera você"; e == "rodando" -> t?.let { etapaDoAgente(it["etapa"].obj()) }?.let(::frase) ?: "Começando"; e == "fila" -> "na fila"; e == "falhou" -> "parou por um erro"; e == "pronto" -> "pronto"; e == "parado" -> "parado"; else -> "Começando" }
    Row(Modifier.padding(top = 12.dp, bottom = 4.dp).abre("chat/agente", "id" to x.trab, canto = 24.dp, fora = 0.dp).fillMaxWidth().solta(Forma.balao).heightIn(min = 68.dp).padding(start = 14.dp, end = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        CirculoDoAgente(if (pede) "pede" else e.ifEmpty { "rodando" }); Column(Modifier.weight(1f).padding(vertical = 10.dp)) { T(x.titulo.ifEmpty { t?.txt("titulo").orEmpty() }.ifEmpty { "Agente" }, linhas = 1); TextoQueTroca(linha, cor = if (pede) Cor.ac else Cor.t2, estilo = if (pede) Letra.sForte else Letra.s) }; Ic(Icone.caretRight, 18.dp, Cor.t2)
    }
}
@Composable internal fun CirculoDoAgente(estado: String, tamanho: Dp = 40.dp) = Box(Modifier.size(tamanho).background(Cor.bu, androidx.compose.foundation.shape.CircleShape), Alignment.Center) { when (estado) { "rodando" -> Gira(tamanho / 2); "pede" -> Ic(Icone.handPalm, tamanho / 2, Cor.pl); "fila" -> Ic(Icone.clock, tamanho / 2, Cor.pl); "falhou" -> Ic(Icone.warning, tamanho / 2, Cor.pl); "pronto" -> Ic(Icone.check, tamanho / 2, Cor.pl); else -> Ic(Icone.stop, tamanho / 2, Cor.pl) } }
@Composable private fun LinhaDoSub(b: BlocoConversa.Sub) {
    val cv = LocalAcoes.current.cv; val k = "s:" + b.id; val aberto = cv.abertos[k] == true; val perdido = b.fim == 0L && System.currentTimeMillis() - b.ini > 3 * 3600_000
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().solta(Forma.balao)) {
        Row(Modifier.fillMaxWidth().toqueLinha(fora = 0.dp, canto = 24.dp, ligado = b.texto.isNotEmpty()) { cv.abertos[k] = !aberto }.heightIn(min = 68.dp).padding(start = 14.dp, end = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            CirculoDoAgente(if (perdido) "parado" else if (b.fim == 0L) "rodando" else if (b.ok) "pronto" else "falhou"); Column(Modifier.weight(1f).padding(vertical = 10.dp)) { T(b.meta.ifEmpty { "Tarefa dividida" }, linhas = if (aberto) 8 else 2); S(if (perdido) "sem retorno" else if (b.fim == 0L) "trabalhando" else if (b.ok) "pronto" + duracaoCurta(b.fim - b.ini).let { if (it.isEmpty()) "" else " em $it" } else "não deu certo") }
            if (b.texto.isNotEmpty()) Seta(aberto)
        }
        AbreEFecha(aberto) { SelectionContainer { TextoFormatado(b.texto, Modifier.padding(start = 18.dp, end = 18.dp, bottom = 16.dp)) } }
    }
}

/* ---------- pedido de OK ---------- */
private val INFINITIVO = Regex("^\\p{Lu}\\p{Ll}*(?:ar|er|ir)\\b")
/** Os verbos do pedido: "Apagar arquivos sem volta?", com Apagar e Não apagar. Sem verbo no motivo, o pedido é o comando. */
internal class Verbos(motivo: String, comando: String) {
    private val m = motivo.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.trimEnd('.', '?').orEmpty(); private val verbo = INFINITIVO.find(m)?.value
    val titulo = if (verbo != null) "$m?" else if (comando.isNotBlank()) "Posso rodar este comando?" else m.ifEmpty { "Posso continuar?" }
    val apoio = if (verbo == null && comando.isNotBlank()) m else motivo.lineSequence().dropWhile { it.isBlank() }.drop(1).joinToString("\n").trim()
    val sim = verbo ?: "Autorizar"; val nao = "Não " + (verbo?.lowercase(PT) ?: "autorizar"); val feito = if (verbo != null) "Você deixou: ${m.replaceFirstChar { it.lowercase(PT) }}" else "Você autorizou"; val negado = if (verbo != null) "Você não deixou: ${m.replaceFirstChar { it.lowercase(PT) }}" else "Você não autorizou"
}
@Composable internal fun Feito(texto: String, sim: Boolean, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().heightIn(min = 52.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Circulo(if (sim) Sinal.FEITO else Sinal.ERRO, tamanho = 24.dp); T(texto, Modifier.weight(1f)) }
/** estado: PENDENTE mostra o cartão; o resto, uma linha com visto. Responder encolhe o cartão até virar a linha. */
@Composable internal fun CartaoDePedido(estado: String, motivo: String, comando: String, modifier: Modifier = Modifier, de: String = "", ocupado: Boolean = false, erro: String = "", /** false: dentro de um cartão que já existe (o Quadro). */ solto: Boolean = true, aoDecidir: (Boolean) -> Unit) {
    val v = remember(motivo, comando) { Verbos(motivo, comando) }; val vibra = vibrador()
    AnimatedContent(estado, modifier.fillMaxWidth(), { fadeIn(tween(Tempo.T2, 180)) togetherWith fadeOut(tween(110)) using SizeTransform(false) { _, _ -> tween(280, easing = Curva.fo) } }, label = "pedido") { e ->
        if (e != BlocoConversa.PENDENTE) Feito(when (e) { BlocoConversa.APROVADO -> v.feito; BlocoConversa.NEGADO -> v.negado; else -> "Este pedido já foi encerrado" }, e == BlocoConversa.APROVADO)
        else (if (solto) Modifier.fillMaxWidth().solta().padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 18.dp) else Modifier.fillMaxWidth()).let { m -> Column(m.semantics { liveRegion = LiveRegionMode.Polite }) {
            if (de.isNotEmpty()) S(de, Modifier.padding(bottom = 2.dp), linhas = 1); T(v.titulo, estilo = Letra.t1)
            if (v.apoio.isNotEmpty()) T(v.apoio, Modifier.padding(top = 8.dp), cor = Cor.t2)
            if (comando.isNotBlank()) CaixaDeTexto(comando, Modifier.padding(top = 10.dp), 168.dp)
            if (erro.isNotEmpty()) S(erro, Modifier.padding(top = 10.dp), cor = Cor.ac)
            FlowRow(Modifier.padding(top = 16.dp).offset(x = (-2).dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(4.dp)) { Botao(v.sim, { vibra(Vibra.MEDIO); aoDecidir(true) }, tom = Tom.PRINCIPAL, ligado = !ocupado); Botao(v.nao, { vibra(Vibra.LEVE); aoDecidir(false) }, tom = Tom.TEXTO, ligado = !ocupado) }
        } }
    }
}
@Composable private fun PedidoDaRami(b: BlocoConversa.Aprovar) { val a = LocalAcoes.current; CartaoDePedido(b.estado, b.motivo, b.comando, Modifier.padding(vertical = 14.dp), ocupado = b.ocupado, erro = b.erro) { a.cs.responder(a.cv, b, it) } }

/* ---------- fim da resposta ---------- */
@Composable private fun PeDaResposta(x: Pe) {
    val a = LocalAcoes.current; val ctx = LocalContext.current; val vibra = vibrador()
    Column(Modifier.fillMaxWidth().padding(bottom = 34.dp)) {
        if (x.erro.isNotEmpty()) Recado(x.erro, if (x.repete && x.ultima) "Tentar de novo" else null, Modifier.padding(top = 12.dp)) { a.deNovo() }
        else if (x.aviso.isNotEmpty()) Recado(if (x.aviso == "Resposta interrompida.") "Você parou aqui." else x.aviso, if (x.ultima) "Refazer" else null, Modifier.padding(top = 12.dp), apagado = true) { a.deNovo() }
        if (x.temTexto) CompositionLocalProvider(LocalTinta provides Cor.t2) { Row(Modifier.padding(top = 4.dp).offset(x = (-12).dp)) {
            if (x.ultima) {
                var copiou by remember { mutableStateOf(false) }; LaunchedEffect(copiou) { if (copiou) { delay(1400); copiou = false } }
                Box(Modifier.toque("Copiar") { a.textoDe(x.turno)?.let { copiar(ctx, it); vibra(Vibra.LEVE); copiou = true } }.size(48.dp), Alignment.Center) { IcTroca(if (copiou) Icone.check else Icone.copy, 20.dp) }
                val lendo = a.cs.leitor.lendo == x.turno
                Box(Modifier.toque(if (lendo) "Parar de ouvir" else "Ouvir") { a.ouvir(x.turno) }.size(48.dp), Alignment.Center) { IcTroca(if (lendo) Icone.stopF else Icone.speakerHigh, if (lendo) 18.dp else 20.dp) }
            }
            BotaoIcone(Icone.dotsThree, "Mais opções da resposta", tamanho = 22.dp) { opcoesDaResposta(a, x.turno, ctx) }
            if (x.quem.isNotEmpty()) S(nomeDeQuem(x.quem), Modifier.align(Alignment.CenterVertically).padding(start = 2.dp).semantics { contentDescription = "Respondeu o ${nomeDeQuem(x.quem)}" }, linhas = 1)
        } } else if (!x.ultima || x.erro.isEmpty() && x.aviso.isEmpty()) Spacer(Modifier.height(4.dp))
    }
}
/** Quem respondeu, na conversa por voz com a Boca rápida. */
internal fun nomeDeQuem(q: String) = when (q) { "sonnet" -> "Sonnet"; "opus" -> "Opus"; else -> "" }
internal fun Acoes.turno(id: String) = cv.todos.lastOrNull { it.id == id }
internal fun Acoes.textoDe(id: String) = turno(id)?.let { semMarcadores(it.texto) }
internal fun Acoes.ouvir(id: String) { turno(id)?.let { cs.leitor.ler(it.id, it.texto) } }
