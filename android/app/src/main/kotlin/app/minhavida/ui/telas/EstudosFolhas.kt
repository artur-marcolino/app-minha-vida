package app.minhavida.ui.telas

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.ZoneId

/**
 * As folhas de Estudos, por nome, para a que está aberta sobreviver a girar a tela e a sair do app:
 * menu, card:<id>, novo:<baralho>, card (novo), opcoes (baralho novo), opcoes:<id>, baralho:<id> (menu dele), resumo:<id>, mais:<id ou todos>,
 * importar[:<id>], detalhes:<nota>[:<o>]. aoEstudar recebe "<id ou todos>[:<dias>]".
 */
@Composable internal fun FolhasEstudo(folha: String, mudar: (String) -> Unit, aoEstudar: ((String) -> Unit)? = null) {
    val nav = LocalNav.current; val exportar = rememberExportar()
    val tipo = folha.substringBefore(':'); val id = folha.substringAfter(':', ""); val fechar = { mudar("") }
    val decks = itens("decks"); val cards = itens("cards")
    val estudar = aoEstudar ?: { a: String -> mudar(""); nav.ir(Area.ESTUDOS, "sessao:$a") }
    key(folha) {
        when (tipo) {
            "menu" -> Folha("ESTUDOS", fechar) {
                Column {
                    if (decks.isNotEmpty()) ItemMenu("Adicionar card", Icone.plus, { mudar("card") })
                    if (cards.isNotEmpty()) ItemMenu("Estudar mais", Icone.cards, { mudar("mais:todos") })
                    ItemMenu("Novo baralho", Icone.plus, { mudar("opcoes") })
                    ItemMenu("Importar cards", Icone.import, { mudar("importar") })
                }
            }
            "card", "novo" -> if (decks.isEmpty()) FolhaBaralho(null, fechar) else {
                val n = if (tipo == "card" && id.isNotEmpty()) cards.find { it.id == id } else null
                if (n == null && tipo == "card" && id.isNotEmpty()) LaunchedEffect(Unit) { fechar() } else FolhaCard(n, if (tipo == "novo") id else "", decks, cards, mudar)
            }
            "opcoes" -> { val b = decks.find { it.id == id }; if (b == null && id.isNotEmpty()) LaunchedEffect(Unit) { fechar() } else FolhaBaralho(b, fechar) }
            "baralho" -> decks.find { it.id == id }?.let { b -> MenuBaralho(b, cards, mudar) { exportar(b) } } ?: LaunchedEffect(Unit) { fechar() }
            "resumo" -> decks.find { it.id == id }?.let { ResumoBaralho(it, cards, fechar) } ?: LaunchedEffect(Unit) { fechar() }
            "mais" -> FolhaMais(id, fechar, estudar)
            "importar" -> FolhaImportarCards(id, fechar)
            "detalhes" -> cards.find { it.id == id.substringBefore(':') }?.let { FolhaDetalhes(it, id.substringAfter(':', "").toIntOrNull(), decks, fechar) } ?: LaunchedEffect(Unit) { fechar() }
        }
    }
}

/* ---------- card ---------- */
/** Divisória tracejada entre a frente e o verso. */
@Composable internal fun Dobra(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(2.dp).drawBehind { val g = 2.dp.toPx(); drawLine(Cor.escuro, Offset(0f, g / 2), Offset(size.width, g / 2), g, pathEffect = PathEffect.dashPathEffect(floatArrayOf(g * 4, g * 3))) })

@Composable internal fun FaceDoCard(f: Face, modifier: Modifier = Modifier, estilo: TextStyle = letraDoCard(semMarcas(f.texto)), alinhar: TextAlign = TextAlign.Center) = Column(modifier, Arrangement.spacedBy(8.dp), if (alinhar == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start) {
    TextoCard(f.texto, omissao = f.omissao, aberta = f.aberta, estilo = estilo, alinhar = alinhar)
    if (f.extra.isNotBlank()) TextoCard(f.extra, cor = Cor.apagado, alinhar = alinhar)
}

private val DICA_TIPO = mapOf("b" to "Ex.: Qual nervo inerva o deltoide?", "r" to "Ex.: to look forward to", "y" to "Ex.: Past tense of *go*", "c" to "Ex.: O coração tem {{c1::quatro}} cavidades")

@Composable private fun FolhaCard(n: JsonObject?, baralho: String, decks: List<JsonObject>, cards: List<JsonObject>, mudar: (String) -> Unit) {
    val guarda = guardaEstudos(); val ordem = remember(decks) { decks.sortedBy { norm(it.txt("name")) } }
    val deck0 = n?.txt("deck") ?: listOf(baralho, guarda.ultimoBaralho).find { x -> x.isNotEmpty() && decks.any { it.id == x } } ?: ordem[0].id
    val tipo0 = n?.txt("t")?.ifEmpty { "b" } ?: guarda.ultimoTipo; val tags0 = textosDe(n?.get("tags")).joinToString(" ")
    var deck by rememberSaveable { mutableStateOf(deck0) }
    var tipo by rememberSaveable { mutableStateOf(tipo0) }
    var frente by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(n?.txt("f") ?: "", TextRange((n?.txt("f") ?: "").length))) }
    var verso by rememberSaveable { mutableStateOf(n?.txt("b") ?: "") }
    var tags by rememberSaveable { mutableStateOf(tags0) }
    var erroF by remember { mutableStateOf<String?>(null) }; var erroV by remember { mutableStateOf<String?>(null) }
    var posto by remember { mutableStateOf<Pair<String, Operacao>?>(null) } // o último card adicionado nesta folha
    var acoes by rememberSaveable { mutableStateOf(false) }
    val foco = remember { FocusRequester() }
    val mudou = if (n == null) frente.text.isNotBlank() || verso.isNotBlank() else frente.text != n.txt("f") || verso != n.txt("b") || deck != deck0 || tipo != tipo0 || tags != tags0
    fun salvar() {
        val f = frente.text.trim(); val b = verso.trim(); erroF = null; erroV = null
        if (f.isEmpty()) { erroF = if (tipo == "c") "Escreva o texto e esconda uma parte" else "Escreva a frente do card"; return }
        if (tipo == "c" && omissoes(f).isEmpty()) { erroF = "Selecione a palavra a esconder e toque em Omitir"; return }
        if (tipo != "c" && b.isEmpty()) { erroV = if (tipo == "y") "Escreva a resposta que você vai digitar" else "Escreva o verso do card"; return }
        val agora = System.currentTimeMillis()
        if (n != null) {
            guarda.gravar(listOf(Mudanca("cards", n.id, null, n, comCards(n.com("t" to tipo, "f" to f, "b" to b, "deck" to deck, "tags" to lerTags(tags), "md" to agora))))); mudar(""); return
        }
        val repetido = cards.any { it.txt("deck") == deck && frenteComparavel(it.txt("f")) == frenteComparavel(f) }
        val x = comCards(objeto("id" to novoId(), "deck" to deck, "t" to tipo, "f" to f, "b" to b, "tags" to lerTags(tags), "cr" to agora)); val op = listOf(Mudanca("cards", x.id, null, null, x))
        guarda.gravar(op); guarda.ultimoBaralho = deck; guarda.ultimoTipo = tipo
        posto = (if (repetido) "Adicionado (já havia um igual)" else "Card adicionado") to op; frente = TextFieldValue(""); verso = ""; runCatching { foco.requestFocus() }
    }
    fun agir(op: Operacao, texto: String) { mudar(""); guarda.gravarComVolta(op, texto) }

    Folha(if (n == null) "NOVO CARD" else "CARD", { mudar("") }, mudou, botoes = {
        if (n != null) {
            Botao(null, { agir(listOf(Mudanca("cards", n.id, null, n, null, cards.indexOfFirst { it.id == n.id })), "Card apagado") }, icone = Icone.trash, descricao = "Apagar card")
            Botao(null, { acoes = true }, icone = Icone.dots, descricao = "Mais ações do card")
            Spacer(Modifier.weight(1f))
        } else Column(Modifier.weight(1f)) {
            posto?.let { (t, op) ->
                T(t, estilo = Letra.miudo, linhas = 2)
                T("Desfazer", Modifier.clickable(role = Role.Button) { guarda.gravar(op.inversa()); posto = null }.padding(vertical = 8.dp), Letra.rotulo, Cor.azul)
            }
        }
        Botao(if (n == null) "Adicionar" else "Salvar", ::salvar, tipo = Tipo.PRINCIPAL, ligado = frente.text.isNotBlank() && (n == null || mudou))
    }) {
        Opcoes(TIPOS_CARD, tipo) { tipo = it; erroF = null; erroV = null }
        CampoSelecao(frente, { frente = it; erroF = null }, if (tipo == "c") "Texto com as partes escondidas" else "Frente", Modifier.focusRequester(foco), DICA_TIPO[tipo] ?: "", erroF)
        if (tipo == "c") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fun omitir(mesma: Boolean) { val (t, c) = esconder(frente.text, frente.selection.start, frente.selection.end, mesma); frente = TextFieldValue(t, TextRange(c)); erroF = null; runCatching { foco.requestFocus() } }
            Botao("Omitir", { omitir(false) }, descricao = "Omitir a seleção"); if (omissoes(frente.text).isNotEmpty()) Botao("Mesma omissão", { omitir(true) })
        }
        Campo(verso, { verso = it; erroV = null }, rotulo = when (tipo) { "y" -> "Resposta que você vai digitar"; "c" -> "Extra, aparece na resposta (opcional)"; else -> "Verso" }, linhas = 8, minLinhas = 2, teclado = KeyboardOptions(KeyboardCapitalization.Sentences), erro = erroV)
        if (decks.size > 1) Escolher("Baralho", deck, ordem.map { it.id to it.txt("name") }) { deck = it }
        Campo(tags, { tags = it }, rotulo = "Etiquetas", dica = "verbos unidade-3", teclado = KeyboardOptions(KeyboardCapitalization.None))
        if (frente.text.isNotBlank()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            T("Prévia", estilo = Letra.miudo, cor = Cor.apagado)
            val x = remember(tipo, frente.text, verso) { comCards(objeto("t" to tipo, "f" to frente.text, "b" to verso)) }
            for (c in x.cards.take(4)) Column(Modifier.fillMaxWidth().background(Cor.campo).relevo(true).padding(12.dp), Arrangement.spacedBy(10.dp)) {
                val o = c.int("o"); FaceDoCard(frenteDe(x, o), Modifier.fillMaxWidth(), Letra.corpo); Dobra(); FaceDoCard(versoDe(x, o), Modifier.fillMaxWidth(), Letra.corpo)
            }
        }
    }
    if (acoes && n != null) Folha("AÇÕES DO CARD", { acoes = false }) {
        val todos = n.cards.isNotEmpty() && n.cards.all { it.sim("susp") }; val hist = itens("hist")
        Column {
            ItemMenu(if (n.sim("fl")) "Desmarcar" else "Marcar para rever", Icone.star, { agir(marcarNota(n), if (n.sim("fl")) "Marca tirada" else "Card marcado") })
            ItemMenu(if (todos) "Retomar" else "Suspender", Icone.lock, { agir(n.cards.map { Mudanca("cards", n.id, it.int("o"), it, it.com("susp" to if (todos) null else 1)) }, if (todos) "Card de volta aos estudos" else "Card suspenso") })
            ItemMenu("Recomeçar do zero", Icone.sync, { agir(recomecar(n, hist, System.currentTimeMillis()), "O card voltou a ser novo") })
            ItemMenu("Detalhes", Icone.eye, { mudar("detalhes:${n.id}") })
        }
    }
}
internal fun marcarNota(n: JsonObject): Operacao = listOf(Mudanca("cards", n.id, null, n, n.com("fl" to if (n.sim("fl")) null else 1)))

@Composable private fun ParDeTexto(a: String, b: String, ultima: Boolean = false) = Row(Modifier.fillMaxWidth().then(if (ultima) Modifier else Modifier.pontosEmbaixo()).padding(vertical = 7.dp), Arrangement.spacedBy(10.dp)) { T(a, Modifier.weight(1f), cor = Cor.apagado); T(b, Modifier.weight(1f, false), alinhar = TextAlign.End) }

@Composable private fun FolhaDetalhes(n: JsonObject, so: Int?, decks: List<JsonObject>, fechar: () -> Unit) {
    val hist = itens("hist"); val agora = remember { System.currentTimeMillis() }; val pesos = remember(hist) { pesosDe(hist) }; var todas by rememberSaveable { mutableStateOf(false) }
    Folha("DETALHES DO CARD", fechar) {
        T(encurtarTexto(semMarcas(n.txt("f")), 140), estilo = Letra.barra)
        Column { ParDeTexto("Baralho", decks.find { it.id == n.txt("deck") }?.txt("name") ?: "—"); ParDeTexto("Tipo", nomeTipo(n.txt("t"))); ParDeTexto("Criado em", n.longo("cr").let { if (it == 0L) "—" else dataComAno(diaDe(it)) }, true) }
        for (c in n.cards) if (so == null || c.int("o") == so) Column {
            if (n.cards.size > 1) Secao(nomeDoLado(n, c.int("o")))
            val l = detalhesDoCard(c, pesos, agora); l.forEachIndexed { i, (a, b) -> ParDeTexto(a, b, i == l.lastIndex) }
            val r = remember(hist, c) { hist.find { it.id == "${n.id}.${c.int("o")}" }?.let(::respostasDe).orEmpty().asReversed() }
            if (r.isNotEmpty()) {
                Secao("Respostas", acao = if (todas) "Ocultar" else "Mostrar") { todas = !todas }
                if (todas) r.take(40).forEachIndexed { i, e ->
                    val t = Instant.ofEpochMilli(horaDaResposta(e)).atZone(ZoneId.systemDefault()); val g = e[6] - '0'
                    ParDeTexto(dataComAno(t.toLocalDate()) + ", %02d:%02d".format(t.hour, t.minute), if (g == 0) "Recomeçou" else NOTAS_RESPOSTA.getOrElse(g - 1) { "" }, i == minOf(39, r.lastIndex))
                }
            }
        }
    }
}

/* ---------- baralho ---------- */
@Composable private fun MenuBaralho(b: JsonObject, cards: List<JsonObject>, mudar: (String) -> Unit, exportar: () -> Unit) {
    val guarda = guardaEstudos(); val decks = itens("decks"); val tem = cards.any { it.txt("deck") == b.id }
    Folha(b.txt("name").uppercase(), { mudar("") }) {
        Column {
            ItemMenu("Adicionar card", Icone.plus, { mudar("novo:${b.id}") })
            if (tem) ItemMenu("Estudar mais", Icone.cards, { mudar("mais:${b.id}") })
            if (tem) ItemMenu("Resumo", Icone.bars, { mudar("resumo:${b.id}") })
            ItemMenu("Opções", Icone.tune, { mudar("opcoes:${b.id}") })
            ItemMenu("Importar cards", Icone.import, { mudar("importar:${b.id}") })
            if (tem) ItemMenu("Exportar", Icone.disk, { mudar(""); exportar() })
            ItemMenu("Apagar baralho e cards", Icone.trash, {
                mudar("")
                guarda.gravarComVolta(listOf(Mudanca("decks", b.id, null, b, null, decks.indexOfFirst { it.id == b.id })) + cards.mapIndexedNotNull { i, n -> if (n.txt("deck") == b.id) Mudanca("cards", n.id, null, n, null, i) else null }, "Baralho apagado")
            })
        }
    }
}

@Composable private fun ResumoBaralho(b: JsonObject, cards: List<JsonObject>, fechar: () -> Unit) {
    val s = remember(cards, b) { situacoes(cards.filter { it.txt("deck") == b.id }) }; val revlog = itens("revlog"); val de = diaDeEstudo().minusDays(29).iso
    val (certas, revisoes) = remember(revlog, de) { revlog.filter { it.txt("k") == b.id && it.txt("d") >= de }.let { l -> l.sumOf { it.int("rok") } to l.sumOf { it.int("rv") } } }
    val partes = listOf(Triple("Novos", s.novos, Cor.azul), Triple("Aprendendo", s.aprendendo, Cor.ambar), Triple("Jovens", s.jovens, Cor.azulClaro), Triple("Maduros", s.maduros, Cor.azulFundo), Triple("Suspensos", s.suspensos, Cor.lilas))
    Folha(b.txt("name").uppercase(), fechar) {
        if (b.txt("desc").isNotEmpty()) T(b.txt("desc"), cor = Cor.apagado)
        Row(Modifier.fillMaxWidth().height(18.dp).background(Cor.campo).relevo(true).padding(2.dp).leitura(partes.joinToString { "${it.second} ${it.first.lowercase()}" })) { for ((_, q, c) in partes) if (q > 0) Box(Modifier.weight(q.toFloat()).fillMaxHeight().padding(end = 1.dp).background(c)) }
        Column {
            for ((nome, q, c) in partes) Row(Modifier.fillMaxWidth().pontosEmbaixo().padding(vertical = 7.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Box(Modifier.size(12.dp).background(c).border(1.dp, Color.Black)); T(nome, Modifier.weight(1f)); T("$q") }
            ParDeTexto("Acertos em 30 dias", if (revisoes > 0) porcentoEstudo(certas.toDouble() / revisoes) else "—", true)
        }
    }
}

@Composable private fun FolhaBaralho(b: JsonObject?, fechar: () -> Unit) {
    val guarda = guardaEstudos(); val decks = itens("decks"); val o = remember { opcoesDe(b) }
    var nome by rememberSaveable { mutableStateOf(b?.txt("name") ?: "") }; var desc by rememberSaveable { mutableStateOf(b?.txt("desc") ?: "") }
    var novos by rememberSaveable { mutableStateOf("${o.novos}") }; var revisoes by rememberSaveable { mutableStateOf("${o.revisoes}") }
    var ret by rememberSaveable { mutableStateOf(RETENCOES.minBy { Math.abs(it - o.retencao) }) }
    var st by rememberSaveable { mutableStateOf(o.passosTexto) }; var rs by rememberSaveable { mutableStateOf(o.reaprenderTexto) }; var max by rememberSaveable { mutableStateOf("${o.maximo}") }
    var ordem by rememberSaveable { mutableStateOf(if (o.aleatorio) "rnd" else "add") }; var separar by rememberSaveable { mutableStateOf(o.separar) }
    var tol by rememberSaveable { mutableStateOf(o.tolerancia) }; var voz by rememberSaveable { mutableStateOf(o.voz) }; var sozinha by rememberSaveable { mutableStateOf(o.vozSozinha) }
    var tudo by rememberSaveable { mutableStateOf(b != null) }; var erro by remember { mutableStateOf<String?>(null) }
    val agoraCampos = listOf(nome, desc, novos, revisoes, ret, st, rs, max, ordem, separar, tol, voz, sozinha); val campos0 = rememberSaveable { agoraCampos.toString() }; val mudou = agoraCampos.toString() != campos0
    fun salvar() {
        val n = nome.trim().replace(Regex("\\s+"), " ").take(60)
        if (n.isEmpty()) { erro = "Dê um nome ao baralho"; return }
        if (decks.any { it.id != b?.id && norm(it.txt("name")) == norm(n) }) { erro = "Já existe um baralho com esse nome"; return }
        fun num(s: String, de: Int, ate: Int, padrao: Int) = s.trim().toLongOrNull()?.coerceIn(de.toLong(), ate.toLong())?.toInt() ?: padrao
        fun passos(s: String) = lerMinutos(s).joinToString(" ") { virgula(it, 4).replace(',', '.') }
        val opt = (b?.get("opt").obj() ?: objeto()).com("nw" to num(novos, 0, 9999, 20), "rv" to num(revisoes, 0, 99999, 200), "ret" to ret, "st" to passos(st), "rs" to passos(rs), "max" to num(max, 1, 36500, 36500), "ord" to ordem, "bury" to if (separar) 1 else 0, "tts" to voz, "tta" to if (sozinha) 1 else 0, "tol" to tol)
        val novo = (b ?: objeto("id" to novoId(), "icon" to "", "color" to "azure", "cr" to System.currentTimeMillis())).com("name" to n, "desc" to desc.trim().take(400), "opt" to opt)
        guarda.gravar(listOf(Mudanca("decks", novo.id, null, b, novo))); guarda.ultimoBaralho = novo.id; fechar()
    }
    val numero = KeyboardOptions(keyboardType = KeyboardType.Number)
    Folha(if (b == null) "NOVO BARALHO" else "OPÇÕES DO BARALHO", fechar, mudou, botoes = { Spacer(Modifier.weight(1f)); Botao(if (b == null) "Criar" else "Salvar", ::salvar, tipo = Tipo.PRINCIPAL, ligado = nome.isNotBlank() && (b == null || mudou)) }) {
        Campo(nome, { nome = it.take(60); erro = null }, rotulo = "Nome", dica = "Ex.: Anatomia, Inglês, Concurso", teclado = KeyboardOptions(KeyboardCapitalization.Sentences), erro = erro)
        Campo(desc, { desc = it.take(400) }, rotulo = "Descrição (opcional)", linhas = 4, teclado = KeyboardOptions(KeyboardCapitalization.Sentences))
        if (!tudo) Botao("Limites, passos e voz", { tudo = true }, icone = Icone.tune)
        else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Campo(novos, { novos = it }, Modifier.weight(1f), "Novos por dia", teclado = numero); Campo(revisoes, { revisoes = it }, Modifier.weight(1f), "Revisões por dia", teclado = numero) }
            Column { T("Acertos desejados", estilo = Letra.miudo, cor = Cor.apagado); Opcoes(RETENCOES.map { it to porcentoEstudo(it) }, ret) { ret = it } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Campo(st, { st = it }, Modifier.weight(1f), "Passos (min)", "1 10"); Campo(rs, { rs = it }, Modifier.weight(1f), "Depois de errar (min)", "10") }
            Campo(max, { max = it }, rotulo = "Intervalo máximo (dias)", teclado = numero)
            Column { T("Ordem dos novos", estilo = Letra.miudo, cor = Cor.apagado); Opcoes(listOf("add" to "De criação", "rnd" to "Aleatória"), ordem) { ordem = it } }
            Interruptor("Separar cards da mesma nota", separar, { separar = it }, detalhe = "Ida e volta não caem no mesmo dia")
            Column {
                T("Comparar a resposta digitada", estilo = Letra.miudo, cor = Cor.apagado); Opcoes(listOf("e" to "Exata", "n" to "Normal", "f" to "Flexível"), tol) { tol = it }
                T(when (tol) { "e" -> "Só ignora maiúsculas."; "f" -> "Ignora também a ordem, os artigos e aceita alternativas com “ou”."; else -> "Ignora acento, pontuação e erros pequenos; aceita alternativas com / ; ou vírgula." }, estilo = Letra.miudo, cor = Cor.apagado)
            }
            Escolher("Voz que lê a frente", voz, listOf("" to "Desligada") + VOZES) { voz = it }
            if (voz.isNotEmpty()) Interruptor("Ler sozinho quando o card aparece", sozinha, { sozinha = it })
        }
    }
}

@Composable private fun FolhaMais(alvo: String, fechar: () -> Unit, estudar: (String) -> Unit) {
    val guarda = guardaEstudos(); val decks = doc("decks"); val cards = doc("cards")
    fun ids(d: DadosEstudo) = if (alvo == "todos") d.decks.map { it.id } else listOf(alvo)
    val m by produceState<EstudarMais?>(null, decks, cards) { value = withContext(Dispatchers.Default) { guarda.dados().let { d -> estudarMais(ids(d), d.decks, d.cards, System.currentTimeMillis()) } } }
    fun novos(q: Int) {
        val dia = diaEstudo(System.currentTimeMillis()).iso; val d = guarda.dados(); val quais = ids(d)
        guarda.gravar(d.decks.filter { it.id in quais }.map { Mudanca("decks", it.id, null, it, comMaisNovos(it, q, dia)) }); estudar(alvo)
    }
    Folha("ESTUDAR MAIS", fechar) {
        val x = m; if (x == null) { Carregando(); return@Folha }
        if (x.novos + x.sete == 0) T("Nada para adiantar por enquanto.")
        Column {
            if (x.novos > 0) ItemMenu("Mais 10 cards novos hoje", Icone.plus, { novos(10) })
            if (x.novos > 10) ItemMenu("Mais 20 cards novos hoje", Icone.plus, { novos(20) })
            if (x.tres > 0) ItemMenu("Adiantar os próximos 3 dias", Icone.bolt, { estudar("$alvo:3") }, "${x.tres} ${plural(x.tres, "revisão", "revisões")}")
            if (x.sete > 0) ItemMenu("Adiantar a próxima semana", Icone.bolt, { estudar("$alvo:7") }, "${x.sete} ${plural(x.sete, "revisão", "revisões")}")
        }
    }
}

/* ---------- importar e exportar ---------- */
/** Devolve a função que pede onde salvar e grava o baralho em texto. */
@Composable internal fun rememberExportar(): (JsonObject) -> Unit {
    val guarda = guardaEstudos(); val mv = LocalMv.current; val c = LocalContext.current; var id by rememberSaveable { mutableStateOf("") }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) mv.escopo.launch {
            val q = runCatching { withContext(Dispatchers.IO) { val l = guarda.dados().cards; c.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(exportarBaralho(id, l).encodeToByteArray()) }; l.count { it.txt("deck") == id } } }.getOrNull()
            mv.avisar(if (q == null) "Não consegui salvar o arquivo" else "$q ${plural(q, "nota exportada", "notas exportadas")}. O arquivo abre no Anki também.")
        }
    }
    return { b -> id = b.id; runCatching { pedir.launch(nomeDeArquivo(b.txt("name"))) }.onFailure { mv.avisar("Este aparelho não tem um app de arquivos") } }
}

@Composable private fun FolhaImportarCards(baralho: String, fechar: () -> Unit) {
    val guarda = guardaEstudos(); val mv = LocalMv.current; val c = LocalContext.current; val decks = itens("decks"); val cards = itens("cards"); val escopo = rememberCoroutineScope()
    var texto by rememberSaveable { mutableStateOf("") }; var arquivo by rememberSaveable { mutableStateOf("") }; var uriTexto by rememberSaveable { mutableStateOf("") }
    var doArquivo by remember { mutableStateOf<String?>(null) }; var erro by remember { mutableStateOf<String?>(null) }
    var deck by rememberSaveable { mutableStateOf(baralho.takeIf { b -> decks.any { it.id == b } } ?: "") }; var nome by rememberSaveable { mutableStateOf("Importados") }; var tipo by rememberSaveable { mutableStateOf("b") }
    LaunchedEffect(uriTexto) {
        if (uriTexto.isEmpty()) { doArquivo = null; return@LaunchedEffect }
        val uri = android.net.Uri.parse(uriTexto)
        val r = withContext(Dispatchers.IO) { runCatching {
            val n = c.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "arquivo.txt"
            val b = java.io.ByteArrayOutputStream(); c.contentResolver.openInputStream(uri)!!.use { e -> val p = ByteArray(65_536); while (b.size() <= 5_000_000) { val k = e.read(p); if (k < 0) break; b.write(p, 0, k) } }; n to b.toByteArray()
        }.getOrNull() }
        erro = when { r == null -> "Não consegui ler esse arquivo"; Regex(".*\\.(apkg|colpkg)", RegexOption.IGNORE_CASE).matches(r.first) -> "Arquivos .apkg não abrem aqui. No Anki, exporte como “Notas em texto simples (.txt)”."; r.second.size > 5_000_000 -> "Arquivo grande demais (máximo 5 MB)"; else -> null }
        if (erro != null || r == null) { uriTexto = ""; arquivo = ""; return@LaunchedEffect }
        if (arquivo != r.first && nome == "Importados") nome = r.first.substringBeforeLast('.').replace(Regex("[_-]+"), " ").trim().take(60).ifEmpty { "Importados" }
        arquivo = r.first; doArquivo = r.second.decodeToString()
    }
    val abrir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) { erro = null; uriTexto = it.toString() } }
    val modelo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri -> if (uri != null) escopo.launch { erro = if (withContext(Dispatchers.IO) { runCatching { c.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(MODELO_IMPORTAR.encodeToByteArray()) } }.isSuccess }) null else "Não consegui salvar o modelo" } }
    val fonte = doArquivo ?: texto; val csv = doArquivo != null && arquivo.endsWith(".csv", true)
    // a leitura e a conta de repetidos ficam fora da thread da tela: o arquivo pode ter milhares de linhas
    val previa by produceState<Pair<Importacao, PlanoImportar>?>(null, fonte, csv, tipo, deck, cards) {
        if (fonte.isBlank()) { value = null; return@produceState }
        kotlinx.coroutines.delay(200); value = withContext(Dispatchers.Default) { lerImportacao(fonte, csv).let { it to planejarImportacao(it, tipo, deck, cards, System.currentTimeMillis()) } }
    }
    fun importar() {
        val imp = previa?.first ?: return; val agora = System.currentTimeMillis()
        escopo.launch {
            var novo: JsonObject? = null
            val alvo = decks.find { it.id == deck } ?: nome.trim().ifEmpty { "Importados" }.let { n -> decks.find { norm(it.txt("name")) == norm(n) } ?: objeto("id" to novoId(), "name" to n, "icon" to "", "color" to "azure", "desc" to "", "opt" to objeto(), "cr" to agora).also { novo = it } }
            val p = withContext(Dispatchers.Default) { planejarImportacao(imp, tipo, alvo.id, cards, agora) }
            val op = listOfNotNull(novo?.let { Mudanca("decks", it.id, null, null, it) }) + p.notas.map { Mudanca("cards", it.id, null, null, it) }
            if (p.notas.isEmpty()) { erro = "Todas essas notas já estão no baralho"; return@launch }
            fechar(); guarda.gravarComVolta(op, "${p.notas.size} ${plural(p.notas.size, "nota importada", "notas importadas")} em ${alvo.txt("name")}")
        }
    }
    val pronto = previa?.second?.notas?.size ?: 0
    Folha("IMPORTAR CARDS", fechar, texto.isNotBlank(), botoes = { Spacer(Modifier.weight(1f)); Botao("Importar", ::importar, tipo = Tipo.PRINCIPAL, ligado = pronto > 0) }) {
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            Botao("Escolher arquivo", { runCatching { abrir.launch(arrayOf("text/*", "application/octet-stream", "application/vnd.ms-excel")) }.onFailure { erro = "Este aparelho não tem um app de arquivos" } }, icone = Icone.import)
            Botao("Salvar modelo", { runCatching { modelo.launch("modelo-cards.txt") } }, icone = Icone.disk)
        }
        if (doArquivo != null) Row(Modifier.fillMaxWidth().background(Cor.campo).relevo(true).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) { T(arquivo, Modifier.weight(1f), linhas = 1); BotaoIcone(Icone.x, "Tirar o arquivo", { uriTexto = ""; arquivo = "" }) }
        else Campo(texto, { texto = it }, rotulo = "Ou cole aqui: pergunta ; resposta ; etiquetas", dica = "Capital da França ; Paris\nO coração tem {{c1::quatro}} cavidades", linhas = 10, minLinhas = 4)
        erro?.let { T(it, Modifier.background(Cor.ambar).padding(horizontal = 6.dp, vertical = 3.dp), Letra.miudo) }
        Escolher("Baralho", deck, listOf("" to "Criar um baralho novo") + decks.sortedBy { norm(it.txt("name")) }.map { it.id to it.txt("name") }) { deck = it }
        if (deck.isEmpty()) Campo(nome, { nome = it.take(60) }, rotulo = "Nome do baralho novo", teclado = KeyboardOptions(KeyboardCapitalization.Sentences))
        Column { T("Cards de pergunta e resposta", estilo = Letra.miudo, cor = Cor.apagado); Opcoes(listOf("b" to "Só de ida", "r" to "Ida e volta", "y" to "Digitar"), tipo) { tipo = it } }
        previa?.let { (imp, plano) ->
            Column(Modifier.fillMaxWidth().background(Cor.campo).border(1.dp, Cor.lilas).padding(10.dp), Arrangement.spacedBy(6.dp)) {
                T(if (pronto > 0) "$pronto ${plural(pronto, "nota pronta", "notas prontas")}" + (if (plano.cards != pronto) " (${plano.cards} cards)" else "") + if (plano.repetidas > 0) ", ${plano.repetidas} ${plural(plano.repetidas, "repetida fica", "repetidas ficam")} de fora" else "" else if (plano.repetidas > 0) "Todas essas notas já estão no baralho." else "Cada linha precisa de pergunta e resposta separadas por ; ou |.", estilo = Letra.barra)
                if (imp.ruins.isNotEmpty()) T("Sem resposta: " + plural(imp.ruins.size, "linha", "linhas") + " " + imp.ruins.take(6).joinToString(", ") + if (imp.ruins.size > 6) "…" else "", Modifier.background(Cor.ambar).padding(horizontal = 4.dp), Letra.miudo)
                for (x in imp.itens.take(4)) Column { T(encurtarTexto(semMarcas(x.f), 80), linhas = 1); T(if (x.b.isEmpty()) "Omissão" else encurtarTexto(semMarcas(x.b), 80), estilo = Letra.miudo, cor = Cor.apagado, linhas = 1) }
            }
        }
    }
}
