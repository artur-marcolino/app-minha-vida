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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.CancellationException
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.pow

private class LeituraTaxas(val taxas: Taxas?, val falha: String?, val deNovo: () -> Unit)
/** CDI, IPCA e Focus do servidor; a última resposta fica guardada e vale 12 horas. */
@Composable private fun lerTaxas(): LeituraTaxas {
    val mv = LocalMv.current
    var bruto by remember { mutableStateOf(mv.prefs.getString("taxas", null)?.let { runCatching { lerJson(it).obj() }.getOrNull() }) }
    var falha by remember { mutableStateOf<String?>(null) }; var vez by remember { mutableIntStateOf(0) }
    LaunchedEffect(vez) {
        if (bruto != null && System.currentTimeMillis() - bruto!!.longo("em") < 12 * 3600_000L) return@LaunchedEffect
        falha = null
        try { val r = mv.http.api("GET", "/api/rates"); if (Taxas(r).validas) { mv.prefs.edit().putString("taxas", r.toString()).apply(); bruto = r } else falha = "O Banco Central não informou o CDI agora." }
        catch (e: CancellationException) { throw e } catch (e: Exception) { falha = e.message ?: "Não consegui buscar o CDI." }
    }
    return LeituraTaxas(remember(bruto) { bruto?.let(::Taxas)?.takeIf { it.validas } }, falha) { vez++ }
}
@Composable private fun lerInvestimentos(): List<Investimento> { val b = doc("bank"); return remember(b) { b.objetos("inv").map(::Investimento) } }

@Composable internal fun TelaCarteira() {
    val mv = LocalMv.current; val nav = LocalNav.current; val h = hojeAgora(); val banco = doc("bank"); val l = lerInvestimentos(); val pedido by PedidoBanco.estado.collectAsState()
    val lt = lerTaxas(); val mercado = mv.prefs.getBoolean("previsao.mercado", false); val temBanco = mv.eu.collectAsState().value?.sim("bank") == true
    var periodo by rememberSaveable { mutableStateOf(Periodo.SEMESTRE) }
    val pts = remember(l, lt.taxas, periodo, h, mercado) { lt.taxas?.let { Previsao(it, mercado, h).evolucao(l, periodo) } }
    val avisos = avisosBanco(banco, pedido.falha); val total = l.sumOf { it.valor }
    Tela(Area.FINANCAS, acoes = { Olho() }) {
        item(contentType = FAIXA_TODA) { AbasFinancas(true) }
        if (avisos.isNotEmpty()) item { AvisosBanco(avisos) }
        if (l.isEmpty()) item {
            JanelaFin("PATRIMONIO.DAT", Icone.bars) { Vazio("Nenhum investimento", "As posições aparecem aqui quando o banco ou a corretora está conectado.", if (temBanco) (if (pedido.rodando) "Buscando" else "Sincronizar") else null, Icone.sync) { PedidoBanco.pedir(mv) } }
        } else {
            item {
                JanelaFin("PATRIMONIO.DAT", Icone.bars) {
                    Column(Modifier.semantics(mergeDescendants = true) {}) { T("Total líquido", estilo = Letra.miudo, cor = Cor.apagado); Valor(total, estilo = Letra.numero) }
                    if (pts != null) {
                        val d = pts.last().liquido - total
                        Ganho(d, if (total > 0) d / total else null, "${periodo.rotulo}, previsão")
                        Grafico(pts, h, null, emptyList())
                        Opcoes(Periodo.entries.map { it to it.curto }, periodo) { periodo = it }
                    } else {
                        val com = l.filter { (it.aplicado ?: 0.0) > 0 }; val ap = com.sumOf { it.aplicado!! }; val g = com.sumOf { it.valor } - ap
                        if (com.isNotEmpty()) Ganho(g, g / ap, "desde a aplicação")
                        SemTaxas(lt)
                    }
                    Botao("Previsão da carteira", { nav.ir(Area.FINANCAS, "inv:*") }, icone = Icone.bars)
                }
            }
            item { JanelaFin("APLICACOES.CSV", Icone.coin) { Column { l.forEachIndexed { i, x -> LinhaValor(x.nome, x.valor, i == l.lastIndex) { nav.ir(Area.FINANCAS, "inv:${x.id}") } } } } }
        }
    }
}

@Composable private fun Ganho(v: Double, parte: Double?, quando: String) = Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Valor(abs(v), cor = if (v < 0) Cor.texto else Cor.azul, sinal = if (v < 0) Sinal.PERDA else Sinal.GANHO)
    T((if (parte != null && !LocalOculto.current) (if (parte < 0) "−" else "+") + porcento(abs(parte), 1) + " " else "") + quando, Modifier.weight(1f), Letra.miudo, Cor.apagado)
}
@Composable private fun SemTaxas(lt: LeituraTaxas) = if (lt.falha == null) T("Buscando o CDI no Banco Central…", cor = Cor.apagado) else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { T("Sem previsão agora. ${lt.falha}", cor = Cor.apagado); Botao("Tentar de novo", lt.deNovo, icone = Icone.sync) }

/** Com qual CDI a conta é feita: o de hoje até o fim, ou o que o mercado projeta. */
@Composable private fun Cenario(t: Taxas, mercado: Boolean, h: LocalDate, mudar: (Boolean) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    if (t.temFocus) Opcoes(listOf(false to "CDI de hoje", true to "Projeção do mercado"), mercado, aoMudar = mudar)
    val anos = t.selicFocus.filter { it.first >= h.year }.take(3)
    T(if (mercado && anos.isNotEmpty()) "Selic no fim do ano (Focus${t.focusEm?.let { ", ${comAno(it, h)}" }.orEmpty()}): " + anos.joinToString(", ") { (a, v) -> "$a ${porcento(v / 100, 2, 2)}" } else "CDI de ${porcento(t.cdi / 100, 2, 2)} ao ano${t.cdiEm?.let { " (${comAno(it, h)})" }.orEmpty()}, mantido até o fim", estilo = Letra.miudo, cor = Cor.apagado)
}
@Composable private fun rememberCenario(t: Taxas?): Pair<Boolean, (Boolean) -> Unit> {
    val p = LocalMv.current.prefs; var m by remember { mutableStateOf(p.getBoolean("previsao.mercado", false)) }
    return (m && t?.temFocus == true) to { m = it; p.edit().putBoolean("previsao.mercado", it).apply() }
}
private fun imposto(p: Ponto) = listOfNotNull(p.aliquota?.let { "IR ${porcento(it)}" }, if (p.iof > .005) "IOF" else null).joinToString(" + ")

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun TelaInvestimento(id: String) {
    val nav = LocalNav.current; val h = hojeAgora(); val l = lerInvestimentos(); val x = l.find { it.id == id }; val lt = lerTaxas(); val (mercado, mudarCenario) = rememberCenario(lt.taxas)
    if (x == null) { LaunchedEffect(l) { nav.voltar() }; return }
    val agora = x.agora(h); val prev = remember(x, lt.taxas, mercado, h) { lt.taxas?.let { Previsao(it, mercado, h).de(x) } }
    Tela(Area.FINANCAS, "Investimento", voltar = true, buscar = false, acoes = { Olho() }) {
        item {
            JanelaFin("POSICAO.DAT", Icone.coin) {
                T(x.nome, estilo = Letra.barra)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { for (e in x.etiquetas(h)) Etiqueta(e) }
                Column(Modifier.semantics(mergeDescendants = true) {}) { T("Líquido hoje", estilo = Letra.miudo, cor = Cor.apagado); Valor(agora.liquido, estilo = Letra.numero) }
                if (x.aplicado != null && x.aplicado!! > 0) Ganho(agora.liquido - x.aplicado!!, (agora.liquido - x.aplicado!!) / x.aplicado!!, "até agora")
                Column {
                    if (x.aplicado != null) LinhaValor("Aplicado", x.aplicado, detalhe = x.compra?.let { "em ${comAno(it, h)}" })
                    LinhaValor("Bruto", agora.bruto)
                    LinhaValor("IR" + agora.aliquota?.let { " (${porcento(it)})" }.orEmpty(), agora.ir, sinal = if (agora.ir > 0) Sinal.SAI else Sinal.NENHUM)
                    if (agora.iof > .005) LinhaValor("IOF", agora.iof, sinal = Sinal.SAI, detalhe = "zera depois de 30 dias")
                    for ((r, v) in listOf("Vence" to x.venc?.let { comAno(it, h) }, "Emissor" to x.emissorFora, "Rendeu no último mês" to x.r1?.let { porcento(it / 100, 2, 2) }, "Rendeu em 12 meses" to x.r12?.let { porcento(it / 100, 2, 2) })) if (v != null) Linha { T(r, Modifier.weight(1f).padding(vertical = 10.dp)); T(v) }
                }
            }
        }
        item {
            JanelaFin("PREVISAO.CALC", Icone.bars) {
                val t = lt.taxas
                if (t == null || prev == null) SemTaxas(lt) else {
                    Cenario(t, mercado, h, mudarCenario)
                    Grafico(prev.pontos, h, x.aplicado, prev.quedas.map { it.d })
                    Column { prev.marcos.forEachIndexed { i, m -> LinhaValor(m.rotulo, m.p.liquido, i == prev.marcos.lastIndex, listOf(comAno(m.p.d, h), imposto(m.p)).filter { it.isNotEmpty() }.joinToString(" · ")) } }
                    val f = prev.marcos.last().p; val ap = x.aplicado
                    if (ap != null && ap > 0) { val dias = maxOf(1, f.dias ?: ChronoUnit.DAYS.between(h, f.d).toInt()); Ganho(f.liquido - ap, (f.liquido - ap) / ap, "sobre o aplicado, ${porcento((f.liquido / ap).pow(365.25 / dias) - 1, 2, 2)} ao ano") }
                    T((if (x.taxaEstimada) "Taxa não informada: a conta supõe 100% do CDI. " else "") + "Previsão, não garantia.", estilo = Letra.miudo, cor = Cor.apagado)
                }
            }
        }
    }
}

@Composable internal fun TelaPrevisao() {
    val nav = LocalNav.current; val h = hojeAgora(); val l = lerInvestimentos(); val lt = lerTaxas(); val (mercado, mudarCenario) = rememberCenario(lt.taxas)
    if (l.isEmpty()) { LaunchedEffect(Unit) { nav.voltar() }; return }
    val prev = remember(lt.taxas, mercado, h) { lt.taxas?.let { Previsao(it, mercado, h) } }; val pts = remember(prev, l) { prev?.carteira(l) }
    Tela(Area.FINANCAS, "Previsão da carteira", voltar = true, buscar = false, acoes = { Olho() }) {
        item {
            JanelaFin("PREVISAO.CALC", Icone.bars) {
                val t = lt.taxas
                if (t == null || prev == null || pts == null) SemTaxas(lt) else {
                    Cenario(t, mercado, h, mudarCenario)
                    Grafico(pts, h, null, emptyList())
                    Column {
                        LinhaValor("Hoje", l.sumOf { it.valor }); LinhaValor("Em 1 ano", remember(prev, l) { l.sumOf { prev.em(it, h.plusDays(365)).liquido } })
                        LinhaValor("Em ${comAno(pts.last().d, h)}", pts.last().liquido, true)
                    }
                    T("Previsão, não garantia. O que vence fica parado, sem reinvestir.", estilo = Letra.miudo, cor = Cor.apagado)
                }
            }
        }
        if (prev != null) item {
            JanelaFin("VENCIMENTOS.CSV", Icone.cal) { Column { l.forEachIndexed { i, x -> val p = remember(prev, x) { prev.em(x, x.venc ?: h.plusDays(730)) }; LinhaValor(x.nome, p.liquido, i == l.lastIndex, if (x.venc != null) "no vencimento, ${comAno(x.venc!!, h)}" else "em 2 anos") { nav.ir(Area.FINANCAS, "inv:${x.id}") } } } }
        }
    }
}

/** Linha do valor líquido no tempo. Tocar ou arrastar lê um ponto; ref = valor aplicado; marcas = dias em que o IR cai. */
@Composable private fun Grafico(pts: List<Ponto>, h: LocalDate, ref: Double?, marcas: List<LocalDate>) {
    if (LocalOculto.current) return T("Valores ocultos", Modifier.fillMaxWidth().background(Cor.campo).relevo(true).padding(vertical = 40.dp), cor = Cor.apagado, alinhar = androidx.compose.ui.text.style.TextAlign.Center)
    var sel by remember(pts) { mutableIntStateOf(pts.lastIndex) }
    val p = pts[sel.coerceIn(0, pts.lastIndex)]; val vs = pts.map { it.liquido } + listOfNotNull(ref)
    val folga = ((vs.max() - vs.min()) * .12).takeIf { it > 0 } ?: (vs.max() * .02 + 1); val lo = vs.min() - folga; val hi = vs.max() + folga
    val total = maxOf(1L, ChronoUnit.DAYS.between(pts[0].d, pts.last().d)).toFloat()
    fun parte(q: Ponto) = ChronoUnit.DAYS.between(pts[0].d, q.d) / total
    fun ler(x: Float, l: Int) { val a = x / l; sel = pts.indices.minBy { abs(parte(pts[it]) - a) } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { T(if (p.d == h) "hoje" else comAno(p.d, h), Modifier.weight(1f), Letra.miudo, Cor.apagado); Valor(p.liquido) }
        Canvas(Modifier.fillMaxWidth().height(150.dp).background(Cor.campo).relevo(true).padding(2.dp)
            .semantics { contentDescription = "Gráfico: de ${dinheiro(pts[0].liquido)} hoje a ${dinheiro(pts.last().liquido)} em ${comAno(pts.last().d, h)}" }
            .pointerInput(pts) { detectTapGestures { ler(it.x, size.width) } }.pointerInput(pts) { detectHorizontalDragGestures { c, _ -> c.consume(); ler(c.position.x, size.width) } }) {
            val m = 6.dp.toPx()
            fun x(q: Ponto) = m + parte(q) * (size.width - 2 * m)
            fun y(v: Double) = ((hi - v) / (hi - lo)).toFloat() * size.height
            val traco = Path().apply { pts.forEachIndexed { i, q -> if (i == 0) moveTo(x(q), y(q.liquido)) else lineTo(x(q), y(q.liquido)) } }
            drawPath(Path().apply { addPath(traco); lineTo(x(pts.last()), size.height); lineTo(x(pts[0]), size.height); close() }, Cor.lilas)
            val tr = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
            if (ref != null) drawLine(Cor.apagado, Offset(0f, y(ref)), Offset(size.width, y(ref)), 1.dp.toPx(), pathEffect = tr)
            drawPath(traco, Cor.azul, style = Stroke(2.dp.toPx()))
            val q4 = 4.dp.toPx()
            fun quadro(q: Ponto, cor: androidx.compose.ui.graphics.Color) = drawRect(cor, Offset(x(q) - q4, y(q.liquido) - q4), Size(q4 * 2, q4 * 2))
            for (q in pts) if (q.d in marcas) quadro(q, Cor.ambar)
            drawLine(Cor.texto, Offset(x(p), 0f), Offset(x(p), size.height), 1.dp.toPx(), pathEffect = tr); quadro(p, Cor.azul)
        }
        Row { T("hoje", Modifier.weight(1f), Letra.miudo, Cor.apagado); T(comAno(pts.last().d, h), estilo = Letra.miudo, cor = Cor.apagado) }
        if (ref != null) T("Tracejado: aplicado", estilo = Letra.miudo, cor = Cor.apagado)
    }
}
