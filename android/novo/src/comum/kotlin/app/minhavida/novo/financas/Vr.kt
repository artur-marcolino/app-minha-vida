package app.minhavida.novo.financas

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/* A aba VR. Uma pergunta só: chega até a próxima recarga? O pote é separado do salário e registrado à mão. */

internal fun pontoNoVr(v: Vale?) = v != null && !v.pedirSaldo && v.estado in setOf(EstadoVr.ACIMA, EstadoVr.PARADO, EstadoVr.ACABOU)

@Stable internal class EstadoDoVr(val m: Molas) {
    var v by mutableStateOf<Vale?>(null); private set; var pegou by mutableStateOf(false); var semPilula by mutableStateOf(false)
    /** Até que dia do ciclo ele puxou, enquanto puxa. */ var puxa by mutableStateOf<Int?>(null); internal var k0 = 0.0
    var larg = 0f; internal var topo = 0f; internal var pe = 0f; internal var folga = 0f; internal var lugar: LayoutCoordinates? = null; internal var degraus: List<Pair<Int, Double>> = emptyList()
    /** saldo; fim cedo, no meio e tarde, em dias do ciclo; e onde está a pílula */
    fun alvo(v: Vale): List<Pair<String, Double>> { val p = v.passados.toDouble(); fun d(i: Int) = p + (v.fim?.get(i) ?: v.faltam)
        return listOf("s" to max(0.0, v.saldo), "a" to d(0), "b" to d(1), "c" to d(2), "k" to p + min(v.fim?.get(1) ?: v.faltam, v.faltam)) }
    fun usa(n: Vale, ja: Boolean) { v = n; degraus = degrausVr(n); if (pegou) return; for ((k, x) in alvo(n)) if (ja) m.poe(k, x, .02) else m.vai(k, x, if (k == "s") .4 else .02) }
    fun solta() { pegou = false; puxa = null; val n = v ?: return; m.poe("b", m["k"], .02); for ((k, x) in alvo(n)) m.vai(k, x, .02) }
    fun x(dia: Double): Float { val t = v?.total ?: 1; return (dia / t * (larg - 4 * folga) + 2 * folga).toFloat() }
    fun y(s: Double): Float = (topo + (1 - max(0.0, s) / max(1.0, v?.credito ?: 1.0)) * (pe - topo)).toFloat()
    /** O contorno da área de saldo: é nisso que "Passou do VR" se transforma. */
    fun forma(n: Int = 24): Pair<List<Offset>, List<Offset>>? { val q = v ?: return null; if (larg < 2) return null; val l = (0..n).map { i -> val d = (q.passados + .5) * i / n; val s = degraus.lastOrNull { it.first + .5 <= d + .01 }?.second ?: q.credito; x(d) to y(s) }; return l.map { Offset(it.first, it.second) } to l.map { Offset(it.first, pe) } }
}
@Composable internal fun rememberVr(): EstadoDoVr { val m = rememberMolas(240.0); return remember(m) { EstadoDoVr(m) } }

@Composable private fun GraficoDoVr(e: EstadoDoVr, v: Vale, modifier: Modifier = Modifier, altura: Dp = 206.dp) {
    val cf = coresFin(); val c = LocalCores.current; val vib = vibrador(); val tm = rememberTextMeasurer(24); val est = remember { Letra.s.copy(lineHeight = 20.sp).coluna() }; val ide = remember { Path() }; val lin = remember { Path() }; val area = remember { Path() }; val cun = remember { Path() }; val acabou = v.estado == EstadoVr.ACABOU; val tem = !acabou && v.fim != null && v.estado != EstadoVr.VAZIO; val puxa = e.puxa
    val fimDito = somaDias(v.de, min(v.total, v.passados + (v.fim?.get(1) ?: v.faltam)))
    Box(modifier.fillMaxWidth().height(altura).onPlaced { e.lugar = it }.semantics { role = Role.Image; contentDescription = if (acabou) "Acabou em ${diaCurto(v.acabou!!)}" else if (tem) "Neste ritmo, dura até ${diaCurto(fimDito)}. A recarga é em ${diaCurto(v.ate)}" else "Do dia ${diaCurto(v.de)} até a recarga em ${diaCurto(v.ate)}" }) {
        Spacer(Modifier.matchParentSize().onSizeChanged { e.larg = it.width.toFloat() }.drawBehind { val u = 1.dp.toPx(); e.folga = u; e.topo = 12 * u; e.pe = size.height - 44 * u; val m = e.m; val t = v.total.toDouble(); val p = v.passados; val w = size.width; val y0 = e.pe; val puxando = e.puxa != null; val k = m["k"]; val s = m["s"]
            ide.rewind(); ide.moveTo(e.x(0.0), e.y(v.credito)); ide.lineTo(e.x(t), y0); drawPath(ide, c.t2, style = Stroke(1.5f * u, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(.1f, 7 * u))))
            // degraus de cada dia; o último anda com o saldo
            val xh = e.x(p + .5); val dif = s - max(0.0, v.saldo); lin.rewind(); lin.moveTo(e.x(0.0), e.y(v.credito)); var y = e.y(v.credito); e.degraus.forEachIndexed { i, (d, q) -> if (d <= p) { val x = e.x(d + .5); lin.lineTo(x, y); y = e.y(if (i == e.degraus.lastIndex) q + dif else q); lin.lineTo(x, y) } }; lin.lineTo(xh, y)
            area.rewind(); area.addPath(lin); area.lineTo(xh, y0); area.lineTo(e.x(0.0), y0); area.close(); val sy = e.y(s)
            // de hoje em diante: a faixa de 8 em 10 e o meio. Quem passa da recarga sai pela direita com o que sobra
            fun ponta(q: Double) = if (q <= t) Offset(e.x(q), y0) else Offset(e.x(t), e.y(s * (1 - (t - p) / (q - p))))
            val a = m["a"]; val z = m["c"]
            if (tem) { val pa = ponta(a); val pc = ponta(z); cun.rewind(); cun.moveTo(xh, sy); cun.lineTo(pa.x, pa.y); if (a <= t && z > t) cun.lineTo(e.x(t), y0); cun.lineTo(pc.x, pc.y); cun.close(); drawPath(cun, cf.f8, alpha = if (puxando) .35f else 1f) }
            drawPath(area, cf.area); drawPath(lin, c.pl, style = Stroke(2.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (tem || puxando) drawLine(c.pl, Offset(xh, sy), ponta(if (puxando) k else m["b"]), 2 * u, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(u, 5 * u)))
            drawLine(c.ln, Offset(0f, y0), Offset(w, y0), u)
            // os dias sem VR
            val ini = if (acabou) diasEntre(v.de, v.acabou!!) + .5 else if (tem) min(t, if (puxando) k else m["b"]) else t; if (t - ini > .3) drawLine(c.ac, Offset(min(e.x(t), e.x(ini) + 3 * u), y0), Offset(e.x(t), y0), 6 * u, StrokeCap.Round)
            drawCircle(c.bg, 6.75f * u, Offset(xh, sy)); drawCircle(c.pl, 4.25f * u, Offset(xh, sy)); val yl = size.height - 20 * u
            fun diz(x: String, em: Float, yy: Float, cor: Color) = drawText(tm.measure(x, est), cor, Offset(em, yy))
            diz(diaCurto(v.de), 0f, yl, c.t2); val fim = tm.measure(diaCurto(v.ate), est); drawText(fim, c.t2, Offset(w - fim.size.width, yl)); if (xh > 62 * u && xh < w - 80 * u) diz("hoje", xh - 16 * u, yl, c.t2)
            val falta = (t - ini).roundToInt(); if (falta > 1) { val tl = tm.measure("$falta dias sem VR", est); val meio = (e.x(ini) + e.x(t)) / 2; val px = (e.x(min(t, if (puxando) k else m["b"])) - 37 * u).coerceIn(0f, w - 74 * u); val x = if (tem) max(meio - tl.size.width / 2, px + 78 * u) else meio - tl.size.width / 2; if (e.x(t) - e.x(ini) > (if (tem) 37 else 0) * u + tl.size.width * .92f) drawText(tl, c.ac, Offset(x.coerceAtMost(w - tl.size.width), y0 + 5 * u)) }
        })
        if (tem) Box(Modifier.offset { val w = e.larg; val px = 74.dp.toPx(); IntOffset((e.x(min(v.total.toDouble(), e.m["k"].let { k -> if (e.puxa != null) k else min(e.m["b"], v.total.toDouble()) })) - px / 2).coerceIn(0f, max(0f, w - px)).roundToInt(), (altura.toPx() - 44.dp.toPx() - 24.dp.toPx()).roundToInt()) }.graphicsLayer { alpha = if (e.semPilula) 0f else 1f }
            .puxaPilula(false, comeca = { e.k0 = min(v.total.toDouble(), e.m["b"]); e.pegou = true; e.m.poe("k", e.k0, .02); e.puxa = e.k0.roundToInt(); vib(Vibra.LEVE) }, move = { dx -> val k = (e.k0 + dx / (e.larg - 4 * e.folga) * v.total).coerceIn(v.passados + 1.0, v.total.toDouble()); e.m.poe("k", k, .02); val d = k.roundToInt(); if (d != e.puxa) { e.puxa = d; vib(if (d == v.total) Vibra.MEDIO else Vibra.LEVE) } }, fim = { vib(Vibra.LEVE); e.solta() }, toque = {})
            .setas { n -> val d = ((e.puxa ?: min(v.total, e.m["b"].roundToInt())) + n).coerceIn(v.passados + 1, v.total); e.m.poe("k", d.toDouble(), .02); e.puxa = d }.size(74.dp, 48.dp)
            .semantics { contentDescription = "Até que dia o VR precisa durar"; val at = puxa ?: diasEntre(v.de, fimDito); stateDescription = diaCurto(somaDias(v.de, at)); progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat(), (v.passados + 1f)..max(v.passados + 1.5f, v.total.toFloat())); setProgress { x -> val d = x.roundToInt().coerceIn(v.passados + 1, v.total); e.m.poe("k", d.toDouble(), .02); e.puxa = d; true } }) {
            CorpoDaPilula(e.pegou) { diaCurto(somaDias(v.de, (if (e.puxa != null) e.m["k"] else min(e.m["b"], v.total.toDouble())).roundToInt().coerceIn(0, v.total))) } }
    }
}

/** O que se diz: antes de acabar, o dia; depois, quanto já saiu do salário. */
internal fun fraseDoVr(v: Vale, hoje: String, puxa: Int?, e: Escrita): Pair<String, String> = when {
    puxa != null -> { val x = v.saldo / max(1, puxa - v.passados); (if (puxa >= v.total) "Até a recarga: ${e.r(x)} por dia" else "Até ${diaDaSemana(somaDias(v.de, puxa))}: ${e.r(x)} por dia") to (if (v.ritmo <= 0) "ainda sem ritmo para comparar" else if (x < v.ritmo) "hoje o ritmo é ${e.r(v.ritmo)}: ${e.r(v.ritmo - x)} a menos" else "cabe no ritmo de hoje, ${e.r(v.ritmo)}") }
    v.estado == EstadoVr.VAZIO -> "Registre o primeiro gasto" to "${e.r(v.saldo)} para ${v.faltam} ${plural(v.faltam, "dia")}. Com uma semana eu já digo até quando dura."
    v.estado == EstadoVr.ACABOU -> "Acabou ${noDia(v.acabou ?: hoje)}" to if (v.fora > 0) "${e.r(v.fora)} de comida já saíram do salário desde então" else "${plural(v.faltam, "falta", "faltam")} ${v.faltam} ${plural(v.faltam, "dia")} para a recarga"
    v.estado == EstadoVr.PARADO -> "${v.parado} dias sem registro" to "Digite o saldo do aplicativo e a conta volta a ficar certa"
    v.ritmo <= 0 || v.fim == null -> "Ainda sem ritmo" to "Com uma semana de registro eu digo até quando dura."
    v.chance >= .5 -> (if (v.estado == EstadoVr.COMECO) "Recarregou. Está no ritmo" else "Chega até a recarga") to if (v.sobra > 1) "com sobra perto de ${e.r(v.sobra)}, no ritmo de ${e.r(v.ritmo)} por dia" else "no ritmo de ${e.r(v.ritmo)} por dia"
    else -> { val d = somaDias(hoje, v.fim!![1]); val n = diasEntre(d, v.ate); "Neste ritmo, acaba ${noDia(d)}" to (if (n > 0) "$n ${plural(n, "dia")} antes da recarga. " else "no dia da recarga. ") + "O ritmo é ${e.r(v.ritmo)} por dia." }
}

@Composable internal fun ParteVr(f: Financas, q: Quadro, e: EstadoDoVr, fo: Formato, ir: Destinos, altura: Dp = 206.dp) {
    val c = LocalCasca.current; val esc = escrita(); val v = q.vale; val direto = remember { booleanArrayOf(true) }
    if (v == null) { SemRegra(f, q); return }
    if (v.pedirSaldo) { PrimeiroSaldo(f, q, v); return }
    if (e.v == null) e.usa(v, true); SideEffect { if (e.v !== v) e.usa(v, direto[0]); direto[0] = false }
    val num = if (fo.pc) LETRA_NUMERO.copy(fontSize = 52.sp, lineHeight = 56.sp) else LETRA_NUMERO; val acabou = v.estado == EstadoVr.ACABOU
    Row(Modifier.fillMaxWidth().padding(top = if (fo.pc) 6.dp else 14.dp), Arrangement.spacedBy(10.dp), Alignment.Bottom) {
        Column(Modifier.weight(1f)) { T("Resta no ${nomeDoVr(v.mes, q.dia)}", cor = Cor.t2, linhas = 1); NumeroGrande(max(0.0, v.saldo), Modifier.fillMaxWidth(), estilo = num) { esc.r(it) } }
        Column(Modifier.padding(bottom = 2.dp), horizontalAlignment = Alignment.End) { T(if (acabou) "para a recarga" else "dá por dia", cor = Cor.t2, linhas = 1); T(if (acabou) "${v.faltam} ${plural(v.faltam, "dia")}" else esc.r(v.porDia), estilo = LETRA_NUMERO2.coluna(), linhas = 1) }
    }
    val (a, b) = fraseDoVr(v, q.dia, e.puxa, esc)
    Box(Modifier.padding(top = 4.dp).heightIn(min = 48.dp), Alignment.CenterStart) { T(a, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Letra.t1, linhas = 2) }; S(b, linhas = 2)
    GraficoDoVr(e, v, Modifier.padding(top = 16.dp), altura)
    val rap = remember(q.vr) { rapidosVr(q.vr) }
    Fila(if (fo.pc) 0.dp else fo.margem, Modifier.padding(top = 18.dp)) {
        if (v.estado == EstadoVr.PARADO) { Botao("Acertar pelo saldo", { c.folhaAcertar(f) }, tom = Tom.PRINCIPAL); Botao("Registrar", { c.folhaRegistrar(f, null) }) }
        else { Botao("Registrar", { c.folhaRegistrar(f, null) }, tom = Tom.PRINCIPAL); for (r in rap) key(r.desc) { FichaComValor(r.desc, esc.r(r.valor), false, Modifier.semantics { contentDescription = "Registrar de novo ${r.desc}, ${esc.r2(r.valor)}" }) { f.registrarVr(c, esc, r.valor, q.dia, r.desc) } } }
    }
    val o = rememberOrigem()
    LinhaLista("Passou do VR em ${nomeDoMes(q.mes)}", Modifier.padding(top = 18.dp).origem(o), "comida que saiu do salário", Icone.forkKnife, fim = { Valor(esc.r(v.foraMes), forte = true) }) { ir.categoria(CAT_COMIDA, o) }
    if (v.estado != EstadoVr.PARADO) LinhaLista("Acertar pelo saldo", apoio = "com o número do aplicativo", icone = Icone.arrowsClockwise, fim = { Ic(Icone.caretRight, 18.dp, Cor.t2) }) { c.folhaAcertar(f) }
    if (v.reg.isNotEmpty()) Registros(f, v.reg.asReversed(), "Desde a recarga", q)
    val ant = v.ciclos.getOrNull(v.ciclos.size - 2); val a1 = q.regraVr
    LinhaLista("Próxima recarga ${noDia(v.ate)}", Modifier.padding(top = 18.dp), "se cair em outro dia, corrija só esta", Icone.calendarBlank, fim = { Ic(Icone.caretRight, 18.dp, Cor.t2) }) { c.folhaDaRecarga(f) }
    LinhaLista("Recarga de ${esc.r(a1.valor)}", apoio = a1.texto() + "; " + (if (v.veio > 0) "veio com ${esc.r(v.veio)} do ${ant?.let { nomeDoVr(it.mes, q.dia) } ?: "VR anterior"}" else if (a1.acumula) "o que sobrar passa para o mês seguinte" else "o que sobrar se perde") + (ant?.fim?.let { "; o de ${nomeDoVr(ant.mes, q.dia).removePrefix("VR de ")} acabou em ${diaCurto(it)}" } ?: ""), fim = { Ic(Icone.caretRight, 18.dp, Cor.t2) }) { c.folhaAjustesDoVr(f) }
    S("Toda a comida de ${nomeDoMes(q.mes)}, no VR e fora dele: ${esc.r(v.vrMes + v.foraMes)}.", Modifier.padding(top = 12.dp))
}
@Composable private fun Registros(f: Financas, l: List<RegistroVr>, titulo: String, q: Quadro) { val c = LocalCasca.current; val esc = escrita(); var n by remember { mutableIntStateOf(8) }
    Bloco(titulo, Modifier.padding(top = 24.dp, bottom = 4.dp))
    for (r in l.take(n)) key(r.id) { LinhaLista(r.desc, Modifier.surgeUma(r.id, q), corDoTitulo = if (r.acerto) Cor.t2 else Color.Unspecified, fim = { S(diaPerto(r.dia, q.dia), linhas = 1); Valor((if (r.valor < 0 && !esc.oculto) "+" else "") + esc.r2(Math.abs(r.valor)), modifier = Modifier.widthIn(min = 66.dp)) }) { c.folhaRegistrar(f, r) } }
    if (l.size > n) LinhaLista("Ver os outros ${l.size - n}", corDoTitulo = Cor.t2) { n = 400 } }
/** Só a linha que acabou de nascer aparece com movimento. */
private val vistos = HashSet<String>()
@Composable private fun Modifier.surgeUma(id: String, q: Quadro): Modifier { val nova = remember(id) { (vistos.isNotEmpty() && id !in vistos).also { vistos += id } }; return if (nova) surge() else this }

/** Conta sem a regra da recarga: pergunta quanto e quando cai, e mostra só a lista. Nada de ritmo. */
@Composable private fun SemRegra(f: Financas, q: Quadro) { val c = LocalCasca.current; val reg = remember(q.vr) { registrosVr(q.vr).asReversed() }; val v = vibrador()
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) { T(if (q.regraVr.valor > 0) "Quando o VR cai?" else "Quanto cai de VR, e quando?", estilo = Letra.al); T("Com ${if (q.regraVr.valor > 0) "o dia" else "o valor e o dia"} da recarga, eu digo quanto dá por dia e até quando dura.", Modifier.padding(top = 6.dp, bottom = 18.dp), cor = Cor.t2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Botao("Último dia útil", { if (q.regraVr.valor <= 0) c.folhaAjustesDoVr(f) else { v(Vibra.MEDIO); f.regraVr(c, "Recarga no último dia útil do mês") { ajustarVr(it, q.dia, ultimoDiaUtil = true) } } }, tom = Tom.PRINCIPAL); Botao("Um dia fixo", { c.folhaAjustesDoVr(f, diaFixo = true) }) } }
    if (reg.isNotEmpty()) Registros(f, reg, "O que você já registrou", q) }
/** Primeira vez: sem o saldo do aplicativo a conta suporia que o mês começou cheio. */
@Composable private fun PrimeiroSaldo(f: Financas, q: Quadro, v: Vale) { val c = LocalCasca.current; val esc = escrita(); val vib = vibrador(); val campo = rememberTextFieldState(); var erro by remember { mutableStateOf("") }; val fim = rememberSoltaFoco()
    fun ok() { val n = lerSaldo(campo.text.toString()); if (n == null) { erro = "Digite o saldo como aparece lá, por exemplo 812,40."; vib(Vibra.ERRO) } else { vib(Vibra.MEDIO); fim(); f.acertarSaldo(c, esc, n) } }
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) { T("Quanto tem no VR agora?", estilo = Letra.al); T("Digite o saldo que o aplicativo do VR mostra. Daqui em diante a conta parte dele.", Modifier.padding(top = 6.dp, bottom = 16.dp), cor = Cor.t2)
        CampoValor(campo, "Saldo do aplicativo do VR", focar = false) { ok() }; Erro(erro); Botao("Começar com este saldo", ::ok, Modifier.fillMaxWidth().padding(top = 16.dp), Tom.PRINCIPAL) }
    LinhaLista("Recarga de ${esc.r(q.regraVr.valor)}", Modifier.padding(top = 18.dp), "${q.regraVr.texto()}; a próxima é ${noDia(v.ate)}", Icone.calendarBlank, fim = { Ic(Icone.caretRight, 18.dp, Cor.t2) }) { c.folhaAjustesDoVr(f) }
    if (v.reg.isNotEmpty()) Registros(f, v.reg.asReversed(), "O que você já registrou", q) }
@Composable internal fun rememberSoltaFoco(): () -> Unit { val m = androidx.compose.ui.platform.LocalFocusManager.current; return remember(m) { { m.clearFocus() } } }
/** Zero também é saldo. */
internal fun lerSaldo(t: String): Double? { val s = t.trim().removePrefix("R$").trim(); if (Regex("^0+([.,]0{1,2})?\\z").matches(s)) return 0.0; return lerValor(s, false).valor?.takeIf { it > 0 } ?: lerValor(s).valor }
