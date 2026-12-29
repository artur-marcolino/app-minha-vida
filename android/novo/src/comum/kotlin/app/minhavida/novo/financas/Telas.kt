package app.minhavida.novo.financas

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlinx.serialization.json.JsonObject
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/* As telas que se abrem de Finanças: categoria, lançamentos, banco e contas, o que se repete e um investimento. No computador, as mesmas, no miolo. */

/** Onde o detalhe está: tela do celular ou miolo do computador. titulo desenha o alto. */
@Immutable internal class Moldura(val margens: PaddingValues, val margem: Dp, val lista: LazyListState, val titulo: @Composable (String) -> Unit)
@Composable internal fun molduraDaTela(): Moldura { val m = margensDaTela(); return Moldura(m, if (LocalCasca.current.noPc) 0.dp else 24.dp, rememberLazyListState()) { TituloDaArea(it) } }
@Composable private fun Lista(mo: Moldura, titulo: String, itens: LazyListScope.() -> Unit) = LazyColumn(Modifier.fillMaxSize().imePadding(), mo.lista, mo.margens) { item("título", "título") { mo.titulo(titulo) }; itens() }
@Composable private fun Seta() = Ic(Icone.caretRight, 18.dp, Cor.t2)

/* ================= uma categoria ================= */

@Composable internal fun Categoria(f: Financas, cat: String, mo: Moldura) { val q = f.quadro; if (q == null) { Lista(mo, nomeDaCat(cat)) { item("espera") { Esqueleto() } }; return }
    val c = LocalCasca.current; val esc = escrita(); val ev = cat == EVENTUAIS; val comida = cat == CAT_COMIDA; val ano = cat == "Assinaturas"; val x = q.custo.categoria(cat); val total = if (ev) q.custo.eventual else x?.total ?: 0.0; var mes by remember(cat) { mutableStateOf<String?>(null) }; var mais by remember(cat) { mutableIntStateOf(12) }
    val contas = remember(q, cat) { if (ev) emptyList() else q.mesa.fixos.filter { it.cat == cat } }; val vivas = contas.filter { it.ativo(q.mes) }; val fora = contas.filter { it.ate.isNotEmpty() && it.ate < q.mes }
    val todos = remember(q, cat) { q.mesa.gastos.filter { if (ev) it.nat == Natureza.EVENTUAL else grupoDeCusto(it.cat) == cat && (it.nat == Natureza.VARIA || it.nat == Natureza.SEM_LUGAR && cat != "Outros") } }; val l = remember(todos, mes) { mes?.let { m -> todos.filter { it.dia.startsWith(m) } } ?: todos }; val n = q.custo.hist.size
    Lista(mo, nomeDaCat(cat)) {
        item("número") { Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(10.dp), Alignment.Bottom) { Column(Modifier.weight(1f)) { T(if (ev) "Por mês, em média" else "Por mês, em geral", cor = Cor.t2, linhas = 1); NumeroGrande(total, Modifier.fillMaxWidth()) { esc.r(it) } }; if (ano) Column(Modifier.padding(bottom = 6.dp), horizontalAlignment = Alignment.End) { T("por ano", cor = Cor.t2); T(esc.r(total * 12), estilo = LETRA_NUMERO2.coluna(), linhas = 1) } }
            S(if (ev) "Fora do custo de vida: só para não esquecer que existe." else if (q.custo.pouco) "Ainda sem um mês inteiro para comparar." else if (x != null && x.maior - x.menor > 1) "de ${esc.r(x.menor)} a ${esc.r(x.maior)} ${plural(n, "no mês inteiro", "nos $n meses inteiros")}" else "todo mês o mesmo valor", Modifier.padding(top = 6.dp)) }
        if (!ev) item("gráfico") { GraficoDaCategoria(q, cat, mes, esc, Modifier.padding(top = 18.dp)) { mes = it } }
        if (vivas.isNotEmpty()) { item("fixo") { Bloco(if (ano) "O que você assina" else "Fixo", Modifier.padding(top = 26.dp, bottom = 4.dp)) }
            items(vivas, { "f" + it.id }, { "conta" }) { k -> LinhaDaConta(k, q, esc, ano, animado()) { c.folhaConta(f, k.id) } } }
        if (l.isNotEmpty()) { item("varia") { Bloco(if (ev) "O que foi" else mes?.let { "Em ${nomeDoMes(it)}" } ?: "O que varia", Modifier.padding(top = 26.dp, bottom = 4.dp)) }
            items(l.take(mais), { it.id }, { "gasto" }) { g -> LinhaDoGasto(g, q.dia, esc, animado(), sub = diaPerto(g.dia, q.dia) + if (g.nat == Natureza.SEM_LUGAR) ", sem lugar" else if (!g.doBanco) ", à mão" else "") { c.folhaLancamento(f, g.id) } }
            if (l.size > mais) item("mais") { LinhaLista("Ver os outros ${l.size - mais}", corDoTitulo = Cor.t2) { mais = 100_000 } } }
        else mes?.let { m -> item("nada") { T("Nada que varia em ${nomeDoMes(m)}.", Modifier.padding(top = 20.dp), cor = Cor.t2) } }
        if (fora.isNotEmpty()) { item("fora") { Grupo("Fora da conta") }; items(fora, { "x" + it.id }, { "conta" }) { k -> LinhaLista(k.nome, animado(), if (k.parcelas > 0) "acabou em ${nomeDoMes(k.ate)}" else "saiu depois de ${nomeDoMes(k.ate)}", corDoTitulo = Cor.t2, fim = { T(esc.r2(k.valor), estilo = Letra.texto.coluna().copy(textDecoration = TextDecoration.LineThrough), cor = Cor.t2, linhas = 1) }) { c.folhaConta(f, k.id) } } }
        item("novo") { LinhaLista(if (ano) "Outra assinatura" else if (ev || comida) "Anotar um gasto" else "Outro gasto que se repete", Modifier.padding(top = 6.dp), corDoTitulo = Cor.t2, comeco = { Ic(Icone.plus, 20.dp, Cor.t2) }) { if (ev || comida) c.folhaNovo(f) else c.folhaConta(f, null, cat) } }
    }
}
@Composable internal fun LinhaDaConta(k: Fixo, q: Quadro, esc: Escrita, ano: Boolean, modifier: Modifier = Modifier, aoTocar: () -> Unit) = LinhaLista(k.nome, modifier, if (k.anual) "${esc.r(k.valor)} em ${if (k.quando in 1..12) MESES[k.quando - 1] else "um mês"}, dividido por 12" else if (k.parcelas > 0) "parcela ${k.parcela(q.mes)} de ${k.parcelas}, todo dia ${k.dia}" else "todo dia ${k.dia}" + if (ano) ", ${esc.r(k.valor * 12)} por ano" else "", fim = { Valor(esc.r2(k.porMes)) }, aoTocar = aoTocar)

/* ================= todos os lançamentos ================= */

private val FILTROS = listOf("tudo" to "Tudo", "r" to "Se repete", "e" to "Foi uma vez", "in" to "Entradas", "x" to "Não é gasto", "?" to "Sem lugar")
@Composable internal fun Lancamentos(f: Financas, mo: Moldura) { val q = f.quadro; val c = LocalCasca.current; val esc = escrita(); val v = vibrador(); val busca = rememberTextFieldState(); var filtro by remember { mutableStateOf("tudo") }; val tudo = remember(q) { q?.let { a -> a.tx.filter { !it.sim("ex") && it.txt("date") > a.dia }.map { Gasto(it.id, it.txt("date"), it.txt("desc"), it.valor, it.txt("cat"), if (it.txt("type") == "in") Natureza.ENTRADA else Natureza.VARIA) }.sortedByDescending { it.dia } + a.mesa.gastos }.orEmpty() }
    val k = norm(busca.text.toString().trim()); val meses = remember(tudo, k, filtro) { tudo.filter { g -> (when (filtro) { "r" -> g.nat == Natureza.VARIA || g.nat == Natureza.FIXO; "e" -> g.nat == Natureza.EVENTUAL; "in" -> g.nat == Natureza.ENTRADA; "x" -> g.nat == Natureza.FORA; "?" -> g.nat == Natureza.SEM_LUGAR; else -> true }) && (k.isEmpty() || k in norm(g.desc + " " + g.cat)) }.groupBy { it.dia.take(7) }.toList() }
    Lista(mo, "Lançamentos") {
        item("busca") { Campo(busca, "Buscar em todos os meses", Modifier.padding(top = 14.dp), fim = { if (busca.text.isEmpty()) Ic(Icone.magnifyingGlass, 20.dp, Cor.t2, Modifier.padding(horizontal = 14.dp)) else BotaoIcone(Icone.x, "Limpar a busca", tamanho = 18.dp, cor = Cor.t2) { busca.edit { replace(0, length, "") } } })
            Fila(mo.margem, Modifier.padding(top = 12.dp)) { for ((a, b) in FILTROS) key(a) { Ficha(b, a == filtro) { v(Vibra.LEVE); filtro = a } } } }
        if (q == null) item("espera") { Esqueleto() } else if (meses.isEmpty()) item("nada") { Vazio("Nada encontrado.", if (k.isNotEmpty()) "Tente outra palavra ou tire o filtro." else if (filtro != "tudo") "Nenhum lançamento deste tipo." else "O que o banco trouxer ou você anotar aparece aqui.", Modifier.padding(top = 24.dp)) }
        for ((m, l) in meses) { item("m$m", "mês") { Grupo(mesComAno(m, q!!.dia).maiuscula(), direita = { S(esc.r(l.filter { it.nat != Natureza.FORA && it.nat != Natureza.ENTRADA }.sumOf { it.valor }), estilo = Letra.s.coluna()) }) }; items(l, { it.id }, { "gasto" }) { g -> LinhaDoGasto(g, q!!.dia, esc, animado()) { c.folhaLancamento(f, g.id) } } }
    }
}

/* ================= banco e contas do mês ================= */

@Composable internal fun Banco(f: Financas, mo: Moldura) { val q = f.quadro; val c = LocalCasca.current; val esc = escrita(); val v = vibrador(); val p by PedidoAoBanco.estado.collectAsState(); var abreFalta by remember { mutableStateOf(false) }; if (q == null) { Lista(mo, "Banco e contas") { item("espera") { Esqueleto() } }; return }
    fun pagaNoBanco(x: Fixo) = q.mesa.pagos[x.id]?.containsKey(q.mes) == true && !contaPaga(q.conta(x.id)!!, q.mes)
    fun paga(x: Fixo) = contaPaga(q.conta(x.id)!!, q.mes) || pagaNoBanco(x)
    val contas = remember(q) { q.mesa.fixos.filter { venceNoMes(q.conta(it.id)!!, q.mes) }.sortedBy { it.dia } }; val falta = contas.filter { !paga(it) }; val pagas = contas.filter(::paga); val banco = q.banco; val lidas = banco.objetos("items"); val pt = patrimonio(banco); val s = remember(q) { somas(q.tx.filter { !it.sim("ex") }, q.mes) }; val quando = haQuanto(bancoAtualizadoEm(banco), System.currentTimeMillis()); val faturas = banco.objetos("fat").filter(::faturaPaga).take(12)
    Lista(mo, "Banco e contas") {
        for ((i, a) in avisosBanco(banco, p.falha).withIndex()) item("aviso$i") { Recado(a, modifier = Modifier.padding(top = 12.dp)) }
        item("lido") { LinhaLista("Atualizado", Modifier.padding(top = 12.dp), if (p.rodando) "buscando agora" else quando.ifEmpty { "ainda não li o banco" }, fim = { BotaoPequeno("Atualizar", icone = Icone.arrowsClockwise, ocupado = p.rodando) { PedidoAoBanco.pedir(f.mv, c) } }, aoTocar = null) }
        item("vence") { Bloco("Ainda vence em ${nomeDoMes(q.mes)}", Modifier.padding(top = 20.dp, bottom = 4.dp)); if (falta.isEmpty()) T(if (contas.isEmpty()) "Nenhuma conta com dia certo." else "Tudo pago neste mês.", Modifier.padding(vertical = 6.dp), cor = Cor.t2) }
        items(falta, { "c" + it.id }, { "conta" }) { x -> ContaDoMes(x, diaPerto(diaNoMes(q.mes, x.dia), q.dia), false, true, esc, animado(), { v(Vibra.MEDIO); f.pagar(c, x.id, q.mes, true) }) { c.folhaConta(f, x.id) } }
        if (pagas.isNotEmpty()) { item("pagas") { LinhaLista("${pagas.size} já ${plural(pagas.size, "paga", "pagas")}", corDoTitulo = Cor.t2, fim = { Ic(if (abreFalta) Icone.caretUp else Icone.caretDown, 18.dp, Cor.t2) }) { abreFalta = !abreFalta } }
            if (abreFalta) items(pagas, { "c" + it.id }, { "conta" }) { x -> val doBanco = pagaNoBanco(x); ContaDoMes(x, if (doBanco) "o banco trouxe" else "", true, !doBanco, esc, animado(), { v(Vibra.LEVE); f.pagar(c, x.id, q.mes, false) }) { c.folhaConta(f, x.id) } } }
        item("nova") { LinhaLista("Outro gasto que se repete", corDoTitulo = Cor.t2, comeco = { Ic(Icone.plus, 20.dp, Cor.t2) }) { c.folhaConta(f, null) } }
        item("mês") { Bloco("Entrou e saiu em ${nomeDoMes(q.mes)}", Modifier.padding(top = 24.dp, bottom = 4.dp)); for ((n, x) in listOf("Entrou" to s.entradas, "Saiu" to -s.saidas)) LinhaLista(n, fim = { Valor(comSinal(x, esc)) }, aoTocar = null); LinhaLista("Ficou", estilo = Letra.forte, fim = { Valor(comSinal(s.saldo, esc), forte = true) }, aoTocar = null) }
        if (lidas.isNotEmpty() || q.inv.isNotEmpty()) item("contas") { Bloco("Contas", Modifier.padding(top = 24.dp, bottom = 4.dp))
            for (a in lidas) { val cartao = a.txt("tipo") == "cartao"; val fim = a.txt("final").takeIf { it.isNotEmpty() }?.let { "final $it" }; val vence = if (cartao) proximoVencimento(a.txt("vencimento"), q.hoje)?.let { "vence ${diaPerto(it.iso, q.dia)}" } else null
                LinhaLista(a.txt("nome").ifEmpty { if (cartao) "Cartão" else "Conta" }, apoio = listOfNotNull(if (cartao) "fatura aberta" else "saldo", vence, fim).joinToString(", "), fim = { val x = a.num("saldo"); Valor(if (x == null) "sem leitura" else comSinal(if (cartao) -x else x, esc)) }, aoTocar = null)
                if (cartao) a.num("disponivel")?.let { x -> LinhaLista("Limite disponível", corDoTitulo = Cor.t2, fim = { Valor(esc.r2(x), Cor.t2) }, aoTocar = null) } }
            if (q.inv.isNotEmpty()) LinhaLista("Investimentos", apoio = "líquido", fim = { Valor(esc.r2(pt.investido)) }, aoTocar = null); LinhaLista("Patrimônio", estilo = Letra.forte, fim = { Valor(comSinal(pt.total, esc), forte = true) }, aoTocar = null) }
        if (faturas.isNotEmpty()) item("faturas") { Bloco("Faturas anteriores", Modifier.padding(top = 24.dp, bottom = 4.dp)); for (x in faturas) LinhaLista(mesComAno(x.txt("venc").take(7), q.dia).maiuscula(), apoio = "venceu em ${diaCurto(x.txt("venc"))}" + x.txt("conta").let { if (it.isEmpty()) "" else ", $it" }, fim = { Valor(esc.r2(x.num("total") ?: 0.0)) }, aoTocar = null) }
    }
}
private fun comSinal(v: Double, e: Escrita) = (if (v < 0 && !e.oculto) "−" else "") + e.r2(abs(v))
/** Uma conta do mês com o círculo de marcar como paga. */
@Composable private fun ContaDoMes(x: Fixo, quando: String, paga: Boolean, muda: Boolean, esc: Escrita, modifier: Modifier, marcar: () -> Unit, abrir: () -> Unit) { var on by remember(paga) { mutableStateOf(paga) }; LaunchedEffect(on) { if (on != paga) { kotlinx.coroutines.delay(240); marcar() } }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.offset(x = (-12).dp).toque(if (paga) "Desmarcar ${x.nome}" else "Marcar ${x.nome} como paga", ligado = muda) { on = !on }.size(48.dp), Alignment.Center) { Marca(on) }
        LinhaLista(x.nome, Modifier.weight(1f), corDoTitulo = if (paga) Cor.t2 else Color.Unspecified, fim = { if (quando.isNotEmpty()) S(quando, linhas = 1); Valor(esc.r2(x.valor), if (paga) Cor.t2 else Color.Unspecified, modifier = Modifier.widthIn(min = 74.dp)) }, aoTocar = abrir) } }

/* ================= o que se repete ================= */

@Composable internal fun Repete(f: Financas, mo: Moldura) { val q = f.quadro; val c = LocalCasca.current; val esc = escrita(); val v = vibrador(); if (q == null) { Lista(mo, "O que se repete") { item("espera") { Esqueleto() } }; return }
    var todas by remember { mutableStateOf(false) }; val vivas = remember(q) { q.mesa.fixos.filter { it.ate.isEmpty() || it.ate >= q.mes } }; val fora = remember(q) { q.mesa.fixos.filter { it.ate.isNotEmpty() && it.ate < q.mes } }; val grupos = remember(q) { (ORDEM_CUSTO + vivas.map { it.cat }).distinct().mapNotNull { k -> vivas.filter { it.cat == k }.takeIf { it.isNotEmpty() }?.let { k to it.sortedBy { x -> x.dia } } } }
    Lista(mo, "O que se repete") {
        if (q.sugestoes.isNotEmpty()) { item("achei") { Bloco("Parecem se repetir", Modifier.padding(top = 14.dp, bottom = 4.dp), "Só entram como fixo se você confirmar.") }
            items(if (todas) q.sugestoes else q.sugestoes.take(3), { "s" + it.chave }, { "sugestão" }) { s -> Column(animado().fillMaxWidth().padding(vertical = 8.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(nomeBonito(s.nome), linhas = 1); S(if (s.parcelas > 0) "parcelado em ${s.parcelas} vezes" else if (s.anual) "uma vez por ano" else "por volta do dia ${s.dia}, em ${s.meses.size} meses", linhas = 1) }; Valor(esc.r2(s.valor)) }
                Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) { BotaoPequeno("É fixo") { v(Vibra.MEDIO); f.confirmarRepetido(c, esc, s) }; BotaoPequeno("Não é", fundo = Color.Transparent) { v(Vibra.LEVE); f.dispensarRepetido(c, s) } } } }
            if (!todas && q.sugestoes.size > 3) item("outras") { LinhaLista("Ver as outras ${q.sugestoes.size - 3}", corDoTitulo = Cor.t2) { todas = true } } }
        if (vivas.isEmpty() && q.sugestoes.isEmpty()) item("nada") { Vazio("Nada que se repete ainda.", "Aluguel, academia, assinatura: o que tem valor certo entra aqui e vira a parte fixa do custo de vida.", Modifier.padding(top = 24.dp)) }
        for ((k, l) in grupos) { item("g$k", "grupo") { Grupo(k, direita = { S(esc.r(l.sumOf { it.porMes }), estilo = Letra.s.coluna()) }) }; items(l, { it.id }, { "conta" }) { x -> LinhaLista(x.nome, animado(), fim = { S(if (x.anual) "por ano" else if (x.parcelas > 0) "${x.parcela(q.mes)} de ${x.parcelas}" else "dia ${x.dia}", linhas = 1); Valor(esc.r2(x.porMes), modifier = Modifier.widthIn(min = 74.dp)) }) { c.folhaConta(f, x.id) } } }
        if (fora.isNotEmpty()) { item("fora") { Grupo("Fora da conta") }; items(fora, { it.id }, { "conta" }) { x -> LinhaLista(x.nome, animado(), corDoTitulo = Cor.t2, fim = { S("até ${mesCurto(x.ate)}", linhas = 1); Valor(esc.r2(x.porMes), Cor.t2, modifier = Modifier.widthIn(min = 74.dp)) }) { c.folhaConta(f, x.id) } } }
        item("nova") { LinhaLista("Outro gasto que se repete", Modifier.padding(top = 14.dp), corDoTitulo = Cor.t2, comeco = { Ic(Icone.plus, 20.dp, Cor.t2) }) { c.folhaConta(f, null) } }
    }
}

/* ================= um investimento ================= */

@Composable internal fun Investimento1(f: Financas, id: String, mo: Moldura) { val q = f.quadro; val esc = escrita(); val x = q?.inv?.find { it.id == id }; if (q == null) { Lista(mo, "Investimento") { item("espera") { Esqueleto() } }; return }; if (x == null) { Lista(mo, "Investimento") { item("nada") { Vazio("Este investimento não existe mais.", "Pode ter vencido ou sido resgatado.", Modifier.padding(top = 24.dp)) } }; return }
    val t = f.taxas; val pv = remember(x, t, q.dia) { t?.let { Previsao(it, true, q.hoje).de(x) } }; val agora = remember(x, q.dia) { x.agora(q.hoje) }; var cur by remember(pv) { mutableStateOf<Int?>(null) }; val pt = cur?.let { pv?.pontos?.getOrNull(it) }; fun dt(d: java.time.LocalDate) = "${d.dayOfMonth} ${mesCurto(d.iso)} ${d.year}"
    fun pc(v: Double) = porcento(v)
    Lista(mo, x.nome) {
        item("número") { Column(Modifier.padding(top = 12.dp)) { T(if (pt == null) "Hoje, sem o imposto" else dt(pt.d), cor = Cor.t2, linhas = 1); NumeroGrande(pt?.liquido ?: x.valor, Modifier.fillMaxWidth(), direto = pt != null) { esc.r(it) }; val g = agora.ganho; if (g != null && !esc.oculto && (x.aplicado ?: 0.0) > 0) S("rendeu ${br(g)} até agora, ${br(g / x.aplicado!! * 100, 1)}%") } }
        if (pv != null && pv.pontos.size > 1) item("gráfico") { GraficoDoInvestimento(x, pv, Modifier.padding(top = 18.dp)) { cur = it } } else if (f.semTaxas) item("sem") { S("Sem o CDI agora: a previsão volta quando o Banco Central responder.", Modifier.padding(top = 14.dp)) }
        if (pv != null) item("frente") { Bloco("Pela frente", Modifier.padding(top = 22.dp, bottom = 4.dp)); for (m in pv.marcos.drop(1)) LinhaLista(m.rotulo, apoio = dt(m.p.d) + (m.p.aliquota?.takeIf { !x.isento }?.let { ", IR de ${pc(it)}" } ?: ""), fim = { Valor(esc.r2(m.p.liquido)) }, aoTocar = null) }
        item("está") { Bloco("Como está", Modifier.padding(top = 22.dp, bottom = 4.dp)); x.aplicado?.let { a -> LinhaLista("Aplicado", apoio = x.compra?.let(::dt).orEmpty(), fim = { Valor(esc.r2(a)) }, aoTocar = null) }; x.bruto?.let { a -> LinhaLista("Bruto", fim = { Valor(esc.r2(a)) }, aoTocar = null) }
            if (x.isento) LinhaLista("Imposto", fim = { Valor("isento de IR") }, aoTocar = null) else LinhaLista("Imposto se tirar hoje", apoio = agora.aliquota?.let { "IR de ${pc(it)} sobre o rendimento" }.orEmpty(), fim = { Valor(comSinal(-(x.ir + x.iof), esc)) }, aoTocar = null)
            LinhaLista("Taxa", apoio = x.emissorFora.orEmpty(), fim = { Valor(x.taxa.ifEmpty { "não informada" }) }, aoTocar = null); LinhaLista("Pode tirar", apoio = x.etiquetas(q.hoje).find { it.startsWith("Garantia") }?.replaceFirstChar(Char::lowercase).orEmpty(), fim = { Valor(x.liquidez?.let { if (it <= q.hoje) "quando quiser" else dt(it) } ?: x.venc?.let { "no vencimento" } ?: "não informado") }, aoTocar = null)
            Periodo.entries.mapNotNull { p -> x.rentabilidade(p)?.let { p.rotulo to it } }.takeIf { it.isNotEmpty() }?.let { l -> LinhaLista("Quanto rendeu", apoio = l.joinToString(", ") { (r, v) -> "${br(v, 1)}% $r" }, aoTocar = null) }
            S((if (x.taxaEstimada) "A corretora não informa a taxa: a previsão supõe 100% do CDI. " else "") + "Previsão, não garantia.", Modifier.padding(top = 14.dp)) }
    }
}
@Composable private fun GraficoDoInvestimento(x: Investimento, pv: PrevisaoInvestimento, modifier: Modifier, aoLer: (Int?) -> Unit) { val c = LocalCores.current; val cf = coresFin(); val v = vibrador(); val l = pv.pontos; var cur by remember(pv) { mutableStateOf<Int?>(null) }; val d0 = l[0].d; val dias = max(1, ChronoUnit.DAYS.between(d0, pv.fim).toInt()); val base = x.aplicado ?: x.valor; val g = remember { Animatable(0f) }; val calmo = LocalCalmo.current; LaunchedEffect(Unit) { if (calmo) g.snapTo(1f) else g.animateTo(1f, Mola.lenta()) }
    fun em(f: Float) = l.indices.minBy { abs(ChronoUnit.DAYS.between(d0, l[it].d) / dias.toFloat() - f) }
    fun poe(i: Int?) { if (i != cur) { if (i != null) v(Vibra.LEVE); cur = i; aoLer(i) } }
    Box(modifier.fillMaxWidth().height(150.dp).semantics { role = Role.Image; contentDescription = "Previsão até ${mesCurto(pv.fim.iso)} de ${pv.fim.year}" }.varre({ f -> val i = em(f); poe(if (cur == i) null else i) }) { f -> poe(f?.let(::em)) }) {
        val lo = minOf(base, x.valor) * .985; val hi = max(l.maxOf { it.liquido }, base) * 1.01
        Spacer(Modifier.fillMaxSize().drawWithCache { val u = 1.dp.toPx(); val pe = size.height - 24 * u; fun px(d: java.time.LocalDate) = ChronoUnit.DAYS.between(d0, d).toFloat() / dias * (size.width - 10 * u) + 3 * u
            fun py(q: Double) = pe - ((q - lo) / (hi - lo)).toFloat() * (pe - 16 * u)
            val lin = Path().apply { l.forEachIndexed { i, p -> if (i == 0) moveTo(px(p.d), py(p.liquido)) else lineTo(px(p.d), py(p.liquido)) } }; val area = Path().apply { addPath(lin); lineTo(px(l.last().d), pe); lineTo(px(d0), pe); close() }; val risco = PathEffect.dashPathEffect(floatArrayOf(4 * u, 5 * u))
            onDrawBehind { val k = g.value; drawPath(area, cf.area, alpha = k); drawContext.canvas.save(); drawContext.canvas.clipRect(0f, -10 * u, size.width * k + 6 * u, size.height); drawPath(lin, c.pl, style = Stroke(2.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawContext.canvas.restore(); drawLine(c.t2, Offset(0f, py(base)), Offset(size.width, py(base)), 1.5f * u, pathEffect = risco)
                for (q in pv.quedas) l.find { it.d == q.d }?.let { drawCircle(c.pl, 4 * u, Offset(px(it.d), py(it.liquido)), alpha = k); drawCircle(c.bg, 2.2f * u, Offset(px(it.d), py(it.liquido)), alpha = k) }
                val i = cur ?: l.lastIndex; val p = Offset(px(l[i].d), py(l[i].liquido)); if (cur != null) drawLine(c.t2, Offset(p.x, 6 * u), Offset(p.x, pe), 1.25f * u); drawCircle(c.bg, 6.75f * u, p, alpha = k); drawCircle(c.pl, 4.25f * u, p, alpha = k) } })
        Box(Modifier.matchParentSize().clearAndSetSemantics { }) { S("hoje", Modifier.align(Alignment.BottomStart), linhas = 1); S("${mesCurto(pv.fim.iso)} de ${pv.fim.year}", Modifier.align(Alignment.BottomEnd), linhas = 1); if (x.aplicado != null) S("aplicado", Modifier.align(Alignment.TopEnd).offset { val pe = 126.dp.toPx(); IntOffset(0, (pe - ((base - lo) / (hi - lo)).toFloat() * 110.dp.toPx() - 22.dp.toPx()).roundToInt()) }, linhas = 1) }
    } }
