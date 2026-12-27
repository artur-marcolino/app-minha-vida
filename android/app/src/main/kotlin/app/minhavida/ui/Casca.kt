package app.minhavida.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import app.minhavida.avisos.Avisos
import app.minhavida.dados.NO_COMPUTADOR
import app.minhavida.nucleo.Situacao
import app.minhavida.ui.kobo.*
import app.minhavida.ui.telas.*
import kotlinx.coroutines.delay

enum class Area(val arquivo: String, val nome: String, val icone: Icone) {
    HOJE("HOJE.EXE", "Hoje", Icone.home), RAMI("RAMI.SYS", "Rami", Icone.voice), AGENDA("AGENDA.CAL", "Agenda", Icone.cal), TAREFAS("TAREFAS.TXT", "Tarefas", Icone.check),
    MAIS("MAIS.DIR", "Mais", Icone.dots),
    FINANCAS("FINANCAS.DAT", "Finanças", Icone.coin), HABITOS("HABITOS.DAT", "Hábitos", Icone.bars), NOTAS("NOTAS.DIR", "Notas", Icone.note),
    ESTUDOS("ESTUDOS.FSRS", "Estudos", Icone.cards), ZZZ("ZZZ.SAV", "ZZZ", Icone.pad), PLANOS("PLANOS.LOG", "Planos de IA", Icone.bolt), AJUSTES("AJUSTES.CFG", "Ajustes", Icone.tune), BUSCA("BUSCA.EXE", "Buscar", Icone.search),
}
private val ABAS = listOf(Area.HOJE, Area.RAMI, Area.AGENDA, Area.TAREFAS, Area.MAIS)

/** Onde o app está. arg é da própria área: "" é a página inicial dela; "nota:abc" ou "sessao:xyz" são telas de dentro. */
data class Rota(val area: Area, val arg: String = "") {
    /** Cada chegada a uma tela de dentro é nova: sem isto, abrir o mesmo item pela segunda vez traria a folha já fechada. Fora da comparação de propósito. */
    var vez: Int = 0; internal set
    val chave get() = "$area|$arg|$vez"
}

/** A pilha do Voltar do Android. Tocar numa aba recomeça nela; tela de dentro empilha. */
class Navegador(inicio: List<Rota> = listOf(Rota(Area.HOJE)), private val raiz: Rota = Rota(Area.HOJE)) {
    /** No computador, quem decide em que conversa um pedido abre. true = já resolveu. */
    var desvio: ((Area, String) -> Boolean)? = null
    val pilha = mutableStateListOf<Rota>().apply { addAll(inicio) }
    val atual: Rota get() = pilha.last()
    /** Toque na aba já aberta: volta ao começo dela e rola para o topo. */
    var topo by mutableIntStateOf(0); private set
    fun ir(area: Area, arg: String = "") {
        if (desvio?.invoke(area, arg) == true) return
        val r = nova(area, arg)
        if (r == atual) { if (arg.isEmpty() || arg.startsWith("conversa:")) topo++ else repor(r); return }
        if (arg.isEmpty() && area in ABAS) { pilha.clear(); if (r != raiz) pilha.add(raiz); pilha.add(r) } else { pilha.remove(r); pilha.add(r) }
    }
    /** Troca a tela atual sem empilhar (ex.: conversa nova que ganhou id). */
    fun trocar(area: Area, arg: String) { if (desvio?.invoke(area, arg) != true) repor(nova(area, arg)) }
    // tira e põe: duas rotas iguais com vez diferente são "iguais" para a lista de estado, que ignoraria a troca
    private fun repor(r: Rota) { pilha.removeAt(pilha.lastIndex); pilha.add(r) }
    private var vezes = inicio.maxOfOrNull { it.vez } ?: 0
    private fun nova(area: Area, arg: String) = Rota(area, arg).apply { if (arg.isNotEmpty()) vez = ++vezes }
    fun voltar() { if (pilha.size > 1) pilha.removeAt(pilha.lastIndex) }
    companion object { val Guarda = listSaver<Navegador, String>({ n -> n.pilha.map { "${it.area.name}|${it.vez}|${it.arg}" } }, { l -> Navegador(l.map { val (a, v, x) = it.split('|', limit = 3); Rota(Area.valueOf(a), x).apply { vez = v.toInt() } }) }) }
}
val LocalNav = staticCompositionLocalOf<Navegador> { error("sem Navegador") }

/** A tela da rota atual, com o estado de cada uma guardado enquanto estiver na pilha. */
@Composable fun Conteudo(nav: Navegador) {
    val guarda = rememberSaveableStateHolder(); val r = nav.atual
    // tela de dentro que saiu da pilha não volta: o estado dela é descartado
    val vivas = nav.pilha.filter { it.arg.isNotEmpty() }.map { it.chave }; val antes = remember { mutableSetOf<String>() }
    LaunchedEffect(vivas) { (antes - vivas.toSet()).forEach(guarda::removeState); antes.clear(); antes += vivas }
    guarda.SaveableStateProvider(r.chave) {
        when (r.area) {
            Area.HOJE -> TelaHoje()
            Area.RAMI -> TelaRami(r.arg)
            Area.AGENDA -> TelaAgenda(r.arg)
            Area.TAREFAS -> TelaTarefas(r.arg)
            Area.MAIS -> TelaMais()
            Area.FINANCAS -> TelaFinancas(r.arg)
            Area.HABITOS -> TelaHabitos(r.arg)
            Area.NOTAS -> TelaNotas(r.arg)
            Area.ESTUDOS -> TelaEstudos(r.arg)
            Area.ZZZ -> TelaZzz(r.arg)
            Area.PLANOS -> TelaPlanos()
            Area.AJUSTES -> TelaAjustes(r.arg)
            Area.BUSCA -> TelaBusca(r.arg)
        }
    }
}

@Composable fun Casca(nav: Navegador) {
    val mv = LocalMv.current; val ctx = LocalContext.current
    LifecycleStartEffect(nav.atual) {
        mv.naTela = nav.atual.arg; nav.atual.arg.removePrefix("conversa:").takeIf { it != nav.atual.arg }?.let { Avisos.limpar(ctx, it) }
        onStopOrDispose { mv.naTela = "" }
    }
    LaunchedEffect(Unit) { GuardaEstudos.de(mv, ctx) } // completa uma resposta de estudo cortada no meio
    BackHandler(nav.pilha.size > 1) { nav.voltar() }
    val teclado = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    CompositionLocalProvider(LocalNav provides nav) {
        Column(Modifier.fillMaxSize().pontilhado()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Conteudo(nav)
                FaixaAviso(Modifier.align(Alignment.BottomCenter))
            }
            if (!teclado) {
                if (nav.atual.area != Area.RAMI) FaixaRami(nav)
                Abas(nav)
            }
        }
    }
}

@Composable private fun Abas(nav: Navegador) {
    val atual = nav.atual.area.let { if (it in ABAS) it else Area.MAIS }
    Row(Modifier.fillMaxWidth().background(Cor.janela).relevo().navigationBarsPadding().selectableGroup()) {
        for (a in ABAS) {
            val on = a == atual; val c = if (on) Color.White else Cor.texto
            Column(Modifier.weight(1f).height(60.dp).background(if (on) Cor.azul else Color.Transparent).clickable(role = Role.Tab) { nav.ir(a) }.semantics { selected = on }, Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                if (a == Area.RAMI) Rami(Humor.neutra, 24.dp, Modifier.clearAndSetSemantics {}) else Pixel(a.icone, 18.dp, c)
                T(a.nome, estilo = Letra.miudo.copy(fontFamily = Letra.dot, lineHeight = Letra.miudo.fontSize), cor = c, linhas = 1)
            }
        }
    }
}

/** A fala da Rami sobre a área aberta; tocar abre a conversa. */
@Composable private fun FaixaRami(nav: Navegador) =
    Row(Modifier.fillMaxWidth().height(50.dp).telaTerminal().clickable(role = Role.Button, onClickLabel = "Conversar com a Rami") { nav.ir(Area.RAMI) }.padding(horizontal = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Rami(Humor.neutra, 32.dp, Modifier.clearAndSetSemantics {})
        T("RAMI> " + ramiFala(nav.atual.area), Modifier.weight(1f), Letra.terminal.copy(shadow = brilho(Cor.rosa)), Cor.rosa, 1)
        Pixel(Icone.left, 16.dp, Cor.rosa, Giro.DIREITA)
    }

@Composable fun FaixaAviso(modifier: Modifier) {
    val mv = LocalMv.current; val a by mv.aviso.collectAsState()
    val v = a ?: return
    LaunchedEffect(v) { delay(if (v.acao != null) 6500 else 3800); mv.fecharAviso(v) }
    Row(modifier.imePadding().padding(12.dp).widthIn(max = 560.dp).fillMaxWidth().sombraDura(4.dp).background(Cor.tela).border(2.dp, Cor.ciano).padding(start = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
        T(v.texto, Modifier.weight(1f).padding(vertical = 10.dp), Letra.terminal, Cor.ciano, 3)
        if (v.acao != null) Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { mv.fecharAviso(v); v.aoTocar?.invoke() }.padding(horizontal = 14.dp), Alignment.Center) { T(v.acao, estilo = Letra.barra, cor = Cor.ambar) }
        else Spacer(Modifier.width(14.dp))
    }
}

/**
 * Moldura de uma tela: barra azul com o título, botões e o conteúdo que rola.
 * voltar = seta à esquerda (telas de dentro). aoCriar = botão + flutuante. itens recebe as janelas da área.
 */
@Composable fun Tela(area: Area, titulo: String = "工房 · ${area.nome}", voltar: Boolean = false, faixa: Faixa = Faixa.AZUL, buscar: Boolean = true, aoCriar: (() -> Unit)? = null, criarDescricao: String = "Criar", acoes: @Composable RowScope.() -> Unit = {}, lista: LazyListState = rememberLazyListState(), itens: LazyListScope.() -> Unit) {
    val nav = LocalNav.current
    var visto by rememberSaveable { mutableIntStateOf(nav.topo) }
    LaunchedEffect(nav.topo) { if (nav.topo != visto) { visto = nav.topo; lista.animateScrollToItem(0) } }
    Column(Modifier.fillMaxSize()) {
        BarraTela(titulo, voltar, faixa) { acoes(); if (buscar && !NO_COMPUTADOR) BotaoIcone(Icone.search, "Buscar ou criar", { nav.ir(Area.BUSCA) }, tamanho = 20.dp) }
        Box(Modifier.weight(1f)) {
            if (NO_COMPUTADOR) JanelasPc(lista, itens) else LazyColumn(Modifier.fillMaxSize().imePadding(), lista, PaddingValues(start = 12.dp, top = 14.dp, end = 12.dp, bottom = if (aoCriar != null) 84.dp else 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = itens)
            if (aoCriar != null && !NO_COMPUTADOR) Box(Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 14.dp).size(54.dp).sombraDura(4.dp).background(Cor.azul).relevo(claro = Cor.azulClaro, escuro = Color.Black).clickable(role = Role.Button, onClick = aoCriar).semantics { contentDescription = criarDescricao }, Alignment.Center) { Pixel(Icone.plus, 24.dp, Color.White) }
        }
    }
}

/** Só a barra do topo, para telas que montam o próprio corpo (conversa, sessão de estudo, nota aberta). */
@Composable fun BarraTela(titulo: String, voltar: Boolean, faixa: Faixa = Faixa.AZUL, acoes: @Composable RowScope.() -> Unit = {}) {
    val nav = LocalNav.current; val mv = LocalMv.current
    val sit by mv.sincronia.situacao.collectAsState(); val pend by mv.sincronia.pendentes.collectAsState()
    val lugar = LocalLugar.current; val f = if (lugar.emUso()) faixa else Faixa.INATIVA // como nas janelas de antes: a que recebe o teclado é a colorida
    CompositionLocalProvider(LocalCor provides f.letra) {
        Row(Modifier.fillMaxWidth().background(f.fundo).statusBarsPadding().height(50.dp).padding(start = if (voltar) 0.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (voltar) BotaoIcone(Icone.left, "Voltar", { nav.voltar() }, tamanho = 20.dp)
            T(titulo, Modifier.weight(1f).semantics { heading() }, Letra.barra.copy(fontSize = Letra.barra.fontSize * 1.13f, lineHeight = Letra.barra.lineHeight * 1.2f), linhas = 1)
            // só aparece quando há algo a dizer
            val estado = when { mv.sincronia.recusas().isNotEmpty() -> "Não salvou na conta"; sit == Situacao.SEM_REDE && pend > 0 -> "Guardado aqui"; sit == Situacao.SEM_REDE -> "Sem conexão"; else -> null }
            if (estado != null) Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { nav.ir(Area.AJUSTES, "conta") }.padding(horizontal = 6.dp), Alignment.Center) { Etiqueta(estado, fundo = Cor.ambar) }
            acoes()
            lugar.fechar()?.let { BotaoIcone(Icone.x, "Tirar esta conversa da tela", it) }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(Color.Black))
    }
}
