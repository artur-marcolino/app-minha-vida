package app.minhavida.ui.telas

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.serialization.json.JsonObject

private val DEPOIS_DE = Regex("^depois de\\s+", RegexOption.IGNORE_CASE)

/** Criar (o = null, talvez a partir de um modelo) ou editar. Editando, grava só os campos mexidos. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun FolhaHabito(o: JsonObject?, modelo: JsonObject?, fechar: () -> Unit) {
    val mv = LocalMv.current; val hoje = hojeAgora(); val cat = catalogo()
    val de = remember { o ?: modelo ?: objeto() }; val h0 = remember { Habito(de, hoje) }
    var nome by rememberSaveable { mutableStateOf(h0.nome) }
    var freq by rememberSaveable { mutableStateOf(h0.freq.toString()) }
    var dias by rememberSaveable { mutableStateOf(ArrayList(h0.dias)) }
    var vezes by rememberSaveable { mutableIntStateOf(h0.vezes) }
    var periodo by rememberSaveable { mutableStateOf(h0.periodo) }
    var meta by rememberSaveable { mutableStateOf(if (h0.meta > 0) quantia(h0.meta) else "") }
    var unidade by rememberSaveable { mutableStateOf(h0.unidade) }
    var gatilho by rememberSaveable { mutableStateOf(de.txt("cue")) }
    var motivo by rememberSaveable { mutableStateOf(de.txt("why")) }
    var inicio by rememberSaveable { mutableStateOf(data(de.txt("start"))?.iso ?: (if (o == null) hoje else h0.inicio).iso) }
    var icone by rememberSaveable { mutableStateOf(cat.escolhido(de)) }
    var cor by rememberSaveable { mutableStateOf(de.txt("color").takeIf { c -> CORES_ITEM.any { it.first == c } } ?: "cyan") }
    var escolher by rememberSaveable { mutableStateOf(false) }
    var busca by rememberSaveable { mutableStateOf("") }

    fun campos(): Map<String, Any?> = mapOf("name" to nome.trim().replace(Regex("\\s+"), " ").take(60), "icon" to icone, "color" to cor, "freq" to freq, "n" to vezes, "days" to if (freq == "s") dias.sorted() else listOf(1, 2, 3, 4, 5),
        "goal" to (meta.replace(',', '.').toDoubleOrNull() ?: 0.0).coerceIn(0.0, 9999.0), "unit" to unidade.trim().take(20), "part" to periodo, "cue" to gatilho.trim().replace(DEPOIS_DE, "").take(120), "why" to motivo.trim().take(240), "start" to inicio)
    val antes = rememberSaveable { json(campos()).toString() }
    val mudou = json(campos()).toString() != antes
    val falta = if (nome.isBlank()) "nome" else if (freq == "s" && dias.isEmpty()) "dias" else null
    fun usar(m: JsonObject) { val x = Habito(m, hoje); nome = x.nome; icone = m.txt("icon"); cor = m.txt("color"); freq = x.freq.toString(); vezes = x.vezes; dias = ArrayList(x.dias); periodo = x.periodo; meta = if (x.meta > 0) quantia(x.meta) else ""; unidade = x.unidade }
    fun salvar() {
        if (falta != null) return
        val c = campos()
        if (o == null) { mv.criar("habits", objeto("id" to novoId(), "log" to objeto()).com(*c.map { it.key to it.value }.toTypedArray())); mv.avisar("${c["name"]} criado") }
        else {
            val base = lerJson(antes).obj()!!; val m = c.filter { (k, v) -> !igual(base[k], json(v)) }
            if (m.isNotEmpty()) { mv.editar("habits", o.id) { editarHabito(it, m, hoje) }; mv.avisar("Hábito salvo") }
        }
        fechar()
    }

    Folha(if (o == null) "NOVO-HABITO.DLG" else "EDITAR-HABITO.DLG", fechar, mudou, botoes = { Spacer(Modifier.weight(1f)); Botao("Salvar", ::salvar, tipo = Tipo.PRINCIPAL, ligado = falta == null) }) {
        if (o == null) Column {
            T("Comece com um modelo", estilo = Letra.miudo, cor = Cor.apagado)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (m in cat.modelos) FichaModelo(m, nome == m.txt("name")) { usar(m) } }
        }
        Campo(nome, { nome = it.take(60) }, rotulo = "Nome", dica = "Ler 10 páginas", teclado = KeyboardOptions(KeyboardCapitalization.Sentences))
        Column {
            T("Frequência", estilo = Letra.miudo, cor = Cor.apagado)
            Opcoes(listOf("d" to "Todo dia", "s" to "Dias fixos", "w" to "Por semana"), freq) { freq = it }
            if (freq == "s") Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                for (i in 0..6) { val on = i in dias
                    Box(Modifier.weight(1f).height(48.dp).toggleable(on, role = Role.Checkbox) { dias = ArrayList(if (on) dias - i else dias + i) }.semantics { contentDescription = SEMANA[i] }, Alignment.Center) { Box(Modifier.fillMaxWidth().height(38.dp).background(if (on) Cor.azul else Cor.janela).relevo(on), Alignment.Center) { T(SEMANA[i].take(1).uppercase(), estilo = Letra.barra, cor = if (on) Color.White else Cor.texto) } }
                }
            }
            if (falta == "dias") T("Escolha pelo menos um dia.", Modifier.background(Cor.ambar).padding(horizontal = 6.dp, vertical = 2.dp), Letra.miudo)
            if (freq == "w") Opcoes((1..6).map { it to "$it×" }, vezes) { vezes = it }
        }
        Column { T("Quando", estilo = Letra.miudo, cor = Cor.apagado); Opcoes(listOf("" to "Qualquer hora", "m" to "Manhã", "t" to "Tarde", "n" to "Noite"), periodo) { periodo = it } }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Campo(meta, { s -> meta = s.filter { it.isDigit() }.take(4) }, Modifier.weight(1f), rotulo = "Meta por dia", dica = "Sem meta", teclado = KeyboardOptions(keyboardType = KeyboardType.Number))
            Campo(unidade, { unidade = it.take(20) }, Modifier.weight(1f), rotulo = "Unidade", dica = "copos, min")
        }
        Campo(gatilho, { gatilho = it.take(120) }, rotulo = "Depois de", dica = "tomar o café da manhã", linhas = 3)
        Campo(motivo, { motivo = it.take(240) }, rotulo = "Por que isso importa", linhas = 4, teclado = KeyboardOptions(KeyboardCapitalization.Sentences))
        CampoData("Início", data(inicio), { if (it != null) inicio = it.iso }, podeSemData = false, atalhos = false)
        SeletorCor(cor) { cor = it }
        Column {
            T("Ícone", estilo = Letra.miudo, cor = Cor.apagado)
            val auto = cat.automatico(nome).ifEmpty { "estrela" }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Box(Modifier.background(Cor.campo).relevo(true).padding(7.dp)) { IconeHabito(icone.ifEmpty { auto }, 28.dp, corDe(cor)) }
                Opcao("Pelo nome", icone.isEmpty(), { icone = "" }); Opcao(if (escolher) "Fechar" else "Escolher", icone.isNotEmpty(), { escolher = !escolher })
            }
            if (escolher) {
                Campo(busca, { busca = it }, Modifier.padding(vertical = 8.dp), dica = "Buscar: água, livro, treino")
                val achados = remember(busca) { cat.buscar(busca).groupBy { it.categoria } }
                if (achados.isEmpty()) T("Nenhum ícone com esse nome.", estilo = Letra.miudo, cor = Cor.apagado)
                for ((c, rotulo) in cat.categorias) achados[c]?.let { l ->
                    Secao(rotulo)
                    FlowRow { for (i in l) key(i.id) { val on = icone == i.id; Box(Modifier.size(48.dp).selectable(on, role = Role.RadioButton) { icone = i.id }.semantics { contentDescription = i.nome }, Alignment.Center) { Box(Modifier.size(42.dp).then(if (on) Modifier.background(Cor.campo).border(3.dp, Cor.azul) else Modifier), Alignment.Center) { IconeHabito(i.id, 26.dp, corDe(cor)) } } } }
                }
            }
        }
    }
}
