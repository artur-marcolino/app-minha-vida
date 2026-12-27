package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

private val FILTROS = listOf("" to "Todos", "novo" to "Novos", "apr" to "Aprendendo", "hoje" to "Para hoje", "marca" to "Marcados", "susp" to "Suspensos", "dif" to "Difíceis")

/** Uma linha da lista, já com tudo o que a busca e o desenho precisam. */
private class LinhaCard(val n: JsonObject, val busca: String, val frente: String, val quando: String, val tags: List<String>)
private fun prepararLinhas(cards: List<JsonObject>, baralho: String, agora: Long) = cards.filter { baralho.isEmpty() || it.txt("deck") == baralho }.sortedByDescending { it.longo("cr") }.map { n ->
    val t = textosDe(n["tags"]); val f = semMarcas(n.txt("f"))
    LinhaCard(n, norm(f + " " + semMarcas(n.txt("b")) + " " + t.joinToString(" ")), encurtarTexto(f, 120).ifEmpty { "Sem frente" }, situacaoDaNota(n, agora), t)
}
private fun passa(n: JsonObject, f: String, fim: Long): Boolean = when (f) {
    "novo" -> n.cards.any { !it.sim("susp") && it.int("st") == 0 }
    "apr" -> n.cards.any { !it.sim("susp") && (it.int("st") == 1 || it.int("st") == 3) }
    "hoje" -> n.cards.any { !it.sim("susp") && it.int("st") != 0 && it.longo("due") < fim }
    "marca" -> n.sim("fl")
    "susp" -> n.cards.any { it.sim("susp") }
    "dif" -> n.cards.any { it.sim("leech") }
    else -> true
}
private class ResultadoCards(val linhas: List<LinhaCard>, val tags: List<String>, val vazio: Boolean, val proxima: String, val conta: ContaHoje)

/** Todos os cards, ou os de um baralho aberto (dentro = true): busca, filtro e a lista. */
@Composable internal fun TelaCards(baralho: String, dentro: Boolean) {
    val guarda = guardaEstudos(); val nav = LocalNav.current; val dia = diaDeEstudo(); val decks = itens("decks"); val dDecks = doc("decks"); val dCards = doc("cards")
    val b = decks.find { it.id == baralho }; var visto by remember { mutableStateOf(false) }
    if (b != null) SideEffect { visto = true }
    if (dentro && b == null && (visto || dDecks != null)) LaunchedEffect(Unit) { nav.voltar() } // o baralho foi apagado
    var folha by rememberSaveable { mutableStateOf("") }; var filtrar by rememberSaveable { mutableStateOf(false) }
    var busca by rememberSaveable { mutableStateOf("") }; var filtro by rememberSaveable { mutableStateOf("") }; var tag by rememberSaveable { mutableStateOf("") }; var so by rememberSaveable { mutableStateOf(if (dentro) "" else baralho) }
    val alvo = if (dentro) baralho else so
    val linhas by produceState<List<LinhaCard>?>(null, dCards, alvo, dia) { value = withContext(Dispatchers.Default) { prepararLinhas(guarda.dados().cards, alvo, System.currentTimeMillis()) } }
    val r by produceState<ResultadoCards?>(null, linhas, dDecks, busca, filtro, tag) {
        val l = linhas ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val agora = System.currentTimeMillis(); val fim = inicioDoDia(diaEstudo(agora).plusDays(1)); val q = norm(busca).trim(); val d = guarda.dados()
            val conta = if (dentro) filaDe(listOf(baralho), d.decks, d.cards, agora).conta else ContaHoje(0, 0, 0)
            ResultadoCards(l.filter { (q.isEmpty() || q in it.busca) && (tag.isEmpty() || tag in it.tags) && passa(it.n, filtro, fim) }, l.flatMap { it.tags }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(30).map { it.key }.sortedBy(::norm), l.isEmpty(), if (dentro) proximaRevisao(l.map { it.n }, conta, agora) else "", conta)
        }
    }
    val lista = rememberLazyListState(); var topo by rememberSaveable { mutableIntStateOf(nav.topo) }
    LaunchedEffect(nav.topo) { if (nav.topo != topo) { topo = nav.topo; lista.animateScrollToItem(0) } }
    Column(Modifier.fillMaxSize()) {
        BarraTela(b?.takeIf { dentro }?.txt("name") ?: "工房 · Estudos", dentro) { if (dentro) BotaoIcone(Icone.dots, "Opções do baralho", { folha = "baralho:$baralho" }, tamanho = 20.dp); BotaoIcone(Icone.search, "Buscar ou criar", { nav.ir(Area.BUSCA) }, tamanho = 20.dp) }
        Box(Modifier.weight(1f)) {
            ComMargemDePagina { m -> LazyColumn(Modifier.fillMaxSize().imePadding(), lista, PaddingValues(start = 12.dp + m, top = 14.dp, end = 12.dp + m, bottom = 84.dp)) {
                val x = r
                if (!dentro) item { AbasEstudos("cards") { folha = "menu" }; Spacer(Modifier.height(14.dp)) }
                else if (x != null && !x.vazio) item {
                    Janela("HOJE.FSRS") {
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { T(x.proxima, Modifier.weight(1f)); if (x.conta.total > 0) ContasHoje(x.conta) }
                        if (x.conta.total > 0) BotaoLargo("Estudar", { nav.ir(Area.ESTUDOS, "sessao:$baralho") }, icone = Icone.cards) else BotaoLargo("Estudar mais", { folha = "mais:$baralho" }, tipo = Tipo.NORMAL)
                    }
                    Spacer(Modifier.height(14.dp))
                }
                item {
                    Column(Modifier.fatia(Fatia.TOPO).padding(top = 2.dp)) {
                        Box(Modifier.fillMaxWidth().background(Cor.azul).heightIn(min = 34.dp).padding(horizontal = 10.dp), Alignment.CenterStart) { T("CARDS.DIR", Modifier.semantics { heading() }, Letra.barra, Color.White, 1) }
                        Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            Campo(busca, { busca = it }, Modifier.weight(1f), dica = "Buscar nos cards", teclado = KeyboardOptions(imeAction = ImeAction.Search))
                            if (busca.isNotEmpty()) Botao(null, { busca = "" }, icone = Icone.x, descricao = "Limpar busca", altura = 46.dp) else Botao(null, { filtrar = true }, icone = Icone.tune, descricao = "Filtrar", altura = 46.dp)
                        }
                        if (filtro.isNotEmpty() || tag.isNotEmpty() || (!dentro && so.isNotEmpty())) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp)) {
                            if (!dentro && so.isNotEmpty()) FiltroAtivo(decks.find { it.id == so }?.txt("name") ?: "", { so = "" }); if (filtro.isNotEmpty()) FiltroAtivo(FILTROS.first { it.first == filtro }.second, { filtro = "" }); if (tag.isNotEmpty()) FiltroAtivo("#$tag", { tag = "" })
                        } else Spacer(Modifier.height(6.dp))
                    }
                }
                if (x == null) item { Box(Modifier.fatia(Fatia.MEIO)) { Carregando() } }
                else if (x.linhas.isEmpty()) item {
                    Column(Modifier.fatia(Fatia.MEIO).padding(horizontal = 12.dp, vertical = 10.dp)) {
                        if (x.vazio) Vazio("Nenhum card ainda", "Escreva a pergunta e a resposta, ou importe uma lista.", "Adicionar card") { folha = if (dentro) "novo:$baralho" else "card" } else T("Nenhum card combina com isso.", cor = Cor.apagado)
                    }
                }
                else items(x.linhas.size, { x.linhas[it].n.id }, { 1 }) { i ->
                    val l = x.linhas[i]
                    Box(Modifier.fatia(Fatia.MEIO).padding(horizontal = 10.dp)) {
                        Linha(onClick = { folha = "card:${l.n.id}" }, aoSegurar = { folha = "detalhes:${l.n.id}" }, ultima = i == x.linhas.lastIndex) {
                            if (l.n.sim("fl")) Pixel(Icone.star, 14.dp, Cor.azul, descricao = "marcado")
                            T(l.frente, Modifier.weight(1f), linhas = 1); T(l.quando, estilo = Letra.miudo, cor = Cor.apagado, linhas = 1)
                        }
                    }
                }
                item { Box(Modifier.fatia(Fatia.PE).height(8.dp)) }
            } }
            Box(Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 14.dp).size(54.dp).sombraDura(4.dp).background(Cor.azul).relevo(claro = Cor.azulClaro, escuro = Color.Black).clickable(role = Role.Button) { folha = if (dentro) "novo:$baralho" else if (so.isNotEmpty()) "novo:$so" else "card" }.semantics { contentDescription = "Novo card" }, Alignment.Center) { Pixel(Icone.plus, 24.dp, Color.White) }
        }
    }
    if (filtrar) Folha("FILTRAR", { filtrar = false }, botoes = { Botao("Limpar", { filtro = ""; tag = ""; if (!dentro) so = "" }); Spacer(Modifier.weight(1f)); Botao("Ver cards", { filtrar = false }, tipo = Tipo.PRINCIPAL) }) {
        Column { T("Situação", estilo = Letra.miudo, cor = Cor.apagado); Opcoes(FILTROS, filtro) { filtro = it } }
        if (!dentro && decks.size > 1) Escolher("Baralho", so, listOf("" to "Todos os baralhos") + decks.sortedBy { norm(it.txt("name")) }.map { it.id to it.txt("name") }) { so = it; tag = "" }
        r?.tags?.takeIf { it.isNotEmpty() }?.let { l -> Column { T("Etiqueta", estilo = Letra.miudo, cor = Cor.apagado); Opcoes(l.map { it to it }, tag) { tag = if (it == tag) "" else it } } }
    }
    FolhasEstudo(folha, { folha = it })
}

@Composable private fun FiltroAtivo(texto: String, tirar: () -> Unit) = Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Tirar o filtro", onClick = tirar), Alignment.Center) {
    Row(Modifier.background(Cor.azul).relevo(true).heightIn(min = 30.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(texto, estilo = Letra.rotulo, cor = Color.White, linhas = 1); Pixel(Icone.x, 12.dp, Color.White) }
}
