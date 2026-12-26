package app.minhavida

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import app.minhavida.ui.telas.GuardaEstudos

val AREAS_PC = listOf(Area.HOJE, Area.RAMI, Area.AGENDA, Area.TAREFAS, Area.NOTAS, Area.FINANCAS, Area.HABITOS, Area.ESTUDOS, Area.ZZZ)
/** O que o botão Novo faz em cada área. */
fun novoAqui(nav: Navegador) = when (nav.atual.area) {
    Area.RAMI -> nav.ir(Area.RAMI, "nova"); Area.AGENDA -> nav.ir(Area.AGENDA, "novo"); Area.NOTAS -> nav.ir(Area.NOTAS, "novo"); Area.FINANCAS -> nav.ir(Area.FINANCAS, "novo")
    Area.HABITOS -> nav.ir(Area.HABITOS, "novo"); Area.ESTUDOS -> nav.ir(Area.ESTUDOS, "novo"); else -> nav.ir(Area.TAREFAS, "nova")
}

/** Área de trabalho: ícones à esquerda, janelas no meio, a conversa da Rami fixa à direita e a barra de tarefas embaixo (docs/redesign/telas/Pc*.html). */
@Composable fun CascaPc(nav: Navegador) {
    val mv = LocalMv.current; val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { GuardaEstudos.de(mv, ctx) }
    val cs = remember { Conversas.de(ctx) }; LaunchedEffect(cs) { cs.vigiarLista() } // a barra diz quem trabalha, em qualquer área
    LaunchedEffect(nav.atual) { mv.naTela = nav.atual.arg }
    androidx.activity.compose.BackHandler(nav.pilha.size > 1) { nav.voltar() }
    val daRami = remember { Navegador(listOf(Rota(Area.RAMI))) }
    var painel by remember { mutableStateOf(mv.prefs.getBoolean("pc.painel", true)) }
    CompositionLocalProvider(LocalNav provides nav) {
        BoxWithConstraints(Modifier.fillMaxSize().pontilhado()) {
            val cabe = maxWidth >= 1120.dp; val lado = if (cabe && painel && nav.atual.area != Area.RAMI) daRami.atual.arg else ""; SideEffect { noPainel = lado }
            val largura = if (maxWidth >= 1700.dp) 460.dp else 380.dp
            Column {
                Row(Modifier.weight(1f)) {
                    Icones(nav)
                    Box(Modifier.weight(1f).fillMaxHeight()) { Conteudo(nav); FaixaAviso(Modifier.align(Alignment.BottomCenter)) }
                    // aberta em tela cheia, a conversa não aparece duas vezes
                    if (cabe && painel && nav.atual.area != Area.RAMI) Box(Modifier.width(largura).fillMaxHeight().background(Color.Black).padding(start = 4.dp).pontilhado()) { CompositionLocalProvider(LocalNav provides daRami, LocalConversaCheia provides false) { Conteudo(daRami) } }
                }
                BarraTarefas(cs, nav, cabe && nav.atual.area != Area.RAMI, painel) { painel = !painel; mv.prefs.edit().putBoolean("pc.painel", painel).apply() }
            }
        }
        CaixasPc()
    }
}

@Composable private fun Icones(nav: Navegador) = Column(Modifier.width(92.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 10.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
    for (a in AREAS_PC + listOf(Area.PLANOS, Area.AJUSTES)) {
        val on = nav.atual.area == a
        Column(Modifier.width(84.dp).clickable(role = Role.Tab) { nav.ir(a) }.pointerHoverIcon(PointerIcon.Hand).semantics { selected = on }.padding(vertical = 7.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
            if (a == Area.RAMI) Rami(Humor.neutra, 32.dp, Modifier.clearAndSetSemantics {}) else Pixel(a.icone, 26.dp, Cor.janela)
            T(if (a == Area.PLANOS) "Planos" else a.nome, Modifier.background(if (on) Cor.azul else Color.Transparent).padding(horizontal = 5.dp, vertical = 1.dp), Letra.miudo.copy(fontFamily = Letra.dot), if (on) Color.White else Cor.janela, 1)
        }
    }
}

@Composable private fun BarraTarefas(cs: Conversas, nav: Navegador, temPainel: Boolean, painel: Boolean, trocarPainel: () -> Unit) {
    val agora = minutoAgora(); val h = hojeAgora()
    Row(Modifier.fillMaxWidth().background(Cor.janela).relevo().padding(horizontal = 8.dp, vertical = 5.dp).height(40.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        T("工房", Modifier.background(Cor.azul).padding(horizontal = 10.dp, vertical = 8.dp), Letra.barra, Color.White, 1)
        // as áreas abertas nesta pilha, como janelas
        for (r in nav.pilha.map { it.area }.distinct().takeLast(4)) { val on = r == nav.atual.area; Row(Modifier.background(if (on) Cor.lilasClaro else Cor.janela).relevo(on).clickable { nav.ir(r) }.padding(horizontal = 10.dp, vertical = 9.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Pixel(r.icone, 14.dp, Cor.azul); T(r.arquivo, estilo = Letra.rotulo, linhas = 1) } }
        Spacer(Modifier.weight(1f))
        QuemTrabalha(cs, nav)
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
