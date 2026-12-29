package app.minhavida.novo.chat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonPrimitive

private const val CHAVE = "busca.recentes"
/** Um campo só: acha em tudo, perto do polegar, e cria a partir do que foi escrito. */
@Composable internal fun TelaBusca(t: TelaViva) {
    val cs = Conversas.de(LocalContext.current); val mv = LocalMv.current; val c = t.casca; val foco = LocalFocusManager.current; val hoje = hojeAgora(); val teclado = alvoDoTeclado()
    var recentes by remember { mutableStateOf(mv.prefs.getString(CHAVE, null)?.let { runCatching { lerJson(it).lista() }.getOrNull() }.orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }) }; fun guardar(l: List<String>) { recentes = l; mv.prefs.edit().putString(CHAVE, json(l).toString()).apply() }
    t.UsaCaixa(Caixa("Procurar em tudo", simples = true)); LaunchedEffect(Unit) { snapshotFlow { t.assentada }.first { it }; repeat(40) { if (t.lugarDoCampo() == null) withFrameNanos { } }; t.focaCaixa() }; LaunchedEffect(cs) { cs.carregarLista() }
    val q by remember { derivedStateOf { t.escrito.text.toString().trim() } }
    val achados by produceState(emptyList<Achado>(), q, cs.lista, c.areas) { value = if (q.isEmpty()) emptyList() else withContext(CONTAS) { val n = norm(q)
        val telas = c.areas.filter { it.icone != null && it.construida }.map { a -> Achado(a.icone!!, a.nome, "Abrir") { it.trocar(a.inicio) } } + listOf(Achado(Icone.chatsCircle, "Conversas", "Abrir") { it.trocar("chat/conversas") }, Achado(Icone.usersThree, "Agentes", "Abrir") { it.trocar("chat/agentes") }, Achado(Icone.gauge, "Planos e uso", "Abrir") { it.trocar("chat/planos") }, Achado(Icone.gearSix, "Ajustes", "Abrir") { it.trocar("chat/ajustes") })
        (cs.lista.orEmpty().filter { norm(it.titulo).contains(n) }.take(4).map { x -> Achado(Icone.chatCircle, x.titulo, "Conversa", quandoConversa(x.quando, hoje)) { it.ir("chat/conversa", "id" to x.id) } } + c.areas.filter { it.construida }.flatMap { it.busca?.invoke(q).orEmpty().take(4) } + telas.filter { norm(it.titulo).contains(n) }).take(7) } }
    val rola = rememberScrollState(); LaunchedEffect(q, achados, teclado) { rola.scrollTo(rola.maxValue) }
    Box(Modifier.fillMaxSize().imePadding().padding(bottom = rodape() + 76.dp, top = topoDaTela() + 62.dp), Alignment.BottomCenter) { Column(Modifier.fillMaxWidth().verticalScroll(rola).padding(horizontal = 24.dp)) {
        if (q.isEmpty()) { if (recentes.isEmpty()) T("Conversas" + c.areas.filter { it.construida && it.busca != null }.joinToString("") { ", " + it.nome.lowercase(PT) } + " e as telas do app.", Modifier.padding(bottom = 12.dp), cor = Cor.t2)
            else { Row(verticalAlignment = Alignment.CenterVertically) { S("Procurados há pouco", Modifier.weight(1f), estilo = Letra.sForte); Box(Modifier.offset(x = 12.dp).toque { val g = recentes; guardar(emptyList()); c.aviso("Lista limpa", desfazer = { guardar(g) }) }.heightIn(min = 48.dp).padding(horizontal = 12.dp), Alignment.Center) { S("Limpar", cor = Cor.tx) } }
                for (r in recentes.take(4)) LinhaIc(r, icone = Icone.clockCounterClockwise) { t.escreve(r) } } }
        else {
            for (a in achados) key(a.titulo + a.apoio) { Row(Modifier.fillMaxWidth().toqueLinha { guardar(BuscaRegras.comRecente(recentes, q)); foco.clearFocus(); a.abrir(c) }.heightIn(min = 70.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Ic(a.icone, 24.dp, Cor.t2); Column(Modifier.weight(1f)) { T(marcado(a.titulo, q), linhas = 1); if (a.apoio.isNotEmpty()) S(a.apoio, linhas = 1) }; if (a.quando.isNotEmpty()) S(a.quando, linhas = 1) } }
            Row(Modifier.padding(top = 8.dp).fillMaxWidth().naoPuxaMenu().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Botao("Perguntar à Rami", { guardar(BuscaRegras.comRecente(recentes, q)); foco.clearFocus(); c.trocar("chat/inicio", "pede" to q) }, icone = Icone.chatCircle)
                for (a in c.areas.filter { it.construida && it.id in CRIAR }) Botao(CRIAR.getValue(a.id), { foco.clearFocus(); val x = q; c.trocar(a.inicio); mv.escopo.launch { delay(320); c.topo.escreve(x); c.topo.focaCaixa() } }, icone = a.icone)
            }
        }
    } }
}
private val CRIAR = mapOf("agenda" to "Marcar na Agenda", "financas" to "Lançar em Finanças", "notas" to "Anotar")
