package app.minhavida.novo.financas

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*

/* A aba Custo de vida: o número, a frase, a coluna do salário e o simulador; embaixo, como o mês fecha, o que mudou e o pé. As mesmas partes servem ao celular e ao computador. */

/** Que tamanho têm as coisas nesta largura. */
@Immutable internal class Formato(val pc: Boolean, val estreito: Boolean, /** margem da página, para as filas que saem dela */ val margem: Dp)
/** Para onde vão os toques desta tela. */
@Stable internal class Destinos(val categoria: (String, Origem?) -> Unit, val futuro: () -> Unit, val vr: () -> Unit, val lancamentos: () -> Unit, val banco: () -> Unit, val repete: () -> Unit, val investimento: (String, Origem?) -> Unit)

/** Número, frase, botão, coluna e legenda. Quem lê o teto ou a simulação é sempre uma parte pequena: com o dedo na tela, só ela se refaz. */
@Composable internal fun ParteCusto(f: Financas, q: Quadro, e: EstadoDaColuna, med: MedidaDaColuna, fo: Formato, ir: Destinos, assentada: Boolean, minimo: Dp = 0.dp) {
    val c = LocalCasca.current; val esc = escrita(); val v = vibrador(); val calmo = LocalCalmo.current; val mes = f.mes; val pouco = q.custo.pouco; val simulando by remember(f) { derivedStateOf { f.sim != null } }; val direto = remember { booleanArrayOf(false) }
    val vis = remember(f, q.custo, q.mesa, q.fecha) { derivedStateOf { visao(q, f.mes, f.sim) } }; val passa = remember(f, vis) { derivedStateOf { vis.value.total - f.teto > .5 } }
    Snapshot.withoutReadObservation { if (e.visao == null) { e.usa(vis.value, f.teto, true); if (!f.viuColuna && !calmo) e.doChao() } }
    LaunchedEffect(assentada) { if (assentada) { f.viuColuna = true; e.m.solta() } }
    Acompanha(f, vis, e, direto)
    LaunchedEffect(simulando) { if (e.simulando != simulando) e.modo(simulando, q.custo.categorias.associate { it.nome to it.total }) }
    Row(Modifier.fillMaxWidth().padding(top = if (fo.pc) 12.dp else 14.dp), Arrangement.spacedBy(10.dp), Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            T(if (simulando) "Se fosse assim, por mês" else if (mes == q.mes) "${nomeDoMes(mes).maiuscula()} deve dar" else if (mes != null) mesComAno(mes, q.dia).maiuscula() else "Por mês, em geral", cor = Cor.t2, linhas = 1)
            OTotal(vis, simulando, fo, esc)
        }
        if (!fo.pc && !pouco) Meses(q.meses, { f.teto }, mes, esc, Modifier.width(if (fo.estreito) 138.dp else 150.dp)) { if (f.sim == null) f.mes = it }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        AFrase(f, vis, q.mesa.inicio, esc, Modifier.weight(1f, !fo.pc))
        if (!pouco || mes != null || simulando) BotaoPequeno(if (simulando) "Voltar" else if (mes != null) "Ver o geral" else if (passa.value) "Fazer caber" else "Simular") { if (f.sim != null) f.pararDeSimular() else if (f.mes != null) f.mes = null else f.simular() }
    }
    // o apoio cede o lugar aos jeitos de caber
    val s by animateFloatAsState(if (simulando) 1f else 0f, some(), label = "sim"); val alt by animateDpAsState(if (simulando) 62.dp else 30.dp, muda(), label = "altura")
    Box(Modifier.fillMaxWidth().heightIn(min = alt)) {
        if (!simulando) { val x = vis.value; S(when { pouco -> "Estimativa com ${diasEntre(q.mesa.inicio, q.dia) + 1} dias. Fica firme em 3 meses."; mes == q.mes -> "entre ${esc.r(q.fecha.baixo)} e ${esc.r(q.fecha.alto)}"; x.parcial -> "A história começa em ${q.mesa.inicio.takeLast(2).toInt()} de ${nomeDoMes(q.mesa.inicio)}"
            mes != null -> if (x.ev > 0) "mais ${esc.r(x.ev)} de eventuais" else "sem gasto eventual"; else -> "varia de ${esc.r(q.custo.menor)} a ${esc.r(q.custo.maior)}, em ${q.custo.hist.size} ${plural(q.custo.hist.size, "mês inteiro", "meses inteiros")}" }, Modifier.graphicsLayer { alpha = 1 - s }) }
        else { val teto = f.teto; val l = remember(q.mesa, q.custo, teto) { fazerCaber(q.mesa, q.custo, teto) }
            Fila(fo.margem, Modifier.padding(top = 2.dp).graphicsLayer { alpha = s; translationY = (1 - s) * 8.dp.toPx() }) { for (a in l) key(a.id) { FichaComValor(when (a.id) { "vr" -> "Comida toda no VR"; "mes" -> "Como em ${nomeDoMes(a.mes)}"; "corridas" -> "Metade das corridas"; else -> "Sem " + a.quais.joinToString(" e ") { it.replaceFirstChar(Char::lowercase) } }, "−" + esc.r(a.poupa), a.id in f.ligadas) {
                v(Vibra.LEVE); f.ligadas = if (a.id in f.ligadas) f.ligadas - a.id else f.ligadas + a.id; f.sim = comAlavancas(q.custo, l.filter { it.id in f.ligadas }) } } } }
    }
    ColunaDoSalario(e, med, esc, minimo, apoio = { x -> val z = vis.value; if (x.tipo == TipoItem.SOBRA) { if (z.mes == null && !esc.oculto && passa.value) "no teto, ${esc.r(z.sobra + z.total - f.teto)}" else "" } else if (x.k == CAT_COMIDA && f.sim == null) { if (fo.estreito) "no salário" else "comida no salário" } else "" },
        aoAbrir = { k, o -> if (k == SOBRA) ir.futuro() else if (k == CAT_COMIDA) ir.vr() else ir.categoria(k, o) },
        aoTeto = { n, fim -> val era = passa.value; f.pegou = !fim; if (era != (vis.value.total - n > .5)) v(Vibra.MEDIO); if (fim) f.gravarTeto(n) else f.teto = n }, aoTocarTeto = { c.folhaTeto(f) },
        aoSimular = { k, n, _ -> val x = f.sim; if (x != null && x[k] != n) { direto[0] = true; f.sim = x + (k to n) } })
    Legendas(vis, passa, fo, esc)
    if (q.mesa.renda <= 0) LinhaLista("Quanto você recebe por mês?", Modifier.padding(top = 6.dp), "Com o salário, a coluna mostra o que sobra", Icone.trendUp, fim = { Ic(Icone.caretRight, 18.dp, Cor.t2) }) { c.folhaRenda(f) }
}
/** Leva à coluna o que mudou nos dados, no teto ou na simulação. */
@Composable private fun Acompanha(f: Financas, vis: State<Visao>, e: EstadoDaColuna, direto: BooleanArray) { val x = vis.value; val teto = f.teto; SideEffect { Snapshot.withoutReadObservation { if (e.visao !== x || e.tetoDito != teto) e.usa(x, teto, direto[0]) }; direto[0] = false } }
@Composable private fun OTotal(vis: State<Visao>, simulando: Boolean, fo: Formato, esc: Escrita) = NumeroGrande(vis.value.total, Modifier.fillMaxWidth(), direto = simulando, estilo = if (fo.pc) LETRA_NUMERO.copy(fontSize = 64.sp, lineHeight = 68.sp) else LETRA_NUMERO) { esc.r(it) }
@Composable private fun AFrase(f: Financas, vis: State<Visao>, inicio: String, esc: Escrita, modifier: Modifier) = T(frase(vis.value, f.teto, inicio, esc), modifier.semantics { liveRegion = LiveRegionMode.Polite }, Letra.t1, linhas = 2)
@Composable private fun Legendas(vis: State<Visao>, passa: State<Boolean>, fo: Formato, esc: Escrita) { val x = vis.value; val cf = coresFin()
    FlowRow(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(if (fo.estreito) 11.dp else 16.dp), Arrangement.spacedBy(2.dp)) { Legenda(cf.cheia, (if (x.saiu) "já saiu " else "fixo ") + esc.r(x.fixo)); Legenda(cf.clara, (if (x.saiu) "deve sair " else "varia ") + esc.r(x.vari)); if (passa.value) Legenda(cf.passaClara, "acima do teto") } }
@Composable private fun Legenda(cor: Color, texto: String) = Row(verticalAlignment = Alignment.CenterVertically) { Spacer(Modifier.size(12.dp).background(cor, RoundedCornerShape(4.dp))); S(texto, Modifier.padding(start = 6.dp), linhas = 1) }
/** O que os jeitos de caber ligados fazem juntos. Os que dizem um valor final valem pelo menor; os que cortam uma parte se somam. */
internal fun comAlavancas(c: Custo, l: List<Alavanca>): Map<String, Double> { val s = c.categorias.associate { it.nome to it.total }.toMutableMap()
    for (a in l) for ((k, n) in a.para) { val x = s[k] ?: continue; s[k] = if (a.id == "mes" || a.id == "vr") minOf(x, n) else maxOf(0.0, x - ((c.categoria(k)?.total ?: 0.0) - n)) }; return s }

/** O que fica no lugar da caixa enquanto ele simula. */
@Composable internal fun BarraDoSimulador(f: Financas, deLado: Boolean, aoVerFuturo: (() -> Unit)?) {
    val q = f.quadro ?: return; val c = LocalCasca.current; val esc = escrita(); val v = vibrador(); val sim = f.sim ?: return; val total = q.custo.categorias.sumOf { sim[it.nome] ?: it.total }; val sobra = q.mesa.renda - total - q.custo.eventual; val g = q.custo.total - total
    val a = if (q.mesa.renda <= 0) "${esc.r(total)} por mês" else if (sobra >= 0) "Sobram ${esc.r(sobra)} por mês" else "Faltam ${esc.r(-sobra)} por mês"
    val b = if (Math.abs(g) < 1) "Arraste uma linha para ver o que muda" else if (f.base == null) "${esc.r(Math.abs(g))} ${if (g > 0) "a menos" else "a mais"} do que hoje" else "${if (g > 0) "+" else "−"}${esc.k(Math.abs(f.emDezAnos(g)))} em 10 anos, em dinheiro de hoje"
    fun guarda() { val menor = total < q.custo.total - .5; val p = f.sim; v(Vibra.PRONTO); f.pararDeSimular(); f.guardarPlano(if (menor) p else null); if (menor) c.aviso("Plano guardado: ${esc.r(total)} por mês", if (aoVerFuturo != null) "Ver no Futuro" else null, acao = aoVerFuturo) else c.aviso("Nada mudou no plano") }
    @Composable fun Texto(m: Modifier) = Column(m) { T(a, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Letra.t1, linhas = 1); S(b, Modifier.padding(top = 1.dp), linhas = 1) }
    if (deLado) Row(Modifier.fillMaxSize().padding(start = 24.dp, end = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Texto(Modifier.weight(1f)); Botao("Sair", { f.pararDeSimular() }); Botao("Guardar plano", ::guarda, tom = Tom.PRINCIPAL) }
    else Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.SpaceBetween) { Texto(Modifier.padding(horizontal = 4.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Botao("Guardar plano", ::guarda, Modifier.weight(1f), Tom.PRINCIPAL); Botao("Sair", { f.pararDeSimular() }) } }
}

/** Como o mês de agora deve fechar. */
@Composable internal fun ParteMes(f: Financas, q: Quadro, modifier: Modifier = Modifier, altura: Dp = 176.dp) { val x = q.fecha; val esc = escrita(); val lido = remember(x) { mutableStateOf<Int?>(null) }
    Column(modifier.fillMaxWidth()) { FraseDoMes(f, x, lido, esc); GraficoDoFechamento(x, { f.teto }, esc, Modifier.padding(top = 10.dp), altura, cresce = !f.viuFechamento, aoCrescer = { f.viuFechamento = true }) { lido.value = it } } }
@Composable private fun FraseDoMes(f: Financas, x: Fechamento, lido: State<Int?>, esc: Escrita) { val d = lido.value; fun faixa(a: Double, b: Double) = "de ${esc.r(a)} a ${esc.r(b)}, 8 vezes em 10"
    val a = when { d == null -> "${nomeDoMes(x.mes).maiuscula()} deve fechar perto de ${esc.r(x.meio)}"; d == x.hoje -> "Até hoje saíram ${esc.r(x.saiu)}"; d < x.hoje -> "Até o dia $d saíram ${esc.r(x.feito[d])}"; else -> "No dia $d, perto de ${esc.r(x.faixa[d - x.hoje].meio)}" }
    val b = when { d == null -> x.restam(f.teto).let { if (it > 0 && !esc.oculto) "Para caber, restam ${esc.r(it)} para o que varia" else faixa(x.baixo, x.alto) }; d <= x.hoje -> "já aconteceu"; else -> x.faixa[d - x.hoje].let { faixa(it.baixo, it.alto) } }
    Bloco(a, apoio = b) }

/** O último mês inteiro contra o anterior, ou o que ele escolheu contra o de antes. */
@Composable internal fun ParteMudou(f: Financas, q: Quadro, ir: Destinos, modifier: Modifier = Modifier) { val h = q.custo.hist; if (h.size < 2) return; val esc = escrita(); val m = f.mes?.takeIf { x -> h.drop(1).any { it.mes == x } } ?: h.last().mes!!; val a = somaMes(m, -1); val l = remember(q.mesa, q.custo, m) { oQueMudou(q.mesa, q.custo, a, m) }; val d = l.sumOf { it.delta }
    if (l.isEmpty()) return
    Column(modifier.fillMaxWidth()) { Bloco(if (esc.oculto) "O que mudou em ${nomeDoMes(m)}" else "${nomeDoMes(m).maiuscula()} saiu ${esc.r(Math.abs(d))} ${if (d > 0) "mais caro" else "mais barato"}", apoio = "na comparação com ${nomeDoMes(a)}"); key(m) { OQueMudouLista(l, esc, Modifier.padding(top = 6.dp)) { k, o -> ir.categoria(k, o) } } } }

/** Gastos sem lugar, o que parece se repetir, assinaturas por ano e como a conta é feita. */
@Composable internal fun PartePe(f: Financas, q: Quadro, ir: Destinos, modifier: Modifier = Modifier) { val c = LocalCasca.current; val esc = escrita(); val s = q.custo.semLugar; val g = q.sugestoes; val as1 = q.custo.categoria("Assinaturas"); val o = rememberOrigem()
    Column(modifier.fillMaxWidth()) {
        if (s.isNotEmpty()) LinhaLista("${s.size} ${plural(s.size, "gasto sem lugar", "gastos sem lugar")}", apoio = "ainda fora da conta", icone = Icone.question, fim = { Valor(esc.r(s.sumOf { it.valor })) }) { c.folhaSemLugar(f) }
        if (g.isNotEmpty()) LinhaLista("${g.size} ${plural(g.size, "gasto parece", "gastos parecem")} se repetir", apoio = "confirme para entrar como fixo", icone = Icone.repeat, fim = { Valor(esc.r(g.sumOf { if (it.anual) it.valor / 12 else it.valor })) }) { ir.repete() }
        if (as1 != null) LinhaLista("Assinaturas", Modifier.origem(o), "por ano, no preço de hoje", Icone.monitorPlay, fim = { Valor(esc.r(as1.total * 12)) }) { ir.categoria("Assinaturas", o) }
        LinhaLista("Como a conta é feita", icone = Icone.listChecks, fim = { Ic(Icone.caretRight, 18.dp, Cor.t2) }) { c.folhaComo(f) }
    } }
@Composable internal fun Valor(t: String, cor: Color = Color.Unspecified, forte: Boolean = false, modifier: Modifier = Modifier) = T(t, modifier, (if (forte) Letra.forte else Letra.texto).coluna(), cor, 1, androidx.compose.ui.text.style.TextAlign.End)

/* ================= estados ================= */

/** Sem banco e sem nada anotado. */
@Composable internal fun SemBanco(f: Financas, modifier: Modifier = Modifier) { val c = LocalCasca.current; val mv = LocalMv.current; val p by PedidoAoBanco.estado.collectAsState(); val av = f.quadro?.let { avisosBanco(it.banco, p.falha) }.orEmpty()
    Column(modifier.fillMaxWidth()) { T("Falta de onde ler.", estilo = Letra.t1); T("Com o banco ligado, eu separo o que se repete do que foi uma vez e digo quanto custa um mês seu. Dá para começar por um extrato.", Modifier.padding(top = 6.dp, bottom = 20.dp), cor = Cor.t2)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Botao(if (p.rodando) "Buscando" else "Buscar no banco", { PedidoAoBanco.pedir(mv, c) }, tom = Tom.PRINCIPAL, ligado = !p.rodando); Botao("Importar extrato", { c.folhaImportar(f) }) }
        for (a in av) S(a, Modifier.padding(top = 14.dp)) } }
/** A forma da tela enquanto os dados chegam pela primeira vez. */
@Composable internal fun Carregando(modifier: Modifier = Modifier) { val a = rememberInfiniteTransition(label = "carregando").animateFloat(.55f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "a"); val tr = Cor.tr
    @Composable fun P(m: Modifier) = Spacer(m.background(tr, RoundedCornerShape(8.dp)))
    Column(modifier.fillMaxWidth().padding(top = 20.dp).graphicsLayer { alpha = a.value }.semantics(mergeDescendants = true) { contentDescription = "Carregando" }) { P(Modifier.size(120.dp, 14.dp)); P(Modifier.padding(top = 14.dp).size(170.dp, 46.dp)); P(Modifier.padding(top = 20.dp).size(220.dp, 16.dp))
        Row(Modifier.padding(top = 44.dp).height(420.dp), Arrangement.spacedBy(32.dp)) { P(Modifier.padding(start = 70.dp).width(60.dp).fillMaxHeight()); Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.SpaceBetween) { for (w in listOf(.62f, .8f, .54f, .7f, .46f, .66f, .58f, .74f)) P(Modifier.fillMaxWidth(w).height(14.dp)) } } } }
/** Banco pedindo login, ou sem conexão: uma faixa no alto, só quando muda o que os números valem. */
@Composable internal fun AvisoDoBanco(f: Financas, q: Quadro, modifier: Modifier = Modifier) { val mv = LocalMv.current; val p by PedidoAoBanco.estado.collectAsState(); val s by mv.sincronia.situacao.collectAsState(); val c = LocalCasca.current; val av = avisosBanco(q.banco, p.falha); val quando = haQuanto(bancoAtualizadoEm(q.banco), System.currentTimeMillis())
    if (av.isNotEmpty()) Row(modifier.fillMaxWidth().background(Cor.bu, RoundedCornerShape(22.dp)).padding(start = 18.dp, end = 10.dp, top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { S(av[0] + if (quando.isNotEmpty() && p.falha == null) " Os números são de ${if (quando.startsWith("em ")) quando.drop(3) else quando}." else "", Modifier.weight(1f), Cor.tx); BotaoPequeno("Tentar", ocupado = p.rodando, fundo = Cor.sf) { PedidoAoBanco.pedir(mv, c) } }
    else if (s == Situacao.SEM_REDE) S("Sem conexão." + if (quando.isNotEmpty()) " Banco lido $quando." else "", modifier.fillMaxWidth().background(Cor.bu, CircleShape).padding(horizontal = 18.dp, vertical = 9.dp)) }
