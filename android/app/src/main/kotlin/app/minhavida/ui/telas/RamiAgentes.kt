package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.avisos.Avisos
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.coroutines.delay

/* Os agentes que trabalham em segundo plano: a lista (no computador, a coluna ao lado da conversa) e a tela de um deles. */

private val Forte = Letra.corpo.copy(fontWeight = FontWeight.Medium)
private val Medio = Letra.miudo.copy(fontSize = 13.sp, lineHeight = 19.sp)

/** Só relê enquanto a tela está à vista. */
@Composable private fun Olhar(chave: Any, f: suspend () -> Unit) { val vida = LocalLifecycleOwner.current; LaunchedEffect(chave, vida) { vida.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { f() } } }
/** A hora de agora, renovada a cada passo. Leia só onde o texto muda: o resto da tela não redesenha. */
@Composable private fun relogioDe(passo: Long): Long {
    var t by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(passo) { while (true) { delay(passo); t = System.currentTimeMillis() } }
    return t
}
@Composable internal fun EstadoNaBarra(estado: String, inicio: Long, fim: Long, esperando: Boolean) = T(estadoDoAgente(estado, inicio, fim, esperando, relogioDe(10_000)), Modifier.padding(end = 6.dp), Letra.rotulo, linhas = 1)

/* ---------- a lista ---------- */
@Composable internal fun TelaAgentes(cs: Conversas) {
    val nav = LocalNav.current; val ag = cs.agentes
    Olhar(ag) { ag.vigiar() }
    val g = remember(ag.lista, ag.respondidos.size) { agruparAgentes(ag.lista.orEmpty(), ag.respondidos) }
    val abrir = { a: Agente -> nav.ir(Area.RAMI, "agente:${a.id}") }
    Tela(Area.RAMI, "Agentes", true, Faixa.RAMI, buscar = false) {
        if (ag.erro.isNotEmpty() || g.vazio) item("estado") { EstadoDaLista(ag, g.vazio) }
        if (g.precisa.isNotEmpty()) item("precisa") { Precisa(ag, g.precisa, abrir) }
        if (g.trabalhando.isNotEmpty()) item("trabalhando") { Grupo("TRABALHANDO", Faixa.AZUL, g.trabalhando, null, abrir) }
        if (g.terminados.isNotEmpty()) item("terminados") { Grupo("TERMINADOS", Faixa.INATIVA, g.terminados, null, abrir) }
    }
}

/**
 * No computador, com a conversa em tela cheia, os agentes ficam ao lado dela. conteudo recebe true quando a coluna está à vista;
 * numa janela estreita ela some e os agentes abrem pelo raio, como no celular.
 */
@Composable internal fun ComAgentes(cs: Conversas, aberto: String?, conteudo: @Composable (Boolean) -> Unit) {
    if (!NO_COMPUTADOR || !LocalConversaCheia.current) return conteudo(false)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val aoLado = cs.una && maxWidth >= 980.dp
        // a mesma estrutura nos dois casos: mudar o tamanho da janela não recomeça a conversa
        Row(if (aoLado) Modifier.fillMaxSize().padding(start = 16.dp, top = 16.dp, bottom = 16.dp) else Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight().then(if (aoLado) Modifier.padding(end = 5.dp, bottom = 5.dp).sombraDura().background(Cor.janela).relevo().padding(2.dp) else Modifier)) { conteudo(aoLado) }
            if (aoLado) Coluna(cs, aberto)
        }
    }
}
@Composable private fun Coluna(cs: Conversas, aberto: String?) {
    val nav = LocalNav.current; val ag = cs.agentes
    Olhar(ag) { ag.vigiar() }
    val g = remember(ag.lista, ag.respondidos.size) { agruparAgentes(ag.lista.orEmpty(), ag.respondidos) }
    val abrir = { a: Agente -> if (aberto == null) nav.ir(Area.RAMI, "agente:${a.id}") else if (a.id != aberto) nav.trocar(Area.RAMI, "agente:${a.id}") }
    Box(Modifier.width(424.dp).fillMaxHeight()) {
        Column(Modifier.fillMaxSize().verticalScroll(ag.rolagem).padding(start = 12.dp, end = 12.dp, bottom = 8.dp), Arrangement.spacedBy(14.dp)) {
            if (ag.erro.isNotEmpty() || g.vazio) EstadoDaLista(ag, g.vazio)
            if (g.precisa.isNotEmpty()) Precisa(ag, g.precisa, abrir)
            if (g.trabalhando.isNotEmpty()) Grupo("TRABALHANDO", Faixa.AZUL, g.trabalhando, aberto, abrir)
            if (g.terminados.isNotEmpty()) Grupo("TERMINADOS", Faixa.INATIVA, g.terminados, aberto, abrir)
        }
        BarraRolagem(ag.rolagem, Modifier.align(Alignment.CenterEnd))
    }
}

/** Carregando, sem conexão ou nenhum agente. */
@Composable private fun EstadoDaLista(ag: Agentes, vazio: Boolean) = when {
    ag.erro.isNotEmpty() && !vazio -> T("${ag.erro} Esta é a última lista que recebi.", Modifier.fillMaxWidth().padding(end = 5.dp).background(Cor.ambar).padding(horizontal = 10.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, Medio, Cor.fundo)
    ag.erro.isNotEmpty() -> Janela("AGENTES.EXE", faixa = Faixa.AVISO) { T(ag.erro) }
    ag.lista == null -> Janela("AGENTES.EXE", faixa = Faixa.INATIVA) { Carregando() }
    else -> Janela("AGENTES.EXE", faixa = Faixa.INATIVA) { Vazio("Nenhum agente", "Peça um trabalho longo à Rami. Ela põe um agente nele e você acompanha por aqui.") }
}

@Composable private fun Precisa(ag: Agentes, l: List<Agente>, abrir: (Agente) -> Unit) = Janela("PRECISA DE VOCÊ", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Faixa.AVISO, 0.dp, 0.dp, { if (l.size == 1) Desde(l[0].ultima, Modifier.padding(end = 6.dp)) }) {
    Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
        l.forEachIndexed { i, a -> key(a.id) { a.pedidoAberto(ag.respondidos)?.let { p ->
            Column(Modifier.fillMaxWidth().then(if (i < l.lastIndex) Modifier.pontosEmbaixo() else Modifier).padding(horizontal = 2.dp, vertical = 8.dp)) {
                Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Abrir o agente") { abrir(a) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { T(a.titulo, Modifier.weight(1f), Forte, linhas = 1); if (l.size > 1) Desde(a.ultima) }
                    T(pedidoNaLista(p), estilo = Medio, cor = Cor.apagado, linhas = 2)
                    ag.recado(a.id)?.takeIf { it.erro }?.let { T(it.texto, Modifier.padding(top = 4.dp).background(Cor.ambar).padding(horizontal = 6.dp, vertical = 2.dp), Medio) }
                }
                Decidir(!ag.respondendo, a.titulo, Modifier.padding(top = 8.dp)) { ag.responder(a, p, it) }
            }
        } } }
    }
}
@Composable private fun Desde(ms: Long, modifier: Modifier = Modifier) = T(haQuanto(relogioDe(5000) - ms), modifier, Letra.rotulo, linhas = 1)
@Composable private fun Decidir(livre: Boolean, titulo: String, modifier: Modifier = Modifier, responder: (Boolean) -> Unit) = Row(modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
    Botao("Aprovar", { responder(true) }, Modifier.weight(1f), Tipo.PRINCIPAL, descricao = "Aprovar: $titulo", ligado = livre, altura = 44.dp, cheio = true)
    Botao("Negar", { responder(false) }, Modifier.weight(1f), descricao = "Negar: $titulo", ligado = livre, altura = 44.dp, cheio = true)
}

@Composable private fun Grupo(nome: String, faixa: Faixa, l: List<Agente>, aberto: String?, abrir: (Agente) -> Unit) = Janela(nome, faixa = faixa, recheio = 0.dp) {
    val hoje = hojeAgora(); val agora = relogioDe(10_000)
    Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
        l.forEachIndexed { i, a -> key(a.id) {
            val on = a.id == aberto
            Row(Modifier.fillMaxWidth().then(if (i < l.lastIndex) Modifier.pontosEmbaixo() else Modifier).background(if (on) Cor.lilasClaro else Color.Transparent).clickable(role = Role.Button, onClickLabel = "Abrir o agente") { abrir(a) }.semantics { selected = on }.heightIn(min = 56.dp).padding(horizontal = 2.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(when (a.estado) { "rodando" -> Cor.azul; "fila" -> Cor.lilas; "falhou" -> Cor.ambar; else -> Cor.apagado }).border(1.dp, Color.Black))
                Column(Modifier.weight(1f)) { T(a.titulo, estilo = Forte, linhas = 1); T(linhaDoAgente(a), estilo = Letra.miudo, cor = Cor.apagado, linhas = 1) }
                val t = if (a.rodando) tempoCorrido(agora - a.inicio) else if (a.vivo) "" else quandoTerminou(a.fim, hoje)
                if (t.isNotEmpty()) T(t, estilo = Letra.miudo, cor = Cor.apagado, linhas = 1)
            }
        } }
    }
}

/** O pedido de um agente, com o comando inteiro. Aparece no fim da conversa de origem e na tela do agente. */
@Composable internal fun CartaoDoPedido(titulo: String, p: PedidoDeOk, livre: Boolean, modifier: Modifier = Modifier, responder: (Boolean) -> Unit) = Janela("APROVAR.DLG", modifier.semantics { liveRegion = LiveRegionMode.Polite }, Faixa.AVISO, 12.dp, 8.dp) {
    BasicText(buildAnnotatedString { append("O agente "); withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(titulo) }; append(" " + querFazer(p) + ".") }, style = Letra.corpo.copy(color = Cor.texto))
    if (p.comando.isNotEmpty()) Box(Modifier.fillMaxWidth().background(Cor.tela).heightIn(max = 160.dp).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp)) { T(p.comando, estilo = Medio, cor = Cor.ciano) }
    Decidir(livre, titulo, responder = responder)
}

/* ---------- um agente ---------- */
@Composable internal fun TelaAgente(cs: Conversas, id: String) {
    val ag = cs.agentes; val a = ag.agente(id); val nav = LocalNav.current; val ctx = LocalContext.current
    Olhar(id) { Avisos.limparAgente(ctx, id); ag.vigiar(id) }
    ComAgentes(cs, id) { aoLado ->
        Column(Modifier.fillMaxSize().then(if (aoLado) Modifier.pontilhado() else Modifier).imePadding()) {
            BarraTela(a?.titulo ?: "Agente", true, Faixa.RAMI)
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 12.dp, top = 14.dp, end = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
                when {
                    ag.sumidos[id] == true -> Janela("AGENTE.EXE", faixa = Faixa.INATIVA) { Vazio("Este agente não existe mais", "A conversa dele foi apagada.", "Ver os agentes", Icone.bolt) { nav.trocar(Area.RAMI, "agentes") } }
                    a == null -> Janela("AGENTE.EXE", faixa = if (ag.erro.isEmpty()) Faixa.INATIVA else Faixa.AVISO) { if (ag.erro.isEmpty()) Carregando() else T(ag.erro) }
                    else -> Ficha(ag, a)
                }
            }
            if (a != null && ag.sumidos[id] != true) Corrigir(ag, a)
        }
    }
}

@Composable private fun ColumnScope.Ficha(ag: Agentes, a: Agente) {
    val nav = LocalNav.current; val p = a.pedidoAberto(ag.respondidos)
    if (ag.erro.isNotEmpty()) T("${ag.erro} Isto é o que eu sabia por último.", Modifier.fillMaxWidth().padding(end = 5.dp).background(Cor.ambar).padding(horizontal = 10.dp, vertical = 6.dp), Medio, Cor.fundo)
    if (p != null) CartaoDoPedido(a.titulo, p, !ag.respondendo) { ag.responder(a, p, it) }
    Janela("AGENTE.EXE", faixa = if (p != null || a.estado == "falhou") Faixa.AVISO else if (a.vivo) Faixa.AZUL else Faixa.INATIVA, recheio = 12.dp, espaco = 6.dp, acoes = { EstadoNaBarra(a.estado, a.inicio, a.fim, p != null) }) {
        Secao("Pedido")
        if (a.completo) TextoLongo(a.pedido) else Carregando()
        Spacer(Modifier.height(4.dp))
        if (a.vivo) {
            Secao("Agora")
            Column { T(if (p != null) "Espera o seu OK para continuar" else agoraDoAgente(a), estilo = Forte, linhas = 3); if (a.rodando) UltimaAtividade(a.ultima) }
        } else {
            Secao(if (a.estado == "falhou") "O que aconteceu" else "Resultado")
            if (a.resultado.isNotEmpty()) SelectionContainer { Markdown(semMarcadores(a.resultado), cor = Cor.texto) }
            else T(when (a.estado) { "parado" -> "Você parou este agente antes do fim."; "falhou" -> "Ele não disse por que falhou."; else -> "Ele terminou sem escrever nada." })
            if (a.fim > 0) T((when (a.estado) { "pronto" -> "Terminou "; "falhou" -> "Falhou "; else -> "Parado " }) + relativa(diaDe(a.fim), hojeAgora()) + " às " + horaDe(a.fim), estilo = Letra.miudo, cor = Cor.apagado)
        }
    }
    Column(Modifier.fillMaxWidth().padding(end = 5.dp).telaTerminal().border(2.dp, Cor.azul).padding(horizontal = 14.dp, vertical = 12.dp)) {
        for (t in a.tarefas) ItemDeTarefa(t)
        Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { nav.ir(Area.RAMI, "conversa:${a.id}") }, Alignment.CenterStart) { T("Ver tudo o que ele fez", estilo = Vt.copy(textDecoration = TextDecoration.Underline), cor = Cor.ciano, sublinhado = true) }
    }
    Janela("DETALHES", faixa = Faixa.INATIVA, recheio = 0.dp) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
            Detalhe("Conversa", a.conversa.ifEmpty { "Apagada" }, if (a.conversa.isEmpty()) null else ({ nav.ir(Area.RAMI, "conversa:${a.conversaId}") }))
            Detalhe("Modelo", modeloDoAgente(a).ifEmpty { "Escolhido quando ele começar" })
            Detalhe("Permissão", (Permissao.entries.find { it.id == a.modo } ?: Permissao.INTELIGENTE).nome + ", a da conversa", ultima = true)
        }
    }
}
@Composable private fun UltimaAtividade(em: Long) = T(haQuanto(relogioDe(1000) - em).let { if (it == "agora") "Ativo agora" else "Última atividade $it" }, estilo = Letra.miudo, cor = Cor.apagado)
@Composable private fun Detalhe(nome: String, valor: String, abrir: (() -> Unit)? = null, ultima: Boolean = false) =
    Row(Modifier.fillMaxWidth().then(if (ultima) Modifier else Modifier.pontosEmbaixo()).then(if (abrir != null) Modifier.clickable(role = Role.Button, onClickLabel = "Abrir a conversa", onClick = abrir) else Modifier).heightIn(min = 44.dp).padding(horizontal = 2.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        T(nome, estilo = Medio, cor = Cor.apagado); T(if (abrir != null) "$valor >" else valor, Modifier.weight(1f), Medio, linhas = 1, alinhar = androidx.compose.ui.text.style.TextAlign.End)
    }
/** Pedido comprido abre ao tocar. */
@Composable private fun TextoLongo(s: String) {
    var tudo by rememberSaveable { mutableStateOf(false) }; var sobra by remember { mutableStateOf(false) }
    SelectionContainer { BasicText(s, style = Letra.corpo.copy(color = LocalCor.current), maxLines = if (tudo) Int.MAX_VALUE else 6, overflow = TextOverflow.Ellipsis, onTextLayout = { if (!tudo) sobra = it.hasVisualOverflow }) }
    if (sobra) Box(Modifier.heightIn(min = 44.dp).clickable(role = Role.Button) { tudo = !tudo }, Alignment.CenterStart) { T(if (tudo) "Mostrar menos" else "Ver o pedido inteiro", estilo = Letra.rotulo, cor = Cor.azul, sublinhado = true) }
}

/** O pé: corrigir no meio, continuar quem já acabou, parar quem trabalha. */
@Composable private fun Corrigir(ag: Agentes, a: Agente) {
    val texto = ag.rascunho(a.id); val livre = !ag.ocupado(a.id); fun mandar() { if (livre && texto.isNotBlank()) ag.corrigir(a.id) }
    Column(Modifier.fillMaxWidth().background(Cor.janela)) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(Color.White))
        CompositionLocalProvider(LocalCor provides Cor.texto) {
            ag.recado(a.id)?.let { r ->
                LaunchedEffect(r) { if (!r.erro) { delay(6000); ag.esquecerRecado(a.id) } }
                T(r.texto, Modifier.fillMaxWidth().background(if (r.erro) Cor.ambar else Cor.lilasClaro).padding(horizontal = 12.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, Medio)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
                Campo(texto, { ag.escrever(a.id, it) }, Modifier.weight(1f).then(if (NO_COMPUTADOR) Modifier.enviarComEnter(::mandar) else Modifier), dica = if (a.vivo) "Corrigir este agente" else "Pedir mais a este agente", linhas = 5, teclado = KeyboardOptions(KeyboardCapitalization.Sentences))
                Botao(null, ::mandar, icone = Icone.left, giro = Giro.DIREITA, tipo = Tipo.PRINCIPAL, descricao = "Enviar", ligado = livre, altura = 44.dp)
                if (a.vivo) Botao(if (ag.parando(a.id)) "Parando" else "Parar", { ag.parar(a.id) }, descricao = "Parar este agente", ligado = livre, altura = 44.dp)
            }
        }
    }
}
