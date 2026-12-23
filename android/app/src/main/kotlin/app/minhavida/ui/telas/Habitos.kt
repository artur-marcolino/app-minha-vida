package app.minhavida.ui.telas

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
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

/** arg: "" a página, "novo" com a folha aberta, "habito:<id>" o detalhe. */
@Composable fun TelaHabitos(arg: String) { if (arg.startsWith("habito:")) DetalheHabito(arg.removePrefix("habito:")) else ListaHabitos(arg == "novo") }

/** Fecha o "novo" que veio de fora: a rota vira a página da área, e pedir "novo" outra vez abre a folha de novo. */
internal fun virarPagina(nav: Navegador, area: Area) { val r = Rota(area); nav.pilha.removeAll { it == r }; nav.trocar(area, "") }

private var saiuDeHabitos = false
private class Evolucao(val media: List<Pair<LocalDate, Double>>, val constancia: Double?, val doMes: Int, val semana: List<Double?>, val mapa: List<CelulaMapa>)

@Composable private fun ListaHabitos(novo: Boolean) {
    val nav = LocalNav.current; val hoje = hojeAgora(); val dados = itens("habits")
    val todos = remember(dados, hoje) { habitos(dados, hoje) }
    val l = remember(todos) { todos.filter { !it.arquivado } }; val arq = remember(todos) { todos.filter { it.arquivado } }
    var semana by rememberSaveable { mutableStateOf(false) }
    // vazio = hoje: à meia-noite a tela passa sozinha para o dia novo
    var escolhido by rememberSaveable { mutableStateOf("") }
    var folha by rememberSaveable { mutableStateOf(false) }
    var modelo by rememberSaveable { mutableIntStateOf(-1) }
    var outros by rememberSaveable { mutableStateOf(false) }
    var guardados by rememberSaveable { mutableStateOf(false) }
    var quantia by rememberSaveable { mutableStateOf<String?>(null) }
    // voltar do detalhe mantém o dia; voltar de outra área começa em hoje, para não marcar um dia passado sem querer
    remember { if (saiuDeHabitos) { saiuDeHabitos = false; escolhido = ""; semana = false } }
    DisposableEffect(Unit) { onDispose { if (nav.atual.area != Area.HABITOS) saiuDeHabitos = true } }
    val dia = data(escolhido)?.takeIf { it < hoje && it >= hoje.minusDays(6) } ?: hoje
    val dias = remember(hoje) { (6 downTo 0).map { hoje.minusDays(it.toLong()) } }
    fun abrir(h: Habito) = nav.ir(Area.HABITOS, "habito:${h.id}")
    fun criar(m: Int = -1) { modelo = m; folha = true }
    val evo by produceState<Evolucao?>(null, l) {
        value = if (l.isEmpty()) null else withContext(Dispatchers.Default) {
            val c = l.mapNotNull { it.constancia() }; var n = 0
            for (h in l) for (i in 0 until hoje.dayOfMonth) if (h.feito(hoje.minusDays(i.toLong()))) n++
            Evolucao(forcaMedia(l, hoje), if (c.isEmpty()) null else c.average(), n, porDiaDaSemana(l, hoje), mapaDoAno(l, hoje))
        }
    }

    Tela(Area.HABITOS, aoCriar = { criar() }, criarDescricao = "Novo hábito") {
        if (l.isEmpty()) item(key = "vazio") { SemHabitos { criar(it) } } else {
            item(key = "hoje") {
                Janela("HOJE.HAB · " + if (semana) "${curta(dias.first())} a ${curta(hoje)}" else "${SEMANA[dia.dow].take(3)} ${curta(dia)}") {
                    Opcoes(listOf(false to "Dia", true to "7 dias"), semana) { semana = it }
                    if (semana) GradeSemana(l, dias, hoje, ::abrir) { h, d -> quantia = "${h.id}|${d.iso}" }
                    else {
                        FaixaDias(dias, dia, hoje) { escolhido = if (it == hoje) "" else it.iso }
                        val vivos = l.filter { dia >= it.inicio }; val on = vivos.filter { it.previsto(dia) }; val off = vivos.filter { !it.previsto(dia) }
                        val grupos = PERIODOS.map { (p, nome) -> nome to on.filter { it.periodo == p } }.filter { it.second.isNotEmpty() }
                        if (on.isEmpty()) Vazio("Nenhum hábito previsto", if (dia == hoje) "Crie um hábito ou ajuste os dias da semana de um que já existe." else "Nada estava marcado para este dia.")
                        for ((nome, g) in grupos) Column {
                            if (grupos.size > 1) Secao(nome)
                            g.forEachIndexed { i, h -> key(h.id) { LinhaHabito(h, dia, i == g.lastIndex, { abrir(h) }) { quantia = "${h.id}|${dia.iso}" } } }
                        }
                        if (off.isNotEmpty()) Column {
                            val aberto = outros || off.any { it.parte(dia) > 0 }
                            Secao("Outros dias", acao = if (aberto) "Ocultar" else "Mostrar") { outros = !aberto }
                            if (aberto) off.forEachIndexed { i, h -> key(h.id) { LinhaHabito(h, dia, i == off.lastIndex, { abrir(h) }) { quantia = "${h.id}|${dia.iso}" } } }
                        }
                    }
                }
            }
            evo?.let { e ->
                item(key = "evolucao") {
                    Janela("EVOLUCAO.GRF") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { val m = Modifier.weight(1f); Quadro(porCento(e.media.lastOrNull()?.second ?: 0.0), "Força média", m, Cor.azul); Quadro(e.constancia?.let(::porCento) ?: "–", "30 dias", m); Quadro("${e.doMes}", "no mês", m) }
                        GraficoForca(e.media, "Força média dos hábitos")
                        Secao("Dias da semana"); BarrasSemana(e.semana, hoje)
                        Column {
                            Secao("Por hábito")
                            l.sortedByDescending { it.forca }.let { o -> o.forEachIndexed { i, h -> key(h.id) { Linha(onClick = { abrir(h) }, ultima = i == o.lastIndex) {
                                T(h.nome, Modifier.weight(1f), linhas = 1); Barra(h.forca.toFloat(), Modifier.width(96.dp), descricao = "Força de ${h.nome}"); T(porCento(h.forca), Modifier.width(40.dp), Letra.miudo, Cor.apagado, 1, alinhar = androidx.compose.ui.text.style.TextAlign.End)
                            } } } }
                        }
                    }
                }
                item(key = "mapa") { Janela("MAPA-DO-ANO.MAP · ${hoje.year}") { MapaAno(e.mapa) } }
            }
        }
        if (arq.isNotEmpty()) item(key = "arquivados") {
            Janela("ARQUIVADOS.DIR", faixa = Faixa.INATIVA) {
                Column {
                    Secao("Arquivados", acao = if (guardados) "Ocultar" else "Mostrar") { guardados = !guardados }
                    if (guardados) arq.forEachIndexed { i, h -> key(h.id) { Linha(onClick = { abrir(h) }, ultima = i == arq.lastIndex) { IconeHabito(catalogo().de(h.o), recheio = Cor.lilasClaro); T(h.nome, Modifier.weight(1f), linhas = 1); T(h.frequencia, estilo = Letra.miudo, cor = Cor.apagado, linhas = 1) } } }
                }
            }
        }
    }
    // a folha sai da tela antes de a rota mudar: juntas, os campos ficariam guardados e "novo" reabriria com o texto antigo
    var fechada by remember { mutableStateOf(false) }
    if (folha || (novo && !fechada)) FolhaHabito(null, catalogo().modelos.getOrNull(modelo)) { folha = false; modelo = -1; if (novo) fechada = true }
    if (fechada) LaunchedEffect(Unit) { virarPagina(nav, Area.HABITOS) }
    quantia?.let { q -> val h = l.find { it.id == q.substringBefore('|') }; val d = data(q.substringAfter('|')); if (h != null && d != null) FolhaQuantidade(h, d) { quantia = null } else LaunchedEffect(q) { quantia = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun SemHabitos(criar: (Int) -> Unit) = Janela("HABITOS.DAT") {
    T("Comece seu primeiro hábito", estilo = Letra.titulo)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { catalogo().modelos.forEachIndexed { i, m -> FichaModelo(m) { criar(i) } } }
    Botao("Criar do zero", { criar(-1) }, tipo = Tipo.PRINCIPAL, icone = Icone.plus)
}
@Composable internal fun FichaModelo(m: JsonObject, ligada: Boolean = false, aoTocar: () -> Unit) =
    Box(Modifier.heightIn(min = 48.dp).selectable(ligada, role = Role.Button, onClick = aoTocar), Alignment.Center) {
        Row(Modifier.background(if (ligada) Cor.lilas else Cor.janela).relevo(ligada).heightIn(min = 36.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { IconeHabito(m.txt("icon"), 18.dp, corDe(m.txt("color"))); T(m.txt("name"), estilo = Letra.rotulo, linhas = 1) }
    }

@Composable private fun FaixaDias(dias: List<LocalDate>, dia: LocalDate, hoje: LocalDate, aoMudar: (LocalDate) -> Unit) =
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(4.dp)) {
        for (d in dias) { val on = d == dia; val c = if (on) Color.White else if (d == hoje) Cor.azul else Cor.texto
            Column(Modifier.weight(1f).height(52.dp).background(if (on) Cor.azul else Cor.janela).relevo(on).selectable(on, role = Role.RadioButton) { aoMudar(d) }.semantics { contentDescription = longa(d) + if (d == hoje) ", hoje" else "" }, Arrangement.Center, Alignment.CenterHorizontally) {
                T(SEMANA[d.dow].take(3), estilo = Letra.miudo.copy(fontFamily = Letra.dot, lineHeight = Letra.rotulo.lineHeight), cor = c, linhas = 1); T("${d.dayOfMonth}", estilo = Letra.barra, cor = if (on) Color.White else Cor.texto, linhas = 1)
            }
        }
    }

/** Os últimos sete dias de todos os hábitos. Tocar num dia marca; com meta, abre a quantidade. */
@Composable private fun GradeSemana(l: List<Habito>, dias: List<LocalDate>, hoje: LocalDate, abrir: (Habito) -> Unit, digitar: (Habito, LocalDate) -> Unit) {
    val mv = LocalMv.current
    Column {
        Row(Modifier.fillMaxWidth().pontosEmbaixo(Color.Black)) { for (d in dias) Column(Modifier.weight(1f).padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) { val c = if (d == hoje) Cor.azul else Cor.apagado; T(SEMANA[d.dow].take(3), estilo = Letra.miudo, cor = c, linhas = 1); T("${d.dayOfMonth}", estilo = Letra.rotulo, cor = c, linhas = 1) } }
        PERIODOS.flatMap { (p, _) -> l.filter { it.periodo == p } }.forEach { h -> key(h.id) {
            Column(Modifier.pontosEmbaixo()) {
                T(h.nome, Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Abrir hábito") { abrir(h) }.padding(top = 12.dp, bottom = 2.dp), linhas = 1)
                Row(Modifier.fillMaxWidth()) {
                    for (d in dias) Box(Modifier.weight(1f).height(48.dp).clickable(h.podeMarcar(d) && (h.previsto(d) || h.parte(d) > 0), role = Role.Checkbox) { if (h.meta > 0) digitar(h, d) else marcarHabito(mv, h.id, d, valor = alternar(d)) }
                        .semantics { contentDescription = "${h.nome}, ${longa(d)}: ${estadoDoDia(h, d)}" }, Alignment.Center) { QuadroDia(h, d) }
                }
            }
        } }
    }
}

/** Quantidade de um dia, digitada. 0 limpa o dia. */
@Composable internal fun FolhaQuantidade(h: Habito, d: LocalDate, fechar: () -> Unit) {
    val mv = LocalMv.current; val inicial = h.bruto(d).let { if (it > 0) quantia(it) else "" }
    var t by rememberSaveable { mutableStateOf(inicial) }
    val v = if (t.isBlank()) 0.0 else t.replace(',', '.').toDoubleOrNull(); val erro = if (v == null || v > 9999) "Use um número de 0 a 9999." else null
    fun salvar() { if (erro != null || v == null) return; marcarHabito(mv, h.id, d) { v }; fechar() }
    Folha(h.nome.uppercase(), fechar, t != inicial, botoes = {
        Botao("Limpar", { marcarHabito(mv, h.id, d) { 0.0 }; fechar() }, ligado = h.bruto(d) > 0)
        Spacer(Modifier.weight(1f)); Botao("Salvar", ::salvar, tipo = Tipo.PRINCIPAL, ligado = erro == null)
    }) {
        T(relativa(d, h.hoje).replaceFirstChar { it.uppercase() } + " · meta ${quantia(h.meta)} ${h.unidade}", estilo = Letra.miudo, cor = Cor.apagado)
        val foco = remember { FocusRequester() }
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(150); runCatching { foco.requestFocus() } }
        Campo(t, { s -> t = s.filter { it.isDigit() || it == ',' }.take(6) }, Modifier.focusRequester(foco), rotulo = "Quantidade" + if (h.unidade.isEmpty()) "" else " (${h.unidade})", dica = "0", teclado = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), acoes = KeyboardActions { salvar() }, erro = erro)
        Botao("Meta cumprida", { t = quantia(h.meta) }, icone = Icone.check)
    }
}
