package app.minhavida

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import app.minhavida.ui.telas.ColunaDeAgentes
import app.minhavida.ui.telas.GuardaEstudos

val AREAS_PC = listOf(Area.HOJE, Area.RAMI, Area.AGENDA, Area.TAREFAS, Area.NOTAS, Area.FINANCAS, Area.HABITOS, Area.ESTUDOS, Area.ZZZ)
/** O que o botão Novo faz em cada área. */
fun novoAqui(nav: Navegador) = when (nav.atual.area) {
    Area.RAMI -> nav.ir(Area.RAMI, "nova"); Area.AGENDA -> nav.ir(Area.AGENDA, "novo"); Area.NOTAS -> nav.ir(Area.NOTAS, "novo"); Area.FINANCAS -> nav.ir(Area.FINANCAS, "novo")
    Area.HABITOS -> nav.ir(Area.HABITOS, "novo"); Area.ESTUDOS -> nav.ir(Area.ESTUDOS, "novo"); else -> nav.ir(Area.TAREFAS, "nova")
}

/** Área de trabalho: ícones à esquerda, janelas no meio, a conversa em uso fixa à direita e a barra de tarefas embaixo (docs/redesign/telas/Pc*.html). Na área da Rami, uma ou várias conversas lado a lado (Mesa.kt). */
@Composable fun CascaPc(nav: Navegador) {
    val mv = LocalMv.current; val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { GuardaEstudos.de(mv, ctx) }
    val cs = remember { Conversas.de(ctx) }; LaunchedEffect(cs) { cs.vigiarLista() } // a barra diz quem trabalha, em qualquer área
    val mesa = remember { Mesa(cs, nav, mv) }; DisposableEffect(mesa) { onDispose { mesa.desligar() } }
    LaunchedEffect(mesa) { snapshotFlow { mesa.guardada() }.collect(mesa::guardar) }
    val naRami = nav.atual.area == Area.RAMI; val dentro = naRami && mesa.emUso.nav.pilha.size > 1
    androidx.activity.compose.BackHandler(dentro || nav.pilha.size > 1) { if (dentro) mesa.emUso.nav.voltar() else nav.voltar() }
    var painel by remember { mutableStateOf(mv.prefs.getBoolean("pc.painel", true)) }
    CompositionLocalProvider(LocalNav provides nav) {
        BoxWithConstraints(Modifier.fillMaxSize().pontilhado()) {
            val cabe = maxWidth >= 1120.dp; val arrumacao = if (naRami) arrumar(maxWidth.value - ICONES, mesa.vagas.size) else null
            val aoLado = when { maxWidth >= 3000.dp -> 640.dp; maxWidth >= 2200.dp -> 560.dp; maxWidth >= 1700.dp -> 460.dp; else -> 380.dp }
            val aVista = if (arrumacao != null) mesa.aVista(arrumacao.conversas) else if (cabe && painel) listOf(mesa.emUso) else emptyList()
            // os agentes já estão ao lado: a página deles repetiria a coluna
            LaunchedEffect(arrumacao?.agentes, mesa.emUso.nav.atual) { if (arrumacao?.agentes == true) for (v in mesa.vagas) if (v.arg == "agentes") v.nav.voltar() }
            Column {
                Box(Modifier.weight(1f)) {
                    Row {
                        Icones(nav)
                        if (!naRami) Box(Modifier.weight(1f).fillMaxHeight()) { Conteudo(nav) }
                        // sempre a mesma peça, no painel ou na tela toda: mudar de área ou de tamanho não recomeça a conversa
                        ConversasNaTela(cs, mesa, aVista, arrumacao, if (naRami) Modifier.weight(1f) else Modifier.width(if (aVista.isEmpty()) 0.dp else aoLado))
                        if (arrumacao?.agentes == true) CompositionLocalProvider(LocalNav provides mesa.emUso.nav) { Box(Modifier.padding(vertical = 16.dp)) { ColunaDeAgentes(cs, mesa.emUso.arg.takeIf { it.startsWith("agente:") }?.substringAfter(':')) } }
                    }
                    FaixaAviso(Modifier.align(Alignment.BottomCenter).padding(start = ICONES.dp, end = if (naRami || aVista.isEmpty()) 0.dp else aoLado))
                }
                BarraTarefas(cs, mesa, nav, cabe && !naRami, painel) { painel = !painel; mv.prefs.edit().putBoolean("pc.painel", painel).apply() }
            }
        }
        CaixasPc()
    }
}
private const val ICONES = 92f

/** As conversas à vista. arrumacao = null no painel ao lado de outra área, onde aparece só a que está em uso. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable private fun ConversasNaTela(cs: Conversas, mesa: Mesa, aVista: List<Vaga>, arrumacao: Arrumacao?, modifier: Modifier) {
    val quadro = arrumacao != null && (arrumacao.agentes || aVista.size > 1); val cheia = rememberUpdatedState(arrumacao != null); val agentes = rememberUpdatedState(arrumacao?.agentes == true)
    BoxWithConstraints(modifier.fillMaxHeight()) {
        val espaco = maxWidth.value - if (!quadro) 0f else VAO_CONVERSAS * aVista.size + if (arrumacao?.agentes == true) 0f else VAO_CONVERSAS - 5f
        val l = if (aVista.isEmpty()) emptyList() else larguras(espaco, aVista.map { it.peso })
        val medidas = rememberUpdatedState(l); val vizinhas = rememberUpdatedState(aVista)
        Column(if (arrumacao == null) Modifier.background(Color.Black).padding(start = 4.dp).pontilhado() else Modifier) {
            if (aVista.isNotEmpty() && aVista.size < mesa.vagas.size) AbasDasConversas(cs, mesa, aVista)
            Row(Modifier.weight(1f).then(if (quadro) Modifier.padding(vertical = 16.dp) else Modifier)) {
                aVista.forEachIndexed { i, v -> key(v) {
                    if (quadro) Divisa(i > 0, { dx -> val n = puxar(medidas.value, i - 1, dx); val s = n.sum(); vizinhas.value.forEachIndexed { k, x -> x.peso = n[k] / s * n.size } }) { for (x in mesa.vagas) x.peso = 1f }
                    val lugar = remember { LugarDaConversa(if (v.n == 0) "" else "@${v.n}", { mesa.emUso === v }, { cheia.value && mesa.emUso === v }, { v.chamada }, v::livre, { agentes.value }, { if (mesa.vagas.size > 1) ({ mesa.fechar(v) }) else null }, mesa::abrirAoLado) }
                    Box((if (quadro) Modifier.width(l[i].dp).fillMaxHeight().padding(end = 5.dp, bottom = 5.dp).sombraDura().background(Cor.janela).relevo().padding(2.dp).pontilhado() else Modifier.fillMaxSize())
                        .onGloballyPositioned { v.meio.floatValue = it.boundsInWindow().center.x }
                        .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { v.onde = it.changes.first().position; v.clicou = false; v.apertado = true; mesa.usar(v) }
                        .onPointerEvent(PointerEventType.Release, PointerEventPass.Initial) { v.clicou = (it.changes.first().position - v.onde).getDistance() < 6 * density; v.apertado = false }
                        .onFocusChanged { v.temFoco = it.hasFocus; if (it.hasFocus) mesa.usar(v) }) {
                        CompositionLocalProvider(LocalNav provides v.nav, LocalLugar provides lugar, LocalMeioDaFolha provides { v.meio.floatValue }) { Conteudo(v.nav) }
                    }
                } }
            }
        }
    }
}
/** O vão entre duas conversas: puxe para dar mais espaço a uma delas; dois cliques igualam. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable private fun Divisa(puxa: Boolean, mover: (Float) -> Unit, igualar: () -> Unit) {
    if (!puxa) return Spacer(Modifier.width(VAO_CONVERSAS.dp))
    val d = LocalDensity.current.density; val m = rememberUpdatedState(mover); val ig = rememberUpdatedState(igualar)
    Box(Modifier.width(VAO_CONVERSAS.dp).fillMaxHeight().pointerHoverIcon(PointerIcon(java.awt.Cursor(java.awt.Cursor.E_RESIZE_CURSOR))).pointerInput(Unit) { detectTapGestures(onDoubleTap = { ig.value() }) }
        .pointerInput(d) { detectHorizontalDragGestures { e, dx -> e.consume(); m.value(dx / d) } }.semantics { contentDescription = "Mudar a largura das conversas" }, Alignment.Center) {
        Column(Modifier.offset((-2).dp), Arrangement.spacedBy(3.dp)) { repeat(3) { Box(Modifier.size(3.dp).background(Cor.lilas)) } }
    }
}
/** Não cabem todas: as outras continuam aqui, a um clique. */
@Composable private fun AbasDasConversas(cs: Conversas, mesa: Mesa, aVista: List<Vaga>) = Row(Modifier.fillMaxWidth().background(Cor.janela).padding(horizontal = 6.dp, vertical = 5.dp), Arrangement.spacedBy(6.dp)) {
    for (v in mesa.vagas) key(v) {
        val on = v in aVista; val x = cs.lista?.find { "conversa:${it.id}" == v.arg }
        Row(Modifier.weight(1f, false).widthIn(max = 240.dp).background(if (on) Cor.lilasClaro else Cor.janela).relevo(on).clickable(role = Role.Tab) { mesa.usar(v, true) }.pointerHoverIcon(PointerIcon.Hand).semantics { selected = on }.padding(horizontal = 9.dp, vertical = 8.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
            if (x?.ativa == true) Box(Modifier.size(8.dp).background(when (x.estado) { EstadoDaConversa.PRECISA -> Cor.ambar; EstadoDaConversa.RAMI -> Cor.rosa; else -> Cor.azul }).border(1.dp, Color.Black).semantics { contentDescription = x.frase })
            T(mesa.titulo(v), Modifier.weight(1f, false), Letra.rotulo, linhas = 1)
        }
    }
}

@Composable private fun Icones(nav: Navegador) = Column(Modifier.width(ICONES.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 10.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
    for (a in AREAS_PC + listOf(Area.PLANOS, Area.AJUSTES)) {
        val on = nav.atual.area == a
        Column(Modifier.width(84.dp).clickable(role = Role.Tab) { nav.ir(a) }.pointerHoverIcon(PointerIcon.Hand).semantics { selected = on }.padding(vertical = 7.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
            if (a == Area.RAMI) Rami(Humor.neutra, 32.dp, Modifier.clearAndSetSemantics {}) else Pixel(a.icone, 26.dp, Cor.janela)
            T(if (a == Area.PLANOS) "Planos" else a.nome, Modifier.background(if (on) Cor.azul else Color.Transparent).padding(horizontal = 5.dp, vertical = 1.dp), Letra.miudo.copy(fontFamily = Letra.dot), if (on) Color.White else Cor.janela, 1)
        }
    }
}

@Composable private fun BarraTarefas(cs: Conversas, mesa: Mesa, nav: Navegador, temPainel: Boolean, painel: Boolean, trocarPainel: () -> Unit) {
    val agora = minutoAgora(); val h = hojeAgora()
    Row(Modifier.fillMaxWidth().background(Cor.janela).relevo().padding(horizontal = 8.dp, vertical = 5.dp).height(40.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        T("工房", Modifier.background(Cor.azul).padding(horizontal = 10.dp, vertical = 8.dp), Letra.barra, Color.White, 1)
        // as áreas abertas nesta pilha, como janelas
        for (r in nav.pilha.map { it.area }.distinct().takeLast(4)) { val on = r == nav.atual.area; Row(Modifier.background(if (on) Cor.lilasClaro else Cor.janela).relevo(on).clickable { nav.ir(r) }.padding(horizontal = 10.dp, vertical = 9.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Pixel(r.icone, 14.dp, Cor.azul); T(r.arquivo, estilo = Letra.rotulo, linhas = 1) } }
        Spacer(Modifier.weight(1f))
        QuemTrabalha(cs, nav)
        if (nav.atual.area == Area.RAMI) Botao("Abrir ao lado", { mesa.abrirAoLado() }, icone = Icone.cards, descricao = "Abrir mais uma conversa ao lado")
        if (temPainel) Botao(if (painel) "Fechar conversa" else "Abrir conversa", trocarPainel, icone = Icone.voice)
        Botao("Buscar  Ctrl K", { nav.ir(Area.BUSCA) }, icone = Icone.search)
        Botao("Novo  Ctrl N", { novoAqui(nav) }, icone = Icone.plus)
        T("${SEMANA[h.dow].take(3)} ${h.dayOfMonth}  $agora", Modifier.background(Cor.tela).padding(horizontal = 10.dp, vertical = 6.dp), Letra.terminal, Cor.ciano, 1)
    }
}

/** Conversa fora da vista com a Rami pensando, um agente trabalhando ou alguém esperando o dono. Tocar abre a conversa, ou a lista quando são várias. */
@Composable private fun QuemTrabalha(cs: Conversas, nav: Navegador) {
    val r = resumoDasAtivas(cs.lista.orEmpty(), cs.aVista.map { it.id }.toSet()) ?: return
    val fundo = when (r.estado) { EstadoDaConversa.PRECISA -> Cor.ambar; EstadoDaConversa.RAMI -> Cor.rosa; else -> Cor.lilasClaro }
    Row(Modifier.background(fundo).relevo().clickable(role = Role.Button) { nav.ir(Area.RAMI, if (r.conversa.isEmpty()) "lista" else "conversa:${r.conversa}") }.pointerHoverIcon(PointerIcon.Hand).semantics { liveRegion = LiveRegionMode.Polite }.padding(horizontal = 10.dp, vertical = 9.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        Pixel(if (r.estado == EstadoDaConversa.RAMI) Icone.voice else Icone.bolt, 14.dp, Cor.fundo); T(r.texto.replaceFirstChar { it.uppercase() }, estilo = Letra.rotulo, cor = Cor.fundo, linhas = 1)
    }
}
