package app.minhavida.novo.chat

import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.avisos.Avisos
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.pc.NAO_LEU_A_COPIADA
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalTime

/** Vazio e com mensagens são a mesma tela: a primeira mensagem não troca de lugar, só faz a conversa nascer. */
internal val CHAT: @Composable (TelaViva) -> Unit = { t -> TelaDoChat(t) }
/** No computador a vida da conversa é a mesma; o desenho está em TelaDoChatPc.kt. */
internal val CHAT_PC: @Composable (TelaViva) -> Unit = { t -> TelaDoChat(t, true) }

@Composable private fun TelaDoChat(t: TelaViva, pc: Boolean = false) {
    val ctx = LocalContext.current; val cs = remember { Conversas.de(ctx) }; val mv = LocalMv.current; val casca = t.casca; val id = t.txt("id"); val cv = remember(id) { cs.aberta(id) }
    val e = rememberCoroutineScope(); val vibra = vibrador(); val foco = LocalFocusManager.current; val vida = LocalLifecycleOwner.current.lifecycle; val dens = LocalDensity.current; val calmo = LocalCalmo.current
    // estratégia clássica: a janela de linhas vizinhas do Compose 1.13, num salto (abrir no fim, descer de longe), monta a conversa inteira num quadro só
    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class) val lista = rememberLazyListState(prefetchStrategy = remember { androidx.compose.foundation.lazy.LazyListPrefetchStrategy() }); val fio = remember { EstadoDoFio(lista, dens.density).also { it.pronto = id.isEmpty(); it.chegada.direto = calmo } }
    val campo = t.escrito; val caiu by remember { mv.sincronia.situacao.filter { it != Situacao.ENVIANDO }.map { it == Situacao.SEM_REDE } }.collectAsState(mv.sincronia.situacao.value == Situacao.SEM_REDE); val semRede = caiu || fio.esperaRede || cv.execucao?.reconectando == true

    /* ---- a vida da conversa ---- */
    LaunchedEffect(cs) { cs.semRetomar(); if (cs.noMeio != "depois") cs.mudarNoMeio("depois"); vida.repeatOnLifecycle(Lifecycle.State.STARTED) { launch { while (true) { cs.lerStatus(); delay(120_000) } }; launch { cs.porta.ler() }; cs.lerPref() } }
    DisposableEffect(cv) { cs.aVista += cv; onDispose { cs.sairDaTela(cv) } }
    LaunchedEffect(cv) { launch { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { cs.vigiar(cv) } }; fio.seguir(cv) }
    if (t.naFrente) LaunchedEffect(cv) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { if (id.isNotEmpty()) { mv.naTela = "conversa:$id"; Avisos.limpar(ctx, id); cs.lembrarAberta(id) } else cs.lembrarAberta(null); try { awaitCancellation() } finally { mv.naTela = "" } } }
    LaunchedEffect(fio) { fio.chegada.andar() }
    LaunchedEffect(fio) { launch { fio.assentar() }; launch { fio.acompanhar(calmo) }; snapshotFlow { lista.layoutInfo }.collect(fio::mediu) }
    LaunchedEffect(fio) { snapshotFlow { fio.chegada.terminou }.collect { if (it > 0) vibra(Vibra.LEVE) } }
    if (!fio.pronto) LaunchedEffect(fio) { snapshotFlow { fio.montado.vazio }.collect { if (!it && !fio.pronto) { withFrameNanos { }; fio.abrirNoFim(); fio.pronto = true } } }
    LaunchedEffect(cv.recado) { cv.recado?.let { r -> cv.recado = null; if (pc && r.texto.startsWith("YOLO ligado")) casca.aviso("YOLO ligado nesta conversa", desfazer = { cs.mudarPermissao(cv, Permissao.INTELIGENTE) }) else if (r.texto != "Mensagem tirada da fila.") casca.aviso(r.texto) } }

    /* ---- o rascunho: a caixa e a conversa contam a mesma coisa ---- */
    var mudo by remember { mutableStateOf(false) }
    // na conversa por voz o rascunho é da fala dele: a caixa só volta a mandar nele quando ela acaba
    fun naVoz() = cs.porVoz?.c === cv
    LaunchedEffect(cv) {
        if (cv.texto != campo.text.toString()) { if (campo.text.isEmpty()) campo.edit { replace(0, length, cv.texto) } else cv.escrever(campo.text.toString()) }
        val elo = Elo(campo.text.toString())
        launch { snapshotFlow { campo.text.toString() to campo.selection.end }.collect { (x, s) -> elo.daCaixa(x); if (!mudo && cv.ditado == null && !naVoz()) cv.escrever(x, s) } }
        snapshotFlow { if (mudo || naVoz() || fio.local != null && !fio.esperaRede) null else cv.texto }.collect { x -> if (x != null && elo.muda(x, campo.text.toString())) campo.edit { replace(0, length, x); placeCursorBeforeCharAt(cv.cursor.coerceIn(0, x.length)) } }
    }

    /* ---- mandar ---- */
    // entrou pela caixa: cada fala vai para o assunto dela. Conversa aberta pela lista, ou "Nova conversa", é só ela mesma
    val pelaCaixa = cs.porta.ligada && cs.una && (if (id.isEmpty()) t.txt("nova").isEmpty() else t.txt("caixa").isNotEmpty())
    val guardado = remember(cv) { "novo.guardada.${cv.guarda}" }
    val caixaAgora by rememberUpdatedState(pelaCaixa)
    // a conversa que nasceu aqui continua na mesma tela; mudar de um assunto para outro é outra tela, com a rolagem e o histórico dela
    fun virou(novo: String) { val p = arrayOf("id" to novo, "caixa" to if (caixaAgora) "1" else null); if (id.isEmpty()) t.virar("chat/conversa", *p) else if (novo != id) casca.trocar("chat/conversa", *p); cs.lembrarAberta(novo) }
    fun voltouComErro(c: ConversaAberta, texto: String, erro: Exception?) {
        if (erro == null) { fio.esperaRede = false; mv.prefs.edit().remove(guardado).apply(); if (fio.local != null && c.id.isEmpty()) fio.local = null; cs.porta.duvidas.lastOrNull()?.let { if (caixaAgora && it.texto == texto.trim()) folhaDoAssunto(casca, cs, it, ::virou) }; return }
        if (erro is SemRede && c.anexos.isEmpty() && texto.isNotBlank()) { c.recado = null; fio.local = Turno("u-guardada", "dono", texto = texto, em = System.currentTimeMillis()); fio.esperaRede = true; if (c.texto == texto) c.escrever(""); mv.prefs.edit().putString(guardado, texto).apply() }
        else { fio.local = null; fio.esperaRede = false; if (c.texto.isEmpty()) c.escrever(texto) }
    }
    fun mandar(texto: String, repetir: String? = null) {
        if (id.isEmpty()) { fio.esperaRede = false; fio.local = Turno("u-local", "dono", texto = texto, em = System.currentTimeMillis()) }
        val f = { cs.enviar(cv, repetir, pelaPorta = caixaAgora, depois = { c, erro -> voltouComErro(c, repetir ?: texto, erro) }, aoCriar = ::virou) }
        if (cs.status == null) e.launch { mudo = true; try { cs.lerStatus(); if (repetir == null) cv.escrever(texto); f() } finally { mudo = false } } else f() // a caixa já se esvaziou: o texto volta ao rascunho só para sair
    }
    fun subir(voo: Voo?) { val antes = fio.montado.antes.getOrNull(fio.montado.pergunta)?.k; e.launch { val k = withTimeoutOrNull(4000) { snapshotFlow { fio.montado.antes.getOrNull(fio.montado.pergunta)?.k }.first { it != null && it != antes } }; if (k != null) fio.mandou(voo, k) else fio.voo = null } }
    var enviou by remember { mutableLongStateOf(0) }
    val enviar: (String) -> Boolean = { texto ->
        if (cv.enviando || fio.local != null) { if (fio.esperaRede) casca.aviso("A mensagem de antes ainda espera a rede."); false }
        else if (cv.anexos.any { it.estado == Anexo.Estado.ENVIANDO }) { casca.aviso("Espere os anexos subirem."); false }
        else {
            cv.escrever(texto); val naFila = cv.execucao != null || cv.fila.isNotEmpty(); val de = t.lugarDoCampo()
            if (!naFila) { if (pc) enviou = System.nanoTime(); val v = if (!pc && texto.isNotEmpty() && de != null && !calmo && cv.anexos.isEmpty() && texto.length < 400) Voo(texto, de).also { fio.voo = it } else null; if (!pc) foco.clearFocus(); subir(v) } else if (!pc) foco.clearFocus()
            mandar(texto); casca.semBichinho(); true
        }
    }
    val deNovo = { cv.turnos.lastOrNull { it.dono }?.let { x -> mandar(x.texto, repetir = x.texto); subir(null) }; Unit }
    // guardada: tenta quando a rede volta e, por garantia, de tempos em tempos
    LaunchedEffect(cv) { mv.prefs.getString(guardado, null)?.let { if (fio.local == null) { fio.local = Turno("u-guardada", "dono", texto = it, em = System.currentTimeMillis()); fio.esperaRede = true; if (id.isEmpty()) fio.pronto = true } } }
    // sem rede com o chat à vista: não espera a próxima sincronia para descobrir que ela voltou
    if (t.naFrente && caiu) LaunchedEffect(Unit) { var n = 0; while (true) { delay(esperaDe(++n)); mv.sincronizarLogo(0) } }
    if (fio.esperaRede) LaunchedEffect(cv, caiu) {
        var n = 0
        while (fio.esperaRede) {
            delay(if (n == 0 && !caiu) 300 else esperaDe(n + 1)); n++; val texto = fio.local?.texto ?: break; if (cv.enviando) continue
            mudo = true; val rascunho = cv.texto; val foi = kotlinx.coroutines.CompletableDeferred<Unit>()
            try {
                if (cv.incerto != null) { cv.escrever(texto); cs.conferir(cv); if (cv.incerto != null) continue; if (cv.texto.isEmpty()) { fio.local = null; voltouComErro(cv, texto, null); continue } }
                cv.escrever(texto); fio.esperaRede = false; fio.local = fio.local?.let { Turno("u-local", "dono", texto = it.texto, em = System.currentTimeMillis()) }
                cs.enviar(cv, pelaPorta = caixaAgora, depois = { c, erro -> voltouComErro(c, texto, erro); foi.complete(Unit) }, aoCriar = ::virou)
            } finally { cv.escrever(rascunho); mudo = false }
            foi.await() // a falha pode voltar antes do quadro seguinte: a tela não vê a mudança, ninguém recomeça este laço, e sem esperar aqui ele teria acabado com a mensagem presa
        }
    }

    // veio da busca ou dos agentes já com a pergunta
    val pede = t.txt("pede"); if (pede.isNotEmpty()) LaunchedEffect(Unit) { t.virar("chat/inicio"); if (!cv.enviando && fio.local == null) { mandar(pede, repetir = pede); subir(null) } }
    t.AoReceber { r -> if (r == "foca") e.launch { delay(260); t.focaCaixa() } }

    /* ---- a caixa única ---- */
    // no computador, mudar de assunto é uma tela nova, e a janela de escolher leva o teclado ao sair: sem isto a fala seguinte não entra em lugar nenhum
    val livre = casca.folhas.isEmpty(); if (pc && pelaCaixa) LaunchedEffect(livre) { if (livre) repeat(60) { if (t.lugarDoCampo() != null) { t.focaCaixa(); return@LaunchedEffect }; withFrameNanos { } } }
    if (pelaCaixa) LaunchedEffect(cv) { val o = Olhadas(); snapshotFlow { cv.texto }.collectLatest { x -> if (x.isBlank()) o.deve("") else { delay(400); if (o.deve(x)) cs.porta.olhar(x.trim()) } } }
    val duvida = if (pelaCaixa) cs.porta.duvidas.lastOrNull() else null; val levada = if (pelaCaixa) cs.porta.levadas[id] else null
    if (levada?.espera == true) LaunchedEffect(levada.fala, cv.execucao == null) { while (true) { delay(1500); val n = cs.porta.conferir(levada) ?: continue; if (!n.espera) { n.conversa?.let { virou(it.id) }; break } } }

    /* ---- a caixa ---- */
    val mic = microfone(casca); val abrir = seletores(cs, cv)
    val acoes = remember(cv) { Acoes(cs, cv, t, fio, deNovo) { x -> cv.escrever(x); e.launch { delay(240); t.focaCaixa() } } }
    val pedido = if (id.isEmpty() && fio.local == null) cs.agentes.lista.orEmpty().firstNotNullOfOrNull { a -> a.pedidoAberto(cs.agentes.respondidos)?.let { a to it } } else null
    val ditado = cv.ditado; val gravando = cs.gravador.gravandoEm === cv; val temConversa = id.isNotEmpty() || fio.local != null
    val linha = when {
        cv.fila.isNotEmpty() -> cv.fila.first().let { x -> val so = semMarcadores(x.texto); LinhaCaixa("Depois: " + so.ifEmpty { "anexos" } + if (cv.fila.size > 1) " e mais ${cv.fila.size - 1}" else "", if (x.saindo || so.isEmpty() || arquivosDo(x.texto).isNotEmpty() || cv.execucao == null) null else "Mandar já", fechar = { cs.tirarDaFila(cv, x) }) { cs.mandarJa(cv, x) } }
        semRede -> LinhaCaixa("Sem conexão", "Tentar") { mv.sincronizarLogo(0); e.launch { cs.conferir(cv) } }
        duvida != null -> LinhaCaixa(linhaDaPorta(duvida)!!, "Escolher", cor = true) { folhaDoAssunto(casca, cs, duvida, ::virou) }
        levada != null && linhaDaPorta(levada) != null -> LinhaCaixa(linhaDaPorta(levada)!!, "Trocar") { folhaDoAssunto(casca, cs, levada, ::virou) }
        pedido != null -> LinhaCaixa(Verbos(pedido.second.motivo, pedido.second.comando).titulo, "Ver", cor = true) { if (pc && pedido.first.conversaId.isNotEmpty()) casca.trocar("chat/conversa", "id" to pedido.first.conversaId) else folhaDoPedido(casca, cs, pedido.first, pedido.second) }
        else -> null
    }
    // valor, e não função passada com ::, que ficaria presa à conversa vazia depois que esta nasce
    val colar: (List<android.net.Uri>) -> Unit = { l -> if (l.isEmpty()) casca.aviso(NAO_LEU_A_COPIADA) else { mv.escopo.launch { cs.anexador.juntar(cv, l) } } }
    val parar = if (cv.execucao != null && cv.execucao?.parando != true) ({ cs.parar(cv) }) else null
    if (pc) return ConversaNoPc(Vista(t, cs, cv, fio, acoes, temConversa, linha, parar, enviar, abrir, mic, ::virou, enviou))
    t.UsaCaixa(Caixa(if (temConversa) "Responder" else "Fale com a Rami", enviar, mais = { folhaDeAnexar(casca, cv, abrir, if (temImagemCopiada(ctx)) ({ colar(imagensCopiadas(ctx)) }) else null) { mic { cs.gravar(cv) } } }, cola = colar, mic = { mic { cs.ditar(cv) } }, voz = if (NO_COMPUTADOR) null else ({ mic { t.ir("chat/voz", "id" to id) } }), parar = parar,
        plano = planoDaCaixa(cs, cv) { folhaDoPlano(casca, cs, cv) }, linha = linha, extra = if (cv.anexos.isEmpty()) null else ({ AnexosDaCaixa(cs, cv) }), pode = cv.anexos.isNotEmpty() && cv.anexos.none { it.estado == Anexo.Estado.ENVIANDO },
        modo = if (gravando) modoGravador(cs) else if (ditado != null) modoDitado(cs, cv, ditado) { if (enviar(cv.texto.trim())) campo.clearText() } else null))
    if (temConversa) t.UsaAlto(BotaoAlto(Icone.notePencil, "Conversa nova") { casca.trocar("chat/inicio") }) else t.UsaAlto(AltoDaTela(ponto = pedido == null))
    fio.voo?.let { v -> DisposableEffect(v) { casca.porCima = { VooDaMensagem(v) }; onDispose { casca.porCima = null } } }

    /* ---- o que se vê ---- */
    val topo = topoDaTela(); val pe = rodape(); val alvo = alvoDoTeclado(); val pePx = with(dens) { pe.toPx() }
    LaunchedEffect(alvo > 0) { fio.teclado(if (alvo > 0) max(0f, alvo - pePx + 8 * dens.density).toInt() else 0, 0f) }
    Box(Modifier.fillMaxSize()) {
        Saudacao(!temConversa, topo, alvo > 0)
        if (temConversa) CompositionLocalProvider(LocalAcoes provides acoes) {
            val aparece by animateFloatAsState(if (fio.pronto) 1f else 0f, some(if (fio.pronto) Tempo.T2 else 0), label = "aparece")
            LazyColumn(Modifier.fillMaxSize().nestedScroll(fio.limite).graphicsLayer { alpha = aparece }, lista, PaddingValues(start = 24.dp, end = 24.dp, top = topo + 62.dp, bottom = pe + 84.dp + with(dens) { fio.teclado.toDp() })) {
                val m = fio.montado; val ate = fio.chegada.ate
                items(m.antes, { it.k }, { it.javaClass }) { LinhaDaConversa(it, null) }
                items(minOf(ate, m.ultimos.size), { m.ultimos[it].k }, { m.ultimos[it].javaClass }) { i -> val x = m.ultimos[i]; val chega = fio.chegada.de(x); val nasce = remember { chega != null && x !is Fala && x !is Passos }; Box(if (nasce) Modifier.surge(240) else Modifier) { LinhaDaConversa(x, chega) } }
                item("pedidos", "pedidos") { PedidosDosAgentes(cs, cv) }
                item(EstadoDoFio.RESTO, "resto") { Spacer(Modifier.fillMaxWidth().layout { med, k -> val p = med.measure(k.copy(minHeight = 0, maxHeight = 0)); layout(p.width, fio.resto) { } }) }
            }
            if (!cv.carregada && fio.montado.vazio) { if (cv.erro.isNotEmpty()) Recado(cv.erro, "Tentar", Modifier.padding(start = 24.dp, end = 24.dp, top = topo + 82.dp)) { e.launch { cs.carregar(cv) } } else Demorando { Esqueleto(5, Modifier.padding(start = 24.dp, end = 24.dp, top = topo + 82.dp), 72.dp) } }
            else if (id.isNotEmpty() && cv.carregada && fio.montado.vazio && fio.pronto.not()) T("Esta conversa está vazia.", Modifier.padding(start = 24.dp, end = 24.dp, top = topo + 82.dp), cor = Cor.t2)
            BotaoDeDescer(fio, casca, pe) { e.launch { fio.irAoFim() } }
        }
    }
}
/** A caixa e o rascunho copiam um do outro. O rascunho que só repete o que saiu da caixa não volta para ela: se ele digitou mais uma letra nesse meio-tempo, a volta a apagaria. */
internal class Elo(private var visto: String) { fun daCaixa(x: String) { visto = x }; fun muda(rascunho: String, naCaixa: String) = rascunho != visto && rascunho != naCaixa }
private fun max(a: Float, b: Float) = if (a > b) a else b
/** Só aparece se a espera passar de um piscar de olhos. */
@Composable internal fun Demorando(conteudo: @Composable () -> Unit) { var on by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { delay(250); on = true }; if (on) Box(Modifier.surge()) { conteudo() } }

private var jaEspiou = false
@Composable private fun BoxScope.Saudacao(mostra: Boolean, topo: Dp, teclado: Boolean) {
    val mv = LocalMv.current; val eu by mv.eu.collectAsState(); val hora = minutoAgora().take(2).toIntOrNull() ?: LocalTime.now().hour; val sobe by animateDpAsState(if (teclado) (-132).dp else 0.dp, muda(Tempo.T4), label = "saudação")
    val nome = eu?.txt("name").orEmpty().substringBefore(' ')
    AnimatedVisibility(mostra, enter = fadeIn(some()), exit = slideOutVertically(some()) { -it / 3 } + fadeOut(some())) {
        T((when (hora) { in 5..11 -> "Bom dia"; in 12..17 -> "Boa tarde"; else -> "Boa noite" }) + if (nome.isEmpty()) "." else ", $nome.", Modifier.padding(start = 24.dp, end = 24.dp, top = topo + 306.dp).graphicsLayer { translationY = sobe.toPx() }, Letra.h)
    }
    EspiaDoDia(mostra)
}
/** Na primeira abertura, o bichinho lembra do próximo compromisso. Uma vez por processo. */
@Composable internal fun EspiaDoDia(mostra: Boolean) { val c = LocalCasca.current; val evs = eventos(); val hoje = hojeAgora()
    if (mostra) LaunchedEffect(evs) { if (jaEspiou || evs.isEmpty()) return@LaunchedEffect; delay(600); val agora = horaAgora(); val x = evs.filter { it.dia == hoje.toString() && it.hora > agora }.minByOrNull { it.hora } ?: return@LaunchedEffect; jaEspiou = true; val h = x.hora.removePrefix("0").replace(":00", "h").replace(':', 'h'); c.espia(Humor.NEUTRA, x.titulo.trim().replaceFirstChar { it.lowercase(PT) }.let { n -> if (n.length <= 12) "$n às $h, hein?" else "você tem algo às $h" }) }
}
@Composable private fun BoxScope.BotaoDeDescer(fio: EstadoDoFio, c: Casca, pe: Dp, ir: () -> Unit) {
    val on = fio.longe && fio.pronto && !fio.voando; val a by animateFloatAsState(if (on) 1f else 0f, some(), label = "descer"); if (!on && a == 0f) return
    val desce by animateFloatAsState(if (c.barraCaixa) 0f else 1f, muda(), label = "acompanha"); val d = LocalDensity.current.density
    Redondo(Icone.arrowDown, "Ir para o fim", 48.dp, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = pe + 12.dp).graphicsLayer { alpha = a; translationY = (1 - a) * 10 * density - fio.teclado - (c.caixaPx) * (1 - desce) + 4 * d * desce; val s = .9f + .1f * a; scaleX = s; scaleY = s }) { ir() }
}
/** O que os agentes desta conversa pedem, no fim dela: o cartão do agente pode estar longe, lá em cima. */
@Composable internal fun PedidosDosAgentes(cs: Conversas, cv: ConversaAberta) {
    if (cv.permissao == Permissao.YOLO) return
    Column { for (t in cv.trabalhos.values) if (t.txt("estado") == "rodando") for (p in pedidosDeOk(t).take(1)) key(p.id) { val sim = cs.agentes.respondidos.contains(p.id); if (!sim) CartaoDePedido(BlocoConversa.PENDENTE, p.motivo, p.comando, Modifier.padding(bottom = 18.dp), de = t.txt("titulo"), ocupado = cs.agentes.respondendo) { cs.responderAgente(cv, t.id, t.txt("run"), p.id, it) } } }
}
