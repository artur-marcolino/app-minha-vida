package app.minhavida.novo.chat

import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.dados.ConversaPorVoz.Fase
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* A conversa por voz. O motor é o da 1.7.0 (dados/ConversaPorVoz.kt); aqui é só a tela: a forma de letras, o que se diz e três botões que nunca saem do lugar. */

@Composable internal fun TelaVoz(t: TelaViva) {
    val ctx = LocalContext.current; val cs = Conversas.de(ctx); val c = t.casca; var abriu by rememberSaveable { mutableStateOf(false) }; var viva by remember { mutableStateOf<ConversaPorVoz?>(null) }
    t.UsaAlto(AltoDaTela(ponto = false))
    // o Android fechou o app e reabriu nesta tela: o microfone não liga sozinho
    LaunchedEffect(Unit) { if (abriu && cs.porVoz == null) { t.voltar(); return@LaunchedEffect }; abriu = true; val cv = cs.aberta(t.txt("id")); cs.conversarPorVoz(cv); val v = cs.porVoz; if (v == null) { c.aviso("Espere a mensagem de antes sair."); t.voltar() } else { viva = v
        v.aoCriar = { novo -> t.virar("chat/voz", "id" to novo); c.pilha.lastOrNull { it.id == "chat/inicio" }?.virar("chat/conversa", "id" to novo) } } }
    val v = viva ?: return
    // o microfone fecha quando a tela começa a sair, não quando acaba de sair
    LaunchedEffect(v) { snapshotFlow { t.fechando || t !in c.pilha }.collect { if (it) v.sair() } }; DisposableEffect(v) { onDispose { v.sair() } }
    Voz(t, cs, v)
}

private class Botao3(val icone: Ph?, val nome: String, val rosa: Boolean = false, val acao: () -> Unit)
@Composable private fun Voz(t: TelaViva, cs: Conversas, v: ConversaPorVoz) {
    val c = v.c; val fase = v.fase; val vibra = vibrador(); val forma = remember { FormaDaVoz() }
    val pedidos = c.viva?.blocos.orEmpty().filterIsInstance<BlocoConversa.Aprovar>().filter { it.estado == BlocoConversa.PENDENTE }; val agentes = c.permissao != Permissao.YOLO && c.trabalhos.values.any { x -> x.txt("estado") == "rodando" && pedidosDeOk(x).any { it.id !in cs.agentes.respondidos } }
    val pede = (pedidos.isNotEmpty() || agentes) && fase != Fase.FALANDO; val acabou = fase == Fase.PAUSADA || fase == Fase.ERRO; if (!acabou) TelaAcesa()
    val estado = when { pede -> EstadoDaForma.PEDE; fase == Fase.OUVINDO -> EstadoDaForma.OUVINDO; fase == Fase.PENSANDO -> EstadoDaForma.PENSANDO; fase == Fase.FALANDO -> EstadoDaForma.FALANDO; fase == Fase.PAUSADA -> EstadoDaForma.PAUSADA; fase == Fase.SEM_REDE -> EstadoDaForma.SEM_REDE; else -> EstadoDaForma.ERRO }
    LaunchedEffect(estado) { forma.alvo = estado; vibra(when (estado) { EstadoDaForma.PEDE -> Vibra.MEDIO; EstadoDaForma.ERRO -> Vibra.ERRO; else -> Vibra.LEVE }) }
    LaunchedEffect(estado) { if (estado == EstadoDaForma.OUVINDO) snapshotFlow { v.volume }.collect { forma.volume = it.lastOrNull() ?: 0f } else if (estado == EstadoDaForma.FALANDO) { var i = 0; while (true) { forma.volume = FALA[(i * 7 + i / 5) % FALA.size]; i++; delay(115) } } else forma.volume = 0f }
    // as frases que ela já disse nesta vez recuam; a de agora fica em tinta
    val ditas = remember { mutableStateListOf<String>() }; LaunchedEffect(v) { snapshotFlow { (v.agora == Fase.FALANDO) to v.fala }.collect { (fala, x) -> if (!fala) ditas.clear() else if (x.isNotEmpty() && ditas.lastOrNull() != x) ditas += x } }

    val titulo = when { pede -> "Preciso do seu OK"
        fase == Fase.OUVINDO -> if (v.disseAlgo) "Ouvindo" else "Pode falar"
        fase == Fase.PENSANDO -> c.execucao?.let { fazendoAgora(c.viva?.blocos.orEmpty()) } ?: "Terminando de escutar"
        fase == Fase.FALANDO -> "Falando"; fase == Fase.PAUSADA -> "Pausado"; fase == Fase.SEM_REDE -> "Sem conexão"; else -> "Não deu certo" }
    val dele = c.texto.trim().ifEmpty { c.saindo?.texto?.trim().orEmpty() }.ifEmpty { if (fase == Fase.PENSANDO || fase == Fase.SEM_REDE && !v.ouvindo) c.turnos.lastOrNull { it.dono }?.texto?.let(::semMarcadores).orEmpty() else "" }
    val apoio = when (fase) { Fase.PAUSADA -> v.motivo; Fase.ERRO -> v.motivo; Fase.SEM_REDE -> if (dele.isNotEmpty() && !v.ouvindo) "" else if (v.ouvindo) "Pode falar. Eu guardo e mando quando voltar." else "Continuo quando voltar."; else -> "" }
    val escrever = Botao3(Icone.keyboard, "Escrever") { t.voltar("foca") }; val apagar = Botao3(Icone.trash, "Apagar o que falei", acao = v::cancelar)
    val (a, b) = when {
        pede -> null to null
        fase == Fase.FALANDO -> null to Botao3(null, "Parar de falar", true, v::calar)
        fase == Fase.PENSANDO -> (if (c.execucao?.parando == false) Botao3(Icone.stop, "Parar a resposta") { cs.parar(c); v.calar() } else null) to Botao3(Icone.microphone, "Falar mais", acao = v::calar)
        v.ouvindo -> (if (v.disseAlgo) apagar else null) to if (v.disseAlgo) Botao3(null, "Mandar", acao = v::mandarJa) else Botao3(Icone.pause, "Pausar") { v.pausar() }
        fase == Fase.SEM_REDE -> null to Botao3(Icone.pause, "Pausar") { v.pausar() }
        fase == Fase.ERRO && v.falhouResposta -> null to Botao3(null, "Repetir", true, v::repetir)
        else -> (if (v.disseAlgo) apagar else null) to Botao3(null, "Continuar", true, v::continuar)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val topo = topoDaTela(); val pe = rodape(); val lado = ((maxHeight - topo - pe) * .42f).coerceIn(150.dp, 320.dp); val curta = lado < 320.dp; val altoDaForma = topo + if (curta) 58.dp else 88.dp
        val sobe by animateFloatAsState(if (pede) 1f else 0f, muda(Tempo.T4), label = "sobe"); val textoEm = altoDaForma + lado + if (curta) 6.dp else 24.dp
        // tocar na forma: cala, fala mais ou continua. Ouvindo, nada: seria fácil parar sem querer
        val toque: (() -> Unit)? = if (pede) null else when (fase) { Fase.FALANDO, Fase.PENSANDO -> v::calar; Fase.PAUSADA -> v::continuar; else -> null }; val tq = rememberUpdatedState(toque)
        DesenhoDaForma(forma, lado, Modifier.align(Alignment.TopCenter).offset(y = altoDaForma).graphicsLayer { val s = entre(1f, .42f, sobe); scaleX = s; scaleY = s; translationY = -84.dp.toPx() * sobe }.pointerInput(Unit) { detectTapGestures { tq.value?.invoke() } })
        Column(Modifier.fillMaxSize().graphicsLayer { translationY = -minOf(204.dp, textoEm - topo - 180.dp).toPx() * sobe }.padding(start = 24.dp, end = 24.dp, top = textoEm, bottom = pe + 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            TituloQueTroca(titulo)
            val rola = rememberScrollState(); LaunchedEffect(rola.maxValue, fase) { rola.scrollTo(rola.maxValue) }
            Box(Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp)) { Column(Modifier.fillMaxWidth().then(if (pede) Modifier.maisAlto(minOf(204.dp, textoEm - topo - 180.dp)) else Modifier).verticalScroll(rola), horizontalAlignment = Alignment.CenterHorizontally) {
                if (pede) { for (x in pedidos) key(x.id) { CartaoDePedido(x.estado, x.motivo, x.comando, Modifier.padding(bottom = 14.dp).surge(), ocupado = x.ocupado, erro = x.erro) { cs.responder(c, x, it) } }; PedidosDosAgentes(cs, c) }
                else {
                    val fala = Letra.h.copy(fontSize = 26.sp, lineHeight = 35.sp, letterSpacing = (-.008).em, lineBreak = LineBreak.Heading); val t2 = Cor.t2
                    if (fase == Fase.FALANDO && ditas.isNotEmpty()) T(buildAnnotatedString { ditas.forEachIndexed { i, x -> if (i < ditas.lastIndex) withStyle(SpanStyle(t2)) { append("$x ") } else append(x) } }, estilo = fala, alinhar = TextAlign.Center).also { if (v.quemDiz.isNotEmpty()) S(nomeDeQuem(v.quemDiz), Modifier.padding(top = 10.dp), linhas = 1) }
                    else if (dele.isNotEmpty()) T(dele, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, fala, if (fase == Fase.OUVINDO || fase == Fase.PAUSADA) Cor.tx else t2, alinhar = TextAlign.Center)
                    if (apoio.isNotEmpty()) T(apoio, Modifier.padding(top = if (dele.isEmpty()) 0.dp else 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, if (dele.isEmpty()) fala else Letra.texto, if (fase == Fase.ERRO) Cor.tx else t2, alinhar = TextAlign.Center)
                }
            } }
        }
        QuemOuveVoce(t, v, Modifier.align(Alignment.TopEnd).padding(top = topo + 6.dp, end = 16.dp))
        TresBotoes(a, b, escrever, { if (v.ouvindo && v.disseAlgo) v.espera else 0f }, Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = pe))
    }
}
private val FALA = floatArrayOf(.3f, .7f, .45f, 1f, .4f, .85f, .55f, .25f, .9f, .5f, .65f)
/** Com o pedido à vista o texto sobe; a coluna cresce o mesmo tanto para o cartão caber. */
private fun Modifier.maisAlto(quanto: Dp) = layout { m, k -> val p = m.measure(k.copy(maxHeight = k.maxHeight + quanto.roundToPx())); layout(p.width, k.maxHeight) { p.place(0, 0) } }
@Composable private fun TituloQueTroca(texto: String) { val d = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.roundToPx() }
    AnimatedContent(texto, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite; heading() }, { (slideInVertically(some(Tempo.T3)) { d } + fadeIn(some())) togetherWith (slideOutVertically(some(Tempo.T3)) { -d } + fadeOut(some())) using SizeTransform(false) }, Alignment.TopCenter, "fase") { S(it, Modifier.fillMaxWidth(), linhas = 1, alinhar = TextAlign.Center) } }

/** Os três ficam no lugar: o da esquerda entra e sai abrindo espaço, o do meio troca de nome. O silêncio enche o Mandar; cheio, a fala vai. */
@Composable private fun TresBotoes(a: Botao3?, b: Botao3?, c: Botao3, enche: () -> Float, modifier: Modifier) {
    var ultA by remember { mutableStateOf(a) }; if (a != null) ultA = a; var ultB by remember { mutableStateOf(b) }; if (b != null) ultB = b; val va = rememberUpdatedState(a); val vb = rememberUpdatedState(b); val vibra = vibrador()
    val mostra by animateFloatAsState(if (a != null) 1f else 0f, muda(), label = "esquerda"); val larg by animateDpAsState(if (a != null) 64.dp else 0.dp, muda(), label = "abre espaço"); val meio by animateFloatAsState(if (b != null) 1f else 0f, some(), label = "meio")
    Row(modifier.fillMaxWidth().height(56.dp)) {
        Box(Modifier.width(larg).fillMaxHeight(), Alignment.CenterStart) { ultA?.let { x -> if (a != null || mostra > .01f) Redondo(x.icone!!, x.nome, modifier = Modifier.requiredSizeIn(minWidth = 56.dp, minHeight = 56.dp).graphicsLayer { alpha = mostra; val s = .7f + .3f * mostra; scaleX = s; scaleY = s }) { vibra(Vibra.LEVE); va.value?.acao?.invoke() } } }
        Box(Modifier.weight(1f).fillMaxHeight()) { ultB?.let { x -> val rosa = x.rosa; val fundo by androidx.compose.animation.animateColorAsState(if (rosa) Cor.ac else Cor.bu, some(), label = "fundo"); val tinta by androidx.compose.animation.animateColorAsState(if (rosa) Cor.on else Cor.tx, some(), label = "tinta"); val ac = Cor.ac; val on = Cor.on
            if (b != null || meio > .01f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = meio }.toque(x.nome, ligado = b != null) { vibra(Vibra.LEVE); vb.value?.acao?.invoke() }.clip(Forma.pilula).drawBehind { drawRect(fundo) }, Alignment.Center) {
                AnimatedContent(x.icone to x.nome, Modifier.clearAndSetSemantics { }, { fadeIn(some()) togetherWith fadeOut(some(90)) using SizeTransform(false) }, Alignment.Center, "nome") { (i, n) -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { if (i != null) Ic(i, 20.dp, tinta); T(n, estilo = Letra.botao, cor = tinta, linhas = 1) } }
                // a parte cheia é outra cópia do botão, em rosa, cortada no ponto
                Box(Modifier.matchParentSize().clearAndSetSemantics { }.drawWithContent { val f = enche(); if (f > 0f) clipRect(right = size.width * f) { drawRect(ac); this@drawWithContent.drawContent() } }, Alignment.Center) { T(x.nome, estilo = Letra.botao, cor = on, linhas = 1) }
            } } }
        Spacer(Modifier.width(8.dp)); Redondo(c.icone!!, c.nome) { c.acao() }
    }
}

/* ---------- quem transforma a fala em texto ---------- */
@Composable private fun QuemOuveVoce(t: TelaViva, v: ConversaPorVoz, modifier: Modifier) { val q = v.usando; val c = t.casca
    Row(modifier.toque("Quem ouve: ${q.nome}") { val parou = v.fase == Fase.FALANDO || v.ouvindo && !v.disseAlgo; if (parou) v.pausar(); folhaDeQuemOuve(c, v) { if (parou && !t.fechando) v.continuar() } }.solta(Forma.pilula).height(48.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { IcTroca(if (q == QuemOuve.CELULAR) Icone.deviceMobile else Icone.desktop, 20.dp); S(q.nome, cor = Cor.tx); Ic(Icone.caretDown, 16.dp) }
}
private fun folhaDeQuemOuve(c: Casca, v: ConversaPorVoz, aoFechar: () -> Unit) { c.folha("Quem ouve você", aoFechar = aoFechar) { f -> val vibra = vibrador(); val p = v.portugues; val pronto = p == PortuguesLocal.PRONTO; val balanca = remember { androidx.compose.animation.core.Animatable(0f) }; val e = rememberCoroutineScope()
    LaunchedEffect(p) { if (p == PortuguesLocal.PRONTO && v.quem == QuemOuve.CELULAR) vibra(Vibra.PRONTO) }
    T("Quem ouve você", Modifier.padding(bottom = 6.dp), Letra.t1); val usa = v.usando
    for (q in QuemOuve.entries) { val cel = q == QuemOuve.CELULAR
        Row(Modifier.fillMaxWidth().escolha(usa == q) { if (cel && !pronto && p != PortuguesLocal.VENDO) { vibra(Vibra.ERRO); e.launch { for (x in listOf(-6f, 5f, -3f, 0f)) balanca.animateTo(x, some(65)) } } else { vibra(Vibra.LEVE); v.escolher(q); f.fechar() } }.heightIn(min = 72.dp).padding(vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Ic(if (cel) Icone.deviceMobile else Icone.desktop, 24.dp); Column(Modifier.weight(1f)) { T(q.nome); S(if (cel) "mais rápido, e a voz não sai daqui" else "entende melhor, precisa de internet") }; Marca(usa == q) }
        val falta = if (!cel) "" else when { v.celularFalhou.isNotEmpty() -> v.celularFalhou + " O notebook está ouvindo."; p == PortuguesLocal.BAIXAR -> "Falta baixar o português."; p == PortuguesLocal.BAIXANDO -> "Baixando o português. O notebook ouve até lá."; p == PortuguesLocal.NAO_TEM -> "Este celular não entende português sozinho."; else -> "" }
        if (falta.isNotEmpty()) Recado(falta, if (v.celularFalhou.isNotEmpty()) "Tentar" else if (p == PortuguesLocal.BAIXAR) "Baixar" else null, Modifier.padding(bottom = 8.dp).graphicsLayer { translationX = balanca.value * density }) { if (v.celularFalhou.isNotEmpty()) { v.escolher(QuemOuve.CELULAR); f.fechar() } else v.baixarPortugues() }
    }
} }
