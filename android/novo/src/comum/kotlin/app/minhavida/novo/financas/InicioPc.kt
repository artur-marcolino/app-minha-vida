package app.minhavida.novo.financas

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.*

/*
 * Finanças no computador: a coluna do salário sempre à vista à esquerda, o mês (ou o VR, ou o que foi aberto) no meio e o futuro à direita.
 * Mexer no teto ou no simulador mexe no futuro na mesma hora. L1: janela estreita, com as três abas. L3: ultrawide, com o mês e o VR lado a lado.
 */

private enum class Largura { L1, L2, L3 }
/** O que está aberto no miolo, e o pedaço de onde saiu. */
private class Aberto(val tipo: String, val id: String = "", val de: Rect? = null)

@Composable internal fun InicioDoComputador(t: TelaViva) {
    if (t.largura < 1.dp) return; val f = financas(); val c = t.casca; val v = vibrador(); val calmo = LocalCalmo.current; val q = f.quadro; val esc = escrita(); val modo = if (t.largura < 1330.dp) Largura.L1 else if (t.largura >= 2400.dp) Largura.L3 else Largura.L2
    remember(t.p) { when (t.txt("aba")) { "vr" -> f.aba = Aba.VR; "futuro" -> f.aba = Aba.FUTURO }; 0 }
    val simulando by remember { derivedStateOf { f.sim != null } }; DisposableEffect(f) { f.simNoFuturo = true; onDispose { f.simNoFuturo = false; f.pararDeSimular() } }
    var aberto by remember { mutableStateOf<Aberto?>(null) }; val noVr = if (modo == Largura.L3) false else f.aba == Aba.VR; val meio = remember { arrayOfNulls<LayoutCoordinates>(1) }; val raiz = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun abre(a: Aberto) { if (modo == Largura.L1 && a.tipo != "cat") t.ir("financas/${if (a.tipo == "inv") "investimento" else a.tipo}", "id" to a.id) else { if (modo == Largura.L1) f.aba = Aba.CUSTO; aberto = a } }
    val modoAgora = rememberUpdatedState(modo); val abreAgora = rememberUpdatedState(::abre)
    val ir = remember(t, f) { Destinos({ k, o -> abreAgora.value(Aberto("cat", k, o?.agora())) }, { if (modoAgora.value == Largura.L1) { aberto = null; f.aba = Aba.FUTURO } }, { aberto = null; if (modoAgora.value != Largura.L3) f.aba = Aba.VR }, { abreAgora.value(Aberto("lancamentos")) }, { abreAgora.value(Aberto("banco")) }, { abreAgora.value(Aberto("repete")) }, { id, o -> abreAgora.value(Aberto("inv", id, o?.agora())) }) }
    val mes = f.mes; t.AoVoltar(aberto != null || simulando || mes != null) { if (aberto != null) aberto = null else if (f.sim != null) f.pararDeSimular() else f.mes = null; true }
    t.UsaAlto(); CaixaDeFinancas(t, f, ir, simulando, 84.dp, noVr) { BarraDoSimulador(f, true, if (modo == Largura.L1) ({ f.aba = Aba.FUTURO }) else null) }
    t.RecebeArquivos("Solte para importar o extrato", "OFX ou CSV", Icone.uploadSimple) { l -> l.firstOrNull()?.let { c.folhaImportar(f, it) } }
    val l1 = modo == Largura.L1; val fo = remember(l1) { Formato(true, false, 0.dp) }; val col = rememberColuna(); val leq = rememberLeque(); val vr = rememberVr(); val linha = ((t.altura.value - 430) / 10).coerceIn(46f, 60f).dp; val med = remember(l1, linha) { MedidaDaColuna(90.dp, if (l1) 72.dp else 88.dp, 36.dp, linha, (-24).dp, 86.dp, true, if (l1) 0.dp else 72.dp) }

    // as teclas [ ] e / valem com a página na frente, sem clicar em nada antes
    // a / só leva à caixa ao soltar: o Java manda a letra depois da tecla, e ela cairia escrita lá dentro
    val barra = remember { booleanArrayOf(false) }
    val foco = remember { FocusRequester() }; LaunchedEffect(t.assentada) { if (t.assentada && c.folhaAtual == null) runCatching { foco.requestFocus() } }
    fun outroMes(n: Int) { val l = q?.meses.orEmpty().map { it.mes }; if (f.sim != null || l.isEmpty()) return; val i = (f.mes?.let { l.indexOf(it) } ?: l.size) + n; if (i >= 0) f.mes = l.getOrNull(i) }
    Box(Modifier.fillMaxSize().onPlaced { raiz[0] = it }.onKeyEvent { e -> val x = e.utf16CodePoint.toChar(); if (e.type == KeyEventType.KeyUp && barra[0]) { barra[0] = false; t.focaCaixa(); true } else if (e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isAltPressed || c.folhaAtual != null || aberto?.tipo == "lancamentos") false else if (x == '[' || e.key == Key.LeftBracket) { outroMes(-1); true } else if (x == ']' || e.key == Key.RightBracket) { outroMes(1); true } else if (x == '/') { barra[0] = true; true } else false }.focusRequester(foco).focusable()) {
        Column(Modifier.fillMaxSize().padding(start = if (l1) 28.dp else 52.dp, end = if (l1) 32.dp else 56.dp, top = if (l1) 6.dp else 10.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(end = if (l1) 84.dp else 60.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                if (l1) AbasFin(Aba.entries.map(::nomeDaAba), f.aba.ordinal, if (pontoNoVr(q?.vale)) 2 else null, Modifier.offset(x = (-12).dp)) { aberto = null; f.pararDeSimular(); f.aba = Aba.entries[it] } else T("Finanças", Modifier.semantics { heading() }, Letra.h.copy(fontSize = 36.sp, lineHeight = 48.sp), linhas = 1); Spacer(Modifier.weight(1f))
                val quando = q?.let { haQuanto(bancoAtualizadoEm(it.banco), System.currentTimeMillis()) }.orEmpty(); val oc = esc.oculto; val o = rememberOrigem()
                ControlePc("Lançamentos", aoTocar = ir.lancamentos) { Ic(Icone.listChecks, 20.dp); if (!l1) T("Lançamentos", linhas = 1) }; ControlePc("Importar extrato", aoTocar = { c.folhaImportar(f) }) { Ic(Icone.uploadSimple, 20.dp); if (!l1) T("Importar extrato", linhas = 1) }
                ControlePc("Banco e contas", aoTocar = ir.banco) { Ic(Icone.bank, 20.dp); if (!l1) T(if (quando.isEmpty()) "Banco" else "Banco, $quando", linhas = 1) }; BotaoPc(if (oc) Icone.eyeSlash else Icone.eye, if (oc) "Mostrar valores" else "Esconder valores", marcado = oc) { f.mv.ocultar(!oc) }; BotaoPc(Icone.dotsThree, "Mais em Finanças", Modifier.origem(o)) { c.folhaMais(f, ir) }
            }
            if (q == null || q.nunca) { Carregando(Modifier.widthIn(max = 560.dp)); return@Column }; AvisoDoBanco(f, q, Modifier.widthIn(max = 640.dp).padding(top = 4.dp, bottom = 4.dp))
            if (q.vazio) { SemBanco(f, Modifier.widthIn(max = 560.dp).padding(top = 24.dp)); return@Column }
            @Composable fun A(m: Modifier) = Rolada(m) { ParteCusto(f, q, col, med, fo, ir, t.assentada) }
            @Composable fun C(m: Modifier) = Rolada(m) { ParteFuturo(f, q, leq, fo, ir, if (modo == Largura.L3) 420.dp else 300.dp) }
            @Composable fun Mes(m: Modifier) = Rolada(m) { OMes(f, q, ir) }
            @Composable fun Vr1(m: Modifier, titulo: Boolean) = Rolada(m) { if (titulo) T("VR", Modifier.padding(top = 6.dp), Letra.t1); ParteVr(f, q, vr, fo, ir, if (modo == Largura.L2) 220.dp else 260.dp) }
            @Composable fun Aberta(m: Modifier) { val a = aberto ?: return; val entra = remember(a) { Animatable(if (calmo) 1f else 0f) }; LaunchedEffect(a) { entra.animateTo(1f, tween(if (a.de != null) 160 else 160, if (a.de != null) 160 else 0, Curva.sai)) }
                Box(m.fillMaxHeight().onPlaced { meio[0] = it }.graphicsLayer { alpha = entra.value }) { key(a) { val mo = Moldura(PaddingValues(bottom = 130.dp), 0.dp, rememberLazyListState()) { x -> Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) { T(x, Modifier.weight(1f).semantics { heading() }, Letra.t1, linhas = 1); BotaoPc(Icone.x, "Fechar", Modifier.offset(x = 11.dp), "Esc") { aberto = null } } }
                    when (a.tipo) { "cat" -> Categoria(f, a.id, mo); "lancamentos" -> Lancamentos(f, mo); "banco" -> Banco(f, mo); "repete" -> Repete(f, mo); else -> Investimento1(f, a.id, mo) } } } }
            when (modo) {
                Largura.L1 -> when (f.aba) { Aba.CUSTO -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy(44.dp)) { A(Modifier.weight(1.22f)); if (aberto != null) Aberta(Modifier.weight(1f)) else Mes(Modifier.weight(1f)) }
                    Aba.FUTURO -> Box(Modifier.fillMaxSize().ancora(Ancora.CENTRO), Alignment.TopCenter) { C(Modifier.widthIn(max = 720.dp)) }; Aba.VR -> Box(Modifier.fillMaxSize().ancora(Ancora.CENTRO), Alignment.TopCenter) { Vr1(Modifier.widthIn(max = 640.dp), false) } }
                Largura.L2 -> Row(Modifier.fillMaxSize().padding(top = 8.dp), Arrangement.spacedBy(64.dp)) { A(Modifier.weight(1.18f)); Box(Modifier.weight(.86f).fillMaxHeight()) { if (aberto != null) Aberta(Modifier.fillMaxWidth()) else Column(Modifier.fillMaxSize()) {
                    AbasFin(listOf("O mês", "VR"), if (f.aba == Aba.VR) 1 else 0, if (pontoNoVr(q.vale)) 1 else null, Modifier.offset(x = (-11).dp), altura = 44.dp) { f.aba = if (it == 1) Aba.VR else Aba.CUSTO }; if (f.aba == Aba.VR) Vr1(Modifier.fillMaxWidth().entraDoLado(16.dp), false) else Mes(Modifier.fillMaxWidth().entraDoLado((-16).dp)) } }; C(Modifier.weight(1f)) }
                Largura.L3 -> Row(Modifier.fillMaxSize().padding(top = 8.dp), Arrangement.SpaceBetween) { A(Modifier.width(620.dp)); Row(Modifier.width(1010.dp), Arrangement.spacedBy(72.dp)) { Mes(Modifier.weight(1f)); if (aberto != null) Aberta(Modifier.weight(1f)) else Vr1(Modifier.weight(1f), true) }; C(Modifier.widthIn(max = 860.dp).fillMaxWidth(.88f)) }
            }
        }
        aberto?.de?.let { de -> if (!calmo) Voa(aberto!!, de, raiz, meio) }
    }
}
/** Cada parte rola sozinha: a coluna do salário não some quando se lê o mês até o fim. */
@Composable private fun Rolada(m: Modifier, conteudo: @Composable ColumnScope.() -> Unit) = Column(m.fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 130.dp), content = conteudo)
@Composable private fun Modifier.entraDoLado(de: Dp): Modifier { val calmo = LocalCalmo.current; val a = remember { Animatable(if (calmo) 1f else 0f) }; LaunchedEffect(Unit) { a.animateTo(1f, some(220)) }; return graphicsLayer { alpha = a.value; translationX = (1 - a.value) * de.toPx() } }
/** O pedaço tocado voa até o miolo e vira a coluna de detalhe. */
@Composable private fun Voa(chave: Any, de: Rect, raiz: Array<LayoutCoordinates?>, meio: Array<LayoutCoordinates?>) { val a = remember(chave) { Animatable(0f) }; LaunchedEffect(chave) { a.animateTo(1f, tween(320, easing = Curva.fo)) }; val pl = coresFin().cheia
    Spacer(Modifier.fillMaxSize().drawBehind { val x = a.value; if (x >= 1f) return@drawBehind; val r = raiz[0]?.takeIf { it.isAttached }?.boundsInWindow() ?: return@drawBehind; val b = meio[0]?.takeIf { it.isAttached }?.boundsInWindow() ?: return@drawBehind; val k = (x / .72f).coerceIn(0f, 1f); val o = if (x < .72f) 1 - .1f * k else .9f * (1 - (x - .72f) / .28f); val h = minOf(b.height, 460.dp.toPx())
        drawRoundRect(pl, Offset(entre(de.left, b.left, k) - r.left, entre(de.top, b.top, k) - r.top), Size(entre(de.width, b.width, k), entre(minOf(de.height, h), h, k)), CornerRadius(entre(7.dp.toPx(), 24.dp.toPx(), k)), alpha = o) }) }

/** Mês a mês, como fecha, o que mudou e o pé. */
@Composable private fun OMes(f: Financas, q: Quadro, ir: Destinos) { val h = q.custo.hist; val n by remember(h, f) { derivedStateOf { h.count { it.total <= f.teto } } }; val esc = escrita()
    Bloco("Mês a mês", Modifier.padding(top = 6.dp), if (h.isEmpty()) "Ainda sem um mês inteiro" else if (n > 0) "${if (n == 1) "Um coube" else "$n couberam"} no teto, de ${h.size} ${plural(h.size, "inteiro")}" else if (h.size == 1) "O único mês inteiro não coube no teto" else "Nenhum dos ${h.size} inteiros coube no teto")
    Meses(q.meses, { f.teto }, f.mes, esc, Modifier.padding(top = 10.dp).fillMaxWidth(), 128.dp, true) { f.pararDeSimular(); f.mes = it }
    ParteMes(f, q, Modifier.padding(top = 32.dp), 170.dp); ParteMudou(f, q, ir, Modifier.padding(top = 32.dp)); PartePe(f, q, ir, Modifier.padding(top = 32.dp)) }
