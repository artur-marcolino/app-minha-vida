package app.minhavida.novo.financas

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/* A aba Futuro: a sobra guardada por anos, com a faixa de 8 em 10, a meta e de que é feito o valor. */

/** Os textos que dependem de contas mais longas: refeitos fora da linha da tela, no máximo a cada 70 ms enquanto o dedo anda. */
@Immutable private class Resultado(val meta: Double, val chega: Chegada, val curto: Boolean, val fim: FaixaFutura, val outro: Double?, val chegaOutro: Chegada?, val guardou: Double, val rendeu: Double, val ir: Double, val aoContrario: Double)
private data class Conta(val p: Projecao, val ap: Double, val ap2: Double?, val anos: Int, val meta: Double, val real: Boolean, val inv: Double)
private fun Conta.faz(): Resultado { val m = anos * 12.0; val fim = p.em(ap, m, real); val ch = p.chegada(ap, meta, real); val dt = p.detalhe(ap, anos * 12, real); val corrido = p.em(ap, m, !real)
    // em dinheiro de cada época o aporte sobe com a inflação: vale a média dela no caminho
    val sobe = if (real) 1.0 else { val f0 = p.em(ap, m, true).p50; if (f0 > 0) fim.p50 / f0 else 1.0 }; val infl = if (sobe > 1.0001) (sobe - 1) / ln(sobe) else 1.0; val guardou = inv + ap * m * infl
    return Resultado(meta, ch, false, fim, ap2?.let { p.em(it, m, real).p50 }, ap2?.let { p.chegada(it, meta, real) }, guardou, fim.p50 + dt.ir - guardou, dt.ir, corrido.p50) }

/** Tudo o que a aba mostra num momento. Escondida, ela guarda a última e só se refaz quando ele para de mexer: arrastar o teto não paga pelo futuro que não se vê. */
@Immutable private data class FotoDoFuturo(val p: Projecao, val rascunho: Boolean, val ap: Double, val outra: Cena?, val ap2: Double?, val anos: Int, val meta: Double, val real: Boolean, val cursor: Double?, val cena: Cena, val aoVivo: Boolean, val sHoje: Double, val sTeto: Double?, val sPlano: Double?, val maior: Double, val jm: Double, val jh: Double, val juro: Double?)
private fun Financas.foto(): FotoDoFuturo? { val p = projecao ?: return null; if (taxas == null) return null; val q = quadro ?: return null; val s = { c: Cena -> Math.round(sobraEm(c)).toDouble() }; val o = outra
    return FotoDoFuturo(p, p !== base, aporte, o, o?.let(s), anos, meta, real, cursor, cenaVista, simNoFuturo && sim != null, s(Cena.HOJE), if (q.custo.total > teto + .5) s(Cena.TETO) else null, if (planoVisto != null) s(Cena.PLANO) else null, maiorAporte, juroMercado * 100, juroDeHoje * 100, juro?.times(100)) }

@Composable internal fun ParteFuturo(f: Financas, q: Quadro, e: EstadoDoLeque, fo: Formato, ir: Destinos, altura: Dp = 226.dp, visivel: Boolean = true) {
    val guardada = remember(f) { mutableStateOf(Snapshot.withoutReadObservation { f.foto() }) }
    val x = if (visivel) f.foto().also { z -> SideEffect { guardada.value = z } } else guardada.value
    LaunchedEffect(visivel, f) { if (!visivel) snapshotFlow { f.foto() }.collectLatest { delay(700); guardada.value = it } }
    if (x == null) SemTaxas(f, q, ir) else OFuturo(f, q, e, fo, ir, altura, visivel, x)
}
@Composable private fun OFuturo(f: Financas, q: Quadro, e: EstadoDoLeque, fo: Formato, ir: Destinos, altura: Dp, visivel: Boolean, x: FotoDoFuturo) {
    val c = LocalCasca.current; val esc = escrita(); val calmo = LocalCalmo.current; val p = x.p; val ap = x.ap; val anos = x.anos; val real = x.real; val direto = remember { booleanArrayOf(true) }; val hoje = q.dia
    val alvo = AlvoDoLeque(p, ap, x.ap2, when (x.outra) { Cena.TETO -> "no teto"; Cena.PLANO -> "no seu plano"; Cena.HOJE -> "como está"; else -> "" }, anos * 12.0, x.meta, real, x.cursor)
    Snapshot.withoutReadObservation { if (e.alvo == null) { e.usa(alvo, true); if (calmo) e.aberto() } }
    // enquanto simula no computador, a faixa anda com o dedo
    SideEffect { e.usa(alvo, direto[0] || x.aoVivo || f.pegou); direto[0] = false }
    LaunchedEffect(visivel) { if (visivel && e.m["abre"] == 0.0) e.abre() }

    /* ---------- o que se lê no cursor: desenhado a cada quadro ---------- */
    fun quando(m: Double) = if (m >= e.m["meses"] - .5) "Em ${duracao(anos * 12.0)}, ${quandoChega(anos * 12.0, hoje)}" else "Em ${duracao(m)}, ${quandoChega(m, hoje)}"
    val mesParado = x.cursor ?: (anos * 12.0); val parado = remember(p, ap, mesParado, real) { p.em(ap, mesParado, real) }
    fun faixa(z: FaixaFutura) = if (esc.oculto) "" else "de ${esc.k(z.p10)} a ${esc.k(z.p90)}, 8 vezes em 10"
    Column(Modifier.fillMaxWidth().padding(top = if (fo.pc) 12.dp else 14.dp)) {
        NumeroDesenhado("Em ${duracao(mesParado)}, ${quandoChega(mesParado, hoje)}", Modifier.fillMaxWidth(), LETRA_LINHA.copy(lineHeight = 24.sp), cor = Cor.t2) { e.le()?.let { quando(it.first) }.orEmpty() }
        NumeroDesenhado(esc.k(parado.p50), Modifier.fillMaxWidth(), if (fo.pc) LETRA_NUMERO.copy(fontSize = 52.sp, lineHeight = 56.sp) else LETRA_NUMERO) { e.le()?.let { esc.k(it.second.p50) }.orEmpty() }
        NumeroDesenhado(faixa(parado), Modifier.fillMaxWidth().padding(top = 4.dp), Letra.s, cor = Cor.t2) { e.le()?.let { faixa(it.second) }.orEmpty() }
    }
    if (q.mesa.renda > 0) Cenarios(f, fo, esc, x.cena, x.sHoje, x.sTeto, x.sPlano, visivel)
    else LinhaLista("Quanto você recebe por mês?", Modifier.padding(top = 10.dp), "Com o salário, a sobra entra sozinha aqui", Icone.trendUp, fim = { Ic(Icone.caretRight, 18.dp, Cor.t2) }) { c.folhaRenda(f) }

    Leque(e, esc, q.hoje.year, Modifier.padding(top = 12.dp), altura, aoLer = { m -> f.cursor = m }, aoMeta = { n, fim -> f.pegou = !fim; if (fim) f.gravarMeta(n) else f.meta = n }, aoTocarMeta = { c.folhaMeta(f) })

    /* ---------- réguas ---------- */
    val sHoje = x.sHoje; val sTeto = x.sTeto; val sPlano = x.sPlano; val t2 = Cor.t2
    // com o dedo na régua a escala não encolhe: o valor fugiria dele
    val maior = remember { doubleArrayOf(0.0) }; if (!f.pegou || x.maior > maior[0]) maior[0] = x.maior
    ReguaFin("Guardar por mês", ap, 0.0, maior[0], 10.0, curva = 1.7, marcas = remember(sHoje, sTeto, sPlano) { listOfNotNull(sHoje.takeIf { it > 0 }, sTeto, sPlano) }, texto = { z -> comApoio(if (z == sHoje && z > 0) "como está" else if (z == sTeto) "no teto" else if (z == sPlano) "no plano" else "", esc.r(z), t2) }) { z, fim ->
        direto[0] = true; f.pegou = !fim; val k = if (z == sHoje && z > 0) Cena.HOJE else if (z == sTeto) Cena.TETO else if (z == sPlano) Cena.PLANO else Cena.LIVRE; if (fim) f.escolherCena(k, z) else { f.guardarPorMes(z); f.cena = k } }
    ReguaFin("Por quanto tempo", anos.toDouble(), 1.0, 35.0, 1.0, texto = { z -> comApoio("", "${z.roundToInt()} ${plural(z.roundToInt(), "ano")}", t2) }) { z, fim -> direto[0] = true; f.pegou = !fim; val n = z.roundToInt(); if ((f.cursor ?: 0.0) >= n * 12) f.cursor = null; if (fim) f.gravarPrazo(n) else f.anos = n }
    val jm = x.jm; val jh = x.jh
    val grande = LocalDensity.current.fontScale > 1.15f // com a letra grande, o apoio inteiro encostava no nome da régua
    ReguaFin("Acima da inflação", x.juro ?: jm, 0.0, max(10.0, ceil(max(jm, jh))), .1, marcas = remember(jm, jh) { listOf(jm, jh) }, texto = { z -> comApoio(if (abs(z - jm) < .04) (if (grande) "mercado" else "o mercado prevê") else if (abs(z - jh) < .04) (if (grande) "hoje" else "juro de hoje") else "", br(z, 1) + "%", t2) }) { z, fim -> direto[0] = true; f.pegou = !fim; f.juro = if (abs(z - jm) < .04) null else z / 100; f.pedeProjecao(!fim) }

    /* ---------- o que isso quer dizer ---------- */
    val agora = rememberUpdatedState(Conta(p, ap, x.ap2, anos, x.meta, real, q.inv.sumOf { it.valor })); val res = remember { mutableStateOf(if (visivel) agora.value.faz() else null) }
    LaunchedEffect(Unit) { snapshotFlow { agora.value }.conflate().collect { z -> res.value = withContext(CONTAS_FIN) { z.faz() }; delay(70) } }
    Consequencias(f, res, esc, x.meta, anos, x.cena, x.outra, real, x.rascunho && f.pegou, hoje)
    DeOndeParte(q, ir); LinhaLista("O que a previsão supõe", apoio = "Previsão, não garantia", fim = { Ic(Icone.caretRight, 18.dp, Cor.t2) }) { c.folhaHipoteses(f) }
}
/** Os cenários. O escolhido fica sempre inteiro à vista. */
@Composable private fun Cenarios(f: Financas, fo: Formato, esc: Escrita, cena: Cena, sHoje: Double, sTeto: Double?, sPlano: Double?, visivel: Boolean) { val v = vibrador(); val calmo = LocalCalmo.current; val rola = rememberScrollState(); val lugares = remember { HashMap<Cena, LayoutCoordinates>() }
    val cenas = listOfNotNull(Triple(Cena.HOJE, "Como está", sHoje), sTeto?.let { Triple(Cena.TETO, "No teto", it) }, sPlano?.let { Triple(Cena.PLANO, "No plano", it) })
    LaunchedEffect(cena, cenas.size, visivel) { withFrameNanos { }; val l = lugares[cena]?.takeIf { it.isAttached } ?: return@LaunchedEffect; val alvoX = (l.positionInParent().x - (rola.viewportSize - l.size.width) / 2).roundToInt().coerceIn(0, rola.maxValue); if (calmo) rola.scrollTo(alvoX) else rola.animateScrollTo(alvoX, muda(Tempo.T4)) }
    Fila(if (fo.pc) 0.dp else fo.margem, Modifier.padding(top = 14.dp), rola = rola) { for ((k, n, s) in cenas) key(k) { FichaComValor(n, esc.r(s), cena == k, Modifier.onPlaced { lugares[k] = it }) { v(Vibra.LEVE); f.pararDeSimular(); f.escolherCena(k) } } } }
/** Quando a meta chega, a diferença para o outro caminho e de que é feito o valor. */
@Composable private fun Consequencias(f: Financas, res: State<Resultado?>, esc: Escrita, meta: Double, anos: Int, cena: Cena, outra: Cena?, real: Boolean, curto: Boolean, hoje: String) {
    val r = res.value ?: return; val c = LocalCasca.current; val v = vibrador(); val ch = r.chega; val km = esc.k(meta); val ultimo = hoje.take(4).toInt() + 35
    Column(Modifier.padding(top = 18.dp)) {
        LinhaLista(if (ch.meio == null) (if (curto) "$km em mais de $anos ${plural(anos, "ano")}" else "$km não chega em 35 anos") else if (ch.meio!! < .5) "$km você já tem" else "$km em ${duracao(ch.meio!!)}", apoio = if (ch.meio == null) "Mais por mês ou uma meta menor muda isso" else if (ch.meio!! < .5) "Suba a meta para ver quando chega" else "entre ${quandoChega(ch.cedo ?: 0.0, hoje).takeLast(4)} e ${ch.tarde?.let { quandoChega(it, hoje).takeLast(4) } ?: "depois de $ultimo"}, 8 vezes em 10",
            icone = Icone.flag, estilo = Letra.forte) { c.folhaMeta(f) }
        if (outra != null && r.outro != null) { val o = r.chegaOutro; val d = if (cena == Cena.HOJE) r.outro - r.fim.p50 else r.fim.p50 - r.outro; val nome = if (outra == Cena.TETO) "No teto" else "No seu plano"; val meses = if (ch.meio != null && o?.meio != null) abs(o.meio!! - ch.meio!!).roundToInt() else 0; val antes = if (cena == Cena.HOJE) (o?.meio ?: 0.0) < (ch.meio ?: 0.0) else (ch.meio ?: 0.0) < (o?.meio ?: 0.0)
            LinhaLista(if (esc.oculto) "Comparação dos dois caminhos" else if (abs(d) < 500) "Por enquanto, igual a como está" else if (cena == Cena.HOJE) "$nome, ${esc.k(abs(d))} ${if (d >= 0) "a mais" else "a menos"}" else "${esc.k(abs(d))} ${if (d >= 0) "a mais" else "a menos"} do que como está", apoio = if (meses >= 1) "e a meta chega ${duracao(meses.toDouble())} ${if (antes) "antes" else "depois"}" else "com a mesma meta", icone = Icone.arrowsDownUp, estilo = Letra.forte) { v(Vibra.LEVE); f.pararDeSimular(); f.escolherCena(outra) } }
    }
    val m1 = maxOf(r.guardou, r.rendeu, 1.0); Bloco("De que são feitos os ${esc.k(r.fim.p50)}", Modifier.padding(top = 26.dp, bottom = 4.dp)); val cf = coresFin()
    for ((n, z, cor) in listOf(Triple("O que você guardou", r.guardou, Cor.pl), Triple("O que rendeu", r.rendeu, Cor.pl), Triple("Imposto no resgate", -r.ir, cf.clara))) Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp)) { Row { T(n, Modifier.weight(1f)); Valor((if (z < 0 && !esc.oculto) "−" else "") + esc.k(abs(z))) }; Progresso((abs(z) / m1).toFloat(), Modifier.padding(top = 5.dp), 6.dp, cor) }
    LinhaChave("Descontar a inflação", real, apoio = (if (real) "valor corrido: " else "em dinheiro de hoje: ") + esc.k(r.aoContrario)) { v(Vibra.LEVE); f.descontar(it) }
}
@Composable private fun DeOndeParte(q: Quadro, ir: Destinos) { val esc = escrita(); Bloco("De onde parte", Modifier.padding(top = 26.dp, bottom = 4.dp))
    if (q.inv.isEmpty()) T("Nenhum investimento ligado. A conta começa do zero, só com o que você guardar.", Modifier.padding(vertical = 4.dp), cor = Cor.t2)
    for (x in q.inv) key(x.id) { val o = rememberOrigem(); LinhaLista(x.nome, Modifier.origem(o), listOfNotNull(x.taxa.ifEmpty { null }, x.venc?.let { "vence em ${mesCurto(it.iso)} de ${it.year}" }).joinToString(", "), fim = { Valor(esc.r(x.valor)) }) { ir.investimento(x.id, o) } }
    if (q.inv.isNotEmpty()) LinhaLista("Hoje, sem o imposto", estilo = Letra.forte, fim = { Valor(esc.r(q.inv.sumOf { it.valor }), forte = true) }, aoTocar = null) }
/** Sem o CDI a conta seria chute: mostra só o que existe. */
@Composable private fun SemTaxas(f: Financas, q: Quadro, ir: Destinos) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) { if (f.semTaxas) Vazio("Sem previsão agora.", "O Banco Central não respondeu, e sem o CDI a conta seria chute. O que você já tem está logo abaixo.", botao = if (f.buscandoTaxas) "Buscando" else "Tentar de novo") { f.mv.escopo.launch { f.lerTaxas() } } else Carregando() }
    LaunchedEffect(Unit) { f.lerTaxas() }; DeOndeParte(q, ir) }
