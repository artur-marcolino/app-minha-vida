package app.minhavida.novo.chat

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.novo.pc.*
import app.minhavida.novo.pc.Coluna
import app.minhavida.nucleo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

/* A conversa no computador (prototipo/pc/chat.js). O que ela faz é de TelaDoChat; aqui é só onde cada coisa fica. */

/** O que a vida da conversa entrega a quem a desenha. */
internal class Vista(val t: TelaViva, val cs: Conversas, val cv: ConversaAberta, val fio: EstadoDoFio, val acoes: Acoes, val temConversa: Boolean, val linha: LinhaCaixa?, val parar: (() -> Unit)?, val enviar: (String) -> Boolean, val abrir: Seletores, val mic: (() -> Unit) -> Unit, val virou: (String) -> Unit, val enviou: Long)

/** Leitura em 672 e caixa em 720, em qualquer largura. Lida na medida: puxar a divisória não refaz a tela. */
private class Margem(val w: () -> Float, val topo: Dp) : PaddingValues {
    fun lado() = maxOf(28f, (w() - 672f) / 2).dp
    override fun calculateLeftPadding(layoutDirection: LayoutDirection) = lado(); override fun calculateRightPadding(layoutDirection: LayoutDirection) = lado(); override fun calculateTopPadding() = topo; override fun calculateBottomPadding() = 176.dp
}

@Composable internal fun ConversaNoPc(v: Vista) {
    val ctx = LocalContext.current; val t = v.t; val cs = v.cs; val cv = v.cv; val fio = v.fio; val casca = t.casca; val m = casca.mesa ?: return; val col = LocalColuna.current; val noPainel = col != null && m.painel?.coluna === col; val e = rememberCoroutineScope(); val tem = v.temConversa; val topo = if (noPainel) 0.dp else 56.dp
    val larg = { if (noPainel) m.painel?.w ?: 400f else col?.w ?: t.largura.value }

    /* ---- a caixa ---- */
    val voz = cs.porVoz?.takeIf { it.c === cv }; LaunchedEffect(voz) { voz?.aoCriar = v.virou }; DisposableEffect(voz) { onDispose { if (voz != null && cs.porVoz === voz && t.casca.pilha.none { it === t }) voz.sair() } }
    fun ouvir() = v.mic { cs.conversarPorVoz(cv); if (cs.porVoz == null) casca.aviso("Espere a mensagem de antes sair.") }
    if (m.vozPedida == t.chave) LaunchedEffect(Unit) { m.vozPedida = null; ouvir() }
    val gravando = cs.gravador.gravandoEm === cv; val ditado = cv.ditado; val vai = { x: String -> v.enviar(x).also { if (it) t.escreve("") } }
    val modo = if (voz != null) modoVozPc(cv, voz) else if (gravando) modoGravadorPc(cs) else if (ditado != null) modoDitadoPc(cs, cv, ditado) { vai(cv.texto.trim()) } else null
    t.AoVoltar(modo != null) { if (voz != null) voz.sair() else if (gravando) cs.gravador.parar(true) else cv.ditado?.let { if (it.fase == Ditado.Fase.FALHOU) it.soltar() else it.cancelar() }; true }
    var teve by remember { mutableStateOf(false) }; LaunchedEffect(modo == null) { if (modo != null) teve = true else if (teve) { teve = false; if (m.uso === col || noPainel) t.focaCaixa() } }
    val anexar = { m.abreMenu(listOf(ItemDeMenu(Icone.image, "Fotos e arquivos", "Ctrl+U", acao = v.abrir.arquivos), ItemDeMenu(Icone.clipboardText, "Colar imagem", "Ctrl+V") { if (!temImagemCopiada(ctx)) casca.aviso("Não há imagem nem arquivo copiado.") else cs.mv.escopo.launch { val l = withContext(Dispatchers.IO) { imagensCopiadas(ctx) }; if (l.isEmpty()) casca.aviso(NAO_LEU_A_COPIADA) else cs.anexador.juntar(cv, l) } }) + if (cv.anexos.any { it.voz }) emptyList() else listOf(ItemDeMenu(Icone.microphone, "Gravar áudio") { v.mic { cs.gravar(cv) } }), m.botao ?: Rect(m.ponteiro, 0f)) }
    val caixa = Caixa(if (tem) "Responder" else "Fale com a Rami", v.enviar, mais = anexar, mic = { v.mic { cs.ditar(cv) } }, voz = ::ouvir, parar = v.parar, plano = planoDaCaixa(cs, cv) { balaoDoPlano(casca, cs, cv, m.botao) }, linha = v.linha,
        extra = if (cv.anexos.isEmpty()) null else ({ AnexosDaCaixa(cs, cv, true) }), pode = cv.anexos.isNotEmpty() && cv.anexos.none { it.estado == Anexo.Estado.ENVIANDO }, modo = modo)
    t.UsaCaixa(caixa); t.RecebeArquivos("Solte para anexar", if (tem && cv.titulo.isNotEmpty()) "Vai na próxima mensagem de ${cv.titulo}" else "Vai na primeira mensagem", Icone.paperclip) { l -> cs.mv.escopo.launch { cs.anexador.juntar(cv, l) }; t.focaCaixa() }

    /* ---- o que se vê ---- */
    LugarDaLeitura(fio)
    Box(Modifier.fillMaxSize().onPreviewKeyEvent { k -> if (k.type == KeyEventType.KeyDown && k.isCtrlPressed && !k.isAltPressed && k.key == Key.U) { v.abrir.arquivos(); true } else false }) {
        if (tem) CompositionLocalProvider(LocalAcoes provides v.acoes) { val aparece by animateFloatAsState(if (fio.pronto) 1f else 0f, some(if (fio.pronto && !m.porTecla) Tempo.T2 else 0), label = "aparece")
            LazyColumn(Modifier.fillMaxSize().padding(top = topo).ancora(Ancora.CENTRO).nestedScroll(fio.limite).graphicsLayer { alpha = aparece }, fio.lista, remember(larg) { Margem(larg, 22.dp) }) {
                val x = fio.montado; val ate = fio.chegada.ate; val ult = x.antes.getOrNull(x.pergunta)?.k
                items(x.antes, { it.k }, { it.javaClass }) { i -> val nasce = remember { i.k == ult && System.nanoTime() - v.enviou < 2_500_000_000 && v.enviou > 0 }; Box(if (nasce) Modifier.surge(240) else Modifier) { LinhaDaConversa(i, null) } }
                items(minOf(ate, x.ultimos.size), { x.ultimos[it].k }, { x.ultimos[it].javaClass }) { i -> val y = x.ultimos[i]; val chega = fio.chegada.de(y); val nasce = remember { chega != null && y !is Fala && y !is Passos }; Box(if (nasce) Modifier.surge(240) else Modifier) { LinhaDaConversa(y, chega) } }
                item("pedidos", "pedidos") { PedidosDosAgentes(cs, cv) }
                item(EstadoDoFio.RESTO, "resto") { Spacer(Modifier.fillMaxWidth().layout { med, k -> val p = med.measure(k.copy(minHeight = 0, maxHeight = 0)); layout(p.width, fio.resto) { } }) }
            }
            Box(Modifier.fillMaxSize().padding(top = topo + 22.dp).ancora(Ancora.CENTRO), Alignment.TopCenter) { Box(Modifier.padding(horizontal = 28.dp).widthIn(max = 672.dp).fillMaxWidth()) {
                if (!cv.carregada && fio.montado.vazio) { if (cv.erro.isNotEmpty()) Recado(cv.erro, "Tentar") { e.launch { cs.carregar(cv) } } else Demorando { Esqueleto(5, altura = 72.dp) } }
                else if (cv.id.isNotEmpty() && cv.carregada && fio.montado.vazio && !fio.pronto) T("Esta conversa está vazia.", cor = Cor.t2)
            } }
            val bg = Cor.bg; Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(if (noPainel) 140.dp else 168.dp).drawBehind { drawRect(Brush.verticalGradient(0f to bg.copy(alpha = 0f), .62f to bg, 1f to bg)) })
            if (!noPainel) Spacer(Modifier.padding(top = 56.dp).fillMaxWidth().height(18.dp).drawBehind { drawRect(Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0f)))) })
        }
        if (!noPainel) Cabeca(v, m, col)
        Saudar(!tem, m.porTecla); EspiaDoDia(!tem && !noPainel)
        CaixaDaConversa(v, m, caixa, noPainel, tem)
    }
}

/**
 * A coluna mudou de largura e o texto se refez. Quem estava no fim continua no fim; quem lia no meio continua na mesma altura do mesmo parágrafo.
 */
@Composable private fun LugarDaLeitura(fio: EstadoDoFio) { LaunchedEffect(fio) { val lista = fio.lista; var larg = 0; var k: Any? = null; var alto = 0; var fora = 0; var noFim = true
    snapshotFlow { lista.layoutInfo }.collect { i -> val f = i.visibleItemsInfo.firstOrNull() ?: return@collect; val resto = i.visibleItemsInfo.lastOrNull { it.key == EstadoDoFio.RESTO }; val livre = i.viewportEndOffset - i.afterContentPadding
        if (larg != 0 && larg != i.viewportSize.width && !fio.voando) { val d = if (noFim) (if (fio.resto == 0 && resto != null) (resto.offset - livre).toFloat() else 0f) else if (f.key == k && alto > 0 && f.size != alto) fora * (f.size.toFloat() / alto - 1) else 0f; if (abs(d) >= 1f) lista.dispatchRawDelta(d) }
        larg = i.viewportSize.width; k = f.key; alto = f.size; fora = -f.offset; noFim = resto != null && resto.offset - livre <= 90 }
} }

@Composable private fun BoxScope.Saudar(mostra: Boolean, ja: Boolean) { val mv = LocalMv.current; val eu by mv.eu.collectAsState(); val hora = minutoAgora().take(2).toIntOrNull() ?: LocalTime.now().hour; val nome = eu?.txt("name").orEmpty().substringBefore(' '); val a = remember { Animatable(if (mostra) 1f else 0f) }
    LaunchedEffect(mostra) { if (ja && mostra) a.snapTo(1f) else a.animateTo(if (mostra) 1f else 0f, some(150)) }; if (!mostra && a.value == 0f) return
    T((when (hora) { in 5..11 -> "Bom dia"; in 12..17 -> "Boa tarde"; else -> "Boa noite" }) + if (nome.isEmpty()) "." else ", $nome.", Modifier.align(Alignment.TopCenter).ancora(Ancora.CENTRO).layout { q, k -> val p = q.measure(k.copy(minWidth = 0)); layout(p.width, p.height) { p.place(0, k.maxHeight / 2 - 176.dp.roundToPx()) } }
        .graphicsLayer { alpha = a.value; translationY = if (mostra) 0f else (a.value - 1) * 18.dp.toPx() }.padding(horizontal = 24.dp).widthIn(max = 720.dp).fillMaxWidth().padding(start = 24.dp), LETRA_H1)
}

/** No meio enquanto não há conversa; ao mandar a primeira, desce até o pé em 300 ms. Escrever funciona no caminho. */
@Composable private fun BoxScope.CaixaDaConversa(v: Vista, m: MesaPc, caixa: Caixa, noPainel: Boolean, tem: Boolean) {
    val desce = remember { Animatable(if (tem) 1f else 0f) }; LaunchedEffect(tem) { if (m.calmo) desce.snapTo(if (tem) 1f else 0f) else desce.animateTo(if (tem) 1f else 0f, muda(300)) }; val fio = v.fio; val e = rememberCoroutineScope(); val casca = v.t.casca
    val lado = if (noPainel) 18.dp else 24.dp; val pe = if (noPainel) 18.dp else 24.dp
    Layout({ Box(Modifier.padding(horizontal = lado).widthIn(max = 720.dp).fillMaxWidth()) {
        val on = fio.longe && fio.pronto && !fio.voando && tem; val a by animateFloatAsState(if (on) 1f else 0f, muda(), label = "descer")
        BichinhoDoPc(casca)
        if (on || a > 0f) Box(Modifier.align(Alignment.TopEnd).offset(y = (-58).dp).graphicsLayer { alpha = a; translationY = (1 - a) * 12.dp.toPx() }.solta(Forma.pilula)) { BotaoPc(Icone.arrowDown, "Ir para o fim", tamanho = 20.dp) { e.launch { fio.irAoFim() } } }
        CaixaPc(v.t, caixa, aberta = true)
    } }, Modifier.fillMaxSize().ancora(Ancora.CENTRO)) { l, k -> val p = l[0].measure(k.copy(minWidth = 0, minHeight = 0)); layout(k.maxWidth, k.maxHeight) { val fim = k.maxHeight - p.height - pe.roundToPx(); val meio = minOf(fim, k.maxHeight / 2 - 60.dp.roundToPx()); p.place((k.maxWidth - p.width) / 2, entre(meio.toFloat(), fim.toFloat(), desce.value).roundToInt()) } }
}

/* ---------- o alto da coluna: nome à esquerda, três botões à direita ---------- */
@Composable private fun Cabeca(v: Vista, m: MesaPc, col: Coluna?) { val cs = v.cs; val cv = v.cv; val ctx = LocalContext.current; val id = cv.id; val o = rememberOrigem(); val lado = rememberOrigem()
    Row(Modifier.fillMaxWidth().height(56.dp).background(Cor.bg).padding(start = 28.dp, end = 14.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
        val titulo = cs.lista?.find { it.id == id }?.titulo ?: cv.titulo
        Box(Modifier.weight(1f)) { if (id.isNotEmpty()) { if (m.renomeando == id && m.renomeandoEm == "titulo") NomeDaConversa(m, cs, id, titulo, Modifier.offset(x = (-10).dp).widthIn(max = 420.dp))
            else Row(Modifier.offset(x = (-12).dp).origem(o).height(40.dp).toquePc("$titulo, opções da conversa", 20.dp) { m.abreMenu(m.menuDaConversa(cs, ctx, id, v.t.casca, true), o.agora() ?: Rect(m.ponteiro, 0f)) }.padding(horizontal = 12.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { T(titulo, Modifier.weight(1f, false), Letra.forte, linhas = 1); Ic(Icone.caretDown, 16.dp, Cor.t2) } } }
        CompositionLocalProvider(LocalTinta provides Cor.t2) { Row(Modifier.ancora(Ancora.DIR)) {
            BotaoPc(Icone.columns, "Outra conversa ao lado", Modifier.origem(lado)) { val abertas = m.colunas.map { it.idDaConversa }.toSet()
                m.abreMenu(listOf(ItemDeMenu(Icone.notePencil, "Conversa nova") { m.aoLado("chat/inicio") }) + cs.lista.orEmpty().filter { it.id !in abertas }.take(6).map { x -> ItemDeMenu(Icone.chatCircle, x.titulo) { m.aoLado("chat/conversa", mapOf("id" to x.id)) } }, lado.agora() ?: Rect(m.ponteiro, 0f)) }
            val p = m.painel; val pedem = p?.coluna?.area != "chat" && cs.agentes.lista.orEmpty().any { it.pedidoAberto(cs.agentes.respondidos) != null && it.conversaId != id }
            Box { BotaoPc(Icone.sidebarSimple, if (p != null) "Fechar a coluna da direita" else "Agentes ao lado", Modifier.graphicsLayer { scaleX = -1f }, tecla = "Ctrl+J", marcado = p != null) { if (p != null) m.fechaPainel() else m.telaNoPainel("chat/agentes") }
                if (pedem) { val ac = Cor.ac; val bg = Cor.bg; Spacer(Modifier.align(Alignment.TopEnd).padding(6.dp).size(10.dp).drawBehind { drawCircle(bg, 8.dp.toPx()); drawCircle(ac) }) } }
            if (m.colunas.size > 1 && col != null) BotaoPc(Icone.x, "Tirar da tela", tamanho = 20.dp) { m.fecha(col) }
        } }
    }
}

/* ---------- modelo, permissão e plano num balão só ---------- */
private val NOTAS = mapOf(Permissao.INTELIGENTE to "Só para apagar, publicar ou mexer em lançamento.", Permissao.PERGUNTAR to "Antes de qualquer coisa que mude algo.", Permissao.YOLO to "A Rami e os agentes desta conversa apagam, publicam e mudam sem perguntar. Vale até você desligar.")
internal fun balaoDoPlano(c: Casca, cs: Conversas, cv: ConversaAberta, em: Rect?) { val de = Origem(22.dp).also { it.visto = em }; c.folha("Modelo, permissão e plano", NoPc.BALAO, de, larguraPc = 432.dp) { f ->
    val e = rememberCoroutineScope(); LaunchedEffect(Unit) { launch { cs.lerStatus() }; cs.lerPref() }; fun escolhe(campo: String, v: String) { e.launch { cs.escolher("rami", campo to v)?.let { c.aviso(it) } } }
    val x = Escolhas(cs, "rami"); if (x.modelos.isEmpty()) Esqueleto(4, altura = 46.dp)
    var todos by remember { mutableStateOf(false) }; val principais = x.modelos.filter { it.sim("principal") || it["principal"] == null }.ifEmpty { x.modelos }.let { p -> if (p.any { it.id == x.modelo }) p else p + x.modelos.filter { it.id == x.modelo } }; val l = if (todos) x.modelos else principais.take(5)
    Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) { for (o in l) Row(Modifier.fillMaxWidth().toquePc(canto = 14.dp, cor = Cor.bu, papel = Role.RadioButton) { escolhe("modelo", o.id) }.semantics { selected = o.id == x.modelo }.heightIn(min = 46.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { T(x.nome(o), linhas = 1); S(o.txt("nota"), Modifier.weight(1f), linhas = 1); Box(Modifier.size(20.dp)) { if (o.id == x.modelo) Ic(Icone.check, 18.dp, Cor.ac) } } }
    if (l.size < x.modelos.size) Box(Modifier.toquePc(canto = 14.dp, cor = Cor.bu) { todos = true }.heightIn(min = 44.dp).padding(horizontal = 14.dp), Alignment.CenterStart) { S("Mais modelos", cor = Cor.tx) }
    if (x.niveis.isNotEmpty()) { T("Raciocínio", Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 8.dp), Letra.forte); if (x.niveis.size <= 4) Abas(x.niveis.map { it.txt("nome") }, x.niveis.indexOfFirst { it.id == x.nivel }.coerceAtLeast(0)) { escolhe("esforco", x.niveis[it].id) } else Niveis(x) { escolhe("esforco", it) } }
    T("Quando pedir seu OK", Modifier.padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 8.dp), Letra.forte); var quer by remember { mutableStateOf<Permissao?>(null) }; val mostra = quer ?: cv.permissao
    Abas(Permissao.entries.map { it.nome }, Permissao.entries.indexOf(mostra)) { val n = Permissao.entries[it]; if (n == Permissao.YOLO && cv.permissao != n) quer = n else { quer = null; cs.mudarPermissao(cv, n) } }
    S(NOTAS.getValue(mostra), Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp).heightIn(min = 42.dp))
    AbreEFecha(quer == Permissao.YOLO) { Row(Modifier.padding(top = 10.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp)) { Botao("Ligar YOLO", { quer = null; cs.mudarPermissao(cv, Permissao.YOLO) }, tom = Tom.TINTA, altura = 44.dp); Botao("Deixar como estava", { quer = null }, altura = 44.dp) } }
    val p = mostradorDoPlano(cs.status?.get("uso").obj(), System.currentTimeMillis()).marcas.firstOrNull()
    Column(Modifier.padding(top = 8.dp).fillMaxWidth().toquePc(canto = 14.dp, cor = Cor.bu) { f.fechar(); c.ir("chat/planos") }.padding(horizontal = 14.dp, vertical = 12.dp)) { Row { T("Plano Claude", Modifier.weight(1f)); T(p?.pct?.let { "$it%" } ?: "sem leitura", estilo = if (p?.pct != null) Letra.forte.coluna() else Letra.s) }; Progresso((p?.pct ?: 0) / 100f, Modifier.padding(top = 8.dp, bottom = 6.dp)); S(p?.renova.orEmpty().ifEmpty { "Todos os planos" }) }
} }

/* ---------- a caixa toma outra forma: gravar, ditar, conversar por voz ---------- */
/** A voz desenhada, da mais antiga à de agora. O aparelho guarda poucas medidas; a caixa larga guarda as dela. */
@Composable private fun Ondas(volume: () -> List<Float>, n: Int, viva: Boolean, nome: String, modifier: Modifier) { val h = remember { mutableStateOf(List(n) { 0f }) }; val vol = rememberUpdatedState(volume); LaunchedEffect(Unit) { snapshotFlow { vol.value() }.collect { h.value = h.value.drop(1) + (it.lastOrNull() ?: 0f) } }
    Barras({ h.value }, n, viva, modifier.semantics { contentDescription = nome }) }
/** O texto que nasce em cima da barra; cresce até 170 e depois rola. */
@Composable private fun ColumnScope.Falado(texto: String, apagadas: Int, vazio: String, alto: (Dp) -> Unit) { val t2 = Cor.t2; val d = LocalDensity.current
    Box(Modifier.weight(1f).fillMaxWidth().padding(start = 26.dp, end = 26.dp, top = 20.dp).clipToBounds(), Alignment.BottomStart) { T(remember(texto, apagadas, vazio, t2) { buildAnnotatedString { if (texto.isEmpty()) withStyle(SpanStyle(t2)) { append(vazio) } else { var i = texto.length; repeat(apagadas) { i = texto.lastIndexOf(' ', i - 1).coerceAtLeast(0) }; append(texto.take(i)); withStyle(SpanStyle(t2)) { append(texto.drop(i)) } } } }, Modifier.wrapContentHeight(Alignment.Bottom, true).onSizeChanged { alto(with(d) { it.height.toDp() }) }.semantics { liveRegion = LiveRegionMode.Polite }) } }

@Composable private fun modoGravadorPc(cs: Conversas) = ModoCaixa("gravando", 64.dp) { val g = cs.gravador
    Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { CompositionLocalProvider(LocalTinta provides Cor.t2) { BotaoPc(Icone.trash, "Apagar", tecla = "Esc") { g.parar(true) } }; PontoVivo(); T(relogio(g.tempo), Modifier.width(46.dp).clearAndSetSemantics { }, Letra.texto.coluna(), linhas = 1); Ondas({ g.volume }, 56, true, "Gravando", Modifier.weight(1f)); Box(Modifier.dica("Concluir")) { Cheio(Icone.check, "Concluir", true) { g.parar() } } }
}
@Composable internal fun modoDitadoPc(cs: Conversas, cv: ConversaAberta, d: Ditado, enviar: () -> Unit): ModoCaixa { var alto by remember(d) { mutableStateOf(26.dp) }
    return ModoCaixa("ditado", 22.dp + minOf(148.dp, maxOf(26.dp, alto)) + 60.dp) { val ouve = d.fase == Ditado.Fase.OUVINDO; val falhou = d.fase == Ditado.Fase.FALHOU
        Column(Modifier.fillMaxSize()) { Falado(cv.texto, if (ouve) 2 else 0, "Pode falar") { alto = it }
            Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                CompositionLocalProvider(LocalTinta provides Cor.t2) { BotaoPc(Icone.x, if (falhou) "Fechar e ficar com o texto" else "Cancelar o ditado", tecla = "Esc") { if (falhou) d.soltar() else d.cancelar() } }
                val aviso = when { falhou -> d.erro; ouve -> if (d.semRede) "Sem conexão. Pode falar" else ""; d.semRede -> "Sem conexão. Escrevo quando voltar"; d.enviarNoFim != null -> "Terminando para mandar"; else -> "Terminando de escrever" }
                if (aviso.isEmpty() || ouve) Ondas({ d.volume }, 44, ouve, "Ouvindo", Modifier.weight(1f)); if (aviso.isNotEmpty()) S(aviso, (if (ouve) Modifier else Modifier.weight(1f)).semantics { liveRegion = LiveRegionMode.Polite }, linhas = 2)
                if (ouve) S(relogio(d.tempo), Modifier.widthIn(min = 40.dp).clearAndSetSemantics { }, estilo = Letra.s.coluna()); if (falhou) Cheio(Icone.arrowClockwise, "Tentar de novo", false) { d.tentar() } else Box(Modifier.dica("Parar o ditado")) { Cheio(Icone.check, "Parar o ditado", false, ouve) { cs.ditar(cv) } }
                Box(Modifier.dica("Enviar")) { Cheio(Icone.arrowUp, "Enviar", true, cv.texto.isNotBlank() && d.enviarNoFim == null) { d.enviarAoTerminar(enviar) } }
            } }
    }
}
/** Os turnos entram na própria conversa; a caixa só mostra quem fala. */
@Composable internal fun modoVozPc(cv: ConversaAberta, v: ConversaPorVoz): ModoCaixa { var alto by remember(v) { mutableStateOf(26.dp) }; val F = ConversaPorVoz.Fase.entries.associateBy { it.name }
    return ModoCaixa("voz", 22.dp + minOf(148.dp, maxOf(26.dp, alto)) + 60.dp) { val fase = v.fase; val parada = fase == F["PAUSADA"] || fase == F["ERRO"]
        Column(Modifier.fillMaxSize()) { Falado(if (parada && v.motivo.isNotEmpty() || fase == F["FALANDO"]) "" else cv.texto.ifEmpty { cv.saindo?.texto.orEmpty() }, 0, if (parada) v.motivo.ifEmpty { "Pausada" } else if (fase == F["OUVINDO"]) "Pode falar" else if (fase == F["SEM_REDE"] && v.ouvindo) "Pode falar. Eu guardo e mando quando voltar." else " ") { alto = it }
            Row(Modifier.fillMaxWidth().height(60.dp).padding(start = 26.dp, end = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                T(when (fase) { ConversaPorVoz.Fase.OUVINDO -> "Ouvindo"; ConversaPorVoz.Fase.PENSANDO -> "Pensando"; ConversaPorVoz.Fase.FALANDO -> "Rami falando" + nomeDeQuem(v.quemDiz).let { if (it.isEmpty()) "" else ", $it" }; ConversaPorVoz.Fase.PAUSADA -> "Pausada"; ConversaPorVoz.Fase.SEM_REDE -> "Sem conexão"; ConversaPorVoz.Fase.ERRO -> "Não deu certo" }, Modifier.widthIn(min = 112.dp).semantics { liveRegion = LiveRegionMode.Polite }, Letra.forte, linhas = 1)
                Ondas({ v.volume }, 48, v.ouvindo, "Sua voz", Modifier.weight(1f))
                if (v.ouvindo && v.disseAlgo) Botao("Mandar", v::mandarJa, altura = 44.dp) else if (fase == ConversaPorVoz.Fase.FALANDO) Botao("Parar de falar", v::calar, altura = 44.dp) else if (parada) Botao(if (v.falhouResposta) "Repetir" else "Continuar", { if (v.falhouResposta) v.repetir() else v.continuar() }, altura = 44.dp)
                Botao("Encerrar", v::sair, altura = 44.dp)
            } }
    }
}
