package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Estatísticas de estudo e o ajuste do FSRS às suas respostas. */
@Composable internal fun TelaNumerosEstudo() {
    val guarda = guardaEstudos(); val dia = diaDeEstudo(); val decks = itens("decks"); val dDecks = doc("decks"); val dCards = doc("cards"); val dRev = doc("revlog"); val dHist = doc("hist")
    var periodo by rememberSaveable { mutableStateOf("30") }; var baralho by rememberSaveable { mutableStateOf("") }; var folha by rememberSaveable { mutableStateOf("") }
    val so = baralho.takeIf { b -> decks.any { it.id == b } } ?: ""
    val r by produceState<NumerosEstudo?>(null, dDecks, dCards, dRev, dHist, periodo, so, dia) { value = withContext(Dispatchers.Default) { guarda.dados().let { numerosDeEstudo(it.decks, it.cards, it.revlog, it.hist, periodo, so, System.currentTimeMillis()) } } }
    Tela(Area.ESTUDOS) {
        item(contentType = FAIXA_TODA) { AbasEstudos("estatisticas") { folha = "menu" } }
        val x = r
        if (x == null) { item { Carregando(cor = Cor.azulClaro) }; return@Tela }
        item {
            Janela("RESUMO.LOG") {
                Opcoes(PERIODOS_ESTUDO, periodo) { periodo = it }
                if (decks.size > 1) Escolher("Baralho", so, listOf("" to "Todos os baralhos") + decks.sortedBy { norm(it.txt("name")) }.map { it.id to it.txt("name") }) { baralho = it }
                if (x.respostas > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.Bottom) { T(porcentoEstudo(x.acertosRevisao ?: x.acertos), estilo = Letra.numero); T(if (x.acertosRevisao != null) "de acertos nas revisões" else "de acertos", Modifier.weight(1f).padding(bottom = 4.dp), cor = Cor.apagado) }
                        Barra((x.acertosRevisao ?: x.acertos ?: 0.0).toFloat())
                    }
                    for (par in x.quadros.drop(1).chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((n, v) in par) QuadroEstudo(v, n, Modifier.weight(1f)); if (par.size == 1) QuadroEstudo(x.quadros[0].second, x.quadros[0].first, Modifier.weight(1f)) }
                }
                T(x.fala)
            }
        }
        if (x.respostas > 0) {
            if (x.pontos.size > 1) item { Janela("ACERTOS.LOG") { GraficoAcertos(x.pontos, x.meta) } }
            item {
                Janela("RESPOSTAS.LOG") {
                    GraficoBarras(x.porTempo, x.eixo, "Respostas por ${x.unidade}")
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) { listOf("Novos", "Aprendendo", "Revisões").forEachIndexed { i, n -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).background(CORES_ESTUDO[i]).border(1.dp, Color.Black)); T(n, estilo = Letra.miudo) } } }
                }
            }
            item {
                val total = maxOf(1, x.botoes.sum())
                Janela("BOTOES.LOG") { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { NOTAS_RESPOSTA.forEachIndexed { i, n -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { T(n, Modifier.width(56.dp)); Barra(x.botoes[i] / total.toFloat(), Modifier.weight(1f), if (i == 0) Cor.ambarEscuro else Cor.azul); T("${Math.round(x.botoes[i] * 100.0 / total)}%", Modifier.width(38.dp), alinhar = androidx.compose.ui.text.style.TextAlign.End) } } } }
            }
        }
        if (x.baralhos.isNotEmpty()) item {
            Janela("BARALHOS.LOG") { Column { x.baralhos.forEachIndexed { i, b -> Linha(onClick = { baralho = b.id }, ultima = i == x.baralhos.lastIndex) { T(b.nome, Modifier.weight(1f).padding(vertical = 10.dp), linhas = 2); T(porcentoEstudo(b.acertos), linhas = 1); T(tempoEstudo(b.ms), estilo = Letra.miudo, cor = Cor.apagado, linhas = 1) } } } }
        }
        if (x.intervalos.any { it.total > 0 }) item { Janela("INTERVALOS.LOG") { GraficoBarras(x.intervalos, listOf("1 dia", "1 a 3 meses", "1 ano ou mais"), "Cards em revisão por intervalo") } }
        if (x.dificuldade.any { it.total > 0 }) item { Janela("DIFICULDADE.LOG") { GraficoBarras(x.dificuldade, listOf("fácil", "difícil"), "Cards por dificuldade") } }
        if (x.idade.any { it.second != "—" }) item { Janela("MEMORIA.LOG") { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((n, v) in x.idade) QuadroEstudo(v, n.removePrefix("Cards ").replaceFirstChar { it.uppercase() }, Modifier.weight(1f)) } } }
        x.horas?.let { h -> item { Janela("HORARIO.LOG") { GraficoBarras(h, listOf("0h", "6h", "12h", "18h", "23h"), "Respostas por hora do dia"); x.melhorHora?.let { T(it) } } } }
        if (x.dificeis.isNotEmpty()) item {
            Janela("DIFICEIS.LOG") { Column { x.dificeis.forEachIndexed { i, c -> Linha(onClick = { folha = "card:${c.nota}" }, ultima = i == x.dificeis.lastIndex) { T(c.frente.ifEmpty { "Sem frente" }, Modifier.weight(1f), linhas = 1); T(if (c.esquecido > 0) "esqueceu ${c.esquecido}×" else "${c.dificuldade}% difícil", estilo = Letra.miudo, cor = Cor.apagado, linhas = 1) } } } }
        }
        item { AjusteFsrsJanela() }
    }
    FolhasEstudo(folha, { folha = it })
}

@Composable private fun QuadroEstudo(valor: String, legenda: String, modifier: Modifier) = Column(modifier.background(Cor.campo).border(1.dp, Cor.lilas).padding(horizontal = 8.dp, vertical = 7.dp)) { T(valor, estilo = Letra.barra.copy(fontSize = Letra.barra.fontSize * 1.15f, lineHeight = Letra.barra.lineHeight * 1.2f), linhas = 1); T(legenda, estilo = Letra.miudo, cor = Cor.apagado, linhas = 1) }

/** Os pesos do FSRS: padrão, ajustando ou ajustados às suas respostas. */
@Composable private fun AjusteFsrsJanela() {
    val guarda = guardaEstudos(); val dHist = doc("hist"); val hist = itens("hist"); val andando by guarda.ajuste.collectAsState(); val inf = remember(hist) { ajusteDe(hist) }
    val m by produceState<Int?>(null, dHist) { value = withContext(Dispatchers.Default) { juntarHistorico(guarda.dados().hist).m } }
    val q = m ?: return
    Janela("AJUSTE.FSRS") {
        val p = andando
        if (p != null) { T("Ajustando com $q ${plural(q, "revisão", "revisões")}"); Barra(p, descricao = "Ajuste em andamento") }
        else if (inf != null) {
            T("Pesos ajustados em ${dataComAno(diaDe(inf.longo("at")))} com ${inf.int("n")} ${plural(inf.int("n"), "revisão", "revisões")}.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { QuadroEstudo("${virgula((inf.num("e0") ?: 0.0) * 100)}%", "Erro padrão", Modifier.weight(1f)); QuadroEstudo("${virgula((inf.num("e1") ?: 0.0) * 100)}%", "Erro ajustado", Modifier.weight(1f)) }
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Botao("Ajustar de novo", guarda::ajustar, tipo = Tipo.PRINCIPAL, ligado = q >= MINIMO_AJUSTE); Botao("Voltar ao padrão", guarda::pesosPadrao) }
        } else if (q < MINIMO_AJUSTE) { T("Faltam ${MINIMO_AJUSTE - q} ${plural(MINIMO_AJUSTE - q, "revisão", "revisões")} para ajustar os intervalos ao seu ritmo."); Barra(q / MINIMO_AJUSTE.toFloat(), descricao = "$q de $MINIMO_AJUSTE revisões") }
        else { T("$q revisões guardadas: dá para ajustar os intervalos ao seu ritmo."); BotaoLargo("Ajustar agora", guarda::ajustar) }
    }
}
