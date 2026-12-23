package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Estudos. arg: "" visão geral; "cards" ou "cards:<baralho>"; "estatisticas"; "baralho:<id>"; "sessao:<id ou todos>[:<dias a adiantar>]";
 * "novo" cria card; "card:<id>" abre um card (busca).
 */
@Composable fun TelaEstudos(arg: String) {
    val tipo = arg.substringBefore(':'); val id = arg.substringAfter(':', "")
    when (tipo) {
        "sessao" -> TelaSessaoEstudo(id.substringBefore(':'), id.substringAfter(':', "").toIntOrNull() ?: 0)
        "baralho" -> TelaCards(id, dentro = true)
        "cards" -> TelaCards(id, dentro = false)
        "estatisticas" -> TelaNumerosEstudo()
        else -> VisaoGeral(if (tipo == "novo") "card" else if (tipo == "card") arg else "")
    }
}

internal class LinhaResumo(val id: String, val nome: String, val conta: ContaHoje)
internal class ResumoEstudos(val baralhos: List<LinhaResumo>, val conta: ContaHoje, val minutos: Int, val amanha: Int, val temCards: Boolean)
private fun resumir(d: DadosEstudo): ResumoEstudos {
    val agora = System.currentTimeMillis()
    val l = d.decks.map { LinhaResumo(it.id, it.txt("name"), filaDe(listOf(it.id), d.decks, d.cards, agora).conta) }.sortedWith(compareBy({ it.conta.total == 0 }, { norm(it.nome) }))
    val c = l.fold(ContaHoje(0, 0, 0)) { a, b -> a + b.conta }
    return ResumoEstudos(l, c, maxOf(1, Math.ceil(c.total * segundosPorCard(d.revlog, diaEstudo(agora)) / 60).toInt()), paraAmanha(d.decks.map { it.id }, d.cards, agora), d.cards.isNotEmpty())
}

/** As abas da área e o menu, no alto da página. */
@Composable internal fun AbasEstudos(atual: String, menu: () -> Unit) {
    val nav = LocalNav.current
    fun ir(a: String) {
        if (a == atual) return
        val antes = nav.pilha.getOrNull(nav.pilha.lastIndex - 1)
        if (a.isEmpty() && antes == Rota(Area.ESTUDOS)) nav.voltar() else if (atual.isEmpty()) nav.ir(Area.ESTUDOS, a) else nav.trocar(Area.ESTUDOS, a)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) { for ((v, n) in listOf("" to "Visão geral", "cards" to "Cards", "estatisticas" to "Estatísticas")) Opcao(n, v == atual, { ir(v) }) }
        Botao(null, menu, icone = Icone.dots, descricao = "Mais opções", altura = 34.dp)
    }
}

@Composable private fun VisaoGeral(inicial: String) {
    val guarda = guardaEstudos(); val nav = LocalNav.current; val dia = diaDeEstudo()
    val decks = doc("decks"); val cards = doc("cards"); val revlog = doc("revlog")
    val r by produceState(guarda.resumo, decks, cards, revlog, dia) { value = withContext(Dispatchers.Default) { resumir(guarda.dados()) }.also { guarda.resumo = it } }
    var folha by rememberSaveable { mutableStateOf(inicial) }
    val semBaralho = r?.baralhos.isNullOrEmpty()
    Tela(Area.ESTUDOS, aoCriar = { folha = if (semBaralho) "opcoes" else "card" }, criarDescricao = if (semBaralho) "Novo baralho" else "Novo card") {
        val x = r
        if (x == null) { item { Carregando(cor = Cor.azulClaro) }; return@Tela }
        item(contentType = FAIXA_TODA) { AbasEstudos("") { folha = "menu" } }
        if (semBaralho) {
            item {
                Janela("ESTUDOS.FSRS") {
                    T("Cards de pergunta e resposta que voltam na hora certa.", cor = Cor.apagado)
                    BotaoLargo("Criar o primeiro baralho", { folha = "opcoes" }, icone = Icone.plus)
                    BotaoLargo("Criar baralho de exemplo", { criarExemplo(guarda) }, tipo = Tipo.NORMAL, icone = Icone.cards)
                    BotaoLargo("Importar lista", { folha = "importar" }, tipo = Tipo.NORMAL, icone = Icone.import)
                }
            }
            return@Tela
        }
        item {
            Janela("HOJE.FSRS") {
                if (!x.temCards) { T("Os baralhos ainda não têm cards."); BotaoLargo("Adicionar card", { folha = "card" }, icone = Icone.plus) }
                else if (x.conta.total > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Quadro("${x.conta.novos}", "Novos", Modifier.weight(1f)); Quadro("${x.conta.aprendendo}", "Aprendendo", Modifier.weight(1.3f)); Quadro("${x.conta.revisoes}", "Revisões", Modifier.weight(1.1f))
                    }
                    BotaoLargo("Estudar agora · ${x.minutos} min", { nav.ir(Area.ESTUDOS, "sessao:todos") }, icone = Icone.cards)
                } else {
                    T(if (x.amanha > 0) "Tudo em dia. Próxima revisão amanhã." else "Tudo em dia por hoje.")
                    BotaoLargo("Estudar mais", { folha = "mais:todos" }, tipo = Tipo.NORMAL)
                }
            }
        }
        item {
            Janela("BARALHOS.DIR", espaco = 6.dp) {
                Column {
                    x.baralhos.forEachIndexed { i, b ->
                        key(b.id) {
                            Linha(onClick = { nav.ir(Area.ESTUDOS, "baralho:${b.id}") }, aoSegurar = { folha = "baralho:${b.id}" }, ultima = i == x.baralhos.lastIndex) {
                                T(b.nome, Modifier.weight(1f).padding(vertical = 10.dp), linhas = 2)
                                if (b.conta.total == 0) T("em dia", estilo = Letra.miudo, cor = Cor.apagado) else ContasHoje(b.conta)
                            }
                        }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Botao("Novo baralho", { folha = "opcoes" }, icone = Icone.plus); Botao("Importar", { folha = "importar" }, icone = Icone.import) }
            }
        }
    }
    FolhasEstudo(folha, { folha = it })
}

/** Novos em azul, aprendendo em âmbar e revisões sem cor; o que é zero não aparece. */
@Composable internal fun ContasHoje(c: ContaHoje) = Row(Modifier.leitura("${c.novos} novos, ${c.aprendendo} aprendendo, ${c.revisoes} para revisar"), Arrangement.spacedBy(4.dp)) {
    if (c.novos > 0) Etiqueta("${c.novos}", fundo = Cor.azul)
    if (c.aprendendo > 0) Etiqueta("${c.aprendendo}", fundo = Cor.ambar)
    if (c.revisoes > 0) Etiqueta("${c.revisoes}")
}

private val EXEMPLO = listOf(
    Triple("r", "to look forward to", "estar ansioso por (algo bom)"), Triple("r", "to figure out", "descobrir, entender"), Triple("r", "to run out of", "ficar sem (acabar o estoque de)"),
    Triple("r", "to get along with", "dar-se bem com"), Triple("r", "to give up", "desistir"), Triple("r", "to catch up", "colocar em dia; alcançar"),
    Triple("b", "I miss you.", "Estou com saudade de você."), Triple("b", "Actually, I was just leaving.", "**Na verdade**, eu já estava saindo.\n*Actually* = na verdade (não é “atualmente”, que é *currently*)."),
    Triple("y", "Past tense of *go*", "went"), Triple("y", "Past tense of *buy*", "bought"), Triple("y", "Past participle of *write*", "written"),
    Triple("c", "I {{c1::have been}} working here {{c2::since}} 2020.", "Present perfect continuous; *since* + o ponto em que começou."), Triple("c", "She is good {{c1::at}} math.", "Depois de *good* e *bad* vem *at*."),
    Triple("c", "We are looking forward {{c1::to seeing::to + verbo}} you.", "Depois de *look forward to* o verbo vem com -ing."),
)
/** Um baralho com os quatro tipos de card, igual ao do app web. */
internal fun criarExemplo(guarda: GuardaEstudos) {
    val agora = System.currentTimeMillis()
    val b = objeto("id" to novoId(), "name" to "Exemplo: inglês do dia a dia", "icon" to "idioma", "color" to "azure", "desc" to "Um baralho para conhecer os tipos de card. Pode apagar quando quiser.", "opt" to mapOf("tts" to "en-US"), "cr" to agora)
    val notas = EXEMPLO.mapIndexed { i, (t, f, v) -> comCards(objeto("id" to novoId(), "deck" to b.id, "t" to t, "f" to f, "b" to v, "tags" to listOf("exemplo"), "cr" to agora + i)) }
    guarda.gravarComVolta(listOf(Mudanca("decks", b.id, null, null, b)) + notas.map { Mudanca("cards", it.id, null, null, it) }, "Baralho de exemplo criado")
}
