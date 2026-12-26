package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import app.minhavida.nucleo.*
import app.minhavida.nucleo.BuscaRegras.Tipo as Grupo
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Grupo.area: Area get() = when (this) { Grupo.TAREFA -> Area.TAREFAS; Grupo.COMPROMISSO -> Area.AGENDA; Grupo.NOTA -> Area.NOTAS; Grupo.LANCAMENTO, Grupo.CONTA -> Area.FINANCAS; Grupo.HABITO -> Area.HABITOS; Grupo.BARALHO -> Area.ESTUDOS }
private class Acao(val nome: String, val icone: Icone, val detalhe: String = "", val fazer: () -> Unit)
private const val CHAVE = "busca.recentes"

/** Um campo só: acha em todas as áreas, leva até elas e cria a partir do que foi escrito. */
@Composable fun TelaBusca(arg: String) {
    // cada abertura começa vazia; voltar de um resultado traz a busca como estava
    val pedido = agendaRota(Area.BUSCA, arg, true)
    if (pedido == null) { Column(Modifier.fillMaxSize()) { BarraTela("BUSCAR.EXE", true) }; return }
    val mv = LocalMv.current; val nav = LocalNav.current; val h = hojeAgora(); val teclado = LocalSoftwareKeyboardController.current
    var texto by rememberSaveable { mutableStateOf(pedido) }
    var aberto by rememberSaveable { mutableStateOf("") }
    var recentes by remember { mutableStateOf(lerRecentes(mv.prefs.getString(CHAVE, null))) }
    fun guardar(l: List<String>) { recentes = l; mv.prefs.edit { putString(CHAVE, json(l).toString()) } }

    val fontes = BuscaRegras.Fontes(itens("tasks"), eventos(), itens("notes"), doc("notes")?.get("groups").lista().orEmpty().mapNotNull { it.obj() }, itens("tx"), itens("bills"), itens("habits"), itens("decks"), itens("cards"))
    val indice by produceState<List<BuscaRegras.Achado>?>(null, fontes.tarefas, fontes.eventos, fontes.notas, fontes.lancamentos, fontes.contas, fontes.habitos, fontes.baralhos, fontes.cards, h) {
        value = withContext(Dispatchers.Default) { BuscaRegras.indice(fontes, h, mv.oculto.value) }
    }
    val achados by produceState(emptyMap<Grupo, List<BuscaRegras.Achado>>(), indice, texto) { val i = indice ?: return@produceState; value = withContext(Dispatchers.Default) { BuscaRegras.achar(i, texto) } }

    fun ir(area: Area, a: String = "") { teclado?.hide(); nav.ir(area, a) }
    fun abrir(a: BuscaRegras.Achado) { guardar(BuscaRegras.comRecente(recentes, texto)); ir(a.tipo.area, a.arg) }
    fun criarTarefa(t: TarefaRapida) {
        val id = novoId()
        mv.criar("tasks", objeto("id" to id, "title" to t.titulo, "due" to t.prazo, "prio" to t.prioridade, "done" to false))
        teclado?.hide(); nav.voltar()
        mv.avisar(data(t.prazo)?.let { "Tarefa criada (${relativa(it, h)})" } ?: "Tarefa criada", "Desfazer") { mv.mudarItens("tasks") { l -> l.filter { it.id != id } } }
    }
    val criar = listOf(
        Acao("Nova tarefa", Icone.plus) { ir(Area.TAREFAS, "nova") }, Acao("Novo compromisso", Icone.plus) { ir(Area.AGENDA, "novo") }, Acao("Novo lançamento", Icone.plus) { ir(Area.FINANCAS, "novo") },
        Acao("Nova nota", Icone.plus) { ir(Area.NOTAS, "novo") }, Acao("Novo hábito", Icone.plus) { ir(Area.HABITOS, "novo") },
    )
    val areas = Area.entries.filter { it != Area.MAIS && it != Area.BUSCA }.map { a -> Acao(a.nome, a.icone) { ir(a) } }
    val outras = listOf(Acao("Sincronizar agora", Icone.sync) {
        teclado?.hide(); mv.avisar("Sincronizando"); mv.escopo.launch { val ok = withContext(Dispatchers.IO) { mv.rodarSincronia() }; mv.google.atualizar(true); mv.avisar(if (ok) "Tudo sincronizado" else "Sem conexão. O que você mudou está guardado aqui.") }
    })

    val foco = remember { FocusRequester() }
    var focou by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!focou) { foco.requestFocus(); delay(80); teclado?.show(); focou = true } }

    // o resultado chega depois da letra e entra em cima: sem isto a lista ficaria parada no grupo que já aparecia
    val lista = rememberLazyListState()
    LaunchedEffect(texto, achados) { lista.scrollToItem(0) }

    Column(Modifier.fillMaxSize()) {
        BarraTela("BUSCAR.EXE", true)
        Row(Modifier.fillMaxWidth().telaTerminal().naPagina().padding(start = 14.dp, end = 4.dp).heightIn(min = 56.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            T("C:\\HUB>", estilo = Letra.terminal.copy(shadow = brilho(Cor.ciano)), cor = Cor.ciano)
            BasicTextField(texto, { texto = it; aberto = "" }, Modifier.weight(1f).focusRequester(foco).semantics { contentDescription = "Buscar ou criar" }, textStyle = Letra.terminal.copy(color = Cor.ciano), singleLine = true, cursorBrush = SolidColor(Cor.ciano),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Search), keyboardActions = KeyboardActions { teclado?.hide() }) { dentro ->
                Box(Modifier.heightIn(min = 48.dp), Alignment.CenterStart) { if (texto.isEmpty()) T("Buscar ou criar", estilo = Letra.terminal, cor = Cor.azulClaro, linhas = 1); dentro() }
            }
            if (texto.isNotEmpty()) BotaoIcone(Icone.x, "Limpar a busca", { texto = ""; foco.requestFocus(); teclado?.show() }, cor = Cor.ciano)
        }
        Box(Modifier.weight(1f)) { ComMargemDePagina { m -> LazyColumn(Modifier.fillMaxSize().background(Cor.janela).imePadding(), lista, contentPadding = PaddingValues(start = 14.dp + m, end = 14.dp + m, top = 6.dp, bottom = 20.dp)) {
            fun grupo(nome: String, l: List<Acao>) { if (l.isNotEmpty()) item(key = "s:$nome") { Column(Modifier.padding(top = 6.dp)) { Secao(nome); l.forEachIndexed { i, a -> LinhaBusca(a.nome, a.icone, a.detalhe, i == l.lastIndex, a.fazer) } } } }
            if (texto.isBlank()) {
                if (recentes.isNotEmpty()) item(key = "recentes") {
                    Column {
                        Secao("Recentes", acao = "Limpar") { guardar(emptyList()) }
                        recentes.forEachIndexed { i, r -> Linha(onClick = { texto = r }, ultima = i == recentes.lastIndex) { T(r, Modifier.weight(1f).padding(vertical = 10.dp), linhas = 1); BotaoIcone(Icone.x, "Tirar $r das recentes", { guardar(recentes - r) }, cor = Cor.apagado, tamanho = 12.dp) } }
                    }
                }
                grupo("Criar", criar); grupo("Áreas", areas); grupo("Conta", outras)
            } else {
                for ((g, l) in achados) item(key = g.name) {
                    val todos = aberto == g.name; val v = if (todos) l.take(100) else l.take(4)
                    Column(Modifier.padding(top = 6.dp)) {
                        Secao(g.titulo, acao = if (l.size <= 4) null else if (todos) "Menos" else "Mais") { aberto = if (todos) "" else g.name }
                        v.forEachIndexed { i, a -> LinhaBusca(a.titulo, g.area.icone, a.detalhe, i == v.lastIndex) { abrir(a) } }
                    }
                }
                val q = norm(texto.trim())
                grupo("Comandos e áreas", (criar.filter { it.nome != "Nova nota" && it.nome != "Novo lançamento" } + areas + outras).filter { q in norm(it.nome) }.take(5))
                val t = lerTarefaRapida(texto, h); val s = texto.trim()
                val prazo = listOfNotNull(data(t.prazo)?.let { relativa(it, h) }, if (t.prioridade == 1) "alta" else if (t.prioridade == 3) "baixa" else null).joinToString(" · ")
                val e = AgendaRegras.lerTexto(texto, h)
                grupo("Criar", listOf(
                    Acao("Tarefa “${t.titulo}”", Icone.check, prazo) { criarTarefa(t) },
                    Acao("Compromisso “${e.titulo}”", Icone.cal, listOf(e.dia?.let { relativa(it, h) } ?: "", e.hora).filter { it.isNotEmpty() }.joinToString(" · ")) { ir(Area.AGENDA, "novo:$s") },
                    Acao("Nova nota", Icone.note) { ir(Area.NOTAS, "novo") }, Acao("Novo lançamento", Icone.coin) { ir(Area.FINANCAS, "novo") },
                ))
            }
        } } }
    }
}

private fun lerRecentes(s: String?): List<String> = s?.let { runCatching { lerJson(it).lista() }.getOrNull() }.orEmpty().mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }

@Composable private fun LinhaBusca(texto: String, icone: Icone, detalhe: String, ultima: Boolean, abrir: () -> Unit) = Linha(onClick = abrir, ultima = ultima) {
    Box(Modifier.size(28.dp), Alignment.Center) { if (icone == Icone.voice) Rami(Humor.neutra, 24.dp) else Pixel(icone, 16.dp, Cor.azul) }
    T(texto, Modifier.weight(1f).padding(vertical = 10.dp), linhas = 2)
    if (detalhe.isNotEmpty()) T(detalhe, estilo = Letra.miudo, cor = Cor.apagado, linhas = 1)
}
