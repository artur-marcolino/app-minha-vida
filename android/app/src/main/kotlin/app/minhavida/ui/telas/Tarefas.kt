package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

/** Uma lista só, por urgência. arg "nova" ou o id abre a folha direto (busca, notificação). */
@Composable fun TelaTarefas(arg: String) {
    val mv = LocalMv.current; val h = hojeAgora(); val iso = h.iso
    val todas = itens("tasks")
    var aberta by rememberSaveable { mutableStateOf(arg.ifEmpty { null }) }
    var feitas by rememberSaveable { mutableStateOf(false) }
    var limpar by remember { mutableStateOf(false) }
    var texto by rememberSaveable { mutableStateOf("") }
    val lida = remember(texto, h) { lerTarefaRapida(texto, h) }

    val pend = remember(todas) { todas.filter { !it.sim("done") }.sortedWith(compareBy({ it.txt("due").ifEmpty { "9999" } }, { it.int("prio", 2) })) }
    val prontas = remember(todas) { todas.filter { it.sim("done") }.sortedByDescending { it.txt("doneAt") } }
    val grupos = listOf("Atrasadas" to pend.filter { it.txt("due").isNotEmpty() && it.txt("due") < iso }, "Hoje" to pend.filter { it.txt("due") == iso }, "Próximos dias" to pend.filter { it.txt("due") > iso }, "Sem data" to pend.filter { it.txt("due").isEmpty() })

    fun adicionar() {
        if (lida.titulo.isEmpty()) return
        mv.criar("tasks", objeto("id" to novoId(), "title" to lida.titulo, "due" to lida.prazo, "prio" to lida.prioridade, "done" to false)); texto = ""
    }
    fun trazer() {
        val ids = grupos[0].second.associate { it.id to it.txt("due") }
        mv.mudarItens("tasks") { l -> l.map { if (it.id in ids) it.com("due" to iso) else it } }
        mv.avisar("Trazidas para hoje", "Desfazer") { mv.mudarItens("tasks") { l -> l.map { t -> ids[t.id]?.takeIf { t.txt("due") == iso }?.let { t.com("due" to it) } ?: t } } }
    }

    Tela(Area.TAREFAS, aoCriar = { aberta = "nova" }, criarDescricao = "Nova tarefa") {
        item {
            Janela("TAREFAS.TXT") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Campo(texto, { texto = it }, Modifier.weight(1f), dica = "Pagar boleto sexta", teclado = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), acoes = KeyboardActions { adicionar() })
                    Botao(null, ::adicionar, tipo = Tipo.PRINCIPAL, icone = Icone.plus, descricao = "Adicionar tarefa", ligado = texto.isNotBlank(), altura = 46.dp)
                }
                // o que o app entendeu do texto, antes de salvar
                if (lida.prazo.isNotEmpty() || lida.prioridade != 2 || lida.hora != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    data(lida.prazo)?.let { Etiqueta(relativa(it, h).let { r -> if (r == curta(it)) "${SEMANA[it.dow]}, $r" else r }, fundo = Cor.azul) }
                    if (lida.prioridade == 1) Etiqueta("alta", fundo = Cor.ambar) else if (lida.prioridade == 3) Etiqueta("baixa")
                    lida.hora?.let { Etiqueta(it) }
                }
                if (pend.isEmpty()) Vazio("Nada pendente", "Aproveite o respiro ou anote o próximo passo para não esquecer.", "Nova tarefa") { aberta = "nova" }
                for ((nome, l) in grupos) if (l.isNotEmpty()) Column {
                    val atraso = nome == "Atrasadas"
                    Secao(nome, aviso = atraso, acao = if (atraso) "Trazer para hoje" else null, aoTocar = ::trazer)
                    l.forEachIndexed { i, t -> key(t.id) { LinhaTarefa(t, h, i == l.lastIndex, { concluir(mv, t, it, h) }) { aberta = t.id } } }
                }
                if (prontas.isNotEmpty()) Column {
                    Secao("Concluídas", acao = if (feitas) "Ocultar" else "Mostrar") { feitas = !feitas }
                    if (feitas) {
                        prontas.forEachIndexed { i, t -> key(t.id) { LinhaTarefa(t, h, i == prontas.lastIndex, { concluir(mv, t, it, h) }) { aberta = t.id } } }
                        Botao("Limpar concluídas", { limpar = true }, icone = Icone.trash)
                    }
                }
            }
        }
    }
    aberta?.let { id -> todas.find { it.id == id }.let { t -> if (t != null || id == "nova") FolhaTarefa(t) { aberta = null } else LaunchedEffect(id) { aberta = null } } }
    if (limpar) Confirmar("Limpar as concluídas?", "${prontas.size} ${plural(prontas.size, "tarefa concluída sai", "tarefas concluídas saem")} da lista.", "Limpar", {
        limpar = false
        val fora = prontas.toList(); val ids = fora.map { it.id }.toSet()
        mv.mudarItens("tasks") { l -> l.filter { it.id !in ids } }
        mv.avisar("Concluídas apagadas", "Desfazer") { mv.mudarItens("tasks") { l -> l + fora.filter { f -> l.none { it.id == f.id } } } }
    }, { limpar = false })
}

fun concluir(mv: app.minhavida.dados.Mv, t: JsonObject, on: Boolean, h: LocalDate) {
    mv.editar("tasks", t.id) { if (on) it.com("done" to true, "doneAt" to h.iso) else it.com("done" to false, "doneAt" to null) }
    if (on) mv.avisar("Tarefa concluída", "Desfazer") { mv.editar("tasks", t.id) { if (it.txt("doneAt") == h.iso) it.com("done" to false, "doneAt" to null) else it } }
}

@Composable private fun LinhaTarefa(t: JsonObject, h: LocalDate, ultima: Boolean, aoMarcar: (Boolean) -> Unit, abrir: () -> Unit) {
    val feita = t.sim("done"); val due = data(t.txt("due"))
    val quando = when {
        feita -> data(t.txt("doneAt"))?.takeIf { it != h }?.let { relativa(it, h) }
        due == null || due == h -> null
        due < h -> diasAte(due, h).let { if (it == -1) "ontem" else "${-it} dias" }
        diasAte(due, h) == 1 -> "amanhã"
        diasAte(due, h) <= 6 -> "${SEMANA[due.dow].take(3)}, ${due.dayOfMonth}"
        else -> curta(due) + if (due.year != h.year) " ${due.year}" else ""
    }
    Linha(onClick = abrir, ultima = ultima) {
        Marca(feita, (if (feita) "Desmarcar " else "Concluir ") + t.txt("title"), aoMarcar, Modifier.offset((-10).dp), alta = t.int("prio") == 1)
        T(t.txt("title"), Modifier.weight(1f).offset((-14).dp).padding(vertical = 10.dp), cor = if (feita) Cor.apagado else Cor.texto, linhas = 3, riscado = feita)
        if (quando != null) { if (!feita && due != null && due < h) Etiqueta(quando, fundo = Cor.ambar) else T(quando, estilo = Letra.miudo, cor = Cor.apagado) }
    }
}

@Composable private fun FolhaTarefa(t: JsonObject?, fechar: () -> Unit) {
    val mv = LocalMv.current
    var titulo by rememberSaveable { mutableStateOf(t?.txt("title") ?: "") }
    var prazo by rememberSaveable { mutableStateOf(t?.txt("due") ?: "") }
    var prio by rememberSaveable { mutableIntStateOf(t?.int("prio", 2) ?: 2) }
    val mudou = titulo != (t?.txt("title") ?: "") || prazo != (t?.txt("due") ?: "") || prio != (t?.int("prio", 2) ?: 2)
    fun salvar() {
        val s = titulo.trim(); if (s.isEmpty()) return
        if (t == null) mv.criar("tasks", objeto("id" to novoId(), "title" to s, "due" to prazo, "prio" to prio, "done" to false))
        else mv.editar("tasks", t.id) { it.com("title" to s, "due" to prazo, "prio" to prio) }
        fechar()
    }
    Folha(if (t == null) "NOVA TAREFA" else "TAREFA", fechar, mudou, botoes = {
        if (t != null) Botao(null, { mv.apagar("tasks", t.id, "Tarefa apagada"); fechar() }, icone = Icone.trash, descricao = "Apagar tarefa")
        Spacer(Modifier.weight(1f)); Botao("Salvar", ::salvar, tipo = Tipo.PRINCIPAL, ligado = titulo.isNotBlank())
    }) {
        Campo(titulo, { titulo = it }, rotulo = "Tarefa", linhas = 4, teclado = KeyboardOptions(KeyboardCapitalization.Sentences))
        CampoData("Prazo", data(prazo), { prazo = it?.iso ?: "" })
        Column { T("Prioridade", estilo = Letra.miudo, cor = Cor.apagado); Opcoes(listOf(1 to "Alta", 2 to "Média", 3 to "Baixa"), prio) { prio = it } }
    }
}
