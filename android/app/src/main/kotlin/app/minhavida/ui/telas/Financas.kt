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
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch
import java.time.YearMonth

/**
 * Finanças. arg: "" o mês; "tx:<id>", "conta:<id>" e "novo" abrem a folha por cima do mês;
 * "inv" a carteira, "inv:<id>" um investimento e "inv:*" a previsão da carteira inteira.
 */
@Composable fun TelaFinancas(arg: String) = CompositionLocalProvider(LocalOculto provides lerOculto()) {
    when { arg == "inv" -> TelaCarteira(); arg == "inv:*" -> TelaPrevisao(); arg.startsWith("inv:") -> TelaInvestimento(arg.substringAfter(':')); else -> TelaMes(arg) }
}

@Composable private fun TelaMes(arg: String) {
    val mv = LocalMv.current; val nav = LocalNav.current; val h = hojeAgora()
    val tx = itens("tx"); val contas = itens("bills"); val banco = doc("bank"); val pedido by PedidoBanco.estado.collectAsState()
    val temBanco = mv.eu.collectAsState().value?.sim("bank") == true
    var escolhido by rememberSaveable { mutableStateOf(tx.find { "tx:" + it.id == arg }?.let { data(it.txt("date"))?.mes }.orEmpty()) }
    var folha by rememberSaveable { mutableStateOf(arg.ifEmpty { null }) }
    // a folha que veio no endereço sai junto com ele: assim o mesmo item abre de novo pela busca
    val fechar = { if (arg.isNotEmpty() && folha == arg) nav.trocar(Area.FINANCAS, "") else folha = null }
    val m = escolhido.ifEmpty { h.mes }; val ym = YearMonth.parse(m)
    fun irPara(x: YearMonth) { escolhido = x.toString().takeIf { it != h.mes }.orEmpty() }
    var filtro by rememberSaveable { mutableStateOf("") }
    val lista = rememberLazyListState(); val escopo = rememberCoroutineScope()
    val avisos = avisosBanco(banco, pedido.falha)
    val comBanco = temBanco || banco.objetos("items").isNotEmpty() || banco.objetos("inv").isNotEmpty()

    Tela(Area.FINANCAS, aoCriar = { folha = "novo" }, criarDescricao = "Novo lançamento", acoes = { Olho() }, lista = lista) {
        item(contentType = FAIXA_TODA) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AbasFinancas(false)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    Botao(null, { irPara(ym.minusMonths(1)) }, icone = Icone.left, descricao = "Mês anterior")
                    Box(Modifier.widthIn(min = 170.dp).heightIn(min = 48.dp).then(if (m != h.mes) Modifier.clickable(onClickLabel = "Voltar para este mês") { escolhido = "" } else Modifier).semantics { liveRegion = LiveRegionMode.Polite }, Alignment.Center) { T(nomeMes(ym).replaceFirstChar { it.uppercase() }, estilo = Letra.barra, cor = Cor.janela) }
                    Botao(null, { irPara(ym.plusMonths(1)) }, icone = Icone.left, giro = Giro.DIREITA, descricao = "Próximo mês")
                }
            }
        }
        if (avisos.isNotEmpty()) item { AvisosBanco(avisos) }
        item { Resumo(tx, m) { filtro = it; escopo.launch { lista.animateScrollToItem(lista.layoutInfo.totalItemsCount - 1) } } }
        item { ContasFixas(contas, banco, m, h, { folha = "conta:$it" }, { folha = "novaconta" }, { folha = "faturas" }) }
        if (comBanco) item { JanelaBanco(banco, temBanco, h) { folha = "faturas" } }
        item { Lancamentos(tx, m, h, filtro, { filtro = it }, { folha = "tx:$it" }) { folha = "importar" } }
    }

    when (val f = folha) {
        null -> {}
        "novo" -> FolhaLancamento(null, tx) { salvo -> if (salvo != null) irPara(YearMonth.parse(salvo)); fechar() }
        "novaconta" -> FolhaConta(null, fechar)
        "faturas" -> FolhaFaturas(banco, h, fechar)
        "importar" -> FolhaImportar(tx) { mes -> if (mes != null) { filtro = ""; irPara(YearMonth.parse(mes)) }; fechar() }
        else -> {
            val x = if (f.startsWith("tx:")) tx.find { it.id == f.substring(3) } else contas.find { "conta:" + it.id == f }
            if (x == null) LaunchedEffect(f) { fechar() }
            else key(f) { if (f.startsWith("tx:")) FolhaLancamento(x, tx) { fechar() } else FolhaConta(x, fechar) }
        }
    }
}

/* ---------- resumo ---------- */
@Composable private fun Resumo(tx: List<JsonObject>, m: String, verCategoria: (String) -> Unit) = JanelaFin("RESUMO.DAT", Icone.coin) {
    val s = remember(tx, m) { somas(tx, m) }; val cats = remember(tx, m) { gastosPorCategoria(tx, m) }
    val oculto = LocalOculto.current; val teto = maxOf(s.entradas, s.saidas, 1.0); val total = cats.sumOf { it.second }
    var todas by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.semantics(mergeDescendants = true) {}) { T("Saldo do mês", estilo = Letra.miudo, cor = Cor.apagado); Valor(s.saldo, estilo = Letra.numero) }
    for ((nome, v, cor) in listOf(Triple("Entradas", s.entradas, Cor.azul), Triple("Saídas", s.saidas, Cor.apagado))) Column(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { T(nome, estilo = Letra.miudo, cor = Cor.apagado); Valor(v) }
        BarraMuda(if (oculto) 0.0 else v / teto, cor)
    }
    if (cats.isNotEmpty()) Column {
        Secao("Gastos por categoria", acao = if (cats.size > 6) (if (todas) "Mostrar menos" else "Mostrar todas") else null) { todas = !todas }
        val l = if (todas) cats else cats.take(6)
        l.forEachIndexed { i, (c, v) ->
            Linha(onClick = { verCategoria(c) }, ultima = i == l.lastIndex) {
                Column(Modifier.weight(1f).padding(vertical = 6.dp), Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        T(c, Modifier.weight(1f))
                        if (!oculto) T("${if (total > 0) Math.round(v / total * 100) else 0}%", cor = Cor.apagado)
                        Valor(v, Modifier.widthIn(min = 96.dp), alinhar = TextAlign.End)
                    }
                    BarraMuda(if (oculto || total <= 0) 0.0 else v / total, Cor.azul)
                }
            }
        }
    }
}
/** A barra repete o número ao lado: o leitor de tela não precisa dela. */
@Composable private fun BarraMuda(parte: Double, cor: androidx.compose.ui.graphics.Color) = Box(Modifier.clearAndSetSemantics {}) { Barra(parte.toFloat(), cor = cor) }

/* ---------- contas fixas ---------- */
private class APagar(val quando: LocalDate?, val conta: JsonObject?, val cartao: JsonObject?)

@Composable private fun ContasFixas(contas: List<JsonObject>, banco: JsonObject?, m: String, h: LocalDate, abrir: (String) -> Unit, nova: () -> Unit, faturas: () -> Unit) = JanelaFin("CONTAS.FIX", Icone.cal) {
    var pagas by rememberSaveable { mutableStateOf(false) }
    val cartoes = banco.objetos("items").filter { it.txt("tipo") == "cartao" && it.num("saldo") != null }
    // a fatura do cartão é de hoje: só aparece no mês corrente e quando há o que pagar
    val aPagar = (contas.filter { !contaPaga(it, m) }.map { APagar(data(vencimento(it, m)), it, null) } +
        (if (m == h.mes) cartoes.filter { it.num("saldo")!! > 0 }.map { APagar(proximoVencimento(it.txt("vencimento"), h), null, it) } else emptyList()))
        .sortedWith(compareBy({ it.quando ?: LocalDate.MAX }, { it.conta == null }))
    val (atrasadas, aVencer) = aPagar.partition { it.quando != null && it.quando < h }
    for ((nome, l) in listOf("Atrasadas" to atrasadas, "A vencer" to aVencer)) if (l.isNotEmpty()) Column {
        Secao(nome, aviso = nome == "Atrasadas")
        l.forEachIndexed { i, x ->
            if (x.conta != null) key(x.conta.id) { LinhaConta(x.conta, m, x.quando, h, i == l.lastIndex, abrir) }
            else Linha(onClick = faturas, ultima = i == l.lastIndex) {
                Box(Modifier.width(26.dp), Alignment.CenterStart) { Pixel(Icone.cards, 18.dp, Cor.apagado) }
                T(if (cartoes.size > 1) "Fatura · ${x.cartao!!.txt("nome")}" else "Fatura do cartão", Modifier.weight(1f).padding(vertical = 10.dp), linhas = 2)
                Vence(x.quando, h); Valor(x.cartao!!.num("saldo"))
            }
        }
    }
    if (aPagar.isEmpty()) T(if (contas.isEmpty()) "Nenhuma conta fixa ainda." else "Nenhuma conta a vencer neste mês.", cor = Cor.apagado)
    val feitas = contas.filter { contaPaga(it, m) }.sortedBy { vencimento(it, m) }
    if (feitas.isNotEmpty()) Column {
        Secao("Pagas", acao = if (pagas) "Ocultar" else "Mostrar") { pagas = !pagas }
        if (pagas) feitas.forEachIndexed { i, b -> key(b.id) { LinhaConta(b, m, data(vencimento(b, m)), h, i == feitas.lastIndex, abrir) } }
    }
    Botao("Nova conta fixa", nova, icone = Icone.plus)
}

@Composable private fun LinhaConta(b: JsonObject, m: String, quando: LocalDate?, h: LocalDate, ultima: Boolean, abrir: (String) -> Unit) {
    val mv = LocalMv.current; val paga = contaPaga(b, m); val nome = b.txt("name")
    Linha(onClick = { abrir(b.id) }, ultima = ultima) {
        Marca(paga, if (paga) "Desmarcar $nome como paga" else "Marcar $nome como paga", { pagarConta(mv, b.id, m, it) }, Modifier.offset((-10).dp))
        val dia: @Composable () -> Unit = { if (!paga) Vence(quando, h) else quando?.let { T("dia ${it.dayOfMonth}", estilo = Letra.miudo, cor = Cor.apagado) } }
        // letra grande: o dia desce para baixo do nome, senão o nome quebra no meio da palavra
        val grande = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
        Column(Modifier.weight(1f).offset((-14).dp).padding(vertical = 10.dp)) { T(nome, cor = if (paga) Cor.apagado else Cor.texto, linhas = 2, riscado = paga); if (grande) dia() }
        if (!grande) dia()
        Valor(b.valor, cor = if (paga) Cor.apagado else Cor.texto)
    }
}
@Composable private fun Vence(d: LocalDate?, h: LocalDate) { d ?: return; val r = diasAte(d, h); if (r == 0 || r == 1) Etiqueta(relativa(d, h), fundo = Cor.ambar) else T(if (d.month == h.month || r < 0) "dia ${d.dayOfMonth}" else curta(d), estilo = Letra.miudo, cor = Cor.apagado) }

/* ---------- lançamentos ---------- */
private const val PRIMEIROS = 8

@Composable private fun Lancamentos(tx: List<JsonObject>, m: String, h: LocalDate, filtro: String, filtrar: (String) -> Unit, abrir: (String) -> Unit, importar: () -> Unit) = JanelaFin("LANCAMENTOS.CSV", Icone.note) {
    var busca by rememberSaveable { mutableStateOf("") }
    var mais by rememberSaveable(m, filtro, busca) { mutableIntStateOf(PRIMEIROS) }
    val procurando = busca.isNotBlank()
    // com texto na busca, procura em todos os meses, como a busca do app
    val indice = remember(tx, procurando) { if (procurando) tx.map { it to textoDeBusca(it) } else emptyList() }
    val base = remember(indice, tx, m, busca) { (if (procurando) norm(busca.trim()).let { q -> indice.filter { q in it.second }.map { it.first } } else tx.doMes(m)).sortedByDescending { it.txt("date") } }
    val cats = remember(base, filtro) { CATEGORIAS.filter { c -> c == filtro || base.any { it.txt("cat") == c } } }
    val l = remember(base, filtro) { when (filtro) { "" -> base; "in", "out" -> base.filter { it.txt("type") == filtro && it.txt("cat") != TRANSF }; else -> base.filter { it.txt("cat").ifEmpty { "Outros" } == filtro } } }
    Campo(busca, { busca = it }, dica = "Buscar lançamento", teclado = KeyboardOptions(imeAction = ImeAction.Search))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) { for ((v, n) in listOf("" to "Tudo", "out" to "Saídas", "in" to "Entradas") + cats.map { it to it }) Opcao(n, v == filtro, { filtrar(v) }) }
    if (l.isEmpty()) T(if (procurando || filtro.isNotEmpty()) "Nada encontrado." else "Nenhum lançamento neste mês.", cor = Cor.apagado)
    for ((dia, doDia) in l.take(mais).groupBy { it.txt("date") }) key(dia) {
        Column {
            Secao(data(dia)?.let { rotuloDia(it, h, procurando) } ?: "Sem data")
            doDia.forEachIndexed { i, x -> key(x.id) {
                Linha(onClick = { abrir(x.id) }, ultima = i == doDia.lastIndex) {
                    val tf = x.txt("cat") == TRANSF; val entra = x.txt("type") == "in"
                    T(x.txt("desc"), Modifier.weight(1f).padding(vertical = 10.dp), linhas = 2)
                    Valor(x.valor, cor = if (tf) Cor.apagado else if (entra) Cor.azul else Cor.texto, sinal = if (tf) Sinal.TRANSFERENCIA else if (entra) Sinal.ENTRA else Sinal.SAI)
                }
            } }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (l.size > mais) Botao("Ver mais", { mais += 40 })
        Botao("Importar extrato", importar, icone = Icone.import)
    }
}
private fun rotuloDia(d: LocalDate, h: LocalDate, comMes: Boolean): String = when (diasAte(d, h)) { 0 -> "hoje"; -1 -> "ontem"; 1 -> "amanhã"; else -> "${SEMANA[d.dow].take(3)}, " + if (comMes) comAno(d, h) else "${d.dayOfMonth}" }
